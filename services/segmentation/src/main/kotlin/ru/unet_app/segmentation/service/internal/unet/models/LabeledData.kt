@file:Suppress("MagicNumber") // ARGB channel values are image format constants.

package ru.unet_app.segmentation.service.internal.unet.models

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.util.Log
import androidx.core.graphics.createBitmap
import ru.unet_app.model.TransparencyState
import ru.unet_app.segmentation.service.internal.unet.models.classes.Axon
import ru.unet_app.segmentation.service.internal.unet.models.classes.BaseLabel
import ru.unet_app.segmentation.service.internal.unet.models.classes.Boundaries
import ru.unet_app.segmentation.service.internal.unet.models.classes.Mitochondria
import ru.unet_app.segmentation.service.internal.unet.models.classes.MitochondriaBoundaries
import ru.unet_app.segmentation.service.internal.unet.models.classes.PSD
import ru.unet_app.segmentation.service.internal.unet.models.classes.Vesicles

internal data class LabeledData(
    val mitochondria: Mitochondria,
    val psd: PSD,
    val vesicles: Vesicles,
    val axon: Axon,
    val boundaries: Boundaries,
    val mitochondriaBoundaries: MitochondriaBoundaries
) {
    init {
        require(mitochondria.height == psd.height &&
                mitochondria.width == psd.width &&
                vesicles.height == psd.height &&
                vesicles.width == psd.width &&
                axon.height == psd.height &&
                axon.width == psd.width &&
                boundaries.height == psd.height &&
                boundaries.width == psd.width &&
                mitochondriaBoundaries.height == psd.height &&
                mitochondriaBoundaries.width == psd.width) {
            "All labels must have the same height and width."
        }
    }

    val labels: List<BaseLabel>
        get() = listOf(
            mitochondria,
            psd,
            vesicles,
            axon,
            boundaries,
            mitochondriaBoundaries
        )

    val width: Int
        get() = psd.width
    val height: Int
        get() = psd.height

    fun unitedMask(alphas: TransparencyState = TransparencyState()): Bitmap {
        val startTime = System.currentTimeMillis()
        val resultBitmap = createBitmap(width, height)
        val canvas = Canvas(resultBitmap)
        canvas.drawColor(Color.BLACK)

        val paint = Paint().apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.LIGHTEN)
            isAntiAlias = false
        }
        labels.forEach{ label ->
            val alphaFloat = alphas[label.type]
            paint.alpha = (alphaFloat * 255).toInt().coerceIn(0, 255)

            val bitmap = label.getMask().bitmap
            canvas.drawBitmap(bitmap, 0f, 0f, paint)
        }

        val duration = System.currentTimeMillis() - startTime
        Log.d("Analytics", "unitedMask execution time: $duration ms")
        return resultBitmap
    }

}
