package ru.unet_app.segmentation.service.internal.unet.data

import android.graphics.Bitmap

internal data class ImageStitcherResult(
    val unitedMask: Bitmap, // Финальная маска (как сейчас)
    val classMasks: List<Bitmap> // Маски для каждого класса
)
