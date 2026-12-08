package ru.unet_app.segmentation.domain

interface ImageTileSource : AutoCloseable {
    val dimensions: Dimensions
    suspend fun read(tile: TilePosition): FloatArray
}

fun interface ImageSourceFactory { suspend fun open(request: TaskRequest): ImageTileSource }
