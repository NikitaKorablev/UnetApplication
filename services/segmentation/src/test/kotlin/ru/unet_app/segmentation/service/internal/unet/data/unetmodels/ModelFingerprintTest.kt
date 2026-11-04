package ru.unet_app.segmentation.service.internal.unet.data.unetmodels

import android.content.Context
import android.content.res.AssetManager
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException
import java.security.MessageDigest

class ModelFingerprintTest {
    private val context = mockk<Context>()
    private val assets = mockk<AssetManager>()

    @Test
    fun hashesAllAssetBytesAndClosesStream() {
        // More than two read buffers, including bytes with their high bit set.
        val bytes = ByteArray(20_000) { it.toByte() }
        var closed = false
        val stream = object : ByteArrayInputStream(bytes) {
            override fun close() {
                closed = true
                super.close()
            }
        }
        every { context.assets } returns assets
        every { assets.open("model") } returns stream
        val expected = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") {
            "%02x".format(it.toInt() and 255)
        }

        assertEquals(expected, modelFingerprint(context, "model"))
        assertTrue(closed)
    }

    @Test
    fun propagatesReadFailureAndClosesStream() {
        val failure = IOException("Read failed")
        var closed = false
        val stream = object : ByteArrayInputStream(byteArrayOf(1)) {
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int = throw failure

            override fun close() {
                closed = true
                super.close()
            }
        }
        every { context.assets } returns assets
        every { assets.open("model") } returns stream

        val actual = assertThrows(IOException::class.java) {
            modelFingerprint(context, "model")
        }
        assertSame(failure, actual)
        assertTrue(closed)
    }
}
