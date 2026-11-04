package ru.unet_app.segmentation.service

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import ru.unet_app.segmentation.domain.SegmentationResultStore
import ru.unet_app.segmentation.domain.MonotonicClock
import ru.unet_app.segmentation.domain.SegmentationRunner
import ru.unet_app.segmentation.domain.SegmentationTaskRepository
import ru.unet_app.segmentation.domain.TaskStatus
import java.util.concurrent.Executors
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

@AndroidEntryPoint
class SegmentationService : Service() {
    @Inject lateinit var repository: SegmentationTaskRepository
    @Inject lateinit var runner: SegmentationRunner
    @Inject lateinit var results: SegmentationResultStore
    private val lifecycle = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val modelDispatcher = Executors.newSingleThreadExecutor {
        runnable -> Thread(runnable, "segmentation-model")
    }.asCoroutineDispatcher()
    private lateinit var controller: SegmentationExecutionController
    private lateinit var notifications: SegmentationNotifications
    private lateinit var wakeLock: PowerManager.WakeLock
    private var latestStartId = 0
    private var timedOut = false

    override fun onCreate() {
        super.onCreate()
        notifications = SegmentationNotifications(this)
        controller = SegmentationExecutionController(
            repository, runner, results, modelDispatcher,
            MonotonicClock { SystemClock.elapsedRealtime() },
        )
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "$packageName:segmentation"
            ).apply { setReferenceCounted(false) }
        lifecycle.launch {
            repository.initialize()
            repository.task.collect { task -> if (task != null) notifications.update(task) }
        }
    }

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        latestStartId = startId
        val id = intent?.getStringExtra(TASK_ID)
        if (id == null) {
            if (controller.activeId == null) stopSelfResult(startId)
            return START_NOT_STICKY
        }
        if (intent.action == CANCEL) {
            lifecycle.launch { repository.requestCancellation(id); controller.cancel(id) }
            return START_NOT_STICKY
        }
        if (intent.action != START || timedOut) return START_NOT_STICKY

        try {
            val notification = notifications.build(repository.task.value)
            if (Build.VERSION.SDK_INT >= 29) {
                val serviceType = if (Build.VERSION.SDK_INT >= 35)
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
                else ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC

                startForeground(
                    SegmentationNotifications.ID,
                    notification,
                    serviceType
                )
            }
            else startForeground(SegmentationNotifications.ID, notification)
        } catch (failure: Exception) {
            lifecycle.launch {
                repository.finish(id, TaskStatus.FAILED, failure.message)
                stopSelfResult(startId)
            }
            return START_NOT_STICKY
        }

        lifecycle.launch {
            repository.initialize()
            if (controller.activeId == id) return@launch
            controller.job?.join() // Only final cleanup can still be finishing; there is no task queue.
            val task = repository.task.value
            if (task?.request?.id != id || !task.active) {
                if (controller.activeId == null) {
                    stopForeground(STOP_FOREGROUND_DETACH)
                    stopSelfResult(latestStartId)
                }
                return@launch
            }
            wakeLock.acquire(10 * 60 * 1000L)
            val renewal = launch {
                while (isActive) {
                    delay((5 * 60 * 1000L).milliseconds)
                    wakeLock.acquire(10 * 60 * 1000L)
                }
            }
            controller.start(task.request) {
                lifecycle.launch {
                    renewal.cancel()
                    if (wakeLock.isHeld) wakeLock.release()
                    if (repository.task.value?.active != true) {
                        stopForeground(STOP_FOREGROUND_DETACH)
                        repository.task.value?.let(notifications::update)
                        stopSelfResult(latestStartId)
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        timedOut = true
        controller.activeId?.let(controller::cancel)
        // Never block the system callback waiting for a native prediction.
        // See docs/issues.md ISSUE-002.
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        controller.close()
        controller.job?.invokeOnCompletion { modelDispatcher.close() } ?: modelDispatcher.close()
        lifecycle.cancel()
        if (wakeLock.isHeld) wakeLock.release()
        super.onDestroy()
    }

    companion object {
        const val START = "ru.unet_app.segmentation.START"
        const val CANCEL = "ru.unet_app.segmentation.CANCEL"
        const val TASK_ID = "segmentation_task_id"
    }
}
