package ru.unet_app.unetclass.presentation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ru.unet_app.core.ui.EmptyState
import ru.unet_app.core.ui.UnetButton
import ru.unet_app.core.ui.UnetColors
import ru.unet_app.core.ui.UnetSpacing
import ru.unet_app.core.ui.UnetSurfaceCard
import ru.unet_app.datastore.data.PredictionHistoryItem
import ru.unet_app.model.processingTimeText
import ru.unet_app.unetclass.presentation.viewmodel.MainViewModel

@Composable
internal fun HomeScreen(
    viewModel: MainViewModel,
    errorMessage: String?,
    onPickImage: () -> Unit,
    onDismissError: () -> Unit,
    onCancelTask: () -> Unit,
    onRunSegmentation: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDetails: (PredictionHistoryItem) -> Unit,
    onRefreshHistory: () -> Unit,
    onClearHistory: () -> Unit,
) {
    val bitmap by viewModel.bitmap.collectAsState()
    val usePyTorch by viewModel.usePyTorch.collectAsState()
    val task by viewModel.task.collectAsState(initial = null)
    val canSelectImage by viewModel.buttonsStateManager.selectImageButtonIsEnabled.collectAsState()
    val canRunSegmentation by viewModel.buttonsStateManager.predictButtonsIsEnabled.collectAsState()
    val canOpenSettings by viewModel.buttonsStateManager.settingsButtonIsEnabled.collectAsState()
    val selectedHistoryItem by viewModel.selectedHistoryItem.collectAsState()
    val historyState by viewModel.historyScreenState.collectAsState()
    val activeTask = task?.active == true
    var dismissedTaskId by rememberSaveable { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(UnetColors.background),
        contentPadding = PaddingValues(
            horizontal = UnetSpacing.medium,
            vertical = UnetSpacing.small,
        ),
        verticalArrangement = Arrangement.spacedBy(UnetSpacing.small),
    ) {
        item(key = "image-preview") {
            UnetSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Text("Изображение", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(UnetSpacing.small))
                if (bitmap == null) {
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
                        bitmap = bitmap!!.asImageBitmap(),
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
        }

        item(key = "model-selector") {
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
        }

        item(key = "main-actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(UnetSpacing.small),
            ) {
                UnetButton(
                    text = "Начать разметку",
                    onClick = onRunSegmentation,
                    enabled = canRunSegmentation,
                    modifier = Modifier.weight(1f),
                )
                UnetButton(
                    text = "Прозрачность",
                    onClick = onOpenSettings,
                    enabled = canOpenSettings,
                    secondary = true,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        task?.takeIf { it.active || dismissedTaskId != it.request.id }?.let { currentTask ->
            item(key = "task-${currentTask.request.id}") {
                TaskStatusPanel(
                    task = currentTask,
                    onCancel = onCancelTask,
                    onDismiss = { dismissedTaskId = currentTask.request.id },
                )
            }
        }

        item(key = "history-header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = UnetSpacing.small),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("История", style = MaterialTheme.typography.titleLarge)
                TextButton(
                    onClick = onClearHistory,
                    modifier = Modifier.semantics { contentDescription = "Очистить историю" },
                ) { Text("Очистить") }
            }
        }

        if (historyState.isLoading) {
            item(key = "history-loading") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(UnetSpacing.medium),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
        }

        historyState.errorMessage?.let { message ->
            item(key = "history-error") {
                UnetSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Text(message, color = UnetColors.destructive)
                    Spacer(Modifier.height(UnetSpacing.small))
                    UnetButton("Повторить", onRefreshHistory, secondary = true)
                }
            }
        }

        if (!historyState.isLoading && historyState.items.isEmpty() && historyState.errorMessage == null) {
            item(key = "history-empty") {
                UnetSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    EmptyState("История пуста", "Здесь появятся сохранённые результаты разметки")
                }
            }
        }

        items(historyState.items, key = { it.outputPath }) { item ->
            HistoryItemCard(
                item = item,
                selected = selectedHistoryItem?.outputPath == item.outputPath,
                onClick = { onOpenDetails(item) },
            )
        }
    }
}

@Composable
private fun HistoryItemCard(
    item: PredictionHistoryItem,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) UnetColors.primary else UnetColors.outline,
        ),
        colors = CardDefaults.cardColors(containerColor = UnetColors.surface),
    ) {
        Column(Modifier.padding(UnetSpacing.medium)) {
            Text(item.timestamp, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(UnetSpacing.xSmall))
            Text(processingTimeText(item.executionTime), style = MaterialTheme.typography.bodyMedium)
            Text(
                "${item.imageWidth} × ${item.imageHeight}",
                color = UnetColors.textSecondary,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
