package org.nsh07.pomodoro.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PtiloCompactIllustInspectorTest {
    @Test
    fun `portrait phone and narrow desktop never use the scrolling overlay`() {
        assertEquals(CompactInspectorPlacement.Stacked, compactInspectorPlacement(360f, 660f, isPhone = true))
        assertEquals(CompactInspectorPlacement.Stacked, compactInspectorPlacement(396f, 750f, isPhone = false))
    }

    @Test
    fun `short landscape puts information next to the media`() {
        assertEquals(CompactInspectorPlacement.Beside, compactInspectorPlacement(640f, 256f, isPhone = true))
        assertEquals(CompactInspectorPlacement.Beside, compactInspectorPlacement(800f, 320f, isPhone = false))
    }

    @Test
    fun `short sidebars use compact rows without changing spacious desktop layouts`() {
        assertEquals(CompactInspectorPlacement.Stacked, compactInspectorPlacement(460f, 520f, isPhone = false))
        assertNull(compactInspectorPlacement(520f, 720f, isPhone = false))
    }

    @Test
    fun `ultra tall artwork reclaims left and right letterbox bands for title and actions`() {
        val overlay = computeMediaLetterboxOverlay(
            slotWidthDp = 340f,
            slotHeightDp = 360f,
            imageAspectRatio = 1000f / 2200f
        )
        assertEquals(MediaLetterboxOverlay.SideTitleAndActions, overlay)
    }

    @Test
    fun `moderately tall artwork floats actions in right letterbox band`() {
        val overlay = computeMediaLetterboxOverlay(
            slotWidthDp = 340f,
            slotHeightDp = 300f,
            imageAspectRatio = 0.78f
        )
        assertEquals(MediaLetterboxOverlay.SideActionsOnly, overlay)
    }

    @Test
    fun `wide artwork in beside slot reclaims top and bottom letterbox bands`() {
        val overlay = computeMediaLetterboxOverlay(
            slotWidthDp = 315f,
            slotHeightDp = 244f,
            imageAspectRatio = 1600f / 900f
        )
        assertEquals(MediaLetterboxOverlay.TopBottomTitleAndActions, overlay)
    }

    @Test
    fun `tightly fitted artwork keeps standard non-floating layout`() {
        val overlay = computeMediaLetterboxOverlay(
            slotWidthDp = 340f,
            slotHeightDp = 240f,
            imageAspectRatio = 340f / 240f
        )
        assertEquals(MediaLetterboxOverlay.None, overlay)
    }

    @Test
    fun `short views shrink filmstrip height gracefully while preserving single row`() {
        val plan = inspectorRelatedTiles(300f, 48f, 12)
        assertEquals(1, plan.rows)
        assertEquals(2, plan.columns)
        assertEquals(48f, plan.sizeDp)
    }

    @Test
    fun `expanded auto layout enforces readable column floor instead of cramming tiny squares`() {
        val plan = inspectorRelatedTiles(404f, 176f, 12, expanded = true)
        assertEquals(3, plan.columns)
        assertTrue(plan.sizeDp >= MICRO_MASONRY_MIN_READABLE_COL_DP)
        assertTrue(plan.columns * plan.sizeDp + (plan.columns - 1) * 6f <= 404.5f)
        assertEquals(1, inspectorRelatedTiles(404f, 400f, 4).rows)
    }

    @Test
    fun `comment preview starts with readable content and has a fallback for empty text`() {
        assertEquals("画得真好。 喜欢色彩。", inspectorCommentPreviewText("  \r\n  画得真好。\n喜欢色彩。 "))
        assertEquals("无文字内容 · 查看评论", inspectorCommentPreviewText(" \r\n "))
    }
}
