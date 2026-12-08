package ru.unet_app.datastore.data

import org.json.JSONObject
import ru.unet_app.model.InferenceMetadata
import java.io.File

/** Reads both legacy metadata and results whose timing is finalized after publication. */
object ResultMetadataReader {
    private const val LEGACY_SCHEMA_VERSION = 3
    private const val DEFAULT_SCHEMA_VERSION = 0
    const val INCOMPLETE_MARKER = ".timing-incomplete"

    fun isPending(directory: File): Boolean = File(directory, INCOMPLETE_MARKER).exists()

    fun readJson(directory: File): JSONObject? = runCatching {
        JSONObject(File(directory, "metadata.json").readText())
    }.getOrNull()

    fun isReady(json: JSONObject): Boolean =
        json.optInt("schemaVersion", DEFAULT_SCHEMA_VERSION) < LEGACY_SCHEMA_VERSION ||
            json.opt("complete") == true

    fun read(directory: File): InferenceMetadata? =
        if (isPending(directory)) null else readJson(directory)?.let(::decode)

    fun decode(json: JSONObject): InferenceMetadata? {
        if (!isReady(json)) return null
        return runCatching {
            InferenceMetadata(
                width = json.getInt("width"),
                height = json.getInt("height"),
                executionTimeMs = duration(json, "executionTimeMs"),
                memoryUsageBytes = json.getLong("memoryUsageBytes"),
                totalTimeMs = duration(json, "totalTimeMs"),
            )
        }.getOrNull()
    }

    // Do not let JSONObject coerce fractions, booleans or overflowing numbers into durations.
    private fun duration(json: JSONObject, key: String): Long? =
        when (val value = json.opt(key)) {
            is Long -> value.takeIf { it >= 0 }
            is Int -> value.toLong().takeIf { it >= 0 }
            else -> null
        }
}
