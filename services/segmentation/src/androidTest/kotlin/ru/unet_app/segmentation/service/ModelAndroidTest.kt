package ru.unet_app.segmentation.service

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import ru.unet_app.segmentation.domain.Backend
import ru.unet_app.segmentation.domain.CLASS_COUNT
import ru.unet_app.segmentation.domain.TILE_SIZE
import ru.unet_app.segmentation.service.internal.unet.data.unetmodels.TileModelFactory

@RunWith(AndroidJUnit4::class)
class ModelAndroidTest {
    @Test fun pytorchModel_producesSixClassTile() = checkModel(Backend.PYTORCH)
    @Test fun liteRtModel_producesSixClassTile() = checkModel(Backend.LITERT)

    private fun checkModel(backend: Backend) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        TileModelFactory(context).open(backend).use { session ->
            val output = session.predict(FloatArray(TILE_SIZE * TILE_SIZE))
            assertEquals(CLASS_COUNT * TILE_SIZE * TILE_SIZE, output.size)
            assertTrue(output.all { it.isFinite() })
        }
    }
}
