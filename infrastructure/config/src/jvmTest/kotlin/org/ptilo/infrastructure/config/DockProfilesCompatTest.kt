package org.ptilo.infrastructure.config

import org.ptilo.core.domain.DockLabelMode
import org.ptilo.core.domain.DockPlatform
import org.ptilo.core.domain.DockStyle
import org.ptilo.core.domain.MobileBubblePlacement
import org.ptilo.core.domain.SidebarStyle
import org.ptilo.core.domain.NavigationSettings
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.dockProfile
import org.ptilo.core.domain.withDockProfile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DockProfilesCompatTest {
    @Test
    fun legacyDockSeedsBothPlatformsWithoutOverwritingTheOtherOnEdit() {
        val settings = ShaftSettingsCompat.importFromJson(
            """{"ptiloDesktop":{"useSidebarNavigation":true,"dockLabelMode":"ICON_ONLY",
                "dockTabOrder":["FOLLOWING","ME"],"dockHiddenTabs":["SEARCH","LIBRARY"],"searchAsTab":true,
                "sidebarExpanded":true}}"""
        ).settings
        assertNull(settings.mobileDockProfile)
        assertNull(settings.desktopDockProfile)
        val mobile = settings.dockProfile(DockPlatform.MOBILE)
        val desktop = settings.dockProfile(DockPlatform.DESKTOP)
        assertEquals(DockStyle.SIDE_RAIL, mobile.style)
        assertEquals(DockLabelMode.ICON_ONLY, mobile.labelMode)
        assertEquals(listOf("FOLLOWING", "ME"), mobile.tabOrder)
        assertEquals(listOf("LIBRARY"), mobile.hiddenTabs)
        assertTrue(mobile.sidebarExpanded)
        assertTrue(mobile.workspaceBubblesInBottomDock)
        assertFalse(desktop.workspaceBubblesInBottomDock)
        assertEquals(mobile.copy(workspaceBubblesInBottomDock = false), desktop)

        val edited = settings.withDockProfile(DockPlatform.MOBILE, mobile.copy(startupTab = "FOLLOWING"))
        val restored = ShaftSettingsCompat.importFromJson(ShaftSettingsCompat.exportToJson(edited)).settings
        assertEquals("FOLLOWING", restored.dockProfile(DockPlatform.MOBILE).startupTab)
        assertNull(restored.desktopDockProfile)
        assertEquals(desktop, restored.dockProfile(DockPlatform.DESKTOP))
    }

    @Test
    fun backupRoundTripsBothProfilesAndResetIsScoped() {
        val mobile = DockPlatform.MOBILE.defaultProfile().copy(
            style = DockStyle.DOCKED_BOTTOM, tabOrder = listOf("ME", "DISCOVER"), hiddenTabs = emptyList(), startupTab = "ME",
            mobileBubblePlacement = MobileBubblePlacement.IN_TOP_BAR
        )
        val desktop = DockPlatform.DESKTOP.defaultProfile().copy(
            style = DockStyle.SIDE_RAIL, labelMode = DockLabelMode.ALWAYS, vibrant = false,
            sidebarExpanded = true, sidebarStyle = SidebarStyle.CLASSIC_RAIL,
            workspaceBubblesInBottomDock = true, startupTab = "DISCOVER"
        )
        val settings = PtiloSettings(navigation = NavigationSettings(tabOrders = mapOf("search_modes" to listOf("USER", "ILLUST"))))
            .withDockProfile(DockPlatform.MOBILE, mobile).withDockProfile(DockPlatform.DESKTOP, desktop)
        val restored = ShaftSettingsCompat.importFromJson(ShaftSettingsCompat.exportToJson(settings)).settings
        assertEquals(mobile, restored.dockProfile(DockPlatform.MOBILE))
        assertEquals(desktop, restored.dockProfile(DockPlatform.DESKTOP))
        val reset = restored.withDockProfile(DockPlatform.DESKTOP, DockPlatform.DESKTOP.defaultProfile())
        assertEquals(mobile, reset.dockProfile(DockPlatform.MOBILE))
        assertEquals(DockPlatform.DESKTOP.defaultProfile(), reset.dockProfile(DockPlatform.DESKTOP))
        assertEquals(settings.tabOrders, reset.tabOrders)
    }

    @Test
    fun invalidProfileDoesNotDiscardTheOtherPlatform() {
        val restored = ShaftSettingsCompat.importFromJson(
            """{"ptiloExtensions":{"dockStyle":"DOCKED_BOTTOM","mobileDockProfile":{"style":"INVALID"},
                "desktopDockProfile":{"startupTab":"ME","futureOption":true}}}"""
        ).settings
        assertEquals(DockStyle.DOCKED_BOTTOM, restored.dockProfile(DockPlatform.MOBILE).style)
        assertEquals("ME", restored.dockProfile(DockPlatform.DESKTOP).startupTab)
    }
}
