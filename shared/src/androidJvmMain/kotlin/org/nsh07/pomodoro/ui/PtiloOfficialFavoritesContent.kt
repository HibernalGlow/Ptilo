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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ManagementChoices(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        labels.forEachIndexed { index, label ->
            SegmentedButton(
                selected = index == selected,
                onClick = { onSelect(index) },
                shape = SegmentedButtonDefaults.itemShape(index, labels.size),
                label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            )
        }
    }
}

@Composable
internal fun OfficialFavoriteFilters(
    tab: OfficialFavoriteTab,
    novel: Boolean,
    privateShelf: Boolean,
    tag: String,
    onTab: (OfficialFavoriteTab) -> Unit,
    onNovel: (Boolean) -> Unit,
    onPrivate: (Boolean) -> Unit,
    onClearTag: () -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ManagementChoices(OfficialFavoriteTab.entries.map { it.label }, tab.ordinal) { onTab(OfficialFavoriteTab.entries[it]) }
        if (tab != OfficialFavoriteTab.ARTISTS) {
            ManagementChoices(listOf("插画", "小说"), if (novel) 1 else 0) { onNovel(it == 1) }
        }
        ManagementChoices(listOf("公开", "非公开"), if (privateShelf) 1 else 0) { onPrivate(it == 1) }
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
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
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

@Preview(name = "官方收藏标签 · 窄屏", widthDp = 360, heightDp = 720)
@Composable
private fun OfficialFavoriteTagsPreview() = OfficialFavoritePreview(OfficialFavoriteTab.TAGS, false)

@Preview(name = "官方作品管理 · 窄屏", widthDp = 360, heightDp = 720)
@Composable
private fun OfficialFavoriteWorksPreview() = OfficialFavoritePreview(OfficialFavoriteTab.WORKS, true)

@Composable
private fun OfficialFavoritePreview(tab: OfficialFavoriteTab, dark: Boolean) {
    TomatoTheme(darkTheme = dark, dynamicColor = false) {
        DetailPaneScaffold("收藏与屏蔽", "收藏标签、关注与作品由 Pixiv 账号管理", bottomPadding = 88.dp, onBack = {}) {
            item { ManagementChoices(listOf("收藏", "屏蔽"), 0) {} }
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
