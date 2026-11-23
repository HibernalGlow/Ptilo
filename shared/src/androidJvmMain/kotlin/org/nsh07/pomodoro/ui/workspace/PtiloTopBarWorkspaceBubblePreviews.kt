package org.nsh07.pomodoro.ui.workspace

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.contracts.IllustSummaryDto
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
        ArtistWorkspace("ws-2", 1002L, "Mika Pikazo", lastUsedAt = 5L),
        ArtistWorkspace("ws-3", 1003L, "米山舞", lastUsedAt = 4L),
        ArtistWorkspace("ws-4", 1004L, "ASK", lastUsedAt = 3L),
        ArtistWorkspace("ws-5", 1005L, "LM7", dormant = true, lastUsedAt = 2L),
        ArtistWorkspace("ws-6", 1006L, "Liduke", dormant = true, lastUsedAt = 1L)
    )
}

/**
 * 竖屏基线（400dp 宽，如主力测试机 400 × 890 dp）：
 * 标题栏气泡原地展开为纵向工具条（Column），紧凑占用右侧边缘空间，不遮挡画面与底部 Dock。
 */
@Preview(name = "TopBar Bubble · Portrait 400dp (Vertical In-Place Toolbar)", widthDp = 400, heightDp = 360, showBackground = true)
@Composable
private fun PtiloTopBarBubblePortraitVerticalExpandedPreview() {
    TomatoTheme(darkTheme = false) {
        val manager = remember {
            WorkspaceManager(sampleWorkspaces(), initialSelectedId = "ws-1").apply {
                setBarState(BubbleBarVisualState.EXPANDED)
            }
        }
        Surface(color = colorScheme.surface, modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().padding(12.dp)) {
                // 模拟标题栏顶层锚点位置（右上角）
                Box(modifier = Modifier.align(Alignment.TopEnd)) {
                    PtiloTopBarInPlaceWorkspaceBubbleContent(
                        manager = manager,
                        settings = PtiloSettings(),
                        isHorizontal = false,
                        screenWidth = 400.dp,
                        screenHeight = 890.dp,
                        onOpenDiscoverFeed = {},
                        onSelectWorkspace = {},
                        onDismissWorkspace = {},
                        onCollapse = {}
                    )
                }
            }
        }
    }
}

/**
 * 极窄屏基线（360dp 宽，严苛测试基准）：
 * 验证纵向原地工具条在 360dp 下也能完整显示，不挤占其他元素、不超界。
 */
@Preview(name = "TopBar Bubble · Narrow 360dp (Vertical In-Place Toolbar)", widthDp = 360, heightDp = 340, showBackground = true)
@Composable
private fun PtiloTopBarBubbleNarrowPhoneVerticalPreview() {
    TomatoTheme(darkTheme = true) {
        val manager = remember {
            WorkspaceManager(sampleWorkspaces().take(3), initialSelectedId = "ws-1").apply {
                setBarState(BubbleBarVisualState.EXPANDED)
            }
        }
        Surface(color = colorScheme.surface, modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().padding(8.dp)) {
                Box(modifier = Modifier.align(Alignment.TopEnd)) {
                    PtiloTopBarInPlaceWorkspaceBubbleContent(
                        manager = manager,
                        settings = PtiloSettings(),
                        isHorizontal = false,
                        screenWidth = 360.dp,
                        screenHeight = 780.dp,
                        onOpenDiscoverFeed = {},
                        onSelectWorkspace = {},
                        onDismissWorkspace = {},
                        onCollapse = {}
                    )
                }
            }
        }
    }
}

/**
 * 横屏基线（800dp 宽，如手机横屏 890 × 400 dp 或平板）：
 * 标题栏气泡自适应展开为横向工具条（Row），向左就地水平排布，高度仅 ~56dp。
 */
@Preview(name = "TopBar Bubble · Landscape 800dp (Horizontal In-Place Toolbar)", widthDp = 800, heightDp = 180, showBackground = true)
@Composable
private fun PtiloTopBarBubbleLandscapeHorizontalExpandedPreview() {
    TomatoTheme(darkTheme = false) {
        val manager = remember {
            WorkspaceManager(sampleWorkspaces(), initialSelectedId = "ws-1").apply {
                setBarState(BubbleBarVisualState.EXPANDED)
            }
        }
        Surface(color = colorScheme.surface, modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().padding(16.dp)) {
                Box(modifier = Modifier.align(Alignment.TopEnd)) {
                    PtiloTopBarInPlaceWorkspaceBubbleContent(
                        manager = manager,
                        settings = PtiloSettings(),
                        isHorizontal = true,
                        screenWidth = 800.dp,
                        screenHeight = 400.dp,
                        onOpenDiscoverFeed = {},
                        onSelectWorkspace = {},
                        onDismissWorkspace = {},
                        onCollapse = {}
                    )
                }
            }
        }
    }
}
