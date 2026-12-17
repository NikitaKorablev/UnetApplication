package ru.unet_app.unetclass

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.net.Uri
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import ru.unet_app.datastore.data.ResultMetadataReader
import ru.unet_app.datastore.data.repository.PredictionHistoryRepositoryImpl
import ru.unet_app.datastore.segmentation.FileSegmentationResultStore
import ru.unet_app.datastore.segmentation.RegionImageSourceFactory
import ru.unet_app.segmentation.domain.Backend
import ru.unet_app.segmentation.domain.CLASS_COUNT
import ru.unet_app.segmentation.domain.CLASS_NAMES
import ru.unet_app.segmentation.domain.Dimensions
import ru.unet_app.segmentation.domain.RunSegmentationTask
import ru.unet_app.segmentation.domain.SegmentationModelSession
import ru.unet_app.segmentation.domain.TILE_SIZE
import ru.unet_app.segmentation.domain.TaskRequest
import ru.unet_app.segmentation.service.AndroidMemoryProbe

@RunWith(AndroidJUnit4::class)
class PublishedImageDimensionsTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Test
    fun smallPng_keepsEncodedDimensions() = checkPublication(".png", Dimensions(768, 576)) {
        writeHalfSizeImage(it, Bitmap.CompressFormat.PNG)
    }

    @Test
    fun originalPng_keepsFullDimensions() = checkPublication(".png", Dimensions(1536, 1152)) { input ->
        instrumentation.context.assets.open(QUADRANTS).use { source ->
            input.outputStream().use(source::copyTo)
        }
    }

    @Test
    fun exif6Jpeg_publishesUprightDimensions() = checkPublication(".jpg", Dimensions(576, 768)) { input ->
        writeHalfSizeImage(input, Bitmap.CompressFormat.JPEG)
        ExifInterface(input.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }
        assertEquals(6, ExifInterface(input.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0))
    }

    private fun checkPublication(suffix: String, expected: Dimensions, writeInput: (File) -> Unit) {
        val id = "dimensions-${UUID.randomUUID()}"
        val input = File.createTempFile(id, suffix, context.cacheDir)
        val store = FileSegmentationResultStore(context)
        var published: File? = null
        runBlocking {
            try {
                writeInput(input)
                val encoded = if (suffix == ".jpg") Dimensions(768, 576) else expected
                assertHeader(input, encoded, if (suffix == ".jpg") "image/jpeg" else "image/png")
                val runner = RunSegmentationTask(
                    sources = RegionImageSourceFactory(context),
                    models = { DeterministicSession() },
                    results = store,
                    memory = AndroidMemoryProbe(context),
                    clock = SystemClock::elapsedRealtime,
                )
                val request = TaskRequest(id, Uri.fromFile(input).toString(), Backend.PYTORCH)
                runner.run(request) {}
                val output = File(store.publish(id))
                published = output
                assertTrue(ResultMetadataReader.isPending(output))
                store.cleanup(id)
                store.finalizeTiming(id, 1250L)
                assertFalse(ResultMetadataReader.isPending(output))

                val filenames = CLASS_NAMES.map { "${it}_prediction.png" } + "united_mask.png"
                assertEquals(7, filenames.size)
                assertEquals(filenames.toSet(), output.listFiles()!!.filter { it.extension == "png" }.map { it.name }.toSet())
                filenames.forEach { assertHeader(File(output, it), expected, "image/png") }
                val metadata = JSONObject(File(output, "metadata.json").readText())
                assertEquals(id, metadata.getString("taskId"))
                assertEquals(3, metadata.getInt("schemaVersion"))
                assertTrue(metadata.getBoolean("complete"))
                assertEquals(1250L, metadata.getLong("totalTimeMs"))
                assertEquals(expected.width, metadata.getInt("width"))
                assertEquals(expected.height, metadata.getInt("height"))
                val history = PredictionHistoryRepositoryImpl().getAllSavedPredictions(context)
                assertTrue(
                    "Published result must be listed in history",
                    history.any { it.outputPath == output.absolutePath },
                )
            } finally {
                input.delete()
                published?.deleteRecursively()
                store.cleanup(id)
            }
        }
    }

    private fun writeHalfSizeImage(file: File, format: Bitmap.CompressFormat) {
        val bitmap = instrumentation.context.assets.open(QUADRANTS).use { stream ->
            requireNotNull(BitmapFactory.decodeStream(stream, null, BitmapFactory.Options().apply { inSampleSize = 2 }))
        }
        try {
            file.outputStream().use { assertTrue(bitmap.compress(format, 95, it)) }
        } finally {
            bitmap.recycle()
        }
    }

    private fun assertHeader(file: File, expected: Dimensions, mimeType: String) {
        val header = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, header)
        assertEquals(file.name, mimeType, header.outMimeType)
        assertEquals(file.name, expected.width, header.outWidth)
        assertEquals(file.name, expected.height, header.outHeight)
    }

    private class DeterministicSession : SegmentationModelSession {
        override val accelerator = "test"
        override val fingerprint = "dimensions-test"
        private val scores = FloatArray(CLASS_COUNT * TILE_SIZE * TILE_SIZE)
        override fun predict(input: FloatArray) = scores
        override fun close() = Unit
    }

    private companion object {
        const val QUADRANTS = "segmentation/inputs/quadrants.png"
    }
}
