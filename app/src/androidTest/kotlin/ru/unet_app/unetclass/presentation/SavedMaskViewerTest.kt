package ru.unet_app.unetclass.presentation

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SavedMaskViewerTest {
    private lateinit var context: Context
    private lateinit var appRoot: File
    private lateinit var legacyRoot: File
    private lateinit var viewer: SavedMaskViewer
    private val created = mutableListOf<File>()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        appRoot = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "UnetClass")
        legacyRoot = Files.createTempDirectory("legacy-pictures").toFile()
        viewer = SavedMaskViewer(context, legacyRoot)
    }

    @After
    fun tearDown() {
        created.forEach(File::deleteRecursively)
        legacyRoot.deleteRecursively()
        File(context.cacheDir, "mask-viewer").deleteRecursively()
    }

    @Test
    fun publishedResultIntentIsReadOnlyPngWithMaskUri() = runTest {
        val directory = result("published", png = byteArrayOf(1, 2, 3))

        val intent = viewer.prepare(directory.absolutePath)

        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("image/png", intent.type)
        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertEquals(0, intent.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        assertEquals("content", requireNotNull(intent.data).scheme)
        assertEquals("${context.packageName}.fileprovider", intent.data?.authority)
        assertTrue(intent.data.toString().endsWith("/united_mask.png"))
        assertArrayEquals(
            byteArrayOf(1, 2, 3),
            context.contentResolver.openInputStream(requireNotNull(intent.data))!!.use { it.readBytes() },
        )
    }

    @Test
    fun pendingAndUnfinishedResultsAreRejected() = runTest {
        val pending = File(appRoot, ".pending-test").apply {
            created += this
            mkdirs()
            writeMask(byteArrayOf(1))
        }
        assertRejected(pending)

        val incomplete = result("incomplete", png = byteArrayOf(1))
        File(incomplete, ".timing-incomplete").createNewFile()
        assertRejected(incomplete)

        val unfinishedJson = result("unfinished-json", png = byteArrayOf(1))
        File(unfinishedJson, "metadata.json").writeText(
            JSONObject().put("schemaVersion", 3).put("complete", false).toString(),
        )
        assertRejected(unfinishedJson)

        val hiddenNested = File(appRoot, ".hidden").apply {
            created += this
            mkdirs()
            File(this, "result").mkdirs()
            File(File(this, "result"), "united_mask.png").writeBytes(byteArrayOf(1))
        }
        assertRejected(File(hiddenNested, "result"))
    }

    @Test
    fun legacyResultIsCopiedIntoViewerCacheWithoutChangingBytes() = runTest {
        val directory = File(legacyRoot, "legacy-result").apply {
            mkdirs()
            writeMask(byteArrayOf(9, 8, 7))
        }

        val intent = viewer.prepare(directory.absolutePath)

        val uri = requireNotNull(intent.data)
        assertEquals("content", uri.scheme)
        assertTrue(uri.toString().contains("/viewer/"))
        assertArrayEquals(
            byteArrayOf(9, 8, 7),
            context.contentResolver.openInputStream(uri)!!.use { it.readBytes() },
        )
        assertTrue(File(directory, "united_mask.png").isFile)
    }

    @Test
    fun unknownDirectoryAndMissingMaskAreRejected() = runTest {
        val outside = Files.createTempDirectory("outside-results").toFile().also { created += it }
        try {
            assertRejected(outside)
            val missingMask = result("missing-mask", png = null)
            assertRejected(missingMask)
        } finally {
            outside.deleteRecursively()
        }
    }

    @Test
    fun onlyExpiredViewerCopiesAreRemoved() = runTest {
        val cache = File(context.cacheDir, "mask-viewer").apply { mkdirs() }
        val expired = File(cache, "mask-old.png").apply {
            writeBytes(byteArrayOf(1))
            setLastModified(System.currentTimeMillis() - 2L * 24 * 60 * 60 * 1000)
        }
        val fresh = File(cache, "mask-new.png").apply { writeBytes(byteArrayOf(2)) }

        viewer.cleanExpiredCopies()

        assertFalse(expired.exists())
        assertTrue(fresh.isFile)
    }

    private fun result(name: String, png: ByteArray?): File = File(appRoot, name).apply {
        created += this
        mkdirs()
        File(this, "metadata.json").writeText(JSONObject().put("schemaVersion", 3).put("complete", true).toString())
        if (png != null) writeMask(png)
    }

    private fun File.writeMask(bytes: ByteArray) {
        File(this, "united_mask.png").writeBytes(bytes)
    }

    private suspend fun assertRejected(directory: File) {
        try {
            viewer.prepare(directory.absolutePath)
            fail("Expected rejection for ${directory.absolutePath}")
        } catch (expected: IllegalArgumentException) {
            Unit
        } catch (expected: java.io.IOException) {
            Unit
        }
    }
}
