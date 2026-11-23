package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import org.koin.compose.koinInject
import org.nsh07.pomodoro.ui.novelfeed.*
import org.nsh07.pomodoro.ui.reader.PtiloNovelReader
import org.nsh07.pomodoro.ui.theme.CustomColors.topBarColors
import org.nsh07.pomodoro.ui.workspace.*
import org.ptilo.core.application.AuthUseCases
import org.ptilo.core.application.DownloadAndTaskUseCases
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.getSearchOptions
import org.ptilo.core.application.searchIllustrationsV3
import org.ptilo.core.application.SettingsUseCases
import org.ptilo.core.contracts.DiagnosticReportDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.contracts.TrendingTagDto
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import org.ptilo.core.domain.DetailSpotlightContext
import org.ptilo.core.domain.DockStyle
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SearchPreset
import org.ptilo.core.domain.SearchSortType
import org.ptilo.core.domain.ShaftSearchFilterV3
import org.ptilo.core.domain.filterFromSearchPreset
import org.ptilo.core.domain.shaftSearchKeyword
import org.ptilo.infrastructure.storage.PtiloStorageProvider
import org.ptilo.core.domain.withKeywordBucketFrom
import org.ptilo.core.domain.SettingsRepository
import org.ptilo.core.domain.defaultPlatformFileSystem

import java.util.UUID


/**
 * 完整复用 Tomato 的 MD3 Expressive 底座（MaterialExpressiveTheme、HorizontalFloatingToolbar Dock、
 * MotionScheme 弹性动画、SegmentedListItem、ThemePickerListItem、ColorSchemePickerListItem、SliderListItem），
 * 将业务与文字全部替换为 Shaft / Ptilo 架构，并支持桌面端底部悬浮 Dock 与左侧边栏自由切换。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PtiloMainScreen(
    appTheme: String,
    seedColor: Color,
    blackTheme: Boolean,
    appLanguage: String,
    onThemeChange: (String) -> Unit,
    onSeedColorChange: (Color) -> Unit,
    onBlackThemeChange: (Boolean) -> Unit,
    onLanguageChange: (String) -> Unit,
    onSyncPersistedAppearance: (PtiloSettings) -> Unit,
    onExitApp: () -> Unit = {},
    authUseCases: AuthUseCases = koinInject(),
    pixivUseCases: PixivUseCases = koinInject(),
    downloadUseCases: DownloadAndTaskUseCases = koinInject(),
    settingsUseCases: SettingsUseCases = koinInject(),
    settingsRepository: SettingsRepository = koinInject(),
    shaftCacheSource: org.ptilo.infrastructure.storage.ShaftRecommendationCacheSource = koinInject(),
    statisticsUseCases: org.ptilo.core.application.statistics.StatisticsUseCases = koinInject()
) {
    val scope = rememberCoroutineScope()
    val motion = motionScheme
    val strings = LocalPtiloStrings.current

    var settings by remember { mutableStateOf(settingsRepository.load()) }
    val dockProfile = remember(settings) { settings.activeDockProfile }
    var activeTab by remember { mutableStateOf(dockProfile.initialTab()) }
    var meSubDest by remember { mutableStateOf(MeSubDestination.ROOT) }
    var quickBackTab by remember { mutableStateOf(PtiloTab.DISCOVER) }

    var authStatus by remember { mutableStateOf(authUseCases.status().data) }
    var accounts by remember { mutableStateOf(authUseCases.listAccounts().data.orEmpty()) }

    // 收藏结论按账号持久化；账号切换后重新载入，避免推荐历史显示上一个账号的收藏态。
    val activeAccountId = authStatus?.activeAccount?.userId
    val shelfState = rememberDiscoverShelfState(pixivUseCases, activeAccountId)
    LaunchedEffect(activeAccountId) { PtiloBookmarkStore.refresh(activeAccountId) }
    PtiloPanelServices(activeAccountId, settings, statisticsUseCases)

    val showRelatedWhenStarState by rememberUpdatedState(settings.showRelatedWhenStar)

    var showAuthDialog by remember { mutableStateOf(false) }
    var showPersonalProfile by remember { mutableStateOf(false) }
    var showFollowingUsers by remember { mutableStateOf(false) }

    val discoverState = remember(pixivUseCases) {
        PtiloDiscoverFeedState(
            initialChannel = resolveTabOrder(settings, PtiloTabGroups.DISCOVER_CHANNEL)
                .firstNotNullOfOrNull { key -> DiscoverChannel.entries.find { it.name == key } } ?: DiscoverChannel.RANKING,
            initialPeriod = resolveTabOrder(settings, PtiloTabGroups.RANKING_PERIOD)
                .firstNotNullOfOrNull { key -> RankingPeriod.entries.find { it.name == key } } ?: RankingPeriod.DAY,
            scope = scope, pixiv = pixivUseCases, shaftSource = shaftCacheSource,
            prefetch = { PtiloDesktopImageCache.prefetch(it.map { item -> item.previewUrl }, settings, maxCount = 16) }
        )
    }
    var discoverChannel by discoverState.channel
    var rankingPeriod by discoverState.period
    var discoverItems by discoverState.items
    val discoverNextCursor by discoverState.nextCursor
    val discoverLoading by discoverState.loading
    val discoverError by discoverState.error

    // 独立「收藏库」状态（与发现流彻底解耦，切换零重复请求）
    var librarySubTab by remember {
        val first = resolveTabOrder(settings, PtiloTabGroups.LIBRARY_SUB)
            .firstNotNullOfOrNull { key -> LibrarySubTab.entries.find { it.name == key } }
            ?: LibrarySubTab.BOOKMARKS
        mutableStateOf(first)
    }
    var libraryBookmarks by remember { mutableStateOf<List<IllustSummaryDto>>(emptyList()) }
    var libraryHistory by remember { mutableStateOf<List<IllustSummaryDto>>(emptyList()) }
    var libraryBookmarksLoaded by remember { mutableStateOf(false) }
    var libraryLoading by remember { mutableStateOf(false) }
    var libraryError by remember { mutableStateOf<String?>(null) }

    var searchMode by remember {
        val first = searchModeId(resolveTabOrder(settings, PtiloTabGroups.SEARCH_MODE).firstOrNull())
        mutableIntStateOf(first)
    }
    var novelSearch by remember(activeAccountId) { mutableStateOf<NovelFeedSource.Search?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var novelSort by remember { mutableStateOf(SearchSortType.DATE_DESC) }
    var searchFilterV3 by remember(activeAccountId) { mutableStateOf(defaultIllustSearchFilter(settings)) }
    var searchRequest by remember { mutableStateOf<Job?>(null) }
    var activePresetId by remember { mutableStateOf<String?>(null) }
    val collectionBinding = rememberPresetSearchBinding(settings, activeAccountId, activePresetId, commit = { settings = it; settingsRepository.save(it) })
    var presetFirstPage by remember { mutableStateOf<SearchPresetFirstPage?>(null) }
    var searchItems by remember { mutableStateOf<List<IllustSummaryDto>>(emptyList()) }
    var searchNextCursor by remember { mutableStateOf<String?>(null) }
    var userSearchItems by remember { mutableStateOf<List<UserSummaryDto>>(emptyList()) }
    var trendingTags by remember { mutableStateOf<List<TrendingTagDto>>(emptyList()) }
    var recommendRankingPreview by remember { mutableStateOf<List<IllustSummaryDto>>(emptyList()) }
    var searchLoading by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var searchOptions by remember(activeAccountId) { mutableStateOf<org.ptilo.core.domain.ShaftSearchOptionsResponse?>(null) }

    var selectedIllust by remember { mutableStateOf<IllustSummaryDto?>(null) }
    var selectedNovel by remember { mutableStateOf<NovelSummaryDto?>(null) }
    // 用户点握把条主动收起侧栏后保持收起，直到再次选择作品
    var detailSidebarClosed by remember { mutableStateOf(false) }
    LaunchedEffect(selectedIllust?.id) { selectedIllust?.let { selectedNovel = null; detailSidebarClosed = false; org.nsh07.pomodoro.ui.stats.PtiloStatsTracker.recordWorkView(it) } }
    LaunchedEffect(selectedNovel?.id) { selectedNovel?.let { selectedIllust = null; detailSidebarClosed = false } }
    var viewerIllust by remember { mutableStateOf<IllustSummaryDto?>(null) }
    var viewerPageUrls by remember { mutableStateOf<List<String>>(emptyList()) }
    var viewerInitialPage by remember { mutableIntStateOf(0) }
    val workspaceManager = remember(activeAccountId) { WorkspaceManager() }
    var artistTarget by remember { mutableStateOf<Pair<Long, String>?>(null) }
    // 打开整屏工作区即离开详情/看图浮层：它们 zIndex(20/24) 高于工作区(18)，不清会把移动端全屏气泡盖住。
    // 快速回顾等 SPECIAL_PANEL 不走此路径——在那种气泡上叠加详情是刻意设计。
    fun dismissFeedOverlays() { selectedIllust = null; selectedNovel = null; viewerIllust = null }
    fun openArtistWs(uid: Long, name: String) { if (uid > 0L) { dismissFeedOverlays(); workspaceManager.openArtist(uid, name, defaultPresentation = WorkspacePresentationState(DetailPresentationStyle.SIDE_PANEL, settings.detailSidebarSide, true)) } }
    fun openNovelWs(id: Long?, title: String = "", cover: String = "", page: Int? = null) { dismissFeedOverlays(); workspaceManager.openNovel(novelId = id, novelTitle = title, coverUrl = cover, accountId = activeAccountId, markerPage = page) }
    fun openSpecialPanelWs(kind: SpecialPanelKind, seedUsers: List<UserSummaryDto> = emptyList(), seedCursor: String? = null) { workspaceManager.openSpecialPanel(kind, singleInstance = settings.navigation.specialBubbleSingleInstance, seedUsers = seedUsers, seedCursor = seedCursor) }
    var seriesTarget by remember { mutableStateOf<Pair<Long, String>?>(null) }
    var showCardCustomize by remember { mutableStateOf(false) }
    var showDockCustomize by remember { mutableStateOf(false) }
    var tasks by remember { mutableStateOf(downloadUseCases.listTasks().data?.items.orEmpty()) }
    var diagnostics by remember { mutableStateOf<DiagnosticReportDto?>(null) }
    var diagLoading by remember { mutableStateOf(false) }
    var snackbarMessage by remember { mutableStateOf<String?>(null) }
    var showExitConfirmDialog by remember { mutableStateOf(false) }; var settingsHasSubPage by remember { mutableStateOf(false) }

    LaunchedEffect(discoverState) {
        PtiloBookmarkStore.bookmarkedEvents.collect { bookmarkedIllust ->
            discoverState.insertRelatedAfterBookmark(
                sourceIllust = bookmarkedIllust,
                enabled = showRelatedWhenStarState,
                limit = 8,
                onInserted = { insertedCount ->
                    if (insertedCount > 0) {
                        val title = bookmarkedIllust.title.ifBlank { "#${bookmarkedIllust.id}" }
                        snackbarMessage = "已根据《$title》插入 $insertedCount 张相关推荐"
                    }
                }
            )
        }
    }

    fun refreshAuth() {
        authStatus = authUseCases.status().data
        accounts = authUseCases.listAccounts().data.orEmpty()
        discoverState.resetAccount()
        selectedIllust = null; selectedNovel = null
        viewerIllust = null
        libraryBookmarksLoaded = false
    }
    fun loadLibraryHistory() {
        libraryHistory = mapBrowseHistoryToIllustSummaries(pixivUseCases.getBrowseHistory(limit = 60).data.orEmpty())
        PtiloDesktopImageCache.prefetch(libraryHistory.map { it.previewUrl }, settings, maxCount = 12)
    }
    fun loadLibrary(tab: LibrarySubTab = librarySubTab, forceRefresh: Boolean = false) {
        librarySubTab = tab
        if (tab == LibrarySubTab.HISTORY) {
            loadLibraryHistory()
            return
        }
        if (!forceRefresh && libraryBookmarksLoaded && libraryBookmarks.isNotEmpty()) return
        libraryLoading = true
        libraryError = null
        scope.launch {
            val resp = pixivUseCases.listBookmarks(limit = 40)
            if (resp.ok) {
                val list = resp.data?.items.orEmpty()
                libraryBookmarks = list
                libraryBookmarksLoaded = true
                PtiloDesktopImageCache.prefetch(list.map { it.previewUrl }, settings, maxCount = 16)
            } else {
                libraryError = resp.error?.message ?: "加载收藏夹失败"
            }
            libraryLoading = false
        }
    }

    fun loadDiscover(
        channel: DiscoverChannel = discoverChannel,
        period: RankingPeriod = rankingPeriod,
        append: Boolean = false,
        forceRefresh: Boolean = false
    ) {
        discoverState.load(channel, period, append, forceRefresh)
    }

    fun quickDownloadIllust(illust: IllustSummaryDto) {
        scope.launch {
            snackbarMessage = "开始下载 #${illust.id}..."
            val res = downloadUseCases.downloadIllustration(illust.id, executeNow = true)
            tasks = downloadUseCases.listTasks().data?.items.orEmpty()
            if (res.ok) { val f = res.data?.files?.firstOrNull(); org.nsh07.pomodoro.ui.stats.PtiloStatsTracker.recordDownloadCompleted(illust, f?.format.orEmpty(), res.data?.totalBytes ?: 0L) }
            snackbarMessage = if (res.ok) "已下载 #${illust.id}" else res.error?.message
        }
    }

    fun retryDownloadTasks(taskId: String?) {
        scope.launch {
            snackbarMessage = if (taskId == null) "正在重试全部失败任务..." else "正在重试下载..."
            val res = downloadUseCases.retryTask(taskId)
            tasks = downloadUseCases.listTasks().data?.items.orEmpty()
            snackbarMessage = if (res.ok) "已完成重试" else res.error?.message
        }
    }

    fun executeSearch(
        query: String = searchQuery,
        append: Boolean = false,
        presetIdToSync: String? = activePresetId,
        filterOverride: ShaftSearchFilterV3? = null
    ) {
        val trimmed = query.trim()
        if (append && (searchLoading || searchNextCursor == null)) return
        val mode = searchMode
        val effectiveFilter = filterOverride ?: searchFilterV3.withKeywordBucketFrom(trimmed)
        val word = if (mode == 0) shaftSearchKeyword(trimmed) else trimmed
        if (mode == 0) searchFilterV3 = effectiveFilter
        searchQuery = word
        searchRequest?.cancel()
        if (!append) {
            searchNextCursor = null
            presetFirstPage = null
        }
        searchLoading = false
        if (word.isBlank()) return
        if (!append) {
            org.nsh07.pomodoro.ui.stats.PtiloStatsTracker.recordSearch(word)
            val nextHist = (listOf(trimmed) + settings.searchHistory.filterNot { it == trimmed }).take(20)
            if (nextHist != settings.searchHistory) {
                val updated = settings.copy(search = settings.search.copy(searchHistory = nextHist))
                settings = updated
                settingsRepository.save(updated)
            }
        }
        if (mode == NOVEL_SEARCH_MODE) {
            novelSearch = NovelFeedSource.Search(word, compatibleNovelSort(novelSort))
            return
        }
        searchLoading = true
        searchError = null
        val cursorToUse = if (append) searchNextCursor else null
        searchRequest = scope.launch {
            if (mode == 1) {
                val resp = pixivUseCases.searchUsers(query = word, limit = 30)
                ensureActive()
                if (resp.ok) {
                    val users = resp.data?.items.orEmpty()
                    userSearchItems = users
                    PtiloDesktopImageCache.prefetch(users.map { it.avatarUrl }, settings, maxCount = 16)
                } else searchError = resp.error?.message ?: "搜索画师失败"
                searchNextCursor = null
            } else {
                val resp = pixivUseCases.searchIllustrationsV3(
                    query = word,
                    filter = effectiveFilter,
                    todayIso = java.time.LocalDate.now().toString(),
                    limit = SEARCH_PRESET_SNAPSHOT_LIMIT,
                    cursor = cursorToUse
                )
                ensureActive()
                if (resp.ok) {
                    val incoming = resp.data?.items.orEmpty()
                    val merged = if (append) (searchItems + incoming).distinctBy { it.id } else incoming
                    searchItems = merged
                    searchNextCursor = resp.data?.nextCursor
                    PtiloDesktopImageCache.prefetch(incoming.map { it.previewUrl }, settings, maxCount = 16)
                    if (!append && resp.data != null && activeAccountId == authStatus?.activeAccount?.userId) {
                        val firstPage = SearchPresetFirstPage(activeAccountId, word, effectiveFilter, incoming)
                        presetFirstPage = firstPage
                        if (presetIdToSync != null) {
                            val updated = syncPresetOnSearchSuccess(settings, presetIdToSync, firstPage)
                            if (updated != settings) {
                                settings = updated
                                settingsRepository.save(updated)
                            }
                        }
                    }
                } else {
                    searchError = resp.error?.message ?: "搜索失败"
                }
            }
            searchLoading = false
        }
    }

    val presetChecks = rememberSearchPresetChecks(
        pixivUseCases = pixivUseCases,
        inSearch = activeTab == PtiloTab.SEARCH,
        accountId = activeAccountId,
        presetCount = settings.searchPresets.size,
        collected = collectionBinding.summaries.keys,
        settings = { settings },
        commit = { settings = it; settingsRepository.save(it) },
        showMessage = { snackbarMessage = it }
    )

    LaunchedEffect(activeTab, activeAccountId) {
        if (activeTab == PtiloTab.SEARCH && activeAccountId != null && searchOptions == null) {
            searchOptions = pixivUseCases.getSearchOptions()
        }
    }

    LaunchedEffect(Unit) {
        if (activeTab == PtiloTab.LIBRARY) loadLibrary()

        val initialChannel = when (activeTab) {
            PtiloTab.RANKING -> DiscoverChannel.RANKING
            PtiloTab.FOLLOWING -> DiscoverChannel.FOLLOWING
            else -> DiscoverChannel.RECOMMENDED
        }
        loadDiscover(initialChannel, RankingPeriod.DAY)
        val tags = pixivUseCases.getTrendingTags().data.orEmpty()
        trendingTags = tags
        PtiloDesktopImageCache.prefetch(tags.map { it.previewUrl }, settings, maxCount = 16)
    }

    // 推荐页顶部的今日排行榜预览条按需拉取，避免每次启动都多一次请求
    LaunchedEffect(activeTab) {
        if (activeTab == PtiloTab.RECOMMEND && recommendRankingPreview.isEmpty()) {
            recommendRankingPreview = pixivUseCases.getRankingFeed(mode = "day", limit = 15).data?.items.orEmpty()
        }
    }

    val reader = remember(activeAccountId) { NovelReaderRouter() }
    val novelFeedStore = remember(pixivUseCases, activeAccountId) { NovelFeedStore(scope, pixivUseCases, activeAccountId) }
    val novelNavigation = NovelNavigation(pixivUseCases, activeAccountId, settings, novelFeedStore,
        selectNovel = { novel -> selectedIllust = null; selectedNovel = novel; detailSidebarClosed = false },
        open = { id, page -> val k = selectedNovel?.takeIf { it.id == id }; openNovelWs(id, k?.title.orEmpty(), k?.coverUrl.orEmpty(), page) },
        author = { id, name -> openArtistWs(id, name) },
        search = { tag -> activeTab = PtiloTab.SEARCH; searchMode = NOVEL_SEARCH_MODE; executeSearch(tag) },
        login = { showAuthDialog = true })

    fun openDownloadedWork(task: org.ptilo.core.contracts.DownloadTaskDto) {
        if (task.workType.equals("novel", ignoreCase = true)) {
            novelNavigation.selectNovel(task.toNovelFeedEntry().novel)
            scope.launch { pixivUseCases.getNovelDetail(task.workId).data?.let { novelNavigation.selectNovel(it) } }
        } else {
            selectedIllust = task.toIllustSummary()
            scope.launch { pixivUseCases.getIllustrationInfo(task.workId).data?.let { selectedIllust = it } }
        }
    }

    val feedMediaFilters = koinInject<PtiloStorageProvider>().feedMediaFilterRepository
    ProvidePtiloFeedLocals(novelNavigation, ::openArtistWs, feedMediaFilters = feedMediaFilters,
        updateFeedLayout = { destination, mode -> settings = destination.update(settings, mode); settingsRepository.save(settings) },
        updateTabOrder = { groupKey, newOrder -> settings = updateTabOrder(settings, groupKey, newOrder); settingsRepository.save(settings) },
        updateSettings = { updated -> settings = updated; settingsRepository.save(updated) }) {
    CompositionLocalProvider(LocalOpenRecommendedArtistsBubble provides { u, c -> openSpecialPanelWs(SpecialPanelKind.RECOMMENDED_ARTISTS, u, c) }) {
    ProvideExpressiveShapes(settings = settings) {
    val shapeProvider = LocalExpressiveShapeProvider.current
    var tabSwitchInitialized by remember { mutableStateOf(false) }
    LaunchedEffect(activeTab) {
        if (tabSwitchInitialized) {
            shapeProvider.onTabSwitched()
        } else {
            tabSwitchInitialized = true
        }
    }
    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(topBarColors.containerColor)) {
        // Material 3 三档响应式断点：手机 (< 600dp) / 平板 (600..1024dp) / 桌面 (>= 1024dp)
        val windowTier = PtiloWindowTier.fromWidth(maxWidth)
        val isPhone = windowTier == PtiloWindowTier.PHONE
        val isTablet = windowTier == PtiloWindowTier.TABLET
        val isDesktop = windowTier == PtiloWindowTier.DESKTOP

        val effectiveSidebar = dockProfile.styleAt(windowTier) == DockStyle.SIDE_RAIL
        val visibleTabs = remember(dockProfile) { dockProfile.visibleTabs() }
        val animatedNavInset = animateSidebarInset(effectiveSidebar, dockProfile.sidebarExpanded, isTablet, motion.defaultSpatialSpec())

        fun handleSelectTab(tab: PtiloTab) {
            workspaceManager.collapseToFeed()
            val reselectMe = tab == PtiloTab.ME && activeTab == PtiloTab.ME
            activeTab = tab
            if (reselectMe) meSubDest = MeSubDestination.ROOT
            when (tab) {
                PtiloTab.RECOMMEND -> loadDiscover(DiscoverChannel.RECOMMENDED, rankingPeriod)
                PtiloTab.DISCOVER -> Unit
                PtiloTab.RANKING -> loadDiscover(DiscoverChannel.RANKING, rankingPeriod)
                PtiloTab.FOLLOWING -> loadDiscover(DiscoverChannel.FOLLOWING, rankingPeriod)
                PtiloTab.DOWNLOADS -> tasks = downloadUseCases.listTasks().data?.items.orEmpty()
                PtiloTab.LIBRARY -> loadLibrary(librarySubTab)
                else -> Unit
            }
        }

        val isFeedTab = activeTab == PtiloTab.RECOMMEND || activeTab == PtiloTab.DISCOVER || activeTab == PtiloTab.RANKING || activeTab == PtiloTab.FOLLOWING
        val isMeLibrary = activeTab == PtiloTab.ME && meSubDest == MeSubDestination.LIBRARY
        val isQuickReviewTab = activeTab == PtiloTab.QUICK_REVIEW || (activeTab == PtiloTab.ME && meSubDest == MeSubDestination.QUICK_REVIEW)
        val isDownloadsTab = activeTab == PtiloTab.DOWNLOADS || (activeTab == PtiloTab.ME && meSubDest == MeSubDestination.DOWNLOADS)
        val isQuickReviewBubbleFocused = workspaceManager.isWorkspaceFocused &&
            workspaceManager.activeWorkspace?.specialPanelKind == SpecialPanelKind.QUICK_REVIEW
        val detailTabActive = isFeedTab || activeTab == PtiloTab.SEARCH || activeTab == PtiloTab.LIBRARY || isMeLibrary || isQuickReviewTab || isDownloadsTab || isQuickReviewBubbleFocused
        val showIllustDetail = (selectedIllust != null || selectedNovel != null) && detailTabActive
        val effectiveDetailStyle = if (isPhone) DetailPresentationStyle.FLOATING_CENTER else settings.detailPresentationStyle
        val showDetailPlaceholder = !isPhone && selectedIllust == null && selectedNovel == null && detailTabActive && !detailSidebarClosed &&
            settings.detailSidebarPinned && settings.detailSidebarPlaceholderEnabled && effectiveDetailStyle == DetailPresentationStyle.SIDE_PANEL
        val showModalDetail = showIllustDetail && (effectiveDetailStyle != DetailPresentationStyle.SIDE_PANEL || !settings.detailSidebarPinned)
        val showDockedSidebar = (showIllustDetail || showDetailPlaceholder) && settings.detailSidebarPinned
        val showPinnedLeft = showDockedSidebar && effectiveDetailStyle == DetailPresentationStyle.SIDE_PANEL && settings.detailSidebarSide == DetailSidebarSide.LEFT
        val showPinnedRight = showDockedSidebar && effectiveDetailStyle == DetailPresentationStyle.SIDE_PANEL && settings.detailSidebarSide == DetailSidebarSide.RIGHT
        val detailSpotlightContext = resolveDetailSpotlightContext(activeTab, discoverChannel, isQuickReviewTab, isQuickReviewBubbleFocused, isMeLibrary, isDownloadsTab)

        fun persistDetailSidebarWidth(widthDp: Int) {
            val updated = settings.copy(artworkDetail = settings.artworkDetail.copy(detailSidebarWidthDp = widthDp))
            settings = updated; settingsRepository.save(updated)
        }

        @Composable
        fun renderInspector(presentationStyle: DetailPresentationStyle, isWideOverlay: Boolean, inspectorPadding: Dp = 16.dp) {
            DetailInspectorHost(
                illust = selectedIllust, novel = selectedNovel, settings = settings, pixivUseCases = pixivUseCases,
                presentationStyle = presentationStyle, isPhone = isPhone, isWideOverlay = isWideOverlay, bottomPadding = inspectorPadding,
                onChangeStyle = { style, side -> val u = settings.copy(artworkDetail = settings.artworkDetail.copy(detailPresentationStyle = style, detailSidebarSide = side)); settings = u; settingsRepository.save(u) },
                onToggleSidebarPinned = { pinned -> val u = settings.copy(artworkDetail = settings.artworkDetail.copy(detailSidebarPinned = pinned)); settings = u; settingsRepository.save(u) },
                onChangeSidebarWidth = ::persistDetailSidebarWidth,
                onUpdateSettings = { updated -> settings = updated; settingsRepository.save(updated) },
                onClose = { selectedIllust = null; selectedNovel = null },
                onOpenArtist = { illust -> openArtistWs(illust.authorId, illust.authorName) },
                onOpenSeries = { sid, title -> seriesTarget = sid to title },
                onSelectRelated = { selectedIllust = it },
                onOpenViewer = { illust, pages, initial -> settings.rememberSocialImagePage(illust.id, initial); viewerPageUrls = pages.ifEmpty { listOf(illust.previewUrl) }; viewerInitialPage = initial; viewerIllust = illust },
                onTagClick = { tag -> if (presentationStyle != DetailPresentationStyle.SIDE_PANEL) { selectedIllust = null; selectedNovel = null }; activeTab = PtiloTab.SEARCH; searchMode = 0; executeSearch(tag) },
                onBookmarkUpdated = { toggled -> selectedIllust = toggled; discoverItems = discoverItems.map { if (it.id == toggled.id) toggled else it }; searchItems = searchItems.map { if (it.id == toggled.id) toggled else it } },
                onDownloadRequested = ::quickDownloadIllust,
                onStartReadingNovel = { novel -> openNovelWs(novel.id, novel.title, novel.coverUrl) },
                onOpenNovelAuthor = { uid, name -> openArtistWs(uid, name) },
                onNovelTagClick = { tag -> if (presentationStyle != DetailPresentationStyle.SIDE_PANEL) { selectedIllust = null; selectedNovel = null }; activeTab = PtiloTab.SEARCH; searchMode = NOVEL_SEARCH_MODE; executeSearch(tag) },
                onNovelBookmarkUpdated = { toggled -> selectedNovel = toggled; novelFeedStore.updateBookmark(toggled.id, toggled.isBookmarked) },
                onMessage = { snackbarMessage = it }, onRequireAuth = { showAuthDialog = true }, onCollapsePlaceholder = { detailSidebarClosed = true },
                spotlightContext = detailSpotlightContext
            )
        }

        var topBarToolsExpanded by remember { mutableStateOf(false) }
        Box(modifier = Modifier.fillMaxSize()) {
            val isInMeSub = activeTab == PtiloTab.ME && meSubDest != MeSubDestination.ROOT
            val isInQuickTopBarPage = (activeTab == PtiloTab.SEARCH || activeTab == PtiloTab.QUICK_REVIEW || activeTab == PtiloTab.DOWNLOADS) && activeTab !in visibleTabs
            val hideTopBar = activeTab == PtiloTab.SETTINGS || (activeTab == PtiloTab.ME && meSubDest == MeSubDestination.SETTINGS)
            val activeDownloadCount = tasks.count { it.state == "QUEUED" || it.state == "RUNNING" }
            val useMobileCollapsibleTopBar = isPhone && settings.topBarHideOnScroll && !hideTopBar
            val mobileTopBarScrollState = rememberPtiloMobileTopBarScrollState(enabled = useMobileCollapsibleTopBar)
            LaunchedEffect(activeTab, meSubDest) { mobileTopBarScrollState.reset(); topBarToolsExpanded = false }
            val openTopBarSearch = { if (activeTab != PtiloTab.SEARCH) quickBackTab = activeTab; activeTab = PtiloTab.SEARCH }
            val openTopBarQuickReview: () -> Unit = { if (settings.navigation.specialPanelBubblesEnabled && settings.navigation.quickReviewInBubble) { workspaceManager.openSpecialPanel(SpecialPanelKind.QUICK_REVIEW) } else { if (activeTab != PtiloTab.QUICK_REVIEW) quickBackTab = activeTab; activeTab = PtiloTab.QUICK_REVIEW } }
            val openTopBarDownloads = { if (activeTab != PtiloTab.DOWNLOADS) quickBackTab = activeTab; tasks = downloadUseCases.listTasks().data?.items.orEmpty(); activeTab = PtiloTab.DOWNLOADS }
            val openTopBarSettings = { if (activeTab != PtiloTab.SETTINGS) quickBackTab = activeTab; activeTab = PtiloTab.SETTINGS }
            val openTopBarAccount = { if (authStatus?.authenticated == true && authStatus?.activeAccount != null) showPersonalProfile = true else showAuthDialog = true }
            val quickSync = rememberPtiloQuickSyncController(activeAccountId, settings, { settings = it; settingsRepository.save(it) }, { snackbarMessage = it })
            val collapsedTopBarActions = if (useMobileCollapsibleTopBar) buildCollapsedTopBarActions(activeTab, settings, activeDownloadCount, authStatus, openTopBarSearch, openTopBarQuickReview, openTopBarDownloads, openTopBarSettings, openTopBarAccount, quickSync.isSyncing, quickSync.triggerSync) { mobileTopBarScrollState.expand() } else null
            val renderMainTopBar: @Composable (Boolean) -> Unit = { applyStatusBars ->
                PtiloMainTopBarSlot(
                    activeTab = activeTab, meSubDest = meSubDest, isInMeSub = isInMeSub, isInQuickTopBarPage = isInQuickTopBarPage,
                    applyStatusBars = applyStatusBars, settings = settings, dockProfile = dockProfile, windowTier = windowTier,
                    effectiveSidebar = effectiveSidebar, authStatus = authStatus, snackbarMessage = snackbarMessage,
                    searchQuery = searchQuery, activeDownloadCount = activeDownloadCount, quickSync = quickSync,
                    workspaceManager = workspaceManager,
                    onBack = { if (isInMeSub) meSubDest = MeSubDestination.ROOT else if (isInQuickTopBarPage) activeTab = quickBackTab },
                    onSearchQueryChange = { searchQuery = it; activePresetId = null },
                    onSubmitSearch = { q -> openTopBarSearch(); executeSearch(q, append = false) },
                    onOpenSearchPage = openTopBarSearch, onOpenQuickReview = openTopBarQuickReview,
                    onOpenDownloads = openTopBarDownloads, onOpenSettings = openTopBarSettings, onAccountClick = openTopBarAccount,
                )
            }
            Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                containerColor = topBarColors.containerColor,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = animatedNavInset)
                    .then(if (useMobileCollapsibleTopBar) Modifier.nestedScroll(mobileTopBarScrollState.nestedScrollConnection) else Modifier),
                topBar = { if (!hideTopBar && !useMobileCollapsibleTopBar) renderMainTopBar(true) },
                bottomBar = {
                    val hideDockForBubbleBar = workspaceManager.workspaces.isNotEmpty() && workspaceManager.barState == BubbleBarVisualState.EXPANDED
                    if (!effectiveSidebar && !hideDockForBubbleBar && !showModalDetail) {
                        PtiloBottomDockBar(
                            visibleTabs = visibleTabs, activeTab = activeTab, settings = settings, windowTier = windowTier, onTabSelect = ::handleSelectTab,
                            workspaceSlot = if (dockProfile.bubblesInBottomDock(isPhone) && workspaceManager.workspaces.isNotEmpty()) ({ PtiloBottomBarWorkspaceChip(workspaceManager, settings) }) else null
                        )
                    }
                }
            ) { contentPadding ->
                val scaffoldBody: @Composable () -> Unit = {
                Box(modifier = Modifier.fillMaxSize().padding(top = if (useMobileCollapsibleTopBar) 0.dp else contentPadding.calculateTopPadding())) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        // 左侧栏 Pin 样式。切到不承载详情页的 Tab（如「我的」首页）时，
                        // 侧栏必须当帧让出宽度：否则淡出动画期间内容区仍按窄宽排版，
                        // 动画结束后再突然撑满，视觉上就是先卡一下、再跳回全宽。
                        if (detailTabActive) {
                            AnimatedVisibility(
                                visible = showPinnedLeft,
                                enter = fadeIn(motion.fastEffectsSpec()) + slideInHorizontally(motion.defaultSpatialSpec()) { -it },
                                exit = fadeOut(motion.fastEffectsSpec()) + slideOutHorizontally(motion.defaultSpatialSpec()) { -it }
                            ) {
                                renderInspector(DetailPresentationStyle.SIDE_PANEL, isWideOverlay = false, inspectorPadding = contentPadding.calculateBottomPadding() + 16.dp)
                            }
                        }

                        PtiloHomeTabContent(activeTab, Modifier.weight(1f).fillMaxHeight()) { tab ->
                                val renderSettingsPage: @Composable () -> Unit = {
                                    val settingsBack: (() -> Unit)? = when {
                                        activeTab == PtiloTab.ME && meSubDest == MeSubDestination.SETTINGS -> ({ meSubDest = MeSubDestination.ROOT })
                                        activeTab == PtiloTab.SETTINGS && PtiloTab.SETTINGS !in visibleTabs -> ({ activeTab = quickBackTab })
                                        else -> null
                                    }
                                    PtiloSettingsScreen(
                                        settings = settings,
                                        diagnostics = diagnostics,
                                        diagLoading = diagLoading,
                                        appTheme = appTheme,
                                        seedColor = seedColor,
                                        blackTheme = blackTheme,
                                        appLanguage = appLanguage,
                                        windowTier = windowTier,
                                        bottomPadding = contentPadding.calculateBottomPadding() + 24.dp,
                                        onBack = settingsBack,
                                        onThemeChange = onThemeChange,
                                        onSeedColorChange = onSeedColorChange,
                                        onBlackThemeChange = onBlackThemeChange,
                                        onLanguageChange = onLanguageChange,
                                        onUpdateSettings = { updated ->
                                            settings = updated
                                            settingsRepository.save(updated)
                                            onSyncPersistedAppearance(updated)
                                            snackbarMessage = strings.settingsSaved
                                        },
                                        onOpenDockCustomize = { showDockCustomize = true },
                                        onOpenCardCustomize = { showCardCustomize = true },
                                        onRunDiagnostics = {
                                            diagLoading = true
                                            scope.launch {
                                                diagnostics = settingsUseCases.runDiagnostics().data
                                                diagLoading = false
                                            }
                                        },
                                        onExportJson = { settingsUseCases.exportJson(includeAccount = settings.syncIncludeAccount).data?.get("json").orEmpty() },
                                        onImportJson = { raw ->
                                            val res = settingsUseCases.importJson(raw)
                                            if (res.ok) {
                                                val reloaded = settingsRepository.load()
                                                settings = reloaded
                                                onSyncPersistedAppearance(reloaded)
                                                snackbarMessage = strings.restoreFileSuccess
                                                if ((res.data?.get("restoredAccount") ?: 0) > 0) refreshAuth()
                                            }
                                            res.ok
                                        },
                                        onAccountRestored = { refreshAuth() }, onSubPageActiveChange = { settingsHasSubPage = it }
                                    )
                                }

                                when (tab) {
                                    PtiloTab.RECOMMEND -> RecommendTabHost(
                                        rankingPreviewItems = recommendRankingPreview,
                                        recommendedItems = if (discoverChannel == DiscoverChannel.RECOMMENDED) discoverItems else emptyList(),
                                        trendingTags = trendingTags,
                                        hasMore = discoverChannel == DiscoverChannel.RECOMMENDED && discoverNextCursor != null,
                                        selectedId = selectedIllust?.id,
                                        settings = settings,
                                        windowTier = windowTier,
                                        isLoading = discoverLoading,
                                        error = discoverError,
                                        isLoggedIn = authStatus?.authenticated == true,
                                        bottomPadding = contentPadding.calculateBottomPadding() + 24.dp,
                                        pixivUseCases = pixivUseCases,
                                        onRefreshRecommended = {
                                            shapeProvider.onFeedRefreshed()
                                            loadDiscover(DiscoverChannel.RECOMMENDED, rankingPeriod, append = false, forceRefresh = true)
                                            scope.launch {
                                                recommendRankingPreview = pixivUseCases.getRankingFeed(mode = "day", limit = 15).data?.items.orEmpty()
                                            }
                                        },
                                        onLoadMoreRecommended = { loadDiscover(DiscoverChannel.RECOMMENDED, rankingPeriod, append = true) },
                                        onOpenLogin = { showAuthDialog = true },
                                        onOpenFullRanking = {
                                            activeTab = PtiloTab.RANKING
                                            loadDiscover(DiscoverChannel.RANKING, rankingPeriod, append = false)
                                        },
                                        onSelectIllust = { selectedIllust = it },
                                        onQuickDownload = ::quickDownloadIllust,
                                        onSelectTagSearch = { tag ->
                                            activeTab = PtiloTab.SEARCH
                                            searchMode = 0
                                            executeSearch(tag)
                                        }
                                    )

                                    PtiloTab.DISCOVER, PtiloTab.RANKING, PtiloTab.FOLLOWING -> DiscoverTabHost(
                                        tab = tab, shelfState = shelfState, restrict = discoverState.restrict.value,
                                        onSelectRestrict = { discoverState.load(DiscoverChannel.FOLLOWING, rankingPeriod, restrict = it) },
                                        channel = discoverChannel,
                                        period = rankingPeriod,
                                        items = discoverItems,
                                        hasMore = discoverNextCursor != null,
                                        selectedId = selectedIllust?.id,
                                        settings = settings,
                                        windowTier = windowTier,
                                        isLoading = discoverLoading,
                                        error = discoverError,
                                        isLoggedIn = authStatus?.authenticated == true,
                                        bottomPadding = contentPadding.calculateBottomPadding() + 24.dp,
                                        onSelectChannel = { loadDiscover(channel = it, rankingPeriod, append = false) },
                                        onSelectPeriod = { loadDiscover(discoverChannel, period = it, append = false) },
                                        onRefresh = {
                                            shapeProvider.onFeedRefreshed()
                                            loadDiscover(discoverChannel, rankingPeriod, append = false, forceRefresh = true)
                                        },
                                        onLoadMore = { loadDiscover(discoverChannel, rankingPeriod, append = true) },
                                        onOpenLogin = { showAuthDialog = true },
                                        onOpenPictureSearch = { activeTab = PtiloTab.SEARCH; searchMode = 0 },
                                        onSearchPictureTag = { tag -> activeTab = PtiloTab.SEARCH; searchMode = 0; executeSearch(tag) },
                                        onSelectIllust = { selectedIllust = it },
                                        onQuickDownload = ::quickDownloadIllust
                                    )

                                    PtiloTab.SEARCH -> SearchPage(
                                        presetCollection = collectionBinding,
                                        mode = searchMode,
                                        novelSearch = novelSearch,
                                        query = searchQuery,
                                        sort = novelSort,
                                        items = searchItems,
                                        userItems = userSearchItems,
                                        trendingTags = trendingTags,
                                        hasMore = searchMode == 0 && searchNextCursor != null,
                                        selectedId = selectedIllust?.id,
                                        settings = settings,
                                        windowTier = windowTier,
                                        isLoading = searchLoading,
                                        checkingPresets = presetChecks.running,
                                        error = searchError,
                                        bottomPadding = contentPadding.calculateBottomPadding() + 24.dp,
                                        onModeChange = { next ->
                                            searchMode = next
                                            if (searchQuery.isNotBlank()) executeSearch(searchQuery, append = false)
                                        },
                                        onQueryChange = { searchQuery = it; activePresetId = null; if (it.isBlank()) novelSearch = null },
                                        onSearch = { executeSearch(it, append = false) },
                                        onTogglePinQuery = { q ->
                                            val nextPinned = if (q in settings.pinnedSearches) settings.pinnedSearches - q else (listOf(q) + settings.pinnedSearches).take(16)
                                            settings = settings.copy(search = settings.search.copy(pinnedSearches = nextPinned)).also(settingsRepository::save)
                                        },
                                        onClearSearchHistory = {
                                            settings = settings.copy(search = settings.search.copy(searchHistory = emptyList())).also(settingsRepository::save)
                                        },
                                        onRemoveSearchHistoryItem = { item ->
                                            settings = settings.copy(search = settings.search.copy(searchHistory = settings.searchHistory.filterNot { it == item })).also(settingsRepository::save)
                                        },
                                        onLoadMore = { executeSearch(searchQuery, append = true) },
                                        onSortChange = { novelSort = it; executeSearch() },
                                        onSavePreset = { presetName, autoCheck ->
                                            val savedFilter = searchFilterV3.withKeywordBucketFrom(searchQuery)
                                            val (updated, newPreset) = addSearchPresetToSettings(
                                                settings, presetName, searchQuery, savedFilter,
                                                presetFirstPage?.itemsFor(activeAccountId, searchQuery, savedFilter), autoCheck
                                            )
                                            settings = updated; settingsRepository.save(updated); PresetCollectionPlatform.settingsChanged()
                                            activePresetId = newPreset.id; snackbarMessage = "已保存搜索预设「$presetName」"
                                        },
                                        onOverwritePresetWithCurrent = { target ->
                                            val savedFilter = searchFilterV3.withKeywordBucketFrom(searchQuery)
                                            updateSearchPresetInSettings(
                                                settings, target.id, target.name, searchQuery, savedFilter, target.autoCheckEnabled,
                                                presetFirstPage?.itemsFor(activeAccountId, searchQuery, savedFilter)
                                            )?.let { (updated, updatedPreset) ->
                                                settings = updated; settingsRepository.save(updated); PresetCollectionPlatform.settingsChanged()
                                                activePresetId = updatedPreset.id; snackbarMessage = "已将当前条件更新到预设「${updatedPreset.name}」"
                                            }
                                        },
                                        onUpdatePreset = { presetId, name, presetQuery, filter, autoCheck ->
                                            val savedFilter = filter.withKeywordBucketFrom(presetQuery)
                                            updateSearchPresetInSettings(
                                                settings, presetId, name, presetQuery, savedFilter, autoCheck,
                                                presetFirstPage?.itemsFor(activeAccountId, presetQuery, savedFilter)
                                            )?.let { (updated, updatedPreset) ->
                                                settings = updated; settingsRepository.save(updated); PresetCollectionPlatform.settingsChanged()
                                                if (activePresetId == presetId) { searchQuery = updatedPreset.query; searchFilterV3 = savedFilter }
                                                snackbarMessage = "已更新搜索预设「${updatedPreset.name}」"
                                            }
                                        },
                                        onApplyPreset = { preset ->
                                            searchMode = 0; activePresetId = preset.id
                                            executeSearch(query = preset.query, filterOverride = filterFromSearchPreset(preset))
                                        },
                                        onDeletePreset = { presetId ->
                                            settings = deleteSearchPresetFromSettings(settings, presetId).also(settingsRepository::save)
                                            PresetCollectionPlatform.settingsChanged()
                                            if (activePresetId == presetId) activePresetId = null
                                            snackbarMessage = "已删除搜索预设"
                                        },
                                        onTogglePresetAutoCheck = { presetId ->
                                            settings = toggleSearchPresetAutoCheckInSettings(settings, presetId).also(settingsRepository::save)
                                        },
                                        onCheckPresetsNow = { presetChecks.run(true) },
                                        onOpenLogin = { showAuthDialog = true },
                                        onSelectIllust = { selectedIllust = it },
                                        onOpenArtist = { user -> openArtistWs(user.id, user.name) },
                                        onQuickDownload = ::quickDownloadIllust,
                                        filterV3 = searchFilterV3,
                                        searchOptions = searchOptions,
                                        isPremium = authStatus?.activeAccount?.isPremium == true,
                                        onFilterV3Change = { next ->
                                            activePresetId = null
                                            executeSearch(filterOverride = next)
                                        }
                                    )

                                    PtiloTab.LIBRARY -> PtiloLibraryPage(
                                        subTab = librarySubTab,
                                        bookmarkItems = libraryBookmarks,
                                        historyItems = libraryHistory,
                                        selectedId = selectedIllust?.id,
                                        settings = settings,
                                        windowTier = windowTier,
                                        isLoading = libraryLoading,
                                        error = libraryError,
                                        isLoggedIn = authStatus?.authenticated == true,
                                        bottomPadding = contentPadding.calculateBottomPadding() + 24.dp,
                                        accountId = authStatus?.activeAccount?.userId,
                                        pixivUseCases = pixivUseCases,
                                        shaftSource = shaftCacheSource,
                                        onUpdateSettings = { updated ->
                                            settings = updated
                                            settingsRepository.save(updated)
                                        },
                                        onSelectSubTab = { loadLibrary(it) },
                                        onRefresh = {
                                            shapeProvider.onFeedRefreshed()
                                            loadLibrary(librarySubTab, forceRefresh = true)
                                        },
                                        onClearHistory = {
                                            pixivUseCases.clearBrowseHistory()
                                            libraryHistory = emptyList()
                                            snackbarMessage = "已清空浏览历史"
                                        },
                                        onOpenLogin = { showAuthDialog = true },
                                        onOpenPersonalProfile = { showPersonalProfile = true },
                                        onOpenFollowingUsers = { showFollowingUsers = true },
                                        onSelectIllust = { selectedIllust = it },
                                        onQuickDownload = ::quickDownloadIllust
                                    )

                                    PtiloTab.DOWNLOADS -> DownloadsPage(
                                        tasks = tasks,
                                        settings = settings,
                                        bottomPadding = contentPadding.calculateBottomPadding() + 24.dp,
                                        onRefresh = { tasks = downloadUseCases.listTasks().data?.items.orEmpty() },
                                        onCancel = {
                                            downloadUseCases.cancelTask(it)
                                            tasks = downloadUseCases.listTasks().data?.items.orEmpty()
                                        },
                                        onOpenFolder = {
                                            val fs = defaultPlatformFileSystem()
                                            val dirPath = fs.ensureDirectory(settings.desktopDownloadDir.ifBlank { fs.defaultDownloadsDir() })
                                            if (!openPtiloLocalDirectory(dirPath)) snackbarMessage = "下载目录：$dirPath"
                                        },
                                        windowTier = windowTier,
                                        selectedIllustId = selectedIllust?.id,
                                        onRetry = ::retryDownloadTasks,
                                        onOpenIllust = ::openDownloadedWork,
                                        onOpenNovel = ::openDownloadedWork
                                    )

                                    PtiloTab.QUICK_REVIEW -> PtiloQuickReviewRoute(activeAccountId, settings, windowTier, selectedIllust?.id, contentPadding.calculateBottomPadding() + 24.dp, pixivUseCases, { selectedIllust = it }, ::quickDownloadIllust, onShowMessage = { snackbarMessage = it }, onUpdateSettings = { updated -> settings = updated; settingsRepository.save(updated) })
                                    PtiloTab.STATS -> org.nsh07.pomodoro.ui.stats.PtiloStatisticsPage(
                                        accountId = activeAccountId,
                                        windowTier = windowTier,
                                        bottomPadding = contentPadding.calculateBottomPadding() + 24.dp,
                                        onSearchTag = { tag -> activeTab = PtiloTab.SEARCH; searchMode = 0; executeSearch(tag) },
                                        onShowMessage = { snackbarMessage = it }
                                    )

                                    PtiloTab.ME -> PtiloMeHostView(
                                        subDest = meSubDest,
                                        authStatus = authStatus,
                                        settings = settings,
                                        windowTier = windowTier,
                                        librarySubTab = librarySubTab,
                                        bookmarkItems = libraryBookmarks,
                                        historyItems = libraryHistory,
                                        tasks = tasks,
                                        selectedIllustId = selectedIllust?.id,
                                        libraryLoading = libraryLoading,
                                        libraryError = libraryError,
                                        bottomPadding = contentPadding.calculateBottomPadding() + 24.dp,
                                        pixivUseCases = pixivUseCases,
                                        shaftCacheSource = shaftCacheSource,
                                        onOpenAuth = { showAuthDialog = true },
                                        onOpenPersonalProfile = { showPersonalProfile = true },
                                        onOpenFollowingUsers = { showFollowingUsers = true },
                                        onNavigateSub = { dest ->
                                            if (dest == MeSubDestination.QUICK_REVIEW && settings.navigation.specialPanelBubblesEnabled && settings.navigation.quickReviewInBubble) workspaceManager.openSpecialPanel(SpecialPanelKind.QUICK_REVIEW)
                                            else { meSubDest = dest; if (dest == MeSubDestination.LIBRARY) loadLibrary(librarySubTab) else if (dest == MeSubDestination.DOWNLOADS) tasks = downloadUseCases.listTasks().data?.items.orEmpty() }
                                        },
                                        onOpenCardCustomize = { showCardCustomize = true },
                                        onOpenDockCustomize = { showDockCustomize = true },
                                        onSelectLibrarySubTab = { loadLibrary(it) },
                                        onRefreshLibrary = {
                                            shapeProvider.onFeedRefreshed()
                                            loadLibrary(librarySubTab, forceRefresh = true)
                                        },
                                        onClearHistory = {
                                            pixivUseCases.clearBrowseHistory()
                                            libraryHistory = emptyList()
                                            snackbarMessage = "已清空浏览历史"
                                        },
                                        onSelectIllust = { selectedIllust = it },
                                        onQuickDownload = ::quickDownloadIllust,
                                        onUpdateSettings = { updated ->
                                            val appearanceChanged = updated.appearance != settings.appearance
                                            settings = updated
                                            settingsRepository.save(updated)
                                            if (appearanceChanged) onSyncPersistedAppearance(updated)
                                        },
                                        onShowMessage = { snackbarMessage = it },
                                        onRefreshTasks = { tasks = downloadUseCases.listTasks().data?.items.orEmpty() },
                                        onCancelTask = {
                                            downloadUseCases.cancelTask(it)
                                            tasks = downloadUseCases.listTasks().data?.items.orEmpty()
                                        },
                                        onRetryTask = ::retryDownloadTasks,
                                        onOpenDownloadedWork = ::openDownloadedWork,
                                        onOpenDownloadFolder = {
                                            val fs = defaultPlatformFileSystem()
                                            val dirPath = fs.ensureDirectory(settings.desktopDownloadDir.ifBlank { fs.defaultDownloadsDir() })
                                            if (!openPtiloLocalDirectory(dirPath)) snackbarMessage = "下载目录：$dirPath"
                                        },
                                        renderSettingsPage = renderSettingsPage
                                    )

                                    PtiloTab.SETTINGS -> renderSettingsPage()
                                }
                        }

                        if (detailTabActive) {
                            AnimatedVisibility(
                                visible = showPinnedRight,
                                enter = fadeIn(motion.fastEffectsSpec()) + slideInHorizontally(motion.defaultSpatialSpec()) { it },
                                exit = fadeOut(motion.fastEffectsSpec()) + slideOutHorizontally(motion.defaultSpatialSpec()) { it }
                            ) {
                                renderInspector(DetailPresentationStyle.SIDE_PANEL, isWideOverlay = false, inspectorPadding = contentPadding.calculateBottomPadding() + 16.dp)
                            }
                        }
                    }

                    }
                }
                if (useMobileCollapsibleTopBar) PtiloMobileCollapsibleTopBarContainer(mobileTopBarScrollState, topBarColors.containerColor, { renderMainTopBar(false) }) { scaffoldBody() } else scaffoldBody()
                }
                if (effectiveSidebar) {
                    PtiloSidebarOverlay(
                        settings = settings, dockProfile = dockProfile, windowTier = windowTier,
                        visibleTabs = visibleTabs, activeTab = activeTab, workspaceManager = workspaceManager,
                        onSettingsChange = { settings = it },
                        onSaveSettings = { settingsRepository.save(it) },
                        onTabSelect = ::handleSelectTab,
                        onOpenDockCustomize = { showDockCustomize = true },
                        activeDownloadCount = activeDownloadCount,
                        isSyncing = quickSync.isSyncing,
                        onTriggerSync = quickSync.triggerSync,
                        onOpenQuickReview = openTopBarQuickReview,
                        onOpenDownloads = openTopBarDownloads,
                        onOpenSettings = openTopBarSettings,
                    )
                }
                // 详情与工作区必须同级：zIndex(20) 只能在同一父布局内盖住工作区(18)，否则快速回顾点作品只高亮卡片。
                PtiloMainDetailLayer(
                    showIllustDetail = showIllustDetail, effectiveDetailStyle = effectiveDetailStyle, isPhone = isPhone,
                    windowTier = windowTier, motion = motion, settings = settings, selectedIllust = selectedIllust, selectedNovel = selectedNovel,
                    artistTarget = artistTarget, seriesTarget = seriesTarget, showCardCustomize = showCardCustomize, showDockCustomize = showDockCustomize,
                    showPersonalProfile = showPersonalProfile, showFollowingUsers = showFollowingUsers, showAuthDialog = showAuthDialog,
                    authStatus = authStatus, accounts = accounts, pixivUseCases = pixivUseCases, downloadUseCases = downloadUseCases,
                    authUseCases = authUseCases, bottomPadding = 16.dp,
                    onUpdateSettings = { updated -> settings = updated; settingsRepository.save(updated) },
                    onSelectIllust = { selectedIllust = it }, onClearSelectedIllust = { selectedIllust = null; selectedNovel = null },
                    onShowMessage = { snackbarMessage = it },
                    onOpenArtist = { target -> openArtistWs(target.authorId, target.authorName) },
                    onOpenSeries = { sid, title -> seriesTarget = sid to title }, onSelectRelated = { selectedIllust = it },
                    onOpenViewer = { target, pages, initial -> settings.rememberSocialImagePage(target.id, initial); viewerPageUrls = pages.ifEmpty { listOf(target.previewUrl) }; viewerInitialPage = initial; viewerIllust = target }, onSearchTag = { tag -> activeTab = PtiloTab.SEARCH; searchMode = 0; executeSearch(tag) },
                    onBookmarkUpdated = { toggled -> selectedIllust = toggled; discoverItems = discoverItems.map { if (it.id == toggled.id) toggled else it }; searchItems = searchItems.map { if (it.id == toggled.id) toggled else it } },
                    onDownloadRequested = ::quickDownloadIllust,
                    onStartReadingNovel = { novel -> openNovelWs(novel.id, novel.title, novel.coverUrl) }, onOpenNovelAuthor = { uid, name -> openArtistWs(uid, name) },
                    onNovelTagClick = { tag -> activeTab = PtiloTab.SEARCH; searchMode = NOVEL_SEARCH_MODE; executeSearch(tag) }, onNovelBookmarkUpdated = { toggled -> selectedNovel = toggled; novelFeedStore.updateBookmark(toggled.id, toggled.isBookmarked) },
                    onRequireAuth = { showAuthDialog = true }, onCollapsePlaceholder = { detailSidebarClosed = true },
                    onClearArtistTarget = { artistTarget = null }, onClearSeriesTarget = { seriesTarget = null },
                    onDismissCardCustomize = { showCardCustomize = false }, onDismissDockCustomize = { showDockCustomize = false },
                    onDismissPersonalProfile = { showPersonalProfile = false }, onOpenFollowingUsers = { showFollowingUsers = true }, onDismissFollowingUsers = { showFollowingUsers = false },
                    onSelectFollowingUser = { uid, name -> showFollowingUsers = false; openArtistWs(uid, name) },
                    onDismissAuthDialog = { showAuthDialog = false },
                    onOpenAccountManage = { showAuthDialog = true },
                    onRefreshAuth = ::refreshAuth,
                    onReloadDiscover = { loadDiscover(discoverChannel, rankingPeriod) },
                    spotlightContext = detailSpotlightContext
                )
                PtiloMainWorkspaceLayer(
                    manager = workspaceManager, accountId = activeAccountId, selectedIllustId = selectedIllust?.id,
                    settings = settings, pixivUseCases = pixivUseCases, downloadUseCases = downloadUseCases,
                    isPhone = isPhone, windowTier = windowTier, hasSideRail = effectiveSidebar, hideBubbleBar = reader.target != null || viewerIllust != null || showModalDetail,
                    suppressPhoneFloatingBubble = dockProfile.suppressPhoneFloatingBubble(isPhone),
                    collapsedTopBarActions = collapsedTopBarActions, mobileTopBarScrollState = mobileTopBarScrollState, topBarToolsExpanded = topBarToolsExpanded, onTopBarToolsExpandedChange = { topBarToolsExpanded = it },
                    backHandlerEnabled = !showModalDetail,
                    onUpdateSettings = { updated -> settings = updated; settingsRepository.save(updated) },
                    onSelectIllust = { selectedIllust = it }, onQuickDownload = ::quickDownloadIllust,
                    onOpenSeries = { sid, title -> seriesTarget = sid to title },
                    onOpenViewer = { target, pages, initial -> settings.rememberSocialImagePage(target.id, initial); viewerPageUrls = pages.ifEmpty { listOf(target.previewUrl) }; viewerInitialPage = initial; viewerIllust = target },
                    onSearchTag = { tag -> activeTab = PtiloTab.SEARCH; searchMode = 0; executeSearch(tag) }, onShowMessage = { snackbarMessage = it }, onRequireAuth = { showAuthDialog = true }
                )
                // 查看器必须位于画师工作区之上，否则从工作区详情打开的大图会被整层遮住。
                PtiloImageViewerLayer(
                    viewerIllust = viewerIllust, viewerPageUrls = viewerPageUrls, viewerInitialPage = viewerInitialPage,
                    settings = settings, isPhone = isPhone, motion = motion,
                    pixivUseCases = pixivUseCases, downloadUseCases = downloadUseCases,
                    onClearViewer = { viewerIllust = null },
                    onRefreshTasks = { tasks = downloadUseCases.listTasks().data?.items.orEmpty() },
                    onShowMessage = { snackbarMessage = it },
                    onSelectFollowingUser = { uid, name -> showFollowingUsers = false; openArtistWs(uid, name) }
                )
            }
            }
        PtiloPlatformBackHandler(enabled = !showModalDetail && !workspaceManager.isWorkspaceFocused && (workspaceManager.barState == BubbleBarVisualState.EXPANDED || topBarToolsExpanded), predictiveEnabled = settings.predictiveBackEnabled) {
            workspaceManager.setBarState(BubbleBarVisualState.COLLAPSED); topBarToolsExpanded = false
        }
        PtiloMainBackHandlers(
            activeTab = activeTab,
            visibleTabs = visibleTabs,
            meSubDest = meSubDest,
            settings = settings,
            hasModalOverlay = reader.target != null || viewerIllust != null || selectedIllust != null || selectedNovel != null || showAuthDialog || showPersonalProfile ||
                showFollowingUsers || showCardCustomize || showDockCustomize || seriesTarget != null || artistTarget != null,
            hasNestedSubPage = settingsHasSubPage, showExitConfirmDialog = showExitConfirmDialog,
            onPopMeSub = { meSubDest = MeSubDestination.ROOT },
            onPopQuickTopBarPage = { activeTab = quickBackTab },
            onRequestExitConfirm = { showExitConfirmDialog = true },
            onDismissExitConfirm = { showExitConfirmDialog = false },
            onExitApp = onExitApp
        )
        reader.target?.let { target ->
            PtiloNovelReader(pixivUseCases, target.novelId, target.accountId, settings, reader::close,
                { snackbarMessage = it }, target.markerPage)
        }
    }
    }
    }
    }
}
