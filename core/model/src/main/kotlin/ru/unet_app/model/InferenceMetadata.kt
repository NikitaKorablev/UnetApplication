package ru.unet_app.model

data class InferenceMetadata(
    val width: Int,
    val height: Int,
    val executionTimeMs: Long?,
    val memoryUsageBytes: Long,
    val totalTimeMs: Long? = null,
) {
    val processingTimeMs: Long? get() = totalTimeMs ?: executionTimeMs
}

fun processingTimeText(timeMs: Long?): String =
    timeMs?.let { "Время обработки: $it мс" } ?: "Нет данных о времени"

