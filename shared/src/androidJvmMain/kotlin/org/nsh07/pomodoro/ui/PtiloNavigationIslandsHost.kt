package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import org.nsh07.pomodoro.ui.workspace.PtiloSidebarWorkspaceBubbles
import org.nsh07.pomodoro.ui.workspace.WorkspaceManager
import org.ptilo.core.domain.DockProfile
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SidebarStyle
import org.ptilo.core.domain.withDockProfile

/**
 * Hosts the tablet/desktop sidebar overlay and wires the shared expand state and the
 * embedded workspace bubbles. Chooses between the floating islands and the classic
 * full-height rail via [SidebarStyle]; both renderers share the same pieces and inset.
 * Kept out of PtiloMainScreen to respect the file line cap.
 */
@Composable
internal fun PtiloSidebarOverlay(
    settings: PtiloSettings,
    dockProfile: DockProfile,
    windowTier: PtiloWindowTier,
    visibleTabs: List<PtiloTab>,
    activeTab: PtiloTab,
    workspaceManager: WorkspaceManager,
    onSettingsChange: (PtiloSettings) -> Unit,
    onSaveSettings: (PtiloSettings) -> Unit,
    onTabSelect: (PtiloTab) -> Unit,
    onOpenDockCustomize: () -> Unit,
    activeDownloadCount: Int,
    onOpenQuickReview: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val onToggleExpand = {
        val updated = settings.withDockProfile(
            ptiloDockPlatform,
            dockProfile.copy(sidebarExpanded = !dockProfile.sidebarExpanded),
        )
        onSettingsChange(updated)
        onSaveSettings(updated)
    }
    val workspaceBubbleSlot: @Composable (Boolean) -> Unit = { expanded ->
        PtiloSidebarWorkspaceBubbles(
            workspaceManager, settings, expanded,
            { workspaceManager.selectWorkspace(it, collapseBar = true) },
            { workspaceManager.dismissWorkspace(it) },
        )
    }
    val quickActionsSlot: @Composable (Boolean) -> Unit = { expanded ->
        SidebarQuickActions(
            activeTab = activeTab,
            visibleTabs = visibleTabs,
            settings = settings,
            expanded = expanded,
            activeDownloadCount = activeDownloadCount,
            onOpenQuickReview = onOpenQuickReview,
            onOpenDownloads = onOpenDownloads,
            onOpenSettings = onOpenSettings,
        )
    }

    when (dockProfile.sidebarStyle) {
        SidebarStyle.FLOATING_ISLANDS -> PtiloFloatingNavigationIslands(
            visibleTabs = visibleTabs,
            activeTab = activeTab,
            settings = settings,
            windowTier = windowTier,
            expanded = dockProfile.sidebarExpanded,
            onToggleExpand = onToggleExpand,
            onTabSelect = onTabSelect,
            onOpenDockCustomize = onOpenDockCustomize,
            workspaceBubbleSlot = workspaceBubbleSlot,
            quickActionsSlot = quickActionsSlot,
            modifier = Modifier.zIndex(8f),
        )

        SidebarStyle.CLASSIC_RAIL -> Box(
            modifier = Modifier.fillMaxSize().zIndex(8f),
            contentAlignment = Alignment.TopStart,
        ) {
            PtiloNavigationRailBar(
                visibleTabs = visibleTabs,
                activeTab = activeTab,
                settings = settings,
                windowTier = windowTier,
                expanded = dockProfile.sidebarExpanded,
                onToggleExpand = onToggleExpand,
                onTabSelect = onTabSelect,
                onOpenDockCustomize = onOpenDockCustomize,
                workspaceBubbleSlot = workspaceBubbleSlot,
                quickActionsSlot = quickActionsSlot,
            )
        }
    }
}
