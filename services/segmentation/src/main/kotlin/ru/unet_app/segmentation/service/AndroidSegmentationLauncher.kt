package ru.unet_app.segmentation.service

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import ru.unet_app.segmentation.domain.Backend
import ru.unet_app.segmentation.domain.LaunchResult
import ru.unet_app.segmentation.domain.SegmentationLauncher
import ru.unet_app.segmentation.domain.SegmentationTaskRepository
import ru.unet_app.segmentation.domain.TaskRequest
import ru.unet_app.segmentation.domain.TaskStatus
import java.util.UUID
import javax.inject.Inject

class AndroidSegmentationLauncher @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: SegmentationTaskRepository,
) : SegmentationLauncher {
    override suspend fun start(source: String, backend: Backend): LaunchResult {
        val request = TaskRequest(UUID.randomUUID().toString(), source, backend)
        if (!repository.reserve(request)) return LaunchResult.Busy
        return try {
            val intent = Intent(context, SegmentationService::class.java)
                .setAction(SegmentationService.START)
                .putExtra(SegmentationService.TASK_ID, request.id)

            ContextCompat.startForegroundService(context, intent)
            LaunchResult.Started(request.id)
        } catch (cancelled: CancellationException) {
            completeFailedLaunch(request, cancelled)
            throw cancelled
        } catch (failure: IllegalStateException) {
            failedLaunchResult(request, failure)
        } catch (failure: SecurityException) {
            failedLaunchResult(request, failure)
        }
    }

    private suspend fun failedLaunchResult(request: TaskRequest, failure: Exception): LaunchResult.Failed {
        completeFailedLaunch(request, failure)
        return LaunchResult.Failed(failure.message ?: "Не удалось запустить сервис")
    }

    private suspend fun completeFailedLaunch(request: TaskRequest, failure: Exception) {
        withContext(NonCancellable) {
            repository.finish(
                request.id,
                TaskStatus.FAILED,
                failure.message ?: "Не удалось запустить сервис",
            )
        }
    }

    override fun cancel(taskId: String) {
        val intent = Intent(context, SegmentationService::class.java)
            .setAction(SegmentationService.CANCEL)
            .putExtra(SegmentationService.TASK_ID, taskId)

        context.startService(intent)
    }
}
