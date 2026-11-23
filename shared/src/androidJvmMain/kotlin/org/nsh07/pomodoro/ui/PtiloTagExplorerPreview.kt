package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme

private val sampleTags = listOf(
    ExplorerTag("夜色"), ExplorerTag("Archive", isMuted = true), ExplorerTag("Archive", 35),
    ExplorerTag("海辺の風景", 89), ExplorerTag("暖光", 17),
    ExplorerTag("构图参考", 42), ExplorerTag("オリジナル"), ExplorerTag("Blue Hours", 3), ExplorerTag("2026", 6),
    ExplorerTag("待整理的长标签：灯塔和浪花之间的晚霞", 1), ExplorerTag("海岸线"), ExplorerTag("壁纸", 121),
    ExplorerTag("旅途"), ExplorerTag("Waves", 9), ExplorerTag("風景", 7), ExplorerTag("街角的咖啡店", 12)
)

@Preview(name = "标签探索器 · 窄屏云视图", widthDp = 360, heightDp = 780)
@Composable
private fun TagExplorerCloudPreview() = TagExplorerPreview(dark = false, index = false, editing = false)

@Preview(name = "标签探索器 · 窄屏索引与多选", widthDp = 360, heightDp = 780)
@Composable
private fun TagExplorerIndexPreview() = TagExplorerPreview(dark = true, index = true, editing = true)

@Preview(name = "标签探索器 · 窄屏深色云与多选", widthDp = 360, heightDp = 780)
@Composable
private fun TagExplorerCloudSelectionPreview() = TagExplorerPreview(dark = true, index = false, editing = true)

@Preview(name = "标签探索器 · 触屏 400 × 890", widthDp = 400, heightDp = 890)
@Composable
private fun TagExplorerPhonePreview() = TagExplorerPreview(dark = true, index = false, editing = true)

@Preview(name = "标签探索器 · 宽屏索引", widthDp = 840, heightDp = 800)
@Composable
private fun TagExplorerWidePreview() = TagExplorerPreview(dark = false, index = true, editing = false)

@Composable
private fun TagExplorerPreview(dark: Boolean, index: Boolean, editing: Boolean) {
    val selected = if (editing) sampleTags.take(3) else emptyList()
    val session = TagExplorerSession(
        sampleTags, "", index, null, selected.map { it.key }.toSet(), selected, sampleTags.size, 121,
        false, null, null, {}, {}, {}, {}, {}, {}, {}
    )
    val footer: (@Composable () -> Unit)? = if (editing) {{ ExplorerSelectionBar(selected, false, {}, {}, {}) }} else null
    TomatoTheme(darkTheme = dark, dynamicColor = false) {
        DetailPaneScaffold("标签探索器", "收藏标签的个人索引", 88.dp, onBack = {}, footer = footer) {
            item { ExplorerNavigation(listOf("收藏", "屏蔽"), 0) {} }
            item { OfficialFavoriteFilters(OfficialFavoriteTab.TAGS, false, false, "", {}, {}, {}, {}) }
            tagExplorer(session)
        }
    }
}
