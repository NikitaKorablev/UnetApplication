package ru.unet_app.segmentation.domain

interface SegmentationRunner {
    suspend fun run(request: TaskRequest, progress: suspend (Progress) -> Unit)
}
