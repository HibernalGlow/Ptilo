package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.material3.FloatingToolbarDefaults.ScreenOffset
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import org.ptilo.core.domain.CardAspectMode
import org.ptilo.core.domain.CardInfoStyle
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import org.ptilo.core.domain.DockLabelMode
import org.ptilo.core.domain.DockStyle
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
        val dockContainer = if (settings.dockVibrant) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh
        val dockContent = if (settings.dockVibrant) colorScheme.onPrimaryContainer else colorScheme.onSurface
        val dockCheckedContainer = if (settings.dockVibrant) colorScheme.primary else colorScheme.secondaryContainer
        val dockCheckedContent = if (settings.dockVibrant) colorScheme.onPrimary else colorScheme.onSecondaryContainer

        val visibleTabs = remember(settings.dockTabOrder, settings.dockHiddenTabs) {
            resolveDockTabOrder(settings)
                .mapNotNull { name -> PtiloTab.entries.find { it.name == name } }
                .filter { it == PtiloTab.DISCOVER || it == PtiloTab.SETTINGS || it.name !in settings.dockHiddenTabs }
        }

        Row(modifier = Modifier.fillMaxSize()) {
            // 平板/桌面可选左侧 Expressive 导航栏（手机档自动收起不常驻）
            AnimatedVisibility(
                visible = effectiveSidebar,
                enter = expandHorizontally(motion.defaultSpatialSpec()),
                exit = shrinkHorizontally(motion.defaultSpatialSpec())
            ) {
                NavigationRail(
                    containerColor = if (settings.dockVibrant) colorScheme.surfaceContainerLow else colorScheme.surfaceContainer,
                    header = {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(top = 34.dp, bottom = 12.dp)
                        ) {
                            PtiloExpressiveLogo(size = if (isTablet) 34.dp else 40.dp)
                        }
                    },
                    modifier = Modifier.fillMaxHeight()
                ) {
                    visibleTabs.forEach { tab ->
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
                            label = if (settings.dockLabelMode == DockLabelMode.ICON_ONLY) null else ({ Text(tabLabel, maxLines = 1) }),
                            alwaysShowLabel = settings.dockLabelMode == DockLabelMode.ALWAYS
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(
                        onClick = { showDockCustomize = true },
                        modifier = Modifier.padding(bottom = 14.dp)
                    ) {
                        Icon(painterResource(Res.drawable.menu), contentDescription = "自定义 Dock")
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
                        val dockItemContent: @Composable (PtiloTab) -> Unit = { tab ->
                            val selected = activeTab == tab
                            val tabLabel = tab.label(strings)
                            val showLabel = when (settings.dockLabelMode) {
                                DockLabelMode.ICON_ONLY -> false
                                DockLabelMode.ALWAYS -> !isPhone || selected
                                DockLabelMode.SELECTED_ONLY -> selected
                            }
                            TooltipBox(
                                positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
                                tooltip = { PlainTooltip { Text(tabLabel) } },
                                state = rememberTooltipState()
                            ) {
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
                                        containerColor = dockContainer,
                                        contentColor = dockContent,
                                        checkedContainerColor = dockCheckedContainer,
                                        checkedContentColor = dockCheckedContent
                                    ),
                                    shapes = ToggleButtonShapes(CircleShape, CircleShape, CircleShape),
                                    contentPadding = PaddingValues(
                                        horizontal = when (windowTier) {
                                            PtiloWindowTier.PHONE -> 10.dp
                                            PtiloWindowTier.TABLET -> 14.dp
                                            PtiloWindowTier.DESKTOP -> 18.dp
                                        },
                                        vertical = 8.dp
                                    ),
                                    modifier = Modifier.height(if (isPhone) 46.dp else if (isTablet) 52.dp else 56.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            painter = painterResource(if (selected) tab.selectedIcon else tab.icon),
                                            contentDescription = tabLabel
                                        )
                                        AnimatedVisibility(
                                            visible = showLabel,
                                            enter = expandHorizontally(motion.defaultSpatialSpec()),
                                            exit = shrinkHorizontally(motion.defaultSpatialSpec())
                                        ) {
                                            Text(
                                                text = tabLabel,
                                                fontSize = if (isPhone) 13.sp else 15.sp,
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

                        if (effectiveDockStyle == DockStyle.DOCKED_BOTTOM) {
                            // 底部通栏圆角导航条
                            Surface(
                                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                                color = dockContainer,
                                tonalElevation = 3.dp,
                                modifier = Modifier.fillMaxWidth().zIndex(2f)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = if (isPhone) 8.dp else 10.dp),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    visibleTabs.forEach { dockItemContent(it) }
                                }
                            }
                        } else {
                            // 原版 Tomato 底部悬浮胶囊 Dock（HorizontalFloatingToolbar）
                            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                HorizontalFloatingToolbar(
                                    expanded = true,
                                    colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(
                                        toolbarContainerColor = dockContainer,
                                        toolbarContentColor = dockContent
                                    ),
                                    modifier = Modifier.padding(top = ScreenOffset, bottom = if (isPhone) 10.dp else 18.dp).zIndex(2f)
                                ) {
                                    visibleTabs.forEach { dockItemContent(it) }
                                }
                            }
                        }
                    }
                }
            ) { contentPadding ->
                val showIllustDetail = selectedIllust != null && (activeTab == PtiloTab.DISCOVER || activeTab == PtiloTab.SEARCH || activeTab == PtiloTab.LIBRARY)
                val effectiveDetailStyle = if (isPhone) DetailPresentationStyle.DOME_SHEET else settings.detailPresentationStyle
                val showPinnedLeft = showIllustDetail && effectiveDetailStyle == DetailPresentationStyle.SIDE_PANEL && settings.detailSidebarSide == DetailSidebarSide.LEFT
                val showPinnedRight = showIllustDetail && effectiveDetailStyle == DetailPresentationStyle.SIDE_PANEL && settings.detailSidebarSide == DetailSidebarSide.RIGHT

                @Composable
                fun renderInspector(presentationStyle: DetailPresentationStyle, isWideOverlay: Boolean) {
                    selectedIllust?.let { illust ->
                        IllustInspectorPane(
                            illust = illust,
                            settings = settings,
                            pixivUseCases = pixivUseCases,
                            bottomPadding = if (presentationStyle == DetailPresentationStyle.SIDE_PANEL) contentPadding.calculateBottomPadding() + 16.dp else 16.dp,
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

                Row(modifier = Modifier.fillMaxSize().padding(top = contentPadding.calculateTopPadding())) {
                    // 左侧栏 Pin 样式
                    AnimatedVisibility(
                        visible = showPinnedLeft,
                        enter = fadeIn(motion.fastEffectsSpec()) + slideInHorizontally(motion.defaultSpatialSpec()) { -it },
                        exit = fadeOut(motion.fastEffectsSpec()) + slideOutHorizontally(motion.defaultSpatialSpec()) { -it }
                    ) {
                        renderInspector(DetailPresentationStyle.SIDE_PANEL, isWideOverlay = false)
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
                        renderInspector(DetailPresentationStyle.SIDE_PANEL, isWideOverlay = false)
                    }
                }
            }
        }

        // 悬浮居中卡片样式（Material 3 Expressive 居中弹窗）
        AnimatedVisibility(
            visible = showIllustDetail && effectiveDetailStyle == DetailPresentationStyle.FLOATING_CENTER,
            enter = fadeIn(motion.fastEffectsSpec()) + scaleIn(initialScale = 0.92f, animationSpec = motion.defaultSpatialSpec()),
            exit = fadeOut(motion.fastEffectsSpec()) + scaleOut(targetScale = 0.94f, animationSpec = motion.fastEffectsSpec()),
            modifier = Modifier.fillMaxSize().zIndex(4f)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.52f))
                    .clickable { selectedIllust = null },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .widthIn(max = 940.dp)
                        .fillMaxWidth(0.86f)
                        .fillMaxHeight(0.86f)
                        .clickable(enabled = false) {}
                ) {
                    renderInspector(DetailPresentationStyle.FLOATING_CENTER, isWideOverlay = !isPhone)
                }
            }
        }

        // 圆顶展开样式（Bottom Dome Sheet，手机端亦自动使用此形态）
        AnimatedVisibility(
            visible = showIllustDetail && effectiveDetailStyle == DetailPresentationStyle.DOME_SHEET,
            enter = fadeIn(motion.fastEffectsSpec()) + slideInVertically(motion.defaultSpatialSpec()) { it },
            exit = fadeOut(motion.fastEffectsSpec()) + slideOutVertically(motion.defaultSpatialSpec()) { it },
            modifier = Modifier.fillMaxSize().zIndex(4f)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.48f))
                    .clickable { selectedIllust = null },
                contentAlignment = Alignment.BottomCenter
            ) {
                Box(
                    modifier = Modifier
                        .widthIn(max = 1040.dp)
                        .fillMaxWidth(if (isPhone) 1f else 0.92f)
                        .fillMaxHeight(0.90f)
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DiscoverPage(
    channel: DiscoverChannel,
    period: RankingPeriod,
    items: List<IllustSummaryDto>,
    hasMore: Boolean,
    selectedId: Long?,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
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
    val motion = motionScheme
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

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = horizontalPad), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                        label = { Text(ch.label, maxLines = 1) }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!isLoggedIn && !isCompact) {
                    FilledTonalButton(onClick = onOpenLogin, shape = CircleShape) { Text("登录解锁完整排行") }
                }
                FilledTonalIconButton(onClick = onRefresh, enabled = !isLoading, shapes = IconButtonDefaults.shapes()) {
                    Icon(painterResource(Res.drawable.refresh), contentDescription = "刷新")
                }
            }
        }

        // 二级榜单周期条：仅在「排行榜」频道下以弹簧动效展开，选中胶囊形变
        AnimatedVisibility(
            visible = channel == DiscoverChannel.RANKING,
            enter = fadeIn(motion.fastEffectsSpec()) + expandVertically(motion.defaultSpatialSpec()),
            exit = fadeOut(motion.fastEffectsSpec()) + shrinkVertically(motion.defaultSpatialSpec())
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RankingPeriod.entries.forEach { p ->
                    ToggleButton(
                        checked = p == period,
                        onCheckedChange = { if (it) onSelectPeriod(p) },
                        colors = ToggleButtonDefaults.colors(
                            containerColor = colorScheme.surfaceContainerHigh,
                            contentColor = colorScheme.onSurfaceVariant,
                            checkedContainerColor = colorScheme.secondaryContainer,
                            checkedContentColor = colorScheme.onSecondaryContainer
                        ),
                        shapes = ToggleButtonShapes(
                            shape = shapes.medium,
                            pressedShape = shapes.small,
                            checkedShape = CircleShape
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Text("${p.label}榜", style = typography.labelLarge)
                    }
                }
            }
        }

        when {
            isLoading && items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                ContainedLoadingIndicator(modifier = Modifier.semantics { contentDescription = "正在加载发现内容" })
            }
            error != null && items.isEmpty() -> ExpressiveEmptyCard(
                title = "内容加载失败",
                subtitle = error,
                actionLabel = if (!isLoggedIn) "登录账号" else "重试",
                onAction = if (!isLoggedIn) onOpenLogin else onRefresh
            )
            else -> LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Adaptive(minSize = gridMinDp),
                contentPadding = PaddingValues(bottom = bottomPadding),
                horizontalArrangement = Arrangement.spacedBy(spacing),
                verticalItemSpacing = spacing,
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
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
    windowTier: PtiloWindowTier,
    isLoading: Boolean,
    error: String?,
    bottomPadding: Dp,
    onModeChange: (Int) -> Unit,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    onTogglePinQuery: (String) -> Unit,
    onClearSearchHistory: () -> Unit,
    onLoadMore: () -> Unit,
    onSortChange: (SearchSortType) -> Unit,
    onAiChange: (AiFilterMode) -> Unit,
    onR18Change: (R18FilterMode) -> Unit,
    onOpenLogin: () -> Unit,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onOpenArtist: (UserSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit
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

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = horizontalPad), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Expressive 胶囊式 SearchBar + 分段「插画/画师」切换（窄屏自动纵向排布不挤压）
        val searchBarContent: @Composable (Modifier) -> Unit = { barModifier ->
            Surface(
                shape = CircleShape,
                color = colorScheme.surfaceContainerHigh,
                modifier = barModifier
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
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

        if (isCompact) {
            searchBarContent(Modifier.fillMaxWidth())
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                listOf("插画", "画师").forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = mode == idx,
                        onClick = { onModeChange(idx) },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = 2),
                        label = { Text(label) }
                    )
                }
            }
        } else {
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
                searchBarContent(Modifier.weight(1f))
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
                Spacer(Modifier.width(6.dp))
                AiFilterMode.entries.forEach { a ->
                    FilterChip(selected = a == ai, onClick = { onAiChange(a) }, label = { Text(a.displayName) }, shape = CircleShape)
                }
                Spacer(Modifier.width(6.dp))
                R18FilterMode.entries.forEach { r ->
                    FilterChip(selected = r == r18, onClick = { onR18Change(r) }, label = { Text(r.displayName) }, shape = CircleShape)
                }
                Spacer(Modifier.width(6.dp))
                listOf("1000users入り", "5000users入り", "10000users入り").forEach { threshold ->
                    val active = query.contains(threshold)
                    FilterChip(
                        selected = active,
                        onClick = {
                            val base = query.replace(Regex("\\s*\\d+users入り"), "").trim()
                            val nextQ = if (active) base else if (base.isBlank()) threshold else "$base $threshold"
                            onQueryChange(nextQ)
                            if (nextQ.isNotBlank()) onSearch(nextQ)
                        },
                        label = { Text(threshold) },
                        shape = CircleShape
                    )
                }
            }
        }

        // 置顶搜索与历史记录快捷栏（移植自 Pixiv-Shaft Pinned Search & Search History）
        if (settings.pinnedSearches.isNotEmpty() || settings.searchHistory.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (query.isNotBlank()) {
                    val isPinned = query.trim() in settings.pinnedSearches
                    FilledTonalButton(
                        onClick = { onTogglePinQuery(query.trim()) },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(if (isPinned) "已置顶 ★" else "置顶当前词 ☆", style = typography.labelSmall)
                    }
                }
                settings.pinnedSearches.forEach { pinned ->
                    InputChip(
                        selected = true,
                        onClick = { onSearch(pinned) },
                        label = { Text("★ $pinned", style = typography.labelSmall) },
                        trailingIcon = {
                            Icon(
                                painterResource(Res.drawable.clear),
                                contentDescription = "取消置顶",
                                modifier = Modifier.size(14.dp).clickable { onTogglePinQuery(pinned) }
                            )
                        },
                        shape = CircleShape
                    )
                }
                settings.searchHistory.filterNot { it in settings.pinnedSearches }.take(10).forEach { hist ->
                    AssistChip(
                        onClick = { onSearch(hist) },
                        label = { Text(hist, style = typography.labelSmall) },
                        shape = CircleShape
                    )
                }
                if (settings.searchHistory.isNotEmpty()) {
                    TextButton(onClick = onClearSearchHistory) {
                        Text("清空历史", style = typography.labelSmall)
                    }
                }
            }
        }

        when {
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
                        Text("热门标签趋势 · Pixiv Trending", style = typography.titleMediumEmphasized, color = colorScheme.primary)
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
                columns = StaggeredGridCells.Adaptive(minSize = gridMinDp),
                contentPadding = PaddingValues(bottom = bottomPadding),
                horizontalArrangement = Arrangement.spacedBy(spacing),
                verticalItemSpacing = spacing,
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
    val ratio = remember(illust.id, illust.width, illust.height, settings.cardAspectMode) {
        when (settings.cardAspectMode) {
            CardAspectMode.SQUARE -> 1f
            CardAspectMode.PORTRAIT -> 0.75f
            CardAspectMode.LANDSCAPE -> 1.33f
            CardAspectMode.MASONRY -> if (illust.width > 0 && illust.height > 0) {
                (illust.width.toFloat() / illust.height.toFloat()).coerceIn(0.6f, 1.75f)
            } else 0.85f
        }
    }
    val baseCorner = settings.cardCornerRadiusDp.coerceIn(8, 28)
    val cornerRadius by animateDpAsState(
        targetValue = if (selected) (baseCorner + 8).coerceAtMost(32).dp else baseCorner.dp,
        animationSpec = motionScheme.defaultSpatialSpec(),
        label = "cardCorner"
    )
    val cardContainerColor by animateColorAsState(
        targetValue = if (selected) colorScheme.primaryContainer.copy(alpha = 0.52f) else colorScheme.surfaceBright,
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "cardColor"
    )
    val cardShape = RoundedCornerShape(cornerRadius)
    val subtitleText = remember(illust.authorName, illust.totalBookmarks, settings.cardShowAuthor, settings.cardShowBookmarks) {
        buildList {
            if (settings.cardShowAuthor && illust.authorName.isNotBlank()) add(illust.authorName)
            if (settings.cardShowBookmarks) add("♥ ${illust.totalBookmarks}")
        }.joinToString(" · ")
    }
    val hasAnyMeta = settings.cardShowTitle || subtitleText.isNotEmpty() || settings.cardShowQuickDownload

    Surface(
        shape = cardShape,
        color = cardContainerColor,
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
                if (settings.cardShowBadges) {
                    Row(
                        modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (illust.pageCount > 1) {
                            Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.65f)) {
                                Text("${illust.pageCount}P", style = typography.labelSmall, color = Color.White, modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
                            }
                        }
                        if (illust.seriesId != null) {
                            Surface(shape = CircleShape, color = colorScheme.secondaryContainer) {
                                Text("系列", style = typography.labelSmall, color = colorScheme.onSecondaryContainer, modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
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

                // 底部渐变叠层模式（OVERLAY）
                if (settings.cardInfoStyle == CardInfoStyle.OVERLAY && hasAnyMeta) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomStart)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.76f))
                                )
                            )
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            if (settings.cardShowTitle) {
                                Text(illust.title.ifBlank { "无题" }, style = typography.titleSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (subtitleText.isNotEmpty()) {
                                Text(subtitleText, style = typography.bodySmall, color = Color.White.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (settings.cardShowQuickDownload) {
                            FilledTonalIconButton(
                                onClick = onDownload,
                                shapes = IconButtonDefaults.shapes(),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = Color.Black.copy(alpha = 0.55f),
                                    contentColor = Color.White
                                ),
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(painterResource(Res.drawable.arrow_down), contentDescription = "下载", modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                } else if (settings.cardInfoStyle == CardInfoStyle.MINIMAL && settings.cardShowQuickDownload) {
                    // 纯图极简模式：仅在右下角保留克制的半透明快捷下载按钮
                    FilledTonalIconButton(
                        onClick = onDownload,
                        shapes = IconButtonDefaults.shapes(),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = Color.Black.copy(alpha = 0.48f),
                            contentColor = Color.White
                        ),
                        modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).size(30.dp)
                    ) {
                        Icon(painterResource(Res.drawable.arrow_down), contentDescription = "下载", modifier = Modifier.size(15.dp))
                    }
                }
            }

            // 卡片下方独立信息栏模式（BELOW）
            if (settings.cardInfoStyle == CardInfoStyle.BELOW && hasAnyMeta) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        if (settings.cardShowTitle) {
                            Text(illust.title.ifBlank { "无题" }, style = typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (subtitleText.isNotEmpty()) {
                            Text(
                                subtitleText,
                                style = typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (settings.cardShowQuickDownload) {
                        FilledTonalIconButton(
                            onClick = onDownload,
                            shapes = IconButtonDefaults.shapes(),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(painterResource(Res.drawable.arrow_down), contentDescription = "下载", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun IllustInspectorPane(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    pixivUseCases: PixivUseCases,
    bottomPadding: Dp,
    presentationStyle: DetailPresentationStyle,
    sidebarSide: DetailSidebarSide,
    isPhone: Boolean,
    isWideOverlay: Boolean,
    onChangeStyle: (DetailPresentationStyle, DetailSidebarSide) -> Unit,
    onClose: () -> Unit,
    onOpenArtist: () -> Unit,
    onOpenSeries: (Long, String) -> Unit,
    onSelectRelated: (IllustSummaryDto) -> Unit,
    onOpenViewer: (List<String>, Int) -> Unit,
    onTagClick: (String) -> Unit,
    onBookmark: () -> Unit,
    onDownload: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var pageUrls by remember(illust.id) { mutableStateOf(listOf(illust.previewUrl)) }
    var resolvedSeries by remember(illust.id) {
        mutableStateOf(illust.seriesId?.let { it to (illust.seriesTitle ?: "插画系列 #$it") })
    }
    var relatedItems by remember(illust.id) { mutableStateOf<List<IllustSummaryDto>>(emptyList()) }
    var comments by remember(illust.id) { mutableStateOf<List<IllustCommentDto>>(emptyList()) }
    var commentDraft by remember(illust.id) { mutableStateOf("") }
    var postingComment by remember(illust.id) { mutableStateOf(false) }

    LaunchedEffect(illust.id) {
        pixivUseCases.getIllustrationDetail(illust.id).data?.let { detail ->
            if (detail.pageUrls.isNotEmpty()) {
                pageUrls = detail.pageUrls
                PtiloDesktopImageCache.prefetch(detail.pageUrls, settings, maxCount = 6)
            }
            detail.summary.seriesId?.let { sid ->
                resolvedSeries = sid to (detail.summary.seriesTitle ?: "插画系列 #$sid")
            }
        }
        relatedItems = pixivUseCases.getRelatedIllustrations(illust.id, limit = 12).data?.items.orEmpty()
        comments = pixivUseCases.getIllustComments(illust.id).data.orEmpty()
    }

    val containerShape = when (presentationStyle) {
        DetailPresentationStyle.DOME_SHEET -> RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp, bottomStart = 0.dp, bottomEnd = 0.dp)
        DetailPresentationStyle.FLOATING_CENTER -> shapes.extraLargeIncreased
        DetailPresentationStyle.SIDE_PANEL -> shapes.extraLargeIncreased
    }
    val containerModifier = when (presentationStyle) {
        DetailPresentationStyle.SIDE_PANEL -> Modifier
            .width(360.dp)
            .fillMaxHeight()
            .padding(
                start = if (sidebarSide == DetailSidebarSide.LEFT) 16.dp else 0.dp,
                end = if (sidebarSide == DetailSidebarSide.RIGHT) 16.dp else 0.dp,
                bottom = bottomPadding
            )
        DetailPresentationStyle.FLOATING_CENTER -> Modifier.fillMaxSize()
        DetailPresentationStyle.DOME_SHEET -> Modifier.fillMaxSize()
    }

    Surface(
        modifier = containerModifier,
        shape = containerShape,
        color = colorScheme.surfaceContainerLow,
        tonalElevation = if (presentationStyle == DetailPresentationStyle.FLOATING_CENTER) 6.dp else 3.dp,
        border = if (presentationStyle == DetailPresentationStyle.DOME_SHEET) null else BorderStroke(
            width = 1.dp,
            color = colorScheme.outlineVariant.copy(alpha = 0.32f)
        )
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 圆顶展开模式顶部 M3 Expressive 拖拽指示条
            if (presentationStyle == DetailPresentationStyle.DOME_SHEET) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                        modifier = Modifier.width(40.dp).height(4.dp)
                    ) {}
                }
            }

            // 顶部 Expressive 标题与形态切换栏（支持 Pin 左/右、悬浮居中、圆顶展开）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "作品详情",
                    style = typography.titleMediumEmphasized,
                    color = colorScheme.primary
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!isPhone) {
                        val activeModeIndex = when (presentationStyle) {
                            DetailPresentationStyle.SIDE_PANEL -> if (sidebarSide == DetailSidebarSide.LEFT) 0 else 1
                            DetailPresentationStyle.FLOATING_CENTER -> 2
                            DetailPresentationStyle.DOME_SHEET -> 3
                        }
                        val modeLabels = listOf("左", "右", "居中", "圆顶")
                        SingleChoiceSegmentedButtonRow {
                            modeLabels.forEachIndexed { idx, label ->
                                SegmentedButton(
                                    selected = activeModeIndex == idx,
                                    onClick = {
                                        when (idx) {
                                            0 -> onChangeStyle(DetailPresentationStyle.SIDE_PANEL, DetailSidebarSide.LEFT)
                                            1 -> onChangeStyle(DetailPresentationStyle.SIDE_PANEL, DetailSidebarSide.RIGHT)
                                            2 -> onChangeStyle(DetailPresentationStyle.FLOATING_CENTER, sidebarSide)
                                            3 -> onChangeStyle(DetailPresentationStyle.DOME_SHEET, sidebarSide)
                                        }
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = modeLabels.size),
                                    icon = {},
                                    label = { Text(label, style = typography.labelSmall, maxLines = 1) }
                                )
                            }
                        }
                    }
                    FilledTonalIconButton(
                        onClick = onClose,
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(painterResource(Res.drawable.clear), contentDescription = "关闭", modifier = Modifier.size(16.dp))
                    }
                }
            }

            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.35f))

            @Composable
            fun MetadataAndActionsContent(modifier: Modifier = Modifier) {
                Column(
                    modifier = modifier,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(illust.title.ifBlank { "无题" }, style = typography.titleLargeEmphasized)

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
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
                        resolvedSeries?.let { (sid, stitle) ->
                            Surface(
                                shape = CircleShape,
                                color = colorScheme.secondaryContainer,
                                modifier = Modifier.clip(CircleShape).clickable { onOpenSeries(sid, stitle) }
                            ) {
                                Text(
                                    text = "所属系列：《$stitle》 >",
                                    style = typography.labelMedium,
                                    color = colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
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
                        ToggleButton(
                            checked = illust.isBookmarked,
                            onCheckedChange = { onBookmark() },
                            colors = ToggleButtonDefaults.colors(
                                containerColor = colorScheme.secondaryContainer,
                                contentColor = colorScheme.onSecondaryContainer,
                                checkedContainerColor = colorScheme.tertiaryContainer,
                                checkedContentColor = colorScheme.onTertiaryContainer
                            ),
                            shapes = ToggleButtonShapes(
                                shape = shapes.medium,
                                pressedShape = shapes.small,
                                checkedShape = CircleShape
                            )
                        ) {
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

                    HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.35f))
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
                        Surface(shape = shapes.medium, color = colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(c.userName, style = typography.labelMedium, color = colorScheme.primary)
                                Text(c.comment, style = typography.bodySmall)
                            }
                        }
                    }
                }
            }

            if (isWideOverlay) {
                // 悬浮居中 / 圆顶展开 宽屏双栏 Expressive 布局：左侧完整画作与多图 Carousel，右侧信息与互动
                Row(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1.15f)
                            .fillMaxHeight()
                    ) {
                        IllustMediaShowcase(
                            illust = illust,
                            pageUrls = pageUrls,
                            settings = settings,
                            fillAvailableHeight = true,
                            onOpenViewer = onOpenViewer,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    MetadataAndActionsContent(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                    )
                }
            } else {
                // 侧栏 / 手机单栏布局
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    IllustMediaShowcase(
                        illust = illust,
                        pageUrls = pageUrls,
                        settings = settings,
                        fillAvailableHeight = false,
                        onOpenViewer = onOpenViewer,
                        modifier = Modifier.fillMaxWidth()
                    )
                    MetadataAndActionsContent(modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

/**
 * 作品媒体展示区（Material 3 Expressive）：
 * - 单图：使用 `ContentScale.Fit` + 自适应比例容器，确保画作 100% 完整显示不被裁切。
 * - 多图：使用 Material 3 Expressive `HorizontalMultiBrowseCarousel`，相邻图片自然露出边缘，
 *   且内部图片保持 `ContentScale.Fit` 完整呈现，点击任意一页直接跳到大图查看器对应页码。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IllustMediaShowcase(
    illust: IllustSummaryDto,
    pageUrls: List<String>,
    settings: PtiloSettings,
    fillAvailableHeight: Boolean,
    onOpenViewer: (List<String>, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val urls = remember(illust.id, pageUrls) {
        pageUrls.ifEmpty { listOf(illust.previewUrl) }
    }
    val naturalRatio = remember(illust.id, illust.width, illust.height) {
        if (illust.width > 0 && illust.height > 0) {
            (illust.width.toFloat() / illust.height.toFloat()).coerceIn(0.5f, 1.85f)
        } else 0.85f
    }

    if (urls.size <= 1) {
        val boxModifier = if (fillAvailableHeight) {
            Modifier.fillMaxSize()
        } else {
            Modifier
                .fillMaxWidth()
                .heightIn(min = 210.dp, max = 430.dp)
                .aspectRatio(naturalRatio, matchHeightConstraintsFirst = false)
        }
        Surface(
            shape = shapes.largeIncreased,
            color = colorScheme.surfaceContainer,
            modifier = modifier
                .then(boxModifier)
                .clip(shapes.largeIncreased)
                .clickable { onOpenViewer(urls, 0) }
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                PtiloAsyncImage(
                    url = urls.first(),
                    settings = settings,
                    contentDescription = illust.title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(4.dp)
                )
                Surface(
                    modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp),
                    shape = CircleShape,
                    color = colorScheme.surfaceContainerHighest.copy(alpha = 0.90f)
                ) {
                    Text(
                        text = "点击查看大图",
                        style = typography.labelSmall,
                        color = colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    } else {
        val carouselState = rememberCarouselState(initialItem = 0) { urls.size }
        BoxWithConstraints(
            modifier = if (fillAvailableHeight) modifier.fillMaxSize() else modifier.fillMaxWidth()
        ) {
            val carouselHeight = if (fillAvailableHeight) maxHeight else 340.dp
            val preferredItemWidth = (maxWidth - 52.dp).coerceAtLeast(180.dp)

            Box(modifier = Modifier.fillMaxWidth().height(carouselHeight)) {
                HorizontalMultiBrowseCarousel(
                    state = carouselState,
                    preferredItemWidth = preferredItemWidth,
                    itemSpacing = 8.dp,
                    contentPadding = PaddingValues(horizontal = 2.dp),
                    modifier = Modifier.fillMaxSize()
                ) { index ->
                    val pageUrl = urls[index]
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .maskClip(shapes.largeIncreased)
                            .background(colorScheme.surfaceContainer)
                            .clickable { onOpenViewer(urls, index) }
                    ) {
                        PtiloAsyncImage(
                            url = pageUrl,
                            settings = settings,
                            contentDescription = "${illust.title} (${index + 1}/${urls.size})",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(4.dp)
                        )
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.surfaceContainerHighest.copy(alpha = 0.88f),
                            modifier = Modifier.align(Alignment.TopEnd).padding(10.dp)
                        ) {
                            Text(
                                text = "${index + 1} / ${urls.size}",
                                style = typography.labelSmall,
                                color = colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                        .clip(CircleShape)
                        .clickable { onOpenViewer(urls, 0) },
                    shape = CircleShape,
                    color = colorScheme.surfaceContainerHighest.copy(alpha = 0.90f)
                ) {
                    Text(
                        text = "查看大图 (${urls.size}P)",
                        style = typography.labelSmall,
                        color = colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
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
            Text("下载中心", style = typography.headlineSmallEmphasized, color = colorScheme.onSurface)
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
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    "#${t.workId} • ${t.downloadedBytes / 1024} / ${(t.totalBytes.coerceAtLeast(t.downloadedBytes)) / 1024} KB" +
                                        (t.errorMessage?.let { " • $it" } ?: "")
                                )
                                if (t.state == "RUNNING" || t.state == "QUEUED") {
                                    LinearWavyProgressIndicator(
                                        progress = { progress },
                                        modifier = Modifier.fillMaxWidth().semantics {
                                            contentDescription = "下载进度 ${(progress * 100).toInt()}%"
                                        }
                                    )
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
    Surface(shape = shapes.largeIncreased, color = containerColor, modifier = modifier) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = typography.labelMedium, color = contentColor.copy(alpha = 0.85f))
            Text(value.toString(), style = typography.headlineMediumEmphasized, color = contentColor)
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
        shape = shapes.extraLargeIncreased,
        title = { Text("Pixiv 账号登录与切换", style = typography.titleLargeEmphasized) },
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

                SingleChoiceSegmentedButtonRow {
                    listOf(1 to "浏览器 PKCE 登录", 0 to "Refresh Token 登录").forEachIndexed { idx, (m, label) ->
                        SegmentedButton(
                            selected = mode == m,
                            onClick = { mode = m },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = 2),
                            label = { Text(label) }
                        )
                    }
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
