package ru.unet_app.datastore.segmentation

import android.media.ExifInterface
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ImageGeometryTest {
    @Test
    fun uprightOrientationsKeepAxes() {
        listOf(
            ExifInterface.ORIENTATION_NORMAL,
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL,
            ExifInterface.ORIENTATION_ROTATE_180,
            ExifInterface.ORIENTATION_FLIP_VERTICAL,
        ).forEach { orientation ->
            assertEquals(orientation.toString(), 768 to 576, orientedImageSize(768, 576, orientation).toPair())
        }
    }

    @Test
    fun transposedOrientationsSwapAxes() {
        listOf(
            ExifInterface.ORIENTATION_TRANSPOSE,
            ExifInterface.ORIENTATION_ROTATE_90,
            ExifInterface.ORIENTATION_TRANSVERSE,
            ExifInterface.ORIENTATION_ROTATE_270,
        ).forEach { orientation ->
            assertEquals(orientation.toString(), 576 to 768, orientedImageSize(768, 576, orientation).toPair())
        }
    }

    private fun android.util.Size.toPair() = width to height
}
