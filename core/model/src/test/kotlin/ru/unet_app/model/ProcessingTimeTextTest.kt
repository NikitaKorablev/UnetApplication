package ru.unet_app.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ProcessingTimeTextTest {
    @Test
    fun `zero duration is displayed and missing duration has an explicit fallback`() {
        assertEquals("Время обработки: 0 мс", processingTimeText(0))
        assertEquals("Время обработки: 1250 мс", processingTimeText(1250))
        assertEquals("Нет данных о времени", processingTimeText(null))
    }
}
