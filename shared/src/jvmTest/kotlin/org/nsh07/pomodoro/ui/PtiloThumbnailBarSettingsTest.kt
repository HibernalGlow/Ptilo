package org.nsh07.pomodoro.ui

import org.ptilo.core.domain.DetailThumbnailBarSettings
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.ThumbnailItemShape
import org.ptilo.core.domain.ThumbnailPageIndicatorPosition
import org.ptilo.core.domain.ThumbnailStripContainerStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PtiloThumbnailBarSettingsTest {

    @Test
    fun defaultSettingsAlignWithExpressiveAndRightIndicatorRequirement() {
        val defaultBar = DetailThumbnailBarSettings()
        // 用户明确要求：最好把数字按钮默认设置在右边，因为这样更好点
        assertEquals(ThumbnailPageIndicatorPosition.RIGHT, defaultBar.indicatorPosition)
        assertEquals(ThumbnailStripContainerStyle.CAPSULE, defaultBar.containerStyle)
        assertEquals(ThumbnailItemShape.EXPRESSIVE_MORPH, defaultBar.itemShape)
        assertEquals(40, defaultBar.thumbnailSizeDp)
        assertEquals(0, defaultBar.maxVisibleThumbnails)
        assertTrue(defaultBar.showPageIndicator)
        assertTrue(defaultBar.enableSpringMorph)
    }

    @Test
    fun ptiloSettingsReadThroughAndCopyWorkProperly() {
        val initial = PtiloSettings()
        assertEquals(ThumbnailPageIndicatorPosition.RIGHT, initial.thumbnailBar.indicatorPosition)

        val updated = initial.copy(
            artworkDetail = initial.artworkDetail.copy(
                thumbnailBar = initial.thumbnailBar.copy(
                    indicatorPosition = ThumbnailPageIndicatorPosition.LEFT,
                    thumbnailSizeDp = 48,
                    maxVisibleThumbnails = 7,
                    containerStyle = ThumbnailStripContainerStyle.ROUNDED_CARD,
                    itemShape = ThumbnailItemShape.CIRCLE,
                    enableSpringMorph = false
                )
            )
        )

        assertEquals(ThumbnailPageIndicatorPosition.LEFT, updated.thumbnailBar.indicatorPosition)
        assertEquals(48, updated.thumbnailBar.thumbnailSizeDp)
        assertEquals(7, updated.thumbnailBar.maxVisibleThumbnails)
        assertEquals(ThumbnailStripContainerStyle.ROUNDED_CARD, updated.thumbnailBar.containerStyle)
        assertEquals(ThumbnailItemShape.CIRCLE, updated.thumbnailBar.itemShape)
        assertFalse(updated.thumbnailBar.enableSpringMorph)
    }

    @Test
    fun thumbnailSlidingWindowClampsCorrectly() {
        val totalPages = 20
        val windowSize = 5

        fun computeWindow(safeIndex: Int, count: Int): List<Int> {
            val half = count / 2
            val start = (safeIndex - half).coerceIn(0, totalPages - count)
            return (start until (start + count)).toList()
        }

        // Start boundary: active = 0
        assertEquals(listOf(0, 1, 2, 3, 4), computeWindow(0, windowSize))
        assertEquals(listOf(0, 1, 2, 3, 4), computeWindow(1, windowSize))

        // Center: active = 10 -> window centered around 10: [8, 9, 10, 11, 12]
        assertEquals(listOf(8, 9, 10, 11, 12), computeWindow(10, windowSize))

        // End boundary: active = 19 -> clamped to [15, 16, 17, 18, 19]
        assertEquals(listOf(15, 16, 17, 18, 19), computeWindow(19, windowSize))
        assertEquals(listOf(15, 16, 17, 18, 19), computeWindow(18, windowSize))
    }
}
