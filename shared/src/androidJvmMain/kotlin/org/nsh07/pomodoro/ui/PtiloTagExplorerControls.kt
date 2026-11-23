package org.nsh07.pomodoro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.ptilo.core.domain.PtiloSettings

@Composable
internal fun ExplorerScopeFilter(
    showMedia: Boolean, novel: Boolean, privateShelf: Boolean,
    onNovel: (Boolean) -> Unit, onPrivate: (Boolean) -> Unit, enabled: Boolean = true
) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }, enabled = enabled, modifier = Modifier.heightIn(min = 48.dp)) { Text("筛选") }
        DropdownMenu(expanded = open && enabled, onDismissRequest = { open = false }) {
            if (showMedia) {
                listOf("插画", "小说").forEachIndexed { i, text ->
                    DropdownMenuItem(text = { Text(if (novel == (i == 1)) "✓  $text" else text) }, onClick = { onNovel(i == 1) })
                }
                HorizontalDivider()
            }
            listOf("公开", "非公开").forEachIndexed { i, text ->
                DropdownMenuItem(text = { Text(if (privateShelf == (i == 1)) "✓  $text" else text) }, onClick = { onPrivate(i == 1) })
            }
            TextButton(onClick = { open = false }) { Text("完成") }
        }
    }
}

@Composable
internal fun ExplorerSelectionBar(
    selected: List<ExplorerTag>, busy: Boolean,
    onClear: () -> Unit, onInspect: () -> Unit, onEdit: (Boolean) -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    val one = selected.singleOrNull()
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(if (busy) "正在更新…" else "已选 ${selected.size}", modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (one != null) TextButton(onClick = onInspect, enabled = !busy) { Text("代表作品", maxLines = 1) }
            TextButton(onClick = onClear, enabled = !busy) { Text("清除", maxLines = 1) }
            Box {
                TextButton(onClick = { menu = true }, enabled = !busy) { Text("整理", maxLines = 1) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (one?.official == true) {
                        DropdownMenuItem(text = { Text("重命名分类") }, onClick = { menu = false; onEdit(true) })
                    }
                    DropdownMenuItem(text = { Text("删除所选标签", color = MaterialTheme.colorScheme.error) },
                        onClick = { menu = false; onEdit(false) })
                }
            }
        }
    }
}

@Composable
internal fun ExplorerEditDialog(tags: List<ExplorerTag>, rename: Boolean, onDismiss: () -> Unit, onConfirm: (String?) -> Unit) {
    var replacement by remember { mutableStateOf(tags.singleOrNull()?.name.orEmpty()) }
    val official = tags.any { it.official }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (rename) "重命名 Pixiv 分类" else "删除 ${tags.size} 个标签？") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (official) Text("Pixiv 分类的变更会更新当前范围内使用它的作品，不会取消收藏或更改作品原始标签。")
                else Text("仅移除 Ptilo 收藏的标签和本地关联记录，不会取消收藏作品。")
                if (rename) OutlinedTextField(replacement, { replacement = it }, label = { Text("新分类名") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(enabled = !rename || replacement.isNotBlank() && replacement.trim() != tags.single().name,
                onClick = { onConfirm(replacement.trim().takeIf { rename }) }) { Text(if (rename) "重命名" else "删除") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@Composable
internal fun ExplorerRepresentativeDialog(
    tag: ExplorerTag, work: TagRepresentative?, loading: Boolean, settings: PtiloSettings,
    onDismiss: () -> Unit, onOpenWork: ((TagRepresentative) -> Unit)?, onBrowse: (() -> Unit)?
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tag.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    loading -> Text("正在查找代表作品…")
                    work == null -> Text("没有可用的代表作品")
                    else -> {
                        if (work.image.isNotBlank()) PtiloAsyncImage(work.image, settings, null,
                            Modifier.fillMaxWidth().height(172.dp), showProgress = true)
                        Text(work.origin.label, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                        Text(work.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (work.workId != null && onOpenWork != null) TextButton(onClick = { onOpenWork(work) }) { Text("打开作品") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onBrowse ?: onDismiss) { Text(if (onBrowse != null) "浏览此分类" else "完成") } },
        dismissButton = if (onBrowse == null) null else {{ TextButton(onClick = onDismiss) { Text("关闭") } }}
    )
}
