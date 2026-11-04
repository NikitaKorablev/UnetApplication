package ru.unet_app.segmentation.domain

enum class Backend { PYTORCH, LITERT }

interface SegmentationModelSession : AutoCloseable {
    val accelerator: String
    val fingerprint: String
    /** NCHW float input. Output is channel-first and must be consumed before the next call. */
    fun predict(input: FloatArray): FloatArray
}

fun interface SegmentationModelFactory { fun open(backend: Backend): SegmentationModelSession }
