package org.nsh07.pomodoro.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.bookmark
import tomato.shared.generated.resources.bookmark_border
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.clocks

internal data class SearchHistoryEntry(
    val term: String,
    val pinned: Boolean,
    val matchesQuery: Boolean,
    val providerId: String = org.ptilo.core.contracts.SourceIds.PIXIV,
    val providerLabel: String? = null
)

internal fun buildScopedSearchHistoryEntries(
    pinnedByProvider: Map<String, List<String>>,
    historyByProvider: Map<String, List<String>>,
    visibleProviderIds: Set<String>,
    providerLabels: Map<String, String>,
    query: String,
    maxRecent: Int = 20
): List<SearchHistoryEntry> {
    val needle = query.trim()
    val showProviderBadge = visibleProviderIds.size > 1 ||
        visibleProviderIds.any { it != org.ptilo.core.contracts.SourceIds.PIXIV }
    val pinnedEntries = mutableListOf<SearchHistoryEntry>()
    val recentEntries = mutableListOf<SearchHistoryEntry>()
    val pinnedKeys = HashSet<Pair<String, String>>()

    val orderedProviders = buildList {
        if (org.ptilo.core.contracts.SourceIds.PIXIV in visibleProviderIds) {
            add(org.ptilo.core.contracts.SourceIds.PIXIV)
        }
        visibleProviderIds.filterNot { it == org.ptilo.core.contracts.SourceIds.PIXIV }.forEach { add(it) }
    }

    orderedProviders.forEach { providerId ->
        val label = if (showProviderBadge) providerLabels[providerId] ?: providerId else null
        pinnedByProvider[providerId].orEmpty().forEach { term ->
            if (pinnedKeys.add(providerId to term)) {
                pinnedEntries += SearchHistoryEntry(
                    term = term,
                    pinned = true,
                    matchesQuery = needle.isNotEmpty() && term.contains(needle, ignoreCase = true),
                    providerId = providerId,
                    providerLabel = label
                )
            }
        }
    }

    val seenRecent = HashSet<Pair<String, String>>()
    orderedProviders.forEach { providerId ->
        val label = if (showProviderBadge) providerLabels[providerId] ?: providerId else null
        historyByProvider[providerId].orEmpty().forEach { term ->
            val key = providerId to term
            if (key !in pinnedKeys && seenRecent.add(key)) {
                recentEntries += SearchHistoryEntry(
                    term = term,
                    pinned = false,
                    matchesQuery = needle.isNotEmpty() && term.contains(needle, ignoreCase = true),
                    providerId = providerId,
                    providerLabel = label
                )
            }
        }
    }

    val sortedPinned = if (needle.isEmpty()) pinnedEntries else pinnedEntries.sortedByDescending { it.matchesQuery }
    val sortedRecent = (if (needle.isEmpty()) recentEntries else recentEntries.sortedByDescending { it.matchesQuery })
        .take(maxRecent)
    return sortedPinned + sortedRecent
}

/**
 * Builds an ordered, deduplicated list of pinned + recent search entries.
 * When [query] is non-blank, entries containing the query (case-insensitive) float to the front
 * within their group and are highlighted as live matches.
 */
internal fun buildSearchHistoryEntries(
    pinnedSearches: List<String>,
    searchHistory: List<String>,
    query: String,
    maxRecent: Int = 20
): List<SearchHistoryEntry> {
    val needle = query.trim()
    val pinnedSet = pinnedSearches.toSet()
    val pinnedEntries = pinnedSearches
        .map { term ->
            SearchHistoryEntry(
                term = term,
                pinned = true,
                matchesQuery = needle.isNotEmpty() && term.contains(needle, ignoreCase = true)
            )
        }
        .let { list ->
            if (needle.isEmpty()) list
            else list.sortedByDescending { it.matchesQuery }
        }
    val recentEntries = searchHistory
        .filterNot { it in pinnedSet }
        .take(maxRecent)
        .map { term ->
            SearchHistoryEntry(
                term = term,
                pinned = false,
                matchesQuery = needle.isNotEmpty() && term.contains(needle, ignoreCase = true)
            )
        }
        .let { list ->
            if (needle.isEmpty()) list
            else list.sortedByDescending { it.matchesQuery }
        }
    return pinnedEntries + recentEntries
}

/**
 * Material 3 Expressive search history dock:
 * - Uses differentiated shapes (12dp squircle pills for pinned queries, full capsules for recent queries)
 *   and semantic tonal containers instead of legacy flat AssistChips.
 * - Expands into a zero-scroll [FlowRow] on the empty search landing state and automatically
 *   compacts into a sleek single-row strip once search results are visible (with 1-click expand/collapse).
 * - Supports live query match highlighting, 1-tap pin/unpin, individual item removal, and clear-all.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun PtiloExpressiveSearchHistoryDock(
    query: String,
    pinnedSearches: List<String>,
    searchHistory: List<String>,
    hasActiveResults: Boolean,
    isCompact: Boolean,
    onSearch: (String) -> Unit,
    onTogglePinQuery: (String) -> Unit,
    onRemoveHistoryItem: (String) -> Unit,
    onClearSearchHistory: () -> Unit,
    modifier: Modifier = Modifier,
    showHeader: Boolean = true,
    scopedEntries: List<SearchHistoryEntry>? = null,
    activeSourceId: String = org.ptilo.core.contracts.SourceIds.PIXIV,
    onTogglePinEntry: ((SearchHistoryEntry) -> Unit)? = null,
    onRemoveHistoryEntry: ((SearchHistoryEntry) -> Unit)? = null,
    onOpenVisibilitySettings: (() -> Unit)? = null,
    visibilityOverrideCount: Int = 0
) {
    val entries = remember(scopedEntries, pinnedSearches, searchHistory, query) {
        scopedEntries ?: buildSearchHistoryEntries(pinnedSearches, searchHistory, query)
    }
    val trimmedQuery = query.trim()
    val isCurrentPinned = trimmedQuery.isNotEmpty() && entries.any {
        it.pinned && it.term == trimmedQuery && (scopedEntries == null || it.providerId == activeSourceId)
    }

    if (entries.isEmpty() && trimmedQuery.isEmpty() && hasActiveResults) return

    var userExpandedOverride by remember(hasActiveResults) { mutableStateOf<Boolean?>(null) }
    val expanded = userExpandedOverride ?: !hasActiveResults
    val compactVisibleCount = if (isCompact) 5 else 8
    val canToggleExpand = entries.size > compactVisibleCount || (hasActiveResults && entries.isNotEmpty())

    val innerContent: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (showHeader) Modifier.padding(horizontal = 12.dp, vertical = if (expanded) 10.dp else 8.dp) else Modifier),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val hasActions = trimmedQuery.isNotEmpty() || canToggleExpand || entries.any { !it.pinned } || searchHistory.isNotEmpty() || onOpenVisibilitySettings != null
            if (showHeader || hasActions) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (showHeader) Arrangement.SpaceBetween else Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (showHeader) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = colorScheme.secondaryContainer,
                                modifier = Modifier.size(26.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        painter = painterResource(Res.drawable.clocks),
                                        contentDescription = null,
                                        tint = colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                            Text(
                                text = "搜索历史",
                                style = typography.labelLarge,
                                color = colorScheme.onSurface
                            )
                            if (entries.isNotEmpty()) {
                                Surface(
                                    shape = CircleShape,
                                    color = colorScheme.surfaceContainerHighest
                                ) {
                                    Text(
                                        text = "${entries.size}",
                                        style = typography.labelSmall,
                                        color = colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (trimmedQuery.isNotEmpty()) {
                            Surface(
                                shape = CircleShape,
                                color = if (isCurrentPinned) colorScheme.primaryContainer else colorScheme.secondaryContainer,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { onTogglePinQuery(trimmedQuery) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(
                                            if (isCurrentPinned) Res.drawable.bookmark else Res.drawable.bookmark_border
                                        ),
                                        contentDescription = null,
                                        tint = if (isCurrentPinned) colorScheme.onPrimaryContainer else colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = if (isCurrentPinned) "已置顶" else "置顶当前词",
                                        style = typography.labelSmall,
                                        color = if (isCurrentPinned) colorScheme.onPrimaryContainer else colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }

                        if (canToggleExpand) {
                            FilledTonalButton(
                                onClick = { userExpandedOverride = !expanded },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier.height(28.dp)
                            ) {
                                Text(
                                    text = if (expanded) "收起" else "展开全部",
                                    style = typography.labelSmall
                                )
                            }
                        }

                        if (onOpenVisibilitySettings != null) {
                            Surface(
                                shape = CircleShape,
                                color = if (visibilityOverrideCount > 0) colorScheme.secondaryContainer else colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(onClick = onOpenVisibilitySettings)
                            ) {
                                Text(
                                    text = if (visibilityOverrideCount > 0) "显隐 ($visibilityOverrideCount)" else "显隐",
                                    style = typography.labelSmall,
                                    color = if (visibilityOverrideCount > 0) colorScheme.onSecondaryContainer else colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                        if (entries.any { !it.pinned } || (scopedEntries == null && searchHistory.isNotEmpty())) {
                            Surface(
                                shape = CircleShape,
                                color = colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(onClick = onClearSearchHistory)
                            ) {
                                Text(
                                    text = "清空",
                                    style = typography.labelSmall,
                                    color = colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (entries.isEmpty()) {
                Text(
                    text = "暂无历史记录，搜索过的标签或关键词会自动保存在这里。",
                    style = typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )
            } else if (expanded) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    entries.forEach { entry ->
                        ExpressiveHistoryPill(
                            entry = entry,
                            onSearch = { onSearch(entry.term) },
                            onTogglePin = { onTogglePinEntry?.invoke(entry) ?: onTogglePinQuery(entry.term) },
                            onRemove = { onRemoveHistoryEntry?.invoke(entry) ?: onRemoveHistoryItem(entry.term) }
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    entries.take(compactVisibleCount).forEach { entry ->
                        ExpressiveHistoryPill(
                            entry = entry,
                            onSearch = { onSearch(entry.term) },
                            onTogglePin = { onTogglePinEntry?.invoke(entry) ?: onTogglePinQuery(entry.term) },
                            onRemove = { onRemoveHistoryEntry?.invoke(entry) ?: onRemoveHistoryItem(entry.term) }
                        )
                    }
                    if (entries.size > compactVisibleCount) {
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.surfaceContainerHighest,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { userExpandedOverride = true }
                        ) {
                            Text(
                                text = "+${entries.size - compactVisibleCount}",
                                style = typography.labelSmall,
                                color = colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
    if (showHeader) {
        Surface(
            shape = shapes.large,
            color = colorScheme.surfaceContainerLow,
            tonalElevation = 1.dp,
            modifier = modifier
                .fillMaxWidth()
                .animateContentSize(animationSpec = motionScheme.defaultSpatialSpec())
        ) {
            innerContent()
        }
    } else {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .animateContentSize(animationSpec = motionScheme.defaultSpatialSpec())
        ) {
            innerContent()
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ExpressiveHistoryPill(
    entry: SearchHistoryEntry,
    onSearch: () -> Unit,
    onTogglePin: () -> Unit,
    onRemove: () -> Unit
) {
    // MD3E shape differentiation: squircle for pinned favorites, full capsule for recent queries
    val pillShape = if (entry.pinned) RoundedCornerShape(12.dp) else CircleShape
    val containerColor by animateColorAsState(
        targetValue = when {
            entry.pinned && entry.matchesQuery -> colorScheme.primary
            entry.pinned -> colorScheme.primaryContainer
            entry.matchesQuery -> colorScheme.tertiaryContainer
            else -> colorScheme.surfaceContainerHigh
        },
        animationSpec = motionScheme.fastEffectsSpec()
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            entry.pinned && entry.matchesQuery -> colorScheme.onPrimary
            entry.pinned -> colorScheme.onPrimaryContainer
            entry.matchesQuery -> colorScheme.onTertiaryContainer
            else -> colorScheme.onSurface
        },
        animationSpec = motionScheme.fastEffectsSpec()
    )
    val secondaryIconTint = contentColor.copy(alpha = 0.72f)

    Surface(
        shape = pillShape,
        color = containerColor,
        modifier = Modifier
            .clip(pillShape)
            .clickable(onClick = onSearch)
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (entry.pinned) {
                Icon(
                    painter = painterResource(Res.drawable.bookmark),
                    contentDescription = "已置顶",
                    tint = contentColor,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = entry.term,
                style = typography.labelMedium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            entry.providerLabel?.let { sourceTag ->
                Surface(
                    shape = CircleShape,
                    color = contentColor.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = sourceTag,
                        style = typography.labelSmall,
                        color = contentColor.copy(alpha = 0.86f),
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
            Spacer(Modifier.width(1.dp))
            Icon(
                painter = painterResource(
                    if (entry.pinned) Res.drawable.clear else Res.drawable.bookmark_border
                ),
                contentDescription = if (entry.pinned) "取消置顶" else "置顶",
                tint = secondaryIconTint,
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onTogglePin)
                    .padding(1.dp)
            )
            if (!entry.pinned) {
                Icon(
                    painter = painterResource(Res.drawable.clear),
                    contentDescription = "删除历史",
                    tint = secondaryIconTint,
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onRemove)
                        .padding(1.dp)
                )
            }
        }
    }
}
