package ru.unet_app.segmentation.service

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.unet_app.segmentation.domain.MonotonicClock
import ru.unet_app.segmentation.domain.Progress
import ru.unet_app.segmentation.domain.SegmentationResultStore
import ru.unet_app.segmentation.domain.SegmentationRunner
import ru.unet_app.segmentation.domain.SegmentationTaskRepository
import ru.unet_app.segmentation.domain.Stage
import ru.unet_app.segmentation.domain.TaskRequest
import ru.unet_app.segmentation.domain.TaskStatus

/** Owns a single structured job. The supplied dispatcher is thread-confined for model lifecycle calls. */
class SegmentationExecutionController(
    private val repository: SegmentationTaskRepository,
    private val runner: SegmentationRunner,
    private val results: SegmentationResultStore,
    dispatcher: CoroutineDispatcher,
    private val clock: MonotonicClock,
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    var job: Job? = null
        private set
    var activeId: String? = null
        private set

    @Suppress("CyclomaticComplexMethod", "TooGenericExceptionCaught")
    fun start(request: TaskRequest, onFinished: () -> Unit): Boolean {
        if (job?.isCompleted == false) return false
        activeId = request.id
        job = scope.launch {
            var status = TaskStatus.CANCELLED
            var error: String? = null
            var lastWrite = 0L
            var lastStage: Stage? = null
            try {
                val started = clock.nowMs()
                if (repository.running(request.id)) {
                    runner.run(request) { progress ->
                        currentCoroutineContext().ensureActive()
                        val now = System.nanoTime() / NANOSECONDS_PER_MILLISECOND
                        if (progress.stage != lastStage
                            || now - lastWrite >= PROGRESS_UPDATE_INTERVAL_MS
                            || progress.completed == progress.total) {
                            repository.progress(request.id, progress)
                            lastWrite = now; lastStage = progress.stage
                        }
                    }
                    currentCoroutineContext().ensureActive()

                    // Publication cannot be half-cancelled
                    // between rename and task state commit.
                    withContext(NonCancellable) {
                        if (repository.publish(request.id) {
                            val output = results.publish(request.id)
                            results.cleanup(request.id)
                            // Includes runner resource closure, PNGs, publication and cleanup.
                            // Final metadata and task-state writes are outside the measurement.
                            val totalTimeMs = (clock.nowMs() - started).coerceAtLeast(0)
                            results.finalizeTiming(request.id, totalTimeMs)
                            output
                        }) status = TaskStatus.SUCCEEDED
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                status = TaskStatus.FAILED
                error = failure.message ?: "Ошибка сегментации"
            } finally {
                withContext(NonCancellable) {
                    try { results.cleanup(request.id) }
                    catch (cleanupError: Exception) {
                        if (error == null) error = cleanupError.message
                    }

                    try { repository.finish(request.id, status, error) }
                    finally { activeId = null; onFinished() }
                }
            }
        }
        return true
    }
    fun cancel(id: String) { if (activeId == id) job?.cancel() }
    fun close() { scope.cancel() }

    private companion object {
        const val NANOSECONDS_PER_MILLISECOND = 1_000_000
        const val PROGRESS_UPDATE_INTERVAL_MS = 1000
    }
}
