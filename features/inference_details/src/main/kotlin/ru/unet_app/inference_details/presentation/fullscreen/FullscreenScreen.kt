package ru.unet_app.inference_details.presentation.fullscreen

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val MIN_IMAGE_SCALE = 1f
private const val MAX_IMAGE_SCALE = 6f
private const val MAX_DECODED_DIMENSION = 4096

@Composable
fun FullscreenScreen(imagePath: String, imageName: String, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    var image by remember(imagePath) { mutableStateOf<Bitmap?>(null) }
    var error by remember(imagePath) { mutableStateOf<String?>(null) }
    var scale by remember(imagePath) { mutableStateOf(1f) }
    var offsetX by remember(imagePath) { mutableStateOf(0f) }
    var offsetY by remember(imagePath) { mutableStateOf(0f) }
    val gestureState = rememberTransformableState { zoomChange, panChange, _ ->
        scale = (scale * zoomChange).coerceIn(MIN_IMAGE_SCALE, MAX_IMAGE_SCALE)
        offsetX += panChange.x
        offsetY += panChange.y
    }

    LaunchedEffect(imagePath) {
        image = null
        error = null
        runCatching { withContext(Dispatchers.IO) { decodeImage(File(imagePath)) } }
            .onSuccess { image = it }
            .onFailure { error = it.message ?: "Не удалось загрузить изображение" }
    }

    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black).transformable(gestureState),
        contentAlignment = Alignment.Center,
    ) {
        image?.let {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = imageName,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offsetX
                    translationY = offsetY
                },
                contentScale = ContentScale.Fit,
            )
        } ?: if (error == null) {
            CircularProgressIndicator(color = Color.White)
        } else {
            Text(error.orEmpty(), color = Color.White, modifier = Modifier.padding(24.dp))
        }
    }
}

private fun decodeImage(file: File): Bitmap {
    require(file.isFile) { "Файл изображения не найден" }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Не удалось прочитать изображение" }
    var sampleSize = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sampleSize > MAX_DECODED_DIMENSION) {
        sampleSize *= 2
    }
    return BitmapFactory.decodeFile(
        file.absolutePath,
        BitmapFactory.Options().apply { inSampleSize = sampleSize },
    ) ?: error("Не удалось декодировать изображение")
}
