package ru.unet_app.segmentation.service.internal.unet.models

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import ru.unet_app.segmentation.service.internal.unet.models.classes.Axon
import ru.unet_app.segmentation.service.internal.unet.models.classes.Boundaries
import ru.unet_app.segmentation.service.internal.unet.models.classes.Mitochondria
import ru.unet_app.segmentation.service.internal.unet.models.classes.MitochondriaBoundaries
import ru.unet_app.segmentation.service.internal.unet.models.classes.PSD
import ru.unet_app.segmentation.service.internal.unet.models.classes.Vesicles


class SegmentationResultTest {

    @Test
    fun testCreation() {
        val result = SegmentationResult(
            labeledData = createMockLabeledData(),
            totalTimeMs = 1234L,
            memoryUsageBytes = 1024L * 1024L
        )

        assertEquals(1234L, result.totalTimeMs)
        assertEquals(1024L * 1024L, result.memoryUsageBytes)
        assertNotNull(result.labeledData)
    }

    @Test
    fun testDefaultMemoryUsage() {
        val result = SegmentationResult(
            labeledData = createMockLabeledData(),
            totalTimeMs = 100L
        )

        assertEquals(0L, result.memoryUsageBytes)
    }

    @Test
    fun testEquality() {
        val r1 = SegmentationResult(
            labeledData = createMockLabeledData(),
            totalTimeMs = 100L,
            memoryUsageBytes = 200L
        )
        val r2 = SegmentationResult(
            labeledData = createMockLabeledData(),
            totalTimeMs = 100L,
            memoryUsageBytes = 200L
        )
        val r3 = SegmentationResult(
            labeledData = createMockLabeledData(),
            totalTimeMs = 200L,
            memoryUsageBytes = 200L
        )

        assertEquals(100L, r1.totalTimeMs)
        assertNotEquals(r1.totalTimeMs, r3.totalTimeMs)
    }


    private fun createMockLabeledData(): LabeledData {
        return LabeledData(
            mitochondria = Mitochondria(Array(10) { FloatArray(10) }),
            PSD = PSD(Array(10) { FloatArray(10) }),
            vesicles = Vesicles(Array(10) { FloatArray(10) }),
            axon = Axon(Array(10) { FloatArray(10) }),
            boundaries = Boundaries(Array(10) { FloatArray(10) }),
            mitochondriaBoundaries = MitochondriaBoundaries(Array(10) { FloatArray(10) })
        )
    }
}