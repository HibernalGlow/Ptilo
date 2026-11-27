package org.nsh07.pomodoro.ui

import androidx.compose.ui.unit.dp
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.CardAspectMode
import org.ptilo.core.domain.PtiloSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PtiloIllustMasonryLayoutTest {

    private fun sample(id: Long, width: Int, height: Int) = IllustSummaryDto(
        id = id,
        title = "测试插画 $id",
        authorId = id * 10,
        authorName = "画师 $id",
        width = width,
        height = height,
        pageCount = 1,
        totalBookmarks = 1200,
        totalViews = 5000,
        isBookmarked = false,
        isAi = false,
        isR18 = false,
        tags = listOf("原神", "动图"),
        previewUrl = "https://example.com/p$id.jpg"
    )

    @Test
    fun `portrait and square artworks keep natural ratio within safe bounds`() {
        val square = sample(1, 1000, 1000)
        assertEquals(1.0f, ptiloIllustAspectRatio(square, CardAspectMode.MASONRY), 0.001f)

        val portrait43 = sample(2, 900, 1200)
        assertEquals(0.75f, ptiloIllustAspectRatio(portrait43, CardAspectMode.MASONRY), 0.001f)

        val portraitExtreme = sample(3, 400, 1200) // raw 0.333
        assertEquals(MASONRY_MIN_ASPECT_RATIO, ptiloIllustAspectRatio(portraitExtreme, CardAspectMode.MASONRY), 0.001f)
    }

    @Test
    fun `landscape artworks apply safe damping and strictly respect maximum aspect ratio`() {
        val landscape43 = sample(10, 1600, 1200) // raw 1.333
        val ratio43 = ptiloIllustAspectRatio(landscape43, CardAspectMode.MASONRY)
        assertTrue(ratio43 in 1.0f..1.15f, "4:3 ratio $ratio43 should be smoothly damped")

        val landscape169 = sample(11, 1920, 1080) // raw 1.778
        val ratio169 = ptiloIllustAspectRatio(landscape169, CardAspectMode.MASONRY)
        assertTrue(ratio169 in 1.20f..MASONRY_MAX_ASPECT_RATIO, "16:9 ratio $ratio169 should stay within safe max bounds")

        val ultraWide219 = sample(12, 2560, 1080) // raw 2.37
        val ratio219 = ptiloIllustAspectRatio(ultraWide219, CardAspectMode.MASONRY)
        assertEquals(MASONRY_MAX_ASPECT_RATIO, ratio169.coerceAtMost(MASONRY_MAX_ASPECT_RATIO), 0.001f)
        assertEquals(MASONRY_MAX_ASPECT_RATIO, ratio219, 0.001f)

        // Monotonic check: wider raw ratio yields >= damped ratio
        assertTrue(ratio169 >= ratio43)
        assertTrue(ratio219 >= ratio169)
    }

    @Test
    fun `horizontal artworks secure significantly larger vertical height and clear safe clearance`() {
        val columnWidth = 180.dp
        val horizontal169 = sample(20, 1920, 1080)
        val newRatio = ptiloIllustAspectRatio(horizontal169, CardAspectMode.MASONRY)
        val computedHeight = columnWidth / newRatio

        // Old unconstrained ratio (1.75) gave height ~102.8dp
        val oldHeight = columnWidth / 1.75f
        assertTrue(computedHeight >= 144.dp, "Computed height $computedHeight should meet minimum safe height of 144dp")
        assertTrue(computedHeight.value - oldHeight.value >= 40f, "Should gain at least 40dp of vertical breathing room")

        // Safe clearance check: top badge reserve (~30dp) + bottom overlay budget (<= 50% height)
        // leaves plenty of unobstructed safe zone for artwork in the middle
        val topReserve = 30.dp
        val maxOverlay = computedHeight * 0.50f
        val cleanClearance = computedHeight - topReserve - maxOverlay
        assertTrue(cleanClearance >= MASONRY_CARD_MIN_SAFE_CLEARANCE * 0.8f, "Center artwork clearance $cleanClearance must be spacious")
    }

    @Test
    fun `invalid dimensions return fallback ratio`() {
        assertEquals(0.85f, ptiloIllustAspectRatio(sample(99, 0, 100), CardAspectMode.MASONRY))
        assertEquals(0.85f, ptiloIllustAspectRatio(sample(100, -1, -1), CardAspectMode.MASONRY))
    }

    @Test
    fun `bento layout maintains equal row height with new masonry ratio`() {
        val settings = PtiloSettings()
        val illusts = listOf(
            sample(1, 1920, 1080), // landscape
            sample(2, 1000, 1000), // square
            sample(3, 900, 1200)   // portrait
        )
        val rows = buildBentoRows(illusts, settings, maxWidth = 380.dp, targetImageHeight = 140.dp, gap = 8.dp, maxRows = 2)
        assertTrue(rows.isNotEmpty())
        rows.forEach { row ->
            row.cells.forEach { cell ->
                val h = cell.width.value / ptiloIllustAspectRatio(cell.illust, settings.cardAspectMode)
                assertEquals(row.imageHeight.value, h, 0.5f)
            }
        }
    }

    @Test
    fun `masonry carousel metrics stay valid below 112dp and degrade cleanly below 64dp`() {
        val zero = resolveMasonryCarouselMetrics(0.dp)
        assertFalse(zero.useCarousel)
        assertTrue(zero.preferredItemWidth >= 1.dp)

        val ultraNarrow = resolveMasonryCarouselMetrics(48.dp)
        assertFalse(ultraNarrow.useCarousel)

        // Exact crash width observed on 1200x2670 @ 520dpi (326px / 3.25 = 100.30769dp)
        val narrow100 = resolveMasonryCarouselMetrics((326f / 3.25f).dp)
        assertTrue(narrow100.useCarousel)
        assertTrue(narrow100.preferredItemWidth <= (326f / 3.25f).dp)
        assertTrue(narrow100.preferredItemWidth > 0.dp)
        assertTrue(narrow100.minSmallItemWidth <= narrow100.maxSmallItemWidth)

        val standard = resolveMasonryCarouselMetrics(180.dp)
        assertTrue(standard.useCarousel)
        assertEquals(180.dp * 0.84f, standard.preferredItemWidth)
        assertEquals(18.dp, standard.minSmallItemWidth)
        assertEquals(40.dp, standard.maxSmallItemWidth)
    }
}
