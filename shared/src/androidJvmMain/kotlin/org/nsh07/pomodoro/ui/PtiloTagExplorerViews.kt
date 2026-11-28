package org.nsh07.pomodoro.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.delete
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.folder
import tomato.shared.generated.resources.list_view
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
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.weight(1f).height(42.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    painter = painterResource(Res.drawable.search),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            text = "搜索收藏标签...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQuery,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQuery("") }, modifier = Modifier.size(26.dp)) {
                        Icon(painterResource(Res.drawable.clear), contentDescription = "清除", modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
        FilledTonalButton(
            onClick = { onIndex(!index) },
            shape = CircleShape,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            modifier = Modifier.height(42.dp)
        ) {
            Icon(
                painter = painterResource(Res.drawable.list_view),
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(if (index) "画廊" else "索引", maxLines = 1, softWrap = false)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExplorerSectionHeader(title: String, count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 12.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMediumEmphasized,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
internal fun ExplorerCloudPage(
    tags: List<ExplorerTag>,
    maxCount: Int,
    selected: Set<String>,
    onSelect: (ExplorerTag) -> Unit,
    previews: Map<String, TagRepresentative?> = emptyMap(),
    loadingPreviews: Set<String> = emptySet(),
    settings: PtiloSettings = PtiloSettings(),
    onRequestPreview: (ExplorerTag) -> Unit = {},
    onInspectTag: ((ExplorerTag) -> Unit)? = null,
    onRemoveTag: ((ExplorerTag) -> Unit)? = null
) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        val columns = when {
            maxWidth >= 760.dp -> 4
            maxWidth >= 500.dp -> 3
            else -> 2
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            tags.chunked(columns).forEach { rowTags ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowTags.forEach { tag ->
                        key(tag.key) {
                            ExplorerTagPreviewCard(
                                tag = tag,
                                selected = tag.key in selected,
                                representative = previews[tag.key],
                                loading = tag.key in loadingPreviews,
                                settings = settings,
                                onRequestPreview = { onRequestPreview(tag) },
                                onClick = { onSelect(tag) },
                                onInspect = onInspectTag?.let { inspect -> { inspect(tag) } },
                                onRemove = onRemoveTag?.let { remove -> { remove(tag) } },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    repeat(columns - rowTags.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ExplorerTagPreviewCard(
    tag: ExplorerTag,
    selected: Boolean,
    representative: TagRepresentative?,
    loading: Boolean,
    settings: PtiloSettings,
    onRequestPreview: () -> Unit,
    onClick: () -> Unit,
    onInspect: (() -> Unit)?,
    onRemove: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(tag.key) { onRequestPreview() }

    val palette = MaterialTheme.colorScheme.tagStatusColors(tag.highlight)
    val corner by animateDpAsState(
        targetValue = if (selected) 16.dp else 24.dp,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "explorer_card_corner"
    )
    val shape = RoundedCornerShape(corner.coerceAtLeast(8.dp))
    val containerColor by animateColorAsState(
        targetValue = if (selected) palette.container else MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "explorer_card_container"
    )
    val showBorder = selected || tag.highlight == TagHighlightKind.BLOCKED
    val outline by animateColorAsState(
        targetValue = when {
            selected -> MaterialTheme.colorScheme.primary
            tag.highlight == TagHighlightKind.BLOCKED -> palette.accent
            else -> Color.Transparent
        },
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "explorer_card_outline"
    )

    Column(
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clip(shape)
            .background(containerColor)
            .then(if (showBorder) Modifier.border(if (selected) 2.dp else 1.dp, outline, shape) else Modifier)
            .explorerTagToggle(tag, selected, onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(104.dp)
                .background(palette.container.copy(alpha = 0.55f))
        ) {
            val imageUrl = representative?.image.orEmpty()
            if (imageUrl.isNotBlank()) {
                PtiloAsyncImage(
                    url = imageUrl,
                    settings = settings,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.16f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.34f)
                                )
                            )
                        )
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f),
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            ExplorerTagMark(tag, palette.content.copy(alpha = 0.85f), 20.dp)
                        }
                    }
                }
            }

            // Top-start origin pill: clearly distinguishes user's own bookmarks from popular fallback.
            if (representative != null) {
                val badgeBg = when {
                    representative.origin.isUserBookmarked -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
                    representative.origin == TagRepresentative.Origin.SAVED_FROM -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.92f)
                    else -> MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.88f)
                }
                val badgeFg = when {
                    representative.origin.isUserBookmarked -> MaterialTheme.colorScheme.onPrimaryContainer
                    representative.origin == TagRepresentative.Origin.SAVED_FROM -> MaterialTheme.colorScheme.onSecondaryContainer
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Surface(
                    shape = CircleShape,
                    color = badgeBg,
                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
                ) {
                    Text(
                        text = representative.origin.badgeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = badgeFg,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            // Top-end fixed 28dp slot: shows selection check when selected, or 1-tap unfavorite/delete when unselected.
            Box(
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(28.dp),
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(Res.drawable.check),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                } else if (onRemove != null) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .clickable(onClick = onRemove)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(if (tag.official) Res.drawable.delete else Res.drawable.favorite),
                                contentDescription = if (tag.official) "删除分类 ${tag.name}" else "取消收藏 ${tag.name}",
                                tint = if (tag.official) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Bottom-end 1-tap preview trigger.
            if (onInspect != null && !selected) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onInspect)
                ) {
                    Text(
                        text = "预览",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                ExplorerTagMark(tag, if (selected) palette.content else MaterialTheme.colorScheme.primary, 14.dp)
                Text(
                    text = tag.name,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (selected) palette.content else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                tag.count?.let { count ->
                    Surface(
                        shape = CircleShape,
                        color = if (selected) palette.content.copy(alpha = 0.14f)
                        else MaterialTheme.colorScheme.surfaceContainerHighest
                    ) {
                        Text(
                            text = count.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) palette.content else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
            }
            val caption = representative?.title?.takeIf { it.isNotBlank() } ?: when {
                loading -> "正在加载预览…"
                tag.official -> "Pixiv 收藏分类"
                tag.isMuted -> "已屏蔽 · 已收藏"
                else -> "收藏标签"
            }
            Text(
                text = caption,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) palette.content.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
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
    // Keep the slot stable so toggling a tag does not push adjacent elements to another line.
    Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) {
        if (selected) {
            Icon(painterResource(Res.drawable.check), contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        }
    }
}

internal fun LazyListScope.explorerIndex(
    tags: List<ExplorerTag>,
    selected: Set<String>,
    onSelect: (ExplorerTag) -> Unit,
    previews: Map<String, TagRepresentative?> = emptyMap(),
    loadingPreviews: Set<String> = emptySet(),
    settings: PtiloSettings = PtiloSettings(),
    onRequestPreview: (ExplorerTag) -> Unit = {},
    onInspectTag: ((ExplorerTag) -> Unit)? = null,
    onRemoveTag: ((ExplorerTag) -> Unit)? = null
) {
    val (favorites, categories) = tags.sortedWith(compareBy({ it.name.lowercase() }, { it.key }))
        .partition { !it.official }
    if (favorites.isNotEmpty()) {
        item(key = "index:favorites") {
            ExplorerSectionHeader(title = "收藏的原始标签", count = favorites.size)
        }
        itemsIndexed(favorites, key = { _, tag -> tag.key }) { idx, tag ->
            ExplorerIndexRow(
                tag = tag,
                index = idx,
                count = favorites.size,
                selected = tag.key in selected,
                representative = previews[tag.key],
                loading = tag.key in loadingPreviews,
                settings = settings,
                onRequestPreview = { onRequestPreview(tag) },
                onClick = { onSelect(tag) },
                onInspect = onInspectTag?.let { inspect -> { inspect(tag) } },
                onRemove = onRemoveTag?.let { remove -> { remove(tag) } }
            )
        }
    }
    val groups = categories.groupBy { explorerIndexKey(it.name) }
    for ((letter, entries) in groups.toSortedMap()) {
        item(key = "index:$letter") {
            ExplorerSectionHeader(title = letter, count = entries.size)
        }
        itemsIndexed(entries, key = { _, tag -> tag.key }) { idx, tag ->
            ExplorerIndexRow(
                tag = tag,
                index = idx,
                count = entries.size,
                selected = tag.key in selected,
                representative = previews[tag.key],
                loading = tag.key in loadingPreviews,
                settings = settings,
                onRequestPreview = { onRequestPreview(tag) },
                onClick = { onSelect(tag) },
                onInspect = onInspectTag?.let { inspect -> { inspect(tag) } },
                onRemove = onRemoveTag?.let { remove -> { remove(tag) } }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ExplorerIndexRow(
    tag: ExplorerTag,
    index: Int = 0,
    count: Int = 1,
    selected: Boolean,
    representative: TagRepresentative? = null,
    loading: Boolean = false,
    settings: PtiloSettings = PtiloSettings(),
    onRequestPreview: () -> Unit = {},
    onClick: () -> Unit,
    onInspect: (() -> Unit)? = null,
    onRemove: (() -> Unit)? = null
) {
    LaunchedEffect(tag.key) { onRequestPreview() }

    val palette = MaterialTheme.colorScheme.tagStatusColors(tag.highlight)
    val itemShape = segmentedListItemShapes(index, count).shape
    val thumbShape = RoundedCornerShape(12.dp)
    val rowFill by animateColorAsState(
        targetValue = if (selected) palette.container else listItemColors.containerColor,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "explorer_index_selection"
    )
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clip(itemShape)
            .background(rowFill)
            .explorerTagToggle(tag, selected, onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val imageUrl = representative?.image.orEmpty()
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(thumbShape)
                .background(palette.container.copy(alpha = 0.7f))
                .then(if (onInspect != null) Modifier.clickable(onClick = onInspect) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            if (imageUrl.isNotBlank()) {
                PtiloAsyncImage(
                    url = imageUrl,
                    settings = settings,
                    contentDescription = "预览 ${tag.name}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                ExplorerTagMark(tag, palette.content, 18.dp)
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                tag.name,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (selected) palette.content else MaterialTheme.colorScheme.onSurface
            )
            val sub = when {
                representative != null -> "${representative.origin.badgeLabel} · ${representative.title.ifBlank { tag.name }}"
                loading -> "正在加载预览…"
                tag.official -> "Pixiv 收藏分类 · ${tag.count} 件"
                tag.isMuted -> "已屏蔽，也已收藏"
                else -> "收藏的原始标签"
            }
            Text(
                sub,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (selected) palette.content.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (onRemove != null && !selected) {
            IconButton(
                onClick = onRemove,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    painter = painterResource(if (tag.official) Res.drawable.delete else Res.drawable.favorite),
                    contentDescription = if (tag.official) "删除分类 ${tag.name}" else "取消收藏 ${tag.name}",
                    tint = if (tag.official) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        } else {
            Text(
                tag.count?.toString() ?: if (tag.isMuted) "已屏蔽" else "已收藏",
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                color = if (selected || tag.official) palette.content else palette.accent
            )
        }
        ExplorerSelectionIndicator(selected, palette.content)
    }
}

@Composable
internal fun ExplorerIndexMenu(letters: List<String>, letter: String?, onLetter: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }, modifier = Modifier.heightIn(min = 40.dp)) { Text(letter ?: "快速索引") }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            shape = RoundedCornerShape(22.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            DropdownMenuItem(text = { Text("全部分组") }, onClick = { onLetter(null); open = false })
            letters.forEach { group ->
                DropdownMenuItem(text = { Text(group) }, onClick = { onLetter(group); open = false })
            }
        }
    }
}
