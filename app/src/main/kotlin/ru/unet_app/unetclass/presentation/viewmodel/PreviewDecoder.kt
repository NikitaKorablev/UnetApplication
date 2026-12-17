package ru.unet_app.unetclass.presentation.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Size
import ru.unet_app.datastore.data.PredictionHistoryItem
import ru.unet_app.datastore.segmentation.orientedSize

/** Loads the downsampled preview plus the file dimensions used for labels. */
internal class PreviewDecoder(private val context: Context) {
    fun decode(uri: Uri, item: PredictionHistoryItem?): ImagePreview? =
        readBounds(uri)?.let { bounds -> assemblePreview(uri, item, bounds) }

    private fun assemblePreview(
        uri: Uri,
        item: PredictionHistoryItem?,
        bounds: BitmapFactory.Options,
    ): ImagePreview? =
        readSize(uri, item, bounds)?.let { size ->
            readSampledBitmap(uri, bounds)?.let { bitmap ->
                ImagePreview(bitmap, nameFor(uri, item), size, uri.takeIf { item == null })
            }
        }

    private fun readBounds(uri: Uri): BitmapFactory.Options? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        return bounds.takeIf { it.outWidth > 0 && it.outHeight > 0 }
    }

    private fun readSize(uri: Uri, item: PredictionHistoryItem?, bounds: BitmapFactory.Options): Size? =
        if (item != null) {
            Size(item.imageWidth, item.imageHeight)
        } else {
            context.contentResolver.openInputStream(uri)?.use {
                ExifInterface(it).orientedSize(bounds.outWidth, bounds.outHeight)
            }
        }

    private fun readSampledBitmap(uri: Uri, bounds: BitmapFactory.Options): Bitmap? {
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > PREVIEW_MAX_DIMENSION) sample *= 2
        return context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(
                it,
                null,
                BitmapFactory.Options().apply { inSampleSize = sample },
            )
        }
    }

    private fun nameFor(uri: Uri, item: PredictionHistoryItem?): String? =
        if (item == null) displayNameFor(uri) else "united_mask.png"

    private fun displayNameFor(uri: Uri): String? = context.contentResolver.query(
        uri,
        arrayOf(OpenableColumns.DISPLAY_NAME),
        null,
        null,
        null,
    )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }

    private companion object {
        const val PREVIEW_MAX_DIMENSION = 1024
    }
}
