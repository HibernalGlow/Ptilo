package org.nsh07.pomodoro.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.nsh07.pomodoro.ui.workspace.ArtworkTabPicker
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide

private val previewWorks = List(7) { index ->
    IllustSummaryDto(
        id = index.toLong() + 1L,
        title = if (index == 0) "有一段很长标题的测试作品 · 夜航" else "测试作品 ${index + 1}",
        authorId = 1L,
        authorName = "测试画师",
        previewUrl = "",
        width = listOf(700, 1500, 900)[index % 3],
        height = 900,
        pageCount = 1,
        totalBookmarks = 0,
        totalViews = 0,
        isBookmarked = false,
        isAi = false,
        isR18 = false,
        tags = listOf("原创插画", "夜空", "长标签示例", "星光", "测试标签", "风景", "手绘", "街景", "黄昏")
    )
}

@Preview
@Composable
private fun PreviewNarrowInspectorWithTabs() {
    PreviewInspectorDetails(width = 320.dp, dark = true, tabs = previewWorks.take(3))
}

@Preview
@Composable
private fun PreviewWideInspectorSingleTabHidden() {
    PreviewInspectorDetails(width = 560.dp, dark = false, tabs = previewWorks.take(1))
}

@Preview
@Composable
private fun PreviewTagsExpandedDark() {
    PreviewTagsState(width = 320.dp, dark = true, expanded = true, showTitle = true)
}

@Preview
@Composable
private fun PreviewTagsExpandedLight() {
    PreviewTagsState(width = 560.dp, dark = false, expanded = true, showTitle = true)
}

@Preview
@Composable
private fun PreviewTagsNoTitleCollapsed() {
    PreviewTagsState(width = 320.dp, dark = true, expanded = false, showTitle = false)
}

@Preview(name = "作品标签 · 三态阅读", widthDp = 360)
@Composable
private fun PreviewTagStatusReading() {
    TomatoTheme(darkTheme = false, dynamicColor = false) {
        Surface {
            Column(Modifier.padding(10.dp)) {
                PtiloTagCollection(
                    tags = previewWorks.first().tags.map { org.ptilo.core.contracts.WorkTagDto(it) },
                    onTagClick = {},
                    initialExpanded = true,
                    batchActions = PtiloTagBatchActions(setOf("原创插画"), setOf("夜空")) { _, _ -> }
                )
            }
        }
    }
}

@Preview
@Composable
private fun PreviewTagsMultiSelectSearchDark() {
    PreviewTagsMultiSelectState(width = 360.dp, dark = true)
}

@Preview
@Composable
private fun PreviewTagsMultiSelectSearchLight() {
    PreviewTagsMultiSelectState(width = 360.dp, dark = false)
}

@Composable
private fun PreviewTagsMultiSelectState(width: Dp, dark: Boolean) {
    TomatoTheme(darkTheme = dark, dynamicColor = false) {
        Surface(Modifier.width(width), color = colorScheme.surfaceContainerLow) {
            Column(Modifier.padding(10.dp)) {
                PtiloTagCollection(
                    tags = previewWorks.first().tags.map { org.ptilo.core.contracts.WorkTagDto(it) },
                    onTagClick = {},
                    resetKey = "preview_tag_selection",
                    initialExpanded = true,
                    initialSelectionMode = true,
                    initialSelectedTags = listOf("原创插画", "夜空", "星光"),
                    batchActions = PtiloTagBatchActions(setOf("原创插画", "夜空"), setOf("夜空")) { _, _ -> }
                )
            }
        }
    }
}

@Composable
private fun PreviewTagsState(width: Dp, dark: Boolean, expanded: Boolean, showTitle: Boolean) {
    TomatoTheme(darkTheme = dark, dynamicColor = false) {
        Surface(Modifier.width(width), color = colorScheme.surfaceContainerLow) {
            Column(Modifier.padding(10.dp)) {
                InspectorTagsModule(
                    illust = previewWorks.first(),
                    detailTags = emptyList(),
                    onTagClick = {},
                    showTitle = showTitle,
                    initialExpanded = expanded
                )
            }
        }
    }
}

@Preview
@Composable
private fun PreviewHideSingleArtworkTabSetting() {
    TomatoTheme(darkTheme = false, dynamicColor = false) {
        Surface(Modifier.width(320.dp)) {
            Column(Modifier.padding(12.dp)) {
                HideSingleArtworkTabSetting(checked = true, onCheckedChange = {})
            }
        }
    }
}

@Composable
private fun PreviewInspectorDetails(width: Dp, dark: Boolean, tabs: List<IllustSummaryDto>) {
    TomatoTheme(darkTheme = dark, dynamicColor = false) {
        Surface(Modifier.width(width), color = colorScheme.surfaceContainerLow) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                IllustInspectorHeader(
                    presentationStyle = DetailPresentationStyle.SIDE_PANEL,
                    sidebarSide = DetailSidebarSide.RIGHT,
                    sidebarPinned = true,
                    isPhone = false,
                    onChangeStyle = { _, _ -> },
                    onToggleSidebarPinned = {},
                    onClose = {},
                    artworkTabs = if (showArtworkTabPicker(tabs.size, hideSingle = true)) {
                        { ArtworkTabPicker(tabs, activeId = tabs.first().id, onSelect = {}, onClose = {}) }
                    } else null
                )
                Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    InspectorTagsModule(previewWorks.first(), emptyList(), onTagClick = {})
                    InspectorRelatedGallery(previewWorks, onSelect = {}) { illust ->
                        PreviewThumbnail(illust)
                    }
                }
            }
        }
    }
}

/** Synthetic portrait, square and landscape artwork with visible corners, no local or network images. */
@Composable
private fun PreviewThumbnail(illust: IllustSummaryDto) {
    val paper = colorScheme.tertiaryContainer
    val ink = colorScheme.onTertiaryContainer
    Canvas(Modifier.fillMaxSize()) {
        val ratio = illust.width.toFloat() / illust.height
        val width = minOf(size.width, size.height * ratio)
        val height = width / ratio
        val x = (size.width - width) / 2f
        val y = (size.height - height) / 2f
        drawRect(paper, Offset(x, y), Size(width, height))
        drawCircle(ink, minOf(width, height) * .18f, Offset(size.width / 2f, size.height / 2f))
        drawLine(ink, Offset(x + 4f, y + height - 5f), Offset(x + width - 4f, y + height - 5f), strokeWidth = 2f)
    }
}
