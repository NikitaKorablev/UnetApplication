package ru.unet_app.segmentation.domain

enum class TaskStatus { STARTING, RUNNING, STOPPING, SUCCEEDED, FAILED, CANCELLED, INTERRUPTED }

data class TaskRequest(val id: String, val source: String, val backend: Backend)

data class SegmentationTask(
    val request: TaskRequest,
    val status: TaskStatus = TaskStatus.STARTING,
    val progress: Progress = Progress(),
    val outputPath: String? = null,
    val error: String? = null,
) {
    val active: Boolean get() = status in setOf(
        TaskStatus.STARTING, TaskStatus.RUNNING, TaskStatus.STOPPING
    )
}
