package ru.unet_app.datastore.data.repository

import android.content.Context
import android.graphics.BitmapFactory
import android.os.Environment
import ru.unet_app.datastore.data.PredictionHistoryItem
import ru.unet_app.datastore.data.ResultMetadataReader
import ru.unet_app.datastore.domain.repository.PredictionHistoryRepository
import ru.unet_app.model.ClassNames
import java.io.File

class PredictionHistoryRepositoryImpl
: PredictionHistoryRepository {
    private companion object {
        const val NUM_CLASSES = 6
    }

    override suspend fun getAllSavedPredictions(context: Context): List<PredictionHistoryItem> {
        val directories = getAllPredictionDirectories(context)
        val historyItems = mutableListOf<PredictionHistoryItem>()

        for (directory in directories) {
            val historyItem = createHistoryItemFromDirectory(directory)
            if (historyItem != null) {
                historyItems.add(historyItem)
            }
        }

        // Сортируем по убыванию времени (новые сверху)
        return historyItems.sortedByDescending { it.timestamp }
    }

    private fun getAllPredictionDirectories(context: Context): List<File> {
        val picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        val unetClassDir = File(picturesDir, "UnetClass")
        val appResultsDir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
            ?.let { File(it, "UnetClass") }
        val roots = listOfNotNull(appResultsDir, unetClassDir)
        return roots.flatMap { root ->
            runCatching {
                root.listFiles { file -> file.isDirectory && !file.name.startsWith(".") }
                    ?.toList()
                    .orEmpty()
            }.getOrDefault(emptyList())
        }.distinctBy { it.absolutePath }
    }

    @Suppress("ReturnCount") // Fail-fast checks keep malformed results out of history.
    private fun isPredictionDirectoryValid(directory: File): Boolean {
        // Проверяем наличие всех необходимых файлов
        val requiredFiles = listOf("united_mask.png") +
                ClassNames.NAMES.map { "${it}_prediction.png" }

        for (fileName in requiredFiles) {
            val file = File(directory, fileName)
            if (!file.exists()) {
                return false
            }
        }

        // Проверяем, что все изображения имеют одинаковые размеры
        val dimensionsList = mutableListOf<Pair<Int, Int>>()
        for (fileName in requiredFiles) {
            val filePath = File(directory, fileName).absolutePath
            val dimensions = getImageDimensions(filePath) ?: return false
            dimensionsList.add(dimensions)
        }

        // Проверяем, что все измерения одинаковы
        if (dimensionsList.distinct().size > 1) {
            return false
        }

        return true
    }

    private fun getImageDimensions(filePath: String): Pair<Int, Int>? {
        val options = BitmapFactory.Options()
        options.inJustDecodeBounds = true
        BitmapFactory.decodeFile(filePath, options)
        return if (options.outWidth > 0 && options.outHeight > 0) {
            Pair(options.outWidth, options.outHeight)
        } else {
            null
        }
    }

    @Suppress("ReturnCount") // Early returns represent distinct invalid or incomplete results.
    private fun createHistoryItemFromDirectory(directory: File): PredictionHistoryItem? {
        if (ResultMetadataReader.isPending(directory)) return null
        if (!isPredictionDirectoryValid(directory)) return null

        val json = ResultMetadataReader.readJson(directory)
        if (json != null && !ResultMetadataReader.isReady(json)) return null
        val metadata = json?.let(ResultMetadataReader::decode)

        // Извлекаем временную метку из имени папки
        val createdAt = json?.optLong("createdAtMs", 0) ?: 0
        val timestamp = if (createdAt > 0) {
            java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.getDefault())
                .format(java.util.Date(createdAt))
        } else {
            directory.name
        }
        val outputPath = directory.absolutePath

        // Получаем размерности изображения
        val width: Int
        val height: Int
        val executionTime: Long?
        val memoryUsage: Long

        if (metadata != null) {
            width = metadata.width
            height = metadata.height
            executionTime = metadata.processingTimeMs
            memoryUsage = metadata.memoryUsageBytes
        } else {
            val dimensions = getImageDimensions(
                File(directory, "united_mask.png").absolutePath
            ) ?: return null
            width = dimensions.first
            height = dimensions.second
            executionTime = null
            memoryUsage = 0
        }

        return PredictionHistoryItem(
            timestamp = timestamp,
            executionTime = executionTime,
            memoryUsageBytes = memoryUsage,
            outputPath = outputPath,
            imageWidth = width,
            imageHeight = height
        )
    }
}
