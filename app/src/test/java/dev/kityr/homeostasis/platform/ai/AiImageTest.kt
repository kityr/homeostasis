package dev.kityr.homeostasis.platform.ai

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AiImageTest {
    @Test
    fun scaleDimensionsMatchesReferenceVectors() {
        assertEquals(1024 to 768, AiImage.scaleDimensions(4000, 3000, 1024))
        assertEquals(512 to 1024, AiImage.scaleDimensions(1000, 2000, 1024))
        assertEquals(1024 to 512, AiImage.scaleDimensions(2048, 1024, 1024))
        assertEquals(800 to 600, AiImage.scaleDimensions(800, 600, 1024))
        assertEquals(1 to 1, AiImage.scaleDimensions(10, 1, 1))
        assertNull(AiImage.scaleDimensions(0, 100, 1024))
        assertNull(AiImage.scaleDimensions(100, 100, 0))
    }

    @Test
    fun sampleSizeAvoidsUnderResolution() {
        assertEquals(1, AiImage.sampleSize(1024, 768, 1024))
        assertEquals(2, AiImage.sampleSize(2048, 1024, 1024))
        assertEquals(2, AiImage.sampleSize(4000, 3000, 1024))
        assertEquals(1, AiImage.sampleSize(0, 10, 1024))
    }
}
