package org.nsh07.pomodoro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.source.SharedSourceSelectorDropdown
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.ShaftSearchFilterV3
import org.ptilo.core.domain.ShaftSearchOptionsResponse
import org.ptilo.core.domain.source.ArtworkMediaFilter
import org.ptilo.core.domain.source.BooruSiteConfig
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.add
import tomato.shared.generated.resources.bookmark_border
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.menu

/**
 * 手机端搜索结果态的单行紧凑上下文工具条（固定 32dp 高度、横向滚动、绝不纵向换行）：
 * 将原本纵向堆叠 4~5 行的「图源切换 / 媒体类型 / 存为预设 / 已选标签 / 限定画师 / 已激活筛选 / 图源工具」
 * 统一收拢到一条可横向滑动的 Expressive 胶囊条内，保证首屏作品内容区占比始终安全。
 */
@Composable
internal fun PtiloSearchCompactContextStrip(
    showSourceControls: Boolean,
    activeSourceId: String,
    workspaceHasPixiv: Boolean,
    enabledBooruSites: List<BooruSiteConfig>,
    onSelectSource: (String) -> Unit,
    visibilityOverrideCount: Int,
    onOpenVisibilitySettings: () -> Unit,
    onOpenTagWorkspace: () -> Unit,
    onOpenSubscriptions: () -> Unit,
    onOpenLocalPools: () -> Unit,
    mediaFilter: ArtworkMediaFilter,
    onSelectMediaFilter: ((ArtworkMediaFilter) -> Unit)?,
    searchChips: List<String>,
    onRemoveSearchChip: (String) -> Unit,
    onSavePreset: (() -> Unit)?,
    showArtistScope: Boolean,
    artistFilters: List<SearchArtistFilter>,
    settings: PtiloSettings,
    onAddArtistClick: () -> Unit,
    onRemoveArtistFilter: (Long) -> Unit,
    onClearArtistFilters: () -> Unit,
    showActiveFilters: Boolean,
    effectiveFilter: ShaftSearchFilterV3,
    searchOptions: ShaftSearchOptionsResponse?,
    isPremium: Boolean,
    onSelectFilterDimension: (FilterDimension) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeDimensions = remember(showActiveFilters, effectiveFilter) {
        if (showActiveFilters) {
            FilterDimension.entries.filter { filterDimensionActive(effectiveFilter, it) }
        } else {
            emptyList()
        }
    }
    val hasAnyItem = showSourceControls ||
        onSelectMediaFilter != null ||
        onSavePreset != null ||
        searchChips.isNotEmpty() ||
        showArtistScope ||
        activeDimensions.isNotEmpty()
    if (!hasAnyItem) return

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showSourceControls) {
            SharedSourceSelectorDropdown(
                activeSourceId = activeSourceId,
                includePixiv = workspaceHasPixiv,
                includeUnified = enabledBooruSites.isNotEmpty(),
                enabledBooruSites = enabledBooruSites,
                onSelectSource = onSelectSource,
                compact = true
            )
        }

        if (onSavePreset != null) {
            Surface(
                onClick = onSavePreset,
                shape = CircleShape,
                color = colorScheme.primaryContainer,
                contentColor = colorScheme.onPrimaryContainer,
                border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.28f)),
                modifier = Modifier.height(32.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 10.dp)
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.bookmark_border),
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "存为预设",
                        style = typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1
                    )
                }
            }
        }

        searchChips.forEach { chip ->
            Surface(
                onClick = { onRemoveSearchChip(chip) },
                shape = CircleShape,
                color = colorScheme.secondaryContainer,
                contentColor = colorScheme.onSecondaryContainer,
                modifier = Modifier.height(32.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(start = 10.dp, end = 6.dp)
                ) {
                    Text(
                        text = chip,
                        style = typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 150.dp)
                    )
                    Icon(
                        painter = painterResource(Res.drawable.clear),
                        contentDescription = "移除标签 $chip",
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }

        if (onSelectMediaFilter != null) {
            CompactMediaFilterDropdown(
                selected = mediaFilter,
                onSelect = onSelectMediaFilter
            )
        }

        if (showArtistScope) {
            Surface(
                onClick = onAddArtistClick,
                shape = CircleShape,
                color = if (artistFilters.isNotEmpty()) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
                border = if (artistFilters.isNotEmpty()) BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.4f)) else null,
                modifier = Modifier.height(32.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 10.dp)
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.add),
                        contentDescription = null,
                        tint = if (artistFilters.isNotEmpty()) colorScheme.onPrimaryContainer else colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (artistFilters.isEmpty()) "限定画师" else "画师 (${artistFilters.size})",
                        style = typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = if (artistFilters.isNotEmpty()) colorScheme.onPrimaryContainer else colorScheme.onSurface,
                        maxLines = 1
                    )
                }
            }

            artistFilters.forEach { artist ->
                Surface(
                    shape = CircleShape,
                    color = colorScheme.secondaryContainer,
                    modifier = Modifier.height(32.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(start = 4.dp, end = 6.dp)
                    ) {
                        PtiloAuthorAvatar(
                            avatarUrl = artist.avatarUrl,
                            authorName = artist.name,
                            settings = settings,
                            size = 22.dp
                        )
                        Text(
                            text = artist.name.ifBlank { "UID ${artist.userId}" },
                            style = typography.labelMedium,
                            color = colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 110.dp)
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(colorScheme.onSecondaryContainer.copy(alpha = 0.14f))
                                .clickable { onRemoveArtistFilter(artist.userId) }
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.clear),
                                contentDescription = "移除限定画师 ${artist.name}",
                                tint = colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(11.dp)
                            )
                        }
                    }
                }
            }

            if (artistFilters.size >= 2) {
                TextButton(
                    onClick = onClearArtistFilters,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Text("清空画师", style = typography.labelSmall)
                }
            }
        }

        activeDimensions.forEach { dimension ->
            Surface(
                onClick = { onSelectFilterDimension(dimension) },
                shape = CircleShape,
                color = colorScheme.tertiaryContainer,
                contentColor = colorScheme.onTertiaryContainer,
                modifier = Modifier.height(32.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 10.dp)
                ) {
                    Text(
                        text = filterDimensionSummary(effectiveFilter, dimension, searchOptions, isPremium),
                        style = typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (showSourceControls) {
            CompactSearchToolsDropdown(
                visibilityOverrideCount = visibilityOverrideCount,
                onOpenLocalPools = onOpenLocalPools,
                onOpenVisibilitySettings = onOpenVisibilitySettings,
                onOpenTagWorkspace = onOpenTagWorkspace,
                onOpenSubscriptions = onOpenSubscriptions
            )
        }
    }
}

@Composable
private fun CompactMediaFilterDropdown(
    selected: ArtworkMediaFilter,
    onSelect: (ArtworkMediaFilter) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val isFiltered = selected != ArtworkMediaFilter.ALL
    Box {
        Surface(
            onClick = { expanded = true },
            shape = CircleShape,
            color = if (isFiltered) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
            contentColor = if (isFiltered) colorScheme.onPrimaryContainer else colorScheme.onSurface,
            modifier = Modifier.height(32.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.padding(horizontal = 10.dp)
            ) {
                Text(
                    text = if (isFiltered) selected.shortLabel else "媒体",
                    style = typography.labelMedium.copy(
                        fontWeight = if (isFiltered) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    maxLines = 1
                )
                Text("▾", style = typography.labelSmall)
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            ArtworkMediaFilter.entries.forEach { option ->
                val isSelected = option == selected
                DropdownMenuItem(
                    text = {
                        Text(
                            text = if (isSelected) "✓ ${option.shortLabel}" else option.shortLabel,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    }
                )
            }
        }
    }
}

@Composable
private fun CompactSearchToolsDropdown(
    visibilityOverrideCount: Int,
    onOpenLocalPools: () -> Unit,
    onOpenVisibilitySettings: () -> Unit,
    onOpenTagWorkspace: () -> Unit,
    onOpenSubscriptions: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        FilledTonalButton(
            onClick = { expanded = true },
            shape = CircleShape,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
            modifier = Modifier.height(32.dp)
        ) {
            Text(
                text = if (visibilityOverrideCount > 0) "工具 ($visibilityOverrideCount) ▾" else "工具 ▾",
                style = typography.labelMedium,
                maxLines = 1
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("本地采集池") },
                onClick = {
                    expanded = false
                    onOpenLocalPools()
                }
            )
            DropdownMenuItem(
                text = {
                    Text(if (visibilityOverrideCount > 0) "图源显隐 ($visibilityOverrideCount)" else "图源显隐")
                },
                onClick = {
                    expanded = false
                    onOpenVisibilitySettings()
                }
            )
            DropdownMenuItem(
                text = { Text("标签工作台") },
                onClick = {
                    expanded = false
                    onOpenTagWorkspace()
                }
            )
            DropdownMenuItem(
                text = { Text("关注与订阅") },
                onClick = {
                    expanded = false
                    onOpenSubscriptions()
                }
            )
        }
    }
}

@Composable
internal fun PtiloSearchCompactModeFilterRow(
    orderedSearchModes: List<Pair<Int, String>>,
    mode: Int,
    activeFilterCount: Int,
    onSelectMode: (Int) -> Unit,
    onOpenFilter: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PtiloAdaptiveSegmentedTabs(
            tabs = orderedSearchModes.map { (targetMode, label) ->
                PtiloSegmentedTab(
                    label = label,
                    icon = searchModeIcon(label),
                    selected = mode == targetMode,
                    onClick = { onSelectMode(targetMode) }
                )
            },
            modifier = Modifier.weight(1f),
            fillWidth = true,
            compact = true
        )
        if (mode == 0) {
            FilledTonalButton(
                onClick = onOpenFilter,
                shape = CircleShape,
                colors = if (activeFilterCount > 0) {
                    androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                        containerColor = colorScheme.primaryContainer,
                        contentColor = colorScheme.onPrimaryContainer
                    )
                } else {
                    androidx.compose.material3.ButtonDefaults.filledTonalButtonColors()
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier.height(34.dp)
            ) {
                Icon(
                    painterResource(Res.drawable.menu),
                    contentDescription = null,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = if (activeFilterCount > 0) "筛选 ($activeFilterCount)" else "筛选",
                    style = typography.labelMedium,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
internal fun PtiloSearchDesktopResultsToolbar(
    query: String,
    searchDraft: String,
    mode: Int,
    orderedSearchModes: List<Pair<Int, String>>,
    activeFilterCount: Int,
    settings: PtiloSettings,
    onSelectMode: (Int) -> Unit,
    onOpenFilter: () -> Unit,
    searchBar: @Composable () -> Unit
) {
    PtiloAdaptiveSearchToolbar(
        query = query,
        showSavePresetButton = mode == 0 && (query.isNotBlank() || searchDraft.isNotBlank()),
        tabs = {
            PtiloAdaptiveSegmentedTabs(
                tabs = orderedSearchModes.map { (targetMode, label) ->
                    PtiloSegmentedTab(
                        label = label,
                        icon = searchModeIcon(label),
                        selected = mode == targetMode,
                        onClick = { onSelectMode(targetMode) }
                    )
                }
            )
        },
        searchBar = searchBar,
        actions = {
            if (mode == 0) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PtiloFeedLayoutSwitch(FeedLayoutDestination.SEARCH, settings)
                    FilledTonalButton(
                        onClick = onOpenFilter,
                        shape = CircleShape,
                        colors = if (activeFilterCount > 0) {
                            androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                                containerColor = colorScheme.primaryContainer,
                                contentColor = colorScheme.onPrimaryContainer
                            )
                        } else {
                            androidx.compose.material3.ButtonDefaults.filledTonalButtonColors()
                        },
                        modifier = Modifier.height(42.dp)
                    ) {
                        Icon(
                            painterResource(Res.drawable.menu),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (activeFilterCount > 0) "全部筛选 ($activeFilterCount)" else "全部筛选")
                    }
                }
            }
        }
    )
}

