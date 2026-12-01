package org.nsh07.pomodoro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.novelfeed.NOVEL_SEARCH_MODE
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults
import org.nsh07.pomodoro.ui.widgets.PtiloWidgetScope
import org.nsh07.pomodoro.ui.widgets.WidgetSelectablePill
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.TrendingTagDto
import org.ptilo.core.domain.*
import tomato.shared.generated.resources.*

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun ColumnScope.SearchBarWidgetContent(
    widgetScope: PtiloWidgetScope,
    mode: Int,
    query: String,
    searchDraft: String,
    onDraftChange: (String) -> Unit,
    searchChips: List<String>,
    onQueryChange: (String) -> Unit,
    searchType: PtiloSearchType = PtiloSearchType.SMART,
    onSearchTypeChange: (PtiloSearchType) -> Unit = {},
    smartSuggestions: List<SearchSmartSuggestion> = emptyList(),
    onSelectSuggestion: (SearchSmartSuggestion) -> Unit = {},
    onDispatchSearch: (PtiloSearchType, String) -> Unit,
    commitSearchDraft: () -> String,
    isLoading: Boolean,
    orderedSearchModes: List<Pair<Int, String>>,
    onModeChange: (Int) -> Unit,
    activeFilterCount: Int,
    onOpenFilter: () -> Unit,
    onSavePresetClick: () -> Unit,
    settings: PtiloSettings,
    effectiveFilter: ShaftSearchFilterV3,
    searchOptions: ShaftSearchOptionsResponse?,
    isPremium: Boolean,
    autocompleteState: PtiloSearchAutocompleteState?,
    windowTier: PtiloWindowTier
) {
    val isPhone = windowTier == PtiloWindowTier.PHONE

    if (widgetScope.isCompact) {
        Spacer(Modifier.weight(1f))
        Text(
            text = if (query.isNotBlank()) query else "开始搜索",
            style = typography.titleSmall,
            color = colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = when (mode) {
                NOVEL_SEARCH_MODE -> "小说搜索"
                1 -> "画师搜索"
                else -> "插画搜索"
            },
            style = typography.labelSmall,
            color = colorScheme.onSurfaceVariant
        )
        return
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PtiloSearchBar(
            query = query,
            searchDraft = searchDraft,
            searchChips = searchChips,
            searchType = searchType,
            mode = mode,
            isCompact = isPhone,
            isLoading = isLoading,
            autocompleteState = autocompleteState,
            onSearchTypeChange = onSearchTypeChange,
            onDraftChange = onDraftChange,
            onChipsChange = { chips -> onQueryChange(chips.joinToString(" ")) },
            onClear = {
                onDraftChange("")
                onQueryChange("")
                autocompleteState?.clear()
            },
            onSavePreset = if (mode == 0 && (searchType == PtiloSearchType.KEYWORD || searchType == PtiloSearchType.SMART) && (query.isNotBlank() || searchDraft.isNotBlank())) {
                {
                    commitSearchDraft()
                    onSavePresetClick()
                }
            } else null,
            onSearch = { activeType, nextQuery ->
                val effectiveInput = nextQuery.ifBlank {
                    if (activeType == PtiloSearchType.KEYWORD || activeType == PtiloSearchType.SMART) {
                        commitSearchDraft()
                    } else {
                        searchDraft.ifBlank { query }
                    }
                }
                autocompleteState?.clear()
                onDispatchSearch(activeType, effectiveInput)
            },
            showTypeSwitcher = true,
            modifier = Modifier.fillMaxWidth()
        )

        PtiloSearchSmartSuggestionsBar(
            suggestions = smartSuggestions,
            onSelectSuggestion = onSelectSuggestion
        )

        // 只有分到 2 行及以上高度才追加分类 Tab 与筛选按钮；
        // 单行（含 4×1 横幅）只保留搜索条，避免内容被卡片高度裁切。
        if (widgetScope.effectiveSpan.rows >= 2) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PtiloAdaptiveSegmentedTabs(
                    tabs = orderedSearchModes.map { (targetMode, label) ->
                        PtiloSegmentedTab(
                            label = label,
                            icon = searchModeIcon(label),
                            selected = mode == targetMode,
                            onClick = {
                                autocompleteState?.clear()
                                onModeChange(targetMode)
                            }
                        )
                    },
                    compact = true,
                    modifier = Modifier.weight(1f),
                    fillWidth = true
                )
                if (mode == 0) {
                    FilledTonalButton(
                        onClick = onOpenFilter,
                        shape = CircleShape,
                        colors = if (activeFilterCount > 0) {
                            ButtonDefaults.filledTonalButtonColors(
                                containerColor = colorScheme.primaryContainer,
                                contentColor = colorScheme.onPrimaryContainer
                            )
                        } else {
                            ButtonDefaults.filledTonalButtonColors(
                                containerColor = colorScheme.surfaceContainerHigh,
                                contentColor = colorScheme.onSurfaceVariant
                            )
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Icon(painterResource(Res.drawable.menu), contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (activeFilterCount > 0) "筛选 ($activeFilterCount)" else "筛选",
                            style = typography.labelMedium,
                            maxLines = 1
                        )
                    }
                }
            }
            if (mode == 0 && activeFilterCount > 0) {
                ActiveFilterChips(effectiveFilter, searchOptions, isPremium) { onOpenFilter() }
            }
        }
    }
}

@Composable
internal fun ColumnScope.PresetBarWidgetContent(
    scope: PtiloWidgetScope,
    presets: List<SearchPreset>,
    activePresetId: String?,
    summaries: Map<String, PresetRankTotals>,
    presetsWithUpdates: Int,
    checkingPresets: Boolean,
    isPremium: Boolean,
    canOverwrite: Boolean,
    onApplyPreset: (SearchPreset) -> Unit,
    onOverwritePreset: (SearchPreset) -> Unit,
    onEditPreset: (SearchPreset) -> Unit,
    onTogglePresetAutoCheck: (String) -> Unit,
    onDeletePreset: (String) -> Unit,
    onCheckPresetsNow: () -> Unit,
    windowTier: PtiloWindowTier,
    hasActiveResults: Boolean
) {
    if (scope.isCompact) {
        Spacer(Modifier.weight(1f))
        Text("${presets.size}", style = typography.headlineSmallEmphasized, color = colorScheme.secondary)
        Text(
            text = if (presetsWithUpdates > 0) "${presetsWithUpdates} 个更新" else "预设数量",
            style = typography.labelSmall,
            color = colorScheme.onSurfaceVariant
        )
        return
    }

    if (presets.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = "暂无搜索预设。在上方输入关键词后点击「存预设」即可保存条件并追踪更新。",
                style = typography.bodySmall,
                color = colorScheme.onSurfaceVariant
            )
        }
    } else {
        SearchPresetBar(
            presets = presets,
            activePresetId = activePresetId,
            summaries = summaries,
            presetsWithUpdates = presetsWithUpdates,
            checkingPresets = checkingPresets,
            isPremium = isPremium,
            canOverwriteWithCurrent = canOverwrite,
            onApplyPreset = onApplyPreset,
            onOverwritePreset = onOverwritePreset,
            onEditPreset = onEditPreset,
            onTogglePresetAutoCheck = onTogglePresetAutoCheck,
            onDeletePreset = onDeletePreset,
            onCheckPresetsNow = onCheckPresetsNow,
            windowTier = windowTier,
            hasActiveResults = false,
            showHeader = false
        )
    }
}

@Composable
internal fun ColumnScope.HistoryPinnedWidgetContent(
    scope: PtiloWidgetScope,
    query: String,
    pinnedSearches: List<String>,
    searchHistory: List<String>,
    hasActiveResults: Boolean,
    isCompact: Boolean,
    onSearch: (String) -> Unit,
    onTogglePinQuery: (String) -> Unit,
    onRemoveHistoryItem: (String) -> Unit,
    onClearSearchHistory: () -> Unit,
    scopedEntries: List<SearchHistoryEntry>? = null,
    activeSourceId: String = org.ptilo.core.contracts.SourceIds.PIXIV,
    onTogglePinEntry: ((SearchHistoryEntry) -> Unit)? = null,
    onRemoveHistoryEntry: ((SearchHistoryEntry) -> Unit)? = null,
    onOpenVisibilitySettings: (() -> Unit)? = null,
    visibilityOverrideCount: Int = 0
) {
    if (scope.isCompact) {
        Spacer(Modifier.weight(1f))
        val count = scopedEntries?.size ?: (pinnedSearches.size + searchHistory.size)
        val firstTerm = scopedEntries?.firstOrNull()?.term ?: pinnedSearches.firstOrNull() ?: searchHistory.firstOrNull() ?: "暂无记录"
        Text("$count", style = typography.headlineSmallEmphasized, color = colorScheme.tertiary)
        Text(
            text = firstTerm,
            style = typography.labelSmall,
            color = colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        return
    }

    PtiloExpressiveSearchHistoryDock(
        query = query,
        pinnedSearches = pinnedSearches,
        searchHistory = searchHistory,
        hasActiveResults = false,
        isCompact = isCompact,
        onSearch = onSearch,
        onTogglePinQuery = onTogglePinQuery,
        onRemoveHistoryItem = onRemoveHistoryItem,
        onClearSearchHistory = onClearSearchHistory,
        showHeader = false,
        scopedEntries = scopedEntries,
        activeSourceId = activeSourceId,
        onTogglePinEntry = onTogglePinEntry,
        onRemoveHistoryEntry = onRemoveHistoryEntry,
        onOpenVisibilitySettings = onOpenVisibilitySettings,
        visibilityOverrideCount = visibilityOverrideCount
    )
}

@Composable
internal fun ColumnScope.TrendingTagsWidgetContent(
    scope: PtiloWidgetScope,
    trendingTags: List<TrendingTagDto>,
    settings: PtiloSettings,
    onSearchTag: (String) -> Unit
) {
    if (trendingTags.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text("暂无热门标签数据", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
        }
        return
    }

    when {
        scope.isCompact -> {
            Spacer(Modifier.weight(1f))
            val first = trendingTags.firstOrNull()
            Text("#${first?.tag ?: "趋势"}", style = typography.titleSmall, color = colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(first?.translatedName ?: "热门标签", style = typography.labelSmall, color = colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        scope.isWide && scope.effectiveSpan.rows == 1 -> {
            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(trendingTags.take(12), key = { it.tag }) { tag ->
                    WidgetSelectablePill(
                        text = "#${tag.tag}",
                        selected = false,
                        onClick = { if (!scope.isEditing) onSearchTag(tag.tag) }
                    )
                }
            }
        }
        else -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 200.dp, max = 460.dp)
            ) {
                PtiloSafeLazyVerticalStaggeredGrid(
                    minCellWidth = if (scope.isCompact) 130.dp else 145.dp,
                    contentPadding = PaddingValues(vertical = 6.dp),
                    horizontalSpacing = 8.dp,
                    verticalItemSpacing = 8.dp,
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(trendingTags.take(18), key = { it.tag }) { tag ->
                        Surface(
                            shape = TomatoShapeDefaults.cardShape,
                            color = colorScheme.surfaceBright,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1.15f)
                                .clip(TomatoShapeDefaults.cardShape)
                                .clickable { if (!scope.isEditing) onSearchTag(tag.tag) }
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                PtiloAsyncImage(
                                    url = tag.previewUrl,
                                    settings = settings,
                                    contentDescription = tag.tag,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .align(Alignment.BottomStart)
                                        .background(Color.Black.copy(alpha = 0.58f))
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Column {
                                        Text("#${tag.tag}", style = typography.labelMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        tag.translatedName?.let { tr ->
                                            Text(tr, style = typography.labelSmall, color = Color.White.copy(alpha = 0.82f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ColumnScope.LocalRankingStripWidgetContent(
    scope: PtiloWidgetScope,
    presets: List<SearchPreset>,
    selectedPreset: SearchPreset?,
    summaries: Map<String, PresetRankTotals>,
    canOverwrite: Boolean,
    onSelectPreset: (SearchPreset) -> Unit,
    onEditPreset: (SearchPreset) -> Unit,
    onOverwritePreset: (SearchPreset) -> Unit,
    windowTier: PtiloWindowTier
) {
    if (scope.isCompact) {
        Spacer(Modifier.weight(1f))
        Text(selectedPreset?.name ?: "无预设", style = typography.titleSmall, color = colorScheme.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("本地热度榜预设", style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
        return
    }

    if (presets.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = "暂无搜索预设。请先在「搜索」中保存预设，即可在此切换并生成本地热度榜。",
                style = typography.bodySmall,
                color = colorScheme.onSurfaceVariant
            )
        }
    } else if (selectedPreset != null) {
        LocalRankingPresetStrip(
            presets = presets,
            selectedPreset = selectedPreset,
            summaries = summaries,
            canOverwriteWithCurrent = canOverwrite,
            onSelectPreset = onSelectPreset,
            onEditPreset = onEditPreset,
            onOverwritePreset = onOverwritePreset,
            windowTier = windowTier
        )
    }
}

@Composable
internal fun ColumnScope.RankingFeedWidgetContent(
    scope: PtiloWidgetScope,
    selectedPreset: SearchPreset?,
    accountId: Long?,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    selectedIllustId: Long?,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    onConfigure: (PresetCollectionConfig, PresetCollectionConditions) -> Unit
) {
    if (selectedPreset == null) {
        Box(
            modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = "还没有选择搜索预设。请在上方「本地榜预设选择」中选择一个预设以查看离线采集热度排行。",
                style = typography.bodySmall,
                color = colorScheme.onSurfaceVariant
            )
        }
        return
    }

    if (scope.isCompact) {
        Spacer(Modifier.weight(1f))
        Text(selectedPreset.name, style = typography.titleSmall, color = colorScheme.tertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("离线热度采集已就绪", style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
        return
    }

    if (scope.isWide && scope.effectiveSpan.rows == 1) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(Modifier.weight(1f)) {
                Text("预设：「${selectedPreset.name}」", style = typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("拉大或展开小组件以查看完整作品列表", style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
            }
        }
        return
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 320.dp, max = 560.dp)
    ) {
        PresetRankingHost(
            preset = selectedPreset,
            accountId = accountId,
            settings = settings,
            windowTier = windowTier,
            selectedId = selectedIllustId,
            bottomPadding = 0.dp,
            conditions = settings.search.collectionConditions,
            onSelectIllust = onSelectIllust,
            onQuickDownload = onQuickDownload,
            enableProgressRestore = false,
            onConfigure = { config, conditions ->
                onConfigure(config, conditions)
            }
        )
    }
}
