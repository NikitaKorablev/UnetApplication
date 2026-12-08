@file:Suppress("MagicNumber") // Pixel formats, channel ranges and blending weights are format constants.

package ru.unet_app.datastore.segmentation

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.os.Environment
import android.os.SystemClock
import android.util.AtomicFile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import ru.unet_app.model.TransparencyState
import ru.unet_app.datastore.data.ResultMetadataReader
import ru.unet_app.segmentation.domain.Dimensions
import ru.unet_app.segmentation.domain.Region
import ru.unet_app.segmentation.domain.RunMetadata
import ru.unet_app.segmentation.domain.SegmentationResultStore
import ru.unet_app.segmentation.domain.CLASS_COUNT
import ru.unet_app.segmentation.domain.CLASS_NAMES
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import javax.inject.Inject
import javax.inject.Singleton
import androidx.core.graphics.createBitmap

@Singleton
@Suppress("TooManyFunctions") // This class implements the persisted result store contract.
class FileSegmentationResultStore @Inject constructor(
    @ApplicationContext private val context: Context
) : SegmentationResultStore {
    private fun validId(id: String): String {
        require(id.matches(Regex("[a-zA-Z0-9-]{1,80}")))
        return id
    }

    private fun work(id: String) = File(
        context.filesDir,
        "segmentation/tasks/${validId(id)}"
    )

    private fun resultRoot(): File {
        val parent = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
            ?: error("Хранилище результатов недоступно")

        return File(parent, "UnetClass").apply { mkdirs() }
    }

    private fun pending(id: String) = File(resultRoot(), ".pending-${validId(id)}")

    override suspend fun prepare(id: String, size: Dimensions) = withContext(Dispatchers.IO) {
        val dir = work(id).apply { mkdirs() }
        val required = size.pixels * CLASS_COUNT + 16L * 1024 * 1024

        require(dir.usableSpace > required) {
            "Недостаточно места для масок"
        }

        // Reserve for uncompressible output as well;
        // a later write may still fail if storage changes.
        require(resultRoot().usableSpace > size.pixels * 7 + 16L * 1024 * 1024) {
            "Недостаточно места для результата"
        }

        File(dir, "dimensions.json").writeText(
            JSONObject()
                .put("width", size.width)
                .put("height", size.height)
                .toString()
        )

        for (name in CLASS_NAMES) RandomAccessFile(
            File(dir, "$name.raw"), "rw"
        ).use { it.setLength(size.pixels) }

        pending(id).apply {
            deleteRecursively()
            check(mkdirs()) {
                "Не удалось создать каталог результата"
            }
            check(File(this, ResultMetadataReader.INCOMPLETE_MARKER).createNewFile())
        }
        Unit
    }

    override suspend fun writeRegion(id: String, region: Region, masks: Array<ByteArray>)
    = withContext(Dispatchers.IO) {
        val fileData = File(work(id), "dimensions.json").readText()
        val width = JSONObject(fileData).getInt("width")
        for (c in CLASS_NAMES.indices) {
            RandomAccessFile(
                File(work(id), "${CLASS_NAMES[c]}.raw"),
                "rw"
            ).use { file ->
                for (y in 0 until region.height) {
                    currentCoroutineContext().ensureActive()
                    file.seek((region.y + y).toLong() * width + region.x)
                    file.write(masks[c], y * region.width, region.width)
                }
            }
        }
    }

    override suspend fun assemble(
        id: String,
        metadata: RunMetadata,
        onProgress: suspend (Long, Long) -> Unit
    ) = withContext(Dispatchers.IO) {
        val start = SystemClock.elapsedRealtime()
        val width = metadata.dimensions.width
        val height = metadata.dimensions.height
        val reads = mutableListOf<RandomAccessFile>()
        val writers = mutableListOf<GrayscalePngWriter>()
        val combined = createBitmap(width, 1)
        val layer = createBitmap(width, 1)
        val canvas = Canvas(combined)
        val paint = Paint().apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.LIGHTEN)
            isAntiAlias = false
        }
        val alpha = TransparencyState()
        val row = ByteArray(width)
        val pixels = IntArray(width)
        var complete = false

        try {
            for (name in CLASS_NAMES) {
                reads += RandomAccessFile(File(work(id), "$name.raw"), "r")

                val output = File(pending(id), "${name}_prediction.png")
                    .outputStream()
                    .buffered()
                writers += GrayscalePngWriter(output, width, height)
            }

            val output = File(pending(id), ASSEMBLED_MASK_NAME)
                .outputStream()
                .buffered()
            writers += GrayscalePngWriter(output, width, height)

            for (y in 0 until height) {
                currentCoroutineContext().ensureActive()
                canvas.drawColor(Color.BLACK)
                for (c in CLASS_NAMES.indices) {
                    reads[c].readFully(row)
                    writers[c].row(row)
                    for (x in 0 until width) {
                        val gray = row[x].toInt() and 255
                        pixels[x] = Color.rgb(gray, gray, gray)
                    }

                    layer.setPixels(pixels, 0, width, 0, 0, width, 1)
                    paint.alpha = (alpha[c] * 255).toInt().coerceIn(0, 255)
                    canvas.drawBitmap(layer, 0f, 0f, paint)
                }
                combined.getPixels(pixels, 0, width, 0, 0, width, 1)
                for (x in 0 until width) row[x] = (pixels[x] and 255).toByte()
                writers.last().row(row)
                if (y % 32 == 0 || y == height - 1) onProgress(y + 1L, height.toLong())
            }
            // Close before declaring metadata complete: compression and I/O errors must propagate.
            while (writers.isNotEmpty()) writers.removeAt(0).close()
            saveMetadata(id, width, height, start, metadata)
            complete = true
        } finally {
            writers.forEach { runCatching { it.close() } }
            reads.forEach { runCatching { it.close() } }
            combined.recycle(); layer.recycle()
            if (!complete) pending(id).deleteRecursively()
        }
    }

    override suspend fun publish(id: String): String = withContext(Dispatchers.IO) {
        val destination = File(resultRoot(), validId(id))
        check(!destination.exists() && pending(id).renameTo(destination)) {
            "Не удалось опубликовать результат"
        }
        destination.absolutePath
    }
    override suspend fun cleanup(id: String) = withContext(Dispatchers.IO) {
        work(id).deleteRecursively()
        pending(id).deleteRecursively()
        Unit
    }

    override suspend fun finalizeTiming(id: String, totalTimeMs: Long) = withContext(Dispatchers.IO) {
        require(totalTimeMs >= 0)
        val destination = File(resultRoot(), validId(id))
        check(ResultMetadataReader.isPending(destination)) { "Result is not awaiting timing finalization" }
        val file = AtomicFile(File(destination, "metadata.json"))
        val json = JSONObject(file.openRead().bufferedReader().use { it.readText() })
        check(json.getInt("schemaVersion") == 3 && json.getString("taskId") == id)
        check(!json.getBoolean("complete")) { "Result timing is already finalized" }
        json.put("totalTimeMs", totalTimeMs)
        json.put("totalTimeMeasurement", "controllerStartThroughPublicationAndCleanup")
        json.put("complete", true)
        val stream = file.startWrite()
        try {
            stream.write(json.toString().toByteArray(Charsets.UTF_8))
            file.finishWrite(stream)
        } catch (failure: IOException) {
            file.failWrite(stream)
            throw failure
        }
        // Kept across rename and atomic metadata replacement, including process death.
        check(File(destination, ResultMetadataReader.INCOMPLETE_MARKER).delete()) {
            "Не удалось завершить публикацию результата"
        }
    }

    private fun saveMetadata(
        taskId: String,
        width: Int,
        height: Int,
        startTime: Long,
        metadata: RunMetadata,
    ) {
        val assemblyTimeMs = (SystemClock.elapsedRealtime() - startTime).coerceAtLeast(0)
        val json = JSONObject().apply {
            put("schemaVersion", 3)
            put("complete", false)
            put("taskId", taskId)
            put("width", width)
            put("height", height)
            put("executionTimeMs", metadata.inferenceMs)
            put("assemblyTimeMs", assemblyTimeMs)
            put("memoryUsageBytes", metadata.peakJavaHeapBytes)
            put("memoryMeasurement", "sampledJavaHeapPeakDuringSegmentation")
            put("backend", metadata.backend.name)
            put("accelerator", metadata.accelerator)
            put("modelSha256", metadata.modelFingerprint)
            put("threshold", 0.5)
            put("algorithmVersion", "global-tiles-256-192-border32-v1")
            put("createdAtMs", System.currentTimeMillis())
        }
        File(pending(taskId), "metadata.json").writeText(json.toString())
    }

    companion object {
        private const val ASSEMBLED_MASK_NAME = "united_mask.png"
    }
}
