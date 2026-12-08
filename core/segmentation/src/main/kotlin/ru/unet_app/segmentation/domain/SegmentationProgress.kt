package ru.unet_app.segmentation.domain

enum class Stage { PREPARING, MODEL_LOADING, SEGMENTING, ASSEMBLING, SAVING }

data class Progress(
    val stage: Stage = Stage.PREPARING,
    val completed: Long = 0,
    val total: Long = 0,
    val remainingMs: Long? = null,
)
