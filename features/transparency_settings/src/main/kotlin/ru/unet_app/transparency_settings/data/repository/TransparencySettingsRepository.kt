package ru.unet_app.transparency_settings.data.repository

import android.graphics.Bitmap
import android.util.Log
import ru.unet_app.transparency_settings.domain.repository.ITransparencyImageSaver
import java.io.File
import java.io.IOException

private const val PNG_QUALITY = 100
private const val MAX_FILENAME_ATTEMPTS = 10_000

class TransparencySettingsRepository : ITransparencyImageSaver {
    override fun saveTransparencyImage(bitmap: Bitmap, outputPath: String): String? {
        return try {
            val file = File(outputPath)
            if (!file.exists()) {
                file.mkdirs()
            }

            // Генерируем уникальное имя файла
            val fileName = generateUniqueFileName(outputPath)
            val outputFile = File(file, fileName)

            val saved = outputFile.outputStream().use { output ->
                bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, output)
            }
            if (saved) outputFile.absolutePath else null
        } catch (e: IOException) {
            Log.e("TransparencySettings", "Unable to save the combined mask", e)
            null
        } catch (e: SecurityException) {
            Log.e("TransparencySettings", "Storage access denied for the combined mask", e)
            null
        }
    }

    private fun generateUniqueFileName(outputPath: String): String {
        val outputDir = File(outputPath)
        var counter = 0
        var fileName: String
        
        do {
            fileName = "united_mask_${counter}.png"
            counter++
        } while (File(outputDir, fileName).exists() && counter < MAX_FILENAME_ATTEMPTS)
        
        return fileName
    }
}
