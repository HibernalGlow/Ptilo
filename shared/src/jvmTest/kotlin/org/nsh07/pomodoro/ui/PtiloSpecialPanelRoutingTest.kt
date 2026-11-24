package org.nsh07.pomodoro.ui

import org.nsh07.pomodoro.ui.workspace.WorkspaceWindowMode
import org.ptilo.core.domain.NavigationSettings
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.TagBubbleWindowMode
import kotlin.test.Test
import kotlin.test.assertEquals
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

    @Test
    fun shouldOpenTagSearchInBubble_honorsSettings() {
        val enabled = PtiloSettings(
            navigation = NavigationSettings(
                specialPanelBubblesEnabled = true,
                tagSearchInBubble = true
            )
        )
        assertTrue(shouldOpenTagSearchInBubble(enabled, defaultTabsWithoutSearchOrSettings))

        val tagSearchDisabled = PtiloSettings(
            navigation = NavigationSettings(
                specialPanelBubblesEnabled = true,
                tagSearchInBubble = false
            )
        )
        assertFalse(shouldOpenTagSearchInBubble(tagSearchDisabled, defaultTabsWithoutSearchOrSettings))

        val masterDisabled = PtiloSettings(
            navigation = NavigationSettings(
                specialPanelBubblesEnabled = false,
                tagSearchInBubble = true
            )
        )
        assertFalse(shouldOpenTagSearchInBubble(masterDisabled, defaultTabsWithoutSearchOrSettings))
    }

    @Test
    fun resolveTagBubbleWindowMode_resolvesCorrectly() {
        val floating = PtiloSettings(
            navigation = NavigationSettings(tagBubbleWindowMode = TagBubbleWindowMode.FLOATING)
        )
        assertEquals(WorkspaceWindowMode.FLOATING, resolveTagBubbleWindowMode(floating))

        val fullscreen = PtiloSettings(
            navigation = NavigationSettings(tagBubbleWindowMode = TagBubbleWindowMode.FULLSCREEN)
        )
        assertEquals(WorkspaceWindowMode.FULLSCREEN, resolveTagBubbleWindowMode(fullscreen))
    }

    @Test
    fun launchTagSearch_fromMenu_alwaysOpensFloatingBubble() {
        var navigatedTargetMode: Int? = null
        var navigatedQuery: String? = null
        var navigatedForceBubble: Boolean? = null
        var navigatedForceTab: Boolean? = null
        var navigatedPreferredWindowMode: WorkspaceWindowMode? = null
        var detailDismissed = false

        val settings = PtiloSettings(
            navigation = NavigationSettings(
                specialPanelBubblesEnabled = true,
                tagSearchInBubble = false, // direct click disabled
                tagBubbleWindowMode = TagBubbleWindowMode.FULLSCREEN
            )
        )

        launchTagSearch(
            tag = "初音ミク",
            targetMode = 0,
            fromMenu = true,
            settings = settings,
            visibleTabs = defaultTabsWithoutSearchOrSettings,
            navigateToSearch = { targetMode, query, forceBubble, forceTab, preferredWindowMode ->
                navigatedTargetMode = targetMode
                navigatedQuery = query
                navigatedForceBubble = forceBubble
                navigatedForceTab = forceTab
                navigatedPreferredWindowMode = preferredWindowMode
            },
            onDismissDetail = { detailDismissed = true }
        )

        assertEquals(0, navigatedTargetMode)
        assertEquals("初音ミク", navigatedQuery)
        assertEquals(true, navigatedForceBubble)
        assertEquals(false, navigatedForceTab)
        assertEquals(WorkspaceWindowMode.FLOATING, navigatedPreferredWindowMode)
        assertFalse(detailDismissed)
    }

    @Test
    fun launchTagSearch_directClick_honorsConfiguredMode() {
        var navigatedPreferredWindowMode: WorkspaceWindowMode? = null
        var navigatedForceBubble: Boolean? = null
        var detailDismissed = false

        val floatingSettings = PtiloSettings(
            navigation = NavigationSettings(
                specialPanelBubblesEnabled = true,
                tagSearchInBubble = true,
                tagBubbleWindowMode = TagBubbleWindowMode.FLOATING
            )
        )

        launchTagSearch(
            tag = "landscape",
            targetMode = 0,
            fromMenu = false,
            settings = floatingSettings,
            visibleTabs = defaultTabsWithoutSearchOrSettings,
            navigateToSearch = { _, _, forceBubble, _, preferredWindowMode ->
                navigatedForceBubble = forceBubble
                navigatedPreferredWindowMode = preferredWindowMode
            },
            onDismissDetail = { detailDismissed = true }
        )

        assertEquals(true, navigatedForceBubble)
        assertEquals(WorkspaceWindowMode.FLOATING, navigatedPreferredWindowMode)
        assertFalse(detailDismissed)

        // When tagSearchInBubble is false
        val disabledSettings = PtiloSettings(
            navigation = NavigationSettings(
                specialPanelBubblesEnabled = true,
                tagSearchInBubble = false
            )
        )

        launchTagSearch(
            tag = "landscape",
            targetMode = 0,
            fromMenu = false,
            settings = disabledSettings,
            visibleTabs = defaultTabsWithoutSearchOrSettings,
            navigateToSearch = { _, _, forceBubble, forceTab, preferredWindowMode ->
                navigatedForceBubble = forceBubble
                navigatedPreferredWindowMode = preferredWindowMode
            },
            onDismissDetail = { detailDismissed = true }
        )

        assertEquals(false, navigatedForceBubble)
        assertEquals(null, navigatedPreferredWindowMode)
        assertTrue(detailDismissed)
    }
}
