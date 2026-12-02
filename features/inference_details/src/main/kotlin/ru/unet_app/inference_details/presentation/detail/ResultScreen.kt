package ru.unet_app.inference_details.presentation.detail

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.unet_app.core.ui.UnetButton
import ru.unet_app.core.ui.UnetButtonStyle
import ru.unet_app.core.ui.UnetColors
import ru.unet_app.core.ui.UnetSpacing
import ru.unet_app.core.ui.UnetSurfaceCard
import ru.unet_app.core.ui.UnetTextButton
import ru.unet_app.datastore.data.ResultMetadataReader
import ru.unet_app.model.ClassNames
import ru.unet_app.model.InferenceMetadata
import ru.unet_app.model.processingTimeText
import java.io.File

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

@Composable
@Suppress("LongMethod") // The LazyColumn keeps result sections in display order.
fun ResultScreen(
    predictionPath: String?,
    onBack: () -> Unit,
    onOpenFullscreen: (DetailImageItem) -> Unit,
    transparencyContent: @Composable () -> Unit,
) {
    var screenState by remember(predictionPath) { mutableStateOf(ResultScreenState()) }
    val content = screenState.content
    var selectedImagePath by remember(predictionPath) { mutableStateOf<String?>(null) }
    val selectedImage = content?.images?.firstOrNull { it.imagePath == selectedImagePath }
        ?: content?.images?.firstOrNull()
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

    val showNotImplemented = {
        Toast.makeText(context, "Пока не реализовано", Toast.LENGTH_SHORT).show()
    }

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
        verticalArrangement = Arrangement.spacedBy(UnetSpacing.small),
    ) {
        item(key = "result-header") {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(UnetSpacing.xSmall)) {
                UnetTextButton(
                    text = "‹  UNETCLASS / LAB",
                    onClick = onBack,
                    color = UnetColors.primary,
                )
                Text("Результат анализа", style = MaterialTheme.typography.titleLarge)
                content?.metadata?.let { metadata ->
                    Text(
                        "${metadata.width} × ${metadata.height} px",
                        color = UnetColors.textTertiary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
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
            result.metadataError?.let { message ->
                item(key = "metadata-error") {
                    Text(message, color = UnetColors.textSecondary, style = MaterialTheme.typography.bodyMedium)
                }
            }

            item(key = "mask-mode") {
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

            item(key = "transparency-controls") {
                transparencyContent()
            }

            item(key = "available-masks") {
                Column(verticalArrangement = Arrangement.spacedBy(UnetSpacing.xSmall)) {
                    if (result.images.isEmpty()) {
                        Text(
                            "Маски не найдены",
                            color = UnetColors.textSecondary,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(UnetSpacing.xSmall)) {
                            items(result.images, key = { it.imagePath }) { image ->
                                FilterChip(
                                    selected = image.imagePath == selectedImage?.imagePath,
                                    onClick = {
                                        selectedImagePath = image.imagePath
                                        onOpenFullscreen(image)
                                    },
                                    label = { Text(imageLabel(image)) },
                                )
                            }
                        }
                    }
                }
            }

            item(key = "result-actions") {
                Column(verticalArrangement = Arrangement.spacedBy(UnetSpacing.xSmall)) {
                    UnetButton(
                        "Экспорт результата",
                        onClick = showNotImplemented,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    UnetButton(
                        "Удалить результат",
                        onClick = showNotImplemented,
                        style = UnetButtonStyle(secondary = true, destructive = true),
                        modifier = Modifier.fillMaxWidth(),
                    )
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
