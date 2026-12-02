package ru.unet_app.unetclass.presentation

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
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
import ru.unet_app.core.ui.UnetButton
import ru.unet_app.core.ui.UnetButtonStyle
import ru.unet_app.core.ui.UnetColors
import ru.unet_app.core.ui.UnetSpacing
import ru.unet_app.core.ui.UnetSurfaceCard
import ru.unet_app.core.ui.UnetSurfaceCardStyle
import ru.unet_app.core.ui.UnetTextButton
import ru.unet_app.datastore.data.PredictionHistoryItem
import ru.unet_app.model.processingTimeText
import ru.unet_app.unetclass.presentation.viewmodel.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val READY_PREVIEW_ASPECT_RATIO = 1.473f
private const val THUMBNAIL_MAX_DIMENSION = 128

@Composable
@Suppress("LongMethod", "CyclomaticComplexMethod")
internal fun HomeScreen(
    viewModel: MainViewModel,
    errorMessage: String?,
    actions: HomeScreenActions,
    onOpenDetails: (PredictionHistoryItem) -> Unit,
) {
    val bitmap by viewModel.bitmap.collectAsState()
    val fileName by viewModel.fileName.collectAsState()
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
            .background(UnetColors.background)
            .systemBarsPadding(),
        contentPadding = PaddingValues(
            start = UnetSpacing.screenHorizontal,
            end = UnetSpacing.screenHorizontal,
            top = UnetSpacing.screenTop,
            bottom = UnetSpacing.screenBottom,
        ),
        verticalArrangement = Arrangement.spacedBy(UnetSpacing.medium),
    ) {
        item(key = "screen-header") {
            Column(verticalArrangement = Arrangement.spacedBy(UnetSpacing.xSmall)) {
                Text(
                    "UNETCLASS / LAB",
                    style = MaterialTheme.typography.labelSmall,
                    color = UnetColors.textSecondary,
                )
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
                            "Проверьте изображение и запустите сегментацию."
                        } else {
                            "Откройте результат из списка последних анализов."
                        },
                        color = UnetColors.textSecondary,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }

        item(key = "analysis-card") {
            if (bitmap == null) {
                EmptySelectionCard(
                    onSelectImage = actions.onPickImage,
                    onOpenDemo = { Toast.makeText(context, "Пока не реализовано", Toast.LENGTH_SHORT).show() },
                    canSelectImage = canSelectImage,
                )
            } else {
                ReadyAnalysisCard(
                    state = ReadyAnalysisState(
                        bitmap = bitmap!!,
                        fileName = fileName,
                        usePyTorch = usePyTorch,
                        canSelectImage = canSelectImage,
                        canRunSegmentation = canRunSegmentation,
                        activeTask = activeTask,
                        errorMessage = errorMessage,
                    ),
                    actions = ReadyAnalysisActions(
                        onReplaceImage = actions.onPickImage,
                        onUseTfLite = { viewModel.setModelType(false) },
                        onUsePyTorch = { viewModel.setModelType(true) },
                        onRunSegmentation = actions.onRunSegmentation,
                        onDismissError = actions.onDismissError,
                    ),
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

        if (bitmap == null) {
            item(key = "privacy") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(UnetColors.primary))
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

        if (!historyState.isLoading && historyState.items.isEmpty() && historyState.errorMessage == null) {
            item(key = "history-empty") {
                Column(verticalArrangement = Arrangement.spacedBy(UnetSpacing.xSmall)) {
                    Text("Последние результаты", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Здесь появятся ваши анализы.\nНачните с первого изображения.",
                        color = UnetColors.textTertiary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        } else {
            item(key = "history-header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(UnetSpacing.small),
                    ) {
                        Text("Последние результаты", style = MaterialTheme.typography.titleMedium)
                        Text(
                            historyCountText(historyState.items.size),
                            color = UnetColors.textTertiary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (historyState.items.isNotEmpty()) {
                        UnetTextButton(
                            text = "Очистить",
                            onClick = actions.onClearHistory,
                            color = UnetColors.destructive,
                        )
                    }
                }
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
                    UnetButton("Повторить", actions.onRefreshHistory, style = UnetButtonStyle(secondary = true))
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

        if (historyState.items.isNotEmpty()) {
            item(key = "history-hint") {
                Text(
                    "Нажмите на результат, чтобы открыть разметку.",
                    color = UnetColors.textTertiary,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun EmptySelectionCard(
    onSelectImage: () -> Unit,
    onOpenDemo: () -> Unit,
    canSelectImage: Boolean,
) {
    UnetSurfaceCard(
        modifier = Modifier.fillMaxWidth(),
        style = UnetSurfaceCardStyle(
            padding = UnetSpacing.cardPaddingLarge,
            contentSpacing = UnetSpacing.cardInner,
        ),
    ) {
        MicroscopyIcon(modifier = Modifier.align(Alignment.CenterHorizontally))
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(UnetSpacing.xSmall),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "Ваш микроснимок",
                style = MaterialTheme.typography.titleMedium,
                color = UnetColors.textPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                "Выберите изображение из галереи или файлов устройства.",
                color = UnetColors.textSecondary,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
        }
        UnetButton(
            "Выбрать изображение",
            onSelectImage,
            enabled = canSelectImage,
            modifier = Modifier.fillMaxWidth(),
        )
        UnetButton(
            "Открыть демо-снимок",
            onClick = onOpenDemo,
            style = UnetButtonStyle(secondary = true, height = 40.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            "Не менее 256 × 256 пикселей",
            color = UnetColors.textSecondary,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
    }
}

private data class ReadyAnalysisState(
    val bitmap: android.graphics.Bitmap,
    val fileName: String?,
    val usePyTorch: Boolean,
    val canSelectImage: Boolean,
    val canRunSegmentation: Boolean,
    val activeTask: Boolean,
    val errorMessage: String?,
)

private data class ReadyAnalysisActions(
    val onReplaceImage: () -> Unit,
    val onUseTfLite: () -> Unit,
    val onUsePyTorch: () -> Unit,
    val onRunSegmentation: () -> Unit,
    val onDismissError: () -> Unit,
)

@Composable
private fun ReadyAnalysisCard(
    state: ReadyAnalysisState,
    actions: ReadyAnalysisActions,
) {
    UnetSurfaceCard(
        modifier = Modifier.fillMaxWidth(),
        style = UnetSurfaceCardStyle(
            padding = UnetSpacing.cardPaddingSmall,
            contentSpacing = UnetSpacing.cardInner,
        ),
    ) {
        ReadyImage(state.bitmap)
        ReadyFileRow(
            bitmap = state.bitmap,
            fileName = state.fileName,
            onReplaceImage = actions.onReplaceImage,
            canReplaceImage = state.canSelectImage,
        )
        ReadyModelRow(
            usePyTorch = state.usePyTorch,
            activeTask = state.activeTask,
            onUseTfLite = actions.onUseTfLite,
            onUsePyTorch = actions.onUsePyTorch,
        )
        ReadyRunSection(
            canRunSegmentation = state.canRunSegmentation,
            activeTask = state.activeTask,
            errorMessage = state.errorMessage,
            onRunSegmentation = actions.onRunSegmentation,
            onDismissError = actions.onDismissError,
        )
    }
}

@Composable
private fun ReadyImage(bitmap: android.graphics.Bitmap) {
    Image(
        bitmap = bitmap.asImageBitmap(),
        contentDescription = "Предпросмотр выбранного изображения",
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(READY_PREVIEW_ASPECT_RATIO)
            .clip(RoundedCornerShape(14.dp))
            .background(UnetColors.imageBackground),
        contentScale = ContentScale.Fit,
    )
}

@Composable
private fun ReadyFileRow(
    bitmap: android.graphics.Bitmap,
    fileName: String?,
    onReplaceImage: () -> Unit,
    canReplaceImage: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(UnetSpacing.xSmall)) {
            Text(
                fileName ?: "Микроснимок",
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                "${bitmap.width} × ${bitmap.height} px",
                color = UnetColors.textSecondary,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        UnetButton(
            "Заменить",
            onReplaceImage,
            enabled = canReplaceImage,
            style = UnetButtonStyle(secondary = true, height = 38.dp),
        )
    }
}

@Composable
private fun ReadyModelRow(
    usePyTorch: Boolean,
    activeTask: Boolean,
    onUseTfLite: () -> Unit,
    onUsePyTorch: () -> Unit,
) {
    var modelMenuOpen by remember { mutableStateOf(false) }
    val modelName = if (usePyTorch) "U-Net · PyTorch" else "U-Net · TFLite"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !activeTask) { modelMenuOpen = true }
            .padding(vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(UnetSpacing.xSmall)) {
            Text(
                "Модель сегментации",
                color = UnetColors.textTertiary,
                style = MaterialTheme.typography.bodySmall,
            )
            Text(modelName, style = MaterialTheme.typography.titleSmall)
        }
        Text("›", color = UnetColors.textTertiary, style = MaterialTheme.typography.titleLarge)
        DropdownMenu(
            expanded = modelMenuOpen,
            onDismissRequest = { modelMenuOpen = false },
        ) {
            DropdownMenuItem(
                text = { Text("U-Net · TFLite") },
                onClick = {
                    onUseTfLite()
                    modelMenuOpen = false
                },
            )
            DropdownMenuItem(
                text = { Text("U-Net · PyTorch") },
                onClick = {
                    onUsePyTorch()
                    modelMenuOpen = false
                },
            )
        }
    }
}

@Composable
private fun ReadyRunSection(
    canRunSegmentation: Boolean,
    activeTask: Boolean,
    errorMessage: String?,
    onRunSegmentation: () -> Unit,
    onDismissError: () -> Unit,
) {
    UnetButton(
        "Начать сегментацию",
        onRunSegmentation,
        enabled = canRunSegmentation,
        modifier = Modifier.fillMaxWidth(),
    )
    Text(
        "Обработка на устройстве",
        color = UnetColors.textSecondary,
        style = MaterialTheme.typography.bodySmall,
    )
    if (activeTask) {
        Text(
            "Модель нельзя изменить во время разметки",
            style = MaterialTheme.typography.bodySmall,
            color = UnetColors.textSecondary,
        )
    }
    if (errorMessage != null) {
        Text(
            text = errorMessage,
            color = UnetColors.destructive,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.fillMaxWidth(),
        )
        UnetButton(
            text = "Закрыть сообщение",
            onClick = onDismissError,
            style = UnetButtonStyle(secondary = true),
        )
    }
}

@Composable
private fun MicroscopyIcon(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(68.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(UnetColors.iconBackground)
            .border(1.dp, UnetColors.iconBorder, RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(34.dp, 24.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(UnetColors.primary.copy(alpha = 0.08f)),
        )
        Box(Modifier.size(8.dp).clip(CircleShape).background(UnetColors.primary).align(Alignment.TopEnd))
        Box(Modifier.size(7.dp).clip(CircleShape).background(UnetColors.primary).align(Alignment.BottomEnd))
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
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) UnetColors.primary else UnetColors.outlineCard,
        ),
        colors = CardDefaults.cardColors(containerColor = UnetColors.surface),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp)
                .semantics { contentDescription = "Открыть результат" },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            thumbnail?.let {
                Image(
                    bitmap = it.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier.size(52.dp).clip(RoundedCornerShape(9.dp)),
                    contentScale = ContentScale.Crop,
                )
            } ?: Spacer(Modifier.size(52.dp).clip(RoundedCornerShape(9.dp)).background(UnetColors.imageBackground))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("united_mask.png", style = MaterialTheme.typography.titleSmall)
                Text(item.timestamp, color = UnetColors.textTertiary, style = MaterialTheme.typography.bodySmall)
                Text(
                    "Сегментация завершена",
                    color = UnetColors.primary,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Text("›", color = UnetColors.textTertiary, style = MaterialTheme.typography.titleLarge)
        }
    }
}

private const val RESULTS_HUNDREDS_MODULUS = 100
private const val RESULTS_TEENS_MIN = 11
private const val RESULTS_TEENS_MAX = 14
private const val RESULTS_TENS_MODULUS = 10
private const val RESULTS_SINGULAR_REMAINDER = 1
private const val RESULTS_PLURAL_MIN_REMAINDER = 2
private const val RESULTS_PLURAL_MAX_REMAINDER = 4

private fun historyCountText(count: Int): String = when {
    count % RESULTS_HUNDREDS_MODULUS in RESULTS_TEENS_MIN..RESULTS_TEENS_MAX -> "$count анализов"
    count % RESULTS_TENS_MODULUS == RESULTS_SINGULAR_REMAINDER -> "$count анализ"
    count % RESULTS_TENS_MODULUS in RESULTS_PLURAL_MIN_REMAINDER..RESULTS_PLURAL_MAX_REMAINDER -> "$count анализа"
    else -> "$count анализов"
}
