package ru.unet_app.segmentation.service

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.unet_app.segmentation.domain.Backend
import ru.unet_app.segmentation.domain.Dimensions
import ru.unet_app.segmentation.domain.MonotonicClock
import ru.unet_app.segmentation.domain.Progress
import ru.unet_app.segmentation.domain.Region
import ru.unet_app.segmentation.domain.RunMetadata
import ru.unet_app.segmentation.domain.SegmentationResultStore
import ru.unet_app.segmentation.domain.SegmentationRunner
import ru.unet_app.segmentation.domain.SegmentationTask
import ru.unet_app.segmentation.domain.SegmentationTaskRepository
import ru.unet_app.segmentation.domain.Stage
import ru.unet_app.segmentation.domain.TaskRequest
import ru.unet_app.segmentation.domain.TaskStatus

class SegmentationExecutionControllerTest {
    @Test
    fun `full duration includes running transition assembly publication and cleanup`() = runTest {
        val fixture = Fixture(StandardTestDispatcher(testScheduler))
        fixture.execute()
        assertEquals(1250L, fixture.totalTimeMs)
        assertEquals(TaskStatus.SUCCEEDED, fixture.repository.task.value?.status)
        assertEquals(listOf("run", "publish", "cleanup", "timing", "cleanup"), fixture.events)
        assertTrue(fixture.finished)
    }

    @Test
    fun `slower assembly publication and cleanup increase full duration`() = runTest {
        val fixture = Fixture(StandardTestDispatcher(testScheduler))
        fixture.assemblyMs = 2000
        fixture.publicationMs = 300
        fixture.cleanupMs = 200
        fixture.execute()
        assertEquals(2700L, fixture.totalTimeMs)
    }

    @Test
    fun `runner failure or cancellation never finalizes a successful result`() = runTest {
        for (failure in listOf(IllegalStateException("failed"), CancellationException("cancelled"))) {
            val fixture = Fixture(StandardTestDispatcher(testScheduler))
            fixture.runnerFailure = failure
            fixture.execute()
            assertNull(fixture.totalTimeMs)
            assertEquals(listOf("run", "cleanup"), fixture.events)
            val expected = if (failure is CancellationException) TaskStatus.CANCELLED else TaskStatus.FAILED
            assertEquals(expected, fixture.repository.task.value?.status)
        }
    }

    @Test
    fun `cancellation winning publication skips publication and timing`() = runTest {
        val fixture = Fixture(StandardTestDispatcher(testScheduler))
        fixture.cancelBeforePublication = true
        fixture.execute()
        assertNull(fixture.totalTimeMs)
        assertEquals(listOf("run", "cleanup"), fixture.events)
        assertEquals(TaskStatus.CANCELLED, fixture.repository.task.value?.status)
    }

    @Test
    fun `failed final metadata write fails task without success`() = runTest {
        val fixture = Fixture(StandardTestDispatcher(testScheduler))
        fixture.finalizationFailure = IllegalStateException("metadata write failed")
        fixture.execute()
        assertNull(fixture.totalTimeMs)
        assertEquals(TaskStatus.FAILED, fixture.repository.task.value?.status)
        assertEquals("metadata write failed", fixture.repository.task.value?.error)
    }

    @Test
    fun `publication or cleanup failure does not finalize a result`() = runTest {
        for (failPublication in listOf(true, false)) {
            val fixture = Fixture(StandardTestDispatcher(testScheduler))
            fixture.failPublication = failPublication
            fixture.failCleanup = !failPublication
            fixture.execute()
            assertNull(fixture.totalTimeMs)
            assertEquals(TaskStatus.FAILED, fixture.repository.task.value?.status)
        }
    }

    private class Fixture(dispatcher: CoroutineDispatcher) {
        val request = TaskRequest("task", "source", Backend.PYTORCH)
        var now = 0L
        var assemblyMs = 1000L
        var publicationMs = 30L
        var cleanupMs = 20L
        var runnerFailure: Exception? = null
        var finalizationFailure: Exception? = null
        var cancelBeforePublication = false
        var failPublication = false
        var failCleanup = false
        var totalTimeMs: Long? = null
        var finished = false
        val events = mutableListOf<String>()

        val repository = object : SegmentationTaskRepository {
            override val task = MutableStateFlow<SegmentationTask?>(SegmentationTask(request))
            override suspend fun initialize() = Unit
            override suspend fun reserve(request: TaskRequest) = error("Already reserved")
            override suspend fun running(id: String): Boolean {
                now += 10
                task.value = task.value!!.copy(status = TaskStatus.RUNNING)
                return true
            }
            override suspend fun progress(id: String, value: Progress) = Unit
            override suspend fun requestCancellation(id: String) {
                task.value = task.value!!.copy(status = TaskStatus.STOPPING)
            }
            override suspend fun finish(id: String, status: TaskStatus, error: String?) {
                if (task.value!!.active) task.value = task.value!!.copy(status = status, error = error)
            }
            override suspend fun publish(id: String, action: suspend () -> String): Boolean {
                if (task.value?.status != TaskStatus.RUNNING) return false
                val path = action()
                task.value = task.value!!.copy(status = TaskStatus.SUCCEEDED, outputPath = path)
                return true
            }
        }
        private val runner = object : SegmentationRunner {
            override suspend fun run(request: TaskRequest, progress: suspend (Progress) -> Unit) {
                events += "run"
                runnerFailure?.let { throw it }
                now += 190 + assemblyMs
                if (cancelBeforePublication) repository.requestCancellation(request.id)
            }
        }
        private val store = object : SegmentationResultStore {
            override suspend fun prepare(id: String, size: Dimensions) = Unit
            override suspend fun writeRegion(id: String, region: Region, masks: Array<ByteArray>) = Unit
            override suspend fun assemble(
                id: String, metadata: RunMetadata, onProgress: suspend (Long, Long) -> Unit,
            ) = Unit
            override suspend fun publish(id: String): String {
                events += "publish"
                check(!failPublication) { "publication failed" }
                now += publicationMs
                return "output"
            }
            override suspend fun cleanup(id: String) {
                events += "cleanup"
                check(!failCleanup) { "cleanup failed" }
                now += cleanupMs
            }
            override suspend fun finalizeTiming(id: String, totalTimeMs: Long) {
                events += "timing"
                finalizationFailure?.let { throw it }
                this@Fixture.totalTimeMs = totalTimeMs
                now += 500 // Final metadata write must not affect the stored measurement.
            }
        }
        private val controller = SegmentationExecutionController(
            repository, runner, store, dispatcher, MonotonicClock { now },
        )

        suspend fun execute() {
            try {
                assertTrue(controller.start(request) { finished = true })
                controller.job!!.join()
            } finally {
                controller.close()
            }
        }
    }
}
