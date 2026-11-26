package org.nsh07.pomodoro.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.ln
import org.jetbrains.compose.resources.painterResource
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.folder
import tomato.shared.generated.resources.search

internal data class ExplorerTag(
    val name: String,
    val count: Int? = null,
    val isMuted: Boolean = false
) {
    val highlight: TagHighlightKind
        get() = when {
            official -> TagHighlightKind.NORMAL
            isMuted -> TagHighlightKind.BLOCKED
            else -> TagHighlightKind.FAVORITE
        }
    val official: Boolean get() = count != null
    val key: String get() = if (official) "pixiv:$name" else "local:${normalizeTagKey(name)}"
}

internal fun explorerIndexKey(name: String): String = when (val initial = name.trim().firstOrNull()?.uppercaseChar()) {
    in 'A'..'Z' -> initial.toString()
    in '0'..'9' -> "0–9"
    in '\u3040'..'\u30FF', in '\uFF66'..'\uFF9F' -> "かな"
    in '\u3400'..'\u9FFF' -> "汉字"
    in '\uAC00'..'\uD7AF' -> "한글"
    else -> "其他"
}

internal fun filterExplorerTags(tags: List<ExplorerTag>, query: String): List<ExplorerTag> =
    query.trim().trimStart('#').trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.let { terms ->
        tags.filter { tag -> terms.all { tag.name.contains(it, ignoreCase = true) } }
    }

@Composable
internal fun ExplorerNavigation(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    if (labels.isEmpty()) return
    PtiloConnectedTabGroup(
        items = labels.indices.toList(),
        selectedItem = selected.coerceIn(0, labels.lastIndex),
        label = { labels[it] },
        onSelect = onSelect,
        fillWidth = true,
        compact = true,
        wrapWhenNarrow = true,
        modifier = Modifier.fillMaxWidth()
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExplorerSearchBar(query: String, onQuery: (String) -> Unit, index: Boolean, onIndex: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            modifier = Modifier.weight(1f)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    painter = painterResource(Res.drawable.search),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                TextField(
                    value = query,
                    onValueChange = onQuery,
                    placeholder = { Text("搜索标签...", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    ),
                    modifier = Modifier.weight(1f)
                )
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQuery("") }, modifier = Modifier.size(28.dp)) {
                        Icon(painterResource(Res.drawable.clear), contentDescription = "清除", modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
        FilledTonalButton(
            onClick = { onIndex(!index) },
            shape = CircleShape,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            modifier = Modifier.heightIn(min = 42.dp)
        ) {
            Text(if (index) "标签云" else "索引", maxLines = 1, softWrap = false)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExplorerCloudPage(tags: List<ExplorerTag>, maxCount: Int, selected: Set<String>, onSelect: (ExplorerTag) -> Unit) {
    FlowRow(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)) {
        tags.forEach { tag -> key(tag.key) {
            ExplorerCloudWord(tag, maxCount, tag.key in selected) { onSelect(tag) }
        } }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ExplorerCloudWord(tag: ExplorerTag, maxCount: Int, selected: Boolean, onClick: () -> Unit) {
    val palette = MaterialTheme.colorScheme.tagStatusColors(tag.highlight)
    val shape = tagStatusShape(tag.highlight, selected)
    val outline by animateColorAsState(
        when {
            selected -> palette.content
            tag.highlight == TagHighlightKind.BLOCKED -> palette.accent
            else -> Color.Transparent
        },
        MaterialTheme.motionScheme.fastEffectsSpec(), label = "explorer_word_outline"
    )
    val weight = if (tag.count == null || maxCount <= 1) 0.0 else ln(tag.count.coerceAtLeast(1).toDouble()) / ln(maxCount.toDouble())
    Row(
        Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clip(shape).background(palette.container).border(if (selected) 2.dp else 1.dp, outline, shape)
            .explorerTagToggle(tag, selected, onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        ExplorerTagMark(tag, palette.content, 14.dp)
        Text(
            tag.name,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = (14 + 15 * weight).sp, lineHeight = (20 + 15 * weight).sp),
            color = palette.content, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
        )
        ExplorerSelectionIndicator(selected, palette.content)
    }
}

private fun Modifier.explorerTagToggle(tag: ExplorerTag, selected: Boolean, onClick: () -> Unit) =
    toggleable(selected, role = Role.Checkbox, onValueChange = { onClick() }).semantics {
        val status = if (tag.official) "Pixiv 收藏分类，${tag.count} 件收藏" else {
            val overlap = if (tag.isMuted) "，也已收藏" else ""
            tag.highlight.statusLabel + overlap
        }
        stateDescription = "$status，${if (selected) "已选中" else "未选中"}"
    }

@Composable
private fun ExplorerTagMark(tag: ExplorerTag, tint: Color, size: Dp) {
    if (tag.official) {
        Icon(painterResource(Res.drawable.folder), contentDescription = null, tint = tint, modifier = Modifier.size(size))
    } else {
        TagStatusMark(tag.highlight, tint, size)
    }
}

@Composable
private fun ExplorerSelectionIndicator(selected: Boolean, tint: Color) {
    // Keep the slot stable so toggling a tag does not push adjacent cloud words to another line.
    Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) {
        if (selected) {
            Icon(painterResource(Res.drawable.check), contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        }
    }
}

internal fun LazyListScope.explorerIndex(tags: List<ExplorerTag>, selected: Set<String>, onSelect: (ExplorerTag) -> Unit) {
    val (favorites, categories) = tags.sortedWith(compareBy({ it.name.lowercase() }, { it.key }))
        .partition { !it.official }
    if (favorites.isNotEmpty()) {
        item(key = "index:favorites") {
            Text(
                "收藏的原始标签",
                modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.titleSmall
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        items(favorites, key = { it.key }) { tag ->
            ExplorerIndexRow(tag, tag.key in selected) { onSelect(tag) }
        }
    }
    val groups = categories.groupBy { explorerIndexKey(it.name) }
    for ((letter, entries) in groups.toSortedMap()) {
        item(key = "index:$letter") {
            Text(letter, modifier = Modifier.padding(top = 20.dp, bottom = 4.dp),
                color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.headlineSmall)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        items(entries, key = { it.key }) { tag ->
            ExplorerIndexRow(tag, tag.key in selected) { onSelect(tag) }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ExplorerIndexRow(tag: ExplorerTag, selected: Boolean, onClick: () -> Unit) {
    val palette = MaterialTheme.colorScheme.tagStatusColors(tag.highlight)
    val shape = tagStatusShape(tag.highlight, selected)
    val rowFill by animateColorAsState(
        if (selected) palette.container else Color.Transparent,
        MaterialTheme.motionScheme.fastEffectsSpec(), label = "explorer_index_selection"
    )
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(MaterialTheme.shapes.extraSmall).background(rowFill)
            .explorerTagToggle(tag, selected, onClick).padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            Modifier.size(28.dp).then(if (tag.official) Modifier else Modifier.background(palette.container, shape)),
            contentAlignment = Alignment.Center
        ) { ExplorerTagMark(tag, palette.content, 16.dp) }
        Text(
            tag.name, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis,
            color = if (selected) palette.content else MaterialTheme.colorScheme.onSurface
        )
        Text(
            tag.count?.toString() ?: if (tag.isMuted) "已屏蔽" else "已收藏",
            style = MaterialTheme.typography.labelMedium, maxLines = 1,
            color = if (selected || tag.official) palette.content else palette.accent
        )
        ExplorerSelectionIndicator(selected, palette.content)
    }
}

@Composable
internal fun ExplorerIndexMenu(letters: List<String>, letter: String?, onLetter: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }, modifier = Modifier.heightIn(min = 48.dp)) { Text(letter ?: "快速索引") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("全部分组") }, onClick = { onLetter(null); open = false })
            letters.forEach { group -> DropdownMenuItem(text = { Text(group) }, onClick = { onLetter(group); open = false }) }
        }
    }
}
