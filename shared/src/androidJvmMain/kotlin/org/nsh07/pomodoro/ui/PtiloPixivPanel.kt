package org.nsh07.pomodoro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.nsh07.pomodoro.ui.hub.*
import org.nsh07.pomodoro.ui.novelfeed.*
import org.nsh07.pomodoro.ui.reader.PtiloNovelReader
import org.nsh07.pomodoro.ui.source.PtiloArtworkItem
import org.nsh07.pomodoro.ui.source.SharedAuthorRef
import org.nsh07.pomodoro.ui.source.toPtiloArtworkItem
import org.nsh07.pomodoro.ui.theme.CustomColors.topBarColors
import org.nsh07.pomodoro.ui.workspace.*
import org.ptilo.core.application.AuthUseCases
import org.ptilo.core.application.DownloadAndTaskUseCases
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.getSearchOptions
import org.ptilo.core.application.SettingsUseCases
import org.ptilo.core.contracts.DiagnosticReportDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.contracts.TrendingTagDto
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSpotlightContext
import org.ptilo.core.domain.DockStyle
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.infrastructure.storage.PtiloStorageProvider
import org.ptilo.core.domain.SettingsRepository
import org.ptilo.core.domain.defaultPlatformFileSystem
import org.ptilo.core.domain.recall.RecallSessionRequest
import org.nsh07.pomodoro.ui.quickreview.QuickReviewWorkspaceSession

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
    val activeWorkspace = remember(settings.ptiloExtensions.workspaces) { settings.ptiloExtensions.workspaces.activeWorkspace() }
    val dockProfile = remember(settings) { settings.activeDockProfile }
    val visibleTabs = remember(dockProfile, activeWorkspace) { resolveWorkspaceVisibleTabs(dockProfile, activeWorkspace) }
    var activeTab by remember { mutableStateOf(resolveWorkspaceHomeTab(activeWorkspace, visibleTabs, dockProfile.initialTab())) }
    var meSubDest by remember { mutableStateOf(MeSubDestination.ROOT) }
    var quickBackTab by remember { mutableStateOf(PtiloTab.DISCOVER) }

    var authStatus by remember { mutableStateOf(authUseCases.status().data) }
    var accounts by remember { mutableStateOf(authUseCases.listAccounts().data.orEmpty()) }

    // 收藏结论按账号持久化；账号切换后重新载入，避免推荐历史显示上一个账号的收藏态。
    val activeAccountId = authStatus?.activeAccount?.userId
    var localRankingPresetId by rememberSaveable(activeAccountId) { mutableStateOf<String?>(null) }
    fun selectLocalRankingPreset(nextId: String?) { localRankingPresetId = nextId; withLastLocalRankingPreset(settings, nextId)?.let { settings = it; settingsRepository.save(it) } }
    var activeQuickReviewSession by remember(activeAccountId) { mutableStateOf<QuickReviewWorkspaceSession?>(null) }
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

    val collectionBinding = rememberPresetSearchBinding(settings, activeAccountId, commit = { updated ->
        settings = updated; settingsRepository.save(updated)
    })
    var trendingTags by remember { mutableStateOf<List<TrendingTagDto>>(emptyList()) }
    var recommendRankingPreview by remember { mutableStateOf<List<IllustSummaryDto>>(emptyList()) }
    var searchOptions by remember(activeAccountId) { mutableStateOf<org.ptilo.core.domain.ShaftSearchOptionsResponse?>(null) }

    val detailSelection = rememberPtiloDetailSelectionState()
    val selectedArtwork = detailSelection.selectedArtwork
    val selectedIllust = detailSelection.selectedIllust
    val selectedNovel = detailSelection.selectedNovel
    fun selectIllustSummary(dto: IllustSummaryDto?) { detailSelection.openIllust(dto) }
    fun selectArtworkItem(item: PtiloArtworkItem?) { detailSelection.openArtwork(item) }
    var detailSidebarClosed by remember { mutableStateOf(false) }
    LaunchedEffect(selectedIllust?.id) { selectedIllust?.let { PtiloDetailHighlightStore.markDetailEntered(it.id); detailSidebarClosed = false; org.nsh07.pomodoro.ui.stats.PtiloStatsTracker.recordWorkView(it) } }
    LaunchedEffect(selectedNovel?.id) { selectedNovel?.let { detailSidebarClosed = false } }
    var viewerIllust by remember { mutableStateOf<IllustSummaryDto?>(null) }
    var viewerPageUrls by remember { mutableStateOf<List<String>>(emptyList()) }
    var viewerInitialPage by remember { mutableIntStateOf(0) }
    val workspaceManager = remember(activeAccountId) { WorkspaceManager() }
    val searchSessions = rememberPtiloSearchSessions(activeAccountId, workspaceManager, pixivUseCases, scope, { settings }) {
        settings = it; settingsRepository.save(it)
    }
    val mainSearch = searchSessions.main
    var artistTarget by remember { mutableStateOf<Pair<Long, String>?>(null) }
    fun dismissFeedOverlays() { detailSelection.clearAll(); viewerIllust = null }
    fun openArtistWs(uid: Long, name: String) { if (uid > 0L) { dismissFeedOverlays(); workspaceManager.openArtist(uid, name, defaultPresentation = WorkspacePresentationState(DetailPresentationStyle.SIDE_PANEL, settings.detailSidebarSide, true)) } }
    fun openAuthorWs(ref: SharedAuthorRef) { dismissFeedOverlays(); workspaceManager.openArtist(ref, defaultPresentation = WorkspacePresentationState(DetailPresentationStyle.SIDE_PANEL, settings.detailSidebarSide, true)) }
    fun openNovelWs(id: Long?, title: String = "", cover: String = "", page: Int? = null) { dismissFeedOverlays(); workspaceManager.openNovel(novelId = id, novelTitle = title, coverUrl = cover, accountId = activeAccountId, markerPage = page) }
    fun openSpecialPanelWs(kind: SpecialPanelKind, seedUsers: List<UserSummaryDto> = emptyList(), seedCursor: String? = null) { workspaceManager.openSpecialPanel(kind, singleInstance = settings.navigation.specialBubbleSingleInstance, seedUsers = seedUsers, seedCursor = seedCursor) }
    var seriesTarget by remember { mutableStateOf<Pair<Long, String>?>(null) }
    var showCardCustomize by remember { mutableStateOf(false) }
    var showDockCustomize by remember { mutableStateOf(false) }
    var tasks by remember { mutableStateOf(downloadUseCases.listTasks().data?.items.orEmpty()) }
    var diagnostics by remember { mutableStateOf<DiagnosticReportDto?>(null) }
    var diagLoading by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    fun showToastMessage(message: String?) {
        if (message.isNullOrBlank()) return
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message, duration = SnackbarDuration.Short)
        }
    }
    fun pinNovelBubble(n: NovelSummaryDto) { workspaceManager.openNovel(novelId = n.id, novelTitle = n.title, coverUrl = n.coverUrl, accountId = activeAccountId, focus = false); showToastMessage("已将《${n.title.ifBlank { "小说 #${n.id}" }}》挂入气泡栏") }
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
                        showToastMessage("已根据《$title》插入 $insertedCount 张相关推荐")
                    }
                }
            )
        }
    }

    fun refreshAuth() {
        authStatus = authUseCases.status().data
        accounts = authUseCases.listAccounts().data.orEmpty()
        discoverState.resetAccount()
        detailSelection.clearAll(); PtiloDetailHighlightStore.clear()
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
            showToastMessage("开始下载 #${illust.id}...")
            val res = downloadUseCases.downloadIllustration(illust.id, executeNow = true)
            tasks = downloadUseCases.listTasks().data?.items.orEmpty()
            if (res.ok) { val f = res.data?.files?.firstOrNull(); org.nsh07.pomodoro.ui.stats.PtiloStatsTracker.recordDownloadCompleted(illust, f?.format.orEmpty(), res.data?.totalBytes ?: 0L) }
            val savedName = res.data?.files?.firstOrNull()?.path?.substringAfterLast('/') ?: "#${illust.id}"
            showToastMessage(if (res.ok) "已保存: $savedName" else res.error?.message)
        }
    }
    fun quickDownloadArtwork(item: PtiloArtworkItem) {
        val booru = item.booruMeta ?: return quickDownloadIllust(item.toIllustSummaryDto())
        val site = booru.siteConfig ?: settings.ptiloExtensions.booru.findSite(item.sourceId) ?: return showToastMessage("未找到站点配置：${item.sourceId}")
        org.nsh07.pomodoro.ui.booru.enqueueBooruArtworkDownload(site, booru.unifiedArtwork, settings)
        showToastMessage("已加入下载队列：${item.sourceDisplayName} #${item.key.nativeId}")
    }

    fun retryDownloadTasks(taskId: String?) {
        scope.launch {
            showToastMessage(if (taskId == null) "正在重试全部失败任务..." else "正在重试下载...")
            val res = downloadUseCases.retryTask(taskId)
            tasks = downloadUseCases.listTasks().data?.items.orEmpty()
            showToastMessage(if (res.ok) "已完成重试" else res.error?.message)
        }
    }

    fun focusedSearchWorkspace() = workspaceManager.activeWorkspace
        ?.takeIf { workspaceManager.isWorkspaceFocused && it.specialPanelKind == SpecialPanelKind.SEARCH }

    val isSearchActive = activeTab == PtiloTab.SEARCH || focusedSearchWorkspace() != null
    val presetChecks = rememberSearchPresetChecks(
        pixivUseCases = pixivUseCases,
        inSearch = isSearchActive,
        accountId = activeAccountId,
        presetCount = settings.searchPresets.size,
        collected = collectionBinding.summaries.keys,
        settings = { settings },
        commit = { settings = it; settingsRepository.save(it) },
        showMessage = { showToastMessage(it) }
    )

    LaunchedEffect(isSearchActive, activeAccountId) {
        if (isSearchActive && activeAccountId != null && searchOptions == null) {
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
        PtiloTagRepresentativeStore.rememberTrending(tags)
        PtiloDesktopImageCache.prefetch(tags.map { it.previewUrl }, settings, maxCount = 16)
    }

    // 推荐页顶部的今日排行榜预览条按需拉取，避免每次启动都多一次请求
    LaunchedEffect(activeTab) {
        if (activeTab == PtiloTab.RECOMMEND && recommendRankingPreview.isEmpty()) {
            recommendRankingPreview = pixivUseCases.getRankingFeed(mode = "day", limit = 15).data?.items.orEmpty()
        }
    }

    fun navigateToSearch(targetMode: Int? = null, query: String? = null, forceBubble: Boolean = false, forceTab: Boolean = false, preferredWindowMode: WorkspaceWindowMode? = null, artistFilter: SearchArtistFilter? = null) {
        val focusedSearch = focusedSearchWorkspace()
        // 标题栏搜索框与 dock 点击等价，一律进入普通搜索页；只有标签跳转/已聚焦气泡才挂起气泡。
        val openInBubble = !forceTab && (focusedSearch != null || (forceBubble && settings.navigation.specialPanelBubblesEnabled) || shouldOpenSearchInBubble(settings, visibleTabs))
        val session = if (openInBubble) {
            val ws = focusedSearch ?: workspaceManager.openSpecialPanel(SpecialPanelKind.SEARCH, singleInstance = settings.navigation.specialBubbleSingleInstance, initialWindowMode = preferredWindowMode)
            if (preferredWindowMode != null) workspaceManager.setWindowMode(preferredWindowMode)
            if (!query.isNullOrBlank() || artistFilter != null) workspaceManager.closeSpecialPanelWork(ws.workspaceId)
            searchSessions.forWorkspace(ws.workspaceId)
        } else {
            workspaceManager.collapseToFeed()
            if (activeTab != PtiloTab.SEARCH) quickBackTab = activeTab
            activeTab = PtiloTab.SEARCH
            mainSearch
        }
        val modeChanged = targetMode != null && targetMode != session.mode
        if (targetMode != null) session.mode = targetMode
        if (artistFilter != null) {
            session.mode = 0; session.updateQuery(query.orEmpty()); session.setArtistFilters(listOf(artistFilter), autoSubmit = true)
        } else if (!query.isNullOrBlank()) {
            session.activePresetId = null; session.submit(query)
        } else if (modeChanged && session.query.isNotBlank()) {
            session.activePresetId = null; session.submit()
        }
    }

    val (illustTagRouter, novelTagRouter) = rememberTagSearchRouters(
        settings, visibleTabs, ::navigateToSearch
    ) { detailSelection.clearAll() }
    val onTagSearch = illustTagRouter.onTagClick
    val onNovelTagSearch = novelTagRouter.onTagClick

    val reader = remember(activeAccountId) { NovelReaderRouter() }
    val novelFeedStore = remember(pixivUseCases, activeAccountId) { NovelFeedStore(scope, pixivUseCases, activeAccountId) }
    fun showReviewBubble(request: RecallSessionRequest?, session: QuickReviewWorkspaceSession? = null) {
        if (activeTab == PtiloTab.QUICK_REVIEW) activeTab = quickBackTab
        else if (activeTab == PtiloTab.ME && meSubDest == MeSubDestination.QUICK_REVIEW) meSubDest = MeSubDestination.ROOT
        workspaceManager.openQuickReviewBubble(request, settings.navigation.specialBubbleSingleInstance, session)
    }
    fun showReviewLocally(request: RecallSessionRequest?, session: QuickReviewWorkspaceSession? = null) {
        workspaceManager.openQuickReviewLocally(session) { moving ->
            if (activeTab != PtiloTab.QUICK_REVIEW) quickBackTab = activeTab
            activeQuickReviewSession = moving ?: request?.let {
                activeQuickReviewSession?.takeIf { current -> current.belongsTo(activeAccountId, it) }
                    ?: QuickReviewWorkspaceSession(activeAccountId, it, persistContext = true)
            }
            activeTab = PtiloTab.QUICK_REVIEW
        }
    }

    val novelNavigation = NovelNavigation(pixivUseCases, activeAccountId, settings, novelFeedStore,
        selectNovel = { novel -> detailSelection.openNovel(novel); detailSidebarClosed = false },
        open = { id, page -> val k = selectedNovel?.takeIf { it.id == id }; openNovelWs(id, k?.title.orEmpty(), k?.coverUrl.orEmpty(), page) },
        author = { id, name -> openArtistWs(id, name) }, openNovelSeries = { sid, stitle -> dismissFeedOverlays(); workspaceManager.openNovelSeries(sid, stitle) },
        search = onNovelTagSearch,
        login = { showAuthDialog = true },
        openQuickReviewBubble = { showReviewBubble(it) },
        updateSearchBookmark = searchSessions::updateNovelBookmark,
        openQuickReviewLocally = { showReviewLocally(it) },
        moveQuickReview = { inBubble, session ->
            if (inBubble) showReviewBubble(session.request, session)
            else showReviewLocally(session.request, session)
        })

    fun openDownloadedWork(task: org.ptilo.core.contracts.DownloadTaskDto) =
        openDownloadedWorkTask(task, novelNavigation, pixivUseCases, scope) { selectIllustSummary(it) }

    val feedMediaFilters = koinInject<PtiloStorageProvider>().feedMediaFilterRepository
    ProvidePtiloFeedLocals(novelNavigation, ::openArtistWs, feedMediaFilters = feedMediaFilters,
        updateFeedLayout = { destination, mode -> settings = destination.update(settings, mode); settingsRepository.save(settings) },
        updateTabOrder = { groupKey, newOrder -> settings = updateTabOrder(settings, groupKey, newOrder); settingsRepository.save(settings) },
        updateSettings = { updated -> settings = updated; settingsRepository.save(updated) }) {
    PtiloWorkspaceSwitchEffect(activeWorkspace, visibleTabs, activeTab) { targetTab, ws ->
        dismissFeedOverlays(); workspaceManager.collapseToFeed(); activeTab = targetTab; showToastMessage("已切换工作空间：${ws.name}")
    }
    CompositionLocalProvider(
        LocalPtiloSettingsSnapshot provides settings,
        LocalOpenRecommendedArtistsBubble provides { u, c -> openSpecialPanelWs(SpecialPanelKind.RECOMMENDED_ARTISTS, u, c) },
        LocalOpenArtistScopedSearch provides { artist -> navigateToSearch(targetMode = 0, artistFilter = artist) },
        LocalOpenManagedBookmark provides { work ->
            openArtistWs(work.authorId, work.authorName)
            workspaceManager.activeWorkspace?.takeIf { it.artistId == work.authorId }?.let { workspaceManager.openArtworkInWorkspace(it.workspaceId, work) }
        }
    ) {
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

        val settingsDelegate = rememberPixivSettingsDelegate(
            settings = settings,
            diagnostics = diagnostics,
            diagLoading = diagLoading,
            appTheme = appTheme,
            seedColor = seedColor,
            blackTheme = blackTheme,
            appLanguage = appLanguage,
            windowTier = windowTier,
            scope = scope,
            strings = strings,
            settingsUseCases = settingsUseCases,
            settingsRepository = settingsRepository,
            onThemeChange = onThemeChange,
            onSeedColorChange = onSeedColorChange,
            onBlackThemeChange = onBlackThemeChange,
            onLanguageChange = onLanguageChange,
            onSyncPersistedAppearance = onSyncPersistedAppearance,
            onUpdateSettings = { settings = it },
            onOpenDockCustomize = { showDockCustomize = true },
            onOpenCardCustomize = { showCardCustomize = true },
            onUpdateDiagnostics = { diagnostics = it },
            onUpdateDiagLoading = { diagLoading = it },
            onRefreshAuth = ::refreshAuth,
            onShowMessage = { showToastMessage(it) }
        )

        val searchDelegate: @Composable (PtiloSearchSession) -> PtiloPixivSearchDelegate = { session ->
            pixivSearchDelegate(
                session = session,
                presetCollection = collectionBinding,
                trendingTags = trendingTags,
                settings = settings,
                windowTier = windowTier,
                checkingPresets = presetChecks.running,
                searchOptions = searchOptions,
                isPremium = authStatus?.activeAccount?.isPremium == true,
                onOpenArtist = ::openArtistWs,
                onQuickDownload = ::quickDownloadIllust, onQuickDownloadArtwork = ::quickDownloadArtwork,
                onOpenLogin = { showAuthDialog = true },
                onCheckPresetsNow = { presetChecks.run(true) },
                onUpdateSettings = { updated -> settings = updated; settingsRepository.save(updated) },
                onShowMessage = { showToastMessage(it) }
            )
        }
        val specialPanelSlots = createSpecialPanelSlots(
            searchDelegate = { workspace ->
                val session = searchSessions.forWorkspace(workspace.workspaceId)
                val itemCount = session.items.size + session.userItems.size + session.novelFeed.snapshot.items.size
                val loading = session.loading || session.novelFeed.snapshot.loading
                LaunchedEffect(workspace.workspaceId, itemCount, loading, workspace.hasOpenLocalDetail) {
                    workspaceManager.reportWorkspaceUsage(
                        workspace.workspaceId, estimateSpecialPanelBytes(itemCount, workspace.hasOpenLocalDetail),
                        itemCount, loading
                    )
                }
                searchDelegate(session)
            },
            localRankingDelegate = { searchDelegate(mainSearch) },
            settingsDelegate = settingsDelegate,
            localRankingPresetId = localRankingPresetId,
            onLocalRankingPresetIdChange = ::selectLocalRankingPreset
        )

        val effectiveSidebar = dockProfile.styleAt(windowTier) == DockStyle.SIDE_RAIL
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
        val detailTabSupportsDetail = isFeedTab || activeTab == PtiloTab.SEARCH || activeTab == PtiloTab.LIBRARY || isMeLibrary || isQuickReviewTab || isDownloadsTab
        val hasSelectedDetail = detailSelection.hasSelection && detailTabSupportsDetail
        val showIllustDetail = hasSelectedDetail && !workspaceManager.isWorkspaceFocused
        val configuredDetailLayout = settings.artworkDetail.resolveDetailLayout(isPhone)
        val detailLayout = configuredDetailLayout.takeIf { hasSelectedDetail }
        val showModalDetail = showIllustDetail && configuredDetailLayout.isDocked == false
        val showDetailPlaceholder = detailTabSupportsDetail && !workspaceManager.isWorkspaceFocused && !detailSelection.hasSelection && !detailSidebarClosed &&
            settings.detailSidebarPlaceholderEnabled && configuredDetailLayout.isDocked
        val detailSpotlightContext = resolveDetailSpotlightContext(activeTab, discoverChannel, isQuickReviewTab, isMeLibrary, isDownloadsTab)

        val renderSideInspector: @Composable (Dp) -> Unit = { padding ->
            CompositionLocalProvider(LocalTagSearchRouter provides (if (selectedNovel != null) novelTagRouter else illustTagRouter)) {
                PtiloSidePanelInspector(
                    selectedIllust = selectedIllust, selectedArtwork = selectedArtwork, selectedNovel = selectedNovel, artworkStack = detailSelection.liveArtworkStack, novelStack = detailSelection.liveNovelStack, settings = settings, pixivUseCases = pixivUseCases,
                    isPhone = isPhone, inspectorPadding = padding, onUpdateSettings = { settings = it; settingsRepository.save(it) },
                    onClose = { detailSelection.clearAll() },
                    onOpenArtist = { illust -> openArtistWs(illust.authorId, illust.authorName) }, onOpenAuthor = ::openAuthorWs, onOpenSeries = { sid, title -> seriesTarget = sid to title },
                    onSelectRelated = { detailSelection.pushRelatedIllust(it) }, onSelectRelatedArtwork = { detailSelection.pushRelatedArtwork(it) }, onOpenViewer = { illust, pages, initial -> settings.rememberSocialImagePage(illust.id, initial); viewerPageUrls = pages.ifEmpty { listOf(illust.previewUrl) }; viewerInitialPage = initial; viewerIllust = illust },
                    onTagClick = onTagSearch,
                    onBookmarkUpdated = { toggled -> detailSelection.updateCurrentIllust(toggled); discoverItems = discoverItems.map { if (it.id == toggled.id) toggled else it }; mainSearch.updateIllust(toggled) },
                    onDownloadRequested = ::quickDownloadIllust, onDownloadArtwork = ::quickDownloadArtwork, onStartReadingNovel = { openNovelWs(it.id, it.title, it.coverUrl) }, onPinNovelBubble = ::pinNovelBubble,
                    onOpenNovelAuthor = ::openArtistWs, onSelectRelatedNovel = { detailSelection.pushRelatedNovel(it) }, onNovelTagClick = onNovelTagSearch,
                    onNovelBookmarkUpdated = { toggled -> detailSelection.updateCurrentNovel(toggled); novelNavigation.updateBookmark(toggled) },
                    onMessage = { showToastMessage(it) }, onRequireAuth = { showAuthDialog = true }, onCollapsePlaceholder = { detailSidebarClosed = true },
                    spotlightContext = detailSpotlightContext
                )
            }
        }

        var topBarToolsExpanded by remember { mutableStateOf(false) }
        Box(modifier = Modifier.fillMaxSize()) {
            val isInMeSub = activeTab == PtiloTab.ME && meSubDest != MeSubDestination.ROOT
            val isInQuickTopBarPage = isQuickTopBarTab(activeTab, visibleTabs)
            val hideTopBar = activeTab == PtiloTab.SETTINGS || (activeTab == PtiloTab.ME && meSubDest == MeSubDestination.SETTINGS)
            val activeDownloadCount = tasks.count { it.state == "QUEUED" || it.state == "RUNNING" }
            val useMobileCollapsibleTopBar = isPhone && settings.topBarHideOnScroll && !hideTopBar
            val mobileTopBarScrollState = rememberPtiloMobileTopBarScrollState(enabled = useMobileCollapsibleTopBar)
            LaunchedEffect(activeTab, meSubDest) { mobileTopBarScrollState.reset(); topBarToolsExpanded = false }
            val topBarSearch = focusedSearchWorkspace()?.let { searchSessions.forWorkspace(it.workspaceId) } ?: mainSearch
            val openTopBarSearch = { navigateToSearch(forceTab = true) }
            val openTopBarQuickReview: () -> Unit = {
                if (settings.navigation.specialPanelBubblesEnabled && settings.navigation.quickReviewInBubble) showReviewBubble(null)
                else if (activeTab != PtiloTab.QUICK_REVIEW || activeQuickReviewSession?.request != null) showReviewLocally(null)
                else workspaceManager.collapseToFeed()
            }
            val openTopBarDownloads: () -> Unit = { if (activeTab != PtiloTab.DOWNLOADS) quickBackTab = activeTab; tasks = downloadUseCases.listTasks().data?.items.orEmpty(); activeTab = PtiloTab.DOWNLOADS }
            val openTopBarSettings: () -> Unit = {
                if (shouldOpenSettingsInBubble(settings, visibleTabs)) workspaceManager.openSpecialPanel(SpecialPanelKind.SETTINGS, singleInstance = true)
                else { workspaceManager.collapseToFeed(); if (activeTab != PtiloTab.SETTINGS) quickBackTab = activeTab; activeTab = PtiloTab.SETTINGS }
            }
            val popOutSearchToBubble: (() -> Unit)? = if (settings.navigation.specialPanelBubblesEnabled) ({
                val workspace = workspaceManager.openSpecialPanel(
                    SpecialPanelKind.SEARCH, singleInstance = settings.navigation.specialBubbleSingleInstance
                )
                workspaceManager.closeSpecialPanelWork(workspace.workspaceId)
                searchSessions.forWorkspace(workspace.workspaceId).copyFrom(mainSearch)
                if (activeTab !in visibleTabs && quickBackTab != activeTab) activeTab = quickBackTab
            }) else null
            val popOutLocalRankingToBubble: (() -> Unit)? = if (settings.navigation.specialPanelBubblesEnabled) ({
                val workspace = workspaceManager.openSpecialPanel(
                    SpecialPanelKind.LOCAL_RANKING, singleInstance = settings.navigation.specialBubbleSingleInstance
                )
                workspaceManager.closeSpecialPanelWork(workspace.workspaceId)
                if (activeTab !in visibleTabs && quickBackTab != activeTab) activeTab = quickBackTab
            }) else null
            val popOutSettingsToBubble: (() -> Unit)? = if (settings.navigation.specialPanelBubblesEnabled) ({
                popOutTabToBubble(workspaceManager, SpecialPanelKind.SETTINGS, activeTab, visibleTabs, quickBackTab) {
                    if (activeTab == PtiloTab.ME) meSubDest = MeSubDestination.ROOT else activeTab = quickBackTab
                }
            }) else null
            val openTopBarAccount = { if (authStatus?.authenticated == true && authStatus?.activeAccount != null) showPersonalProfile = true else showAuthDialog = true }
            val quickSync = rememberPtiloQuickSyncController(activeAccountId, settings, { settings = it; settingsRepository.save(it) }, { showToastMessage(it) })
            val notificationCenter = org.nsh07.pomodoro.ui.notification.rememberPtiloNotificationCenter(settings)
            val pulseHubHost = rememberPtiloPulseHubHostForScreen(
                activeAccountId = activeAccountId,
                settings = settings,
                notificationCenter = notificationCenter,
                effectiveSidebar = effectiveSidebar,
                hideTopBar = hideTopBar,
                isSyncing = quickSync.isSyncing,
                rankingPreviewCount = recommendRankingPreview.size,
                activeDownloadCount = activeDownloadCount,
                onTriggerSync = quickSync.triggerSync,
                onOpenPresets = { navigateToSearch(forceTab = true) },
                onOpenRanking = { handleSelectTab(PtiloTab.RANKING) },
                onOpenStats = { handleSelectTab(PtiloTab.STATS) }
            )
            val globalHubController = remember { PtiloGlobalHubController() }
            val collapsedTopBarActions = if (useMobileCollapsibleTopBar) buildCollapsedTopBarActions(activeTab, settings, activeDownloadCount, authStatus, openTopBarSearch, openTopBarQuickReview, openTopBarDownloads, openTopBarSettings, openTopBarAccount, quickSync.isSyncing, quickSync.triggerSync) { mobileTopBarScrollState.expand(); Unit } else null
            val modalOverlaysState = remember(showAuthDialog, showPersonalProfile, showFollowingUsers, showCardCustomize, showDockCustomize, seriesTarget, artistTarget) {
                PtiloModalOverlaysState(
                    authDialog = showAuthDialog, dismissAuthDialog = { showAuthDialog = false },
                    personalProfile = showPersonalProfile, dismissPersonalProfile = { showPersonalProfile = false },
                    followingUsers = showFollowingUsers, dismissFollowingUsers = { showFollowingUsers = false },
                    cardCustomize = showCardCustomize, dismissCardCustomize = { showCardCustomize = false },
                    dockCustomize = showDockCustomize, dismissDockCustomize = { showDockCustomize = false },
                    seriesTarget = seriesTarget, dismissSeriesTarget = { seriesTarget = null },
                    artistTarget = artistTarget, dismissArtistTarget = { artistTarget = null }
                )
            }
            val topBarNavState = resolvePtiloTopBarNavigationState(
                strings = strings, activeTab = activeTab, visibleTabs = visibleTabs, meSubDest = meSubDest, quickBackTab = quickBackTab,
                settings = settings, settingsHasSubPage = settingsHasSubPage, workspaceManager = workspaceManager,
                hasReader = reader.target != null, onCloseReader = reader::close,
                hasViewer = viewerIllust != null, onCloseViewer = { viewerIllust = null },
                showIllustDetail = showIllustDetail, selectedNovel = selectedNovel.takeIf { !workspaceManager.isWorkspaceFocused },
                onClearSelectedIllust = { detailSelection.navigateBack() }, onClearSelectedNovel = { detailSelection.navigateBack() },
                modalOverlays = modalOverlaysState,
                topBarToolsExpanded = topBarToolsExpanded, onCollapseTopBarTools = { topBarToolsExpanded = false },
                onRequestExitConfirm = { showExitConfirmDialog = true },
                onPopMeSub = { meSubDest = MeSubDestination.ROOT },
                onPopQuickTopBarPage = { activeTab = quickBackTab }
            )
            val renderMainTopBar: @Composable (Boolean) -> Unit = { applyStatusBars ->
                PtiloMainTopBarSlot(
                    activeTab = activeTab, meSubDest = meSubDest, isInMeSub = isInMeSub, isInQuickTopBarPage = isInQuickTopBarPage,
                    applyStatusBars = applyStatusBars, settings = settings, dockProfile = dockProfile, windowTier = windowTier,
                    effectiveSidebar = effectiveSidebar, authStatus = authStatus,
                    searchQuery = topBarSearch.query, activeDownloadCount = activeDownloadCount, quickSync = quickSync,
                    workspaceManager = workspaceManager,
                    allowWorkspaceBubbleExpand = !workspaceManager.isWorkspaceFocused && !showModalDetail && !(useMobileCollapsibleTopBar && mobileTopBarScrollState.isCollapsed) && reader.target == null && viewerIllust == null,
                    showBackButtonOverride = topBarNavState.showBackButton,
                    subPageTitleOverride = topBarNavState.subPageTitle,
                    onBack = topBarNavState.onBack,
                    onSearchQueryChange = topBarSearch::updateQuery,
                    onSubmitSearch = { q -> navigateToSearch(query = q, forceTab = true) },
                    onOpenSearchPage = openTopBarSearch, onOpenQuickReview = openTopBarQuickReview,
                    onOpenDownloads = openTopBarDownloads, onOpenSettings = openTopBarSettings, onAccountClick = openTopBarAccount,
                )
            }

            CompositionLocalProvider(org.nsh07.pomodoro.ui.notification.LocalNotificationCenter provides notificationCenter, LocalPulseHubHost provides pulseHubHost, LocalGlobalHubController provides globalHubController, LocalWorkspaceRhythmConnectedBar provides settings.navigation.workspaceRhythmConnectedBarEnabled) {
            org.nsh07.pomodoro.ui.gesture.PtiloGestureCommandLayer(activeIllust = viewerIllust ?: selectedIllust, isReaderOpen = reader.target != null, onNavigateBack = topBarNavState.onBack, onRefreshCurrent = { if (activeTab == PtiloTab.DOWNLOADS) tasks = downloadUseCases.listTasks().data?.items.orEmpty() else if (activeTab == PtiloTab.LIBRARY) loadLibrary(librarySubTab, forceRefresh = true) else loadDiscover(discoverChannel, rankingPeriod, append = false, forceRefresh = true) }, onOpenSearch = openTopBarSearch, onOpenSettings = openTopBarSettings, onRequireAuth = { showAuthDialog = true }, onShowMessage = ::showToastMessage) {
            PtiloSharedTransitionHost {
            Scaffold(
                containerColor = topBarColors.containerColor,
                snackbarHost = { PtiloMainSnackbarHost(snackbarHostState) },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = animatedNavInset)
                    .then(if (useMobileCollapsibleTopBar) Modifier.nestedScroll(mobileTopBarScrollState.nestedScrollConnection) else Modifier),
                topBar = { if (!hideTopBar && !useMobileCollapsibleTopBar) renderMainTopBar(true) },
                bottomBar = {
                    if (!effectiveSidebar && !showModalDetail && !shouldHideDockForExpandedBubbles(workspaceManager.workspaces.isNotEmpty(), workspaceManager.barState, dockProfile, isPhone, topBarCollapsed = useMobileCollapsibleTopBar && mobileTopBarScrollState.isCollapsed)) {
                        PtiloBottomNavigationChrome(
                            visibleTabs = visibleTabs, activeTab = activeTab, settings = settings, windowTier = windowTier, isPhone = isPhone, isSyncing = quickSync.isSyncing,
                            activeDownloadCount = activeDownloadCount, workspaceManager = workspaceManager, globalHubController = globalHubController,
                            onTabSelect = ::handleSelectTab, onRefreshCurrent = { if (activeTab == PtiloTab.DOWNLOADS) tasks = downloadUseCases.listTasks().data?.items.orEmpty() else if (activeTab == PtiloTab.LIBRARY) loadLibrary(librarySubTab, forceRefresh = true) else loadDiscover(discoverChannel, rankingPeriod, append = false, forceRefresh = true) },
                            onOpenSearch = openTopBarSearch, onOpenQuickReview = openTopBarQuickReview, onTriggerSync = quickSync.triggerSync, onOpenDownloads = openTopBarDownloads, onOpenSettings = openTopBarSettings
                        )
                    }
                }
            ) { contentPadding ->
                val scaffoldBody: @Composable () -> Unit = {
                Box(modifier = Modifier.fillMaxSize().padding(top = if (useMobileCollapsibleTopBar) 0.dp else contentPadding.calculateTopPadding()).clipToBounds()) {
                    PtiloDockedDetailRow(
                        layout = if (showDetailPlaceholder) configuredDetailLayout else detailLayout,
                        motion = motion,
                        // 仅在不承载详情的 Tab 让出宽度；搜索标签气泡覆盖时保持挂载以避免关闭后重载。
                        detailEnabled = detailTabSupportsDetail,
                        detail = { renderSideInspector(contentPadding.calculateBottomPadding() + 16.dp) },
                    ) { contentModifier ->
                        PtiloHomeTabContent(activeTab, contentModifier) { tab ->
                            CompositionLocalProvider(
                                LocalWorkspaceActive provides (!workspaceManager.isWorkspaceFocused && tab == activeTab)
                            ) {
                                val renderSettingsPage: @Composable () -> Unit = {
                                    val settingsBack: (() -> Unit)? = when {
                                        activeTab == PtiloTab.ME && meSubDest == MeSubDestination.SETTINGS -> ({ meSubDest = MeSubDestination.ROOT })
                                        activeTab == PtiloTab.SETTINGS && PtiloTab.SETTINGS !in visibleTabs -> ({ activeTab = quickBackTab })
                                        else -> null
                                    }
                                    settingsDelegate.Content(
                                        bottomPadding = contentPadding.calculateBottomPadding() + 24.dp,
                                        onBack = settingsBack,
                                        onPopOutToBubble = popOutSettingsToBubble,
                                        onSubPageActiveChange = { settingsHasSubPage = it }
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
                                        onSelectIllust = { selectIllustSummary(it) },
                                        onQuickDownload = ::quickDownloadIllust,
                                        onSelectTagSearch = onTagSearch
                                    )

                                    PtiloTab.DISCOVER, PtiloTab.RANKING, PtiloTab.FOLLOWING -> DiscoverTabHost(
                                        tab = tab, shelfState = shelfState, restrict = discoverState.restrict.value,
                                        onSelectRestrict = { discoverState.load(DiscoverChannel.FOLLOWING, rankingPeriod, restrict = it) },
                                        channel = discoverChannel, period = rankingPeriod, selectedDate = discoverState.date.value,
                                        items = discoverItems, hasMore = discoverNextCursor != null, selectedId = selectedIllust?.id,
                                        settings = settings, windowTier = windowTier, isLoading = discoverLoading, error = discoverError,
                                        isLoggedIn = authStatus?.authenticated == true,
                                        bottomPadding = contentPadding.calculateBottomPadding() + 24.dp,
                                        onSelectChannel = { loadDiscover(channel = it, rankingPeriod, append = false) },
                                        onSelectPeriod = { loadDiscover(DiscoverChannel.RANKING, period = it, append = false) },
                                        onSelectDate = { discoverState.load(DiscoverChannel.RANKING, rankingPeriod, append = false, forceRefresh = true, date = it) },
                                        onRefresh = { shapeProvider.onFeedRefreshed(); loadDiscover(discoverChannel, rankingPeriod, append = false, forceRefresh = true) },
                                        onLoadMore = { loadDiscover(discoverChannel, rankingPeriod, append = true) },
                                        onOpenLogin = { showAuthDialog = true },
                                        onOpenPictureSearch = { navigateToSearch(targetMode = 0) },
                                        onSearchPictureTag = onTagSearch, onSelectIllust = { selectIllustSummary(it) }, onQuickDownload = ::quickDownloadIllust,
                                        selectedArtworkKey = selectedArtwork?.key, onSelectArtwork = { selectArtworkItem(it) }, onQuickDownloadArtwork = ::quickDownloadArtwork
                                    )
                                    PtiloTab.SEARCH -> searchDelegate(mainSearch).Content(
                                        selectedId = selectedIllust?.id, selectedArtworkKey = selectedArtwork?.key,
                                        bottomPadding = contentPadding.calculateBottomPadding() + 24.dp, onPopOutToBubble = popOutSearchToBubble,
                                        localRankingPresetId = localRankingPresetId, onLocalRankingPresetIdChange = ::selectLocalRankingPreset,
                                        onPopOutLocalRankingToBubble = popOutLocalRankingToBubble, onSelectIllust = { selectIllustSummary(it) }, onSelectArtwork = { selectArtworkItem(it) }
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
                                            showToastMessage("已清空浏览历史")
                                        },
                                        onOpenLogin = { showAuthDialog = true },
                                        onOpenPersonalProfile = { showPersonalProfile = true },
                                        onOpenFollowingUsers = { showFollowingUsers = true },
                                        onSelectIllust = { selectIllustSummary(it) },
                                        onQuickDownload = ::quickDownloadIllust
                                    )

                                    PtiloTab.DOWNLOADS -> PtiloDownloadsTabHost(
                                        tasks = tasks,
                                        settings = settings,
                                        windowTier = windowTier,
                                        selectedIllustId = selectedIllust?.id,
                                        bottomPadding = contentPadding.calculateBottomPadding() + 24.dp,
                                        downloadUseCases = downloadUseCases,
                                        onTasksUpdated = { tasks = it },
                                        onRetry = ::retryDownloadTasks,
                                        onOpenDownloadedWork = ::openDownloadedWork,
                                        onShowMessage = ::showToastMessage
                                    )

                                    PtiloTab.QUICK_REVIEW -> PtiloQuickReviewRoute(
                                        accountId = activeAccountId,
                                        settings = settings,
                                        windowTier = windowTier,
                                        selectedIllustId = selectedIllust?.id,
                                        bottomPadding = contentPadding.calculateBottomPadding() + 24.dp,
                                        pixiv = pixivUseCases,
                                        onOpenWork = { selectIllustSummary(it) },
                                        onQuickDownload = ::quickDownloadIllust,
                                        workspaceSession = activeQuickReviewSession,
                                        onShowMessage = { showToastMessage(it) },
                                        onUpdateSettings = { updated -> settings = updated; settingsRepository.save(updated) }
                                    )
                                    PtiloTab.STATS -> org.nsh07.pomodoro.ui.stats.PtiloStatisticsPage(
                                        accountId = activeAccountId,
                                        windowTier = windowTier,
                                        bottomPadding = contentPadding.calculateBottomPadding() + 24.dp,
                                        onSearchTag = onTagSearch,
                                        onShowMessage = { showToastMessage(it) }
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
                                            if (dest == MeSubDestination.QUICK_REVIEW && settings.navigation.specialPanelBubblesEnabled && settings.navigation.quickReviewInBubble) {
                                                showReviewBubble(null)
                                            } else if (dest == MeSubDestination.SETTINGS && shouldOpenSettingsInBubble(settings, visibleTabs)) {
                                                workspaceManager.openSpecialPanel(SpecialPanelKind.SETTINGS, singleInstance = true)
                                            } else {
                                                meSubDest = dest
                                                if (dest == MeSubDestination.LIBRARY) loadLibrary(librarySubTab)
                                                else if (dest == MeSubDestination.DOWNLOADS) tasks = downloadUseCases.listTasks().data?.items.orEmpty()
                                            }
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
                                            showToastMessage("已清空浏览历史")
                                        },
                                        onSelectIllust = { selectIllustSummary(it) },
                                        onQuickDownload = ::quickDownloadIllust,
                                        onUpdateSettings = { updated ->
                                            val appearanceChanged = updated.appearance != settings.appearance
                                            settings = updated
                                            settingsRepository.save(updated)
                                            if (appearanceChanged) onSyncPersistedAppearance(updated)
                                        },
                                        onShowMessage = { showToastMessage(it) },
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
                                            if (!openPtiloLocalDirectory(dirPath)) showToastMessage("下载目录：$dirPath")
                                        },
                                        renderSettingsPage = renderSettingsPage
                                    )

                                    PtiloTab.SETTINGS -> renderSettingsPage()
                                }
                            }
                        }
                    }

                    }
                }
                if (useMobileCollapsibleTopBar) PtiloMobileCollapsibleTopBarContainer(mobileTopBarScrollState, topBarColors.containerColor, { renderMainTopBar(false) }) { scaffoldBody() } else Box(modifier = Modifier.fillMaxSize().clipToBounds()) { scaffoldBody() }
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
                PtiloTopNotificationOverlayHost(notificationCenter = notificationCenter, startInset = animatedNavInset)
                // 详情与工作区必须同级：zIndex(20) 只能在同一父布局内盖住工作区(18)，否则快速回顾点作品只高亮卡片。
                CompositionLocalProvider(LocalTagSearchRouter provides (if (selectedNovel != null) novelTagRouter else illustTagRouter)) {
                    PtiloMainDetailLayer(
                        detailLayout = detailLayout, isPhone = isPhone,
                        windowTier = windowTier, motion = motion, settings = settings, selectedIllust = selectedIllust, selectedArtwork = selectedArtwork, selectedNovel = selectedNovel, artworkStack = detailSelection.liveArtworkStack, novelStack = detailSelection.liveNovelStack,
                        artistTarget = artistTarget, seriesTarget = seriesTarget, showCardCustomize = showCardCustomize, showDockCustomize = showDockCustomize,
                        showPersonalProfile = showPersonalProfile, showFollowingUsers = showFollowingUsers, showAuthDialog = showAuthDialog,
                        authStatus = authStatus, accounts = accounts, pixivUseCases = pixivUseCases, downloadUseCases = downloadUseCases,
                        authUseCases = authUseCases, bottomPadding = 16.dp,
                        onUpdateSettings = { updated -> settings = updated; settingsRepository.save(updated) },
                        onSelectIllust = { selectIllustSummary(it) }, onClearSelectedIllust = { detailSelection.clearAll() }, onNavigateBackDetail = { detailSelection.navigateBack() },
                        onShowMessage = { showToastMessage(it) },
                        onOpenArtist = { target -> openArtistWs(target.authorId, target.authorName) }, onOpenAuthor = ::openAuthorWs,
                        onOpenSeries = { sid, title -> seriesTarget = sid to title }, onSelectRelated = { detailSelection.pushRelatedIllust(it) }, onSelectRelatedArtwork = { detailSelection.pushRelatedArtwork(it) },
                        onOpenViewer = { target, pages, initial -> settings.rememberSocialImagePage(target.id, initial); viewerPageUrls = pages.ifEmpty { listOf(target.previewUrl) }; viewerInitialPage = initial; viewerIllust = target },
                        onSearchTag = onTagSearch,
                        onBookmarkUpdated = { toggled -> detailSelection.updateCurrentIllust(toggled); discoverItems = discoverItems.map { if (it.id == toggled.id) toggled else it }; mainSearch.updateIllust(toggled) },
                        onDownloadRequested = ::quickDownloadIllust, onDownloadArtwork = ::quickDownloadArtwork,
                        onStartReadingNovel = { openNovelWs(it.id, it.title, it.coverUrl) }, onPinNovelBubble = ::pinNovelBubble, onOpenNovelAuthor = ::openArtistWs, onSelectRelatedNovel = { detailSelection.pushRelatedNovel(it) },
                        onNovelTagClick = onNovelTagSearch, onNovelBookmarkUpdated = { toggled -> detailSelection.updateCurrentNovel(toggled); novelNavigation.updateBookmark(toggled) },
                        onRequireAuth = { showAuthDialog = true }, onCollapsePlaceholder = { detailSidebarClosed = true },
                        onClearArtistTarget = modalOverlaysState.dismissArtistTarget, onClearSeriesTarget = modalOverlaysState.dismissSeriesTarget,
                        onDismissCardCustomize = modalOverlaysState.dismissCardCustomize, onDismissDockCustomize = modalOverlaysState.dismissDockCustomize,
                        onDismissPersonalProfile = modalOverlaysState.dismissPersonalProfile, onOpenFollowingUsers = { showFollowingUsers = true },
                        onDismissFollowingUsers = modalOverlaysState.dismissFollowingUsers, onSelectFollowingUser = { uid, name -> showFollowingUsers = false; openArtistWs(uid, name) },
                        onDismissAuthDialog = modalOverlaysState.dismissAuthDialog, onOpenAccountManage = { showAuthDialog = true },
                        onRefreshAuth = { refreshAuth(); Unit }, onReloadDiscover = { loadDiscover(discoverChannel, rankingPeriod) },
                        spotlightContext = detailSpotlightContext, isWorkspaceFocused = workspaceManager.isWorkspaceFocused
                    )
                }
                val wsTagRouter = if (workspaceManager.activeWorkspace?.let { it.kind == WorkspaceKind.NOVEL || it.kind == WorkspaceKind.NOVEL_SERIES || it.activeNovel != null || it.specialPanelNovel != null } == true) novelTagRouter else illustTagRouter
                CompositionLocalProvider(LocalTagSearchRouter provides wsTagRouter) {
                PtiloMainWorkspaceLayer(
                    manager = workspaceManager, accountId = activeAccountId,
                    settings = settings, pixivUseCases = pixivUseCases, downloadUseCases = downloadUseCases,
                    isPhone = isPhone, windowTier = windowTier, hasSideRail = effectiveSidebar, hideBubbleBar = reader.target != null || viewerIllust != null,
                    suppressPhoneFloatingBubble = if (showModalDetail) false else dockProfile.suppressPhoneFloatingBubble(isPhone),
                    collapsedTopBarActions = collapsedTopBarActions, mobileTopBarScrollState = mobileTopBarScrollState, topBarToolsExpanded = topBarToolsExpanded, onTopBarToolsExpandedChange = { topBarToolsExpanded = it },
                    backHandlerEnabled = !modalOverlaysState.hasActiveDialog && viewerIllust == null && reader.target == null,
                    specialPanelSlots = specialPanelSlots,
                    onUpdateSettings = { updated -> settings = updated; settingsRepository.save(updated) },
                    onQuickDownload = ::quickDownloadIllust,
                    onOpenSeries = { sid, title -> seriesTarget = sid to title },
                    onOpenViewer = { target, pages, initial -> settings.rememberSocialImagePage(target.id, initial); viewerPageUrls = pages.ifEmpty { listOf(target.previewUrl) }; viewerInitialPage = initial; viewerIllust = target },
                    onSearchTag = onTagSearch, onShowMessage = { showToastMessage(it) }, onRequireAuth = { showAuthDialog = true }
                )
                }
                PtiloGlobalHubOverlayHost(globalHubController, workspaceManager, settings, collapsedTopBarActions, useMobileCollapsibleTopBar && mobileTopBarScrollState.isCollapsed,
                    onUpdateSettings = { updated -> settings = updated; settingsRepository.save(updated) }, onOpenDiscoverFeed = { handleSelectTab(PtiloTab.DISCOVER) })
                // 查看器必须位于画师工作区之上，否则从工作区详情打开的大图会被整层遮住。
                PtiloImageViewerLayer(
                    viewerIllust = viewerIllust, viewerPageUrls = viewerPageUrls, viewerInitialPage = viewerInitialPage,
                    accountId = activeAccountId,
                    settings = settings, isPhone = isPhone, motion = motion,
                    pixivUseCases = pixivUseCases, downloadUseCases = downloadUseCases,
                    onClearViewer = { viewerIllust = null },
                    onRefreshTasks = { tasks = downloadUseCases.listTasks().data?.items.orEmpty() },
                    onShowMessage = { showToastMessage(it) },
                    onUpdateSettings = { updated -> settings = updated; settingsRepository.save(updated) },
                    onOpenSeriesIllust = { target ->
                        viewerPageUrls = target.pageUrls.ifEmpty { listOf(target.previewUrl) }
                        viewerInitialPage = 0
                        viewerIllust = target
                    },
                    onSelectFollowingUser = { uid, name -> showFollowingUsers = false; openArtistWs(uid, name) }
                )
            }
            }
            }
        PtiloPlatformBackHandler(
            enabled = (workspaceManager.barState == BubbleBarVisualState.EXPANDED || topBarToolsExpanded),
            predictiveEnabled = settings.predictiveBackEnabled
        ) {
            workspaceManager.setBarState(BubbleBarVisualState.COLLAPSED)
            topBarToolsExpanded = false
        }
        PtiloMainBackHandlers(
            activeTab = activeTab,
            visibleTabs = visibleTabs,
            meSubDest = meSubDest,
            settings = settings,
            hasModalOverlay = topBarNavState.hasHigherPriorityOverlay,
            hasNestedSubPage = settingsHasSubPage || (activeTab == PtiloTab.DISCOVER && shelfState.activeSubChannel.value != null),
            showExitConfirmDialog = showExitConfirmDialog,
            onPopMeSub = { meSubDest = MeSubDestination.ROOT },
            onPopQuickTopBarPage = { activeTab = quickBackTab },
            onRequestExitConfirm = { showExitConfirmDialog = true },
            onDismissExitConfirm = { showExitConfirmDialog = false },
            onExitApp = onExitApp
        )
            }
        reader.target?.let { target ->
            PtiloNovelReader(pixivUseCases, target.novelId, target.accountId, settings, reader::close,
                { showToastMessage(it) }, target.markerPage)
        }
    }
    }
    }
    }
}
