package org.nsh07.pomodoro.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.workspace.PtiloKeepAliveTabSlot
import org.nsh07.pomodoro.ui.workspace.PtiloSpecialPanelBubbleActions
import org.koin.compose.koinInject
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.domain.FeedProgressRepository
import org.ptilo.core.domain.FeedProgressStreamKey
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.TrendingTagDto
import org.ptilo.core.contracts.UserSummaryDto
import org.nsh07.pomodoro.ui.novelfeed.*
import org.ptilo.core.domain.AiFilterMode
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.R18FilterMode
import org.ptilo.core.domain.SearchPreset
import org.ptilo.core.domain.SearchSizeFilter
import org.ptilo.core.domain.SearchSortType
import org.ptilo.core.domain.SearchTargetType
import org.ptilo.core.domain.keywordBucketFrom
import org.ptilo.core.domain.ShaftSearchFilterV3
import org.ptilo.core.domain.ShaftSearchOptionsResponse
import org.ptilo.core.domain.ShaftSortType
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.menu
import tomato.shared.generated.resources.mobile_text
import tomato.shared.generated.resources.palette
import tomato.shared.generated.resources.pfp
import tomato.shared.generated.resources.query_stats
import tomato.shared.generated.resources.refresh

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class
)
@Composable
internal fun SearchPage(
    mode: Int,
    novelSearch: NovelFeedSource.Search? = null,
    query: String,
    sort: SearchSortType,
    searchTarget: SearchTargetType = SearchTargetType.PARTIAL_MATCH_FOR_TAGS,
    ai: AiFilterMode = AiFilterMode.DO_NOT_FILTER,
    r18: R18FilterMode = R18FilterMode.ALL,
    sizeFilter: SearchSizeFilter = SearchSizeFilter.ALL,
    minBookmarks: Int = 0,
    startDate: String? = null,
    endDate: String? = null,
    items: List<IllustSummaryDto>,
    userItems: List<UserSummaryDto>,
    trendingTags: List<TrendingTagDto>,
    hasMore: Boolean,
    selectedId: Long?,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    isLoading: Boolean,
    checkingPresets: Boolean,
    error: String?,
    bottomPadding: Dp,
    onPopOutToBubble: (() -> Unit)? = null,
    onMinimizeBubble: (() -> Unit)? = null,
    onCloseBubble: (() -> Unit)? = null,
    onModeChange: (Int) -> Unit,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    onTogglePinQuery: (String) -> Unit,
    onClearSearchHistory: () -> Unit,
    onRemoveSearchHistoryItem: (String) -> Unit = {},
    onLoadMore: () -> Unit,
    onSortChange: (SearchSortType) -> Unit,
    onSearchTargetChange: (SearchTargetType) -> Unit = {},
    onAiChange: (AiFilterMode) -> Unit = {},
    onR18Change: (R18FilterMode) -> Unit = {},
    onSizeFilterChange: (SearchSizeFilter) -> Unit = {},
    onMinBookmarksChange: (Int) -> Unit = {},
    onDateRangeChange: (startDate: String?, endDate: String?, label: String?) -> Unit = { _, _, _ -> },
    onSavePreset: (name: String, autoCheck: Boolean) -> Unit,
    onApplyPreset: (SearchPreset) -> Unit,
    onDeletePreset: (String) -> Unit,
    onTogglePresetAutoCheck: (String) -> Unit,
    onCheckPresetsNow: () -> Unit,
    onOpenLogin: () -> Unit,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onOpenArtist: (UserSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    filterV3: ShaftSearchFilterV3? = null,
    searchOptions: ShaftSearchOptionsResponse? = null,
    isPremium: Boolean = false,
    onFilterV3Change: ((ShaftSearchFilterV3) -> Unit)? = null,
    presetCollection: PresetSearchBinding? = null,
    onOverwritePresetWithCurrent: (SearchPreset) -> Unit = {},
    onUpdatePreset: (presetId: String, name: String, query: String, filter: ShaftSearchFilterV3, autoCheck: Boolean) -> Unit = { _, _, _, _, _ -> },
    pixivUseCases: PixivUseCases? = null
) {
    val isCompact = windowTier == PtiloWindowTier.PHONE
    val horizontalPad = when (windowTier) {
        PtiloWindowTier.PHONE -> 12.dp
        PtiloWindowTier.TABLET -> 18.dp
        PtiloWindowTier.DESKTOP -> 24.dp
    }
    val gridMinDp = when (windowTier) {
        PtiloWindowTier.PHONE -> settings.cardMinWidthDp.coerceIn(135, 165).dp
        PtiloWindowTier.TABLET -> settings.cardMinWidthDp.coerceIn(150, 200).dp
        PtiloWindowTier.DESKTOP -> settings.cardMinWidthDp.coerceIn(140, 320).dp
    }
    val spacing = when (windowTier) {
        PtiloWindowTier.PHONE -> 8.dp
        PtiloWindowTier.TABLET -> 10.dp
        PtiloWindowTier.DESKTOP -> 12.dp
    }

    var selectedFilterDimension by remember { mutableStateOf<FilterDimension?>(null) }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var editingPreset by remember { mutableStateOf<SearchPreset?>(null) }
    var searchDraft by remember { mutableStateOf("") }
    val searchChips = remember(query) { chipsFromSearchQuery(query) }

    val resolvedPixivUseCases: PixivUseCases = pixivUseCases ?: koinInject()
    val autocompleteState = rememberPtiloSearchAutocompleteState(resolvedPixivUseCases)
    LaunchedEffect(searchDraft, mode) {
        autocompleteState.onDraftChanged(
            draft = searchDraft,
            isSupportedMode = (mode == 0 || mode == NOVEL_SEARCH_MODE)
        )
    }

    PtiloPlatformBackHandler(
        enabled = autocompleteState.isVisible && autocompleteState.candidates.isNotEmpty(),
        onBack = { autocompleteState.dismiss() }
    )

    // 点击搜索/按回车时，把正在输入的最后一个词也自动收成标签，无需再敲空格。
    fun commitSearchDraft(): String {
        autocompleteState.clear()
        val nextChips = commitDraftIntoChips(searchChips, searchDraft)
        val nextQuery = nextChips.joinToString(" ")
        searchDraft = ""
        if (nextQuery != query) onQueryChange(nextQuery)
        return nextQuery
    }

    // 预设、历史词、热门标签会整体替换 query，旧的草稿不能再挂在输入框里。
    fun searchWith(queryToUse: String) {
        autocompleteState.clear()
        searchDraft = ""
        onSearch(queryToUse)
    }

    val effectiveFilter = filterV3 ?: legacySearchFilterV3(
        sort = sort,
        searchTarget = searchTarget,
        ai = ai,
        r18 = r18,
        size = sizeFilter,
        minBookmarks = minBookmarks,
        usersIri = keywordBucketFrom(query)?.min,
        startDate = startDate,
        endDate = endDate
    )
    var localRanking by rememberSaveable { mutableStateOf(false) }
    var rankingPresetId by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(presetCollection?.active?.id) {
        presetCollection?.active?.id?.let { rankingPresetId = it }
    }
    val selectedRankingPreset = remember(
        settings.searchPresets,
        rankingPresetId,
        presetCollection?.active?.id,
        presetCollection?.summaries
    ) {
        resolveRankingPreset(
            presets = settings.searchPresets,
            selectedId = rankingPresetId,
            activeId = presetCollection?.active?.id,
            summaries = presetCollection?.summaries.orEmpty()
        )
    }
    val presetsWithUpdates = settings.searchPresets.count { preset ->
        presetCollection?.summaries?.get(preset.id)?.let { it.unread > 0 }
            ?: (preset.unreadNewCount > 0)
    }
    val activeFilterCount = FilterDimension.entries.count { filterDimensionActive(effectiveFilter, it) }
    val feedProgressRepo: FeedProgressRepository = koinInject()
    val searchStreamKey = remember(presetCollection?.active?.id, mode, query, effectiveFilter) {
        val presetId = presetCollection?.active?.id
        if (!presetId.isNullOrBlank()) {
            "search_preset:$presetId"
        } else {
            val searchMode = mode.toString()
            val normalizedQuery = query.trim().lowercase()
            val filterHash = effectiveFilter.hashCode().toString(16)
            FeedProgressStreamKey.search(searchMode, normalizedQuery, filterHash)
        }
    }
    val progressController = if (mode == 0 && (query.isNotBlank() || presetCollection?.active != null)) {
        rememberPtiloFeedProgressController(
            streamKey = searchStreamKey,
            items = items,
            onRequestMore = onLoadMore.takeIf { hasMore },
            repository = feedProgressRepo,
            accountId = presetCollection?.accountId,
            settings = settings
        )
    } else null
    val applyFilterChange: (ShaftSearchFilterV3) -> Unit = { next ->
        if (onFilterV3Change != null) {
            onFilterV3Change(next)
        } else {
            val legacy = next.toLegacySearchState()
            onSortChange(legacy.sort)
            onSearchTargetChange(legacy.searchTarget)
            onAiChange(legacy.ai)
            onR18Change(legacy.r18)
            onSizeFilterChange(legacy.size)
            onMinBookmarksChange(legacy.minBookmarks)
            onDateRangeChange(legacy.startDate, legacy.endDate, legacy.dateRangeLabel)
        }
    }

    val showRanking = localRanking
    PtiloScrollAwayHeader(
        enabled = windowTier != PtiloWindowTier.DESKTOP,
        resetKey = Triple(mode, query, localRanking),
        modifier = Modifier.fillMaxSize().padding(horizontal = horizontalPad),
        header = {
        Column(
            modifier = Modifier.fillMaxWidth().padding(bottom = if (isCompact) 8.dp else 10.dp),
            verticalArrangement = Arrangement.spacedBy(if (isCompact) 8.dp else 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                PtiloConnectedTabGroup(
                    items = listOf(false, true),
                    selectedItem = localRanking,
                    label = { if (it) "本地热度榜" else "在线搜索" },
                    onSelect = { localRanking = it; autocompleteState.clear() },
                    fillWidth = true,
                    modifier = Modifier.weight(1f)
                )
                PtiloSpecialPanelBubbleActions(
                    onPopOutToBubble = onPopOutToBubble,
                    onMinimizeBubble = onMinimizeBubble,
                    onCloseBubble = onCloseBubble
                )
            }
            if (!showRanking) {
        // 紧凑型 Expressive 胶囊搜索框：空格切分的标签 + 草稿输入框，至少 44dp 高，带下拉联想候选框
        val searchBarContent: @Composable (Modifier) -> Unit = { barModifier ->
            var searchBarWidthPx by remember { mutableStateOf(0) }
            val density = LocalDensity.current
            val searchBarWidthDp = remember(searchBarWidthPx, density) {
                with(density) { searchBarWidthPx.toDp() }
            }

            Box(
                modifier = barModifier.onGloballyPositioned { coords ->
                    searchBarWidthPx = coords.size.width
                }
            ) {
                Surface(
                    shape = CircleShape,
                    color = colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth().heightIn(min = if (isCompact) 44.dp else 46.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().wrapContentHeight(Alignment.CenterVertically)
                            .padding(start = 14.dp, end = 5.dp).padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            painterResource(Res.drawable.query_stats),
                            contentDescription = null,
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            SearchTagInputField(
                                chips = searchChips,
                                draft = searchDraft,
                                onDraftChange = { searchDraft = it },
                                onChipsChange = { chips -> onQueryChange(chips.joinToString(" ")) },
                                placeholder = when (mode) {
                                    NOVEL_SEARCH_MODE -> "搜索小说标题或标签…"
                                    1 -> "搜索画师昵称或账号…"
                                    else -> "搜索标签、作品名或角色…"
                                },
                                onSearch = { onSearch(commitSearchDraft()) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (query.isNotEmpty() || searchDraft.isNotEmpty()) {
                            IconButton(
                                onClick = { searchDraft = ""; onQueryChange(""); autocompleteState.clear() },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    painterResource(Res.drawable.clear),
                                    contentDescription = "清空",
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                        if (mode == 0 && (query.isNotBlank() || searchDraft.isNotBlank()) && !isCompact) {
                            FilledTonalButton(
                                onClick = { commitSearchDraft(); showSavePresetDialog = true },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text("存为预设", style = typography.labelMedium)
                            }
                        }
                        Button(
                            onClick = { onSearch(commitSearchDraft()) },
                            enabled = !isLoading && (query.isNotBlank() || searchDraft.isNotBlank()),
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = if (isCompact) 14.dp else 16.dp, vertical = 0.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Text("搜索", style = typography.labelLarge)
                        }
                    }
                }

                if (autocompleteState.isVisible && autocompleteState.candidates.isNotEmpty()) {
                    Popup(
                        popupPositionProvider = remember(density) {
                            SearchAutocompletePositionProvider(density, verticalMargin = 6.dp)
                        },
                        onDismissRequest = { autocompleteState.dismiss() },
                        properties = PopupProperties(
                            focusable = false,
                            dismissOnClickOutside = true,
                            dismissOnBackPress = true
                        )
                    ) {
                        PtiloSearchAutocompleteDropdown(
                            candidates = autocompleteState.candidates,
                            keyword = searchDraft,
                            onSelect = { tag ->
                                val nextChips = if (tag.name in searchChips) searchChips else searchChips + tag.name
                                val nextQuery = nextChips.joinToString(" ")
                                searchDraft = ""
                                onQueryChange(nextQuery)
                                onSearch(nextQuery)
                                autocompleteState.dismiss()
                            },
                            onAppend = { tag ->
                                val nextChips = if (tag.name in searchChips) searchChips else searchChips + tag.name
                                val nextQuery = nextChips.joinToString(" ")
                                searchDraft = ""
                                onQueryChange(nextQuery)
                                autocompleteState.dismiss()
                            },
                            modifier = Modifier.width(searchBarWidthDp)
                        )
                    }
                }
            }
        }

        val orderedSearchModes = remember(settings.tabOrders) {
            resolveTabOrder(settings, PtiloTabGroups.SEARCH_MODE).map { key ->
                searchModeId(key) to when (key) { "USER" -> "画师"; "NOVEL" -> "小说"; else -> "插画" }
            }
        }

        if (isCompact) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                searchBarContent(Modifier.weight(1f))
                if (mode == 0) PtiloFeedLayoutSwitch(FeedLayoutDestination.SEARCH, settings)
            }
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
                            onClick = { autocompleteState.clear(); onModeChange(targetMode) }
                        )
                    },
                    modifier = Modifier.weight(1f),
                    fillWidth = true
                )
                if (mode == 0) {
                    FilledTonalButton(
                        onClick = { selectedFilterDimension = FilterDimension.SORT },
                        shape = CircleShape,
                        colors = if (activeFilterCount > 0) {
                            ButtonDefaults.filledTonalButtonColors(
                                containerColor = colorScheme.primaryContainer,
                                contentColor = colorScheme.onPrimaryContainer
                            )
                        } else {
                            ButtonDefaults.filledTonalButtonColors()
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.height(38.dp)
                    ) {
                        Icon(painterResource(Res.drawable.menu), contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (activeFilterCount > 0) "筛选 ($activeFilterCount)" else "筛选",
                            style = typography.labelLarge,
                            maxLines = 1
                        )
                    }
                    if (query.isNotBlank() || searchDraft.isNotBlank()) {
                        FilledTonalButton(
                            onClick = { commitSearchDraft(); showSavePresetDialog = true },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.height(38.dp)
                        ) {
                            Text("存预设", style = typography.labelMedium, maxLines = 1)
                        }
                    }
                }
            }
        } else {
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
                                onClick = { autocompleteState.clear(); onModeChange(targetMode) }
                            )
                        }
                    )
                },
                searchBar = {
                    searchBarContent(Modifier.fillMaxWidth())
                },
                actions = {
                    if (mode == 0) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PtiloFeedLayoutSwitch(FeedLayoutDestination.SEARCH, settings)
                            FilledTonalButton(
                                onClick = { selectedFilterDimension = FilterDimension.SORT },
                                shape = CircleShape,
                                colors = if (activeFilterCount > 0) {
                                    ButtonDefaults.filledTonalButtonColors(
                                        containerColor = colorScheme.primaryContainer,
                                        contentColor = colorScheme.onPrimaryContainer
                                    )
                                } else {
                                    ButtonDefaults.filledTonalButtonColors()
                                },
                                modifier = Modifier.height(42.dp)
                            ) {
                                Icon(painterResource(Res.drawable.menu), contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (activeFilterCount > 0) "全部筛选 ($activeFilterCount)" else "全部筛选")
                            }
                        }
                    }
                }
            )
        }

        // 条件摘要只展示已启用维度，完整维度入口在筛选面板中固定可见
        if (mode == 0) {
            ActiveFilterChips(effectiveFilter, searchOptions, isPremium) { selectedFilterDimension = it }

            // 保存的搜索预设 + 自动更新数量徽章栏（支持多行自动换行 & 抽屉/弹窗快速切换）
            if (settings.searchPresets.isNotEmpty()) {
                SearchPresetBar(
                    presets = settings.searchPresets,
                    activePresetId = presetCollection?.active?.id,
                    summaries = presetCollection?.summaries.orEmpty(),
                    presetsWithUpdates = presetsWithUpdates,
                    checkingPresets = checkingPresets,
                    isPremium = isPremium,
                    canOverwriteWithCurrent = query.isNotBlank() || searchDraft.isNotBlank(),
                    onApplyPreset = { preset -> searchDraft = ""; onApplyPreset(preset) },
                    onOverwritePreset = onOverwritePresetWithCurrent,
                    onEditPreset = { editingPreset = it },
                    onTogglePresetAutoCheck = onTogglePresetAutoCheck,
                    onDeletePreset = onDeletePreset,
                    onCheckPresetsNow = onCheckPresetsNow,
                    windowTier = windowTier,
                    hasActiveResults = items.isNotEmpty() || userItems.isNotEmpty() || novelSearch != null
                )
            }
        }

        // MD3 Expressive 搜索历史与置顶词面板（空态自动展开 FlowRow，有结果时自动收起为紧凑条）
        PtiloExpressiveSearchHistoryDock(
            query = query,
            pinnedSearches = settings.pinnedSearches,
            searchHistory = settings.searchHistory,
            hasActiveResults = items.isNotEmpty() || userItems.isNotEmpty() || novelSearch != null,
            isCompact = isCompact,
            onSearch = { q -> searchWith(q) },
            onTogglePinQuery = onTogglePinQuery,
            onRemoveHistoryItem = onRemoveSearchHistoryItem,
            onClearSearchHistory = onClearSearchHistory
        )
            } // end if (!showRanking)
        } // end header Column
        }, // end header slot
        content = {
            var rankingMounted by rememberSaveable { mutableStateOf(showRanking) }
            if (showRanking && !rankingMounted) rankingMounted = true
            Box(Modifier.fillMaxSize()) {
                if (rankingMounted) {
                    PtiloKeepAliveTabSlot(
                        visible = showRanking,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (selectedRankingPreset == null) {
                            ExpressiveEmptyCard(
                                title = "还没有搜索预设",
                                subtitle = "在「在线搜索」中输入关键词并保存为预设，即可在此持续采集并查看本地热度榜。",
                                actionLabel = "前往在线搜索",
                                onAction = { localRanking = false }
                            )
                        } else {
                            Column(Modifier.fillMaxSize()) {
                                LocalRankingPresetStrip(
                                    presets = settings.searchPresets,
                                    selectedPreset = selectedRankingPreset,
                                    summaries = presetCollection?.summaries.orEmpty(),
                                    canOverwriteWithCurrent = query.isNotBlank() || searchDraft.isNotBlank(),
                                    onSelectPreset = { rankingPresetId = it.id },
                                    onEditPreset = { editingPreset = it },
                                    onOverwritePreset = onOverwritePresetWithCurrent,
                                    windowTier = windowTier
                                )
                                Box(Modifier.weight(1f).fillMaxWidth()) {
                                    PresetRankingHost(
                                        preset = selectedRankingPreset,
                                        accountId = presetCollection?.accountId,
                                        settings = settings,
                                        windowTier = windowTier,
                                        selectedId = selectedId,
                                        bottomPadding = bottomPadding,
                                        conditions = settings.search.collectionConditions,
                                        onSelectIllust = onSelectIllust,
                                        onQuickDownload = onQuickDownload,
                                        onConfigure = { config, conditions ->
                                            presetCollection?.configure?.invoke(selectedRankingPreset.id, config, conditions)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                PtiloKeepAliveTabSlot(
                    visible = !showRanking,
                    modifier = Modifier.fillMaxSize()
                ) {
                    when {
                        mode == NOVEL_SEARCH_MODE -> PeerNovelSearch(novelSearch, sort, bottomPadding, onSortChange, onSearch)
                        isLoading && (if (mode == 0) items.isEmpty() else userItems.isEmpty()) ->
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                ContainedLoadingIndicator(modifier = Modifier.semantics { contentDescription = "正在搜索" })
                            }
                        error != null -> ExpressiveEmptyCard(
                            title = "搜索失败",
                            subtitle = error,
                            actionLabel = "登录 Pixiv 账号",
                            onAction = onOpenLogin
                        )
                        mode == 1 -> {
                            if (userItems.isEmpty()) {
                                ExpressiveEmptyCard(
                                    title = "搜索画师",
                                    subtitle = "输入画师名称或账号，点击结果卡片可直接进入画师主页与作品集。",
                                    actionLabel = null,
                                    onAction = {}
                                )
                            } else {
                                LazyColumn(
                                    contentPadding = PaddingValues(bottom = bottomPadding),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    itemsIndexed(userItems, key = { _, u -> u.id }) { index, user ->
                                        SegmentedListItem(
                                            onClick = { onOpenArtist(user) },
                                            leadingContent = {
                                                PtiloAuthorAvatar(
                                                    avatarUrl = user.avatarUrl,
                                                    authorName = user.name,
                                                    settings = settings,
                                                    size = 46.dp,
                                                    groupKey = "search_user_results",
                                                    shapeIndex = index
                                                )
                                            },
                                            content = { Text(user.name) },
                                            supportingContent = { Text("@${user.account} • UID ${user.id}") },
                                            trailingContent = { Text(if (user.isFollowed) "已关注" else "查看主页 >", color = colorScheme.primary, style = typography.labelMedium) },
                                            colors = listItemColors,
                                            shapes = segmentedListItemShapes(index, userItems.size)
                                        )
                                    }
                                }
                            }
                        }
                        items.isEmpty() && hasMore -> {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text("这一页没有符合条件的作品", style = typography.bodyMedium)
                                FilledTonalButton(onClick = onLoadMore, enabled = !isLoading) { Text("继续加载") }
                            }
                        }
                        items.isEmpty() -> {
                            if (trendingTags.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
                                    Text("热门标签趋势 · Pixiv Trending", style = typography.titleMediumEmphasized, color = colorScheme.primary)
                                    LazyVerticalStaggeredGrid(
                                        columns = StaggeredGridCells.Adaptive(minSize = if (isCompact) 145.dp else 168.dp),
                                        contentPadding = PaddingValues(bottom = bottomPadding),
                                        horizontalArrangement = Arrangement.spacedBy(spacing),
                                        verticalItemSpacing = spacing,
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        items(trendingTags.take(24), key = { it.tag }) { tag ->
                                            Surface(
                                                shape = TomatoShapeDefaults.cardShape,
                                                color = colorScheme.surfaceBright,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .aspectRatio(1.1f)
                                                    .clip(TomatoShapeDefaults.cardShape)
                                                    .clickable { searchWith(tag.tag) }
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
                                                            .background(Color.Black.copy(alpha = 0.56f))
                                                            .padding(horizontal = 10.dp, vertical = 7.dp)
                                                    ) {
                                                        Column {
                                                            Text("#${tag.tag}", style = typography.labelLarge, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                            } else {
                                ExpressiveEmptyCard(
                                    title = "发现灵感",
                                    subtitle = "输入关键词搜索 Pixiv 插画，或从发现页点击任意作品标签跳转。",
                                    actionLabel = null,
                                    onAction = {}
                                )
                            }
                        }
                        else -> PtiloIllustFeedLayout(
                            items = items,
                            settings = settings,
                            layoutMode = settings.searchFeedLayout,
                            selectedId = selectedId,
                            bottomPadding = bottomPadding,
                            minCardWidth = gridMinDp,
                            spacing = spacing,
                            onSelectIllust = onSelectIllust,
                            onQuickDownload = onQuickDownload,
                            hasMore = hasMore,
                            isLoading = isLoading,
                            onLoadMore = onLoadMore,
                            loadMoreLabel = "加载更多搜索结果",
                            progressController = progressController,
                        )
                    }
                }
            }
        }
    ) // end PtiloScrollAwayHeader

    // 完整 Expressive 搜索筛选面板（手机端底部抽屉 ModalBottomSheet / 桌面平板端圆角 Dialog）
    selectedFilterDimension?.takeIf { mode == 0 }?.let { dimension ->
        SearchFilterSheet(
            windowTier = windowTier,
            query = query,
            filter = effectiveFilter,
            searchOptions = searchOptions,
            isPremium = isPremium,
            initialDimension = dimension,
            onDismiss = { selectedFilterDimension = null },
            onFilterChange = applyFilterChange,
            onSearch = { q -> searchWith(q) },
        )
    }

    // 保存或更新搜索预设弹窗
    if (showSavePresetDialog) {
        SaveOrUpdatePresetDialog(
            query = query,
            effectiveFilter = effectiveFilter,
            existingPresets = settings.searchPresets,
            activePresetId = presetCollection?.active?.id,
            onDismiss = { showSavePresetDialog = false },
            onSaveNew = onSavePreset,
            onUpdateExisting = { targetId, name, autoCheck ->
                onUpdatePreset(targetId, name, query, effectiveFilter, autoCheck)
            }
        )
    }

    // 手动编辑搜索预设弹窗
    editingPreset?.let { target ->
        EditSearchPresetDialog(
            preset = target,
            windowTier = windowTier,
            currentQuery = query,
            currentFilter = effectiveFilter,
            searchOptions = searchOptions,
            isPremium = isPremium,
            onDismiss = { editingPreset = null },
            onSave = onUpdatePreset
        )
    }
}


private fun searchModeIcon(label: String) = when (label) {
    "小说" -> Res.drawable.mobile_text
    "画师" -> Res.drawable.pfp
    else -> Res.drawable.palette
}
