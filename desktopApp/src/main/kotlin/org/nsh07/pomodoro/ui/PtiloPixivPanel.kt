package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource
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
import org.ptilo.core.domain.SearchSortType
import org.ptilo.core.domain.SettingsRepository
import java.awt.Desktop
import java.io.File
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.menu
import tomato.shared.generated.resources.pfp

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
    authUseCases: AuthUseCases = koinInject(),
    pixivUseCases: PixivUseCases = koinInject(),
    downloadUseCases: DownloadAndTaskUseCases = koinInject(),
    settingsUseCases: SettingsUseCases = koinInject(),
    settingsRepository: SettingsRepository = koinInject()
) {
    val scope = rememberCoroutineScope()
    val motion = motionScheme
    val strings = LocalPtiloStrings.current

    var activeTab by remember { mutableStateOf(PtiloTab.DISCOVER) }
    var settings by remember { mutableStateOf(settingsRepository.load()) }

    var authStatus by remember { mutableStateOf(authUseCases.status().data) }
    var accounts by remember { mutableStateOf(authUseCases.listAccounts().data.orEmpty()) }
    var showAuthDialog by remember { mutableStateOf(false) }

    var discoverChannel by remember { mutableStateOf(DiscoverChannel.RANKING) }
    var rankingPeriod by remember { mutableStateOf(RankingPeriod.DAY) }
    var feedCache by remember { mutableStateOf<Map<String, CachedFeed>>(emptyMap()) }
    var discoverItems by remember { mutableStateOf<List<IllustSummaryDto>>(emptyList()) }
    var discoverNextCursor by remember { mutableStateOf<String?>(null) }
    var discoverLoading by remember { mutableStateOf(false) }
    var discoverError by remember { mutableStateOf<String?>(null) }

    // 独立「收藏库」状态（与发现流彻底解耦，切换零重复请求）
    var librarySubTab by remember { mutableStateOf(LibrarySubTab.BOOKMARKS) }
    var libraryBookmarks by remember { mutableStateOf<List<IllustSummaryDto>>(emptyList()) }
    var libraryHistory by remember { mutableStateOf<List<IllustSummaryDto>>(emptyList()) }
    var libraryBookmarksLoaded by remember { mutableStateOf(false) }
    var libraryLoading by remember { mutableStateOf(false) }
    var libraryError by remember { mutableStateOf<String?>(null) }

    var searchMode by remember { mutableIntStateOf(0) } // 0 = 插画, 1 = 画师
    var searchQuery by remember { mutableStateOf("") }
    var searchSort by remember { mutableStateOf(SearchSortType.DATE_DESC) }
    var searchAi by remember { mutableStateOf(AiFilterMode.DO_NOT_FILTER) }
    var searchR18 by remember { mutableStateOf(R18FilterMode.ALL) }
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

    fun cacheKeyFor(channel: DiscoverChannel, period: RankingPeriod): String = when (channel) {
        DiscoverChannel.RANKING -> "ranking:${period.apiMode}"
        DiscoverChannel.RECOMMENDED -> "recommended"
        DiscoverChannel.FOLLOWING -> "following"
    }

    fun refreshAuth() {
        authStatus = authUseCases.status().data
        accounts = authUseCases.listAccounts().data.orEmpty()
        feedCache = emptyMap()
        libraryBookmarksLoaded = false
    }

    fun loadLibraryHistory() {
        val hist = pixivUseCases.getBrowseHistory(limit = 60).data.orEmpty()
        libraryHistory = hist.filter { it.workType != "novel" }.map {
            IllustSummaryDto(
                id = it.workId,
                title = it.title,
                authorId = it.authorId,
                authorName = it.authorName,
                width = 0,
                height = 0,
                pageCount = 1,
                totalBookmarks = 0,
                totalViews = 0,
                isBookmarked = false,
                isAi = false,
                isR18 = false,
                tags = emptyList(),
                previewUrl = it.coverUrl
            )
        }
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
        discoverChannel = channel
        rankingPeriod = period
        val key = cacheKeyFor(channel, period)
        discoverError = null

        // 命中内存缓存直接 0ms 秒切，不重复请求接口也不闪烁图片
        if (!append && !forceRefresh) {
            feedCache[key]?.let { cached ->
                discoverItems = cached.items
                discoverNextCursor = cached.nextCursor
                discoverLoading = false
                PtiloDesktopImageCache.prefetch(cached.items.map { it.previewUrl }, settings, maxCount = 12)
                return
            }
        }

        discoverLoading = true
        val cursorToUse = if (append) discoverNextCursor else null
        scope.launch {
            val resp = when (channel) {
                DiscoverChannel.FOLLOWING -> pixivUseCases.getFollowingFeed(limit = 40, cursor = cursorToUse)
                DiscoverChannel.RECOMMENDED -> pixivUseCases.getHomeFeed(mode = "recommended", limit = 40, cursor = cursorToUse)
                DiscoverChannel.RANKING -> pixivUseCases.getHomeFeed(mode = period.apiMode, limit = 40, cursor = cursorToUse)
            }
            if (resp.ok) {
                val incoming = resp.data?.items.orEmpty()
                val merged = if (append) (discoverItems + incoming).distinctBy { it.id } else incoming
                val next = resp.data?.nextCursor
                discoverItems = merged
                discoverNextCursor = next
                feedCache = feedCache + (key to CachedFeed(merged, next))
                PtiloDesktopImageCache.prefetch(incoming.map { it.previewUrl }, settings, maxCount = 16)
            } else {
                discoverError = resp.error?.message ?: "加载失败"
            }
            discoverLoading = false
        }
    }

    fun executeSearch(query: String = searchQuery, append: Boolean = false) {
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
                val resp = pixivUseCases.searchUsers(query = query, limit = 30)
                if (resp.ok) {
                    val users = resp.data?.items.orEmpty()
                    userSearchItems = users
                    PtiloDesktopImageCache.prefetch(users.map { it.avatarUrl }, settings, maxCount = 16)
                } else searchError = resp.error?.message ?: "搜索画师失败"
                searchNextCursor = null
            } else {
                val resp = pixivUseCases.searchIllustrations(
                    query = query,
                    sort = searchSort,
                    aiFilter = searchAi,
                    r18Filter = searchR18,
                    limit = 40,
                    cursor = cursorToUse
                )
                if (resp.ok) {
                    val incoming = resp.data?.items.orEmpty()
                    searchItems = if (append) (searchItems + incoming).distinctBy { it.id } else incoming
                    searchNextCursor = resp.data?.nextCursor
                    PtiloDesktopImageCache.prefetch(incoming.map { it.previewUrl }, settings, maxCount = 16)
                } else {
                    searchError = resp.error?.message ?: "搜索失败"
                }
            }
            searchLoading = false
        }
    }

    LaunchedEffect(Unit) {
        loadDiscover(DiscoverChannel.RANKING, RankingPeriod.DAY)
        val tags = pixivUseCases.getTrendingTags().data.orEmpty()
        trendingTags = tags
        PtiloDesktopImageCache.prefetch(tags.map { it.previewUrl }, settings, maxCount = 16)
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

        val visibleTabs = remember(settings.dockTabOrder, settings.dockHiddenTabs) {
            resolveDockTabOrder(settings)
                .mapNotNull { name -> PtiloTab.entries.find { it.name == name } }
                .filter { it == PtiloTab.DISCOVER || it == PtiloTab.SETTINGS || it.name !in settings.dockHiddenTabs }
        }

        val showIllustDetail = selectedIllust != null && (activeTab == PtiloTab.DISCOVER || activeTab == PtiloTab.SEARCH || activeTab == PtiloTab.LIBRARY)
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
                    onTabSelect = { tab ->
                        activeTab = tab
                        if (tab == PtiloTab.DOWNLOADS) {
                            tasks = downloadUseCases.listTasks().data?.items.orEmpty()
                        } else if (tab == PtiloTab.LIBRARY) {
                            loadLibrary(librarySubTab)
                        }
                    },
                    onOpenDockCustomize = { showDockCustomize = true }
                )
            }

            Scaffold(
                containerColor = topBarColors.containerColor,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                topBar = {
                    if (activeTab != PtiloTab.SETTINGS) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = if (effectiveSidebar) 20.dp else if (isPhone) 74.dp else 84.dp,
                                    end = if (isPhone) 12.dp else 20.dp,
                                    top = 10.dp,
                                    bottom = 6.dp
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (!effectiveSidebar) {
                                    PtiloExpressiveLogo(size = if (isPhone) 26.dp else 30.dp)
                                }
                                Text(text = "Ptilo", style = typography.headlineSmallEmphasized, color = colorScheme.primary)
                                if (!isPhone) {
                                    Surface(shape = CircleShape, color = colorScheme.surfaceContainerHigh) {
                                        Text(
                                            text = "${windowTier.label} · ${settings.imageHostMode.displayName}",
                                            style = typography.labelSmall,
                                            color = colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (isDesktop) {
                                    snackbarMessage?.let { msg ->
                                        Surface(shape = CircleShape, color = colorScheme.secondaryContainer) {
                                            Text(
                                                text = msg,
                                                style = typography.labelSmall,
                                                color = colorScheme.onSecondaryContainer,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }

                                if (activeTab == PtiloTab.DISCOVER || activeTab == PtiloTab.SEARCH || activeTab == PtiloTab.LIBRARY) {
                                    FilledTonalIconButton(
                                        onClick = { showCardCustomize = true },
                                        shapes = IconButtonDefaults.shapes()
                                    ) {
                                        Icon(painterResource(Res.drawable.grid_view), contentDescription = "自定义卡片显示")
                                    }
                                }

                                FilledTonalIconButton(
                                    onClick = { showDockCustomize = true },
                                    shapes = IconButtonDefaults.shapes()
                                ) {
                                    Icon(painterResource(Res.drawable.menu), contentDescription = "自定义 Dock")
                                }

                                FilledTonalButton(
                                    onClick = { showAuthDialog = true },
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = if (isPhone) 10.dp else 14.dp, vertical = 8.dp)
                                ) {
                                    Icon(painterResource(Res.drawable.pfp), contentDescription = null, modifier = Modifier.size(18.dp))
                                    if (!isPhone) {
                                        Spacer(Modifier.width(6.dp))
                                        Text(authStatus?.activeAccount?.userName ?: strings.notLoggedIn, style = typography.labelLarge)
                                    }
                                }
                            }
                        }
                    }
                },
                bottomBar = {
                    if (!effectiveSidebar) {
                        PtiloBottomDockBar(
                            visibleTabs = visibleTabs,
                            activeTab = activeTab,
                            settings = settings,
                            windowTier = windowTier,
                            onTabSelect = { tab ->
                                activeTab = tab
                                if (tab == PtiloTab.DOWNLOADS) {
                                    tasks = downloadUseCases.listTasks().data?.items.orEmpty()
                                } else if (tab == PtiloTab.LIBRARY) {
                                    loadLibrary(librarySubTab)
                                }
                            }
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

                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        AnimatedContent(
                            targetState = activeTab,
                            transitionSpec = {
                                fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.defaultEffectsSpec())
                            }
                        ) { tab ->
                            when (tab) {
                                PtiloTab.DISCOVER -> DiscoverPage(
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
                                    onRefresh = { loadDiscover(discoverChannel, rankingPeriod, append = false, forceRefresh = true) },
                                    onLoadMore = { loadDiscover(discoverChannel, rankingPeriod, append = true) },
                                    onOpenLogin = { showAuthDialog = true },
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
                                    ai = searchAi,
                                    r18 = searchR18,
                                    items = searchItems,
                                    userItems = userSearchItems,
                                    trendingTags = trendingTags,
                                    hasMore = searchMode == 0 && searchNextCursor != null,
                                    selectedId = selectedIllust?.id,
                                    settings = settings,
                                    windowTier = windowTier,
                                    isLoading = searchLoading,
                                    error = searchError,
                                    bottomPadding = contentPadding.calculateBottomPadding() + 24.dp,
                                    onModeChange = { next ->
                                        searchMode = next
                                        if (searchQuery.isNotBlank()) executeSearch(searchQuery, append = false)
                                    },
                                    onQueryChange = { searchQuery = it },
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
                                    onSortChange = { searchSort = it; if (searchQuery.isNotBlank()) executeSearch(append = false) },
                                    onAiChange = { searchAi = it; if (searchQuery.isNotBlank()) executeSearch(append = false) },
                                    onR18Change = { searchR18 = it; if (searchQuery.isNotBlank()) executeSearch(append = false) },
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
                                    onRefresh = { loadLibrary(librarySubTab, forceRefresh = true) },
                                    onClearHistory = {
                                        pixivUseCases.clearBrowseHistory()
                                        libraryHistory = emptyList()
                                        snackbarMessage = "已清空浏览历史"
                                    },
                                    onOpenLogin = { showAuthDialog = true },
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
                                    bottomPadding = contentPadding.calculateBottomPadding() + 24.dp,
                                    onRefresh = { tasks = downloadUseCases.listTasks().data?.items.orEmpty() },
                                    onCancel = { id ->
                                        downloadUseCases.cancelTask(id)
                                        tasks = downloadUseCases.listTasks().data?.items.orEmpty()
                                    },
                                    onOpenFolder = {
                                        val dir = if (settings.desktopDownloadDir.isNotBlank()) {
                                            File(settings.desktopDownloadDir)
                                        } else {
                                            File(System.getProperty("user.home"), "Downloads/PtiloDownloads")
                                        }.also { it.mkdirs() }
                                        runCatching { if (Desktop.isDesktopSupported()) Desktop.getDesktop().open(dir) }
                                    }
                                )

                                PtiloTab.SETTINGS -> PtiloSettingsScreen(
                                    settings = settings,
                                    diagnostics = diagnostics,
                                    diagLoading = diagLoading,
                                    appTheme = appTheme,
                                    seedColor = seedColor,
                                    blackTheme = blackTheme,
                                    appLanguage = appLanguage,
                                    windowTier = windowTier,
                                    bottomPadding = contentPadding.calculateBottomPadding() + 24.dp,
                                    onThemeChange = onThemeChange,
                                    onSeedColorChange = onSeedColorChange,
                                    onBlackThemeChange = onBlackThemeChange,
                                    onLanguageChange = onLanguageChange,
                                    onUpdateSettings = { updated ->
                                        settings = updated
                                        settingsRepository.save(updated)
                                        snackbarMessage = strings.settingsSaved
                                    },
                                    onOpenDockCustomize = { showDockCustomize = true },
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

        // 浮层形态 1：悬浮居中模态弹窗（带背景遮罩与缩放动效）
        AnimatedVisibility(
            visible = showIllustDetail && effectiveDetailStyle == DetailPresentationStyle.FLOATING_CENTER,
            enter = fadeIn(motion.fastEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), initialScale = 0.92f),
            exit = fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.defaultSpatialSpec(), targetScale = 0.92f)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.62f))
                    .clickable { selectedIllust = null }
                    .padding(if (isPhone) 12.dp else 28.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(modifier = Modifier.fillMaxSize().clickable(enabled = false) {}) {
                    renderInspector(DetailPresentationStyle.FLOATING_CENTER, isWideOverlay = !isPhone)
                }
            }
        }

        // 浮层形态 2：大圆顶自底向上滑出半屏/全屏抽屉（Dome Sheet）
        AnimatedVisibility(
            visible = showIllustDetail && effectiveDetailStyle == DetailPresentationStyle.DOME_SHEET,
            enter = fadeIn(motion.fastEffectsSpec()) + slideInVertically(motion.defaultSpatialSpec()) { it },
            exit = fadeOut(motion.fastEffectsSpec()) + slideOutVertically(motion.defaultSpatialSpec()) { it }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.52f))
                    .clickable { selectedIllust = null },
                contentAlignment = Alignment.BottomCenter
            ) {
                Surface(
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
                    color = colorScheme.surfaceContainerLow,
                    tonalElevation = 6.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(if (isPhone) 0.94f else 0.88f)
                        .clickable(enabled = false) {}
                ) {
                    renderInspector(DetailPresentationStyle.DOME_SHEET, isWideOverlay = !isPhone)
                }
            }
        }

        AnimatedVisibility(
            visible = viewerIllust != null,
            enter = fadeIn(motion.defaultEffectsSpec()),
            exit = fadeOut(motion.defaultEffectsSpec())
        ) {
            viewerIllust?.let { illust ->
                PtiloImageViewerOverlay(
                    illust = illust,
                    pageUrls = viewerPageUrls.ifEmpty { listOf(illust.previewUrl) },
                    initialPage = viewerInitialPage,
                    settings = settings,
                    onClose = { viewerIllust = null },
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

        artistTarget?.let { (uid, name) ->
            PtiloArtistDialog(
                userId = uid,
                initialUserName = name,
                settings = settings,
                pixivUseCases = pixivUseCases,
                downloadUseCases = downloadUseCases,
                onSelectIllust = { selectedIllust = it },
                onShowMessage = { snackbarMessage = it },
                onDismiss = { artistTarget = null }
            )
        }

        seriesTarget?.let { (sid, stitle) ->
            PtiloIllustSeriesDialog(
                seriesId = sid,
                initialTitle = stitle,
                settings = settings,
                pixivUseCases = pixivUseCases,
                downloadUseCases = downloadUseCases,
                onSelectIllust = { selectedIllust = it },
                onShowMessage = { snackbarMessage = it },
                onDismiss = { seriesTarget = null }
            )
        }

        if (showCardCustomize) {
            PtiloCardCustomizeDialog(
                settings = settings,
                onUpdateSettings = { updated ->
                    settings = updated
                    settingsRepository.save(updated)
                },
                onDismiss = { showCardCustomize = false }
            )
        }

        if (showDockCustomize) {
            PtiloDockCustomizeDialog(
                settings = settings,
                windowTier = windowTier,
                onUpdateSettings = { updated ->
                    settings = updated
                    settingsRepository.save(updated)
                },
                onDismiss = { showDockCustomize = false }
            )
        }

        if (showAuthDialog) {
            AuthManageDialog(
                accounts = accounts,
                activeAccount = authStatus?.activeAccount,
                onStartPkce = { authUseCases.startPkceLogin().data },
                onCompletePkce = { code, verifier ->
                    val res = withContext(Dispatchers.IO) { authUseCases.completePkceLogin(code, verifier) }
                    if (res.ok) {
                        refreshAuth()
                        loadDiscover(discoverChannel, rankingPeriod, forceRefresh = true)
                        snackbarMessage = "登录成功：${res.data?.userName}"
                    }
                    res.ok to (res.error?.message ?: "登录成功：${res.data?.userName}")
                },
                onRefreshTokenLogin = { token ->
                    val res = withContext(Dispatchers.IO) { authUseCases.loginWithRefreshToken(token) }
                    if (res.ok) {
                        refreshAuth()
                        loadDiscover(discoverChannel, rankingPeriod, forceRefresh = true)
                        snackbarMessage = "登录成功：${res.data?.userName}"
                    }
                    res.ok to (res.error?.message ?: "登录成功：${res.data?.userName}")
                },
                onSwitch = { uid ->
                    authUseCases.switchAccount(uid)
                    refreshAuth()
                    loadDiscover(discoverChannel, rankingPeriod, forceRefresh = true)
                },
                onRemove = { uid ->
                    authUseCases.removeAccount(uid)
                    refreshAuth()
                },
                onDismiss = { showAuthDialog = false }
            )
        }
    }
}
