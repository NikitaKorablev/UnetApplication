package ru.unet_app.unetclass

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import ru.unet_app.datastore.segmentation.FileSegmentationResultStore
import ru.unet_app.datastore.segmentation.FileTaskRepository
import ru.unet_app.datastore.segmentation.RegionImageSourceFactory
import ru.unet_app.datastore.data.ResultMetadataReader
import ru.unet_app.segmentation.domain.Backend
import ru.unet_app.segmentation.domain.Dimensions
import ru.unet_app.segmentation.domain.Region
import ru.unet_app.segmentation.domain.RunMetadata
import ru.unet_app.segmentation.domain.TaskRequest
import ru.unet_app.segmentation.domain.TaskStatus
import ru.unet_app.segmentation.domain.TilePosition
import ru.unet_app.segmentation.domain.CLASS_COUNT
import ru.unet_app.segmentation.domain.CLASS_NAMES
import ru.unet_app.segmentation.domain.TILE_SIZE
import ru.unet_app.unetclass.presentation.MainActivity
import androidx.test.core.app.ActivityScenario

@RunWith(AndroidJUnit4::class)
class SegmentationAndroidIntegrationTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val instrumentationContext = InstrumentationRegistry.getInstrumentation().context

    @Test
    fun sourceFactory_readsPngAssetAsNormalizedGrayscaleTile() = runBlocking {
        val sourceFile = copyAssetToCache("segmentation/inputs/quadrants.png")
        try {
            val source = RegionImageSourceFactory(context).open(
                TaskRequest("asset-source", sourceFile.toURI().toString(), Backend.PYTORCH)
            )
            try {
                assertEquals(Dimensions(1536, 1152), source.dimensions)
                val tile = source.read(TilePosition(0, 0))
                assertEquals(256 * 256, tile.size)
                val reference = BitmapFactory.decodeFile(sourceFile.path)
                requireNotNull(reference)
                try {
                    assertEquals(
                        grayscale(reference.getPixel(0, 0)),
                        tile[0],
                        0.01f
                    )
                    assertEquals(
                        grayscale(reference.getPixel(255, 255)),
                        tile[255 * 256 + 255],
                        0.01f
                    )
                    assertTrue(kotlin.math.abs(tile[0] - tile[255 * 256 + 255]) > 0.01f)
                } finally { reference.recycle() }
            } finally { source.close() }
        } finally { sourceFile.delete() }
    }

    @Test
    fun resultStore_publishesSixMasksAndMetadata() = runBlocking {
        val id = "android-store-${UUID.randomUUID()}"
        val dimensions = Dimensions(256, 256)
        val store = FileSegmentationResultStore(context)
        var output: File? = null
        try {
            store.prepare(id, dimensions)
            val masks = Array(CLASS_COUNT) { classIndex ->
                ByteArray(dimensions.pixels.toInt()) { ((classIndex + 1) * 20).toByte() }
            }
            store.writeRegion(id, Region(0, 0, dimensions.width, dimensions.height), masks)
            store.assemble(
                id,
                RunMetadata(
                    dimensions = dimensions,
                    backend = Backend.PYTORCH,
                    accelerator = "CPU",
                    modelFingerprint = "test-model",
                    inferenceMs = 12,
                    elapsedMs = 20,
                    peakJavaHeapBytes = 1024,
                ),
            ) { _, _ -> }

            output = File(store.publish(id))
            assertTrue(ResultMetadataReader.isPending(output))
            assertNull(ResultMetadataReader.read(output))
            store.cleanup(id)
            store.finalizeTiming(id, 1250)
            assertFalse(ResultMetadataReader.isPending(output))
            assertEquals(1250L, requireNotNull(ResultMetadataReader.read(output)).processingTimeMs)
            CLASS_NAMES.forEach { className ->
                val file = File(output, "${className}_prediction.png")
                assertTrue(file.isFile)
                BitmapFactory.decodeFile(file.path).useBitmap { bitmap ->
                    assertEquals(256, bitmap.width)
                    assertEquals(256, bitmap.height)
                    assertEquals(20 + CLASS_NAMES.indexOf(className) * 20, bitmap.getPixel(0, 0) and 0xff)
                }
            }
            val metadata = JSONObject(File(output, "metadata.json").readText())
            assertEquals(3, metadata.getInt("schemaVersion"))
            assertTrue(metadata.getBoolean("complete"))
            assertEquals(1250L, metadata.getLong("totalTimeMs"))
            assertEquals(12L, metadata.getLong("executionTimeMs"))
            assertEquals("PYTORCH", metadata.getString("backend"))
            assertEquals(0.5, metadata.getDouble("threshold"), 0.0)
        } finally {
            store.cleanup(id)
            output?.deleteRecursively()
        }
    }

    @Test
    fun taskRepository_recoversActiveTaskAsInterruptedAndKeepsSingleSlot() = runBlocking {
        val taskFile = File(context.filesDir, "segmentation-task.json")
        val first = FileTaskRepository(context)
        val firstRequest = TaskRequest("persisted-task", "file:///source.png", Backend.PYTORCH)
        try {
            taskFile.delete()
            assertTrue(first.reserve(firstRequest))
            assertTrue(first.running(firstRequest.id))
            assertFalse(first.reserve(TaskRequest("second-task", "file:///other.png", Backend.LITERT)))

            val restarted = FileTaskRepository(context)
            restarted.initialize()
            assertEquals(TaskStatus.INTERRUPTED, restarted.task.value?.status)
            assertTrue(restarted.reserve(TaskRequest("second-task", "file:///other.png", Backend.LITERT)))

            restarted.finish("second-task", TaskStatus.CANCELLED, "test")
        } finally {
            taskFile.delete()
        }
    }

    @Test
    fun mainActivity_exposesSegmentationControls() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                assertNotNull(activity.findViewById<android.view.View>(R.id.segmentationStatus))
                assertNotNull(activity.findViewById<android.view.View>(R.id.cancelSegmentationBtn))
                assertFalse(activity.findViewById<android.view.View>(R.id.cancelSegmentationBtn).isShown)
            }
        }
    }

    private fun copyAssetToCache(assetPath: String): File {
        val file = File(context.cacheDir, assetPath.substringAfterLast('/'))
        instrumentationContext.assets.open(assetPath).use { input -> file.outputStream().use(input::copyTo) }
        return file
    }

    private fun grayscale(pixel: Int): Float {
        val red = (pixel shr 16) and 255
        val green = (pixel shr 8) and 255
        val blue = pixel and 255
        return (0.299 * red + 0.587 * green + 0.114 * blue).toInt() / 255f
    }

    private inline fun <T> Bitmap.useBitmap(block: (Bitmap) -> T): T = try {
        block(this)
    } finally {
        recycle()
    }
}
