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
import kotlinx.coroutines.launch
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
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.AiFilterMode
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.R18FilterMode
import org.ptilo.core.domain.SearchSortType
import org.ptilo.core.domain.SettingsRepository
import java.awt.Desktop
import java.io.File
import java.net.URI
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.folder
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.mobile_text
import tomato.shared.generated.resources.pfp
import tomato.shared.generated.resources.query_stats
import tomato.shared.generated.resources.refresh
import tomato.shared.generated.resources.settings
import tomato.shared.generated.resources.settings_filled

private enum class PtiloTab(
    val label: String,
    val icon: DrawableResource,
    val selectedIcon: DrawableResource = icon
) {
    DISCOVER("发现", Res.drawable.grid_view),
    SEARCH("搜索", Res.drawable.query_stats),
    NOVELS("小说", Res.drawable.mobile_text),
    DOWNLOADS("下载", Res.drawable.arrow_down),
    SETTINGS("设置", Res.drawable.settings, Res.drawable.settings_filled)
}

private enum class FeedCategory(val label: String, val apiMode: String) {
    DAY("今日榜", "day"),
    RECOMMENDED("为你推荐", "recommended"),
    WEEK("本周榜", "week"),
    MONTH("本月榜", "month"),
    ORIGINAL("原创榜", "week_original"),
    ROOKIE("新人榜", "week_rookie")
}

/**
 * 完整复用 Tomato 的 MD3 Expressive 底座（MaterialExpressiveTheme、HorizontalFloatingToolbar Dock、
 * MotionScheme 弹性动画、SegmentedListItem、ThemePickerListItem、ColorSchemePickerListItem、SliderListItem），
 * 将业务与文字全部替换为 Shaft / Ptilo 架构。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PtiloMainScreen(
    appTheme: String,
    seedColor: Color,
    blackTheme: Boolean,
    onThemeChange: (String) -> Unit,
    onSeedColorChange: (Color) -> Unit,
    onBlackThemeChange: (Boolean) -> Unit,
    authUseCases: AuthUseCases = koinInject(),
    pixivUseCases: PixivUseCases = koinInject(),
    downloadUseCases: DownloadAndTaskUseCases = koinInject(),
    settingsUseCases: SettingsUseCases = koinInject(),
    settingsRepository: SettingsRepository = koinInject()
) {
    val scope = rememberCoroutineScope()
    val motion = motionScheme

    var activeTab by remember { mutableStateOf(PtiloTab.DISCOVER) }
    var settings by remember { mutableStateOf(settingsRepository.load()) }

    var authStatus by remember { mutableStateOf(authUseCases.status().data) }
    var accounts by remember { mutableStateOf(authUseCases.listAccounts().data.orEmpty()) }
    var showAuthDialog by remember { mutableStateOf(false) }

    var feedCategory by remember { mutableStateOf(FeedCategory.DAY) }
    var discoverItems by remember { mutableStateOf<List<IllustSummaryDto>>(emptyList()) }
    var discoverLoading by remember { mutableStateOf(false) }
    var discoverError by remember { mutableStateOf<String?>(null) }

    var searchQuery by remember { mutableStateOf("") }
    var searchSort by remember { mutableStateOf(SearchSortType.DATE_DESC) }
    var searchAi by remember { mutableStateOf(AiFilterMode.DO_NOT_FILTER) }
    var searchR18 by remember { mutableStateOf(R18FilterMode.ALL) }
    var searchItems by remember { mutableStateOf<List<IllustSummaryDto>>(emptyList()) }
    var searchLoading by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }

    var selectedIllust by remember { mutableStateOf<IllustSummaryDto?>(null) }
    var viewerIllust by remember { mutableStateOf<IllustSummaryDto?>(null) }
    var tasks by remember { mutableStateOf(downloadUseCases.listTasks().data?.items.orEmpty()) }
    var diagnostics by remember { mutableStateOf<DiagnosticReportDto?>(null) }
    var diagLoading by remember { mutableStateOf(false) }
    var snackbarMessage by remember { mutableStateOf<String?>(null) }

    fun refreshAuth() {
        authStatus = authUseCases.status().data
        accounts = authUseCases.listAccounts().data.orEmpty()
    }

    fun loadDiscover(cat: FeedCategory = feedCategory) {
        feedCategory = cat
        discoverLoading = true
        discoverError = null
        scope.launch {
            val resp = pixivUseCases.getHomeFeed(mode = cat.apiMode, limit = 40)
            if (resp.ok) {
                discoverItems = resp.data?.items.orEmpty()
            } else {
                discoverError = resp.error?.message ?: "加载失败"
            }
            discoverLoading = false
        }
    }

    fun executeSearch(query: String = searchQuery) {
        searchQuery = query
        if (query.isBlank()) return
        searchLoading = true
        searchError = null
        scope.launch {
            val resp = pixivUseCases.searchIllustrations(
                query = query,
                sort = searchSort,
                aiFilter = searchAi,
                r18Filter = searchR18,
                limit = 40
            )
            if (resp.ok) {
                searchItems = resp.data?.items.orEmpty()
            } else {
                searchError = resp.error?.message ?: "搜索失败"
            }
            searchLoading = false
        }
    }

    LaunchedEffect(Unit) {
        loadDiscover(FeedCategory.DAY)
    }

    Box(modifier = Modifier.fillMaxSize().background(topBarColors.containerColor)) {
        Scaffold(
            containerColor = topBarColors.containerColor,
            topBar = {
                if (activeTab != PtiloTab.SETTINGS) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 84.dp, end = 20.dp, top = 12.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
                                Text(authStatus?.activeAccount?.userName ?: "未登录 · 点击登录", style = typography.labelLarge)
                            }
                        }
                    }
                }
            },
            bottomBar = {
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
                            ToggleButton(
                                checked = selected,
                                onCheckedChange = {
                                    activeTab = tab
                                    if (tab == PtiloTab.DOWNLOADS) {
                                        tasks = downloadUseCases.listTasks().data?.items.orEmpty()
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
                                        contentDescription = tab.label
                                    )
                                    AnimatedVisibility(
                                        visible = selected,
                                        enter = expandHorizontally(motion.defaultSpatialSpec()),
                                        exit = shrinkHorizontally(motion.defaultSpatialSpec())
                                    ) {
                                        Text(
                                            text = tab.label,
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
                                category = feedCategory,
                                items = discoverItems,
                                selectedId = selectedIllust?.id,
                                settings = settings,
                                isLoading = discoverLoading,
                                error = discoverError,
                                isLoggedIn = authStatus?.authenticated == true,
                                bottomPadding = contentPadding.calculateBottomPadding() + 24.dp,
                                onSelectCategory = { loadDiscover(it) },
                                onRefresh = { loadDiscover(feedCategory) },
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
                                query = searchQuery,
                                sort = searchSort,
                                ai = searchAi,
                                r18 = searchR18,
                                items = searchItems,
                                selectedId = selectedIllust?.id,
                                settings = settings,
                                isLoading = searchLoading,
                                error = searchError,
                                bottomPadding = contentPadding.calculateBottomPadding() + 24.dp,
                                onQueryChange = { searchQuery = it },
                                onSearch = { executeSearch(it) },
                                onSortChange = { searchSort = it; if (searchQuery.isNotBlank()) executeSearch() },
                                onAiChange = { searchAi = it; if (searchQuery.isNotBlank()) executeSearch() },
                                onR18Change = { searchR18 = it; if (searchQuery.isNotBlank()) executeSearch() },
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
                                bottomPadding = contentPadding.calculateBottomPadding() + 24.dp,
                                onThemeChange = onThemeChange,
                                onSeedColorChange = onSeedColorChange,
                                onBlackThemeChange = onBlackThemeChange,
                                onUpdateSettings = { updated ->
                                    settings = updated
                                    settingsRepository.save(updated)
                                    snackbarMessage = "设置已保存"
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
                                        settings = settingsRepository.load()
                                        snackbarMessage = "已导入 Shaft 设置"
                                    }
                                }
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = selectedIllust != null && (activeTab == PtiloTab.DISCOVER || activeTab == PtiloTab.SEARCH),
                    enter = slideInHorizontally(motion.defaultSpatialSpec()) { it },
                    exit = slideOutHorizontally(motion.defaultSpatialSpec()) { it }
                ) {
                    selectedIllust?.let { illust ->
                        IllustInspectorPane(
                            illust = illust,
                            settings = settings,
                            bottomPadding = contentPadding.calculateBottomPadding() + 16.dp,
                            onClose = { selectedIllust = null },
                            onOpenViewer = { viewerIllust = illust },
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

        AnimatedVisibility(
            visible = viewerIllust != null,
            enter = fadeIn(motion.defaultEffectsSpec()),
            exit = fadeOut(motion.defaultEffectsSpec())
        ) {
            viewerIllust?.let { illust ->
                PtiloImageViewerOverlay(
                    illust = illust,
                    pageUrls = listOf(illust.previewUrl),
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

        if (showAuthDialog) {
            AuthManageDialog(
                accounts = accounts,
                activeAccount = authStatus?.activeAccount,
                onStartPkce = {
                    val res = authUseCases.startPkceLogin().data
                    res?.let {
                        runCatching { if (Desktop.isDesktopSupported()) Desktop.getDesktop().browse(URI(it.loginUrl)) }
                    }
                    res
                },
                onCompletePkce = { code, verifier ->
                    val res = authUseCases.completePkceLogin(code, verifier)
                    if (res.ok) {
                        refreshAuth()
                        loadDiscover(feedCategory)
                    }
                    res.ok to (res.error?.message ?: "登录成功：${res.data?.userName}")
                },
                onRefreshTokenLogin = { token ->
                    val res = authUseCases.loginWithRefreshToken(token)
                    if (res.ok) {
                        refreshAuth()
                        loadDiscover(feedCategory)
                    }
                    res.ok to (res.error?.message ?: "登录成功：${res.data?.userName}")
                },
                onSwitch = { uid ->
                    authUseCases.switchAccount(uid)
                    refreshAuth()
                    loadDiscover(feedCategory)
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

@Composable
private fun DiscoverPage(
    category: FeedCategory,
    items: List<IllustSummaryDto>,
    selectedId: Long?,
    settings: PtiloSettings,
    isLoading: Boolean,
    error: String?,
    isLoggedIn: Boolean,
    bottomPadding: Dp,
    onSelectCategory: (FeedCategory) -> Unit,
    onRefresh: () -> Unit,
    onOpenLogin: () -> Unit,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FeedCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = cat == category,
                        onClick = { onSelectCategory(cat) },
                        label = { Text(cat.label) },
                        shape = CircleShape
                    )
                }
            }
            if (!isLoggedIn) {
                FilledTonalButton(onClick = onOpenLogin, shape = CircleShape) { Text("登录解锁完整排行") }
            }
            FilledTonalIconButton(onClick = onRefresh, enabled = !isLoading, shapes = IconButtonDefaults.shapes()) {
                Icon(painterResource(Res.drawable.refresh), contentDescription = "刷新")
            }
        }

        when {
            isLoading && items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            error != null && items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(error, color = colorScheme.error, style = typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onRefresh, shape = CircleShape) { Text("重试") }
                        FilledTonalButton(onClick = onOpenLogin, shape = CircleShape) { Text("登录账号") }
                    }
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
                    IllustMasonryCard(
                        illust = illust,
                        settings = settings,
                        selected = illust.id == selectedId,
                        onClick = { onSelectIllust(illust) },
                        onDownload = { onQuickDownload(illust) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchPage(
    query: String,
    sort: SearchSortType,
    ai: AiFilterMode,
    r18: R18FilterMode,
    items: List<IllustSummaryDto>,
    selectedId: Long?,
    settings: PtiloSettings,
    isLoading: Boolean,
    error: String?,
    bottomPadding: Dp,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    onSortChange: (SearchSortType) -> Unit,
    onAiChange: (AiFilterMode) -> Unit,
    onR18Change: (R18FilterMode) -> Unit,
    onOpenLogin: () -> Unit,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text("输入 Pixiv 标签或关键词（需登录后使用搜索接口）") },
                singleLine = true,
                shape = CircleShape,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = { onSearch(query) },
                enabled = !isLoading && query.isNotBlank(),
                shape = CircleShape,
                modifier = Modifier.height(52.dp)
            ) { Text("搜索") }
        }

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

        when {
            isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            error != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(error, color = colorScheme.error, style = typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onOpenLogin, shape = CircleShape) { Text("登录 Pixiv 账号") }
                        OutlinedButton(onClick = { onSearch(query) }, shape = CircleShape) { Text("重试") }
                    }
                }
            }
            items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("输入关键词搜索 Pixiv 插画，或从发现页点击标签跳转", color = colorScheme.onSurfaceVariant)
            }
            else -> LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Adaptive(minSize = 210.dp),
                contentPadding = PaddingValues(bottom = bottomPadding),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalItemSpacing = 12.dp,
                modifier = Modifier.fillMaxSize()
            ) {
                items(items, key = { it.id }) { illust ->
                    IllustMasonryCard(
                        illust = illust,
                        settings = settings,
                        selected = illust.id == selectedId,
                        onClick = { onSelectIllust(illust) },
                        onDownload = { onQuickDownload(illust) }
                    )
                }
            }
        }
    }
}

@Composable
private fun IllustMasonryCard(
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
    bottomPadding: Dp,
    onClose: () -> Unit,
    onOpenViewer: () -> Unit,
    onTagClick: (String) -> Unit,
    onBookmark: () -> Unit,
    onDownload: () -> Unit
) {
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
                modifier = Modifier.fillMaxWidth().height(220.dp).clip(shapes.large).clickable(onClick = onOpenViewer)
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
                    Text("点击查看大图", style = typography.labelSmall, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                }
            }

            Text(illust.title.ifBlank { "无题" }, style = typography.titleLarge)
            Text(
                "${illust.authorName} • #${illust.id} • ${illust.width}×${illust.height} • ${illust.pageCount}P",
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
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("GUI / CLI 共享下载队列 (${tasks.size})", style = typography.titleLarge)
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

        if (tasks.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("暂无下载任务；通过本界面或 `ptilo download` 创建的任务都会实时同步在此", color = colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = bottomPadding),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(tasks, key = { _, t -> t.taskId }) { index, t ->
                    SegmentedListItem(
                        onClick = {},
                        leadingContent = { Icon(painterResource(Res.drawable.arrow_down), contentDescription = null) },
                        content = { Text("${t.title}  [${t.state}]") },
                        supportingContent = {
                            Text(
                                "#${t.workId} • ${t.downloadedBytes} / ${t.totalBytes} B" +
                                    (t.errorMessage?.let { " • $it" } ?: "")
                            )
                        },
                        trailingContent = if (t.state == "QUEUED" || t.state == "RUNNING") {
                            { TextButton(onClick = { onCancel(t.taskId) }) { Text("取消") } }
                        } else null,
                        colors = listItemColors,
                        shapes = segmentedListItemShapes(index, tasks.size)
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthManageDialog(
    accounts: List<AccountSummaryDto>,
    activeAccount: AccountSummaryDto?,
    onStartPkce: () -> AuthLoginStartDto?,
    onCompletePkce: (String, String) -> Pair<Boolean, String>,
    onRefreshTokenLogin: (String) -> Pair<Boolean, String>,
    onSwitch: (Long) -> Unit,
    onRemove: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    var pkce by remember { mutableStateOf<AuthLoginStartDto?>(null) }
    var codeInput by remember { mutableStateOf("") }
    var refreshInput by remember { mutableStateOf("") }
    var mode by remember { mutableIntStateOf(0) }
    var feedback by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = shapes.extraLarge,
        title = { Text("Pixiv 账号登录与切换", style = typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier.width(480.dp).verticalScroll(rememberScrollState()),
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
                    FilterChip(selected = mode == 0, onClick = { mode = 0 }, label = { Text("Refresh Token 登录") }, shape = CircleShape)
                    FilterChip(selected = mode == 1, onClick = { mode = 1 }, label = { Text("浏览器 PKCE 登录") }, shape = CircleShape)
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
                            val (_, msg) = onRefreshTokenLogin(refreshInput)
                            feedback = msg
                        },
                        enabled = refreshInput.isNotBlank(),
                        shape = CircleShape
                    ) { Text("登录并激活") }
                } else {
                    Button(onClick = { pkce = onStartPkce() }, shape = CircleShape) { Text("打开浏览器登录 Pixiv") }
                    pkce?.let { session ->
                        OutlinedTextField(
                            value = session.loginUrl,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("登录链接") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = codeInput,
                            onValueChange = { codeInput = it },
                            label = { Text("粘贴回调 URL 或 code") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                val (_, msg) = onCompletePkce(codeInput, session.codeVerifier)
                                feedback = msg
                            },
                            enabled = codeInput.isNotBlank(),
                            shape = CircleShape
                        ) { Text("完成 PKCE 登录") }
                    }
                }

                feedback?.let {
                    Text(it, style = typography.bodySmall, color = colorScheme.primary)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("完成") }
        }
    )
}
