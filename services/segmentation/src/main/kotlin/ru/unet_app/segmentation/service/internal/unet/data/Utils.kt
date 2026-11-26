package ru.unet_app.segmentation.service.internal.unet.data

import android.content.Context
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

internal object Utils {
    fun assetFilePath(context: Context, assetName: String): String? {
        val file = File(context.filesDir, assetName)

        try {
            context.assets.open(assetName).use { input ->
                FileOutputStream(file).use { output ->
                    input.copyTo(output, bufferSize = ASSET_COPY_BUFFER_BYTES)
                }
                return file.absolutePath
            }
        } catch (e: IOException) {
            Log.e("pytorchandroid", "Error processing asset $assetName to a file path", e)
        }
        return null
    }

    private const val ASSET_COPY_BUFFER_BYTES = 4 * 1024
}
