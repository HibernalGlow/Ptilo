package org.nsh07.pomodoro.ui

import org.ptilo.core.domain.NavigationSettings
import org.ptilo.core.domain.PtiloSettings
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PtiloSpecialPanelRoutingTest {

    private val defaultTabsWithoutSearchOrSettings = listOf(
        PtiloTab.DISCOVER,
        PtiloTab.RANKING,
        PtiloTab.FOLLOWING,
        PtiloTab.ME
    )

    private val tabsWithSearch = listOf(
        PtiloTab.DISCOVER,
        PtiloTab.RANKING,
        PtiloTab.SEARCH,
        PtiloTab.ME
    )

    private val tabsWithSettings = listOf(
        PtiloTab.DISCOVER,
        PtiloTab.RANKING,
        PtiloTab.SETTINGS,
        PtiloTab.ME
    )

    @Test
    fun shouldOpenSearchInBubble_whenEnabledAndNotInVisibleTabs_returnsTrue() {
        val settings = PtiloSettings(
            navigation = NavigationSettings(
                specialPanelBubblesEnabled = true,
                searchInBubble = true
            )
        )
        assertTrue(shouldOpenSearchInBubble(settings, defaultTabsWithoutSearchOrSettings))
    }

    @Test
    fun shouldOpenSearchInBubble_whenSearchInVisibleTabs_returnsFalse() {
        val settings = PtiloSettings(
            navigation = NavigationSettings(
                specialPanelBubblesEnabled = true,
                searchInBubble = true
            )
        )
        // In dock/visible tabs, search should open in dock tab, not bubble
        assertFalse(shouldOpenSearchInBubble(settings, tabsWithSearch))
    }

    @Test
    fun shouldOpenSearchInBubble_whenSearchInBubbleDisabled_returnsFalse() {
        val settings = PtiloSettings(
            navigation = NavigationSettings(
                specialPanelBubblesEnabled = true,
                searchInBubble = false
            )
        )
        assertFalse(shouldOpenSearchInBubble(settings, defaultTabsWithoutSearchOrSettings))
    }

    @Test
    fun shouldOpenSearchInBubble_whenMasterSpecialPanelBubblesDisabled_returnsFalse() {
        val settings = PtiloSettings(
            navigation = NavigationSettings(
                specialPanelBubblesEnabled = false,
                searchInBubble = true
            )
        )
        assertFalse(shouldOpenSearchInBubble(settings, defaultTabsWithoutSearchOrSettings))
    }

    @Test
    fun shouldOpenSettingsInBubble_whenEnabledAndNotInVisibleTabs_returnsTrue() {
        val settings = PtiloSettings(
            navigation = NavigationSettings(
                specialPanelBubblesEnabled = true,
                settingsInBubble = true
            )
        )
        assertTrue(shouldOpenSettingsInBubble(settings, defaultTabsWithoutSearchOrSettings))
    }

    @Test
    fun shouldOpenSettingsInBubble_whenSettingsInVisibleTabs_returnsFalse() {
        val settings = PtiloSettings(
            navigation = NavigationSettings(
                specialPanelBubblesEnabled = true,
                settingsInBubble = true
            )
        )
        // In dock/visible tabs, settings should open in dock tab, not bubble
        assertFalse(shouldOpenSettingsInBubble(settings, tabsWithSettings))
    }

    @Test
    fun shouldOpenSettingsInBubble_whenSettingsInBubbleDisabled_returnsFalse() {
        val settings = PtiloSettings(
            navigation = NavigationSettings(
                specialPanelBubblesEnabled = true,
                settingsInBubble = false
            )
        )
        assertFalse(shouldOpenSettingsInBubble(settings, defaultTabsWithoutSearchOrSettings))
    }

    @Test
    fun shouldOpenSettingsInBubble_whenMasterSpecialPanelBubblesDisabled_returnsFalse() {
        val settings = PtiloSettings(
            navigation = NavigationSettings(
                specialPanelBubblesEnabled = false,
                settingsInBubble = true
            )
        )
        assertFalse(shouldOpenSettingsInBubble(settings, defaultTabsWithoutSearchOrSettings))
    }
}
