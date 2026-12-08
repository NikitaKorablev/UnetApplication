package ru.unet_app.datastore.segmentation

import android.content.Context
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.unet_app.segmentation.domain.Backend
import ru.unet_app.segmentation.domain.Progress
import ru.unet_app.segmentation.domain.Stage
import ru.unet_app.segmentation.domain.TaskRequest
import ru.unet_app.segmentation.domain.TaskStatus
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class FileTaskRepositoryTest {
    @get:Rule val folder = TemporaryFolder()
    private val request = TaskRequest("task", "source", Backend.LITERT)

    @Test
    fun `invalid transitions and repeated reservation leave state unchanged`() = runTest {
        val repository = repository(folder.root)
        assertTrue(repository.reserve(request))
        val starting = repository.task.value
        assertFalse(repository.reserve(request.copy(id = "other")))
        assertFalse(repository.running("other"))
        repository.progress(request.id, Progress(Stage.SEGMENTING, 1, 4))
        repository.finish("other", TaskStatus.FAILED)
        repository.requestCancellation("other")
        assertEquals(starting, repository.task.value)
        assertTrue(repository.running(request.id))
        assertFalse(repository.running(request.id))
        repository.requestCancellation(request.id)
        var published = false
        assertFalse(repository.publish(request.id) {
            published = true
            "output"
        })
        assertFalse(published)
        assertEquals(TaskStatus.STOPPING, repository.task.value?.status)
    }

    @Test
    fun `json round trip preserves optional fields and recovery`() = runTest {
        val repository = repository(folder.root)
        repository.reserve(request)
        val restoredActive = repository(folder.root)
        restoredActive.initialize()
        assertEquals(TaskStatus.INTERRUPTED, restoredActive.task.value?.status)
        assertNull(restoredActive.task.value?.progress?.remainingMs)
        val recovered = restoredActive.task.value
        restoredActive.initialize()
        assertEquals(recovered, restoredActive.task.value)

        assertTrue(repository.running(request.id))
        repository.progress(request.id, Progress(Stage.SEGMENTING, 3, 4, 15))
        assertTrue(repository.publish(request.id) { "output" })
        val restoredSuccess = repository(folder.root)
        restoredSuccess.initialize()
        assertEquals(repository.task.value, restoredSuccess.task.value)
        assertEquals("output", restoredSuccess.task.value?.outputPath)
        assertNull(restoredSuccess.task.value?.error)

        repository.reserve(request.copy(id = "failed"))
        repository.finish("failed", TaskStatus.FAILED, "write failed")
        val restoredFailure = repository(folder.root)
        restoredFailure.initialize()
        assertEquals(repository.task.value, restoredFailure.task.value)
    }

    @Test
    fun `write failure does not publish new state`() = runTest {
        val repository = repository(folder.root)
        repository.reserve(request)
        val previous = repository.task.value
        // AtomicFile writes to baseName.new: a nonempty directory prevents opening it.
        val blocked = File(folder.root, "segmentation-task.json.new")
        assertTrue(blocked.mkdir())
        File(blocked, "blocker").writeText("block")
        try {
            repository.running(request.id)
            fail("Expected write failure")
        } catch (_: java.io.IOException) {
            assertEquals(previous, repository.task.value)
        }
        val persisted = File(folder.root, "segmentation-task.json").readText()
        assertTrue(persisted.contains("STARTING"))
    }

    @Test
    fun `publication holds mutex until action and state commit complete`() = runTest {
        val repository = repository(folder.root)
        repository.reserve(request)
        repository.running(request.id)
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val cancellationAttempted = CompletableDeferred<Unit>()
        val publication = async {
            repository.publish(request.id) {
                entered.complete(Unit)
                release.await()
                assertEquals(TaskStatus.RUNNING, repository.task.value?.status)
                "output"
            }
        }
        entered.await()
        val cancellation = async {
            cancellationAttempted.complete(Unit)
            repository.requestCancellation(request.id)
        }
        cancellationAttempted.await()
        assertFalse(cancellation.isCompleted)
        release.complete(Unit)
        assertTrue(publication.await())
        cancellation.await()
        assertEquals(TaskStatus.SUCCEEDED, repository.task.value?.status)
    }

    private fun repository(directory: File): FileTaskRepository {
        val context = mockk<Context>()
        every { context.filesDir } returns directory
        return FileTaskRepository(context)
    }
}
