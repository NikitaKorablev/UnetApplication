package ru.unet_app.segmentation.domain

import kotlin.math.max
import kotlin.math.min

/** Планирует глобальную сетку тайлов и области их записи. */
class TilePlanner {
    private fun origins(length: Int): Sequence<Int> = sequence {
        var position = 0
        while (true) {
            val origin = min(position, length - TILE_SIZE)
            yield(origin)
            if (origin + TILE_SIZE == length) break
            position += TILE_STEP
        }
    }

    /** Возвращает все тайлы изображения в порядке сверху вниз и слева направо. */
    fun tiles(size: Dimensions): Sequence<TilePosition> = sequence {
        for (y in origins(size.height)) {
            for (x in origins(size.width)) {
                yield(TilePosition(x, y))
            }
        }
    }

    /** Возвращает область записи для центральной части тайла. */
    fun writeRegion(size: Dimensions, tile: TilePosition): Region {
        val left = max(tile.x + TILE_MARGIN, 0)
        val top = max(tile.y + TILE_MARGIN, 0)
        val right = min(tile.x + TILE_SIZE - TILE_MARGIN, size.width)
        val bottom = min(tile.y + TILE_SIZE - TILE_MARGIN, size.height)
        return Region(
            left, top,
            (right - left).coerceAtLeast(0),
            (bottom - top).coerceAtLeast(0)
        )
    }
}
