package org.nsh07.pomodoro.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PtiloMicroMasonryGridTest {

    @Test
    fun autoModeEnforcesReadableColumnFloorInsteadOfFiveTinySquares() {
        // 320dp 宽容器：按可读下限 ≥116dp 应排 2 列（每列 ~156dp），绝不再挤成 5 列小方块
        val narrow = computeMicroMasonryPlan(widthDp = 320f)
        assertEquals(2, narrow.columns)
        assertTrue(narrow.columnWidthDp >= MICRO_MASONRY_MIN_READABLE_COL_DP)

        // 420dp 宽容器：升至 3 列，每列依然 ≥116dp
        val medium = computeMicroMasonryPlan(widthDp = 420f)
        assertEquals(3, medium.columns)
        assertTrue(medium.columnWidthDp >= MICRO_MASONRY_MIN_READABLE_COL_DP)

        // 专注瀑布流舞台（900dp 宽）：列宽 ≥144dp，最多 5 列
        val focus = computeMicroMasonryPlan(widthDp = 900f, focusStage = true, gapDp = 10f)
        assertEquals(5, focus.columns)
        assertTrue(focus.columnWidthDp >= MICRO_MASONRY_FOCUS_STAGE_COL_DP)
    }

    @Test
    fun crampedContainerDegradesGracefullyWithoutBreaking() {
        val tight = computeMicroMasonryPlan(widthDp = 200f)
        assertEquals(2, tight.columns)
        assertTrue(tight.columnWidthDp >= MICRO_MASONRY_CRAMPED_FALLBACK_DP)

        val ultraNarrow = computeMicroMasonryPlan(widthDp = 140f)
        assertEquals(1, ultraNarrow.columns)
    }

    @Test
    fun shortestColumnDistributionBalancesMixedAspectRatios() {
        // 第 1 张高竖图（0.62）放入列 0 后，接下来两张中横图（1.2）先落入列 1，第 4 张回到列 0 平衡总高
        val ratios = listOf(0.62f, 1.2f, 1.2f, 1.0f)
        val buckets = distributeMicroMasonryColumns(
            items = ratios.indices.toList(),
            columns = 2,
            aspectRatioOf = { ratios[it] }
        )
        assertEquals(listOf(0, 3), buckets[0])
        assertEquals(listOf(1, 2), buckets[1])
    }

    @Test
    fun filmstripPreservesProportionalWidthForPortraitAndLandscape() {
        val rowHeight = computeFilmstripRowHeightDp(widthDp = 380f, availableHeightDp = 140f)
        assertEquals(84f, rowHeight)
        val portraitW = computeFilmstripItemWidthDp(rowHeight, width = 800, height = 1400)
        val landscapeW = computeFilmstripItemWidthDp(rowHeight, width = 1600, height = 900)
        assertTrue(landscapeW > portraitW * 1.6f)
    }
}
