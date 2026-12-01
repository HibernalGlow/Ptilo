package org.ptilo.infrastructure.config

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import org.ptilo.core.domain.FloatingStageStyle
import org.ptilo.core.domain.NavigationSettings
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.TopNotificationPosition

internal const val PULSE_HUB_INTERVAL_MIN_SECONDS = 3
internal const val PULSE_HUB_INTERVAL_MAX_SECONDS = 60
internal const val TOP_NOTIFICATION_DURATION_MIN_SECONDS = 3
internal const val TOP_NOTIFICATION_DURATION_MAX_SECONDS = 30

internal fun normalizeTopNotificationDurationSeconds(raw: Int): Int =
    if (raw <= 0) 0 else raw.coerceIn(TOP_NOTIFICATION_DURATION_MIN_SECONDS, TOP_NOTIFICATION_DURATION_MAX_SECONDS)

internal fun PtiloSettings.withPulseHubSettings(extensions: JsonObject): PtiloSettings {
    val defaults = NavigationSettings()
    val position = (extensions["topNotificationPosition"] as? JsonPrimitive)?.contentOrNull
        ?.let { name -> TopNotificationPosition.entries.firstOrNull { it.name == name } }
        ?: defaults.topNotificationPosition
    val duration = normalizeTopNotificationDurationSeconds(
        (extensions["topNotificationDurationSeconds"] as? JsonPrimitive)?.intOrNull
            ?: defaults.topNotificationDurationSeconds
    )
    val floatingStageStyle = (extensions["floatingStageStyle"] as? JsonPrimitive)?.contentOrNull
        ?.let { name -> FloatingStageStyle.entries.firstOrNull { it.name == name } }
        ?: defaults.floatingStageStyle
    return copy(
        navigation = navigation.copy(
            pulseHubEnabled = (extensions["pulseHubEnabled"] as? JsonPrimitive)?.booleanOrNull
                ?: defaults.pulseHubEnabled,
            pulseHubDesktopSidebarEnabled = (extensions["pulseHubDesktopSidebarEnabled"] as? JsonPrimitive)?.booleanOrNull
                ?: defaults.pulseHubDesktopSidebarEnabled,
            pulseHubMobileTopBarEnabled = (extensions["pulseHubMobileTopBarEnabled"] as? JsonPrimitive)?.booleanOrNull
                ?: defaults.pulseHubMobileTopBarEnabled,
            pulseHubMobileCollapseSearchToButton = (extensions["pulseHubMobileCollapseSearchToButton"] as? JsonPrimitive)?.booleanOrNull
                ?: defaults.pulseHubMobileCollapseSearchToButton,
            pulseHubMobileStackButtonsWhenTight = (extensions["pulseHubMobileStackButtonsWhenTight"] as? JsonPrimitive)?.booleanOrNull
                ?: defaults.pulseHubMobileStackButtonsWhenTight,
            pulseHubAutoCarousel = (extensions["pulseHubAutoCarousel"] as? JsonPrimitive)?.booleanOrNull
                ?: defaults.pulseHubAutoCarousel,
            pulseHubShowResumeProgressCard = (extensions["pulseHubShowResumeProgressCard"] as? JsonPrimitive)?.booleanOrNull
                ?: defaults.pulseHubShowResumeProgressCard,
            pulseHubShowSyncCard = (extensions["pulseHubShowSyncCard"] as? JsonPrimitive)?.booleanOrNull
                ?: defaults.pulseHubShowSyncCard,
            pulseHubShowPresetUpdatesCard = (extensions["pulseHubShowPresetUpdatesCard"] as? JsonPrimitive)?.booleanOrNull
                ?: defaults.pulseHubShowPresetUpdatesCard,
            pulseHubShowRankingAndFollowingCard = (extensions["pulseHubShowRankingAndFollowingCard"] as? JsonPrimitive)?.booleanOrNull
                ?: defaults.pulseHubShowRankingAndFollowingCard,
            pulseHubShowStatsCard = (extensions["pulseHubShowStatsCard"] as? JsonPrimitive)?.booleanOrNull
                ?: defaults.pulseHubShowStatsCard,
            pulseHubCarouselIntervalSeconds = ((extensions["pulseHubCarouselIntervalSeconds"] as? JsonPrimitive)?.intOrNull
                ?: defaults.pulseHubCarouselIntervalSeconds)
                .coerceIn(PULSE_HUB_INTERVAL_MIN_SECONDS, PULSE_HUB_INTERVAL_MAX_SECONDS),
            topNotificationPosition = position,
            topNotificationDurationSeconds = duration,
            floatingStageStyle = floatingStageStyle,
        )
    )
}

internal fun JsonObjectBuilder.putPulseHubSettings(settings: PtiloSettings) {
    val nav = settings.navigation
    put("pulseHubEnabled", nav.pulseHubEnabled)
    put("pulseHubDesktopSidebarEnabled", nav.pulseHubDesktopSidebarEnabled)
    put("pulseHubMobileTopBarEnabled", nav.pulseHubMobileTopBarEnabled)
    put("pulseHubMobileCollapseSearchToButton", nav.pulseHubMobileCollapseSearchToButton)
    put("pulseHubMobileStackButtonsWhenTight", nav.pulseHubMobileStackButtonsWhenTight)
    put("pulseHubAutoCarousel", nav.pulseHubAutoCarousel)
    put("pulseHubShowResumeProgressCard", nav.pulseHubShowResumeProgressCard)
    put("pulseHubShowSyncCard", nav.pulseHubShowSyncCard)
    put("pulseHubShowPresetUpdatesCard", nav.pulseHubShowPresetUpdatesCard)
    put("pulseHubShowRankingAndFollowingCard", nav.pulseHubShowRankingAndFollowingCard)
    put("pulseHubShowStatsCard", nav.pulseHubShowStatsCard)
    put(
        "pulseHubCarouselIntervalSeconds",
        nav.pulseHubCarouselIntervalSeconds.coerceIn(PULSE_HUB_INTERVAL_MIN_SECONDS, PULSE_HUB_INTERVAL_MAX_SECONDS)
    )
    put("topNotificationPosition", nav.topNotificationPosition.name)
    put("topNotificationDurationSeconds", normalizeTopNotificationDurationSeconds(nav.topNotificationDurationSeconds))
    put("floatingStageStyle", nav.floatingStageStyle.name)
}
