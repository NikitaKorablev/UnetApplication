package ru.unet_app.datastore.segmentation

import android.content.Context
import android.graphics.*
import android.os.Environment
import android.os.SystemClock
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import ru.unet_app.model.TransparencyState
import ru.unet_app.segmentation.domain.*
import ru.unet_app.segmentation.domain.Region
import java.io.File
import java.io.RandomAccessFile
import javax.inject.Inject
import javax.inject.Singleton
import androidx.core.graphics.createBitmap

@Singleton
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

    private fun saveMetadata(
        taskId: String,
        width: Int,
        height: Int,
        startTime: Long,
        metadata: RunMetadata,
    ) {
        val json = JSONObject().apply {
            put("schemaVersion", 2)
            put("taskId", taskId)
            put("width", width)
            put("height", height)
            put("executionTimeMs", metadata.inferenceMs)
            put("totalTimeMs",
                metadata.elapsedMs + SystemClock.elapsedRealtime() - startTime)
            put("assemblyTimeMs", SystemClock.elapsedRealtime() - startTime)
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
