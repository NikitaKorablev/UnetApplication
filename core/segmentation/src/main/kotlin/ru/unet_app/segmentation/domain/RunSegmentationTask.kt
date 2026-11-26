package ru.unet_app.segmentation.domain

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

class RunSegmentationTask(
    private val sources: ImageSourceFactory,
    private val models: SegmentationModelFactory,
    private val results: SegmentationResultStore,
    private val memory: MemoryProbe,
    private val clock: MonotonicClock,
    private val planner: TilePlanner = TilePlanner(),
) : SegmentationRunner {
    override suspend fun run(request: TaskRequest, progress: suspend (Progress) -> Unit) {
        val started = clock.nowMs()
        progress(Progress(Stage.PREPARING))
        sources.open(request).use { source ->
            progress(Progress(Stage.MODEL_LOADING))
            models.open(request.backend).use { model ->
                processModel(request, source, model, started, progress)
            }
        }
        progress(Progress(Stage.SAVING))
    }

    private suspend fun processModel(
        request: TaskRequest,
        source: ImageTileSource,
        model: SegmentationModelSession,
        started: Long,
        progress: suspend (Progress) -> Unit,
    ) {
        currentCoroutineContext().ensureActive()
        model.predict(FloatArray(TILE_SIZE * TILE_SIZE))
        currentCoroutineContext().ensureActive()

        val size = source.dimensions
        val tiles = planner.tiles(size).toList()
        results.prepare(request.id, size)
        val metrics = processTiles(
            TileProcessingContext(request.id, size, tiles, source, model),
            progress,
        )
        progress(Progress(Stage.ASSEMBLING))
        results.assemble(
            id = request.id,
            metadata = RunMetadata(
                dimensions = size,
                backend = request.backend,
                accelerator = model.accelerator,
                modelFingerprint = model.fingerprint,
                inferenceMs = metrics.inferenceMs,
                elapsedMs = clock.nowMs() - started,
                peakJavaHeapBytes = metrics.peakJavaHeapBytes,
            ),
        ) { completed, count ->
            progress(Progress(stage = Stage.ASSEMBLING, completed = completed, total = count))
        }
    }

    private suspend fun processTiles(
        context: TileProcessingContext,
        progress: suspend (Progress) -> Unit,
    ): ProcessingMetrics {
        val totalTiles = context.tiles.size.toLong()
        var processedTiles = 0L
        var inferenceMs = 0L
        var smoothedTileDurationMs = 0.0
        var peakJavaHeapBytes = memory.snapshot().heapUsed
        for (tile in context.tiles) {
            currentCoroutineContext().ensureActive()
            val tileStart = clock.nowMs()
            val input = context.source.read(tile)
            currentCoroutineContext().ensureActive()
            val predictStart = clock.nowMs()
            val output = context.model.predict(input)
            inferenceMs += (clock.nowMs() - predictStart).coerceAtLeast(0)
            currentCoroutineContext().ensureActive()
            val region = planner.writeRegion(context.size, tile)
            val masks = extractMasks(output = output, tile = tile, region = region)
            results.writeRegion(context.requestId, region, masks)
            processedTiles++
            val tileMs = (clock.nowMs() - tileStart).coerceAtLeast(1).toDouble()
            smoothedTileDurationMs = if (processedTiles == 1L) tileMs else {
                smoothedTileDurationMs * PREVIOUS_DURATION_WEIGHT + tileMs * CURRENT_DURATION_WEIGHT
            }
            peakJavaHeapBytes = maxOf(peakJavaHeapBytes, memory.snapshot().heapUsed)
            progress(
                Progress(
                    stage = Stage.SEGMENTING,
                    completed = processedTiles,
                    total = totalTiles,
                    remainingMs = remainingTimeMs(processedTiles, totalTiles, smoothedTileDurationMs),
                ),
            )
        }
        return ProcessingMetrics(inferenceMs, peakJavaHeapBytes)
    }

    @Suppress("NestedBlockDepth") // Each pixel is written once for each class in the tile region.
    private fun extractMasks(
        output: FloatArray,
        tile: TilePosition,
        region: Region
    ): Array<ByteArray> {
        val masks = Array(CLASS_COUNT) { ByteArray(region.width * region.height) }
        for (classIndex in 0 until CLASS_COUNT) {
            for (y in region.y until region.bottom) {
                for (x in region.x until region.right) {
                    val outputIndex = classIndex * TILE_SIZE * TILE_SIZE +
                        (y - tile.y) * TILE_SIZE + (x - tile.x)
                    val maskIndex = (y - region.y) * region.width + (x - region.x)
                    masks[classIndex][maskIndex] =
                        if (output[outputIndex] > MASK_THRESHOLD) 255.toByte()
                        else 0
                }
            }
        }
        return masks
    }

    private fun remainingTimeMs(
        processedTiles: Long,
        totalTiles: Long,
        smoothedTileDurationMs: Double,
    ): Long? = if (processedTiles >= MIN_TILES_FOR_ESTIMATE) {
        ((totalTiles - processedTiles) * smoothedTileDurationMs).toLong()
    } else null

    private companion object {
        const val MASK_THRESHOLD = 0.5f
        const val PREVIOUS_DURATION_WEIGHT = 0.8
        const val CURRENT_DURATION_WEIGHT = 0.2
        const val MIN_TILES_FOR_ESTIMATE = 3
    }

    private data class ProcessingMetrics(
        val inferenceMs: Long,
        val peakJavaHeapBytes: Long,
    )

    private data class TileProcessingContext(
        val requestId: String,
        val size: Dimensions,
        val tiles: List<TilePosition>,
        val source: ImageTileSource,
        val model: SegmentationModelSession,
    )
}
