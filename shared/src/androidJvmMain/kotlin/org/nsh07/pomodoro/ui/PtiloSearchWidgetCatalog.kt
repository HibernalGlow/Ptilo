package org.nsh07.pomodoro.ui

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import org.jetbrains.compose.resources.DrawableResource
import org.nsh07.pomodoro.ui.widgets.*
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.TrendingTagDto
import org.ptilo.core.domain.*
import tomato.shared.generated.resources.*

/**
 * 统一搜索小组件 ID 标识符定义。
 */
object SearchWidgetIds {
    const val SEARCH_BAR = "search_bar"
    const val PRESET_BAR = "search_preset_bar"
    const val HISTORY_PINNED = "search_history_pinned"
    const val TRENDING_TAGS = "search_trending_tags"
    const val LOCAL_RANKING_STRIP = "search_local_ranking_strip"
    const val RANKING_FEED = "search_ranking_feed"
}

/**
 * 搜索页默认小组件编排：
 * - 4 列（平板/桌面）：搜索条 4×1 + 预设 2×1 + 历史 2×1 + 热门趋势 4×2 + 本地榜条 4×1 + 本地热度榜 4×2
 * - 2 列（手机）：自动折行，紧密无缝拼接。
 */
val DEFAULT_SEARCH_WIDGET_PLACEMENTS: List<WidgetPlacement> = listOf(
    WidgetPlacement(id = SearchWidgetIds.SEARCH_BAR, cols = 4, rows = 1, visible = true),
    WidgetPlacement(id = SearchWidgetIds.PRESET_BAR, cols = 2, rows = 1, visible = true),
    WidgetPlacement(id = SearchWidgetIds.HISTORY_PINNED, cols = 2, rows = 1, visible = true),
    WidgetPlacement(id = SearchWidgetIds.TRENDING_TAGS, cols = 4, rows = 2, visible = true),
    WidgetPlacement(id = SearchWidgetIds.LOCAL_RANKING_STRIP, cols = 4, rows = 1, visible = true),
    WidgetPlacement(id = SearchWidgetIds.RANKING_FEED, cols = 4, rows = 2, visible = true)
)

internal val SEARCH_BAR_SPANS = listOf(
    WidgetSpan.COMPACT_1X1,
    WidgetSpan.WIDE_2X1,
    WidgetSpan.WIDE_3X1,
    WidgetSpan.BANNER_4X1,
    WidgetSpan.SQUARE_2X2
)

internal val SEARCH_FEED_SPANS = listOf(
    WidgetSpan.COMPACT_1X1,
    WidgetSpan.WIDE_2X1,
    WidgetSpan.WIDE_3X1,
    WidgetSpan.BANNER_4X1,
    WidgetSpan.SQUARE_2X2,
    WidgetSpan.EXPANDED_4X2
)

internal fun searchModeIcon(label: String): DrawableResource = when (label) {
    "小说" -> Res.drawable.mobile_text
    "画师" -> Res.drawable.pfp
    else -> Res.drawable.palette
}

/**
 * 构建搜索页各模块的小组件注册表。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun buildSearchWidgetDescriptors(
    mode: Int,
    query: String,
    searchDraft: String,
    onDraftChange: (String) -> Unit,
    searchChips: List<String>,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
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
    windowTier: PtiloWindowTier,
    // 搜索预设
    presets: List<SearchPreset>,
    activePresetId: String?,
    summaries: Map<String, PresetRankTotals>,
    presetsWithUpdates: Int,
    checkingPresets: Boolean,
    onApplyPreset: (SearchPreset) -> Unit,
    onOverwritePreset: (SearchPreset) -> Unit,
    onEditPreset: (SearchPreset) -> Unit,
    onTogglePresetAutoCheck: (String) -> Unit,
    onDeletePreset: (String) -> Unit,
    onCheckPresetsNow: () -> Unit,
    hasActiveResults: Boolean,
    // 历史与置顶
    pinnedSearches: List<String>,
    searchHistory: List<String>,
    onTogglePinQuery: (String) -> Unit,
    onRemoveHistoryItem: (String) -> Unit,
    onClearSearchHistory: () -> Unit,
    // 热门趋势
    trendingTags: List<TrendingTagDto>,
    onSearchTag: (String) -> Unit,
    // 本地榜单
    selectedRankingPreset: SearchPreset?,
    onSelectRankingPreset: (SearchPreset) -> Unit,
    accountId: Long?,
    selectedIllustId: Long?,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    onConfigureRanking: (PresetCollectionConfig, PresetCollectionConditions) -> Unit
): Map<String, PtiloWidgetDescriptor> = mapOf(
    SearchWidgetIds.SEARCH_BAR to PtiloWidgetDescriptor(
        id = SearchWidgetIds.SEARCH_BAR,
        title = "搜索与筛选",
        subtitle = "关键词、分类与筛选条件",
        defaultSpan = WidgetSpan.BANNER_4X1,
        supportedSpans = SEARCH_BAR_SPANS,
        accentRole = PtiloWidgetAccentRole.PRIMARY
    ) {
        val widgetScope = this
        PtiloWidgetCardShell(
            scope = widgetScope,
            icon = Res.drawable.query_stats,
            title = "搜索与筛选",
            subtitle = if (!widgetScope.isCompact) "关键词检索、画师/小说分类与全维度筛选" else null,
            badgeText = if (activeFilterCount > 0) "筛选 $activeFilterCount" else null,
            accentRole = PtiloWidgetAccentRole.PRIMARY,
            index = 0
        ) {
            SearchBarWidgetContent(
                widgetScope = widgetScope,
                mode = mode,
                query = query,
                searchDraft = searchDraft,
                onDraftChange = onDraftChange,
                searchChips = searchChips,
                onQueryChange = onQueryChange,
                onSearch = onSearch,
                commitSearchDraft = commitSearchDraft,
                isLoading = isLoading,
                orderedSearchModes = orderedSearchModes,
                onModeChange = onModeChange,
                activeFilterCount = activeFilterCount,
                onOpenFilter = onOpenFilter,
                onSavePresetClick = onSavePresetClick,
                settings = settings,
                effectiveFilter = effectiveFilter,
                searchOptions = searchOptions,
                isPremium = isPremium,
                autocompleteState = autocompleteState,
                windowTier = windowTier
            )
        }
    },

    SearchWidgetIds.PRESET_BAR to PtiloWidgetDescriptor(
        id = SearchWidgetIds.PRESET_BAR,
        title = "搜索预设",
        subtitle = "保存的条件组合与更新提醒",
        defaultSpan = WidgetSpan.WIDE_2X1,
        supportedSpans = SEARCH_BAR_SPANS,
        accentRole = PtiloWidgetAccentRole.SECONDARY
    ) {
        val widgetScope = this
        PtiloWidgetCardShell(
            scope = widgetScope,
            icon = Res.drawable.bookmark,
            title = "搜索预设",
            subtitle = if (!widgetScope.isCompact && presets.isNotEmpty()) "共 ${presets.size} 个预设 · ${presetsWithUpdates} 个更新" else null,
            badgeText = if (presetsWithUpdates > 0) "${presetsWithUpdates} 更新" else if (presets.isNotEmpty()) "${presets.size} 个" else null,
            accentRole = PtiloWidgetAccentRole.SECONDARY,
            index = 1
        ) {
            PresetBarWidgetContent(
                scope = widgetScope,
                presets = presets,
                activePresetId = activePresetId,
                summaries = summaries,
                presetsWithUpdates = presetsWithUpdates,
                checkingPresets = checkingPresets,
                isPremium = isPremium,
                canOverwrite = query.isNotBlank() || searchDraft.isNotBlank(),
                onApplyPreset = onApplyPreset,
                onOverwritePreset = onOverwritePreset,
                onEditPreset = onEditPreset,
                onTogglePresetAutoCheck = onTogglePresetAutoCheck,
                onDeletePreset = onDeletePreset,
                onCheckPresetsNow = onCheckPresetsNow,
                windowTier = windowTier,
                hasActiveResults = hasActiveResults
            )
        }
    },

    SearchWidgetIds.HISTORY_PINNED to PtiloWidgetDescriptor(
        id = SearchWidgetIds.HISTORY_PINNED,
        title = "搜索历史与置顶",
        subtitle = "置顶词与历史搜索记录",
        defaultSpan = WidgetSpan.WIDE_2X1,
        supportedSpans = SEARCH_BAR_SPANS,
        accentRole = PtiloWidgetAccentRole.TERTIARY
    ) {
        val widgetScope = this
        PtiloWidgetCardShell(
            scope = widgetScope,
            icon = Res.drawable.clocks,
            title = "搜索历史与置顶",
            subtitle = if (!widgetScope.isCompact) "置顶 ${pinnedSearches.size} 条 · 历史 ${searchHistory.size} 条" else null,
            badgeText = if (pinnedSearches.isNotEmpty()) "${pinnedSearches.size} 置顶" else null,
            accentRole = PtiloWidgetAccentRole.TERTIARY,
            index = 2
        ) {
            HistoryPinnedWidgetContent(
                scope = widgetScope,
                query = query,
                pinnedSearches = pinnedSearches,
                searchHistory = searchHistory,
                hasActiveResults = hasActiveResults,
                isCompact = widgetScope.isCompact,
                onSearch = onSearch,
                onTogglePinQuery = onTogglePinQuery,
                onRemoveHistoryItem = onRemoveHistoryItem,
                onClearSearchHistory = onClearSearchHistory
            )
        }
    },

    SearchWidgetIds.TRENDING_TAGS to PtiloWidgetDescriptor(
        id = SearchWidgetIds.TRENDING_TAGS,
        title = "热门标签趋势",
        subtitle = "Pixiv Trending 实时热门",
        defaultSpan = WidgetSpan.EXPANDED_4X2,
        supportedSpans = SEARCH_FEED_SPANS,
        accentRole = PtiloWidgetAccentRole.PRIMARY,
        flexibleHeight = true
    ) {
        val widgetScope = this
        PtiloWidgetCardShell(
            scope = widgetScope,
            icon = Res.drawable.palette,
            title = "热门标签趋势",
            subtitle = if (!widgetScope.isCompact) "全站实时热门标签 · 点击快速检索" else null,
            badgeText = if (trendingTags.isNotEmpty()) "${trendingTags.size} 个趋势" else null,
            accentRole = PtiloWidgetAccentRole.PRIMARY,
            index = 3
        ) {
            TrendingTagsWidgetContent(
                scope = widgetScope,
                trendingTags = trendingTags,
                settings = settings,
                onSearchTag = onSearchTag
            )
        }
    },

    SearchWidgetIds.LOCAL_RANKING_STRIP to PtiloWidgetDescriptor(
        id = SearchWidgetIds.LOCAL_RANKING_STRIP,
        title = "本地榜预设选择",
        subtitle = "切换离线热度采集预设",
        defaultSpan = WidgetSpan.BANNER_4X1,
        supportedSpans = SEARCH_BAR_SPANS,
        accentRole = PtiloWidgetAccentRole.SECONDARY
    ) {
        val widgetScope = this
        PtiloWidgetCardShell(
            scope = widgetScope,
            icon = Res.drawable.menu,
            title = "本地榜预设选择",
            subtitle = if (!widgetScope.isCompact && selectedRankingPreset != null) "当前预设：「${selectedRankingPreset.name}」" else null,
            badgeText = selectedRankingPreset?.name,
            accentRole = PtiloWidgetAccentRole.SECONDARY,
            index = 4
        ) {
            LocalRankingStripWidgetContent(
                scope = widgetScope,
                presets = presets,
                selectedPreset = selectedRankingPreset,
                summaries = summaries,
                canOverwrite = query.isNotBlank() || searchDraft.isNotBlank(),
                onSelectPreset = onSelectRankingPreset,
                onEditPreset = onEditPreset,
                onOverwritePreset = onOverwritePreset,
                windowTier = windowTier
            )
        }
    },

    SearchWidgetIds.RANKING_FEED to PtiloWidgetDescriptor(
        id = SearchWidgetIds.RANKING_FEED,
        title = "本地热度榜",
        subtitle = "预设离线采集作品与热度排行",
        defaultSpan = WidgetSpan.EXPANDED_4X2,
        supportedSpans = SEARCH_FEED_SPANS,
        accentRole = PtiloWidgetAccentRole.TERTIARY,
        flexibleHeight = true
    ) {
        val widgetScope = this
        PtiloWidgetCardShell(
            scope = widgetScope,
            icon = Res.drawable.view_day,
            title = "本地热度榜",
            subtitle = if (!widgetScope.isCompact && selectedRankingPreset != null) "预设「${selectedRankingPreset.name}」作品列表" else null,
            badgeText = if (selectedRankingPreset != null) "榜单就绪" else null,
            accentRole = PtiloWidgetAccentRole.TERTIARY,
            index = 5
        ) {
            RankingFeedWidgetContent(
                scope = widgetScope,
                selectedPreset = selectedRankingPreset,
                accountId = accountId,
                settings = settings,
                windowTier = windowTier,
                selectedIllustId = selectedIllustId,
                onSelectIllust = onSelectIllust,
                onQuickDownload = onQuickDownload,
                onConfigure = onConfigureRanking
            )
        }
    }
)
