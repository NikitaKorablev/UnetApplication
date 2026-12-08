package ru.unet_app.segmentation.service

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import ru.unet_app.segmentation.domain.Backend
import ru.unet_app.segmentation.domain.CLASS_COUNT
import ru.unet_app.segmentation.domain.TILE_SIZE
import ru.unet_app.segmentation.service.internal.unet.data.unetmodels.PyTorchModel
import ru.unet_app.segmentation.service.internal.unet.data.unetmodels.TFLiteModel
import ru.unet_app.segmentation.service.internal.unet.data.unetmodels.TileModelFactory
import java.security.MessageDigest

@RunWith(AndroidJUnit4::class)
class ModelAndroidTest {
    @Test fun pytorchModel_producesSixClassTile() = checkModel(Backend.PYTORCH)
    @Test fun liteRtModel_producesSixClassTile() = checkModel(Backend.LITERT)

    private fun checkModel(backend: Backend) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val factory = TileModelFactory(context)
        val asset = when (backend) {
            Backend.PYTORCH -> "traced_model.pt"
            Backend.LITERT -> "tiny_unet_v3.tflite"
        }
        val expectedFingerprint = assetFingerprint(context, asset)
        val first = factory.open(backend)
        first.use { session ->
            when (backend) {
                Backend.PYTORCH -> {
                    assertTrue(session is PyTorchModel)
                    assertEquals("CPU", session.accelerator)
                }
                Backend.LITERT -> {
                    assertTrue(session is TFLiteModel)
                    assertTrue(session.accelerator in setOf("GPU", "CPU"))
                }
            }
            assertEquals(expectedFingerprint, session.fingerprint)
            assertThrows(IllegalArgumentException::class.java) {
                session.predict(FloatArray(TILE_SIZE * TILE_SIZE - 1))
            }
            val inputs = listOf(
                FloatArray(TILE_SIZE * TILE_SIZE),
                FloatArray(TILE_SIZE * TILE_SIZE) { (it % 256) / 255f }
            )
            for (input in inputs) {
                val output = session.predict(input)
                assertEquals(CLASS_COUNT * TILE_SIZE * TILE_SIZE, output.size)
                assertTrue(output.all { it.isFinite() })
            }
        }
        factory.open(backend).use { second ->
            assertNotSame(first, second)
            assertEquals(expectedFingerprint, second.fingerprint)
            val output = second.predict(FloatArray(TILE_SIZE * TILE_SIZE))
            assertEquals(CLASS_COUNT * TILE_SIZE * TILE_SIZE, output.size)
            assertTrue(output.all { it.isFinite() })
        }
    }

    private fun assetFingerprint(context: Context, asset: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        context.assets.open(asset).use { stream ->
            val buffer = ByteArray(8192)
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") {
            "%02x".format(it.toInt() and 255)
        }
    }
}
