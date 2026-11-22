package org.nsh07.pomodoro.ui.workspace

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.PtiloBottomDockBar
import org.nsh07.pomodoro.ui.PtiloCollapsedTopBarActions
import org.nsh07.pomodoro.ui.PtiloTab
import org.nsh07.pomodoro.ui.PtiloWindowTier
import org.nsh07.pomodoro.ui.ProvideExpressiveShapes
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.domain.DockProfile
import org.ptilo.core.domain.DockStyle
import org.ptilo.core.domain.NavigationSettings
import org.ptilo.core.domain.PtiloSettings

private fun previewCollapsedActions(downloadCount: Int = 2): PtiloCollapsedTopBarActions =
    PtiloCollapsedTopBarActions(
        activeTab = PtiloTab.RECOMMEND,
        showSearch = true,
        showQuickReview = true,
        showDownloads = true,
        showSettings = true,
        showAccount = true,
        activeDownloadCount = downloadCount
    )

private fun previewPhoneSettings(): PtiloSettings = PtiloSettings(
    navigation = NavigationSettings(
        topBarHideOnScroll = true,
        topBarShowSearch = true,
        topBarShowQuickReview = true,
        topBarShowDownloads = true,
        topBarShowSettings = true,
        topBarShowAccount = true,
        mobileDockProfile = DockProfile(style = DockStyle.FLOATING_BOTTOM),
        desktopDockProfile = DockProfile(style = DockStyle.FLOATING_BOTTOM)
    )
)

@Preview(widthDp = 390, heightDp = 320, showBackground = true)
@Composable
private fun MobileCollapsedToolsOnlyLightPreview() {
    val settings = remember { previewPhoneSettings() }
    TomatoTheme(darkTheme = false) {
        ProvideExpressiveShapes(settings = settings) {
            val manager = remember { WorkspaceManager() }
            Surface(color = colorScheme.surface, modifier = Modifier.width(390.dp).height(320.dp)) {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                        PtiloBottomDockBar(
                            visibleTabs = listOf(PtiloTab.RECOMMEND, PtiloTab.DISCOVER, PtiloTab.RANKING, PtiloTab.ME),
                            activeTab = PtiloTab.RECOMMEND,
                            settings = settings,
                            windowTier = PtiloWindowTier.PHONE,
                            onTabSelect = {}
                        )
                    }
                    PtiloWorkspaceBubbleBarOverlay(
                        manager = manager,
                        settings = settings,
                        windowTier = PtiloWindowTier.PHONE,
                        collapsedTopBarActions = previewCollapsedActions(downloadCount = 3),
                        topBarToolsExpanded = false,
                        onSelectWorkspace = {},
                        onDismissWorkspace = {},
                        onOpenDiscoverFeed = {}
                    )
                }
            }
        }
    }
}

@Preview(widthDp = 390, heightDp = 320, showBackground = true)
@Composable
private fun MobileCollapsedToolsExpandedLightPreview() {
    val settings = remember { previewPhoneSettings() }
    TomatoTheme(darkTheme = false) {
        ProvideExpressiveShapes(settings = settings) {
            val manager = remember { WorkspaceManager() }
            Surface(color = colorScheme.surface, modifier = Modifier.width(390.dp).height(320.dp)) {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                        PtiloBottomDockBar(
                            visibleTabs = listOf(PtiloTab.RECOMMEND, PtiloTab.DISCOVER, PtiloTab.RANKING, PtiloTab.ME),
                            activeTab = PtiloTab.RECOMMEND,
                            settings = settings,
                            windowTier = PtiloWindowTier.PHONE,
                            onTabSelect = {}
                        )
                    }
                    PtiloWorkspaceBubbleBarOverlay(
                        manager = manager,
                        settings = settings,
                        windowTier = PtiloWindowTier.PHONE,
                        collapsedTopBarActions = previewCollapsedActions(downloadCount = 2),
                        topBarToolsExpanded = true,
                        onSelectWorkspace = {},
                        onDismissWorkspace = {},
                        onOpenDiscoverFeed = {}
                    )
                }
            }
        }
    }
}

@Preview(widthDp = 390, heightDp = 320, showBackground = true)
@Composable
private fun MobileFusedCapsuleDarkPreview() {
    val settings = remember { previewPhoneSettings() }
    TomatoTheme(darkTheme = true) {
        ProvideExpressiveShapes(settings = settings) {
            val manager = remember {
                WorkspaceManager(
                    listOf(
                        ArtistWorkspace("ws-1", 1001L, "望月けい", lastUsedAt = 3L),
                        ArtistWorkspace("ws-2", 1002L, "Mika Pikazo", lastUsedAt = 2L),
                        ArtistWorkspace("ws-3", 1003L, "米山舞", lastUsedAt = 1L)
                    ),
                    initialSelectedId = "ws-1"
                )
            }
            Surface(color = colorScheme.surface, modifier = Modifier.width(390.dp).height(320.dp)) {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                        PtiloBottomDockBar(
                            visibleTabs = listOf(PtiloTab.RECOMMEND, PtiloTab.DISCOVER, PtiloTab.RANKING, PtiloTab.ME),
                            activeTab = PtiloTab.RECOMMEND,
                            settings = settings,
                            windowTier = PtiloWindowTier.PHONE,
                            onTabSelect = {}
                        )
                    }
                    PtiloWorkspaceBubbleBarOverlay(
                        manager = manager,
                        settings = settings,
                        windowTier = PtiloWindowTier.PHONE,
                        collapsedTopBarActions = previewCollapsedActions(downloadCount = 1),
                        onSelectWorkspace = {},
                        onDismissWorkspace = {},
                        onOpenDiscoverFeed = {}
                    )
                }
            }
        }
    }
}

@Preview(widthDp = 390, heightDp = 360, showBackground = true)
@Composable
private fun MobileFusedExpandedDarkPreview() {
    val settings = remember { previewPhoneSettings() }
    TomatoTheme(darkTheme = true) {
        ProvideExpressiveShapes(settings = settings) {
            val manager = remember {
                WorkspaceManager(
                    listOf(
                        ArtistWorkspace("ws-1", 1001L, "望月けい", lastUsedAt = 3L),
                        ArtistWorkspace("ws-2", 1002L, "Mika Pikazo", lastUsedAt = 2L),
                        ArtistWorkspace("ws-3", 1003L, "米山舞", lastUsedAt = 1L)
                    ),
                    initialSelectedId = "ws-1"
                ).apply {
                    setBarState(BubbleBarVisualState.EXPANDED)
                }
            }
            Surface(color = colorScheme.surface, modifier = Modifier.width(390.dp).height(360.dp)) {
                Box(Modifier.fillMaxSize()) {
                    PtiloWorkspaceBubbleBarOverlay(
                        manager = manager,
                        settings = settings,
                        windowTier = PtiloWindowTier.PHONE,
                        collapsedTopBarActions = previewCollapsedActions(downloadCount = 4),
                        onSelectWorkspace = {},
                        onDismissWorkspace = {},
                        onOpenDiscoverFeed = {}
                    )
                }
            }
        }
    }
}
