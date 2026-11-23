package org.ptilo.mediaai.comic

import org.ptilo.mediaai.core.comic.DetectionBox
import org.ptilo.mediaai.core.comic.OcrTextRegion
import org.ptilo.mediaai.core.image.ColorRgb
import org.ptilo.mediaai.core.image.SimpleMediaImageBuffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MangaPipelineTest {

    @Test
    fun testTextEraserCleansThresholdPixels() {
        val image = SimpleMediaImageBuffer(50, 50)
        val black = ColorRgb(0, 0, 0)
        val white = ColorRgb(255, 255, 255)

        for (y in 0 until 50) {
            for (x in 0 until 50) {
                image.setPixel(x, y, white)
            }
        }
        for (y in 20..30) {
            for (x in 20..30) {
                image.setPixel(x, y, black)
            }
        }

        val region = OcrTextRegion(
            text = "TEST",
            cx = 25f,
            cy = 25f,
            width = 15f,
            height = 15f,
            angle = 0f,
            orientation = 0,
            prob = 0.9f,
            corners = listOf(15f to 15f, 35f to 15f, 35f to 35f, 15f to 35f)
        )

        TextEraser.eraseText(image, listOf(region))
        val centerPixel = image.getPixel(25, 25)
        assertEquals(255, centerPixel.r)
        assertEquals(255, centerPixel.g)
        assertEquals(255, centerPixel.b)
    }

    @Test
    fun testTextRendererLayoutsLines() {
        val region = OcrTextRegion(
            text = "orig",
            cx = 100f,
            cy = 100f,
            width = 100f,
            height = 100f,
            angle = 0f,
            orientation = 0,
            prob = 0.99f,
            corners = listOf(50f to 50f, 150f to 50f, 150f to 150f, 50f to 150f)
        )

        val translations = mapOf(0 to "这是一个测试翻译句子")
        val blocks = TextRenderer.layoutTranslations(listOf(region), translations)

        assertEquals(1, blocks.size)
        val block = blocks[0]
        assertTrue(block.lines.isNotEmpty())
        assertTrue(block.fontSize >= 3f)
    }
}
