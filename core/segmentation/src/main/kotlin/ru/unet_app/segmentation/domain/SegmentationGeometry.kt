package ru.unet_app.segmentation.domain

data class Dimensions(val width: Int, val height: Int) {
    init {
        require(width >= TILE_SIZE && height >= TILE_SIZE) {
            "Изображение должно быть не меньше 256×256"
        }
    }

    val pixels: Long get() = width.toLong() * height
}

data class Region(val x: Int, val y: Int, val width: Int, val height: Int) {
    val right: Int get() = x + width
    val bottom: Int get() = y + height
}

data class TilePosition(val x: Int, val y: Int)
