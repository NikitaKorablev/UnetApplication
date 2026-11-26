@file:Suppress("MagicNumber") // EXIF transform coordinates and grayscale weights are defined by image formats.

package ru.unet_app.datastore.segmentation

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.media.ExifInterface
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import ru.unet_app.segmentation.domain.Dimensions
import ru.unet_app.segmentation.domain.ImageTileSource
import ru.unet_app.segmentation.domain.ImageSourceFactory
import ru.unet_app.segmentation.domain.TaskRequest
import ru.unet_app.segmentation.domain.TilePosition
import ru.unet_app.segmentation.domain.TILE_SIZE
import java.io.File
import java.io.IOException
import javax.inject.Inject

class RegionImageSourceFactory @Inject constructor(
    @ApplicationContext private val context: Context,
) : ImageSourceFactory {
    override suspend fun open(request: TaskRequest): ImageTileSource = withContext(Dispatchers.IO) {
        val folder = File(context.filesDir, "segmentation/tasks/${request.id}").apply { mkdirs() }
        val source = File(folder, "source")
        context.contentResolver.openInputStream(Uri.parse(request.source))?.use { input ->
            source.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    require(folder.usableSpace > count + 8L * 1024 * 1024) { "Недостаточно места для исходника" }
                    output.write(buffer, 0, count)
                }
            }
        } ?: error("Нет доступа к исходному изображению")
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(source.path, options)
        require(options.outMimeType in setOf("image/png", "image/jpeg")) { "Поддерживаются только PNG и JPEG" }
        @Suppress("DEPRECATION")
        val decoder = BitmapRegionDecoder.newInstance(source.path, false) ?: error("Не удалось открыть изображение")
        try {
            val orientation = ExifInterface(source.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)
            RegionSource(decoder, orientation)
        } catch (e: IOException) {
            decoder.recycle()
            throw e
        } catch (e: IllegalArgumentException) {
            decoder.recycle()
            throw e
        }
    }

    @Suppress("DEPRECATION")
    private class RegionSource(private val decoder: BitmapRegionDecoder, orientation: Int) : ImageTileSource {
        private val rotated = orientation in 5..8
        override val dimensions = Dimensions(if (rotated) decoder.height else decoder.width,
            if (rotated) decoder.width else decoder.height)
        private val transform = Matrix().apply {
            val w = decoder.width.toFloat(); val h = decoder.height.toFloat()
            val corners = when (orientation) {
                2 -> floatArrayOf(w, 0f, 0f, 0f, w, h)
                3 -> floatArrayOf(w, h, 0f, h, w, 0f)
                4 -> floatArrayOf(0f, h, w, h, 0f, 0f)
                5 -> floatArrayOf(0f, 0f, 0f, w, h, 0f)
                6 -> floatArrayOf(h, 0f, h, w, 0f, 0f)
                7 -> floatArrayOf(h, w, h, 0f, 0f, w)
                8 -> floatArrayOf(0f, w, 0f, 0f, h, w)
                else -> floatArrayOf(0f, 0f, w, 0f, 0f, h)
            }
            setPolyToPoly(floatArrayOf(0f, 0f, w, 0f, 0f, h), 0, corners, 0, 3)
        }
        private val inverse = Matrix().also { check(transform.invert(it)) }
        override suspend fun read(tile: TilePosition): FloatArray = withContext(Dispatchers.IO) {
            currentCoroutineContext().ensureActive()
            val raw = RectF(
                tile.x.toFloat(),
                tile.y.toFloat(),
                (tile.x + TILE_SIZE).toFloat(),
                (tile.y + TILE_SIZE).toFloat(),
            )
            inverse.mapRect(raw)
            val rect = Rect(kotlin.math.round(raw.left).toInt(), kotlin.math.round(raw.top).toInt(),
                kotlin.math.round(raw.right).toInt(), kotlin.math.round(raw.bottom).toInt())
            val bitmap = decoder.decodeRegion(
                rect,
                BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 },
            )
                ?: error("Ошибка декодирования тайла")
            val upright = Bitmap.createBitmap(TILE_SIZE, TILE_SIZE, Bitmap.Config.ARGB_8888)
            try {
                val local = Matrix(transform).apply {
                    preTranslate(rect.left.toFloat(), rect.top.toFloat())
                    postTranslate(-tile.x.toFloat(), -tile.y.toFloat())
                }
                Canvas(upright).drawBitmap(bitmap, local, Paint())
                val pixels = IntArray(TILE_SIZE * TILE_SIZE)
                upright.getPixels(pixels, 0, TILE_SIZE, 0, 0, TILE_SIZE, TILE_SIZE)
                FloatArray(pixels.size) { index ->
                    val pixel = pixels[index]
                    val r = (pixel shr 16) and 255; val g = (pixel shr 8) and 255; val b = pixel and 255
                    (0.299 * r + 0.587 * g + 0.114 * b).toInt() / 255f
                }
            } finally { upright.recycle(); bitmap.recycle() }
        }
        override fun close() { decoder.recycle() }
    }
}
