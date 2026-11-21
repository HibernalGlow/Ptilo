package org.nsh07.pomodoro.data

import org.nsh07.pomodoro.ui.recommendationBatchTime
import org.ptilo.core.application.parseRecommendationBatchLookup
import org.ptilo.core.domain.RecommendationBatchLookup
import kotlin.test.*

class RecommendationBatchControlsTest {
    @Test fun `displayed identity time keeps UTC and millisecond precision for round trip lookup`() {
        val time = 1_800_000_000_123L
        val display = recommendationBatchTime(time)
        assertTrue(display.endsWith(".123 UTC"))
        assertEquals(RecommendationBatchLookup.CreatedBetween(time, time + 1), parseRecommendationBatchLookup(display))
    }

    @Test fun `whole second display remains a valid lookup containing the original batch time`() {
        val time = 1_800_000_000_000L
        val query = parseRecommendationBatchLookup(recommendationBatchTime(time)) as RecommendationBatchLookup.CreatedBetween
        assertTrue(time >= query.fromInclusive && time < query.untilExclusive)
    }
}
