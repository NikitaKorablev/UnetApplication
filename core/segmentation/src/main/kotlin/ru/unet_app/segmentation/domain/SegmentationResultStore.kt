package ru.unet_app.segmentation.domain

data class RunMetadata(
    val dimensions: Dimensions,
    val backend: Backend,
    val accelerator: String,
    val modelFingerprint: String,
    val inferenceMs: Long,
    val elapsedMs: Long,
    val peakJavaHeapBytes: Long,
)

interface SegmentationResultStore {
    suspend fun prepare(id: String, size: Dimensions)
    suspend fun writeRegion(id: String, region: Region, masks: Array<ByteArray>)
    suspend fun assemble(id: String, metadata: RunMetadata, onProgress: suspend (Long, Long) -> Unit)
    suspend fun publish(id: String): String
    /** Atomically marks the published result ready with its full processing duration. */
    suspend fun finalizeTiming(id: String, totalTimeMs: Long)
    suspend fun cleanup(id: String)
}
