package ru.unet_app.unetclass.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ru.unet_app.core.ui.UnetButton
import ru.unet_app.core.ui.UnetColors
import ru.unet_app.core.ui.UnetSpacing
import ru.unet_app.core.ui.UnetSurfaceCard
import ru.unet_app.segmentation.domain.SegmentationTask
import ru.unet_app.segmentation.domain.TaskStatus
import ru.unet_app.segmentation.service.displayText

@Composable
internal fun TaskStatusPanel(
    task: SegmentationTask,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
) {
    val statusTitle = when (task.status) {
        TaskStatus.STARTING -> "Подготовка разметки"
        TaskStatus.RUNNING -> "Разметка выполняется"
        TaskStatus.STOPPING -> "Остановка разметки"
        TaskStatus.SUCCEEDED -> "Разметка завершена"
        TaskStatus.FAILED -> "Не удалось выполнить разметку"
        TaskStatus.CANCELLED -> "Разметка отменена"
        TaskStatus.INTERRUPTED -> "Разметка прервана"
    }

    UnetSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = statusTitle,
            style = MaterialTheme.typography.titleMedium,
            color = if (task.status == TaskStatus.FAILED || task.status == TaskStatus.INTERRUPTED) {
                UnetColors.destructive
            } else {
                UnetColors.textPrimary
            },
        )
        Spacer(Modifier.height(UnetSpacing.xSmall))
        Text(
            text = task.displayText(),
            style = MaterialTheme.typography.bodyMedium,
            color = UnetColors.textSecondary,
        )

        if (task.active) {
            Spacer(Modifier.height(UnetSpacing.small))
            if (task.progress.total > 0) {
                val progress = (task.progress.completed.toFloat() / task.progress.total)
                    .coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics {
                            contentDescription = "Ход разметки"
                            progressBarRangeInfo = androidx.compose.ui.semantics.ProgressBarRangeInfo(progress, 0f..1f)
                        },
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = "Подготовка разметки" },
                )
            }
            Spacer(Modifier.height(UnetSpacing.small))
            if (task.status == TaskStatus.STOPPING) {
                Text("Ожидание остановки…", style = MaterialTheme.typography.bodyMedium)
            } else {
                UnetButton(
                    text = "Отменить разметку",
                    onClick = onCancel,
                    secondary = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            task.error?.let { error ->
                Spacer(Modifier.height(UnetSpacing.xSmall))
                Text(error, color = UnetColors.destructive, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(UnetSpacing.small))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                UnetButton(
                    text = "Закрыть",
                    onClick = onDismiss,
                    secondary = true,
                )
            }
        }
    }
}
