package org.nsh07.pomodoro.ui

import org.ptilo.core.application.RecommendationHistoryUseCase
import org.ptilo.core.domain.RecommendationBatch
import org.ptilo.core.domain.RecommendationStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class PtiloQuickSwitchTabStripTest {

    @Test
    fun librarySubTabOrderingAndIconsAreDeterministic() {
        val tabs = LibrarySubTab.entries
        assertEquals(5, tabs.size)
        tabs.forEach { tab ->
            assertNotNull(librarySubTabIcon(tab))
            assertTrue(tab.label.isNotBlank())
        }
    }

    @Test
    fun recommendationBatchTimeFormatting() {
        val epochMs = 1795408966388L
        val formatted = recommendationBatchTime(epochMs)
        assertTrue(formatted.contains("2026-11-23"))
        assertTrue(formatted.endsWith("UTC"))
    }

    @Test
    fun batchDetailHeaderCardMetadataResolution() {
        val batch = RecommendationBatch(
            id = "05cb22ac-90c6-4f86-acab-70f2c0888868",
            accountId = 100L,
            recommendationType = RecommendationHistoryUseCase.ILLUST,
            createdAt = 1795408966388L,
            updatedAt = 1795408966388L,
            lastFetchedAt = 1795408966388L,
            status = RecommendationStatus.COMPLETE,
            nextCursor = null,
            itemCount = 38
        )
        assertEquals("插画推荐", recommendationType(batch))
        assertEquals("已完整加载", recommendationStatus(batch))
        assertEquals("05cb22ac", batch.id.take(8))
    }
}
