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

private val samplePreviews: Map<String, TagRepresentative?> = mapOf(
    ExplorerTag("夜色").key to TagRepresentative(101L, "月下海岸", "preview://night", false, TagRepresentative.Origin.BOOKMARK),
    ExplorerTag("Archive", 35).key to TagRepresentative(102L, "归档速写集", "preview://archive", false, TagRepresentative.Origin.BOOKMARK),
    ExplorerTag("海辺の風景", 89).key to TagRepresentative(103L, "海边灯塔与晚霞", "preview://sea", false, TagRepresentative.Origin.BOOKMARK),
    ExplorerTag("暖光", 17).key to TagRepresentative(104L, "黄昏的窗台", "preview://warm", false, TagRepresentative.Origin.POPULAR),
    ExplorerTag("构图参考", 42).key to TagRepresentative(105L, "俯视街景构图", "preview://comp", false, TagRepresentative.Origin.TRENDING),
    ExplorerTag("壁纸", 121).key to TagRepresentative(106L, "星空与云海", "preview://wall", false, TagRepresentative.Origin.BOOKMARK)
)

@Preview(name = "标签探索器 · 窄屏画廊预览", widthDp = 360, heightDp = 780)
@Composable
private fun TagExplorerCloudPreview() = TagExplorerPreview(dark = false, index = false, editing = false)

@Preview(name = "标签探索器 · 窄屏索引与多选", widthDp = 360, heightDp = 780)
@Composable
private fun TagExplorerIndexPreview() = TagExplorerPreview(dark = true, index = true, editing = true)

@Preview(name = "标签探索器 · 窄屏深色画廊与多选", widthDp = 360, heightDp = 780)
@Composable
private fun TagExplorerCloudSelectionPreview() = TagExplorerPreview(dark = true, index = false, editing = true)

@Preview(name = "标签探索器 · 触屏 400 × 890", widthDp = 400, heightDp = 890)
@Composable
private fun TagExplorerPhonePreview() = TagExplorerPreview(dark = true, index = false, editing = true)

@Preview(name = "标签探索器 · 宽屏画廊预览", widthDp = 840, heightDp = 800)
@Composable
private fun TagExplorerWidePreview() = TagExplorerPreview(dark = true, index = false, editing = false)

@Composable
private fun TagExplorerPreview(dark: Boolean, index: Boolean, editing: Boolean) {
    val selected = if (editing) sampleTags.take(3) else emptyList()
    val session = TagExplorerSession(
        visible = sampleTags,
        query = "",
        index = index,
        letter = null,
        selection = selected.map { it.key }.toSet(),
        selected = selected,
        total = sampleTags.size,
        maxCount = 121,
        busy = false,
        status = null,
        retry = null,
        previews = samplePreviews,
        onQuery = {},
        onIndex = {},
        onLetter = {},
        onSelect = {},
        onClear = {},
        onInspect = {},
        onInspectTag = {},
        onRemoveTag = {},
        onEdit = {}
    )
    val footer: (@Composable () -> Unit)? = if (editing) {{ ExplorerSelectionBar(selected, false, {}, {}, {}) }} else null
    TomatoTheme(darkTheme = dark, dynamicColor = false) {
        DetailPaneScaffold("收藏与屏蔽", "管理收藏标签、Pixiv 收藏分类、已关注画师与作品", 88.dp, onBack = {}, footer = footer) {
            item { ExplorerNavigation(listOf("收藏", "屏蔽"), 0) {} }
            item { OfficialFavoriteFilters(OfficialFavoriteTab.TAGS, false, false, "", {}, {}, {}, {}) }
            tagExplorer(session)
        }
    }
}
