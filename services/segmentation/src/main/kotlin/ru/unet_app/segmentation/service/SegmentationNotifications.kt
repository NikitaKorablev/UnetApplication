package ru.unet_app.segmentation.service

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import ru.unet_app.segmentation.domain.*

fun SegmentationTask.displayText(): String {
    if (status == TaskStatus.STOPPING) return "Остановка…"
    if (status == TaskStatus.SUCCEEDED) return "Разметка завершена"
    if (status == TaskStatus.CANCELLED) return "Разметка отменена"
    if (status == TaskStatus.FAILED || status == TaskStatus.INTERRUPTED)
        return error ?: "Обработка прервана"
    val stage = when (progress.stage) {
        Stage.PREPARING -> "Подготовка изображения"
        Stage.MODEL_LOADING -> "Загрузка модели"
        Stage.SEGMENTING -> "Разметка: ${progress.completed}/${progress.total} тайлов"
        Stage.ASSEMBLING -> "Сборка масок: ${progress.completed}/${progress.total} строк"
        Stage.SAVING -> "Сохранение результата"
    }
    return stage + (progress.remainingMs?.let { " · ещё ≈${(it + 999) / 1000} с инференса" } ?: "")
}

internal class SegmentationNotifications(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    init {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                CHANNEL,
                "Разметка изображений",
                NotificationManager.IMPORTANCE_LOW
            )

            manager.createNotificationChannel(channel)
        }
    }

    fun build(task: SegmentationTask?): Notification {
        val builder = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("UnetClass")
            .setContentText(task?.displayText() ?: "Подготовка разметки")
            .setOnlyAlertOnce(true)
            .setOngoing(task?.active != false)

        context.packageManager.getLaunchIntentForPackage(context.packageName)?.let { intent ->
            intent.putExtra(SegmentationService.TASK_ID, task?.request?.id)
            val pendingIntent = PendingIntent.getActivity(
                context,
                task?.request?.id.hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            builder.setContentIntent(pendingIntent)
        }

        if (task?.active == true) {
            if (task.status != TaskStatus.STOPPING) {
                val intent = Intent(context, SegmentationService::class.java)
                    .setAction(SegmentationService.CANCEL)
                    .putExtra(SegmentationService.TASK_ID, task.request.id)

                val pendingIntent = PendingIntent.getService(
                    context,
                    task.request.id.hashCode(),
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                builder.addAction(
                    android.R.drawable.ic_menu_close_clear_cancel,
                    "Отменить",
                    pendingIntent
                )
            }
            val progress = if (task.progress.total > 0)
                    (100 * task.progress.completed / task.progress.total).toInt() else 0

            builder.setProgress(100, progress, task.progress.total <= 0)
        } else if (task != null) builder.setAutoCancel(true)

        return builder.build()
    }

    fun update(task: SegmentationTask) {
        try { manager.notify(ID, build(task)) }
        catch (_: SecurityException) { /* Notifications denied by the user. */ }
    }

    companion object {
        const val ID = 7301;
        private const val CHANNEL = "segmentation"
    }
}
