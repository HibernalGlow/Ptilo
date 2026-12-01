package org.nsh07.pomodoro.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.nsh07.pomodoro.ui.widgets.PtiloWidgetGrid
import org.nsh07.pomodoro.ui.workspace.LocalWorkspaceActive
import org.nsh07.pomodoro.ui.widgets.defaultWidgetColumnsForTier
import org.nsh07.pomodoro.ui.widgets.resolveWidgetBoard
import org.nsh07.pomodoro.ui.workspace.LocalFloatingStageHostsWindowActions
import org.nsh07.pomodoro.ui.workspace.LocalWorkspaceWindowMode
import org.nsh07.pomodoro.ui.workspace.PtiloKeepAliveTabSlot
import org.nsh07.pomodoro.ui.workspace.PtiloSpecialPanelBubbleActions
import org.nsh07.pomodoro.ui.workspace.PtiloWorkspaceContextBottomBar
import org.nsh07.pomodoro.ui.workspace.WorkspaceWindowMode
import androidx.compose.ui.zIndex
import org.koin.compose.koinInject
import org.ptilo.core.application.PixivUseCases
import org.nsh07.pomodoro.ui.source.SHARED_UNIFIED_SOURCE_ID
import org.nsh07.pomodoro.ui.source.SearchProviderVisibilityDialog
import org.nsh07.pomodoro.ui.source.rememberResolvedSearchProviderScope
import org.nsh07.pomodoro.ui.source.SharedMultiSourceSearchAdapter
import org.nsh07.pomodoro.ui.source.SharedSearchMultiSourceOverlays
import org.nsh07.pomodoro.ui.source.SharedSearchSourceScopeStrip
import org.nsh07.pomodoro.ui.source.SharedSearchWarningsBanner
import org.nsh07.pomodoro.ui.source.toPtiloArtworkItem
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.SourceIds
import org.ptilo.core.contracts.TrendingTagDto
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.domain.*
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.menu
import tomato.shared.generated.resources.search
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
    allowLocalTab: Boolean = true,
    localRankingPresetId: String? = null,
    onLocalRankingPresetIdChange: ((String?) -> Unit)? = null,
    onPopOutLocalRankingToBubble: (() -> Unit)? = null,
    bottomBarBubbleSlot: (@Composable () -> Unit)? = null,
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
    artistFilters: List<SearchArtistFilter> = emptyList(),
    onArtistFiltersChange: (List<SearchArtistFilter>) -> Unit = {},
    onRemoveArtistFilter: (Long) -> Unit = {},
    onClearArtistFilters: () -> Unit = {},
    onUpdateSettings: ((PtiloSettings) -> Unit)? = null,
    onSearchFavoriteTags: ((String) -> Unit)? = null,
    sessionSourceId: String = SourceIds.PIXIV, mediaFilter: org.ptilo.core.domain.source.ArtworkMediaFilter = org.ptilo.core.domain.source.ArtworkMediaFilter.ALL,
    searchWarnings: List<String> = emptyList(),
    onSelectSessionSource: ((String) -> Unit)? = null, onSelectMediaFilter: ((org.ptilo.core.domain.source.ArtworkMediaFilter) -> Unit)? = null,
    artworkItems: List<org.nsh07.pomodoro.ui.source.PtiloArtworkItem> = emptyList(),
    selectedArtworkKey: org.ptilo.core.contracts.MediaKey? = null,
    onSelectArtwork: ((org.nsh07.pomodoro.ui.source.PtiloArtworkItem) -> Unit)? = null,
    onQuickDownloadArtwork: ((org.nsh07.pomodoro.ui.source.PtiloArtworkItem) -> Unit)? = null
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
    var showArtistPickerDialog by remember { mutableStateOf(false) }
    var editingPreset by remember { mutableStateOf<SearchPreset?>(null) }
    var searchType by rememberSaveable { mutableStateOf(PtiloSearchType.SMART) }
    var searchDraft by remember { mutableStateOf("") }
    val searchChips = remember(query) { chipsFromSearchQuery(query) }
    val smartSuggestions = remember(searchDraft, query, searchType) {
        val liveInput = searchDraft.ifBlank { if (searchType != PtiloSearchType.KEYWORD) query else "" }
        resolveSmartSuggestions(liveInput)
    }

    val resolvedPixivUseCases: PixivUseCases? = pixivUseCases ?: runCatching {
        org.koin.mp.KoinPlatformTools.defaultContext().getOrNull()?.getOrNull<PixivUseCases>()
    }.getOrNull()
    var showTagWorkspaceDialog by remember { mutableStateOf(false) }
    var showSubscriptionDialog by remember { mutableStateOf(false) }
    var showProviderVisibilityDialog by remember { mutableStateOf(false) }
    var showLocalPoolsDialog by remember { mutableStateOf(false) }
    val activeSourceForAutocomplete by rememberUpdatedState(sessionSourceId)
    val settingsForAutocomplete by rememberUpdatedState(settings)
    val autocompleteState = rememberPtiloSearchAutocompleteState(
        pixivUseCases = resolvedPixivUseCases,
        customAutocomplete = { draft ->
            SharedMultiSourceSearchAdapter.autocompleteForSource(
                sourceId = activeSourceForAutocomplete,
                draft = draft,
                settings = settingsForAutocomplete,
                pixivUseCases = resolvedPixivUseCases
            )
        }
    )

    LaunchedEffect(searchDraft, mode, searchType) {
        val draftTrimmed = searchDraft.trim()
        val allowAutocomplete = (mode == 0 || mode == NOVEL_SEARCH_MODE) && (
            searchType == PtiloSearchType.KEYWORD ||
                (searchType == PtiloSearchType.SMART && !isPureNumericId(draftTrimmed) && parsePixivUrl(draftTrimmed) == null)
            )
        autocompleteState.onDraftChanged(
            draft = searchDraft,
            isSupportedMode = allowAutocomplete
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

    var internalRankingPresetId by rememberSaveable { mutableStateOf(localRankingPresetId) }
    val activeRankingPresetId = if (onLocalRankingPresetIdChange != null) {
        localRankingPresetId
    } else {
        internalRankingPresetId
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
        (mode == 0 && (items.isNotEmpty() || artistFilters.isNotEmpty())) ||
        isLoading ||
        error != null

    var showSearchResults by rememberSaveable(hasActiveOnlineResults) {
        mutableStateOf(hasActiveOnlineResults)
    }
    // 顶部两个大 Tab：「搜索」在线检索与小组件看板 / 「本地」离线热度采集榜单（搜索气泡中隐藏本地入口）
    var isLocalTabState by rememberSaveable { mutableStateOf(false) }
    val isLocalTab = allowLocalTab && isLocalTabState
    val providerScope = rememberResolvedSearchProviderScope(settings = settings, query = query)
    val activeWorkspace = providerScope.activeWorkspace
    val allEnabledBooruSites = providerScope.allEnabledBooruSites
    val visibilityOverrideCount = providerScope.visibilityOverrideCount
    val workspaceHasPixiv = providerScope.workspaceHasPixiv
    val enabledBooruSites = providerScope.enabledBooruSites
    val hasAnyVisibleSearchEntry = providerScope.hasAnyVisibleSearchEntry
    val visibleHistoryProviderIds = providerScope.visibleHistoryProviderIds
    val scopedHistoryEntries = providerScope.scopedHistoryEntries
    val workspaceStateStore = LocalPtiloWorkspaceStateStore.current
    var localFallbackSourceId by remember(activeWorkspace.id) { mutableStateOf(sessionSourceId) }
    val activeSourceId = if (onSelectSessionSource != null) sessionSourceId else localFallbackSourceId
    val selectSource: (String) -> Unit = { nextId ->
        localFallbackSourceId = nextId
        onSelectSessionSource?.invoke(nextId)
        if (nextId != SourceIds.PIXIV) showSearchResults = true
    }
    LaunchedEffect(activeWorkspace.id, workspaceHasPixiv, enabledBooruSites) {
        val saved = workspaceStateStore.snapshotFor(activeWorkspace).activeSearchInstanceId
        val validSaved = saved?.takeIf { candidate ->
            candidate == SHARED_UNIFIED_SOURCE_ID ||
                (candidate == SourceIds.PIXIV && workspaceHasPixiv) ||
                enabledBooruSites.any { it.id == candidate }
        }
        val target = validSaved ?: when {
            activeWorkspace.id == org.ptilo.core.domain.workspace.WorkspacePresets.ID_UNIFIED && enabledBooruSites.isNotEmpty() ->
                SHARED_UNIFIED_SOURCE_ID
            !workspaceHasPixiv -> enabledBooruSites.firstOrNull()?.id ?: SourceIds.PIXIV
            else -> activeWorkspace.resolveDefaultSearchInstanceId()
                ?: if (workspaceHasPixiv) SourceIds.PIXIV else enabledBooruSites.firstOrNull()?.id ?: SourceIds.PIXIV
        }
        if (target != activeSourceId) {
            selectSource(target)
        }
    }
    LaunchedEffect(activeWorkspace.id, activeSourceId, query) {
        workspaceStateStore.updateSession(activeWorkspace) {
            it.copy(activeSearchInstanceId = activeSourceId, searchQuery = query)
        }
    }
    val isExternalSource = activeSourceId != SourceIds.PIXIV
    // 仅在搜索气泡态（存在收起/关闭/气泡槽）下渲染悬浮底栏；
    // 在悬浮台下窗口操作已统一收拢到气泡侧栏/顶栏，不再重复占底栏高度。
    val stageHostsWindowActions =
        LocalWorkspaceWindowMode.current == WorkspaceWindowMode.FLOATING && LocalFloatingStageHostsWindowActions.current
    val showBottomBar = !isLocalTab && !stageHostsWindowActions && (
        onMinimizeBubble != null ||
            onCloseBubble != null ||
            bottomBarBubbleSlot != null
        )
    // 首次进入「本地」后保持挂载，切回「搜索」时保留榜单滚动位置与列表状态。
    var localMounted by rememberSaveable { mutableStateOf(isLocalTab) }
    if (isLocalTab && !localMounted) localMounted = true

    val progressController = if (mode == 0 && (query.isNotBlank() || presetCollection?.active != null)) {
        rememberPtiloFeedProgressController(
            streamKey = searchStreamKey,
            items = items,
            onRequestMore = onLoadMore.takeIf { hasMore },
            repository = feedProgressRepo,
            accountId = presetCollection?.accountId,
            settings = settings,
            active = isForeground && !isLocalTab && showSearchResults && hasActiveOnlineResults
        )
    } else null

    PtiloPlatformBackHandler(
        enabled = isForeground && !isLocalTab && showSearchResults && hasActiveOnlineResults,
        onBack = { showSearchResults = false }
    )

    val smartRouter = rememberPtiloSearchSmartRouter(
        pixivUseCases = navigation?.pixiv ?: resolvedPixivUseCases,
        novelNavigation = navigation,
        onKeywordSearch = { q ->
            isLocalTabState = false
            showSearchResults = true
            searchWith(q)
        },
        onOpenIllust = onSelectIllust,
        onOpenArtist = onOpenArtist
    )

    val favoriteTags by PtiloFavoriteTagStore.tags.collectAsState()
    val latestFavoriteTagSearch by rememberUpdatedState(onSearchFavoriteTags)
    val descriptors = remember(
        mode, query, searchDraft, searchChips, searchType, smartSuggestions, isLoading,
        orderedSearchModes, activeFilterCount, settings, effectiveFilter,
        searchOptions, isPremium, autocompleteState, windowTier,
        settings.searchPresets, presetCollection?.active?.id, presetCollection?.summaries,
        presetsWithUpdates, checkingPresets, settings.pinnedSearches, settings.searchHistory,
        scopedHistoryEntries, activeSourceId, visibilityOverrideCount,
        trendingTags, favoriteTags, selectedId, presetCollection?.accountId,
        navigation?.accountId, navigation?.pixiv, resolvedPixivUseCases, smartRouter
    ) {
        buildSearchWidgetDescriptors(
            mode = mode,
            query = query,
            searchDraft = searchDraft,
            onDraftChange = { searchDraft = it },
            searchChips = searchChips,
            onQueryChange = onQueryChange,
            searchType = searchType,
            onSearchTypeChange = {
                searchType = it
                smartRouter.clearStatus()
                autocompleteState.clear()
            },
            smartSuggestions = smartSuggestions,
            onSelectSuggestion = { suggestion ->
                autocompleteState.clear()
                smartRouter.dispatchSuggestion(suggestion)
            },
            onSearch = { q ->
                isLocalTabState = false
                showSearchResults = true
                searchWith(q)
            },
            onDispatchSearch = { activeType, rawInput ->
                autocompleteState.clear()
                smartRouter.dispatch(activeType, rawInput)
            },
            commitSearchDraft = {
                isLocalTabState = false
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
                isLocalTabState = false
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
            onTogglePinQuery = { q ->
                actualUpdateSettings(settings.copy(search = settings.search.togglePinnedSearch(q, activeSourceId)))
            },
            onRemoveHistoryItem = onRemoveSearchHistoryItem,
            onClearSearchHistory = {
                actualUpdateSettings(settings.copy(search = settings.search.clearSearchHistory(visibleHistoryProviderIds)))
            },
            scopedHistoryEntries = scopedHistoryEntries,
            activeSourceId = activeSourceId,
            onTogglePinEntry = { entry ->
                actualUpdateSettings(settings.copy(search = settings.search.togglePinnedSearch(entry.term, entry.providerId)))
            },
            onRemoveHistoryEntry = { entry ->
                actualUpdateSettings(settings.copy(search = settings.search.removeSearchHistoryItem(entry.term, entry.providerId)))
            },
            onOpenVisibilitySettings = { showProviderVisibilityDialog = true },
            visibilityOverrideCount = visibilityOverrideCount,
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
                isLocalTabState = false
                showSearchResults = true
                autocompleteState.clear()
                searchDraft = ""
                (latestFavoriteTagSearch ?: onSearch)(tags)
            },
            onSearchTag = { tag ->
                isLocalTabState = false
                showSearchResults = true
                searchWith(tag)
            }
        )
    }

    // 搜索栏头部组件供搜索结果态复用：统一使用单行 Pill + 6 种 Shaft 模式切换器 + 智能直达胶囊 + 下方 Popup 联想
    val searchBarContent: @Composable (Modifier, (@Composable () -> Unit)?) -> Unit = { barModifier, trailingAccessory ->
        Column(modifier = barModifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PtiloSearchBar(
                query = query,
                searchDraft = searchDraft,
                searchChips = searchChips,
                searchType = searchType,
                mode = mode,
                isCompact = isCompact,
                isLoading = isLoading,
                autocompleteState = autocompleteState,
                onSearchTypeChange = {
                    searchType = it
                    smartRouter.clearStatus()
                    autocompleteState.clear()
                },
                onDraftChange = { searchDraft = it },
                onChipsChange = { chips -> onQueryChange(chips.joinToString(" ")) },
                onClear = {
                    searchDraft = ""
                    onQueryChange("")
                    smartRouter.clearStatus()
                    autocompleteState.clear()
                },
                onSavePreset = if (mode == 0 && (searchType == PtiloSearchType.KEYWORD || searchType == PtiloSearchType.SMART) && (query.isNotBlank() || searchDraft.isNotBlank())) {
                    { commitSearchDraft(); showSavePresetDialog = true }
                } else null,
                onSearch = { activeType, nextQuery ->
                    val effective = nextQuery.ifBlank {
                        if (activeType == PtiloSearchType.KEYWORD || activeType == PtiloSearchType.SMART) {
                            commitSearchDraft()
                        } else {
                            searchDraft.ifBlank { query }
                        }
                    }
                    autocompleteState.clear()
                    smartRouter.dispatch(activeType, effective)
                },
                showTypeSwitcher = true,
                trailingAccessory = trailingAccessory,
                modifier = Modifier.fillMaxWidth()
            )
            PtiloSearchSmartSuggestionsBar(
                suggestions = smartSuggestions,
                onSelectSuggestion = {
                    autocompleteState.clear()
                    smartRouter.dispatchSuggestion(it)
                }
            )
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    PtiloScrollAwayHeader(
        // 桌面档同样让页头随内容滚走：固定页头会把结果流锁在自己的区域里滚动。
        enabled = true,
        resetKey = listOf(mode, query, showSearchResults, isLocalTab),
        modifier = Modifier.fillMaxSize().padding(horizontal = horizontalPad),
        header = {
            val showHeaderColumn = allowLocalTab || (!isLocalTab && showSearchResults && hasActiveOnlineResults)
            if (showHeaderColumn) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(bottom = if (isCompact) 8.dp else 10.dp),
                    verticalArrangement = Arrangement.spacedBy(if (isCompact) 8.dp else 10.dp)
                ) {
                    PtiloSearchDispatchFeedbackHost(router = smartRouter)
                    if (allowLocalTab) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                PtiloConnectedTabGroup(
                                    items = listOf(false, true),
                                    selectedItem = isLocalTab,
                                    label = { if (it) "本地" else "搜索" },
                                    leadingIcon = { if (it) Res.drawable.view_day else Res.drawable.search },
                                    onSelect = { local ->
                                        isLocalTabState = local
                                        isEditing = false
                                        autocompleteState.clear()
                                    },
                                    fillWidth = true,
                                    adaptiveLabels = true,
                                    modifier = Modifier.widthIn(max = 320.dp)
                                )
                            }
                            // 「打开为气泡」统一从底栏上移到顶部操作区；沿用与设置页顶栏一致的气泡动作组件。
                            if (!isLocalTab && onPopOutToBubble != null) {
                                PtiloSpecialPanelBubbleActions(
                                    onPopOutToBubble = onPopOutToBubble
                                )
                            }
                        }
                    }

                    if (!isLocalTab && (allEnabledBooruSites.isNotEmpty() || visibilityOverrideCount > 0 || onSelectMediaFilter != null)) {
                        SharedSearchSourceScopeStrip(
                            activeSourceId = activeSourceId,
                            workspaceHasPixiv = workspaceHasPixiv,
                            enabledBooruSites = enabledBooruSites,
                            onSelectSource = selectSource,
                            visibilityOverrideCount = visibilityOverrideCount,
                            onOpenVisibilitySettings = { showProviderVisibilityDialog = true },
                            mediaFilter = mediaFilter,
                            onSelectMediaFilter = onSelectMediaFilter,
                            onOpenTagWorkspace = { showTagWorkspaceDialog = true },
                            onOpenSubscriptions = { showSubscriptionDialog = true },
                            onOpenLocalPools = { showLocalPoolsDialog = true }
                        )
                    }

                // 在搜索结果视图下展示共享常驻搜索条与筛选入口（Pixiv / Booru / 跨源统一全部共用）
                if (!isLocalTab && ((showSearchResults && hasActiveOnlineResults) || isExternalSource)) {
                    SharedSearchWarningsBanner(warnings = searchWarnings)
                    if (isExternalSource) {
                        searchBarContent(
                            Modifier.fillMaxWidth(),
                            { PtiloFeedLayoutSwitch(FeedLayoutDestination.SEARCH, settings) }
                        )
                    } else if (isCompact) {
                        searchBarContent(
                            Modifier.fillMaxWidth(),
                            if (mode == 0) ({ PtiloFeedLayoutSwitch(FeedLayoutDestination.SEARCH, settings) }) else null
                        )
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
                            searchBar = { searchBarContent(Modifier.fillMaxWidth(), null) },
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

                    if (!isExternalSource && mode == 0) SearchArtistScopeBar(artistFilters, settings, { showArtistPickerDialog = true }, onRemoveArtistFilter, onClearArtistFilters)
                    if (!isExternalSource && mode == 0 && activeFilterCount > 0) {
                        ActiveFilterChips(effectiveFilter, searchOptions, isPremium) { selectedFilterDimension = it }
                    }
                }
            }
            }
        },
        content = {
            Box(Modifier.fillMaxSize()) {
                // Tab 1: 搜索（统一复用在线小组件看板与共享 PtiloIllustFeedLayout 结果流，不再分叉孤岛页）
                PtiloKeepAliveTabSlot(
                    visible = !isLocalTab,
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (!hasAnyVisibleSearchEntry) {
                        ExpressiveEmptyCard(
                            title = "已隐藏全部搜索入口",
                            subtitle = "当前工作空间下没有可见的图源搜索入口，点击下方按钮调整图源显隐规则。",
                            actionLabel = "调整图源显隐",
                            onAction = { showProviderVisibilityDialog = true }
                        )
                    } else if (!isExternalSource && (!showSearchResults || !hasActiveOnlineResults)) {
                        // 小组件看板态：由 PtiloWidgetGrid 驱动
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = bottomPadding + if (showBottomBar) 92.dp else 0.dp)
                        ) {
                            SearchArtistScopeBar(artistFilters, settings, { showArtistPickerDialog = true }, onRemoveArtistFilter, onClearArtistFilters)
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
                                    PtiloCenteredStatusBox(bottomPadding = bottomPadding) {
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
                                        SearchUserResultsList(userItems, artistFilters, settings, bottomPadding, onOpenArtist) { next -> onArtistFiltersChange(next); showSearchResults = true }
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
                                else -> PtiloArtworkFeedLayout(
                                    items = artworkItems.ifEmpty { items.map { it.toPtiloArtworkItem() } },
                                    settings = settings, layoutMode = settings.searchFeedLayout,
                                    selectedKey = selectedArtworkKey ?: selectedId?.let { org.ptilo.core.contracts.MediaKey.pixiv(it) },
                                    bottomPadding = bottomPadding + if (showBottomBar) 78.dp else 0.dp,
                                    minCardWidth = gridMinDp, spacing = spacing,
                                    onSelectArtwork = { item -> onSelectArtwork?.invoke(item) ?: onSelectIllust(item.toIllustSummaryDto()) },
                                    onQuickDownload = { item -> onQuickDownloadArtwork?.invoke(item) ?: onQuickDownload(item.toIllustSummaryDto()) },
                                    hasMore = hasMore, isLoading = isLoading, onLoadMore = onLoadMore,
                                    loadMoreLabel = "加载更多搜索结果", progressController = progressController, muteContext = MuteFilterContext.SEARCH
                                )
                            }
                        }
                    }
                }

                // Tab 2: 本地（本地热度榜专属视图，仅在允许本地标签时挂载）
                if (allowLocalTab && localMounted) {
                    PtiloKeepAliveTabSlot(
                        visible = isLocalTab,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        PtiloLocalRankingContent(
                            settings = settings,
                            windowTier = windowTier,
                            selectedId = selectedId,
                            bottomPadding = bottomPadding,
                            presetCollection = presetCollection,
                            selectedPresetId = activeRankingPresetId,
                            onSelectPresetId = { nextId ->
                                internalRankingPresetId = nextId
                                onLocalRankingPresetIdChange?.invoke(nextId)
                                if (onLocalRankingPresetIdChange == null) {
                                    withLastLocalRankingPreset(settings, nextId)?.let(actualUpdateSettings)
                                }
                            },
                            currentQuery = query,
                            currentFilter = effectiveFilter,
                            searchOptions = searchOptions,
                            isPremium = isPremium,
                            canOverwriteWithCurrent = query.isNotBlank() || searchDraft.isNotBlank(),
                            onOverwritePresetWithCurrent = onOverwritePresetWithCurrent,
                            onUpdatePreset = onUpdatePreset,
                            onSelectIllust = onSelectIllust,
                            onQuickDownload = onQuickDownload,
                            onGoToSearch = { isLocalTabState = false },
                            onPopOutToBubble = onPopOutLocalRankingToBubble ?: onPopOutToBubble
                        )
                    }
                }
            }
        }
    )

        if (showBottomBar) {
            PtiloWorkspaceContextBottomBar(
                onMinimize = onMinimizeBubble,
                // 「打开为气泡」已上移顶部栏，底栏仅在气泡态保留收起/关闭与气泡切换槽。
                onPopOutToBubble = null,
                onClose = onCloseBubble,
                trailingBubbleSlot = bottomBarBubbleSlot,
                barTestTag = "search_context_bottom_bar",
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp)
                    .zIndex(14f)
            )
        }
    }

    if (showArtistPickerDialog) PtiloSearchArtistPickerDialog(artistFilters, navigation?.pixiv ?: resolvedPixivUseCases, navigation?.accountId ?: presetCollection?.accountId, settings, { showArtistPickerDialog = false }) { picked -> showArtistPickerDialog = false; if (picked.isNotEmpty()) { isLocalTabState = false; showSearchResults = true }; onArtistFiltersChange(picked) }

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

    SharedSearchMultiSourceOverlays(
        showTagWorkspace = showTagWorkspaceDialog,
        showSubscriptions = showSubscriptionDialog,
        settings = settings,
        query = query,
        artworkItems = artworkItems,
        workspaceHasPixiv = workspaceHasPixiv,
        enabledBooruSites = enabledBooruSites,
        onUpdateSettings = actualUpdateSettings,
        onQueryChange = onQueryChange,
        onSearch = { q ->
            isLocalTabState = false
            showSearchResults = true
            searchWith(q)
        },
        onDismissTagWorkspace = { showTagWorkspaceDialog = false },
        onDismissSubscriptions = { showSubscriptionDialog = false },
        showLocalPools = showLocalPoolsDialog,
        activeSourceId = activeSourceId,
        onSelectArtwork = { item -> onSelectArtwork?.invoke(item) ?: onSelectIllust(item.toIllustSummaryDto()) },
        onDismissLocalPools = { showLocalPoolsDialog = false }
    )

    if (showProviderVisibilityDialog) {
        SearchProviderVisibilityDialog(
            settings = settings,
            activeWorkspace = activeWorkspace,
            onUpdateSettings = actualUpdateSettings,
            onDismiss = { showProviderVisibilityDialog = false }
        )
    }
}
