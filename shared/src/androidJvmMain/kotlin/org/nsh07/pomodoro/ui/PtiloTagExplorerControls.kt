package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.check

@Composable
internal fun ExplorerScopeFilter(
    showMedia: Boolean, novel: Boolean, privateShelf: Boolean,
    onNovel: (Boolean) -> Unit, onPrivate: (Boolean) -> Unit, enabled: Boolean = true
) {
    var open by remember { mutableStateOf(false) }
    val scopeLabel = buildString {
        if (showMedia) append(if (novel) "小说 · " else "插画 · ")
        append(if (privateShelf) "非公开" else "公开")
    }
    Box {
        FilledTonalButton(
            onClick = { open = true },
            enabled = enabled,
            shape = CircleShape,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier = Modifier.heightIn(min = 42.dp)
        ) {
            Text(scopeLabel, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
        }
        DropdownMenu(
            expanded = open && enabled,
            onDismissRequest = { open = false },
            shape = RoundedCornerShape(22.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            if (showMedia) {
                listOf("插画", "小说").forEachIndexed { i, text ->
                    val isSelected = novel == (i == 1)
                    DropdownMenuItem(
                        text = { Text(text, color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) },
                        trailingIcon = if (isSelected) {{
                            Icon(painterResource(Res.drawable.check), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        }} else null,
                        onClick = { onNovel(i == 1); open = false }
                    )
                }
                HorizontalDivider()
            }
            listOf("公开", "非公开").forEachIndexed { i, text ->
                val isSelected = privateShelf == (i == 1)
                DropdownMenuItem(
                    text = { Text(text, color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) },
                    trailingIcon = if (isSelected) {{
                        Icon(painterResource(Res.drawable.check), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    }} else null,
                    onClick = { onPrivate(i == 1); open = false }
                )
            }
        }
    }
}

@Composable
internal fun ExplorerSelectionBar(
    selected: List<ExplorerTag>, busy: Boolean,
    onClear: () -> Unit, onInspect: () -> Unit, onEdit: (Boolean) -> Unit
) {
    val one = selected.singleOrNull()
    val allLocal = selected.isNotEmpty() && selected.all { !it.official }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 3.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                if (busy) "正在更新…" else "已选 ${selected.size} 项",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (one != null) {
                FilledTonalButton(
                    onClick = onInspect,
                    enabled = !busy,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) { Text("预览", maxLines = 1) }
            }
            if (one?.official == true) {
                FilledTonalButton(
                    onClick = { onEdit(true) },
                    enabled = !busy,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) { Text("重命名", maxLines = 1) }
            }
            FilledTonalButton(
                onClick = { onEdit(false) },
                enabled = !busy,
                shape = CircleShape,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(if (allLocal) "取消收藏" else "删除", maxLines = 1)
            }
            TextButton(onClick = onClear, enabled = !busy, shape = CircleShape) { Text("清除", maxLines = 1) }
        }
    }
}

@Composable
internal fun ExplorerEditDialog(tags: List<ExplorerTag>, rename: Boolean, onDismiss: () -> Unit, onConfirm: (String?) -> Unit) {
    var replacement by remember { mutableStateOf(tags.singleOrNull()?.name.orEmpty()) }
    val official = tags.any { it.official }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = {
            Text(
                when {
                    rename -> "重命名 Pixiv 分类"
                    official -> "删除 ${tags.size} 个标签？"
                    else -> "取消收藏 ${tags.size} 个标签？"
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (official) Text("Pixiv 分类的变更会更新当前范围内使用它的作品，不会取消收藏或更改作品原始标签。")
                else Text("仅移除 Ptilo 收藏的标签和本地关联记录，不会取消收藏作品。")
                if (rename) OutlinedTextField(replacement, { replacement = it }, label = { Text("新分类名") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(
                enabled = !rename || replacement.isNotBlank() && replacement.trim() != tags.single().name,
                shape = CircleShape,
                onClick = { onConfirm(replacement.trim().takeIf { rename }) }
            ) { Text(if (rename) "重命名" else if (official) "删除" else "取消收藏") }
        },
        dismissButton = { TextButton(onClick = onDismiss, shape = CircleShape) { Text("取消") } }
    )
}

@Composable
internal fun ExplorerRepresentativeDialog(
    tag: ExplorerTag, work: TagRepresentative?, loading: Boolean, settings: PtiloSettings,
    onDismiss: () -> Unit, onOpenWork: ((TagRepresentative) -> Unit)?, onBrowse: (() -> Unit)?,
    onRemove: (() -> Unit)? = null
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    tag.name,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                tag.count?.let { count ->
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                        Text(
                            "$count 件",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    loading -> Text("正在查找代表作品…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    work == null -> Text("暂时没有可用的预览作品", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else -> {
                        if (work.image.isNotBlank()) {
                            PtiloAsyncImage(
                                url = work.image,
                                settings = settings,
                                contentDescription = work.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(200.dp)
                                    .clip(RoundedCornerShape(20.dp)),
                                showProgress = true
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = when {
                                work.origin.isUserBookmarked -> MaterialTheme.colorScheme.primaryContainer
                                work.origin == TagRepresentative.Origin.SAVED_FROM -> MaterialTheme.colorScheme.secondaryContainer
                                else -> MaterialTheme.colorScheme.surfaceContainerHighest
                            }
                        ) {
                            Text(
                                text = work.origin.label,
                                color = when {
                                    work.origin.isUserBookmarked -> MaterialTheme.colorScheme.onPrimaryContainer
                                    work.origin == TagRepresentative.Origin.SAVED_FROM -> MaterialTheme.colorScheme.onSecondaryContainer
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Text(
                            work.title,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (work.workId != null && onOpenWork != null) {
                            FilledTonalButton(
                                onClick = { onOpenWork(work) },
                                shape = CircleShape
                            ) { Text("打开作品") }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onBrowse ?: onDismiss,
                shape = CircleShape
            ) { Text(if (onBrowse != null) "浏览此分类" else "完成") }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (onRemove != null) {
                    TextButton(
                        onClick = onRemove,
                        shape = CircleShape,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) { Text(if (tag.official) "删除分类" else "取消收藏") }
                }
                if (onBrowse != null) {
                    TextButton(onClick = onDismiss, shape = CircleShape) { Text("关闭") }
                }
            }
        }
    )
}
