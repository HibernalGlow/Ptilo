package org.nsh07.pomodoro.ui

import org.ptilo.core.domain.DockPlatform
import org.ptilo.core.domain.DockStyle
import org.ptilo.core.domain.NavigationSettings
import org.ptilo.core.domain.SidebarStyle
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.dockProfile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PtiloDockNavigationTest {
    @Test
    fun useFirstVisibleTabUnlessAVisibleStartupTabWasSelected() {
        val firstTabs = listOf(PtiloTab.SEARCH, PtiloTab.ME, PtiloTab.RECOMMEND, PtiloTab.DISCOVER)
        val profile = DockPlatform.MOBILE.defaultProfile().copy(
            tabOrder = (firstTabs + (PtiloTab.entries - firstTabs.toSet())).map(PtiloTab::name)
        )
        assertEquals(PtiloTab.ME, profile.initialTab())
        assertEquals(PtiloTab.DISCOVER, profile.copy(startupTab = "DISCOVER").initialTab())
        assertEquals(PtiloTab.ME, profile.copy(startupTab = "SEARCH").initialTab())
        assertEquals(PtiloTab.ME, profile.copy(startupTab = "NOVELS").initialTab())
    }

    @Test
    fun hidingStartupEntryClearsItAndAllEntriesCanBeHidden() {
        val profile = DockPlatform.MOBILE.defaultProfile().copy(startupTab = "FOLLOWING")
        val edited = profile.withTabVisibility(PtiloTab.FOLLOWING, false)
        assertNull(edited.startupTab)
        assertFalse(edited.showsTab(PtiloTab.FOLLOWING))

        var allHidden = edited
        PtiloTab.entries.forEach { tab ->
            allHidden = allHidden.withTabVisibility(tab, false)
            assertFalse(allHidden.showsTab(tab))
        }
        assertTrue(allHidden.visibleTabs().isEmpty())
        assertEquals(allHidden.orderedTabs().first(), allHidden.initialTab())
    }

    @Test
    fun dragReorderMovesItemsAcrossMidpointsCleanly() {
        val initial = listOf(PtiloTab.RECOMMEND, PtiloTab.DISCOVER, PtiloTab.SEARCH, PtiloTab.LIBRARY)
        val heights = initial.associate { it.name to 100 }
        val (afterDown, offsetDown, movedDown) = stepDragReorder(
            items = initial,
            draggedKey = PtiloTab.RECOMMEND.name,
            dragOffsetY = 160f,
            itemHeightsPx = heights,
            spacingPx = 10f,
            defaultHeightPx = 100f,
            keyOf = { it.name }
        )
        assertTrue(movedDown)
        assertEquals(listOf(PtiloTab.DISCOVER, PtiloTab.RECOMMEND, PtiloTab.SEARCH, PtiloTab.LIBRARY), afterDown)
        assertEquals(50f, offsetDown)

        val (afterUp, offsetUp, movedUp) = stepDragReorder(
            items = afterDown,
            draggedKey = PtiloTab.LIBRARY.name,
            dragOffsetY = -180f,
            itemHeightsPx = heights,
            spacingPx = 10f,
            defaultHeightPx = 100f,
            keyOf = { it.name }
        )
        assertTrue(movedUp)
        assertEquals(listOf(PtiloTab.DISCOVER, PtiloTab.LIBRARY, PtiloTab.RECOMMEND, PtiloTab.SEARCH), afterUp)
        assertEquals(40f, offsetUp)
    }

    @Test
    fun normalizeLegacyOrderAndKeepDesktopProfileWhileResizing() {
        val settings = PtiloSettings(
            navigation = NavigationSettings(
                dockTabOrder = listOf("ME", "ME", "NOVELS", "DISCOVER"),
                desktopDockProfile = DockPlatform.DESKTOP.defaultProfile().copy(style = DockStyle.SIDE_RAIL, startupTab = "ME"),
            ),
        )
        val mobile = settings.dockProfile(DockPlatform.MOBILE)
        val order = mobile.orderedTabs()
        assertEquals(PtiloTab.entries.toSet(), order.toSet())
        assertEquals(order.size, order.distinct().size)
        assertTrue(order.indexOf(PtiloTab.ME) < order.indexOf(PtiloTab.DISCOVER))
        assertEquals(DockPlatform.DESKTOP, ptiloDockPlatform)
        val desktop = settings.activeDockProfile
        assertEquals(DockStyle.FLOATING_BOTTOM, desktop.styleAt(PtiloWindowTier.PHONE))
        assertEquals(DockStyle.SIDE_RAIL, desktop.styleAt(PtiloWindowTier.DESKTOP))
        assertEquals(PtiloTab.ME, desktop.initialTab())
    }

    @Test
    fun floatingIslandsSplitPrimaryNavigationFromActions() {
        val visible = DockPlatform.DESKTOP.defaultProfile().visibleTabs() + PtiloTab.QUICK_REVIEW + PtiloTab.SETTINGS
        val (top, bottom) = visible.distinct().partitionForFloatingIslands()

        listOf(PtiloTab.RECOMMEND, PtiloTab.DISCOVER, PtiloTab.ME).forEach { assertTrue(top.contains(it)) }
        assertEquals(setOf(PtiloTab.QUICK_REVIEW, PtiloTab.SETTINGS), bottom.toSet())
        assertTrue(top.none { it in bottom })
        assertEquals(visible.distinct().toSet(), (top + bottom).toSet())
    }

    @Test
    fun sideRailDefaultsToFloatingIslandsAndCanSwitchToClassic() {
        val profile = DockPlatform.DESKTOP.defaultProfile()
        assertEquals(SidebarStyle.FLOATING_ISLANDS, profile.sidebarStyle)
        assertEquals(SidebarStyle.CLASSIC_RAIL, profile.copy(sidebarStyle = SidebarStyle.CLASSIC_RAIL).sidebarStyle)
    }
}
