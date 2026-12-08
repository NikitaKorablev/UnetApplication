package ru.unet_app.datastore.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.os.Environment
import android.util.Log
import ru.unet_app.datastore.domain.repository.ImageRepository
import ru.unet_app.model.InferenceMetadata
import ru.unet_app.datastore.data.ResultMetadataReader
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

class ImageRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context
): ImageRepository {
    override fun saveImage(
        bitmap: Bitmap,
        directory: File,
        fileName: String
    ): Boolean {
        return try {
            val file = File(directory, fileName)
            file.outputStream().use { output ->
                bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, output)
            }
        } catch (e: IOException) {
            Log.e("ImageRepositoryImpl", "Error saving image ${fileName}", e)
            false
        } catch (e: SecurityException) {
            Log.e("ImageRepositoryImpl", "Storage access denied for ${fileName}", e)
            false
        }
    }

    override fun createResultsDirectory(): File {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        // Use Scoped-safe storage: getExternalFilesDir
        val picturesDir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
        val unetClassDir = File(picturesDir, "UnetClass")
        unetClassDir.mkdirs()

        val resultsDir = File(unetClassDir, timestamp)
        resultsDir.mkdirs()

        Log.d("ImageRepositoryImpl", "Created results directory: ${resultsDir.absolutePath}")
        return resultsDir
    }

    override fun saveMetadata(metadata: InferenceMetadata, directory: File): Boolean {
        Log.d("ImageRepositoryImpl", "Saving metadata to directory: ${directory.absolutePath}")
        return try {
            if (!directory.exists()) {
                val created = directory.mkdirs()
                Log.d("ImageRepositoryImpl", "Directory did not exist. Created: $created")
            }

            val file = File(directory, "metadata.json")
            // Preserve diagnostic metrics and schema fields when saving an existing result.
            val json = (if (file.exists()) JSONObject(file.readText()) else JSONObject()).apply {
                put("width", metadata.width)
                put("height", metadata.height)
                put("executionTimeMs", metadata.executionTimeMs)
                put("totalTimeMs", metadata.totalTimeMs)
                put("memoryUsageBytes", metadata.memoryUsageBytes)
            }
            file.writeText(json.toString())
            Log.d("ImageRepositoryImpl", "Metadata saved successfully to: ${file.absolutePath}")
            true
        } catch (e: IOException) {
            Log.e("ImageRepositoryImpl", "Error saving metadata to ${directory.absolutePath}", e)
            false
        } catch (e: org.json.JSONException) {
            Log.e("ImageRepositoryImpl", "Error saving metadata to ${directory.absolutePath}: ${e.message}", e)
            false
        }
    }

    override fun loadMetadata(directory: File): InferenceMetadata? {
        val file = File(directory, "metadata.json")
        if (!file.exists()) {
            Log.w("ImageRepositoryImpl", "Metadata file not found: ${file.absolutePath}")
            return null
        }

        return try {
            Log.d("ImageRepositoryImpl", "Metadata loaded from: ${file.absolutePath}")
            ResultMetadataReader.read(directory)
        } catch (e: IOException) {
            Log.e("ImageRepositoryImpl", "Error loading metadata: ${e.message}", e)
            null
        } catch (e: org.json.JSONException) {
            Log.e("ImageRepositoryImpl", "Error loading metadata: ${e.message}", e)
            null
        }
    }

    private companion object {
        const val PNG_QUALITY = 100
    }
}
