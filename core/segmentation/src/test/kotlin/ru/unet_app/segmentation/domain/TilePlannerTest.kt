package ru.unet_app.segmentation.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TilePlannerTest {
    private val planner = TilePlanner()

    @Test
    fun `tile grid keeps shifted final tile`() {
        val tiles = planner.tiles(Dimensions(500, 400)).toList()

        assertEquals(TilePosition(0, 0), tiles.first())
        assertTrue(tiles.contains(TilePosition(244, 0)))
        assertTrue(tiles.contains(TilePosition(0, 144)))
        assertTrue(tiles.contains(TilePosition(244, 144)))
    }

    @Test
    fun `write region excludes tile margins`() {
        assertEquals(Region(32, 32, 192, 192), planner.writeRegion(Dimensions(500, 400), TilePosition(0, 0)))
        assertEquals(Region(276, 32, 192, 192), planner.writeRegion(Dimensions(500, 400), TilePosition(244, 0)))
    }
}
