package org.nsh07.pomodoro.ui

import androidx.compose.ui.unit.dp
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.CardAspectMode
import org.ptilo.core.domain.PtiloSettings
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PtiloDiscoverBentoLayoutTest {

    private fun sample(id: Long, width: Int, height: Int) = IllustSummaryDto(
        id = id,
        title = "作品 $id",
        authorId = id * 10,
        authorName = "画师 $id",
        width = width,
        height = height,
        pageCount = 1,
        totalBookmarks = id.toInt() * 100,
        totalViews = id.toInt() * 300,
        isBookmarked = false,
        isAi = false,
        isR18 = false,
        tags = listOf("オリジナル"),
        previewUrl = ""
    )

    @Test
    fun `full rows fill available width with equal image heights`() {
        val settings = PtiloSettings()
        val maxWidth = 360.dp
        val gap = 8.dp
        val target = 132.dp
        val illusts = listOf(
            sample(1, 1200, 1600), // 0.75
            sample(2, 1600, 900),  // 1.33
            sample(3, 1000, 1000), // 1.00
            sample(4, 900, 1500)   // 0.60
        )

        val rows = buildBentoRows(illusts, settings, maxWidth, target, gap, maxRows = 3)

        assertTrue(rows.isNotEmpty())
        val first = rows.first()
        val used = first.cells.sumOf { it.width.value.toDouble() } + gap.value * (first.cells.size - 1)
        assertTrue(abs(used - maxWidth.value) < 0.5f, "row width $used != ${maxWidth.value}")
        first.cells.forEach { cell ->
            val cellHeight = cell.width.value / ptiloIllustAspectRatio(cell.illust, settings.cardAspectMode)
            assertTrue(abs(cellHeight - first.imageHeight.value) < 0.5f, "cell height $cellHeight != ${first.imageHeight.value}")
        }
    }

    @Test
    fun `respects maxRows and drops items beyond the budget`() {
        val illusts = (1L..20L).map { sample(it, 1200, 1600) }
        val rows = buildBentoRows(illusts, PtiloSettings(), 360.dp, 132.dp, 8.dp, maxRows = 2)

        assertEquals(2, rows.size)
        assertTrue(rows.sumOf { it.cells.size } < illusts.size)
    }

    @Test
    fun `empty and invalid inputs produce no rows`() {
        assertTrue(buildBentoRows(emptyList(), PtiloSettings(), 360.dp, 132.dp, 8.dp, 2).isEmpty())
        assertTrue(buildBentoRows(listOf(sample(1, 4, 3)), PtiloSettings(), 0.dp, 132.dp, 8.dp, 2).isEmpty())
        assertTrue(buildBentoRows(listOf(sample(1, 4, 3)), PtiloSettings(), 360.dp, 132.dp, 8.dp, 0).isEmpty())
    }

    @Test
    fun `single trailing item keeps natural height and ratio width`() {
        val rows = buildBentoRows(listOf(sample(1, 1200, 1600)), PtiloSettings(), 360.dp, 132.dp, 8.dp, 2)

        assertEquals(1, rows.size)
        assertEquals(132.dp, rows.first().imageHeight)
        assertEquals(99.dp, rows.first().cells.first().width)
    }

    @Test
    fun `fixed aspect mode gives uniform cell widths`() {
        val base = PtiloSettings()
        val settings = base.copy(cards = base.cards.copy(cardAspectMode = CardAspectMode.SQUARE))
        val illusts = listOf(sample(1, 1200, 1600), sample(2, 1600, 900), sample(3, 1000, 1000))

        val rows = buildBentoRows(illusts, settings, 360.dp, 100.dp, 8.dp, 2)
        val first = rows.first()

        assertTrue(first.cells.size >= 2)
        val widths = first.cells.map { it.width.value }
        assertTrue(widths.maxOrNull()!! - widths.minOrNull()!! < 0.5f)
    }
}
