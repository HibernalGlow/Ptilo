package org.nsh07.pomodoro.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.ln

internal data class ExplorerTag(val name: String, val count: Int? = null) {
    val official: Boolean get() = count != null
    val key: String get() = if (official) "pixiv:$name" else "local:${normalizeTagKey(name)}"
    val kind: String get() = if (official) "Pixiv 分类" else "作品原始标签"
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
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        labels.forEachIndexed { index, label ->
            val active = selected == index
            Column(
                Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).selectable(active, role = Role.Tab) { onSelect(index) }
                    .padding(horizontal = 8.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Text(label, style = MaterialTheme.typography.titleSmall,
                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                Spacer(Modifier.height(4.dp))
                if (active) HorizontalDivider(Modifier.width(22.dp), thickness = 2.dp, color = MaterialTheme.colorScheme.primary)
                else Spacer(Modifier.height(2.dp))
            }
        }
    }
}

@Composable
internal fun ExplorerSearchBar(query: String, onQuery: (String) -> Unit, index: Boolean, onIndex: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            query, onQuery,
            modifier = Modifier.weight(1f),
            label = { Text("搜索标签", maxLines = 1) },
            singleLine = true,
            trailingIcon = if (query.isNotEmpty()) {{ TextButton(onClick = { onQuery("") }) { Text("清除") } }} else null
        )
        TextButton(onClick = { onIndex(!index) }, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(if (index) "标签云" else "索引", maxLines = 1)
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
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val corner by animateDpAsState(if (selected) 5.dp else if (tag.official) 16.dp else 7.dp, motion.fastSpatialSpec())
    val fill by animateColorAsState(
        if (selected) colors.primaryContainer else if (tag.official) colors.surfaceContainerLow else colors.tertiaryContainer,
        motion.fastEffectsSpec()
    )
    val ink = if (selected) colors.onPrimaryContainer else if (tag.official) colors.onSurface else colors.onTertiaryContainer
    val weight = if (tag.count == null || maxCount <= 1) 0.0 else ln(tag.count.coerceAtLeast(1).toDouble()) / ln(maxCount.toDouble())
    Row(
        Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).clip(RoundedCornerShape(corner)).background(fill)
            .selectable(selected, role = Role.Checkbox, onClick = onClick)
            .semantics { stateDescription = tag.count?.let { "${tag.kind}，$it 件收藏" } ?: tag.kind }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        if (selected || !tag.official) Text(if (selected) "✓" else "#", color = ink, style = MaterialTheme.typography.labelMedium)
        Text(tag.name, style = MaterialTheme.typography.titleMedium.copy(fontSize = (14 + 15 * weight).sp,
            lineHeight = (20 + 15 * weight).sp), color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

internal fun LazyListScope.explorerIndex(tags: List<ExplorerTag>, selected: Set<String>, onSelect: (ExplorerTag) -> Unit) {
    val groups = tags.sortedWith(compareBy({ it.name.lowercase() }, { it.key })).groupBy { explorerIndexKey(it.name) }
    for ((letter, entries) in groups.toSortedMap()) {
        item(key = "index:$letter") {
            Text(letter, modifier = Modifier.padding(top = 20.dp, bottom = 4.dp),
                color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.headlineSmall)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        items(entries, key = { it.key }) { tag ->
            val checked = tag.key in selected
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .selectable(checked, role = Role.Checkbox) { onSelect(tag) }
                    .then(if (checked) Modifier.background(MaterialTheme.colorScheme.primaryContainer) else Modifier)
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(if (checked) "✓" else if (tag.official) "·" else "#", color = MaterialTheme.colorScheme.primary)
                Text(tag.name, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(tag.count?.toString() ?: "原始标签", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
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
