package org.ptilo.reader

import kotlin.math.floor
import kotlin.math.max

/** Pixel-position of one page inside the adaptive grid. Units match the inputs. */
data class PlacedPage(
    val index: Int,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
)

/** Result of [ReaderLayout.arrange]. */
data class ReaderLayoutResult(
    val placements: List<PlacedPage> = emptyList(),
    val contentHeight: Float = 0f,
    val columns: Int = 0,
    val rows: Int = 0,
)

/**
 * Pure-Kotlin adaptive grid layout. No Compose dependency so it can be unit tested
 * and reused outside a UI.
 *
 * Strategy:
 * 1. Estimate a column count from viewport width and a preferred cell width, then
 *    bias it by the average aspect ratio (wide pages -> fewer columns, tall pages
 *    -> more). Both screen space and image proportions therefore influence the count.
 * 2. Split pages into rows of at most [columns] items.
 * 3. For each row, pick a common height that fills the available width from the
 *    summed aspect ratios, capped so `rows` rows still fit the viewport height.
 *    Each page width = height * aspect, which keeps its proportions.
 * 4. Centre every row horizontally, insert [gap] between adjacent pages, and
 *    centre the whole stack vertically.
 */
object ReaderLayout {

    fun arrange(
        pages: List<ReaderPage>,
        viewportWidth: Float,
        viewportHeight: Float,
        gap: Float,
        targetColumnWidth: Float,
        maxColumns: Int,
        placeholderAspectRatio: Float = ReaderDefaults.PlaceholderAspectRatio,
    ): ReaderLayoutResult {
        if (pages.isEmpty() || viewportWidth <= 0f || viewportHeight <= 0f) {
            return ReaderLayoutResult()
        }

        val aspects = pages.map { page ->
            val raw = page.aspectRatio ?: placeholderAspectRatio
            if (raw.isFinite() && raw > 0f) raw else placeholderAspectRatio
        }

        val columns = estimateColumns(
            viewportWidth, viewportHeight, gap, targetColumnWidth, maxColumns, aspects
        )
        val rows = (pages.size + columns - 1) / columns
        val safeGap = gap.coerceIn(0f, viewportWidth)

        val placements = ArrayList<PlacedPage>(pages.size)
        var cursorY = 0f

        for (row in 0 until rows) {
            val from = row * columns
            val to = minOf(from + columns, pages.size)
            val count = to - from
            val rowAspects = aspects.subList(from, to)

            val availableWidth = max(0f, viewportWidth - safeGap * (count - 1))
            val aspectSum = rowAspects.sum()
            val widthFittingHeight = if (aspectSum > 0f) availableWidth / aspectSum else 0f
            val heightFittingViewport = max(0f, (viewportHeight - safeGap * (rows - 1)) / rows)
            val rowHeight = minOf(widthFittingHeight, heightFittingViewport)

            var rowWidth = 0f
            for (aspect in rowAspects) rowWidth += rowHeight * aspect
            rowWidth += safeGap * (count - 1)

            var cursorX = (viewportWidth - rowWidth) / 2f
            for (i in from until to) {
                val width = rowHeight * rowAspects[i - from]
                placements += PlacedPage(
                    index = i,
                    x = cursorX,
                    y = cursorY,
                    width = width,
                    height = rowHeight,
                )
                cursorX += width + safeGap
            }
            cursorY += rowHeight + safeGap
        }

        val contentHeight = cursorY - safeGap
        val verticalInset = (viewportHeight - contentHeight) / 2f
        // Centre the stack vertically by shifting every placement.
        val centred = placements.map { it.copy(y = it.y + verticalInset) }

        return ReaderLayoutResult(centred, max(0f, contentHeight), columns, rows)
    }

    private fun estimateColumns(
        viewportWidth: Float,
        viewportHeight: Float,
        gap: Float,
        targetColumnWidth: Float,
        maxColumns: Int,
        aspects: List<Float>,
    ): Int {
        val budget = max(targetColumnWidth, 1f)
        val byWidth = floor((viewportWidth + gap) / (budget + gap)).toInt()
        val average = aspects.sum() / aspects.size
        // Wide pages (landscape) deserve fewer columns; tall pages more.
        val aspectFactor = average.coerceIn(0.6f, 1.6f)
        val biased = floor(byWidth / aspectFactor).toInt()
        val upper = max(1, maxColumns)
        return biased.coerceIn(1, upper)
    }
}
