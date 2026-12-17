package ru.unet_app.datastore.segmentation

import android.media.ExifInterface
import android.util.Size

fun ExifInterface.orientedSize(width: Int, height: Int): Size {
    val orientation = getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    return orientedImageSize(width, height, orientation)
}

internal fun orientedImageSize(width: Int, height: Int, orientation: Int): Size =
    if (orientation in ExifInterface.ORIENTATION_TRANSPOSE..ExifInterface.ORIENTATION_ROTATE_270) {
        Size(height, width)
    } else {
        Size(width, height)
    }
