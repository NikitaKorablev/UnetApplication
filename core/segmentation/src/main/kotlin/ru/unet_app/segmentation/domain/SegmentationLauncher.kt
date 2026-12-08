package ru.unet_app.segmentation.domain

sealed interface LaunchResult {
    data class Started(val taskId: String) : LaunchResult
    data object Busy : LaunchResult
    data class Failed(val message: String) : LaunchResult
}

interface SegmentationLauncher {
    suspend fun start(source: String, backend: Backend): LaunchResult
    fun cancel(taskId: String)
}
