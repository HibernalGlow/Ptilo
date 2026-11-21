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
        // 拖宽到 >= 520dp 净宽时自动激活双轨
        val result = solveZeroScrollSidebarLayout(
            availableWidthDp = 560f,
            availableHeightDp = 780f,
            imageAspectRatio = 1600f / 2400f,
            pageCount = 1
        )
        assertEquals(SidebarTopology.DUAL_RAIL, result.topology)
        assertTrue(result.fillEfficiency >= 0.95f, "Expected fillEfficiency >= 0.95, got ${result.fillEfficiency}")
    }
}
