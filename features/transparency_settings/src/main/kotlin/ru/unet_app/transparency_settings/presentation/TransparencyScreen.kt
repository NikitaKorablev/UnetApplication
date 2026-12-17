package ru.unet_app.transparency_settings.presentation

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.unet_app.core.ui.UnetButton
import ru.unet_app.core.ui.UnetButtonStyle
import ru.unet_app.core.ui.UnetColors
import ru.unet_app.core.ui.UnetSpacing
import ru.unet_app.core.ui.UnetSurfaceCard
import ru.unet_app.model.PredictedClasses
import ru.unet_app.model.processingTimeText
import ru.unet_app.transparency_settings.R

private const val PERCENT_SCALE = 100
private const val BYTES_PER_MEGABYTE = 1024 * 1024
private const val PREVIEW_ASPECT_RATIO = 1.4f
private const val INLINE_PREVIEW_ASPECT_RATIO = 1.33f

private val SLIDER_ROW_HEIGHT = 24.dp
private val SLIDER_TRACK_HEIGHT = 4.dp
private val SLIDER_TRACK_CORNER = 2.dp
private val SLIDER_THUMB_SIZE = 14.dp

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun CompactSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Slider(
        value = value,
        onValueChange = onValueChange,
        valueRange = 0f..1f,
        modifier = modifier.height(SLIDER_ROW_HEIGHT),
        thumb = {
            Box(
                Modifier
                    .size(SLIDER_THUMB_SIZE)
                    .clip(CircleShape)
                    .background(UnetColors.primary),
            )
        },
        track = {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(SLIDER_TRACK_HEIGHT)
                    .clip(RoundedCornerShape(SLIDER_TRACK_CORNER))
                    .background(UnetColors.outline),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(value)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(SLIDER_TRACK_CORNER))
                        .background(UnetColors.primary),
                )
            }
        },
    )
}

@Composable
@Suppress("LongMethod") // The LazyColumn keeps screen sections in their visual order.
fun TransparencyScreen(
    viewModel: TransparencyViewModel,
    resultPath: String,
    onBack: () -> Unit,
    onOpenFullscreen: (String, String) -> Unit,
) {
    val context = LocalContext.current
    val state by viewModel.transparencyState.collectAsState()
    val preview by viewModel.preview.collectAsState()
    val loading by viewModel.isLoading.collectAsState()
    val saving by viewModel.isSaving.collectAsState()
    val error by viewModel.error.collectAsState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(resultPath) {
        viewModel.loadData(
            bitmapPaths = ArrayList(PredictedClasses.entries.map { "${resultPath}/${it.fileName}_prediction.png" }),
            bitmapArray = null,
            resultPath = resultPath,
        )
    }

    val transparencyByClass = remember(state) {
        mapOf(
            PredictedClasses.MITOCHONDRIA to state.mitochondria,
            PredictedClasses.PSD to state.psd,
            PredictedClasses.MITOCHONDRIAL_BOUNDARIES to state.mitochondrialBoundaries,
            PredictedClasses.VESICLES to state.vesicles,
            PredictedClasses.AXON to state.axon,
            PredictedClasses.BOUNDARIES to state.boundaries,
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(UnetColors.background)
            .systemBarsPadding(),
        contentPadding = PaddingValues(UnetSpacing.medium),
        verticalArrangement = Arrangement.spacedBy(UnetSpacing.small),
    ) {
        item("transparency-header") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(UnetSpacing.small),
            ) {
                UnetButton("Назад", onBack, style = UnetButtonStyle(secondary = true))
                Text("Прозрачность слоёв", style = MaterialTheme.typography.titleLarge)
            }
        }
        item("composite-preview") {
            UnetSurfaceCard(Modifier.fillMaxWidth()) {
                Text("Предпросмотр композита", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(UnetSpacing.small))
                when {
                    loading -> Row(
                        Modifier.fillMaxWidth().aspectRatio(PREVIEW_ASPECT_RATIO),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) { CircularProgressIndicator() }
                    preview != null -> Image(
                        bitmap = preview!!.asImageBitmap(),
                        contentDescription = "Предпросмотр объединённой маски",
                        modifier = Modifier.fillMaxWidth().aspectRatio(PREVIEW_ASPECT_RATIO),
                        contentScale = ContentScale.Fit,
                    )
                    else -> Text(
                        "Предпросмотр недоступен",
                        color = UnetColors.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
                if (preview != null) {
                    Spacer(Modifier.height(UnetSpacing.xSmall))
                    UnetButton(
                        "Увеличить",
                        onClick = { onOpenFullscreen("${resultPath}/united_mask.png", "Композит") },
                        style = UnetButtonStyle(secondary = true),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        item("transparency-controls") {
            UnetSurfaceCard(Modifier.fillMaxWidth()) {
                Text("Непрозрачность классов", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(UnetSpacing.xSmall))
                PredictedClasses.entries.forEach { type ->
                    Column {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(type.displayName, style = MaterialTheme.typography.bodyMedium)
                        }
                        CompactSlider(
                            value = transparencyByClass[type]!!,
                            onValueChange = { value ->
                                viewModel.updateTransparency(type, (value * PERCENT_SCALE).toInt())
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
        item("result-metadata") {
            val metadata by viewModel.metadata.collectAsState()
            metadata?.let {
                UnetSurfaceCard(Modifier.fillMaxWidth()) {
                    Text("Разрешение: ${it.width} × ${it.height}")
                    Text(processingTimeText(it.processingTimeMs))
                    Text("Использование памяти: ${it.memoryUsageBytes / BYTES_PER_MEGABYTE} МБ")
                }
            }
        }
        error?.let { message -> item("transparency-error") { Text(message, color = UnetColors.destructive) } }
        item("transparency-actions") {
            Column(verticalArrangement = Arrangement.spacedBy(UnetSpacing.xSmall)) {
                UnetButton(
                    text = if (saving) "Сохранение…" else "Сохранить композит",
                    onClick = {
                        scope.launch {
                            if (viewModel.savePreviewImageAsync()) {
                                Toast.makeText(context, "Композит сохранён", Toast.LENGTH_SHORT).show()
                                onBack()
                            }
                        }
                    },
                    enabled = preview != null && !saving && !loading,
                    modifier = Modifier.fillMaxWidth(),
                )
                UnetButton(
                    "Экспорт результата",
                    onClick = { Toast.makeText(context, "Пока не реализовано", Toast.LENGTH_SHORT).show() },
                    style = UnetButtonStyle(secondary = true),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
@Suppress("LongMethod") // Inline controls keep the preview, layer list and actions together.
fun TransparencyInlineControls(
    viewModel: TransparencyViewModel,
    resultPath: String,
    onOpenMask: (String) -> Unit,
) {
    val context = LocalContext.current
    val state by viewModel.transparencyState.collectAsState()
    val preview by viewModel.preview.collectAsState()
    val loading by viewModel.isLoading.collectAsState()
    val error by viewModel.error.collectAsState()

    LaunchedEffect(resultPath) {
        viewModel.loadData(
            bitmapPaths = ArrayList(PredictedClasses.entries.map { "${resultPath}/${it.fileName}_prediction.png" }),
            bitmapArray = null,
            resultPath = resultPath,
        )
    }

    val transparencyByClass = remember(state) {
        mapOf(
            PredictedClasses.MITOCHONDRIA to state.mitochondria,
            PredictedClasses.PSD to state.psd,
            PredictedClasses.MITOCHONDRIAL_BOUNDARIES to state.mitochondrialBoundaries,
            PredictedClasses.VESICLES to state.vesicles,
            PredictedClasses.AXON to state.axon,
            PredictedClasses.BOUNDARIES to state.boundaries,
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(UnetSpacing.small)) {
        when {
            loading -> Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(INLINE_PREVIEW_ASPECT_RATIO),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) { CircularProgressIndicator() }
            preview != null -> Image(
                bitmap = preview!!.asImageBitmap(),
                contentDescription = "Объединённая маска микроснимка",
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(INLINE_PREVIEW_ASPECT_RATIO)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClickLabel = stringResource(R.string.open_saved_mask), role = Role.Button) {
                        onOpenMask(resultPath)
                    },
                contentScale = ContentScale.Fit,
            )
            else -> Text(
                "Предпросмотр недоступен",
                color = UnetColors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        error?.let { Text(it, color = UnetColors.destructive, style = MaterialTheme.typography.bodySmall) }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Слои сегментации", style = MaterialTheme.typography.titleMedium)
            Text(
                "6 классов",
                color = UnetColors.textTertiary,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        PredictedClasses.entries.forEach { type ->
            val alpha = transparencyByClass.getValue(type)
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(UnetColors.primary)
                            .toggleable(
                                value = true,
                                role = Role.Checkbox,
                                onValueChange = {
                                    Toast.makeText(context, "Пока не реализовано", Toast.LENGTH_SHORT).show()
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("✓", color = UnetColors.surface, style = MaterialTheme.typography.labelSmall)
                    }
                    Box(Modifier.size(8.dp).clip(CircleShape).background(classColor(type)))
                    Text(type.displayName, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                }
                CompactSlider(
                    value = alpha,
                    onValueChange = { value ->
                        viewModel.updateTransparency(type, (value * PERCENT_SCALE).toInt())
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

private fun classColor(type: PredictedClasses) = when (type) {
    PredictedClasses.MITOCHONDRIA -> UnetColors.classMitochondria
    PredictedClasses.PSD -> UnetColors.classPsd
    PredictedClasses.VESICLES -> UnetColors.classVesicles
    PredictedClasses.AXON -> UnetColors.classAxon
    PredictedClasses.BOUNDARIES -> UnetColors.classCellBoundaries
    PredictedClasses.MITOCHONDRIAL_BOUNDARIES -> UnetColors.classMitochondriaBoundaries
}

private val PredictedClasses.fileName: String
    get() = when (this) {
        PredictedClasses.MITOCHONDRIA -> "mitochondria"
        PredictedClasses.PSD -> "PSD"
        PredictedClasses.MITOCHONDRIAL_BOUNDARIES -> "mitochondrial_boundaries"
        PredictedClasses.VESICLES -> "vesicles"
        PredictedClasses.AXON -> "axon"
        PredictedClasses.BOUNDARIES -> "boundaries"
    }

private val PredictedClasses.displayName: String
    get() = when (this) {
        PredictedClasses.MITOCHONDRIA -> "Митохондрии"
        PredictedClasses.PSD -> "PSD"
        PredictedClasses.MITOCHONDRIAL_BOUNDARIES -> "Границы митохондрий"
        PredictedClasses.VESICLES -> "Везикулы"
        PredictedClasses.AXON -> "Аксон"
        PredictedClasses.BOUNDARIES -> "Границы клеток"
    }
