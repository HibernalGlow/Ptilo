package org.ptilo.infrastructure.config

import org.ptilo.core.domain.NavigationSettings
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.TopNotificationPosition
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PulseHubSettingsCompatTest {

    @Test
    fun pulseHubCarouselIntervalAndComponentTogglesRoundTrip() {
        val original = PtiloSettings(
            navigation = NavigationSettings(
                pulseHubEnabled = true,
                pulseHubDesktopSidebarEnabled = false,
                pulseHubMobileTopBarEnabled = true,
                pulseHubMobileCollapseSearchToButton = false,
                pulseHubMobileStackButtonsWhenTight = false,
                pulseHubAutoCarousel = true,
                pulseHubShowResumeProgressCard = false,
                pulseHubShowSyncCard = false,
                pulseHubShowPresetUpdatesCard = true,
                pulseHubShowRankingAndFollowingCard = false,
                pulseHubShowStatsCard = true,
                pulseHubCarouselIntervalSeconds = 22,
                topNotificationPosition = TopNotificationPosition.BELOW_TOP_BAR,
                topNotificationDurationSeconds = 12
            )
        )

        val exported = ShaftSettingsCompat.exportToJson(original)
        val imported = ShaftSettingsCompat.importFromJson(exported).settings.navigation

        assertTrue(imported.pulseHubEnabled)
        assertFalse(imported.pulseHubDesktopSidebarEnabled)
        assertTrue(imported.pulseHubMobileTopBarEnabled)
        assertFalse(imported.pulseHubMobileCollapseSearchToButton)
        assertFalse(imported.pulseHubMobileStackButtonsWhenTight)
        assertTrue(imported.pulseHubAutoCarousel)
        assertFalse(imported.pulseHubShowResumeProgressCard)
        assertFalse(imported.pulseHubShowSyncCard)
        assertTrue(imported.pulseHubShowPresetUpdatesCard)
        assertFalse(imported.pulseHubShowRankingAndFollowingCard)
        assertTrue(imported.pulseHubShowStatsCard)
        assertEquals(22, imported.pulseHubCarouselIntervalSeconds)
        assertEquals(TopNotificationPosition.BELOW_TOP_BAR, imported.topNotificationPosition)
        assertEquals(12, imported.topNotificationDurationSeconds)
    }

    @Test
    fun pulseHubIntervalAndTopNotificationDurationClampToValidRangeOnImport() {
        val low = ShaftSettingsCompat.importFromJson(
            """{"ptiloExtensions":{"pulseHubCarouselIntervalSeconds":1,"topNotificationDurationSeconds":1}}"""
        ).settings.navigation
        val high = ShaftSettingsCompat.importFromJson(
            """{"ptiloExtensions":{"pulseHubCarouselIntervalSeconds":120,"topNotificationDurationSeconds":99}}"""
        ).settings.navigation
        val persistent = ShaftSettingsCompat.importFromJson(
            """{"ptiloExtensions":{"topNotificationDurationSeconds":0}}"""
        ).settings.navigation

        assertEquals(PULSE_HUB_INTERVAL_MIN_SECONDS, low.pulseHubCarouselIntervalSeconds)
        assertEquals(PULSE_HUB_INTERVAL_MAX_SECONDS, high.pulseHubCarouselIntervalSeconds)
        assertEquals(TOP_NOTIFICATION_DURATION_MIN_SECONDS, low.topNotificationDurationSeconds)
        assertEquals(TOP_NOTIFICATION_DURATION_MAX_SECONDS, high.topNotificationDurationSeconds)
        assertEquals(0, persistent.topNotificationDurationSeconds)
    }
}
