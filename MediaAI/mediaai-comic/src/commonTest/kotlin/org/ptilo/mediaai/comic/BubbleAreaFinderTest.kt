package org.ptilo.mediaai.comic

import org.ptilo.mediaai.core.comic.DetectionBox
import org.ptilo.mediaai.core.comic.OcrTextRegion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BubbleAreaFinderTest {

    @Test
    fun testMangaReadingOrderSortsTopToBottomRightToLeft() {
        // 创建位于同一行（cy 接近）但 cx 不同的两个区域
        val rightRegion = OcrTextRegion(
            text = "右侧文字",
            cx = 400f,
            cy = 100f,
            width = 50f,
            height = 80f,
            angle = 0f,
            orientation = 1,
            prob = 0.9f
        )
        val leftRegion = OcrTextRegion(
            text = "左侧文字",
            cx = 100f,
            cy = 105f,
            width = 50f,
            height = 80f,
            angle = 0f,
            orientation = 1,
            prob = 0.9f
        )
        // 创建位于下一行（cy 明显更大）的区域
        val bottomRegion = OcrTextRegion(
            text = "下方文字",
            cx = 300f,
            cy = 300f,
            width = 60f,
            height = 90f,
            angle = 0f,
            orientation = 1,
            prob = 0.9f
        )

        val input = listOf(leftRegion, bottomRegion, rightRegion)
        val sorted = BubbleAreaFinder.mangaReadingOrder(input)

        assertEquals(3, sorted.size)
        // 第一行优先：右侧文字先于左侧文字
        assertEquals("右侧文字", sorted[0].text)
        assertEquals("左侧文字", sorted[1].text)
        // 第二行排在最后
        assertEquals("下方文字", sorted[2].text)
    }

    @Test
    fun testMatchBoxesToBubblesExpandsTextBoxWithBalloonBoundary() {
        // 气泡框：(x1=50, y1=50, x2=200, y2=300, classId=1)
        val balloon = DetectionBox(
            x1 = 50f,
            y1 = 50f,
            x2 = 200f,
            y2 = 300f,
            score = 0.95f,
            classId = 1
        )
        // 文字框：位于气泡内部 (x1=80, y1=80, x2=150, y2=250, classId=0)
        val textBox = DetectionBox(
            x1 = 80f,
            y1 = 80f,
            x2 = 150f,
            y2 = 250f,
            score = 0.88f,
            classId = 0
        )

        val regions = BubbleAreaFinder.matchBoxesToBubbles(listOf(balloon, textBox))

        assertEquals(1, regions.size)
        val region = regions[0]
        // 边界应当扩展至气泡尺寸 (width = 200 - 50 = 150, height = 300 - 50 = 250)
        assertEquals(150f, region.width)
        assertEquals(250f, region.height)
        assertEquals(125f, region.cx)
        assertEquals(175f, region.cy)
        assertEquals(1, region.orientation) // 竖排文字 (h > w * 1.2)
        assertTrue(region.prob >= 0.88f)
    }
}
