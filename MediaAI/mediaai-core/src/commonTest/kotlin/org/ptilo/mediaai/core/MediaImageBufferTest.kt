package org.ptilo.mediaai.core

import org.ptilo.mediaai.core.comic.OcrTextRegion
import org.ptilo.mediaai.core.comic.scaledBy
import org.ptilo.mediaai.core.image.ColorRgb
import org.ptilo.mediaai.core.image.SimpleMediaImageBuffer
import kotlin.test.Test
import kotlin.test.assertEquals

class MediaImageBufferTest {

    @Test
    fun testPixelOperationsAndCrop() {
        val buffer = SimpleMediaImageBuffer(10, 10)
        val red = ColorRgb(255, 0, 0, 255)
        buffer.setPixel(2, 3, red)

        val retrieved = buffer.getPixel(2, 3)
        assertEquals(255, retrieved.r)
        assertEquals(0, retrieved.g)
        assertEquals(0, retrieved.b)
        assertEquals(255, retrieved.a)

        val cropped = buffer.crop(1, 1, 4, 4)
        assertEquals(4, cropped.width)
        assertEquals(4, cropped.height)
        val croppedPixel = cropped.getPixel(1, 2)
        assertEquals(255, croppedPixel.r)
    }

    @Test
    fun testOcrRegionScaling() {
        val region = OcrTextRegion(
            text = "こんにちは",
            cx = 100f,
            cy = 150f,
            width = 50f,
            height = 80f,
            angle = 0f,
            orientation = 1,
            prob = 0.95f,
            corners = listOf(50f to 50f, 150f to 50f)
        )

        val scaled = region.scaledBy(2.0f)
        assertEquals(200f, scaled.cx)
        assertEquals(300f, scaled.cy)
        assertEquals(100f, scaled.width)
        assertEquals(160f, scaled.height)
        assertEquals(100f to 100f, scaled.corners[0])
    }
}
