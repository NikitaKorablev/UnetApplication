package ru.unet_app.segmentation.service.internal.unet.utils

internal class TimeMeasurementService {
    fun measureTime(block: () -> Unit): Long {
        val startTime = System.currentTimeMillis()
        block()
        return System.currentTimeMillis() - startTime
    }

    suspend fun measureTimeSuspend(block: suspend () -> Unit): Long {
        val startTime = System.currentTimeMillis()
        block()
        return System.currentTimeMillis() - startTime
    }
}
