package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import org.nsh07.pomodoro.ui.workspace.PtiloSidebarWorkspaceBubbles
import org.nsh07.pomodoro.ui.workspace.WorkspaceManager
import org.ptilo.core.domain.DockProfile
import org.ptilo.core.domain.MobileBubblePlacement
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
    isSyncing: Boolean = false,
    onTriggerSync: () -> Unit = {},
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
    val pulseHubHost = LocalPulseHubHost.current
    val pulseHubSlot: (@Composable (Boolean, Modifier) -> Unit)? = pulseHubHost?.let { host ->
        { expanded, mod -> PtiloDesktopSidebarPulseHub(host = host, expanded = expanded, modifier = mod) }
    }
    val quickActionsSlot: @Composable (Boolean) -> Unit = { expanded ->
        SidebarQuickActions(
            activeTab = activeTab,
            visibleTabs = visibleTabs,
            settings = settings,
            expanded = expanded,
            activeDownloadCount = activeDownloadCount,
            isSyncing = isSyncing,
            onTriggerSync = onTriggerSync,
            onOpenQuickReview = onOpenQuickReview,
            onOpenDownloads = onOpenDownloads,
            onOpenSettings = onOpenSettings,
        )
    }

    androidx.compose.runtime.CompositionLocalProvider(
        LocalPtiloSettingsSnapshot provides settings,
    ) {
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
            pulseHubSlot = pulseHubSlot,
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
                pulseHubSlot = pulseHubSlot,
            )
        }
    }
    }
}

/** Main top bar wrapper shared by fixed and collapsible mobile top bar hosts. */
@Composable
internal fun PtiloMainTopBarSlot(
    activeTab: PtiloTab,
    meSubDest: MeSubDestination,
    isInMeSub: Boolean,
    isInQuickTopBarPage: Boolean,
    applyStatusBars: Boolean,
    settings: PtiloSettings,
    dockProfile: DockProfile,
    windowTier: PtiloWindowTier,
    effectiveSidebar: Boolean,
    authStatus: org.ptilo.core.contracts.AuthStatusDto?,
    searchQuery: String,
    activeDownloadCount: Int,
    quickSync: PtiloQuickSyncController,
    workspaceManager: WorkspaceManager,
    allowWorkspaceBubbleExpand: Boolean = true,
    showBackButtonOverride: Boolean? = null,
    subPageTitleOverride: String? = null,
    onBack: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSubmitSearch: (String) -> Unit,
    onOpenSearchPage: () -> Unit,
    onOpenQuickReview: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenSettings: () -> Unit,
    onAccountClick: () -> Unit,
) {
    val strings = LocalPtiloStrings.current
    val showTopBarWorkspaceBubble = windowTier == PtiloWindowTier.PHONE &&
        dockProfile.mobileBubblePlacement == MobileBubblePlacement.IN_TOP_BAR &&
        workspaceManager.workspaces.isNotEmpty()
    PtiloMainTopBar(
        activeTab = activeTab,
        settings = settings,
        windowTier = windowTier,
        effectiveSidebar = effectiveSidebar,
        authStatus = authStatus,
        searchQuery = searchQuery,
        activeDownloadCount = activeDownloadCount,
        showBackButton = showBackButtonOverride ?: (isInMeSub || isInQuickTopBarPage),
        applyStatusBarsPadding = applyStatusBars,
        subPageTitle = subPageTitleOverride ?: when {
            isInMeSub -> meSubDest.title
            isInQuickTopBarPage -> activeTab.label(strings)
            else -> null
        },
        onBack = onBack,
        onSearchQueryChange = onSearchQueryChange,
        onSubmitSearch = onSubmitSearch,
        onOpenSearchPage = onOpenSearchPage,
        isSyncing = quickSync.isSyncing,
        onTriggerSync = quickSync.triggerSync,
        onOpenQuickReview = onOpenQuickReview,
        onOpenDownloads = onOpenDownloads,
        onOpenSettings = onOpenSettings,
        onAccountClick = onAccountClick,
        hasActiveWorkspaceBubble = showTopBarWorkspaceBubble,
        workspaceBubbleSlot = if (showTopBarWorkspaceBubble) {
            { PtiloTopBarWorkspaceBubble(workspaceManager, settings, dockProfile.mobileBubblePlacement, allowWorkspaceBubbleExpand) }
        } else null,
    )
}

/** Floating bottom snackbar host for main screen feedback without occupying top space. */
@Composable
internal fun PtiloMainSnackbarHost(hostState: SnackbarHostState) {
    SnackbarHost(hostState = hostState) { data ->
        Snackbar(
            snackbarData = data,
            shape = shapes.large,
            containerColor = colorScheme.inverseSurface,
            contentColor = colorScheme.inverseOnSurface,
            actionColor = colorScheme.inversePrimary,
        )
    }
}
