package ru.unet_app.unetclass.presentation

import android.graphics.BitmapFactory
import android.widget.Toast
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
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
@Suppress("LongMethod", "CyclomaticComplexMethod")
internal fun HomeScreen(
    viewModel: MainViewModel,
    errorMessage: String?,
    actions: HomeScreenActions,
    onOpenDetails: (PredictionHistoryItem) -> Unit,
) {
    val bitmap by viewModel.bitmap.collectAsState()
    val usePyTorch by viewModel.usePyTorch.collectAsState()
    val task by viewModel.task.collectAsState(initial = null)
    val canSelectImage by viewModel.buttonsStateManager.selectImageButtonIsEnabled.collectAsState()
    val canRunSegmentation by viewModel.buttonsStateManager.predictButtonsIsEnabled.collectAsState()
    val selectedHistoryItem by viewModel.selectedHistoryItem.collectAsState()
    val historyState by viewModel.historyScreenState.collectAsState()
    val activeTask = task?.active == true
    val context = LocalContext.current
    val isReadyForAnalysis = bitmap != null && selectedHistoryItem == null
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
        item(key = "screen-header") {
            Column(verticalArrangement = Arrangement.spacedBy(UnetSpacing.xSmall)) {
                Text("UNETCLASS / LAB", style = MaterialTheme.typography.labelSmall, color = UnetColors.textSecondary)
                Text("Новый анализ", style = MaterialTheme.typography.titleLarge)
            }
        }

        if (bitmap == null) {
            item(key = "welcome") {
                Column(verticalArrangement = Arrangement.spacedBy(UnetSpacing.xSmall)) {
                    Text("Начните со снимка", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Добавьте микроснимок, чтобы выделить клеточные структуры с помощью U-Net.",
                        color = UnetColors.textSecondary,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        } else {
            item(key = "ready-heading") {
                Column(verticalArrangement = Arrangement.spacedBy(UnetSpacing.xSmall)) {
                    Text(
                        if (isReadyForAnalysis) "Снимок готов к анализу" else "Результат из истории",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = if (isReadyForAnalysis) {
                            "Проверьте изображение и выберите модель сегментации."
                        } else {
                            "Откройте результат из списка последних анализов."
                        },
                        color = UnetColors.textSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        item(key = "image-preview") {
            UnetSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                if (bitmap == null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(112.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(UnetColors.background),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            "Ваш микроснимок",
                            style = MaterialTheme.typography.bodyMedium,
                            color = UnetColors.textSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    Image(
                        bitmap = bitmap!!.asImageBitmap(),
                        contentDescription = if (isReadyForAnalysis) {
                            "Предпросмотр выбранного изображения"
                        } else {
                            "Предпросмотр результата из истории"
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(PREVIEW_ASPECT_RATIO)
                            .clip(RoundedCornerShape(10.dp))
                            .background(UnetColors.background),
                        contentScale = ContentScale.Fit,
                    )
                }
                Spacer(Modifier.height(UnetSpacing.small))
                if (bitmap == null) {
                    Text(
                        "Выберите изображение из галереи или файлов устройства.",
                        color = UnetColors.textSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    UnetButton(
                        "Выбрать изображение",
                        actions.onPickImage,
                        enabled = canSelectImage,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(UnetSpacing.xSmall))
                    UnetButton(
                        "Открыть демо-снимок",
                        onClick = { Toast.makeText(context, "Пока не реализовано", Toast.LENGTH_SHORT).show() },
                        secondary = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "Не менее 256 × 256 пикселей",
                        color = UnetColors.textTertiary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(UnetSpacing.xSmall)) {
                            Text(
                                if (isReadyForAnalysis) "Микроснимок" else selectedHistoryItem?.timestamp.orEmpty(),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                "${bitmap!!.width} × ${bitmap!!.height} px",
                                color = UnetColors.textSecondary,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        UnetButton(
                            "Заменить",
                            actions.onPickImage,
                            enabled = canSelectImage,
                            secondary = true,
                        )
                    }
                }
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
                        onClick = actions.onDismissError,
                        secondary = true,
                    )
                }
            }
        }

        if (bitmap == null) {
            item(key = "privacy") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(UnetSpacing.small),
                ) {
                    Text("●", color = UnetColors.primary)
                    Text(
                        "Обработка на устройстве. Изображение не отправляется в облако.",
                        color = UnetColors.textSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            item(key = "what-next") {
                Column(verticalArrangement = Arrangement.spacedBy(UnetSpacing.xSmall)) {
                    Text("Что дальше", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "После выбора снимка вы сможете проверить его и запустить сегментацию.",
                        color = UnetColors.textSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        if (isReadyForAnalysis) item(key = "model-selector") {
            UnetSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Text("Модель сегментации", style = MaterialTheme.typography.titleSmall)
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

        if (isReadyForAnalysis) item(key = "main-actions") {
            Column(verticalArrangement = Arrangement.spacedBy(UnetSpacing.xSmall)) {
                UnetButton(
                    text = "Начать сегментацию",
                    onClick = actions.onRunSegmentation,
                    enabled = canRunSegmentation,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Обработка на устройстве",
                    color = UnetColors.textSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        task?.takeIf { it.active || dismissedTaskId != it.request.id }?.let { currentTask ->
            item(key = "task-${currentTask.request.id}") {
                TaskStatusPanel(
                    task = currentTask,
                    onCancel = actions.onCancelTask,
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
                Text("Последние результаты", style = MaterialTheme.typography.titleMedium)
                TextButton(
                    onClick = actions.onClearHistory,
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
                    UnetButton("Повторить", actions.onRefreshHistory, secondary = true)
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
    val thumbnail by produceState<android.graphics.Bitmap?>(initialValue = null, item.outputPath) {
        value = withContext(Dispatchers.IO) {
            val file = File(item.outputPath, "united_mask.png")
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            var sampleSize = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sampleSize > THUMBNAIL_MAX_DIMENSION) {
                sampleSize *= 2
            }
            BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sampleSize })
        }
    }
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) UnetColors.primary else UnetColors.outline,
        ),
        colors = CardDefaults.cardColors(containerColor = UnetColors.surface),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(UnetSpacing.small),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(UnetSpacing.small),
        ) {
            thumbnail?.let {
                Image(
                    bitmap = it.asImageBitmap(),
                    contentDescription = "Миниатюра результата ${item.timestamp}",
                    modifier = Modifier.size(52.dp).clip(RoundedCornerShape(8.dp)),
                    contentScale = ContentScale.Crop,
                )
            } ?: Spacer(Modifier.size(52.dp).clip(RoundedCornerShape(8.dp)).background(UnetColors.background))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(UnetSpacing.xSmall)) {
                Text(item.timestamp, style = MaterialTheme.typography.titleSmall)
                Text("Сегментация завершена", color = UnetColors.primary, style = MaterialTheme.typography.bodySmall)
                Text(
                    "${item.imageWidth} × ${item.imageHeight} · ${processingTimeText(item.executionTime)}",
                    color = UnetColors.textSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Text("›", color = UnetColors.textSecondary, style = MaterialTheme.typography.titleLarge)
        }
    }
}

private const val PREVIEW_ASPECT_RATIO = 1.42f
private const val THUMBNAIL_MAX_DIMENSION = 128
