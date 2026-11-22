package org.nsh07.pomodoro.ui

import org.ptilo.core.domain.DockPlatform
import org.ptilo.core.domain.DockProfile
import org.ptilo.core.domain.DockStyle
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.dockProfile

internal expect val ptiloDockPlatform: DockPlatform

internal val PtiloSettings.activeDockProfile: DockProfile
    get() = dockProfile(ptiloDockPlatform)

internal val DockPlatform.label: String
    get() = when (this) {
        DockPlatform.MOBILE -> "移动端"
        DockPlatform.DESKTOP -> "桌面端"
    }

private val defaultDockOrder = listOf(
    PtiloTab.RECOMMEND, PtiloTab.DISCOVER, PtiloTab.FOLLOWING, PtiloTab.ME, PtiloTab.RANKING,
    PtiloTab.SEARCH, PtiloTab.LIBRARY, PtiloTab.QUICK_REVIEW, PtiloTab.DOWNLOADS, PtiloTab.STATS, PtiloTab.SETTINGS
)

internal val PtiloTab.isRequiredInDock: Boolean
    get() = this == PtiloTab.RECOMMEND || this == PtiloTab.DISCOVER || this == PtiloTab.ME

/** Preserve the saved order and insert new tabs next to their default neighbors. */
internal fun DockProfile.orderedTabs(): List<PtiloTab> {
    val result = tabOrder.mapNotNull { name -> defaultDockOrder.find { it.name == name } }
        .distinct().toMutableList()
    defaultDockOrder.forEachIndexed { index, tab ->
        if (tab !in result) {
            val anchor = defaultDockOrder.take(index).lastOrNull { it in result }
            result.add(if (anchor == null) 0 else result.indexOf(anchor) + 1, tab)
        }
    }
    return result
}

internal fun DockProfile.showsTab(tab: PtiloTab): Boolean = tab.isRequiredInDock || tab.name !in hiddenTabs

internal fun DockProfile.visibleTabs(): List<PtiloTab> = orderedTabs().filter { showsTab(it) }

internal fun DockProfile.initialTab(): PtiloTab {
    val visibleTabs = visibleTabs()
    return visibleTabs.find { it.name == startupTab } ?: visibleTabs.first()
}

private val floatingIslandBottomTabs = setOf(PtiloTab.QUICK_REVIEW, PtiloTab.SETTINGS)

/** Split the visible tabs between the top (primary navigation) and bottom (actions) floating islands. */
internal fun List<PtiloTab>.partitionForFloatingIslands(): Pair<List<PtiloTab>, List<PtiloTab>> =
    filterNot { it in floatingIslandBottomTabs } to filter { it in floatingIslandBottomTabs }

internal fun DockProfile.withTabVisibility(tab: PtiloTab, visible: Boolean): DockProfile {
    if (tab.isRequiredInDock) return this
    return copy(
        hiddenTabs = if (visible) hiddenTabs - tab.name else (hiddenTabs + tab.name).distinct(),
        startupTab = startupTab.takeUnless { !visible && it == tab.name }
    )
}

internal fun DockProfile.styleAt(windowTier: PtiloWindowTier): DockStyle =
    if (windowTier == PtiloWindowTier.PHONE && style == DockStyle.SIDE_RAIL) DockStyle.FLOATING_BOTTOM else style
