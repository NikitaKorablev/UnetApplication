package ru.unet_app.segmentation.domain

import kotlinx.coroutines.flow.StateFlow

interface SegmentationTaskRepository {
    val task: StateFlow<SegmentationTask?>
    suspend fun initialize()
    suspend fun reserve(request: TaskRequest): Boolean
    suspend fun running(id: String): Boolean
    suspend fun progress(id: String, value: Progress)
    suspend fun requestCancellation(id: String)
    suspend fun finish(id: String, status: TaskStatus, error: String? = null)
    /** Serializes cancellation with publication; returns false if cancellation won. */
    suspend fun publish(id: String, action: suspend () -> String): Boolean
}
