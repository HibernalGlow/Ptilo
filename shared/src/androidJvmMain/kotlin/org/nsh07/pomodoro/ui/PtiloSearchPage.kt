package org.nsh07.pomodoro.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.novelfeed.*
import org.nsh07.pomodoro.ui.recall.PtiloRecallEntryAction
import org.nsh07.pomodoro.ui.recall.PtiloRecallSourceIds
import kotlinx.serialization.json.JsonObject
import org.nsh07.pomodoro.ui.recall.sources.toRecallParameters
import org.nsh07.pomodoro.ui.recall.ptiloRecallRequest
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.nsh07.pomodoro.ui.widgets.PtiloWidgetGrid
import org.nsh07.pomodoro.ui.workspace.LocalWorkspaceActive
import org.nsh07.pomodoro.ui.widgets.defaultWidgetColumnsForTier
import org.nsh07.pomodoro.ui.widgets.resolveWidgetBoard
import org.nsh07.pomodoro.ui.workspace.PtiloKeepAliveTabSlot
import org.nsh07.pomodoro.ui.workspace.PtiloSpecialPanelBubbleActions
import org.koin.compose.koinInject
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.TrendingTagDto
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.domain.*
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.menu
import tomato.shared.generated.resources.query_stats
import tomato.shared.generated.resources.view_day

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class
)
@Composable
internal fun SearchPage(
    mode: Int,
    novelSearch: NovelFeedSource.Search? = null,
    novelSearchFeed: CursorFeedState<NovelFeedSource, NovelFeedEntry>? = null,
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
    pixivUseCases: PixivUseCases? = null,
    onUpdateSettings: ((PtiloSettings) -> Unit)? = null,
    onSearchFavoriteTags: ((String) -> Unit)? = null
) {
    val isForeground = LocalWorkspaceActive.current
    val isCompact = windowTier == PtiloWindowTier.PHONE
    val navigation = LocalNovelNavigation.current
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

    val resolvedPixivUseCases: PixivUseCases? = pixivUseCases ?: runCatching {
        org.koin.mp.KoinPlatformTools.defaultContext().getOrNull()?.getOrNull<PixivUseCases>()
    }.getOrNull()
    val autocompleteState = rememberPtiloSearchAutocompleteState(resolvedPixivUseCases)

    LaunchedEffect(searchDraft, mode) {
        autocompleteState.onDraftChanged(
            draft = searchDraft,
            isSupportedMode = (mode == 0 || mode == NOVEL_SEARCH_MODE)
        )
    }

    PtiloPlatformBackHandler(
        enabled = isForeground && autocompleteState.isVisible && autocompleteState.candidates.isNotEmpty(),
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

    val updateSettingsLocal = LocalPtiloUpdateSettings.current
    val actualUpdateSettings: (PtiloSettings) -> Unit = { updated ->
        onUpdateSettings?.invoke(updated) ?: updateSettingsLocal?.invoke(updated)
    }

    // --- 小组件网格持久化与布局 ---
    val savedBoard = settings.ptiloExtensions.widgetBoards[PtiloWidgetBoardIds.SEARCH]
    var placements by remember(savedBoard) {
        mutableStateOf(resolveWidgetBoard(savedBoard, DEFAULT_SEARCH_WIDGET_PLACEMENTS))
    }
    var isEditing by remember { mutableStateOf(false) }

    fun persistBoard(nextItems: List<WidgetPlacement>) {
        val nextBoards = settings.ptiloExtensions.widgetBoards + (PtiloWidgetBoardIds.SEARCH to WidgetBoardLayout(nextItems))
        actualUpdateSettings(
            settings.copy(
                ptiloExtensions = settings.ptiloExtensions.copy(widgetBoards = nextBoards)
            )
        )
    }

    val orderedSearchModes = remember(settings.tabOrders) {
        resolveTabOrder(settings, PtiloTabGroups.SEARCH_MODE).map { key ->
            searchModeId(key) to when (key) { "USER" -> "画师"; "NOVEL" -> "小说"; else -> "插画" }
        }
    }

    val hasActiveOnlineResults = (mode == NOVEL_SEARCH_MODE && novelSearch != null) ||
        (mode == 1 && userItems.isNotEmpty()) ||
        (mode == 0 && items.isNotEmpty()) ||
        isLoading ||
        error != null

    var showSearchResults by rememberSaveable(hasActiveOnlineResults) {
        mutableStateOf(hasActiveOnlineResults)
    }
    // 顶部两个大 Tab：「搜索」在线检索与小组件看板 / 「本地」离线热度采集榜单
    var isLocalTab by rememberSaveable { mutableStateOf(false) }
    // 首次进入「本地」后保持挂载，切回「搜索」时保留榜单滚动位置与列表状态。
    var localMounted by rememberSaveable { mutableStateOf(isLocalTab) }
    if (isLocalTab && !localMounted) localMounted = true

    PtiloPlatformBackHandler(
        enabled = isForeground && !isLocalTab && showSearchResults && hasActiveOnlineResults,
        onBack = { showSearchResults = false }
    )

    val favoriteTags by PtiloFavoriteTagStore.tags.collectAsState()
    val latestFavoriteTagSearch by rememberUpdatedState(onSearchFavoriteTags)
    val descriptors = remember(
        mode, query, searchDraft, searchChips, isLoading,
        orderedSearchModes, activeFilterCount, settings, effectiveFilter,
        searchOptions, isPremium, autocompleteState, windowTier,
        settings.searchPresets, presetCollection?.active?.id, presetCollection?.summaries,
        presetsWithUpdates, checkingPresets, settings.pinnedSearches, settings.searchHistory,
        trendingTags, favoriteTags, selectedRankingPreset, selectedId, presetCollection?.accountId,
        navigation?.accountId, navigation?.pixiv, resolvedPixivUseCases
    ) {
        buildSearchWidgetDescriptors(
            mode = mode,
            query = query,
            searchDraft = searchDraft,
            onDraftChange = { searchDraft = it },
            searchChips = searchChips,
            onQueryChange = onQueryChange,
            onSearch = { q ->
                isLocalTab = false
                showSearchResults = true
                searchWith(q)
            },
            commitSearchDraft = {
                isLocalTab = false
                showSearchResults = true
                commitSearchDraft()
            },
            isLoading = isLoading,
            orderedSearchModes = orderedSearchModes,
            onModeChange = {
                autocompleteState.clear()
                onModeChange(it)
            },
            activeFilterCount = activeFilterCount,
            onOpenFilter = { selectedFilterDimension = FilterDimension.SORT },
            onSavePresetClick = { showSavePresetDialog = true },
            settings = settings,
            effectiveFilter = effectiveFilter,
            searchOptions = searchOptions,
            isPremium = isPremium,
            autocompleteState = autocompleteState,
            windowTier = windowTier,
            presets = settings.searchPresets,
            activePresetId = presetCollection?.active?.id,
            summaries = presetCollection?.summaries.orEmpty(),
            presetsWithUpdates = presetsWithUpdates,
            checkingPresets = checkingPresets,
            onApplyPreset = { preset ->
                isLocalTab = false
                searchDraft = ""
                showSearchResults = true
                onApplyPreset(preset)
            },
            onOverwritePreset = onOverwritePresetWithCurrent,
            onEditPreset = { editingPreset = it },
            onTogglePresetAutoCheck = onTogglePresetAutoCheck,
            onDeletePreset = onDeletePreset,
            onCheckPresetsNow = onCheckPresetsNow,
            hasActiveResults = hasActiveOnlineResults,
            pinnedSearches = settings.pinnedSearches,
            searchHistory = settings.searchHistory,
            onTogglePinQuery = onTogglePinQuery,
            onRemoveHistoryItem = onRemoveSearchHistoryItem,
            onClearSearchHistory = onClearSearchHistory,
            trendingTags = trendingTags,
            favoriteTags = favoriteTags.values.toList(),
            officialTagCatalog = {
                rememberSearchOfficialTags(
                    pixiv = navigation?.pixiv ?: resolvedPixivUseCases,
                    account = navigation?.accountId ?: presetCollection?.accountId,
                    novel = mode == NOVEL_SEARCH_MODE
                )
            },
            onSearchFavoriteTags = { tags ->
                isLocalTab = false
                showSearchResults = true
                autocompleteState.clear()
                searchDraft = ""
                (latestFavoriteTagSearch ?: onSearch)(tags)
            },
            onSearchTag = { tag ->
                isLocalTab = false
                showSearchResults = true
                searchWith(tag)
            }
        )
    }

    // 搜索栏头部组件供搜索结果态复用
    val searchBarContent: @Composable (Modifier) -> Unit = { barModifier ->
        var searchBarWidthPx by remember { mutableStateOf(0) }
        val density = LocalDensity.current
        val searchBarWidthDp = remember(searchBarWidthPx, density) {
            with(density) { searchBarWidthPx.toDp() }
        }

        Box(
            modifier = barModifier.onGloballyPositioned { coords -> searchBarWidthPx = coords.size.width }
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
                            onSearch = {
                                showSearchResults = true
                                onSearch(commitSearchDraft())
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (query.isNotEmpty() || searchDraft.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                searchDraft = ""
                                onQueryChange("")
                                autocompleteState.clear()
                            },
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
                        onClick = {
                            showSearchResults = true
                            onSearch(commitSearchDraft())
                        },
                        enabled = !isLoading && (query.isNotBlank() || searchDraft.isNotBlank()),
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = if (isCompact) 14.dp else 16.dp, vertical = 0.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text("搜索", style = typography.labelLarge)
                    }
                }
            }

            if (autocompleteState.isVisible && autocompleteState.candidates.isNotEmpty() && searchBarWidthDp > 0.dp) {
                PtiloSearchAutocompleteDropdown(
                    candidates = autocompleteState.candidates,
                    keyword = searchDraft,
                    onSelect = { tag ->
                        val nextChips = if (tag.name in searchChips) searchChips else searchChips + tag.name
                        val nextQuery = nextChips.joinToString(" ")
                        searchDraft = ""
                        onQueryChange(nextQuery)
                        onSearch(nextQuery)
                        showSearchResults = true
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

    PtiloScrollAwayHeader(
        // 桌面档同样让页头随内容滚走：固定页头会把结果流锁在自己的区域里滚动。
        enabled = true,
        resetKey = listOf(mode, query, showSearchResults, isLocalTab),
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
                        selectedItem = isLocalTab,
                        label = { if (it) "本地" else "搜索" },
                        leadingIcon = { if (it) Res.drawable.view_day else Res.drawable.query_stats },
                        onSelect = { local ->
                            isLocalTab = local
                            isEditing = false
                            autocompleteState.clear()
                        },
                        fillWidth = true,
                        adaptiveLabels = true,
                        modifier = Modifier.weight(1f)
                    )
                    // 有搜索结果时在搜索 Tab 下提供「结果 ↔ 看板」一键切换，不再占用一整行 Tab。
                    if (!isLocalTab && hasActiveOnlineResults) {
                        FilledTonalIconButton(
                            onClick = {
                                showSearchResults = !showSearchResults
                                autocompleteState.clear()
                            },
                            shapes = IconButtonDefaults.shapes(),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                painterResource(if (showSearchResults) Res.drawable.arrow_back else Res.drawable.query_stats),
                                contentDescription = if (showSearchResults) "返回小组件看板" else "查看搜索结果"
                            )
                        }
                    }
                    if (!isLocalTab && hasActiveOnlineResults && query.isNotBlank() && navigation?.accountId != null) {
                        val request = ptiloRecallRequest(
                            PtiloRecallSourceIds.SEARCH_WORKS,
                            navigation.accountId,
                            "query" to query,
                            "contentType" to when (mode) {
                                1 -> "artist"
                                NOVEL_SEARCH_MODE -> "novel"
                                else -> "artwork"
                            },
                            "sort" to sort.name,
                            "aiFilter" to ai.name,
                            "r18Filter" to r18.name,
                            "minBookmarks" to minBookmarks.toString()
                        )
                        PtiloRecallEntryAction(
                            request = if (mode == 0) request.copy(
                                parameters = JsonObject(request.parameters + ("filterV3" to effectiveFilter.toRecallParameters()))
                            ) else request,
                            onOpen = navigation::openRecall,
                            contentDescription = "回顾当前搜索结果",
                            tooltipText = "回顾当前搜索结果",
                            size = 40.dp,
                            morphGroupKey = "search_actions",
                            morphIndex = 0
                        )
                    } else if (isLocalTab && selectedRankingPreset != null && navigation?.accountId != null) {
                        val request = ptiloRecallRequest(
                            PtiloRecallSourceIds.PRESET_RANKING,
                            navigation.accountId,
                            "presetId" to selectedRankingPreset.id,
                            "presetName" to selectedRankingPreset.name
                        )
                        PtiloRecallEntryAction(
                            request = request,
                            onOpen = navigation::openRecall,
                            contentDescription = "回顾「${selectedRankingPreset.name}」本地热度榜",
                            tooltipText = "回顾「${selectedRankingPreset.name}」本地热度榜",
                            size = 40.dp,
                            morphGroupKey = "search_actions",
                            morphIndex = 0
                        )
                    }
                    PtiloSpecialPanelBubbleActions(
                        onPopOutToBubble = onPopOutToBubble,
                        onMinimizeBubble = onMinimizeBubble,
                        onCloseBubble = onCloseBubble
                    )
                }

                // 在搜索结果视图下展示常驻搜索条与筛选入口
                if (!isLocalTab && showSearchResults && hasActiveOnlineResults) {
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
                                        onClick = {
                                            autocompleteState.clear()
                                            onModeChange(targetMode)
                                        }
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
                                            onClick = {
                                                autocompleteState.clear()
                                                onModeChange(targetMode)
                                            }
                                        )
                                    }
                                )
                            },
                            searchBar = { searchBarContent(Modifier.fillMaxWidth()) },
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

                    if (mode == 0 && activeFilterCount > 0) {
                        ActiveFilterChips(effectiveFilter, searchOptions, isPremium) { selectedFilterDimension = it }
                    }
                }
            }
        },
        content = {
            Box(Modifier.fillMaxSize()) {
                // Tab 1: 搜索（在线小组件看板 / 搜索结果流）
                PtiloKeepAliveTabSlot(
                    visible = !isLocalTab,
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (!showSearchResults || !hasActiveOnlineResults) {
                        // 小组件看板态：由 PtiloWidgetGrid 驱动
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(bottom = bottomPadding + 24.dp)
                        ) {
                            PtiloWidgetGrid(
                                placements = placements,
                                descriptors = descriptors,
                                columns = defaultWidgetColumnsForTier(windowTier),
                                isEditing = isEditing,
                                onEditingChange = { isEditing = it },
                                onPlacementsChange = { next, persist ->
                                    placements = next
                                    if (persist) persistBoard(next)
                                },
                                onResetDefault = {
                                    placements = DEFAULT_SEARCH_WIDGET_PLACEMENTS
                                    persistBoard(DEFAULT_SEARCH_WIDGET_PLACEMENTS)
                                },
                                cellHeight = if (isCompact) 132.dp else 144.dp,
                                spacing = if (isCompact) 10.dp else 12.dp,
                                headerTitle = "搜索小组件看板"
                            )
                        }
                    } else {
                        // 搜索结果流视图
                        Box(Modifier.fillMaxSize()) {
                            when {
                                mode == NOVEL_SEARCH_MODE -> PeerNovelSearch(
                                    novelSearch, sort, bottomPadding, onSortChange, onSearch, novelSearchFeed
                                )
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
                                            actionLabel = "返回小组件看板",
                                            onAction = { showSearchResults = false }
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
                                    ExpressiveEmptyCard(
                                        title = "无搜索结果",
                                        subtitle = "尝试减少筛选限制或更换关键词，也可以返回小组件看板浏览热门趋势。",
                                        actionLabel = "返回小组件看板",
                                        onAction = { showSearchResults = false }
                                    )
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

                // Tab 2: 本地（本地热度榜专属视图）
                if (localMounted) {
                    PtiloKeepAliveTabSlot(
                        visible = isLocalTab,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (selectedRankingPreset == null) {
                            ExpressiveEmptyCard(
                                title = "还没有搜索预设",
                                subtitle = "在「搜索」中输入关键词并保存为预设，即可在此持续采集并查看本地热度榜。",
                                actionLabel = "前往搜索",
                                onAction = { isLocalTab = false }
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
            }
        }
    )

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
            onSearch = { q ->
                showSearchResults = true
                searchWith(q)
            },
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
