package org.ptilo.reader

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ReaderLayoutTest {

    private fun pages(vararg aspects: Float) =
        aspects.mapIndexed { index, aspect -> ReaderPage(index.toString(), aspect, Unit) }

    private fun arrange(
        pages: List<ReaderPage>,
        width: Float = 400f,
        height: Float = 400f,
        gap: Float = 12f,
        targetWidth: Float = 200f,
        maxColumns: Int = 6,
    ) = ReaderLayout.arrange(pages, width, height, gap, targetWidth, maxColumns)

    @Test
    fun emptyPagesProduceEmptyLayout() {
        val result = arrange(emptyList())
        assertTrue(result.placements.isEmpty())
        assertEquals(0, result.columns)
    }

    @Test
    fun singlePageFillsAndCenters() {
        val result = arrange(pages(1f))
        assertEquals(1, result.columns)
        assertEquals(1, result.rows)
        val only = result.placements.single()
        assertEquals(0f, only.x)
        assertEquals(0f, only.y)
        assertEquals(400f, only.width)
        assertEquals(400f, only.height)
    }

    @Test
    fun adjacentPagesKeepTheRequestedGap() {
        val result = arrange(
            pages(0.8f, 0.8f),
            gap = 12f,
            targetWidth = 160f,
        )
        assertEquals(2, result.columns)
        val first = result.placements[0]
        val second = result.placements[1]
        assertEquals(12f, second.x - (first.x + first.width))
        assertEquals(first.height, second.height)
    }

    @Test
    fun landscapePagesGetFewerColumnsThanPortraitPages() {
        val landscape = arrange(pages(2f, 2f, 2f, 2f), width = 800f, targetWidth = 200f)
        val portrait = arrange(pages(0.7f, 0.7f, 0.7f, 0.7f), width = 800f, targetWidth = 200f)
        assertTrue(landscape.columns < portrait.columns)
    }

    @Test
    fun manyPagesWrapIntoRows() {
        val result = arrange(
            pages(0.7f, 0.7f, 0.7f, 0.7f, 0.7f),
            width = 300f,
            height = 600f,
            gap = 10f,
            targetWidth = 140f,
        )
        assertEquals(2, result.columns)
        assertEquals(3, result.rows)
        assertEquals(5, result.placements.size)
    }

    @Test
    fun defaultTokensShowMultipleColumnsOnPhoneWidth() {
        val result = ReaderLayout.arrange(
            pages(0.7f, 0.7f, 0.7f, 0.7f),
            viewportWidth = 400f,
            viewportHeight = 800f,
            gap = ReaderDefaults.Gap.value,
            targetColumnWidth = ReaderDefaults.TargetColumnWidth.value,
            maxColumns = ReaderDefaults.MaxColumns,
        )
        assertTrue(result.columns >= 2, "adaptive mode must show more than one image per row on a phone")
    }

    @Test
    fun unknownAspectUsesPortraitPlaceholder() {
        val result = arrange(listOf(ReaderPage("x", null, Unit)))
        val only = result.placements.single()
        assertEquals(ReaderDefaults.PlaceholderAspectRatio, only.width / only.height, 0.0001f)
    }

    @Test
    fun placementsStayInsideViewport() {
        val result = arrange(
            pages(0.5f, 2.5f, 0.9f, 1.8f, 0.6f, 2.2f),
            width = 720f,
            height = 480f,
            gap = 16f,
            targetWidth = 180f,
        )
        assertTrue(result.placements.all { it.x >= -0.01f })
        assertTrue(result.placements.all { it.y >= -0.01f })
        assertTrue(result.placements.all { it.x + it.width <= 720.01f })
        assertTrue(result.placements.all { it.y + it.height <= 480.01f })
    }
}
