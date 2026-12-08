package ru.unet_app.segmentation.domain

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class RunSegmentationTaskTest {
    @Test
    fun `masks preserve threshold channels and shifted coordinates`() = runTest {
        val fixture = Fixture(size = Dimensions(448, 448))
        fixture.runner.run(fixture.request) { }
        assertEquals(
            listOf(
                Region(32, 32, 192, 192),
                Region(224, 32, 192, 192),
                Region(32, 224, 192, 192),
                Region(224, 224, 192, 192),
            ),
            fixture.regions,
        )
        assertTrue(fixture.sourceClosed)
        assertTrue(fixture.modelClosed)
    }

    @Test
    fun `metrics exclude warmup and assembly and retain smoothing`() = runTest {
        val fixture = Fixture()
        val progress = mutableListOf<Progress>()
        fixture.runner.run(fixture.request) { progress += it }
        val tiles = progress.filter { it.stage == Stage.SEGMENTING }
        // Read 2 ms + predict 5 ms + write 3, 13, 23, 33 ms.
        assertEquals(listOf(null, null, 15L, 0L), tiles.map { it.remainingMs })
        assertEquals(listOf(1L, 2L, 3L, 4L), tiles.map { it.completed })
        assertEquals(
            listOf(
                Stage.PREPARING, Stage.MODEL_LOADING,
                Stage.SEGMENTING, Stage.SEGMENTING, Stage.SEGMENTING, Stage.SEGMENTING,
                Stage.ASSEMBLING, Stage.ASSEMBLING, Stage.SAVING,
            ),
            progress.map { it.stage },
        )
        val metadata = requireNotNull(fixture.metadata)
        assertEquals(20L, metadata.inferenceMs)
        assertEquals(200L, metadata.elapsedMs)
        assertEquals(5L, metadata.peakJavaHeapBytes)
    }

    @Test
    fun `failure and cancellation close resources and skip assembly`() = runTest {
        for (failure in listOf(IllegalStateException("read failed"), CancellationException("cancelled"))) {
            val fixture = Fixture(readFailure = failure)
            try {
                fixture.runner.run(fixture.request) { }
                fail("Expected read failure")
            } catch (actual: Exception) {
                assertSame(failure, actual)
            }
            assertTrue(fixture.sourceClosed)
            assertTrue(fixture.modelClosed)
            assertNull(fixture.metadata)
        }
    }

    private class Fixture(
        private val readFailure: Exception? = null,
        size: Dimensions = Dimensions(832, 256),
    ) {
        val request = TaskRequest("task", "source", Backend.PYTORCH)
        val regions = mutableListOf<Region>()
        var metadata: RunMetadata? = null
        var sourceClosed = false
        var modelClosed = false
        private var now = 0L
        private var predictions = 0
        private var snapshots = 0L
        private var currentTile = TilePosition(0, 0)
        private val source = object : ImageTileSource {
            override val dimensions = size
            override suspend fun read(tile: TilePosition): FloatArray {
                readFailure?.let { throw it }
                currentTile = tile
                now += 2
                return FloatArray(TILE_SIZE * TILE_SIZE)
            }
            override fun close() { sourceClosed = true }
        }
        private val model = object : SegmentationModelSession {
            override val accelerator = "CPU"
            override val fingerprint = "hash"
            override fun predict(input: FloatArray): FloatArray {
                now += if (predictions++ == 0) 100 else 5
                return FloatArray(CLASS_COUNT * TILE_SIZE * TILE_SIZE) { index ->
                    val channel = index / (TILE_SIZE * TILE_SIZE)
                    val pixel = index % (TILE_SIZE * TILE_SIZE)
                    value(channel, pixel % TILE_SIZE, pixel / TILE_SIZE)
                }
            }
            override fun close() { modelClosed = true }
        }
        private val store = object : SegmentationResultStore {
            override suspend fun prepare(id: String, size: Dimensions) = Unit
            override suspend fun writeRegion(id: String, region: Region, masks: Array<ByteArray>) {
                assertEquals(CLASS_COUNT, masks.size)
                for (channel in masks.indices) {
                    val expected = ByteArray(region.width * region.height) { index ->
                        val x = region.x - currentTile.x + index % region.width
                        val y = region.y - currentTile.y + index / region.width
                        if (value(channel, x, y) > 0.5f) 255.toByte() else 0
                    }
                    assertArrayEquals(expected, masks[channel])
                }
                now += 3 + regions.size * 10
                regions += region
            }
            override suspend fun assemble(
                id: String,
                metadata: RunMetadata,
                onProgress: suspend (Long, Long) -> Unit,
            ) {
                this@Fixture.metadata = metadata
                now += 1000
                onProgress(1, 1)
            }
            override suspend fun publish(id: String): String = error("Runner must not publish")
            override suspend fun finalizeTiming(id: String, totalTimeMs: Long) =
                error("Runner must not finalize timing")
            override suspend fun cleanup(id: String) = Unit
        }
        val runner = RunSegmentationTask(
            sources = ImageSourceFactory { source },
            models = SegmentationModelFactory { model },
            results = store,
            memory = MemoryProbe { MemorySnapshot(100, ++snapshots, 100, false) },
            clock = MonotonicClock { now },
        )

        private fun value(channel: Int, x: Int, y: Int): Float =
            when ((channel + x + y * 2) % 7) {
                0, 1 -> 0.4f
                2, 3 -> 0.5f
                else -> 0.6f
            }
    }
}
