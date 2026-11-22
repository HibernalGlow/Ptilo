package org.nsh07.pomodoro.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PtiloDetailResponsiveLayoutTest {

    @Test
    fun portraitMultiPageSelectsSpreadWithHighFillAndZeroBlackBars() {
        // 类似 1800x2546 3P 在典型 430dp 侧栏里，应优先选择双页并排拼幅
        val result = solveZeroScrollSidebarLayout(
            availableWidthDp = 410f,
            availableHeightDp = 780f,
            imageAspectRatio = 1800f / 2546f,
            pageCount = 3
        )
        assertEquals(SidebarTopology.MULTI_SPREAD_TOP, result.topology)
        assertEquals(2, result.pagesVisible)
        assertTrue(result.fillEfficiency >= 0.95f, "Expected fillEfficiency >= 0.95, got ${result.fillEfficiency}")
    }

    @Test
    fun portraitSinglePageSelectsLSplitWithZeroLetterbox() {
        // 单张竖图 1P 在 420dp 侧栏里应选择 L 型分栏，且图片槽位按比例反算，填充率接近 100%
        val result = solveZeroScrollSidebarLayout(
            availableWidthDp = 400f,
            availableHeightDp = 780f,
            imageAspectRatio = 1600f / 2400f,
            pageCount = 1
        )
        assertEquals(SidebarTopology.L_SPLIT_TOP, result.topology)
        assertTrue(result.fillEfficiency >= 0.98f, "Expected zero-letterbox fill >= 0.98, got ${result.fillEfficiency}")
    }

    @Test
    fun landscapeSelectsFullTopStackWithExactAspectRatio() {
        // 横图 2560x1440 应选择全宽置顶，填充率 100%
        val result = solveZeroScrollSidebarLayout(
            availableWidthDp = 420f,
            availableHeightDp = 780f,
            imageAspectRatio = 2560f / 1440f,
            pageCount = 2
        )
        assertEquals(SidebarTopology.FULL_TOP_STACK, result.topology)
        assertTrue(result.fillEfficiency >= 0.98f, "Expected fillEfficiency >= 0.98, got ${result.fillEfficiency}")
    }

    @Test
    fun wideSidebarUnlocksDualRail() {
        // 拖宽到 >= 520dp 净宽时，竖图自动激活双轨并给主图足够大的显示面积
        val result = solveZeroScrollSidebarLayout(
            availableWidthDp = 560f,
            availableHeightDp = 780f,
            imageAspectRatio = 1600f / 2400f,
            pageCount = 1
        )
        assertEquals(SidebarTopology.DUAL_RAIL, result.topology)
        assertTrue(result.fillEfficiency >= 0.95f, "Expected fillEfficiency >= 0.95, got ${result.fillEfficiency}")
        assertTrue(result.renderedImageHeightDp >= 450f, "Expected generous portrait height, got ${result.renderedImageHeightDp}")
    }

    @Test
    fun squareArtworkInWideSidebarAvoidsCrampedDualRail() {
        // 类似 1798x1820 方图在宽侧栏下，应优先走全宽置顶以最大化主图面积，而非被压在窄左栏
        val result = solveZeroScrollSidebarLayout(
            availableWidthDp = 540f,
            availableHeightDp = 760f,
            imageAspectRatio = 1798f / 1820f,
            pageCount = 1
        )
        val safeBounds = computeMainMediaSafeBounds(540f, 760f, 1798f / 1820f)
        assertEquals(SidebarTopology.FULL_TOP_STACK, result.topology)
        assertTrue(
            result.renderedImageHeightDp >= safeBounds.minHeightDp,
            "Expected height >= ${safeBounds.minHeightDp}, got ${result.renderedImageHeightDp}"
        )
        assertTrue(result.renderedImageWidthDp >= 400f, "Expected wide square image >= 400dp, got ${result.renderedImageWidthDp}")
    }

    @Test
    fun mainMediaSafeBoundsProtectMinimumViewingArea() {
        val portraitBounds = computeMainMediaSafeBounds(420f, 760f, 0.75f)
        assertTrue(portraitBounds.minHeightDp >= 220f)
        assertTrue(portraitBounds.maxHeightDp <= 760f * 0.72f + 0.5f)
        assertTrue(portraitBounds.minWidthRatio >= 0.48f)

        val ultraWideBounds = computeMainMediaSafeBounds(420f, 760f, 2.2f)
        assertTrue(ultraWideBounds.minHeightDp <= 420f / 2.2f * 1.15f + 0.5f)
        assertTrue(ultraWideBounds.minWidthRatio >= 0.56f)
    }
}
