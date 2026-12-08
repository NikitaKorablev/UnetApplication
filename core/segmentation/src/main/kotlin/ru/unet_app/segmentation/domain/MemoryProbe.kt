package ru.unet_app.segmentation.domain

data class MemorySnapshot(val heapLimit: Long, val heapUsed: Long, val available: Long, val low: Boolean)

fun interface MemoryProbe { fun snapshot(): MemorySnapshot }
