package ru.unet_app.datastore.segmentation

import android.content.Context
import android.os.Environment
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ru.unet_app.datastore.data.ResultMetadataReader
import java.io.File
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
class FileSegmentationResultStoreTimingTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val store = FileSegmentationResultStore(context)

    @Test
    fun `finalization preserves diagnostic metadata and releases readiness marker`() = runTest {
        val directory = unpublishedResult()
        try {
            assertNull(ResultMetadataReader.read(directory))
            store.finalizeTiming(directory.name, 1250)
            assertFalse(ResultMetadataReader.isPending(directory))
            assertEquals(1250L, ResultMetadataReader.read(directory)!!.processingTimeMs)
            val json = JSONObject(File(directory, "metadata.json").readText())
            assertEquals(20L, json.getLong("executionTimeMs"))
            assertEquals(1000L, json.getLong("assemblyTimeMs"))
            assertEquals("original-model", json.getString("modelSha256"))
            assertTrue(json.getBoolean("complete"))
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun `failed finalization leaves result hidden and unrelated metadata intact`() = runTest {
        val directory = unpublishedResult()
        try {
            val file = File(directory, "metadata.json")
            val original = JSONObject(file.readText()).put("taskId", "different-task").toString()
            file.writeText(original)
            try {
                store.finalizeTiming(directory.name, 1250)
                fail("Expected ownership validation failure")
            } catch (_: IllegalStateException) {
                // A result belonging to another task must never be changed.
            }
            assertEquals(original, file.readText())
            assertTrue(ResultMetadataReader.isPending(directory))
            assertNull(ResultMetadataReader.read(directory))
        } finally {
            directory.deleteRecursively()
        }
    }

    private fun unpublishedResult(): File {
        val id = "timing-${UUID.randomUUID()}"
        val directory = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "UnetClass/$id")
        check(directory.mkdirs())
        File(directory, ResultMetadataReader.INCOMPLETE_MARKER).createNewFile()
        File(directory, "metadata.json").writeText(
            JSONObject().put("schemaVersion", 3).put("complete", false).put("taskId", id)
                .put("width", 256).put("height", 256).put("executionTimeMs", 20)
                .put("memoryUsageBytes", 1024).put("assemblyTimeMs", 1000)
                .put("modelSha256", "original-model").toString()
        )
        return directory
    }
}
