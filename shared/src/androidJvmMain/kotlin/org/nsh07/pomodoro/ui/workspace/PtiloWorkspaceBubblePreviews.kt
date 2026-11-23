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
import org.nsh07.pomodoro.ui.PtiloTab
import org.nsh07.pomodoro.ui.PtiloWindowTier
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import org.ptilo.core.domain.DockProfile
import org.ptilo.core.domain.DockStyle
import org.ptilo.core.domain.NavigationSettings
import org.ptilo.core.domain.PtiloSettings

private fun sampleWorkspaces(): List<ArtistWorkspace> {
    val sampleIllust = IllustSummaryDto(
        id = 12345L,
        title = "苍穹回响",
        authorId = 1001L,
        authorName = "望月けい",
        previewUrl = "",
        width = 800,
        height = 1200,
        pageCount = 2,
        tags = listOf("original"),
        isBookmarked = false,
        totalBookmarks = 1200,
        totalViews = 45000,
        isAi = false,
        isR18 = false
    )
    return listOf(
        ArtistWorkspace("ws-1", 1001L, "望月けい", artworkTabs = listOf(sampleIllust), activeWorkId = 12345L, lastUsedAt = 6L),
        ArtistWorkspace("ws-2", 1002L, "Mika Pikazo", presentationState = WorkspacePresentationState(DetailPresentationStyle.FLOATING_CENTER, DetailSidebarSide.RIGHT), lastUsedAt = 5L),
        ArtistWorkspace("ws-3", 1003L, "米山舞", lastUsedAt = 4L),
        ArtistWorkspace("ws-4", 1004L, "ASK", lastUsedAt = 3L),
        ArtistWorkspace("ws-5", 1005L, "LM7", dormant = true, lastUsedAt = 2L),
        ArtistWorkspace("ws-6", 1006L, "Liduke", dormant = true, lastUsedAt = 1L)
    )
}

@Preview(showBackground = true)
@Composable
private fun BubbleBarTabletExpandedLightPreview() {
    TomatoTheme(darkTheme = false) {
        val manager = remember {
            WorkspaceManager(sampleWorkspaces(), initialSelectedId = "ws-1").apply {
                setBarState(BubbleBarVisualState.EXPANDED)
            }
        }
        Surface(color = colorScheme.surface, modifier = Modifier.width(720.dp).height(260.dp)) {
            Box(Modifier.fillMaxSize()) {
                PtiloWorkspaceBubbleBarOverlay(
                    manager = manager,
                    settings = PtiloSettings(),
                    windowTier = PtiloWindowTier.TABLET,
                    onSelectWorkspace = {},
                    onDismissWorkspace = {},
                    onOpenDiscoverFeed = {}
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun BubbleBarPhoneCollapsedDarkPreview() {
    TomatoTheme(darkTheme = true) {
        val manager = remember {
            WorkspaceManager(sampleWorkspaces(), initialSelectedId = "ws-1").apply {
                setBarState(BubbleBarVisualState.COLLAPSED)
            }
        }
        Surface(color = colorScheme.surface, modifier = Modifier.width(390.dp).height(420.dp)) {
            Box(Modifier.fillMaxSize()) {
                PtiloWorkspaceBubbleBarOverlay(
                    manager = manager,
                    settings = PtiloSettings(),
                    windowTier = PtiloWindowTier.PHONE,
                    onSelectWorkspace = {},
                    onDismissWorkspace = {},
                    onOpenDiscoverFeed = {}
                )
            }
        }
    }
}

/** 手机端气泡应浮在底栏右上方，而不是占用底栏槽位。 */
@Preview(widthDp = 390, heightDp = 300, showBackground = true)
@Composable
private fun PhoneDockWithFloatingBubblePreview() {
    TomatoTheme(darkTheme = false) {
        val manager = remember { WorkspaceManager(sampleWorkspaces(), initialSelectedId = "ws-1") }
        val settings = remember {
            PtiloSettings(
                navigation = NavigationSettings(
                    mobileDockProfile = DockProfile(style = DockStyle.DOCKED_BOTTOM),
                    desktopDockProfile = DockProfile(style = DockStyle.DOCKED_BOTTOM)
                )
            )
        }
        Surface(color = colorScheme.surface, modifier = Modifier.width(390.dp).height(300.dp)) {
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                    PtiloBottomDockBar(
                        visibleTabs = listOf(
                            PtiloTab.RECOMMEND,
                            PtiloTab.DISCOVER,
                            PtiloTab.RANKING,
                            PtiloTab.FOLLOWING,
                            PtiloTab.ME
                        ),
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
                    onSelectWorkspace = {},
                    onDismissWorkspace = {},
                    onOpenDiscoverFeed = {}
                )
            }
        }
    }
}

/** 手机端展开态气泡条：验证底栏居中弹出及工具条上方关闭区域留白，覆盖 360dp 窄屏极限场景。 */
@Preview(widthDp = 360, heightDp = 400, showBackground = true)
@Composable
private fun BubbleBarPhoneExpandedNarrowPreview() {
    TomatoTheme(darkTheme = false) {
        val manager = remember {
            WorkspaceManager(sampleWorkspaces(), initialSelectedId = "ws-1").apply {
                setBarState(BubbleBarVisualState.EXPANDED)
            }
        }
        Surface(color = colorScheme.surface, modifier = Modifier.width(360.dp).height(400.dp)) {
            Box(Modifier.fillMaxSize()) {
                PtiloWorkspaceBubbleBarOverlay(
                    manager = manager,
                    settings = PtiloSettings(),
                    windowTier = PtiloWindowTier.PHONE,
                    onSelectWorkspace = {},
                    onDismissWorkspace = {},
                    onOpenDiscoverFeed = {}
                )
            }
        }
    }
}
