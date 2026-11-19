package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.FloatingToolbarDefaults.ScreenOffset
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.koinInject
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.CustomColors.topBarColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.ptilo.core.application.AuthUseCases
import org.ptilo.core.application.DownloadAndTaskUseCases
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.SettingsUseCases
import org.ptilo.core.contracts.AccountSummaryDto
import org.ptilo.core.contracts.AuthLoginStartDto
import org.ptilo.core.contracts.DiagnosticReportDto
import org.ptilo.core.contracts.DownloadTaskDto
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.TrendingTagDto
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.domain.AiFilterMode
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.R18FilterMode
import org.ptilo.core.domain.SearchSortType
import org.ptilo.core.domain.SettingsRepository
import org.ptilo.infrastructure.network.OAuthConfigStore
import java.awt.Desktop
import java.io.File
import java.net.URI
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.folder
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.menu
import tomato.shared.generated.resources.mobile_text
import tomato.shared.generated.resources.pfp
import tomato.shared.generated.resources.query_stats
import tomato.shared.generated.resources.refresh
import tomato.shared.generated.resources.settings
import tomato.shared.generated.resources.settings_filled
import tomato.shared.generated.resources.view_day

private enum class PtiloTab(
    val icon: DrawableResource,
    val selectedIcon: DrawableResource = icon
) {
    DISCOVER(Res.drawable.grid_view),
    SEARCH(Res.drawable.query_stats),
    LIBRARY(Res.drawable.view_day),
    NOVELS(Res.drawable.mobile_text),
    DOWNLOADS(Res.drawable.arrow_down),
    SETTINGS(Res.drawable.settings, Res.drawable.settings_filled);

    fun label(s: PtiloStrings): String = when (this) {
        DISCOVER -> s.tabDiscover
        SEARCH -> s.tabSearch
        LIBRARY -> s.tabLibrary
        NOVELS -> s.tabNovels
        DOWNLOADS -> s.tabDownloads
        SETTINGS -> s.tabSettings
    }
}

private enum class DiscoverChannel(val label: String) {
    RANKING("排行榜"),
    RECOMMENDED("为你推荐"),
    FOLLOWING("关注动态")
}

private enum class RankingPeriod(val label: String, val apiMode: String) {
    DAY("今日", "day"),
    WEEK("本周", "week"),
    MONTH("本月", "month"),
    ORIGINAL("原创", "week_original"),
    ROOKIE("新人", "week_rookie")
}

private data class CachedFeed(
    val items: List<IllustSummaryDto>,
    val nextCursor: String?
)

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
    var artistTarget by remember { mutableStateOf<Pair<Long, String>?>(null) }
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
        searchQuery = query
        if (query.isBlank()) return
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

    Box(modifier = Modifier.fillMaxSize().background(topBarColors.containerColor)) {
        Row(modifier = Modifier.fillMaxSize()) {
            // 桌面端可选左侧 Expressive 导航栏（可在外观设置中与底部悬浮 Dock 自由切换）
            AnimatedVisibility(
                visible = settings.useSidebarNavigation,
                enter = expandHorizontally(motion.defaultSpatialSpec()),
                exit = shrinkHorizontally(motion.defaultSpatialSpec())
            ) {
                NavigationRail(
                    containerColor = colorScheme.surfaceContainerLow,
                    header = {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(top = 34.dp, bottom = 12.dp)
                        ) {
                            PtiloExpressiveLogo(size = 40.dp)
                        }
                    },
                    modifier = Modifier.fillMaxHeight()
                ) {
                    PtiloTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        val tabLabel = tab.label(strings)
                        NavigationRailItem(
                            selected = selected,
                            onClick = {
                                activeTab = tab
                                if (tab == PtiloTab.DOWNLOADS) {
                                    tasks = downloadUseCases.listTasks().data?.items.orEmpty()
                                } else if (tab == PtiloTab.LIBRARY) {
                                    loadLibrary(librarySubTab)
                                }
                            },
                            icon = {
                                Icon(
                                    painter = painterResource(if (selected) tab.selectedIcon else tab.icon),
                                    contentDescription = tabLabel
                                )
                            },
                            label = { Text(tabLabel, maxLines = 1) }
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(
                        onClick = {
                            val updated = settings.copy(useSidebarNavigation = false)
                            settings = updated
                            settingsRepository.save(updated)
                        },
                        modifier = Modifier.padding(bottom = 14.dp)
                    ) {
                        Icon(painterResource(Res.drawable.menu), contentDescription = strings.sidebarTitle)
                    }
                }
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
                                    start = if (settings.useSidebarNavigation) 20.dp else 84.dp,
                                    end = 20.dp,
                                    top = 12.dp,
                                    bottom = 8.dp
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (!settings.useSidebarNavigation) {
                                    PtiloExpressiveLogo(size = 30.dp)
                                }
                                Text(text = "Ptilo", style = typography.headlineSmall, color = colorScheme.primary)
                                Surface(shape = CircleShape, color = colorScheme.surfaceContainerHigh) {
                                    Text(
                                        text = settings.imageHostMode.displayName,
                                        style = typography.labelSmall,
                                        color = colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

                                FilledTonalButton(
                                    onClick = { showAuthDialog = true },
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Icon(painterResource(Res.drawable.pfp), contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(authStatus?.activeAccount?.userName ?: strings.notLoggedIn, style = typography.labelLarge)
                                }
                            }
                        }
                    }
                },
                bottomBar = {
                    if (!settings.useSidebarNavigation) {
                        // 原版 Tomato 底部悬浮胶囊 Dock（HorizontalFloatingToolbar + ToggleButton + 矢量图标 + 弹性展开）
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            HorizontalFloatingToolbar(
                                expanded = true,
                                colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(
                                    toolbarContainerColor = colorScheme.primaryContainer,
                                    toolbarContentColor = colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.padding(top = ScreenOffset, bottom = 18.dp).zIndex(2f)
                            ) {
                                PtiloTab.entries.forEach { tab ->
                                    val selected = activeTab == tab
                                    val tabLabel = tab.label(strings)
                                    ToggleButton(
                                        checked = selected,
                                        onCheckedChange = {
                                            activeTab = tab
                                            if (tab == PtiloTab.DOWNLOADS) {
                                                tasks = downloadUseCases.listTasks().data?.items.orEmpty()
                                            } else if (tab == PtiloTab.LIBRARY) {
                                                loadLibrary(librarySubTab)
                                            }
                                        },
                                        colors = ToggleButtonDefaults.colors(
                                            containerColor = colorScheme.primaryContainer,
                                            contentColor = colorScheme.onPrimaryContainer,
                                            checkedContainerColor = colorScheme.primary,
                                            checkedContentColor = colorScheme.onPrimary
                                        ),
                                        shapes = ToggleButtonShapes(CircleShape, CircleShape, CircleShape),
                                        modifier = Modifier.height(56.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                painter = painterResource(if (selected) tab.selectedIcon else tab.icon),
                                                contentDescription = tabLabel
                                            )
                                            AnimatedVisibility(
                                                visible = selected,
                                                enter = expandHorizontally(motion.defaultSpatialSpec()),
                                                exit = shrinkHorizontally(motion.defaultSpatialSpec())
                                            ) {
                                                Text(
                                                    text = tabLabel,
                                                    fontSize = 15.sp,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    overflow = TextOverflow.Clip,
                                                    modifier = Modifier.padding(start = ButtonDefaults.IconSpacing)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            ) { contentPadding ->
                Row(modifier = Modifier.fillMaxSize().padding(top = contentPadding.calculateTopPadding())) {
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
                                    isLoading = discoverLoading,
                                    error = discoverError,
                                    isLoggedIn = authStatus?.authenticated == true,
                                    bottomPadding = contentPadding.calculateBottomPadding() + 24.dp,
                                    onSelectChannel = { loadDiscover(channel = it, period = rankingPeriod) },
                                    onSelectPeriod = { loadDiscover(channel = DiscoverChannel.RANKING, period = it) },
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
                                    isLoading = searchLoading,
                                    error = searchError,
                                    bottomPadding = contentPadding.calculateBottomPadding() + 24.dp,
                                    onModeChange = { next ->
                                        searchMode = next
                                        if (searchQuery.isNotBlank()) executeSearch(searchQuery, append = false)
                                    },
                                    onQueryChange = { searchQuery = it },
                                    onSearch = { executeSearch(it, append = false) },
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

                    AnimatedVisibility(
                        visible = selectedIllust != null && (activeTab == PtiloTab.DISCOVER || activeTab == PtiloTab.SEARCH || activeTab == PtiloTab.LIBRARY),
                        enter = slideInHorizontally(motion.defaultSpatialSpec()) { it },
                        exit = slideOutHorizontally(motion.defaultSpatialSpec()) { it }
                    ) {
                        selectedIllust?.let { illust ->
                            IllustInspectorPane(
                                illust = illust,
                                settings = settings,
                                pixivUseCases = pixivUseCases,
                                bottomPadding = contentPadding.calculateBottomPadding() + 16.dp,
                                onClose = { selectedIllust = null },
                                onOpenArtist = {
                                    if (illust.authorId > 0L) artistTarget = illust.authorId to illust.authorName
                                },
                                onSelectRelated = { related -> selectedIllust = related },
                                onOpenViewer = { pages ->
                                    viewerPageUrls = pages.ifEmpty { listOf(illust.previewUrl) }
                                    viewerIllust = illust
                                },
                                onTagClick = { tag ->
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DiscoverPage(
    channel: DiscoverChannel,
    period: RankingPeriod,
    items: List<IllustSummaryDto>,
    hasMore: Boolean,
    selectedId: Long?,
    settings: PtiloSettings,
    isLoading: Boolean,
    error: String?,
    isLoggedIn: Boolean,
    bottomPadding: Dp,
    onSelectChannel: (DiscoverChannel) -> Unit,
    onSelectPeriod: (RankingPeriod) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenLogin: () -> Unit,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // 一级 Expressive 分段导航（排行榜 / 为你推荐 / 关注动态），彻底告别 9 个杂乱 Chip
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SingleChoiceSegmentedButtonRow {
                DiscoverChannel.entries.forEachIndexed { index, ch ->
                    SegmentedButton(
                        selected = channel == ch,
                        onClick = { onSelectChannel(ch) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = DiscoverChannel.entries.size),
                        label = { Text(ch.label) }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!isLoggedIn) {
                    FilledTonalButton(onClick = onOpenLogin, shape = CircleShape) { Text("登录解锁完整排行") }
                }
                FilledTonalIconButton(onClick = onRefresh, enabled = !isLoading, shapes = IconButtonDefaults.shapes()) {
                    Icon(painterResource(Res.drawable.refresh), contentDescription = "刷新")
                }
            }
        }

        // 二级榜单周期条：仅在「排行榜」频道下展开
        AnimatedVisibility(visible = channel == DiscoverChannel.RANKING) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RankingPeriod.entries.forEach { p ->
                    FilterChip(
                        selected = p == period,
                        onClick = { onSelectPeriod(p) },
                        label = { Text("${p.label}榜") },
                        shape = CircleShape
                    )
                }
            }
        }

        when {
            isLoading && items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            error != null && items.isEmpty() -> ExpressiveEmptyCard(
                title = "内容加载失败",
                subtitle = error,
                actionLabel = if (!isLoggedIn) "登录账号" else "重试",
                onAction = if (!isLoggedIn) onOpenLogin else onRefresh
            )
            else -> LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Adaptive(minSize = 210.dp),
                contentPadding = PaddingValues(bottom = bottomPadding),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalItemSpacing = 12.dp,
                modifier = Modifier.fillMaxSize()
            ) {
                items(items, key = { it.id }) { illust ->
                    PtiloIllustMasonryCard(
                        illust = illust,
                        settings = settings,
                        selected = illust.id == selectedId,
                        onClick = { onSelectIllust(illust) },
                        onDownload = { onQuickDownload(illust) }
                    )
                }
                if (hasMore) {
                    item(span = StaggeredGridItemSpan.FullLine) {
                        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                            FilledTonalButton(onClick = onLoadMore, enabled = !isLoading, shape = CircleShape) {
                                Text(if (isLoading) "正在加载更多..." else "加载更多作品")
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchPage(
    mode: Int,
    query: String,
    sort: SearchSortType,
    ai: AiFilterMode,
    r18: R18FilterMode,
    items: List<IllustSummaryDto>,
    userItems: List<UserSummaryDto>,
    trendingTags: List<TrendingTagDto>,
    hasMore: Boolean,
    selectedId: Long?,
    settings: PtiloSettings,
    isLoading: Boolean,
    error: String?,
    bottomPadding: Dp,
    onModeChange: (Int) -> Unit,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    onLoadMore: () -> Unit,
    onSortChange: (SearchSortType) -> Unit,
    onAiChange: (AiFilterMode) -> Unit,
    onR18Change: (R18FilterMode) -> Unit,
    onOpenLogin: () -> Unit,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onOpenArtist: (UserSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Expressive 胶囊式 SearchBar + 分段「插画/画师」切换
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            SingleChoiceSegmentedButtonRow {
                listOf("插画", "画师").forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = mode == idx,
                        onClick = { onModeChange(idx) },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = 2),
                        label = { Text(label) }
                    )
                }
            }
            Surface(
                shape = CircleShape,
                color = colorScheme.surfaceContainerHigh,
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(painterResource(Res.drawable.query_stats), contentDescription = null, tint = colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    TextField(
                        value = query,
                        onValueChange = onQueryChange,
                        placeholder = { Text(if (mode == 0) "搜索 Pixiv 标签、作品名或角色..." else "搜索画师昵称或账号...") },
                        singleLine = true,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = colorScheme.surfaceContainerHigh,
                            focusedIndicatorColor = colorScheme.surfaceContainerHigh,
                            unfocusedIndicatorColor = colorScheme.surfaceContainerHigh
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(32.dp)) {
                            Icon(painterResource(Res.drawable.clear), contentDescription = "清空", modifier = Modifier.size(16.dp))
                        }
                    }
                    Button(
                        onClick = { onSearch(query) },
                        enabled = !isLoading && query.isNotBlank(),
                        shape = CircleShape
                    ) { Text("搜索") }
                }
            }
        }

        if (mode == 0) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SearchSortType.entries.forEach { s ->
                    FilterChip(selected = s == sort, onClick = { onSortChange(s) }, label = { Text(s.displayName) }, shape = CircleShape)
                }
                Spacer(Modifier.width(8.dp))
                AiFilterMode.entries.forEach { a ->
                    FilterChip(selected = a == ai, onClick = { onAiChange(a) }, label = { Text(a.displayName) }, shape = CircleShape)
                }
                Spacer(Modifier.width(8.dp))
                R18FilterMode.entries.forEach { r ->
                    FilterChip(selected = r == r18, onClick = { onR18Change(r) }, label = { Text(r.displayName) }, shape = CircleShape)
                }
            }
        }

        when {
            isLoading && (if (mode == 0) items.isEmpty() else userItems.isEmpty()) ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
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
                                    Box(modifier = Modifier.size(44.dp).clip(CircleShape)) {
                                        PtiloAsyncImage(
                                            url = user.avatarUrl,
                                            settings = settings,
                                            contentDescription = user.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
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
            items.isEmpty() -> {
                if (trendingTags.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize()) {
                        Text("热门标签趋势 · Pixiv Trending", style = typography.titleMedium, color = colorScheme.primary)
                        LazyVerticalStaggeredGrid(
                            columns = StaggeredGridCells.Adaptive(minSize = 168.dp),
                            contentPadding = PaddingValues(bottom = bottomPadding),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalItemSpacing = 10.dp,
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
                                        .clickable { onSearch(tag.tag) }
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
            else -> LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Adaptive(minSize = 210.dp),
                contentPadding = PaddingValues(bottom = bottomPadding),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalItemSpacing = 12.dp,
                modifier = Modifier.fillMaxSize()
            ) {
                items(items, key = { it.id }) { illust ->
                    PtiloIllustMasonryCard(
                        illust = illust,
                        settings = settings,
                        selected = illust.id == selectedId,
                        onClick = { onSelectIllust(illust) },
                        onDownload = { onQuickDownload(illust) }
                    )
                }
                if (hasMore) {
                    item(span = StaggeredGridItemSpan.FullLine) {
                        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                            FilledTonalButton(onClick = onLoadMore, enabled = !isLoading, shape = CircleShape) {
                                Text(if (isLoading) "正在加载更多..." else "加载更多搜索结果")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PtiloIllustMasonryCard(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    selected: Boolean,
    onClick: () -> Unit,
    onDownload: () -> Unit
) {
    val ratio = remember(illust.id, illust.width, illust.height) {
        if (illust.width > 0 && illust.height > 0) {
            (illust.width.toFloat() / illust.height.toFloat()).coerceIn(0.6f, 1.75f)
        } else 0.85f
    }
    val cardShape = if (selected) shapes.medium else TomatoShapeDefaults.cardShape

    Surface(
        shape = cardShape,
        color = if (selected) colorScheme.primaryContainer.copy(alpha = 0.45f) else colorScheme.surfaceBright,
        border = if (selected) BorderStroke(2.dp, colorScheme.primary) else null,
        modifier = Modifier.fillMaxWidth().clip(cardShape).clickable(onClick = onClick)
    ) {
        Column {
            Box(modifier = Modifier.fillMaxWidth().aspectRatio(ratio)) {
                PtiloAsyncImage(
                    url = illust.previewUrl,
                    settings = settings,
                    contentDescription = illust.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Row(
                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (illust.pageCount > 1) {
                        Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.65f)) {
                            Text("${illust.pageCount}P", style = typography.labelSmall, color = Color.White, modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
                        }
                    }
                    if (illust.isAi) {
                        Surface(shape = CircleShape, color = colorScheme.tertiary) {
                            Text("AI", style = typography.labelSmall, color = colorScheme.onTertiary, modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
                        }
                    }
                    if (illust.isR18) {
                        Surface(shape = CircleShape, color = colorScheme.error) {
                            Text("R-18", style = typography.labelSmall, color = colorScheme.onError, modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(illust.title.ifBlank { "无题" }, style = typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${illust.authorName} · ♥ ${illust.totalBookmarks}",
                        style = typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDownload, modifier = Modifier.size(32.dp)) {
                    Icon(painterResource(Res.drawable.arrow_down), contentDescription = "下载", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IllustInspectorPane(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    pixivUseCases: PixivUseCases,
    bottomPadding: Dp,
    onClose: () -> Unit,
    onOpenArtist: () -> Unit,
    onSelectRelated: (IllustSummaryDto) -> Unit,
    onOpenViewer: (List<String>) -> Unit,
    onTagClick: (String) -> Unit,
    onBookmark: () -> Unit,
    onDownload: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var pageUrls by remember(illust.id) { mutableStateOf(listOf(illust.previewUrl)) }
    var relatedItems by remember(illust.id) { mutableStateOf<List<IllustSummaryDto>>(emptyList()) }
    var comments by remember(illust.id) { mutableStateOf<List<IllustCommentDto>>(emptyList()) }
    var commentDraft by remember(illust.id) { mutableStateOf("") }
    var postingComment by remember(illust.id) { mutableStateOf(false) }

    LaunchedEffect(illust.id) {
        pixivUseCases.getIllustrationDetail(illust.id).data?.let { detail ->
            if (detail.pageUrls.isNotEmpty()) pageUrls = detail.pageUrls
        }
        relatedItems = pixivUseCases.getRelatedIllustrations(illust.id, limit = 12).data?.items.orEmpty()
        comments = pixivUseCases.getIllustComments(illust.id).data.orEmpty()
    }

    Surface(
        modifier = Modifier.width(340.dp).fillMaxHeight().padding(end = 16.dp, bottom = bottomPadding),
        shape = shapes.extraLarge,
        color = colorScheme.surfaceBright
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("作品详情", style = typography.titleMedium, color = colorScheme.primary)
                TextButton(onClick = onClose) { Text("关闭") }
            }

            Box(
                modifier = Modifier.fillMaxWidth().height(220.dp).clip(shapes.large).clickable { onOpenViewer(pageUrls) }
            ) {
                PtiloAsyncImage(
                    url = illust.previewUrl,
                    settings = settings,
                    contentDescription = illust.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Surface(
                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
                    shape = CircleShape,
                    color = colorScheme.surface.copy(alpha = 0.88f)
                ) {
                    Text(
                        if (pageUrls.size > 1) "查看大图 (${pageUrls.size}P)" else "点击查看大图",
                        style = typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Text(illust.title.ifBlank { "无题" }, style = typography.titleLarge)
            Surface(
                shape = CircleShape,
                color = colorScheme.surfaceContainerHigh,
                modifier = Modifier.clip(CircleShape).clickable(onClick = onOpenArtist)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(painterResource(Res.drawable.pfp), contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(illust.authorName.ifBlank { "画师 #${illust.authorId}" }, style = typography.labelLarge, color = colorScheme.primary)
                    Text("• 主页 >", style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
                }
            }
            Text(
                "#${illust.id} • ${illust.width}×${illust.height} • ${illust.pageCount}P • ♥ ${illust.totalBookmarks}",
                style = typography.bodySmall,
                color = colorScheme.onSurfaceVariant
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onDownload, shape = CircleShape, modifier = Modifier.weight(1f)) {
                    Text("下载原图 (${illust.pageCount}P)")
                }
                FilledTonalButton(onClick = onBookmark, shape = CircleShape) {
                    Text(if (illust.isBookmarked) "已收藏 ♥" else "收藏 ♡")
                }
            }

            if (illust.tags.isNotEmpty()) {
                Text("标签（点击搜索）", style = typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    illust.tags.forEach { tag ->
                        SuggestionChip(onClick = { onTagClick(tag) }, label = { Text(tag, style = typography.labelSmall) }, shape = CircleShape)
                    }
                }
            }

            if (relatedItems.isNotEmpty()) {
                Text("相关作品推荐", style = typography.labelLarge)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    relatedItems.forEach { rel ->
                        Box(
                            modifier = Modifier
                                .size(92.dp)
                                .clip(shapes.medium)
                                .clickable { onSelectRelated(rel) }
                        ) {
                            PtiloAsyncImage(
                                url = rel.previewUrl,
                                settings = settings,
                                contentDescription = rel.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }

            HorizontalDivider()
            Text("评论 (${comments.size})", style = typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = commentDraft,
                    onValueChange = { commentDraft = it },
                    placeholder = { Text("发表评论...") },
                    singleLine = true,
                    shape = CircleShape,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = {
                        if (commentDraft.isBlank() || postingComment) return@FilledTonalButton
                        postingComment = true
                        scope.launch {
                            val res = pixivUseCases.postIllustComment(illust.id, commentDraft)
                            if (res.ok) {
                                commentDraft = ""
                                comments = pixivUseCases.getIllustComments(illust.id).data.orEmpty()
                            }
                            postingComment = false
                        }
                    },
                    enabled = !postingComment && commentDraft.isNotBlank(),
                    shape = CircleShape
                ) { Text("发送") }
            }
            comments.take(8).forEach { c ->
                Surface(shape = shapes.medium, color = colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(c.userName, style = typography.labelMedium, color = colorScheme.primary)
                        Text(c.comment, style = typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadsPage(
    tasks: List<DownloadTaskDto>,
    bottomPadding: Dp,
    onRefresh: () -> Unit,
    onCancel: (String) -> Unit,
    onOpenFolder: () -> Unit
) {
    var filterIndex by remember { mutableIntStateOf(0) } // 0=全部, 1=进行中, 2=已完成, 3=失败/取消
    val runningCount = tasks.count { it.state == "QUEUED" || it.state == "RUNNING" }
    val completedCount = tasks.count { it.state == "COMPLETED" }
    val failedCount = tasks.count { it.state == "FAILED" || it.state == "CANCELLED" }
    val filteredTasks = remember(tasks, filterIndex) {
        when (filterIndex) {
            1 -> tasks.filter { it.state == "QUEUED" || it.state == "RUNNING" }
            2 -> tasks.filter { it.state == "COMPLETED" }
            3 -> tasks.filter { it.state == "FAILED" || it.state == "CANCELLED" }
            else -> tasks
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("下载中心", style = typography.headlineSmall, color = colorScheme.onSurface)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalIconButton(onClick = onRefresh, shapes = IconButtonDefaults.shapes()) {
                    Icon(painterResource(Res.drawable.refresh), contentDescription = "刷新")
                }
                FilledTonalButton(onClick = onOpenFolder, shape = CircleShape) {
                    Icon(painterResource(Res.drawable.folder), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("打开下载目录")
                }
            }
        }

        // Expressive 顶部三联统计卡片（仿 Tomato StatsScreen）
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DownloadMetricCard("进行中", runningCount, colorScheme.primaryContainer, colorScheme.onPrimaryContainer, Modifier.weight(1f))
            DownloadMetricCard("已完成", completedCount, colorScheme.secondaryContainer, colorScheme.onSecondaryContainer, Modifier.weight(1f))
            DownloadMetricCard("失败 / 取消", failedCount, colorScheme.surfaceContainerHigh, colorScheme.onSurfaceVariant, Modifier.weight(1f))
        }

        SingleChoiceSegmentedButtonRow {
            listOf("全部 (${tasks.size})", "进行中 ($runningCount)", "已完成 ($completedCount)", "失败 ($failedCount)").forEachIndexed { idx, label ->
                SegmentedButton(
                    selected = filterIndex == idx,
                    onClick = { filterIndex = idx },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = 4),
                    label = { Text(label) }
                )
            }
        }

        if (filteredTasks.isEmpty()) {
            ExpressiveEmptyCard(
                title = if (tasks.isEmpty()) "暂无下载任务" else "当前筛选下无任务",
                subtitle = "通过桌面端或命令行 `ptilo download` 创建的任务都会实时同步在此。",
                actionLabel = null,
                onAction = {}
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = bottomPadding),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(filteredTasks, key = { _, t -> t.taskId }) { index, t ->
                    val progress = if (t.totalBytes > 0L) (t.downloadedBytes.toFloat() / t.totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
                    SegmentedListItem(
                        onClick = {},
                        leadingContent = { Icon(painterResource(Res.drawable.arrow_down), contentDescription = null) },
                        content = { Text("${t.title}  [${t.state}]", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    "#${t.workId} • ${t.downloadedBytes / 1024} / ${(t.totalBytes.coerceAtLeast(t.downloadedBytes)) / 1024} KB" +
                                        (t.errorMessage?.let { " • $it" } ?: "")
                                )
                                if (t.state == "RUNNING" || t.state == "QUEUED") {
                                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                                }
                            }
                        },
                        trailingContent = if (t.state == "QUEUED" || t.state == "RUNNING") {
                            { TextButton(onClick = { onCancel(t.taskId) }) { Text("取消") } }
                        } else null,
                        colors = listItemColors,
                        shapes = segmentedListItemShapes(index, filteredTasks.size)
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadMetricCard(
    label: String,
    value: Int,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(shape = shapes.extraLarge, color = containerColor, modifier = modifier) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = typography.labelMedium, color = contentColor.copy(alpha = 0.85f))
            Text(value.toString(), style = typography.headlineMedium, color = contentColor)
        }
    }
}

@Composable
private fun AuthManageDialog(
    accounts: List<AccountSummaryDto>,
    activeAccount: AccountSummaryDto?,
    onStartPkce: () -> AuthLoginStartDto?,
    onCompletePkce: suspend (String, String) -> Pair<Boolean, String>,
    onRefreshTokenLogin: suspend (String) -> Pair<Boolean, String>,
    onSwitch: (Long) -> Unit,
    onRemove: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var pkce by remember { mutableStateOf<AuthLoginStartDto?>(null) }
    var codeInput by remember { mutableStateOf("") }
    var refreshInput by remember { mutableStateOf("") }
    var mode by remember { mutableIntStateOf(1) }
    var busy by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var lastHandledCallback by remember { mutableStateOf("") }

    fun submitPkce(rawCallback: String, session: AuthLoginStartDto) {
        if (busy || rawCallback.isBlank()) return
        busy = true
        feedback = "正在与 Pixiv OAuth 交换凭据..."
        scope.launch {
            val (ok, msg) = onCompletePkce(rawCallback, session.codeVerifier)
            feedback = msg
            busy = false
            if (ok) onDismiss()
        }
    }

    // 1. 监听 macOS / 桌面系统级 pixiv:// URL Scheme 回调（打包版自动唤起）
    LaunchedEffect(pkce) {
        val session = pkce ?: return@LaunchedEffect
        PtiloOAuthCallbackBus.callbacks.collect { uri ->
            if (uri != lastHandledCallback && PtiloOAuthCallbackBus.isPixivCallback(uri)) {
                lastHandledCallback = uri
                codeInput = uri
                submitPkce(uri, session)
            }
        }
    }

    // 2. 剪贴板自动识别（开发模式 ./gradlew :desktopApp:run 未注册 pixiv:// 时，复制回调链接即自动完成登录）
    LaunchedEffect(pkce) {
        val session = pkce ?: return@LaunchedEffect
        val initialClip = PtiloOAuthCallbackBus.readClipboardText().orEmpty()
        while (true) {
            delay(800L)
            if (busy) continue
            val clip = PtiloOAuthCallbackBus.readClipboardText().orEmpty().trim()
            if (clip.isNotBlank() && clip != initialClip && clip != lastHandledCallback && PtiloOAuthCallbackBus.isPixivCallback(clip)) {
                lastHandledCallback = clip
                codeInput = clip
                submitPkce(clip, session)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = shapes.extraLarge,
        title = { Text("Pixiv 账号登录与切换", style = typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier.width(500.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (accounts.isNotEmpty()) {
                    Text("已保存账号（与 CLI 共享）", style = typography.labelLarge, color = colorScheme.primary)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        accounts.forEachIndexed { index, acc ->
                            val isCur = activeAccount?.userId == acc.userId
                            SegmentedListItem(
                                onClick = { onSwitch(acc.userId) },
                                selected = isCur,
                                leadingContent = { Icon(painterResource(Res.drawable.pfp), contentDescription = null) },
                                content = { Text(acc.userName) },
                                supportingContent = { Text("@${acc.userAccount} • UID ${acc.userId}") },
                                trailingContent = { TextButton(onClick = { onRemove(acc.userId) }) { Text("移除") } },
                                colors = listItemColors,
                                shapes = segmentedListItemShapes(index, accounts.size)
                            )
                        }
                    }
                    HorizontalDivider()
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = mode == 1, onClick = { mode = 1 }, label = { Text("浏览器 PKCE 登录") }, shape = CircleShape)
                    FilterChip(selected = mode == 0, onClick = { mode = 0 }, label = { Text("Refresh Token 登录") }, shape = CircleShape)
                }

                if (mode == 0) {
                    OutlinedTextField(
                        value = refreshInput,
                        onValueChange = { refreshInput = it },
                        label = { Text("Pixiv Refresh Token") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            if (busy) return@Button
                            busy = true
                            feedback = "正在验证 Refresh Token..."
                            scope.launch {
                                val (ok, msg) = onRefreshTokenLogin(refreshInput)
                                feedback = msg
                                busy = false
                                if (ok) onDismiss()
                            }
                        },
                        enabled = !busy && refreshInput.isNotBlank(),
                        shape = CircleShape
                    ) { Text(if (busy) "登录中..." else "登录并激活") }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val session = onStartPkce()
                                pkce = session
                                if (session != null) {
                                    feedback = "正在打开内置浏览器，登录完成后会自动拦截回调..."
                                    PtiloEmbeddedLoginBrowser.open(
                                        loginUrl = session.loginUrl,
                                        onCallbackCaptured = { uri ->
                                            codeInput = uri
                                            submitPkce(uri, session)
                                        },
                                        onError = { err -> feedback = err }
                                    )
                                }
                            },
                            enabled = !busy,
                            shape = CircleShape
                        ) { Text("内置浏览器登录（推荐）") }

                        FilledTonalButton(
                            onClick = {
                                val session = onStartPkce()
                                pkce = session
                                if (session != null) {
                                    runCatching { if (Desktop.isDesktopSupported()) Desktop.getDesktop().browse(URI(session.loginUrl)) }
                                    feedback = "已在外部浏览器打开，复制回调链接后会自动识别剪贴板"
                                }
                            },
                            enabled = !busy,
                            shape = CircleShape
                        ) { Text("外部浏览器") }
                    }

                    pkce?.let { session ->
                        OutlinedTextField(
                            value = codeInput,
                            onValueChange = { codeInput = it },
                            label = { Text("自动捕获或手动粘贴 pixiv:// 回调 URL / code") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { submitPkce(codeInput, session) },
                            enabled = !busy && codeInput.isNotBlank(),
                            shape = CircleShape
                        ) { Text(if (busy) "正在交换 OAuth Token..." else "完成 PKCE 登录") }
                    }
                }

                var showOAuthConfig by remember { mutableStateOf(!OAuthConfigStore.isConfigured()) }
                var clientIdInput by remember { mutableStateOf(OAuthConfigStore.loadAppId()) }
                var clientSecretInput by remember { mutableStateOf(OAuthConfigStore.loadAppKey()) }

                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (OAuthConfigStore.isConfigured()) "OAuth 客户端参数（已配置）" else "首次登录需配置 Pixiv OAuth 客户端参数",
                        style = typography.labelLarge,
                        color = if (OAuthConfigStore.isConfigured()) colorScheme.onSurfaceVariant else colorScheme.error
                    )
                    TextButton(onClick = { showOAuthConfig = !showOAuthConfig }) {
                        Text(if (showOAuthConfig) "收起" else "编辑")
                    }
                }
                if (showOAuthConfig) {
                    OutlinedTextField(
                        value = clientIdInput,
                        onValueChange = { clientIdInput = it },
                        label = { Text("Client ID (PTILO_OAUTH_APP_ID)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = clientSecretInput,
                        onValueChange = { clientSecretInput = it },
                        label = { Text("Client Secret (PTILO_OAUTH_APP_KEY)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = {
                                OAuthConfigStore.save(clientIdInput, clientSecretInput)
                                showOAuthConfig = false
                                feedback = "已保存至 ~/.ptilo/oauth.properties（桌面端与 CLI 通用）"
                            },
                            enabled = clientIdInput.isNotBlank() && clientSecretInput.isNotBlank(),
                            shape = CircleShape
                        ) { Text("保存配置") }

                        val activeSession = pkce
                        if (activeSession != null && codeInput.isNotBlank()) {
                            Button(
                                onClick = {
                                    OAuthConfigStore.save(clientIdInput, clientSecretInput)
                                    showOAuthConfig = false
                                    submitPkce(codeInput, activeSession)
                                },
                                enabled = !busy && clientIdInput.isNotBlank() && clientSecretInput.isNotBlank(),
                                shape = CircleShape
                            ) { Text("保存并完成登录") }
                        }
                    }
                }

                feedback?.let {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (busy) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text(it, style = typography.bodySmall, color = colorScheme.primary)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("完成") }
        }
    )
}
