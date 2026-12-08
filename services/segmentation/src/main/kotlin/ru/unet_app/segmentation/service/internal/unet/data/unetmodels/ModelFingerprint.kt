package ru.unet_app.segmentation.service.internal.unet.data.unetmodels

import android.content.Context
import java.security.MessageDigest

/** SHA-256 of the asset bytes, used to identify the model version in result metadata. */
internal fun modelFingerprint(context: Context, asset: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
    context.assets.open(asset).use { stream ->
        val buffer = ByteArray(BUFFER_READ_SIZE)
        while (true) {
            val count = stream.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
        }
    }
    return digest.digest().joinToString("") {
        "%02x".format(it.toInt() and BYTE_MASK)
    }
}

private const val BUFFER_READ_SIZE = 8192
private const val BYTE_MASK = 0xFF
