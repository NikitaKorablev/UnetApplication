package ru.unet_app.segmentation.domain

import kotlinx.coroutines.flow.StateFlow

enum class Backend { PYTORCH, LITERT }
enum class TaskStatus { STARTING, RUNNING, STOPPING, SUCCEEDED, FAILED, CANCELLED, INTERRUPTED }
enum class Stage { PREPARING, MODEL_LOADING, SEGMENTING, ASSEMBLING, SAVING }

data class TaskRequest(val id: String, val source: String, val backend: Backend)
data class Progress(
    val stage: Stage = Stage.PREPARING,
    val completed: Long = 0,
    val total: Long = 0,
    val remainingMs: Long? = null,
)
data class SegmentationTask(
    val request: TaskRequest,
    val status: TaskStatus = TaskStatus.STARTING,
    val progress: Progress = Progress(),
    val outputPath: String? = null,
    val error: String? = null,
) {
    val active: Boolean get() = status in setOf(
        TaskStatus.STARTING, TaskStatus.RUNNING, TaskStatus.STOPPING
    )
}

sealed interface LaunchResult {
    data class Started(val taskId: String) : LaunchResult
    data object Busy : LaunchResult
    data class Failed(val message: String) : LaunchResult
}
interface SegmentationLauncher {
    suspend fun start(source: String, backend: Backend): LaunchResult
    fun cancel(taskId: String)
}
interface SegmentationTaskRepository {
    val task: StateFlow<SegmentationTask?>
    suspend fun initialize()
    suspend fun reserve(request: TaskRequest): Boolean
    suspend fun running(id: String): Boolean
    suspend fun progress(id: String, value: Progress)
    suspend fun requestCancellation(id: String)
    suspend fun finish(id: String, status: TaskStatus, error: String? = null)
    /** Serializes cancellation with publication; returns false if cancellation won. */
    suspend fun publish(id: String, action: suspend () -> String): Boolean
}

data class Dimensions(val width: Int, val height: Int) {
    init {
        require(width >= TILE_SIZE && height >= TILE_SIZE) {
            "Изображение должно быть не меньше 256×256"
        }
    }

    val pixels: Long get() = width.toLong() * height
}
data class Region(val x: Int, val y: Int, val width: Int, val height: Int) {
    val right: Int get() = x + width
    val bottom: Int get() = y + height
}
data class TilePosition(val x: Int, val y: Int)

const val TILE_SIZE = 256
const val TILE_MARGIN = 32
const val TILE_STEP = 192
const val CLASS_COUNT = 6
val CLASS_NAMES = listOf("mitochondria", "PSD", "vesicles", "axon", "boundaries", "mitochondrial_boundaries")

interface ImageTileSource : AutoCloseable {
    val dimensions: Dimensions
    suspend fun read(tile: TilePosition): FloatArray
}
fun interface ImageSourceFactory { suspend fun open(request: TaskRequest): ImageTileSource }
interface SegmentationModelSession : AutoCloseable {
    val accelerator: String
    val fingerprint: String
    /** NCHW float input. Output is channel-first and must be consumed before the next call. */
    fun predict(input: FloatArray): FloatArray
}
fun interface SegmentationModelFactory { fun open(backend: Backend): SegmentationModelSession }

data class MemorySnapshot(val heapLimit: Long, val heapUsed: Long, val available: Long, val low: Boolean)
fun interface MemoryProbe { fun snapshot(): MemorySnapshot }
fun interface MonotonicClock { fun nowMs(): Long }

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
    suspend fun cleanup(id: String)
}

interface SegmentationRunner {
    suspend fun run(request: TaskRequest, progress: suspend (Progress) -> Unit)
}
