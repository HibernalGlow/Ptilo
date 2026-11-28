package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.delete

@Composable
internal fun OfficialFavoriteFilters(
    tab: OfficialFavoriteTab,
    novel: Boolean,
    privateShelf: Boolean,
    tag: String,
    onTab: (OfficialFavoriteTab) -> Unit,
    onNovel: (Boolean) -> Unit,
    onPrivate: (Boolean) -> Unit,
    onClearTag: () -> Unit,
    filterEnabled: Boolean = true
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(Modifier.weight(1f)) {
                    ExplorerNavigation(OfficialFavoriteTab.entries.map { it.label }, tab.ordinal) {
                        onTab(OfficialFavoriteTab.entries[it])
                    }
                }
                ExplorerScopeFilter(tab != OfficialFavoriteTab.ARTISTS, novel, privateShelf, onNovel, onPrivate, filterEnabled)
            }
            if (tab == OfficialFavoriteTab.WORKS && tag.isNotEmpty()) {
                InputChip(
                    selected = true,
                    onClick = onClearTag,
                    label = { Text("$tag · 清除筛选", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.heightIn(min = 40.dp)
                )
            }
        }
    }
}

@Composable
internal fun OfficialFavoriteListItem(
    row: OfficialFavoriteRow,
    index: Int = 0,
    count: Int = 1,
    actionLabel: String,
    allowRemoval: Boolean,
    onRemove: () -> Unit
) {
    SegmentedListItem(
        onClick = { row.open?.invoke() },
        enabled = row.open != null || row.remove != null,
        shapes = segmentedListItemShapes(index, count),
        colors = listItemColors,
        supportingContent = {
            Text(row.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = typography.bodySmall)
        },
        trailingContent = if (row.remove != null) {{
            IconButton(enabled = allowRemoval, onClick = onRemove) {
                Icon(
                    painterResource(Res.drawable.delete),
                    contentDescription = "$actionLabel：${row.title}",
                    tint = colorScheme.error
                )
            }
        }} else null
    ) {
        Text(row.title, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun ManagementStatus(text: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colorScheme.surfaceContainerLowest,
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
    ) {
        Text(
            text = text,
            style = typography.bodyMedium,
            color = colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)
        )
    }
}

@Preview(name = "官方作品管理 · 窄屏", widthDp = 360, heightDp = 720)
@Composable
private fun OfficialFavoriteWorksPreview() = OfficialFavoritePreview(OfficialFavoriteTab.WORKS, true)

@Composable
private fun OfficialFavoritePreview(tab: OfficialFavoriteTab, dark: Boolean) {
    TomatoTheme(darkTheme = dark, dynamicColor = false) {
        DetailPaneScaffold("收藏与屏蔽", "管理收藏标签、Pixiv 收藏分类、已关注画师与作品", bottomPadding = 88.dp, onBack = {}) {
            item { ExplorerNavigation(listOf("收藏", "屏蔽"), 0) {} }
            item { OfficialFavoriteFilters(tab, false, dark, if (dark) "墙纸和长标题示例" else "", {}, {}, {}, {}) }
            item {
                OfficialFavoriteListItem(
                    OfficialFavoriteRow("sample", "长标题示例：海岸的灯塔与晚霞，适用于窄屏折行", "示例画师", {},
                        if (dark) {{ error("Preview only") }} else null),
                    index = 0,
                    count = 1,
                    actionLabel = "取消收藏", allowRemoval = true, onRemove = {}
                )
            }
            item { TextButton(onClick = {}) { Text("加载更多") } }
        }
    }
}
