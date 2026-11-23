package org.nsh07.pomodoro.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PtiloSearchAutocompleteTest {

    private val primary = Color(0xFFE53935)
    private val normal = Color(0xFF1C1B1F)

    @Test
    fun highlightedTagTextMatchesCaseInsensitive() {
        val result = buildHighlightedTagText(
            name = "初音Miku",
            keyword = "miku",
            matchColor = primary,
            normalColor = normal
        )
        assertEquals("初音Miku", result.text)
        assertEquals(2, result.spanStyles.size)

        // "初音" normal
        val firstSpan = result.spanStyles[0]
        assertEquals(0, firstSpan.start)
        assertEquals(2, firstSpan.end)
        assertEquals(normal, firstSpan.item.color)
        assertEquals(FontWeight.Normal, firstSpan.item.fontWeight)

        // "Miku" highlighted
        val secondSpan = result.spanStyles[1]
        assertEquals(2, secondSpan.start)
        assertEquals(6, secondSpan.end)
        assertEquals(primary, secondSpan.item.color)
        assertEquals(FontWeight.Bold, secondSpan.item.fontWeight)
    }

    @Test
    fun highlightedTagTextWithEmptyOrNonMatchingKeywordReturnsNormalStyle() {
        val emptyResult = buildHighlightedTagText(
            name = "VOCALOID",
            keyword = "  ",
            matchColor = primary,
            normalColor = normal
        )
        assertEquals("VOCALOID", emptyResult.text)
        assertEquals(normal, emptyResult.spanStyles.firstOrNull()?.item?.color)

        val nonMatchResult = buildHighlightedTagText(
            name = "VOCALOID",
            keyword = "miku",
            matchColor = primary,
            normalColor = normal
        )
        assertEquals("VOCALOID", nonMatchResult.text)
        assertEquals(normal, nonMatchResult.spanStyles.firstOrNull()?.item?.color)
    }

    @Test
    fun highlightedTagTextSupportsMultipleMatches() {
        val result = buildHighlightedTagText(
            name = "miku and miku",
            keyword = "miku",
            matchColor = primary,
            normalColor = normal
        )
        assertEquals("miku and miku", result.text)
        val highlighted = result.spanStyles.filter { it.item.color == primary }
        assertEquals(2, highlighted.size)
        assertEquals(0, highlighted[0].start)
        assertEquals(4, highlighted[0].end)
        assertEquals(9, highlighted[1].start)
        assertEquals(13, highlighted[1].end)
    }

    @Test
    fun positionProviderPlacesDropdownDirectlyBelowAnchor() {
        val density = Density(density = 2.0f)
        val provider = SearchAutocompletePositionProvider(density = density, verticalMargin = 8.dp)

        // Anchor at x=20, y=50, width=300, height=44 (bottom = 94)
        val anchorBounds = IntRect(left = 20, top = 50, right = 320, bottom = 94)
        val windowSize = IntSize(width = 800, height = 1200)
        val popupSize = IntSize(width = 300, height = 200)

        val position = provider.calculatePosition(
            anchorBounds = anchorBounds,
            windowSize = windowSize,
            layoutDirection = LayoutDirection.Ltr,
            popupContentSize = popupSize
        )

        // y should be anchor.bottom (94) + 8.dp * 2.0 = 94 + 16 = 110
        assertEquals(110, position.y)
        assertEquals(20, position.x)
    }

    @Test
    fun positionProviderClampsXWithinWindow() {
        val density = Density(density = 1.0f)
        val provider = SearchAutocompletePositionProvider(density = density, verticalMargin = 4.dp)

        // Anchor near right edge: left=350, popup width=200, window width=400
        val anchorBounds = IntRect(left = 350, top = 50, right = 450, bottom = 100)
        val windowSize = IntSize(width = 400, height = 800)
        val popupSize = IntSize(width = 200, height = 150)

        val position = provider.calculatePosition(
            anchorBounds = anchorBounds,
            windowSize = windowSize,
            layoutDirection = LayoutDirection.Ltr,
            popupContentSize = popupSize
        )

        // Max x allowed = window.width (400) - popup.width (200) = 200
        assertEquals(200, position.x)
        assertEquals(104, position.y)
    }
}
