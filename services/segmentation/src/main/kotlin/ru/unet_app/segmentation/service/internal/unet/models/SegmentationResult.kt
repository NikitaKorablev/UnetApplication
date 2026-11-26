package ru.unet_app.segmentation.service.internal.unet.models

internal data class SegmentationResult(
    val labeledData: LabeledData,
    val totalTimeMs: Long,
    val memoryUsageBytes: Long = 0L
)
