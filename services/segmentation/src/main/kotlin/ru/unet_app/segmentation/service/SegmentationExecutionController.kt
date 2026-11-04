package ru.unet_app.segmentation.service

import kotlinx.coroutines.*
import ru.unet_app.segmentation.domain.*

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
                        val now = System.nanoTime() / 1_000_000
                        if (progress.stage != lastStage
                            || now - lastWrite >= 1000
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
}
