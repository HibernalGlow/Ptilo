package org.nsh07.pomodoro.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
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
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                ExplorerNavigation(OfficialFavoriteTab.entries.map { it.label }, tab.ordinal) { onTab(OfficialFavoriteTab.entries[it]) }
            }
            ExplorerScopeFilter(tab != OfficialFavoriteTab.ARTISTS, novel, privateShelf, onNovel, onPrivate, filterEnabled)
        }
        if (filterEnabled) Text(
            text = (if (tab == OfficialFavoriteTab.ARTISTS) "" else if (novel) "小说 · " else "插画 · ") +
                if (privateShelf) "非公开" else "公开",
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(start = 8.dp, bottom = 6.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (tab == OfficialFavoriteTab.WORKS && tag.isNotEmpty()) {
            InputChip(
                selected = true,
                onClick = onClearTag,
                label = { Text("$tag · 清除筛选", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.heightIn(min = 48.dp)
            )
        }
    }
}

@Composable
internal fun OfficialFavoriteListItem(row: OfficialFavoriteRow, actionLabel: String, allowRemoval: Boolean, onRemove: () -> Unit) {
    ListItem(
        modifier = row.open?.let { Modifier.clickable(onClick = it) } ?: Modifier,
        headlineContent = { Text(row.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        supportingContent = { Text(row.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
        trailingContent = if (row.remove != null) {{
            IconButton(enabled = allowRemoval, onClick = onRemove) {
                Icon(painterResource(Res.drawable.delete), contentDescription = "$actionLabel：${row.title}")
            }
        }} else null
    )
}

@Composable
internal fun ManagementStatus(text: String) {
    Text(text, modifier = Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Preview(name = "官方作品管理 · 窄屏", widthDp = 360, heightDp = 720)
@Composable
private fun OfficialFavoriteWorksPreview() = OfficialFavoritePreview(OfficialFavoriteTab.WORKS, true)

@Composable
private fun OfficialFavoritePreview(tab: OfficialFavoriteTab, dark: Boolean) {
    TomatoTheme(darkTheme = dark, dynamicColor = false) {
        DetailPaneScaffold("收藏与屏蔽", "收藏标签、关注与作品由 Pixiv 账号管理", bottomPadding = 88.dp, onBack = {}) {
            item { ExplorerNavigation(listOf("收藏", "屏蔽"), 0) {} }
            item { OfficialFavoriteFilters(tab, false, dark, if (dark) "墙纸和长标题示例" else "", {}, {}, {}, {}) }
            item {
                OfficialFavoriteListItem(
                    OfficialFavoriteRow("sample", "长标题示例：海岸的灯塔与晚霞，适用于窄屏折行", "示例画师", {},
                        if (dark) {{ error("Preview only") }} else null),
                    actionLabel = "取消收藏", allowRemoval = true, onRemove = {}
                )
            }
            item { TextButton(onClick = {}) { Text("加载更多") } }
        }
    }
}
