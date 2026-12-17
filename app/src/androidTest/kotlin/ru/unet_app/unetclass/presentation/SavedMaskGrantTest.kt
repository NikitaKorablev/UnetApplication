package ru.unet_app.unetclass.presentation

import android.content.Context
import android.content.Intent
import android.os.Environment
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SavedMaskGrantTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val testPackage = instrumentation.context.packageName
    private val appRoot = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "UnetClass")
    private val viewer = SavedMaskViewer(context)
    private var result: File? = null

    @Before
    fun setUp() {
        clearProbeResult()
    }

    @After
    fun tearDown() {
        result?.deleteRecursively()
        clearProbeResult()
    }

    @Test
    fun otherAppCanReadOnlyTheGrantedMaskUri() = runBlocking {
        val directory = publishResult()
        val intent = viewer.prepare(directory.absolutePath).apply {
            setClassName(testPackage, PROBE_ACTIVITY)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        context.startActivity(intent)
        val probe = awaitProbeResult()

        assertEquals("ok", probe["read"])
        assertEquals("denied", probe["write"])
        assertEquals("denied", probe["sibling"])
        assertTrue(File(directory, "united_mask.png").isFile)
    }

    @Test
    fun otherAppCannotReadWithoutTheGrantFlag() = runBlocking {
        val directory = publishResult()
        val intent = viewer.prepare(directory.absolutePath).apply {
            flags = 0
            setClassName(testPackage, PROBE_ACTIVITY)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        context.startActivity(intent)
        val probe = awaitProbeResult()

        assertEquals("denied", probe["read"])
    }

    private fun publishResult(): File {
        val directory = File(appRoot, "grant-${System.nanoTime()}").apply { mkdirs() }
        result = directory
        File(directory, "united_mask.png").writeBytes(byteArrayOf(5, 4, 3))
        File(directory, "mitochondria_prediction.png").writeBytes(byteArrayOf(1))
        File(directory, "metadata.json").writeText(
            JSONObject().put("schemaVersion", 3).put("complete", true).toString(),
        )
        return directory
    }

    private fun awaitProbeResult(): Map<String, String> {
        val deadline = System.currentTimeMillis() + TIMEOUT_MS
        while (System.currentTimeMillis() < deadline) {
            val text = shell("run-as $testPackage cat files/${"grant-result.txt"}").trim()
            if (text.isNotEmpty()) {
                return text.lines()
                    .mapNotNull { line ->
                        line.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] }
                    }
                    .toMap()
            }
            Thread.sleep(POLL_MS)
        }
        throw AssertionError("Probe did not report a result")
    }

    private fun clearProbeResult() {
        shell("run-as $testPackage rm -f files/${"grant-result.txt"}")
    }

    private fun shell(command: String): String {
        val descriptor = instrumentation.uiAutomation.executeShellCommand(command)
        return ParcelFileDescriptor.AutoCloseInputStream(descriptor).use {
            it.readBytes().toString(Charsets.UTF_8)
        }
    }

    private companion object {
        const val PROBE_ACTIVITY = "ru.unet_app.unetclass.presentation.GrantProbeActivity"
        const val TIMEOUT_MS = 15_000L
        const val POLL_MS = 250L
    }
}
