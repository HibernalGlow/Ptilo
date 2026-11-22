package org.ptilo.core.domain

import kotlinx.serialization.Serializable

private val defaultHiddenDockTabs = listOf("SEARCH", "LIBRARY", "QUICK_REVIEW", "NOVELS", "DOWNLOADS", "SETTINGS")

/** The device platform, independent of the current window size. */
enum class DockPlatform {
    MOBILE, DESKTOP;

    fun defaultProfile(): DockProfile = DockProfile(workspaceBubblesInBottomDock = this == MOBILE)
}

@Serializable
data class DockProfile(
    val style: DockStyle = DockStyle.FLOATING_BOTTOM,
    val labelMode: DockLabelMode = DockLabelMode.SELECTED_ONLY,
    val vibrant: Boolean = true,
    val tabOrder: List<String> = emptyList(),
    val hiddenTabs: List<String> = defaultHiddenDockTabs,
    val sidebarExpanded: Boolean = false,
    val sidebarStyle: SidebarStyle = SidebarStyle.FLOATING_ISLANDS,
    val workspaceBubblesInBottomDock: Boolean = false,
    /** Phone-only: where the workspace bubble entry is placed. */
    val mobileBubblePlacement: MobileBubblePlacement = MobileBubblePlacement.FLOATING_ABOVE_DOCK,
    /** Null starts on the first visible Dock tab. */
    val startupTab: String? = null
)

/** Missing profiles inherit the old shared settings until they are edited independently. */
fun PtiloSettings.dockProfile(platform: DockPlatform): DockProfile = when (platform) {
    DockPlatform.MOBILE -> mobileDockProfile
    DockPlatform.DESKTOP -> desktopDockProfile
} ?: DockProfile(
    style = dockStyle,
    labelMode = dockLabelMode,
    vibrant = dockVibrant,
    tabOrder = dockTabOrder,
    hiddenTabs = dockHiddenTabs.filterNot {
        when (it) {
            "SEARCH" -> searchAsTab
            "DOWNLOADS" -> downloadsAsTab
            "SETTINGS" -> settingsAsTab
            else -> false
        }
    },
    sidebarExpanded = sidebarExpanded,
    workspaceBubblesInBottomDock = when (platform) {
        DockPlatform.MOBILE -> workspaceBubblesInBottomDockMobile
        DockPlatform.DESKTOP -> workspaceBubblesInBottomDockDesktop
    }
)

fun PtiloSettings.withDockProfile(platform: DockPlatform, profile: DockProfile): PtiloSettings = when (platform) {
    DockPlatform.MOBILE -> copy(navigation = navigation.copy(mobileDockProfile = profile))
    DockPlatform.DESKTOP -> copy(navigation = navigation.copy(desktopDockProfile = profile))
}
