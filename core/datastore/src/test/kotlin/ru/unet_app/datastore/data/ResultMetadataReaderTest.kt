package ru.unet_app.datastore.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ResultMetadataReaderTest {
    @Test
    fun `total duration takes priority and inference remains available`() {
        val metadata = ResultMetadataReader.decode(base().put("totalTimeMs", 1250))!!
        assertEquals(1250L, metadata.processingTimeMs)
        assertEquals(20L, metadata.executionTimeMs)
    }

    @Test
    fun `legacy inference duration is a fallback`() {
        assertEquals(20L, ResultMetadataReader.decode(base())!!.processingTimeMs)
    }

    @Test
    fun `zero is valid and absent duration stays absent`() {
        assertEquals(0L, ResultMetadataReader.decode(base().put("totalTimeMs", 0))!!.processingTimeMs)
        val json = base()
        json.remove("executionTimeMs")
        assertNull(ResultMetadataReader.decode(json)!!.processingTimeMs)
        json.put("totalTimeMs", 50)
        assertEquals(50L, ResultMetadataReader.decode(json)!!.processingTimeMs)
    }

    @Test
    fun `invalid totals fall back without coercion`() {
        for (invalid in listOf(JSONObject.NULL, -1, 1.5, true, "oops", "12", 1e30)) {
            assertEquals(20L, ResultMetadataReader.decode(base().put("totalTimeMs", invalid))!!.processingTimeMs)
        }
        assertNull(ResultMetadataReader.decode(base().put("executionTimeMs", -1))!!.processingTimeMs)
    }

    @Test
    fun `new schema is unreadable until finalization`() {
        val json = base().put("schemaVersion", 3).put("totalTimeMs", 1250)
        assertFalse(ResultMetadataReader.isReady(json))
        assertNull(ResultMetadataReader.decode(json))
        json.put("complete", false)
        assertNull(ResultMetadataReader.decode(json))
        json.put("complete", true)
        assertTrue(ResultMetadataReader.isReady(json))
        assertEquals(1250L, ResultMetadataReader.decode(json)!!.processingTimeMs)
    }

    private fun base() = JSONObject()
        .put("width", 256)
        .put("height", 256)
        .put("memoryUsageBytes", 100)
        .put("executionTimeMs", 20)
}
