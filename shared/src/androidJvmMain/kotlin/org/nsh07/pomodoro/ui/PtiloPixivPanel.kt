package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.nsh07.pomodoro.ui.theme.CustomColors.topBarColors
import org.ptilo.core.application.AuthUseCases
import org.ptilo.core.application.DownloadAndTaskUseCases
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.SettingsUseCases
import org.ptilo.core.contracts.DiagnosticReportDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.TrendingTagDto
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.domain.AiFilterMode
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import org.ptilo.core.domain.DockStyle
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.R18FilterMode
import org.ptilo.core.domain.SearchPreset
import org.ptilo.core.domain.SearchSizeFilter
import org.ptilo.core.domain.SearchSortType
import org.ptilo.core.domain.SearchTargetType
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
    shaftCacheSource: org.ptilo.infrastructure.storage.ShaftRecommendationCacheSource = koinInject()
) {
    val scope = rememberCoroutineScope()
    val motion = motionScheme
    val strings = LocalPtiloStrings.current

    var settings by remember { mutableStateOf(settingsRepository.load()) }
    var activeTab by remember {
        val initial = resolveDockTabOrder(settings)
            .mapNotNull { name -> PtiloTab.entries.find { it.name == name } }
            .firstOrNull { it == PtiloTab.DISCOVER || it == PtiloTab.ME || it.name !in settings.dockHiddenTabs }
            ?: PtiloTab.DISCOVER
        mutableStateOf(initial)
    }
    var meSubDest by remember { mutableStateOf(MeSubDestination.ROOT) }
    var quickBackTab by remember { mutableStateOf(PtiloTab.DISCOVER) }

    var authStatus by remember { mutableStateOf(authUseCases.status().data) }
    var accounts by remember { mutableStateOf(authUseCases.listAccounts().data.orEmpty()) }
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
    var showRecommendationHistory by remember { mutableStateOf(false) }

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
        val first = if (resolveTabOrder(settings, PtiloTabGroups.SEARCH_MODE).firstOrNull() == "USER") 1 else 0
        mutableIntStateOf(first)
    } // 0 = 插画, 1 = 画师
    var searchQuery by remember { mutableStateOf("") }
    var searchSort by remember { mutableStateOf(SearchSortType.DATE_DESC) }
    var searchTarget by remember { mutableStateOf(SearchTargetType.PARTIAL_MATCH_FOR_TAGS) }
    var searchAi by remember { mutableStateOf(AiFilterMode.DO_NOT_FILTER) }
    var searchR18 by remember { mutableStateOf(R18FilterMode.ALL) }
    var searchSize by remember { mutableStateOf(SearchSizeFilter.ALL) }
    var searchMinBookmarks by remember { mutableIntStateOf(0) }
    var searchStartDate by remember { mutableStateOf<String?>(null) }
    var searchEndDate by remember { mutableStateOf<String?>(null) }
    var searchDateRangeLabel by remember { mutableStateOf<String?>(null) }
    var activePresetId by remember { mutableStateOf<String?>(null) }
    var checkingSearchPresets by remember { mutableStateOf(false) }
    var searchItems by remember { mutableStateOf<List<IllustSummaryDto>>(emptyList()) }
    var searchNextCursor by remember { mutableStateOf<String?>(null) }
    var userSearchItems by remember { mutableStateOf<List<UserSummaryDto>>(emptyList()) }
    var trendingTags by remember { mutableStateOf<List<TrendingTagDto>>(emptyList()) }
    var searchLoading by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }

    var selectedIllust by remember { mutableStateOf<IllustSummaryDto?>(null) }
    var viewerIllust by remember { mutableStateOf<IllustSummaryDto?>(null) }
    var viewerPageUrls by remember { mutableStateOf<List<String>>(emptyList()) }
    var viewerInitialPage by remember { mutableIntStateOf(0) }
    var artistTarget by remember { mutableStateOf<Pair<Long, String>?>(null) }
    var seriesTarget by remember { mutableStateOf<Pair<Long, String>?>(null) }
    var showCardCustomize by remember { mutableStateOf(false) }
    var showDockCustomize by remember { mutableStateOf(false) }
    var tasks by remember { mutableStateOf(downloadUseCases.listTasks().data?.items.orEmpty()) }
    var diagnostics by remember { mutableStateOf<DiagnosticReportDto?>(null) }
    var diagLoading by remember { mutableStateOf(false) }
    var snackbarMessage by remember { mutableStateOf<String?>(null) }
    var showExitConfirmDialog by remember { mutableStateOf(false) }


    fun refreshAuth() {
        authStatus = authUseCases.status().data
        accounts = authUseCases.listAccounts().data.orEmpty()
        discoverState.resetAccount()
        selectedIllust = null
        viewerIllust = null
        showRecommendationHistory = false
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

    fun executeSearch(
        query: String = searchQuery,
        append: Boolean = false,
        sortOverride: SearchSortType = searchSort,
        targetOverride: SearchTargetType = searchTarget,
        aiOverride: AiFilterMode = searchAi,
        r18Override: R18FilterMode = searchR18,
        sizeOverride: SearchSizeFilter = searchSize,
        minBookmarksOverride: Int = searchMinBookmarks,
        startDateOverride: String? = searchStartDate,
        endDateOverride: String? = searchEndDate,
        presetIdToSync: String? = activePresetId
    ) {
        val trimmed = query.trim()
        searchQuery = trimmed
        if (trimmed.isBlank()) return
        if (!append) {
            val nextHist = (listOf(trimmed) + settings.searchHistory.filterNot { it == trimmed }).take(20)
            if (nextHist != settings.searchHistory) {
                val updated = settings.copy(searchHistory = nextHist)
                settings = updated
                settingsRepository.save(updated)
            }
        }
        searchLoading = true
        searchError = null
        val cursorToUse = if (append) searchNextCursor else null
        scope.launch {
            if (searchMode == 1) {
                val resp = pixivUseCases.searchUsers(query = trimmed, limit = 30)
                if (resp.ok) {
                    val users = resp.data?.items.orEmpty()
                    userSearchItems = users
                    PtiloDesktopImageCache.prefetch(users.map { it.avatarUrl }, settings, maxCount = 16)
                } else searchError = resp.error?.message ?: "搜索画师失败"
                searchNextCursor = null
            } else {
                val resp = pixivUseCases.searchIllustrations(
                    query = trimmed,
                    sort = sortOverride,
                    aiFilter = aiOverride,
                    r18Filter = r18Override,
                    sizeFilter = sizeOverride,
                    searchTarget = targetOverride,
                    startDate = startDateOverride,
                    endDate = endDateOverride,
                    minBookmarks = minBookmarksOverride,
                    limit = 40,
                    cursor = cursorToUse
                )
                if (resp.ok) {
                    val incoming = resp.data?.items.orEmpty()
                    val merged = if (append) (searchItems + incoming).distinctBy { it.id } else incoming
                    searchItems = merged
                    searchNextCursor = resp.data?.nextCursor
                    PtiloDesktopImageCache.prefetch(incoming.map { it.previewUrl }, settings, maxCount = 16)
                    if (!append && presetIdToSync != null) {
                        val now = System.currentTimeMillis()
                        val updatedPresets = settings.searchPresets.map { p ->
                            if (p.id == presetIdToSync) {
                                p.copy(
                                    lastKnownCount = incoming.size,
                                    lastTopIllustId = incoming.firstOrNull()?.id ?: p.lastTopIllustId,
                                    lastCheckedAt = now,
                                    unreadNewCount = 0,
                                    countDelta = 0
                                )
                            } else p
                        }
                        val updated = settings.copy(searchPresets = updatedPresets)
                        settings = updated
                        settingsRepository.save(updated)
                    }
                } else {
                    searchError = resp.error?.message ?: "搜索失败"
                }
            }
            searchLoading = false
        }
    }

    fun checkSearchPresetsUpdates(force: Boolean = false) {
        if (checkingSearchPresets) return
        checkingSearchPresets = true
        scope.launch {
            val (updatedPresets, updatedCount) = checkSearchPresetsForUpdates(pixivUseCases, settings.searchPresets, force)
            checkingSearchPresets = false
            if (updatedCount < 0) {
                if (force) snackbarMessage = "没有可检查的自动监测预设"
                return@launch
            }
            val nextSettings = settings.copy(searchPresets = updatedPresets)
            settings = nextSettings
            settingsRepository.save(nextSettings)
            if (force || updatedCount > 0) {
                snackbarMessage = if (updatedCount > 0) {
                    "搜索预设检查完成：$updatedCount 个预设发现新作品或数量更新"
                } else {
                    "搜索预设检查完成，暂无新增更新"
                }
            }
        }
    }

    LaunchedEffect(activeTab, settings.searchPresets.size) {
        if (activeTab == PtiloTab.SEARCH && settings.searchPresets.any { it.autoCheckEnabled }) {
            checkSearchPresetsUpdates(force = false)
        }
    }

    LaunchedEffect(Unit) {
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

    ProvideExpressiveShapes(settings = settings) {
    val shapeProvider = LocalExpressiveShapeProvider.current
    var tabSwitchInitialized by remember { mutableStateOf(false) }
    LaunchedEffect(activeTab) {
        showRecommendationHistory = false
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

        // 手机档强制底部导航不常驻侧栏；平板/桌面尊重自定义 DockStyle
        val effectiveDockStyle = if (isPhone && settings.dockStyle == DockStyle.SIDE_RAIL) {
            DockStyle.FLOATING_BOTTOM
        } else {
            settings.dockStyle
        }
        val effectiveSidebar = effectiveDockStyle == DockStyle.SIDE_RAIL

        val visibleTabs = remember(settings.dockTabOrder, settings.dockHiddenTabs, settings.searchAsTab, settings.downloadsAsTab, settings.settingsAsTab) {
            resolveDockTabOrder(settings)
                .mapNotNull { name -> PtiloTab.entries.find { it.name == name } }
                .filter { tab ->
                    when (tab) {
                        PtiloTab.DISCOVER, PtiloTab.ME -> true
                        PtiloTab.SEARCH -> settings.searchAsTab || tab.name !in settings.dockHiddenTabs
                        PtiloTab.DOWNLOADS -> settings.downloadsAsTab || tab.name !in settings.dockHiddenTabs
                        PtiloTab.SETTINGS -> settings.settingsAsTab || tab.name !in settings.dockHiddenTabs
                        else -> tab.name !in settings.dockHiddenTabs
                    }
                }
        }

        fun handleSelectTab(tab: PtiloTab) {
            val reselectMe = tab == PtiloTab.ME && activeTab == PtiloTab.ME
            activeTab = tab
            if (reselectMe) meSubDest = MeSubDestination.ROOT
            when (tab) {
                PtiloTab.DISCOVER -> loadDiscover(DiscoverChannel.RECOMMENDED, rankingPeriod)
                PtiloTab.RANKING -> loadDiscover(DiscoverChannel.RANKING, rankingPeriod)
                PtiloTab.FOLLOWING -> loadDiscover(DiscoverChannel.FOLLOWING, rankingPeriod)
                PtiloTab.DOWNLOADS -> tasks = downloadUseCases.listTasks().data?.items.orEmpty()
                PtiloTab.LIBRARY -> loadLibrary(librarySubTab)
                else -> Unit
            }
        }

        val isFeedTab = activeTab == PtiloTab.DISCOVER || activeTab == PtiloTab.RANKING || activeTab == PtiloTab.FOLLOWING
        val isMeLibrary = activeTab == PtiloTab.ME && meSubDest == MeSubDestination.LIBRARY
        val showIllustDetail = selectedIllust != null && (isFeedTab || activeTab == PtiloTab.SEARCH || activeTab == PtiloTab.LIBRARY || isMeLibrary)
        val effectiveDetailStyle = if (isPhone) DetailPresentationStyle.DOME_SHEET else settings.detailPresentationStyle
        val showPinnedLeft = showIllustDetail && effectiveDetailStyle == DetailPresentationStyle.SIDE_PANEL && settings.detailSidebarSide == DetailSidebarSide.LEFT
        val showPinnedRight = showIllustDetail && effectiveDetailStyle == DetailPresentationStyle.SIDE_PANEL && settings.detailSidebarSide == DetailSidebarSide.RIGHT

        @Composable
        fun renderInspector(presentationStyle: DetailPresentationStyle, isWideOverlay: Boolean, bottomPadding: Dp = 16.dp) {
            selectedIllust?.let { illust ->
                IllustInspectorPane(
                    illust = illust,
                    settings = settings,
                    pixivUseCases = pixivUseCases,
                    bottomPadding = bottomPadding,
                    presentationStyle = presentationStyle,
                    sidebarSide = settings.detailSidebarSide,
                    isPhone = isPhone,
                    isWideOverlay = isWideOverlay,
                    onChangeStyle = { nextStyle, nextSide ->
                        val updated = settings.copy(detailPresentationStyle = nextStyle, detailSidebarSide = nextSide)
                        settings = updated
                        settingsRepository.save(updated)
                    },
                    onClose = { selectedIllust = null },
                    onOpenArtist = {
                        if (illust.authorId > 0L) artistTarget = illust.authorId to illust.authorName
                    },
                    onOpenSeries = { sid, stitle -> seriesTarget = sid to stitle },
                    onSelectRelated = { related -> selectedIllust = related },
                    onOpenViewer = { pages, initialIdx ->
                        viewerPageUrls = pages.ifEmpty { listOf(illust.previewUrl) }
                        viewerInitialPage = initialIdx
                        viewerIllust = illust
                    },
                    onTagClick = { tag ->
                        if (presentationStyle != DetailPresentationStyle.SIDE_PANEL) selectedIllust = null
                        activeTab = PtiloTab.SEARCH
                        executeSearch(tag)
                    },
                    onBookmark = {
                        scope.launch {
                            val res = if (illust.isBookmarked) pixivUseCases.removeBookmark(illust.id)
                            else pixivUseCases.addBookmark(illust.id)
                            if (res.ok) {
                                val toggled = illust.copy(isBookmarked = !illust.isBookmarked)
                                selectedIllust = toggled
                                discoverItems = discoverItems.map { if (it.id == illust.id) toggled else it }
                                searchItems = searchItems.map { if (it.id == illust.id) toggled else it }
                                snackbarMessage = if (toggled.isBookmarked) "已收藏 #${illust.id}" else "已取消收藏"
                            } else {
                                snackbarMessage = res.error?.message
                                if (res.error?.code?.name == "UNAUTHORIZED") showAuthDialog = true
                            }
                        }
                    },
                    onDownload = {
                        scope.launch {
                            snackbarMessage = "开始下载 #${illust.id}..."
                            val res = downloadUseCases.downloadIllustration(illust.id, executeNow = true)
                            tasks = downloadUseCases.listTasks().data?.items.orEmpty()
                            snackbarMessage = if (res.ok) "已下载 #${illust.id}" else res.error?.message
                        }
                    }
                )
            }
        }

        Row(modifier = Modifier.fillMaxSize()) {
            // 平板/桌面可选左侧 Expressive 导航栏（手机档自动收起不常驻）
            AnimatedVisibility(
                visible = effectiveSidebar,
                enter = androidx.compose.animation.expandHorizontally(motion.defaultSpatialSpec()),
                exit = androidx.compose.animation.shrinkHorizontally(motion.defaultSpatialSpec())
            ) {
                PtiloNavigationRailBar(
                    visibleTabs = visibleTabs,
                    activeTab = activeTab,
                    settings = settings,
                    windowTier = windowTier,
                    onTabSelect = ::handleSelectTab,
                    onOpenDockCustomize = { showDockCustomize = true },
                    onToggleExpand = {
                        val updated = settings.copy(sidebarExpanded = !settings.sidebarExpanded)
                        settings = updated
                        settingsRepository.save(updated)
                    }
                )
            }

            Scaffold(
                containerColor = topBarColors.containerColor,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                topBar = {
                    val isInMeSub = activeTab == PtiloTab.ME && meSubDest != MeSubDestination.ROOT
                    val isInQuickTopBarPage = (activeTab == PtiloTab.SEARCH || activeTab == PtiloTab.DOWNLOADS) && activeTab !in visibleTabs
                    val hideTopBar = activeTab == PtiloTab.SETTINGS || (activeTab == PtiloTab.ME && meSubDest == MeSubDestination.SETTINGS)
                    val activeDownloadCount = tasks.count { it.state == "QUEUED" || it.state == "RUNNING" }
                    if (!hideTopBar) {
                        PtiloMainTopBar(
                            activeTab = activeTab,
                            settings = settings,
                            windowTier = windowTier,
                            effectiveSidebar = effectiveSidebar,
                            authStatus = authStatus,
                            snackbarMessage = snackbarMessage,
                            searchQuery = searchQuery,
                            activeDownloadCount = activeDownloadCount,
                            showBackButton = isInMeSub || isInQuickTopBarPage,
                            subPageTitle = when { isInMeSub -> meSubDest.title; isInQuickTopBarPage -> activeTab.label(strings); else -> null },
                            onBack = { if (isInMeSub) meSubDest = MeSubDestination.ROOT else if (isInQuickTopBarPage) activeTab = quickBackTab },
                            onSearchQueryChange = { searchQuery = it; activePresetId = null },
                            onSubmitSearch = { q ->
                                if (activeTab != PtiloTab.SEARCH) quickBackTab = activeTab
                                activeTab = PtiloTab.SEARCH; executeSearch(q, append = false)
                            },
                            onOpenSearchPage = { if (activeTab != PtiloTab.SEARCH) quickBackTab = activeTab; activeTab = PtiloTab.SEARCH },
                            onOpenDownloads = {
                                if (activeTab != PtiloTab.DOWNLOADS) quickBackTab = activeTab
                                tasks = downloadUseCases.listTasks().data?.items.orEmpty(); activeTab = PtiloTab.DOWNLOADS
                            },
                            onOpenSettings = { if (activeTab != PtiloTab.SETTINGS) quickBackTab = activeTab; activeTab = PtiloTab.SETTINGS },
                            onAccountClick = { if (authStatus?.authenticated == true && authStatus?.activeAccount != null) showPersonalProfile = true else showAuthDialog = true }
                        )
                    }
                },
                bottomBar = {
                    if (!effectiveSidebar) {
                        PtiloBottomDockBar(
                            visibleTabs = visibleTabs,
                            activeTab = activeTab,
                            settings = settings,
                            windowTier = windowTier,
                            onTabSelect = ::handleSelectTab
                        )
                    }
                }
            ) { contentPadding ->
                Row(modifier = Modifier.fillMaxSize().padding(top = contentPadding.calculateTopPadding())) {
                    // 左侧栏 Pin 样式
                    AnimatedVisibility(
                        visible = showPinnedLeft,
                        enter = fadeIn(motion.fastEffectsSpec()) + slideInHorizontally(motion.defaultSpatialSpec()) { -it },
                        exit = fadeOut(motion.fastEffectsSpec()) + slideOutHorizontally(motion.defaultSpatialSpec()) { -it }
                    ) {
                        renderInspector(DetailPresentationStyle.SIDE_PANEL, isWideOverlay = false, bottomPadding = contentPadding.calculateBottomPadding() + 16.dp)
                    }

                    val tabStateHolder = rememberSaveableStateHolder()
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        AnimatedContent(
                            targetState = activeTab,
                            transitionSpec = {
                                fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.defaultEffectsSpec())
                            }
                        ) { tab ->
                            tabStateHolder.SaveableStateProvider(key = tab.name) {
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
                                    onExportJson = { settingsUseCases.exportJson().data?.get("json").orEmpty() },
                                    onImportJson = { raw ->
                                        val res = settingsUseCases.importJson(raw)
                                        if (res.ok) {
                                            val reloaded = settingsRepository.load()
                                            settings = reloaded
                                            onSyncPersistedAppearance(reloaded)
                                            snackbarMessage = strings.restoreFileSuccess
                                        }
                                        res.ok
                                    }
                                )
                            }

                            if (showRecommendationHistory) {
                                key(authStatus?.activeAccount?.userId) {
                                    RecommendationHistoryPage(
                                        accountId = authStatus?.activeAccount?.userId,
                                        settings = settings, pixiv = pixivUseCases, shaftSource = shaftCacheSource,
                                        bottomPadding = contentPadding.calculateBottomPadding() + 24.dp,
                                        detailOpen = selectedIllust != null,
                                        onBack = { showRecommendationHistory = false },
                                        onSelectIllust = { selectedIllust = it },
                                        onQuickDownload = { illust -> scope.launch {
                                            val result = downloadUseCases.downloadIllustration(illust.id, executeNow = true)
                                            tasks = downloadUseCases.listTasks().data?.items.orEmpty()
                                            snackbarMessage = if (result.ok) "已下载 #${illust.id}" else result.error?.message
                                        } },
                                        onUpdateSettings = { settings = it; settingsRepository.save(it) }
                                    )
                                }
                            } else when (tab) {
                                PtiloTab.DISCOVER, PtiloTab.RANKING, PtiloTab.FOLLOWING -> DiscoverPage(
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
                                    onOpenRecommendationHistory = { showRecommendationHistory = true },
                                    onSelectIllust = { selectedIllust = it },
                                    onQuickDownload = { illust ->
                                        scope.launch {
                                            snackbarMessage = "开始下载 #${illust.id}..."
                                            val res = downloadUseCases.downloadIllustration(illust.id, executeNow = true)
                                            tasks = downloadUseCases.listTasks().data?.items.orEmpty()
                                            snackbarMessage = if (res.ok) "已下载 #${illust.id}" else res.error?.message
                                        }
                                    }
                                )

                                PtiloTab.SEARCH -> SearchPage(
                                    mode = searchMode,
                                    query = searchQuery,
                                    sort = searchSort,
                                    searchTarget = searchTarget,
                                    ai = searchAi,
                                    r18 = searchR18,
                                    sizeFilter = searchSize,
                                    minBookmarks = searchMinBookmarks,
                                    startDate = searchStartDate,
                                    endDate = searchEndDate,
                                    dateRangeLabel = searchDateRangeLabel,
                                    items = searchItems,
                                    userItems = userSearchItems,
                                    trendingTags = trendingTags,
                                    hasMore = searchMode == 0 && searchNextCursor != null,
                                    selectedId = selectedIllust?.id,
                                    settings = settings,
                                    windowTier = windowTier,
                                    isLoading = searchLoading,
                                    checkingPresets = checkingSearchPresets,
                                    error = searchError,
                                    bottomPadding = contentPadding.calculateBottomPadding() + 24.dp,
                                    onModeChange = { next ->
                                        searchMode = next
                                        if (searchQuery.isNotBlank()) executeSearch(searchQuery, append = false)
                                    },
                                    onQueryChange = { searchQuery = it; activePresetId = null },
                                    onSearch = { executeSearch(it, append = false) },
                                    onTogglePinQuery = { q ->
                                        val nextPinned = if (q in settings.pinnedSearches) settings.pinnedSearches - q else (listOf(q) + settings.pinnedSearches).take(16)
                                        val updated = settings.copy(pinnedSearches = nextPinned)
                                        settings = updated
                                        settingsRepository.save(updated)
                                    },
                                    onClearSearchHistory = {
                                        val updated = settings.copy(searchHistory = emptyList())
                                        settings = updated
                                        settingsRepository.save(updated)
                                    },
                                    onLoadMore = { executeSearch(searchQuery, append = true) },
                                    onSortChange = { searchSort = it; if (searchQuery.isNotBlank()) executeSearch(append = false, sortOverride = it) },
                                    onSearchTargetChange = { searchTarget = it; if (searchQuery.isNotBlank()) executeSearch(append = false, targetOverride = it) },
                                    onAiChange = { searchAi = it; if (searchQuery.isNotBlank()) executeSearch(append = false, aiOverride = it) },
                                    onR18Change = { searchR18 = it; if (searchQuery.isNotBlank()) executeSearch(append = false, r18Override = it) },
                                    onSizeFilterChange = { searchSize = it; if (searchQuery.isNotBlank()) executeSearch(append = false, sizeOverride = it) },
                                    onMinBookmarksChange = { searchMinBookmarks = it; if (searchQuery.isNotBlank()) executeSearch(append = false, minBookmarksOverride = it) },
                                    onDateRangeChange = { sDate, eDate, label ->
                                        searchStartDate = sDate
                                        searchEndDate = eDate
                                        searchDateRangeLabel = label
                                        if (searchQuery.isNotBlank()) {
                                            executeSearch(append = false, startDateOverride = sDate, endDateOverride = eDate)
                                        }
                                    },
                                    onSavePreset = { presetName, autoCheck ->
                                        val newPreset = buildNewSearchPreset(
                                            presetName, searchQuery, searchSort, searchTarget, searchAi, searchR18,
                                            searchSize, searchMinBookmarks, searchDateRangeLabel, searchStartDate,
                                            searchEndDate, searchItems, autoCheck
                                        )
                                        val updated = settings.copy(searchPresets = listOf(newPreset) + settings.searchPresets.take(29))
                                        settings = updated
                                        settingsRepository.save(updated)
                                        activePresetId = newPreset.id
                                        snackbarMessage = "已保存搜索预设「$presetName」"
                                    },
                                    onApplyPreset = { preset ->
                                        searchMode = 0
                                        searchQuery = preset.query
                                        searchSort = preset.sort
                                        searchTarget = preset.searchTarget
                                        searchAi = preset.aiFilter
                                        searchR18 = preset.r18Filter
                                        searchSize = preset.sizeFilter
                                        searchMinBookmarks = preset.minBookmarks
                                        searchStartDate = preset.startDate
                                        searchEndDate = preset.endDate
                                        searchDateRangeLabel = preset.dateRangeLabel
                                        activePresetId = preset.id
                                        executeSearch(
                                            query = preset.query,
                                            append = false,
                                            sortOverride = preset.sort,
                                            targetOverride = preset.searchTarget,
                                            aiOverride = preset.aiFilter,
                                            r18Override = preset.r18Filter,
                                            sizeOverride = preset.sizeFilter,
                                            minBookmarksOverride = preset.minBookmarks,
                                            startDateOverride = preset.startDate,
                                            endDateOverride = preset.endDate,
                                            presetIdToSync = preset.id
                                        )
                                    },
                                    onDeletePreset = { presetId ->
                                        val updated = settings.copy(searchPresets = settings.searchPresets.filterNot { it.id == presetId })
                                        settings = updated
                                        settingsRepository.save(updated)
                                        if (activePresetId == presetId) activePresetId = null
                                        snackbarMessage = "已删除搜索预设"
                                    },
                                    onTogglePresetAutoCheck = { presetId ->
                                        val updatedPresets = settings.searchPresets.map { p ->
                                            if (p.id == presetId) p.copy(autoCheckEnabled = !p.autoCheckEnabled) else p
                                        }
                                        val updated = settings.copy(searchPresets = updatedPresets)
                                        settings = updated
                                        settingsRepository.save(updated)
                                    },
                                    onCheckPresetsNow = { checkSearchPresetsUpdates(force = true) },
                                    onOpenLogin = { showAuthDialog = true },
                                    onSelectIllust = { selectedIllust = it },
                                    onOpenArtist = { user -> artistTarget = user.id to user.name },
                                    onQuickDownload = { illust ->
                                        scope.launch {
                                            snackbarMessage = "开始下载 #${illust.id}..."
                                            val res = downloadUseCases.downloadIllustration(illust.id, executeNow = true)
                                            tasks = downloadUseCases.listTasks().data?.items.orEmpty()
                                            snackbarMessage = if (res.ok) "已下载 #${illust.id}" else res.error?.message
                                        }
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
                                    onQuickDownload = { illust ->
                                        scope.launch {
                                            snackbarMessage = "开始下载 #${illust.id}..."
                                            val res = downloadUseCases.downloadIllustration(illust.id, executeNow = true)
                                            tasks = downloadUseCases.listTasks().data?.items.orEmpty()
                                            snackbarMessage = if (res.ok) "已下载 #${illust.id}" else res.error?.message
                                        }
                                    }
                                )

                                PtiloTab.NOVELS -> PtiloNovelScreen(
                                    pixivUseCases = pixivUseCases,
                                    settings = settings,
                                    windowTier = windowTier,
                                    bottomPadding = contentPadding.calculateBottomPadding() + 24.dp,
                                    onUpdateSettings = { updated ->
                                        settings = updated
                                        settingsRepository.save(updated)
                                    },
                                    onOpenLogin = { showAuthDialog = true },
                                    onShowMessage = { snackbarMessage = it }
                                )

                                PtiloTab.DOWNLOADS -> DownloadsPage(
                                    tasks = tasks,
                                    settings = settings,
                                    bottomPadding = contentPadding.calculateBottomPadding() + 24.dp,
                                    onRefresh = { tasks = downloadUseCases.listTasks().data?.items.orEmpty() },
                                    onCancel = { id ->
                                        downloadUseCases.cancelTask(id)
                                        tasks = downloadUseCases.listTasks().data?.items.orEmpty()
                                    },
                                    onOpenFolder = {
                                        val fs = defaultPlatformFileSystem()
                                        val dirPath = fs.ensureDirectory(
                                            settings.desktopDownloadDir.ifBlank { fs.defaultDownloadsDir() }
                                        )
                                        if (!openPtiloLocalDirectory(dirPath)) {
                                            snackbarMessage = "下载目录：$dirPath"
                                        }
                                    }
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
                                    onOpenAuth = { showAuthDialog = true },
                                    onOpenPersonalProfile = { showPersonalProfile = true },
                                    onOpenFollowingUsers = { showFollowingUsers = true },
                                    onNavigateSub = { dest ->
                                        meSubDest = dest
                                        if (dest == MeSubDestination.LIBRARY) loadLibrary(librarySubTab)
                                        else if (dest == MeSubDestination.DOWNLOADS) tasks = downloadUseCases.listTasks().data?.items.orEmpty()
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
                                    onQuickDownload = { illust ->
                                        scope.launch {
                                            snackbarMessage = "开始下载 #${illust.id}..."
                                            val res = downloadUseCases.downloadIllustration(illust.id, executeNow = true)
                                            tasks = downloadUseCases.listTasks().data?.items.orEmpty()
                                            snackbarMessage = if (res.ok) "已下载 #${illust.id}" else res.error?.message
                                        }
                                    },
                                    onUpdateSettings = { updated -> settings = updated; settingsRepository.save(updated) },
                                    onShowMessage = { snackbarMessage = it },
                                    onRefreshTasks = { tasks = downloadUseCases.listTasks().data?.items.orEmpty() },
                                    onCancelTask = {
                                        downloadUseCases.cancelTask(it)
                                        tasks = downloadUseCases.listTasks().data?.items.orEmpty()
                                    },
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
                        }
                    }

                    // 右侧栏 Pin 样式
                    AnimatedVisibility(
                        visible = showPinnedRight,
                        enter = fadeIn(motion.fastEffectsSpec()) + slideInHorizontally(motion.defaultSpatialSpec()) { it },
                        exit = fadeOut(motion.fastEffectsSpec()) + slideOutHorizontally(motion.defaultSpatialSpec()) { it }
                    ) {
                        renderInspector(DetailPresentationStyle.SIDE_PANEL, isWideOverlay = false, bottomPadding = contentPadding.calculateBottomPadding() + 16.dp)
                    }
                }
            }
        }

        PtiloMainOverlays(
            showIllustDetail = showIllustDetail,
            effectiveDetailStyle = effectiveDetailStyle,
            isPhone = isPhone,
            windowTier = windowTier,
            motion = motion,
            settings = settings,
            selectedIllust = selectedIllust,
            viewerIllust = viewerIllust,
            viewerPageUrls = viewerPageUrls,
            viewerInitialPage = viewerInitialPage,
            artistTarget = artistTarget,
            seriesTarget = seriesTarget,
            showCardCustomize = showCardCustomize,
            showDockCustomize = showDockCustomize,
            showPersonalProfile = showPersonalProfile,
            showFollowingUsers = showFollowingUsers,
            showAuthDialog = showAuthDialog,
            authStatus = authStatus,
            accounts = accounts,
            pixivUseCases = pixivUseCases,
            downloadUseCases = downloadUseCases,
            authUseCases = authUseCases,
            renderInspector = { style, wide, pad -> renderInspector(style, wide, pad) },
            onSelectIllust = { selectedIllust = it },
            onClearSelectedIllust = { selectedIllust = null },
            onClearViewer = { viewerIllust = null },
            onRefreshTasks = { tasks = downloadUseCases.listTasks().data?.items.orEmpty() },
            onShowMessage = { snackbarMessage = it },
            onClearArtistTarget = { artistTarget = null },
            onClearSeriesTarget = { seriesTarget = null },
            onDismissCardCustomize = { showCardCustomize = false },
            onDismissDockCustomize = { showDockCustomize = false },
            onDismissPersonalProfile = { showPersonalProfile = false },
            onOpenFollowingUsers = { showFollowingUsers = true },
            onDismissFollowingUsers = { showFollowingUsers = false },
            onSelectFollowingUser = { uid, name -> showFollowingUsers = false; artistTarget = uid to name },
            onDismissAuthDialog = { showAuthDialog = false },
            onOpenAccountManage = { showAuthDialog = true },
            onUpdateSettings = { updated -> settings = updated; settingsRepository.save(updated) },
            onRefreshAuth = { refreshAuth() },
            onReloadDiscover = { loadDiscover(discoverChannel, rankingPeriod) }
        )

        PtiloMainBackHandlers(
            activeTab = activeTab,
            visibleTabs = visibleTabs,
            meSubDest = meSubDest,
            settings = settings,
            hasModalOverlay = viewerIllust != null || selectedIllust != null || showAuthDialog || showPersonalProfile ||
                showFollowingUsers || showCardCustomize || showDockCustomize || seriesTarget != null || artistTarget != null || showRecommendationHistory,
            showExitConfirmDialog = showExitConfirmDialog,
            onPopMeSub = { meSubDest = MeSubDestination.ROOT },
            onPopQuickTopBarPage = { activeTab = quickBackTab },
            onRequestExitConfirm = { showExitConfirmDialog = true },
            onDismissExitConfirm = { showExitConfirmDialog = false },
            onExitApp = onExitApp
        )
    }
    }
}
