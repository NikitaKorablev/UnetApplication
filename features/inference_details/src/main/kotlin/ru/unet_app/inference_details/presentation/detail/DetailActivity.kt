package ru.unet_app.inference_details.presentation.detail

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.unet_app.core.ui.EmptyState
import ru.unet_app.core.ui.UnetButton
import ru.unet_app.core.ui.UnetColors
import ru.unet_app.core.ui.UnetSpacing
import ru.unet_app.core.ui.UnetSurfaceCard
import ru.unet_app.datastore.data.ResultMetadataReader
import ru.unet_app.inference_details.presentation.fullscreen.FullscreenActivity
import ru.unet_app.model.ClassNames
import ru.unet_app.model.InferenceMetadata
import ru.unet_app.model.processingTimeText
import java.io.File

class DetailActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val predictionPath = intent.getStringExtra(EXTRA_PREDICTION_PATH)
        setContentView(ComposeView(this).apply {
            setContent {
                ru.unet_app.core.ui.UnetTheme {
                    ResultScreen(
                        predictionPath = predictionPath,
                        onBack = { finish() },
                        onOpenFullscreen = ::openFullscreen,
                    )
                }
            }
        })
    }

    private fun openFullscreen(item: DetailImageItem) {
        startActivity(Intent(this, FullscreenActivity::class.java).apply {
            putExtra("image_path", item.imagePath)
            putExtra("image_name", item.imageName)
        })
    }

    companion object {
        const val EXTRA_PREDICTION_PATH = "prediction_path"
    }
}

private data class ResultContent(
    val metadata: InferenceMetadata?,
    val images: List<DetailImageItem>,
    val metadataError: String?,
)

private data class ResultScreenState(
    val isLoading: Boolean = true,
    val content: ResultContent? = null,
    val errorMessage: String? = null,
)

private sealed interface PreviewState {
    data object Loading : PreviewState
    data class Loaded(val bitmap: Bitmap) : PreviewState
    data class Failed(val message: String) : PreviewState
}

@Composable
private fun ResultScreen(
    predictionPath: String?,
    onBack: () -> Unit,
    onOpenFullscreen: (DetailImageItem) -> Unit,
) {
    var screenState by remember(predictionPath) { mutableStateOf(ResultScreenState()) }
    val content = screenState.content
    var selectedImagePath by remember(predictionPath) { mutableStateOf<String?>(null) }
    val selectedImage = content?.images?.firstOrNull { it.imagePath == selectedImagePath }
        ?: content?.images?.firstOrNull()
    var previewState by remember(predictionPath) { mutableStateOf<PreviewState>(PreviewState.Loading) }
    val context = LocalContext.current

    LaunchedEffect(predictionPath) {
        if (predictionPath.isNullOrBlank()) {
            screenState = ResultScreenState(isLoading = false, errorMessage = "Путь к результату не задан")
        } else {
            screenState = ResultScreenState(isLoading = true)
            screenState = withContext(Dispatchers.IO) { loadResult(File(predictionPath)) }
            selectedImagePath = screenState.content?.images?.firstOrNull()?.imagePath
        }
    }

    LaunchedEffect(selectedImage?.imagePath) {
        if (selectedImage == null) {
            previewState = PreviewState.Failed("В каталоге нет изображений масок")
        } else {
            previewState = PreviewState.Loading
            previewState = try {
                val bitmap = withContext(Dispatchers.IO) { decodePreview(File(selectedImage.imagePath)) }
                PreviewState.Loaded(bitmap)
            } catch (error: Exception) {
                PreviewState.Failed(error.message ?: "Не удалось загрузить изображение")
            }
        }
    }

    val showNotImplemented = {
        Toast.makeText(context, "Пока не реализовано", Toast.LENGTH_SHORT).show()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(UnetColors.background)
            .padding(horizontal = UnetSpacing.medium),
        contentPadding = PaddingValues(vertical = UnetSpacing.medium),
        verticalArrangement = Arrangement.spacedBy(UnetSpacing.small),
    ) {
        item(key = "result-header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(UnetSpacing.small),
            ) {
                UnetButton("Назад", onBack, secondary = true)
                Text(
                    "Результат разметки",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                )
            }
        }

        if (screenState.isLoading) {
            item(key = "result-loading") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(UnetSpacing.large),
                    horizontalArrangement = Arrangement.Center,
                ) { CircularProgressIndicator() }
            }
        }

        screenState.errorMessage?.let { message ->
            item(key = "result-error") {
                UnetSurfaceCard(Modifier.fillMaxWidth()) {
                    Text(message, color = UnetColors.destructive)
                }
            }
        }

        content?.let { result ->
            item(key = "result-preview") {
                Card(
                    onClick = { selectedImage?.let(onOpenFullscreen) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    when (val preview = previewState) {
                        PreviewState.Loading -> Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1.4f),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) { CircularProgressIndicator() }
                        is PreviewState.Loaded -> Image(
                            bitmap = preview.bitmap.asImageBitmap(),
                            contentDescription = selectedImage?.let(::imageLabel),
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1.4f)
                                .clip(RoundedCornerShape(14.dp)),
                            contentScale = ContentScale.Fit,
                        )
                        is PreviewState.Failed -> Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1.4f)
                                .padding(UnetSpacing.medium),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(preview.message, color = UnetColors.destructive, textAlign = TextAlign.Center)
                        }
                    }
                }
            }

            result.metadataError?.let { message ->
                item(key = "metadata-error") {
                    Text(message, color = UnetColors.textSecondary, style = MaterialTheme.typography.bodyMedium)
                }
            }

            result.metadata?.let { metadata ->
                item(key = "metadata") {
                    UnetSurfaceCard(Modifier.fillMaxWidth()) {
                        Text("Сведения", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(UnetSpacing.small))
                        Text("Размер: ${metadata.width} × ${metadata.height}")
                        Text(processingTimeText(metadata.processingTimeMs))
                        Text("Память: ${metadata.memoryUsageBytes / (1024 * 1024)} МБ")
                    }
                }
            }

            item(key = "mask-mode") {
                UnetSurfaceCard(Modifier.fillMaxWidth()) {
                    Text("Отображение", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(UnetSpacing.small)) {
                        FilterChip(
                            selected = false,
                            onClick = showNotImplemented,
                            label = { Text("Оригинал") },
                        )
                        FilterChip(
                            selected = true,
                            onClick = showNotImplemented,
                            label = { Text("Маски") },
                        )
                    }
                }
            }

            item(key = "available-masks") {
                UnetSurfaceCard(Modifier.fillMaxWidth()) {
                    Text("Доступные маски", style = MaterialTheme.typography.titleMedium)
                    if (result.images.isEmpty()) {
                        EmptyState("Маски не найдены", "В каталоге результата нет изображений для просмотра")
                    } else {
                        Spacer(Modifier.height(UnetSpacing.xSmall))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(UnetSpacing.xSmall)) {
                            items(result.images, key = { it.imagePath }) { image ->
                                FilterChip(
                                    selected = image.imagePath == selectedImage?.imagePath,
                                    onClick = { selectedImagePath = image.imagePath },
                                    label = { Text(imageLabel(image)) },
                                )
                            }
                        }
                    }
                }
            }

            item(key = "class-visibility") {
                UnetSurfaceCard(Modifier.fillMaxWidth()) {
                    Text("Видимость классов", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(UnetSpacing.xSmall))
                    Column(verticalArrangement = Arrangement.spacedBy(UnetSpacing.xSmall)) {
                        ClassNames.NAMES.forEach { name ->
                            FilterChip(
                                selected = true,
                                onClick = showNotImplemented,
                                label = { Text(classLabel(name)) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun loadResult(directory: File): ResultScreenState {
    if (!directory.isDirectory) {
        return ResultScreenState(isLoading = false, errorMessage = "Каталог результата не найден")
    }
    val metadata = ResultMetadataReader.read(directory)
    val metadataError = if (metadata == null) "Метаданные результата недоступны" else null
    val images = directory.listFiles { file ->
        file.isFile && file.extension.lowercase() in setOf("png", "jpg", "jpeg")
    }?.sortedWith(
        compareBy<File> { file ->
            when {
                file.name == "united_mask.png" -> -1
                else -> ClassNames.NAMES.indexOfFirst { name ->
                    file.name.startsWith("${name}_prediction.")
                }.let { index -> if (index == -1) Int.MAX_VALUE else index }
            }
        }.thenBy { it.name },
    )?.map { file ->
        val className = ClassNames.NAMES.firstOrNull { name ->
            file.name.startsWith("${name}_prediction.")
        }
        DetailImageItem(file.absolutePath, file.name, className)
    }.orEmpty()
    return ResultScreenState(
        isLoading = false,
        content = ResultContent(metadata, images, metadataError),
    )
}

private fun decodePreview(file: File): Bitmap {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Не удалось прочитать изображение" }
    var sampleSize = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sampleSize > 1400) sampleSize *= 2
    return BitmapFactory.decodeFile(
        file.absolutePath,
        BitmapFactory.Options().apply { inSampleSize = sampleSize },
    ) ?: error("Не удалось декодировать изображение")
}

private fun imageLabel(item: DetailImageItem): String =
    item.className?.let(::classLabel) ?: if (item.imageName == "united_mask.png") {
        "Объединённая маска"
    } else {
        item.imageName
    }

private fun classLabel(name: String): String = when (name) {
    "mitochondria" -> "Митохондрии"
    "PSD" -> "PSD"
    "vesicles" -> "Везикулы"
    "axon" -> "Аксон"
    "boundaries" -> "Границы клеток"
    "mitochondrial_boundaries" -> "Границы митохондрий"
    else -> name
}
