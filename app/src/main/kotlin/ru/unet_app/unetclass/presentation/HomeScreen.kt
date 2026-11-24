package ru.unet_app.unetclass.presentation

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ru.unet_app.core.ui.UnetButton
import ru.unet_app.core.ui.UnetColors
import ru.unet_app.core.ui.UnetSpacing
import ru.unet_app.core.ui.UnetSurfaceCard
import ru.unet_app.unetclass.presentation.viewmodel.MainViewModel

@Composable
internal fun HomeScreen(
    viewModel: MainViewModel,
    errorMessage: String?,
    onPickImage: () -> Unit,
    onDismissError: () -> Unit,
    onCancelTask: () -> Unit,
) {
    val bitmap by viewModel.bitmap.collectAsState()
    val usePyTorch by viewModel.usePyTorch.collectAsState()
    val busy by viewModel.task.collectAsState(initial = null)
    val canSelectImage by viewModel.buttonsStateManager.selectImageButtonIsEnabled.collectAsState()
    val activeTask = busy?.active == true
    val selectedBitmap = bitmap
    var dismissedTaskId by rememberSaveable { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(UnetColors.background)
            .padding(horizontal = UnetSpacing.medium, vertical = UnetSpacing.small),
        verticalArrangement = Arrangement.spacedBy(UnetSpacing.small),
    ) {
        UnetSurfaceCard(modifier = Modifier.fillMaxWidth()) {
            Text("Изображение", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(UnetSpacing.small))
            if (selectedBitmap == null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.8f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(UnetColors.background),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        "Выберите снимок PNG или JPEG",
                        style = MaterialTheme.typography.bodyMedium,
                        color = UnetColors.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                Image(
                    bitmap = selectedBitmap.asImageBitmap(),
                    contentDescription = "Предпросмотр выбранного изображения",
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.8f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(UnetColors.background),
                    contentScale = ContentScale.Fit,
                )
            }
            Spacer(Modifier.height(UnetSpacing.small))
            UnetButton(
                text = "Выбрать изображение",
                onClick = onPickImage,
                enabled = canSelectImage,
                modifier = Modifier.fillMaxWidth(),
            )
            if (errorMessage != null) {
                Spacer(Modifier.height(UnetSpacing.small))
                Text(
                    text = errorMessage,
                    color = UnetColors.destructive,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = UnetSpacing.xSmall),
                )
                UnetButton(
                    text = "Закрыть сообщение",
                    onClick = onDismissError,
                    secondary = true,
                )
            }
        }

        UnetSurfaceCard(modifier = Modifier.fillMaxWidth()) {
            Text("Модель", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(UnetSpacing.xSmall))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(UnetSpacing.small),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = !usePyTorch,
                    onClick = { viewModel.setModelType(false) },
                    enabled = !activeTask,
                    label = { Text("LiteRT") },
                    modifier = Modifier.weight(1f),
                )
                FilterChip(
                    selected = usePyTorch,
                    onClick = { viewModel.setModelType(true) },
                    enabled = !activeTask,
                    label = { Text("PyTorch") },
                    modifier = Modifier.weight(1f),
                )
            }
            if (activeTask) {
                Text(
                    "Модель нельзя изменить во время разметки",
                    style = MaterialTheme.typography.bodySmall,
                    color = UnetColors.textSecondary,
                )
            }
        }

        busy?.takeIf { it.active || dismissedTaskId != it.request.id }?.let { task ->
            TaskStatusPanel(
                task = task,
                onCancel = onCancelTask,
                onDismiss = { dismissedTaskId = task.request.id },
            )
        }
    }
}
