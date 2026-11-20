package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.Request
import org.jetbrains.compose.resources.painterResource
import org.koin.mp.KoinPlatformTools
import org.nsh07.pomodoro.ui.theme.CustomColors.detailPaneTopBarColors
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.CustomColors.topBarColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.NovelReadDto
import org.ptilo.core.contracts.NovelSeriesDetailDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.infrastructure.network.PixivNetworkFactory
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.folder
import tomato.shared.generated.resources.mobile_text
import tomato.shared.generated.resources.query_stats
import tomato.shared.generated.resources.refresh

/**
 * Pixiv Novel Marker (v2/novel/markers) 同步引擎
 */
object PtiloNovelMarkerSync {
    private fun accountRepo(): AccountRepository? =
        runCatching { KoinPlatformTools.defaultContext().getOrNull()?.getOrNull<AccountRepository>() }.getOrNull()

    suspend fun addMarker(settings: PtiloSettings, novelId: Long, page: Int = 1): Boolean = withContext(Dispatchers.IO) {
        try {
            val token = accountRepo()?.getActiveAccount()?.accessToken ?: return@withContext false
            val client = PixivNetworkFactory.createApiClient(settings, { token }, { null })
            val form = FormBody.Builder()
                .add("novel_id", novelId.toString())
                .add("page", page.toString())
                .build()
            val req = Request.Builder()
                .url("https://app-api.pixiv.net/v2/novel/markers/add")
                .post(form)
                .build()
            client.newCall(req).execute().use { it.isSuccessful }
        } catch (_: Exception) {
            false
        }
    }
}

/**
 * 桌面端/移动端自适应小说工作区（Material 3 Expressive 规范）：
 * - 宽屏：双栏目录 + 大屏纸感阅读器
 * - 窄屏 (`isCompact`)：单栏列表，点选小说后进入全屏阅读器并提供返回按钮（侧栏不常驻）
 * - 支持「小说搜索 / 我的小说收藏」切换、阅读器一键收藏、以及「小说系列目录」弹窗
 * - Novel Marker 云端进度同步 (`v2/novel/markers`)、章节与进度精准跳转
 * - 支持本地 TXT 文件导入沉浸式阅读器 (`PtiloLocalTxtReader`)
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloNovelScreen(
    pixivUseCases: PixivUseCases,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    bottomPadding: Dp,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onOpenLogin: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val isCompact = windowTier == PtiloWindowTier.PHONE
    val isTablet = windowTier == PtiloWindowTier.TABLET
    val scope = rememberCoroutineScope()
    var novelTab by remember { mutableIntStateOf(0) } // 0 = 搜索, 1 = 收藏, 2 = 推荐, 3 = 排行, 4 = 最新
    var novelRankingMode by remember { mutableStateOf("day") }
    var query by remember { mutableStateOf("") }
    var searchNovels by remember { mutableStateOf<List<NovelSummaryDto>>(emptyList()) }
    var bookmarkNovels by remember { mutableStateOf<List<NovelSummaryDto>>(emptyList()) }
    var recommendedNovels by remember { mutableStateOf<List<NovelSummaryDto>>(emptyList()) }
    var rankingNovels by remember { mutableStateOf<List<NovelSummaryDto>>(emptyList()) }
    var newNovels by remember { mutableStateOf<List<NovelSummaryDto>>(emptyList()) }
    var bookmarksLoaded by remember { mutableStateOf(false) }
    var recommendedLoaded by remember { mutableStateOf(false) }
    var rankingLoadedMode by remember { mutableStateOf<String?>(null) }
    var newNovelsLoaded by remember { mutableStateOf(false) }
    var selectedNovelId by remember { mutableStateOf<Long?>(null) }
    var readingContent by remember { mutableStateOf<NovelReadDto?>(null) }
    var isSearching by remember { mutableStateOf(false) }
    var isReading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var seriesDialogTarget by remember { mutableStateOf<Pair<Long, String>?>(null) }

    // 本地 TXT 与云端 Marker / 章节跳转状态
    var showLocalTxtReader by remember { mutableStateOf(false) }
    var showChapterJumpDialog by remember { mutableStateOf(false) }
    var seriesDetailForJump by remember { mutableStateOf<NovelSeriesDetailDto?>(null) }
    val savedMarkers = remember { mutableStateMapOf<Long, Int>() } // novelId -> page
    val scrollState = rememberScrollState()

    if (showLocalTxtReader) {
        PtiloLocalTxtReader(
            settings = settings,
            onClose = { showLocalTxtReader = false },
            onShowMessage = onShowMessage
        )
        return
    }

    fun loadNovel(id: Long) {
        selectedNovelId = id
        isReading = true
        scope.launch {
            val res = pixivUseCases.readNovel(id)
            if (res.ok) {
                readingContent = res.data
                scrollState.scrollTo(0)
                // 如果有系列，预加载系列章节供快速跳转
                if (res.data?.seriesId != null) {
                    val sRes = pixivUseCases.getNovelSeries(res.data!!.seriesId!!)
                    if (sRes.ok) seriesDetailForJump = sRes.data
                } else {
                    seriesDetailForJump = null
                }
            } else {
                onShowMessage(res.error?.message ?: "读取小说失败")
            }
            isReading = false
        }
    }

    fun loadBookmarkNovels(force: Boolean = false) {
        if (!force && bookmarksLoaded) return
        isSearching = true
        errorMsg = null
        scope.launch {
            val res = pixivUseCases.listNovelBookmarks(limit = 40)
            if (res.ok) {
                bookmarkNovels = res.data?.items.orEmpty()
                bookmarksLoaded = true
            } else {
                errorMsg = res.error?.message ?: "获取小说收藏失败"
            }
            isSearching = false
        }
    }

    fun loadRecommendedNovels(force: Boolean = false) {
        if (!force && recommendedLoaded) return
        isSearching = true
        errorMsg = null
        scope.launch {
            val res = pixivUseCases.getRecommendedNovels(limit = 40)
            if (res.ok) {
                recommendedNovels = res.data?.items.orEmpty()
                recommendedLoaded = true
            } else {
                errorMsg = res.error?.message ?: "获取推荐小说失败"
            }
            isSearching = false
        }
    }

    fun loadRankingNovels(mode: String = novelRankingMode, force: Boolean = false) {
        novelRankingMode = mode
        if (!force && rankingLoadedMode == mode) return
        isSearching = true
        errorMsg = null
        scope.launch {
            val res = pixivUseCases.getNovelRanking(mode = mode, limit = 40)
            if (res.ok) {
                rankingNovels = res.data?.items.orEmpty()
                rankingLoadedMode = mode
            } else {
                errorMsg = res.error?.message ?: "获取小说排行榜失败"
            }
            isSearching = false
        }
    }

    fun loadNewNovels(force: Boolean = false) {
        if (!force && newNovelsLoaded) return
        isSearching = true
        errorMsg = null
        scope.launch {
            val res = pixivUseCases.getNewNovels(limit = 40)
            if (res.ok) {
                newNovels = res.data?.items.orEmpty()
                newNovelsLoaded = true
            } else {
                errorMsg = res.error?.message ?: "获取最新小说失败"
            }
            isSearching = false
        }
    }

    fun selectNovelTab(tab: Int) {
        novelTab = tab
        errorMsg = null
        when (tab) {
            1 -> loadBookmarkNovels()
            2 -> loadRecommendedNovels()
            3 -> loadRankingNovels(novelRankingMode)
            4 -> loadNewNovels()
        }
    }

    fun doSearch() {
        if (query.isBlank()) return
        novelTab = 0
        isSearching = true
        errorMsg = null
        scope.launch {
            val res = pixivUseCases.searchNovels(query, limit = 30)
            if (res.ok) {
                searchNovels = res.data?.items.orEmpty()
            } else {
                errorMsg = res.error?.message ?: "搜索小说失败"
            }
            isSearching = false
        }
    }

    val activeList = when (novelTab) {
        1 -> bookmarkNovels
        2 -> recommendedNovels
        3 -> rankingNovels
        4 -> newNovels
        else -> searchNovels
    }
    val showReaderOnCompact = isCompact && (readingContent != null || isReading)

    val listPane: @Composable (Modifier) -> Unit = { paneModifier ->
        val orderedNovelTabs = remember(settings.tabOrders) {
            resolveTabOrder(settings, PtiloTabGroups.NOVEL_TAB).map { key ->
                when (key) {
                    "BOOKMARKS" -> 1 to "收藏"
                    "RECOMMENDED" -> 2 to "推荐"
                    "RANKING" -> 3 to "排行"
                    "NEW" -> 4 to "最新"
                    else -> 0 to "搜索"
                }
            }
        }

        Column(
            modifier = paneModifier.padding(
                start = if (isCompact) 16.dp else 20.dp,
                end = if (isCompact) 16.dp else 12.dp,
                bottom = bottomPadding
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isCompact || isTablet) {
                    PtiloMobileTabStrip(
                        selectedIndex = orderedNovelTabs.indexOfFirst { it.first == novelTab },
                        itemCount = orderedNovelTabs.size,
                        modifier = Modifier.weight(1f)
                    ) {
                        items(orderedNovelTabs.size) { idx ->
                            val (targetTab, label) = orderedNovelTabs[idx]
                            PtiloMobileTabChip(
                                label = label,
                                selected = novelTab == targetTab,
                                onClick = { selectNovelTab(targetTab) }
                            )
                        }
                    }
                } else {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1f)) {
                        orderedNovelTabs.forEachIndexed { idx, (targetTab, label) ->
                            SegmentedButton(
                                selected = novelTab == targetTab,
                                onClick = { selectNovelTab(targetTab) },
                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = orderedNovelTabs.size),
                                label = { Text(label, maxLines = 1) }
                            )
                        }
                    }
                }
                Spacer(Modifier.width(6.dp))
                // 导入本地 TXT 按钮
                FilledTonalButton(
                    onClick = { showLocalTxtReader = true },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(painterResource(Res.drawable.folder), contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("TXT", fontSize = 12.sp)
                }

                if (novelTab != 0) {
                    Spacer(Modifier.width(6.dp))
                    FilledTonalIconButton(
                        onClick = {
                            when (novelTab) {
                                1 -> loadBookmarkNovels(force = true)
                                2 -> loadRecommendedNovels(force = true)
                                3 -> loadRankingNovels(novelRankingMode, force = true)
                                4 -> loadNewNovels(force = true)
                            }
                        },
                        shapes = IconButtonDefaults.shapes()
                    ) {
                        Icon(painterResource(Res.drawable.refresh), contentDescription = "刷新")
                    }
                }
            }

            if (novelTab == 3) {
                val rankingModes = listOf(
                    "day" to "今日",
                    "week" to "本周",
                    "day_male" to "男性向",
                    "day_female" to "女性向",
                    "week_rookie" to "新人"
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    rankingModes.forEach { (mode, label) ->
                        FilterChip(
                            selected = novelRankingMode == mode,
                            onClick = { loadRankingNovels(mode, force = false) },
                            label = { Text(label, fontSize = 12.sp) }
                        )
                    }
                }
            }

            if (novelTab == 0) {
                Surface(
                    shape = CircleShape,
                    color = colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(painterResource(Res.drawable.query_stats), contentDescription = null, tint = colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                        TextField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = { Text("搜索 Pixiv 小说...", style = typography.bodyMedium) },
                            singleLine = true,
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = colorScheme.surfaceContainerHigh,
                                unfocusedContainerColor = colorScheme.surfaceContainerHigh,
                                focusedIndicatorColor = colorScheme.surfaceContainerHigh,
                                unfocusedIndicatorColor = colorScheme.surfaceContainerHigh
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = { doSearch() },
                            enabled = !isSearching && query.isNotBlank(),
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                        ) { Text("搜索") }
                    }
                }
            }

            when {
                isSearching -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ContainedLoadingIndicator(modifier = Modifier.semantics { contentDescription = "正在加载小说" })
                }
                errorMsg != null -> ExpressiveEmptyCard(
                    title = if (novelTab == 0) "搜索失败" else "加载小说收藏失败",
                    subtitle = errorMsg!!,
                    actionLabel = "登录 Pixiv 账号",
                    onAction = onOpenLogin
                )
                activeList.isEmpty() -> ExpressiveEmptyCard(
                    title = if (novelTab == 0) "探索 Pixiv 小说" else "暂无收藏小说",
                    subtitle = if (novelTab == 0) {
                        "输入作品名、角色名或关键词即可开始搜索，也可点击「导入TXT」阅读本地小说。"
                    } else {
                        "在阅读器顶部点击「收藏」按钮，即可把喜欢的小说同步到 Pixiv 收藏夹。"
                    },
                    actionLabel = null,
                    onAction = {}
                )
                else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxSize()) {
                    itemsIndexed(activeList, key = { _, n -> "${novelTab}_${n.id}" }) { index, novel ->
                        SegmentedListItem(
                            onClick = { loadNovel(novel.id) },
                            selected = selectedNovelId == novel.id,
                            leadingContent = { Icon(painterResource(Res.drawable.mobile_text), contentDescription = null) },
                            content = { Text(novel.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = {
                                Text(
                                    buildString {
                                        append("${novel.authorName} • ${novel.textLength}字 • 收藏 ${novel.totalBookmarks}")
                                        novel.seriesTitle?.takeIf { it.isNotBlank() }?.let { append(" • 系列《$it》") }
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = listItemColors,
                            shapes = segmentedListItemShapes(index, activeList.size)
                        )
                    }
                }
            }
        }
    }

    val readerPane: @Composable (Modifier) -> Unit = { paneModifier ->
        Box(
            modifier = paneModifier
                .background(detailPaneTopBarColors.containerColor)
                .padding(horizontal = if (isCompact) 12.dp else 24.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            when {
                isReading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    LoadingIndicator(modifier = Modifier.semantics { contentDescription = "正在加载正文" })
                }
                readingContent == null -> ExpressiveEmptyCard(
                    title = "大屏小说阅读器",
                    subtitle = "在左侧选择小说，支持收藏、Marker 进度云端同步、系列跳章与本地 TXT 导入。",
                    actionLabel = null,
                    onAction = {}
                )
                else -> {
                    val content = readingContent!!
                    val hasMarker = savedMarkers.containsKey(content.id)

                    Column(
                        modifier = Modifier
                            .widthIn(max = 780.dp)
                            .fillMaxSize()
                    ) {
                        // 悬浮胶囊阅读工具栏
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.surfaceBright,
                            tonalElevation = 2.dp,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (isCompact) {
                                        FilledTonalIconButton(
                                            onClick = { readingContent = null; selectedNovelId = null },
                                            shapes = IconButtonDefaults.shapes()
                                        ) {
                                            Icon(painterResource(Res.drawable.arrow_back), contentDescription = "返回列表")
                                        }
                                    }
                                    FilledTonalButton(
                                        onClick = { onUpdateSettings(settings.copy(novelFontSize = (settings.novelFontSize - 2).coerceAtLeast(14))) },
                                        shape = CircleShape,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                    ) { Text("A-") }
                                    Text("${settings.novelFontSize}sp", style = typography.labelLargeEmphasized, color = colorScheme.primary)
                                    FilledTonalButton(
                                        onClick = { onUpdateSettings(settings.copy(novelFontSize = (settings.novelFontSize + 2).coerceAtMost(30))) },
                                        shape = CircleShape,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                    ) { Text("A+") }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    // 章节与进度跳转按钮
                                    FilledTonalButton(
                                        onClick = { showChapterJumpDialog = true },
                                        shape = CircleShape,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text("章节/跳转", style = typography.labelMedium)
                                    }

                                    // Marker 云端同步书签按钮
                                    FilledTonalButton(
                                        onClick = {
                                            scope.launch {
                                                val ok = PtiloNovelMarkerSync.addMarker(settings, content.id, page = 1)
                                                savedMarkers[content.id] = 1
                                                onShowMessage(if (ok) "已成功同步阅读标记 (Novel Marker) 至 Pixiv" else "已记录本地阅读标记")
                                            }
                                        },
                                        shape = CircleShape,
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = if (hasMarker) colorScheme.tertiaryContainer else colorScheme.surfaceContainerHighest,
                                            contentColor = if (hasMarker) colorScheme.onTertiaryContainer else colorScheme.onSurface
                                        ),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text(if (hasMarker) "已标记" else "同步标记", style = typography.labelMedium)
                                    }

                                    // 收藏切换
                                    ToggleButton(
                                        checked = content.isBookmarked,
                                        onCheckedChange = {
                                            scope.launch {
                                                val res = if (content.isBookmarked) pixivUseCases.removeNovelBookmark(content.id)
                                                else pixivUseCases.addNovelBookmark(content.id)
                                                if (res.ok) {
                                                    readingContent = content.copy(isBookmarked = !content.isBookmarked)
                                                    bookmarksLoaded = false
                                                    onShowMessage(if (!content.isBookmarked) "已收藏小说" else "已取消小说收藏")
                                                } else {
                                                    onShowMessage(res.error?.message ?: "操作失败")
                                                }
                                            }
                                        },
                                        colors = ToggleButtonDefaults.colors(
                                            containerColor = colorScheme.secondaryContainer,
                                            contentColor = colorScheme.onSecondaryContainer,
                                            checkedContainerColor = colorScheme.tertiaryContainer,
                                            checkedContentColor = colorScheme.onTertiaryContainer
                                        ),
                                        shapes = ToggleButtonShapes(shapes.medium, shapes.small, CircleShape),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text(if (content.isBookmarked) "已收藏" else "收藏", style = typography.labelMedium)
                                    }

                                    if (!isCompact) {
                                        FilledTonalButton(
                                            onClick = {
                                                scope.launch {
                                                    val res = pixivUseCases.exportNovel(content.id, "txt")
                                                    onShowMessage(if (res.ok) "已导出 TXT: ${res.data?.path}" else (res.error?.message ?: "导出失败"))
                                                }
                                            },
                                            shape = CircleShape
                                        ) {
                                            Icon(painterResource(Res.drawable.download), contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("TXT")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                scope.launch {
                                                    val res = pixivUseCases.exportNovel(content.id, "md")
                                                    onShowMessage(if (res.ok) "已导出 MD: ${res.data?.path}" else (res.error?.message ?: "导出失败"))
                                                }
                                            },
                                            shape = CircleShape
                                        ) { Text("MD") }
                                    }
                                }
                            }
                        }

                        // 纸感 Expressive 正文卡片
                        Surface(
                            shape = shapes.extraLargeIncreased,
                            color = colorScheme.surfaceBright,
                            modifier = Modifier.weight(1f).fillMaxWidth().padding(bottom = bottomPadding)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(scrollState)
                                    .padding(horizontal = if (isCompact) 20.dp else 32.dp, vertical = 24.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Text(content.title, style = typography.headlineMediumEmphasized, color = colorScheme.onSurface)
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(shape = CircleShape, color = colorScheme.surfaceContainerHigh) {
                                        Text(
                                            "作者：${content.authorName} · ID #${content.id}",
                                            style = typography.labelMedium,
                                            color = colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                        )
                                    }
                                    if (content.seriesId != null) {
                                        FilledTonalButton(
                                            onClick = {
                                                seriesDialogTarget = content.seriesId!! to (content.seriesTitle ?: "小说系列")
                                            },
                                            shape = CircleShape,
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                        ) {
                                            Text("系列：${content.seriesTitle ?: "#${content.seriesId}"} >", style = typography.labelMedium)
                                        }
                                    }
                                }
                                HorizontalDivider()
                                Text(
                                    text = content.text,
                                    fontSize = settings.novelFontSize.sp,
                                    lineHeight = (settings.novelFontSize * settings.novelLineSpacing).sp,
                                    color = colorScheme.onSurface
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    if (content.prevNovelId != null) {
                                        FilledTonalButton(onClick = { loadNovel(content.prevNovelId!!) }, shape = CircleShape) {
                                            Text("← 上一章")
                                        }
                                    } else Spacer(Modifier.width(1.dp))

                                    if (content.nextNovelId != null) {
                                        Button(onClick = { loadNovel(content.nextNovelId!!) }, shape = CircleShape) {
                                            Text("下一章 →")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (isCompact) {
        Box(modifier = Modifier.fillMaxSize().background(topBarColors.containerColor)) {
            if (showReaderOnCompact) {
                readerPane(Modifier.fillMaxSize())
            } else {
                listPane(Modifier.fillMaxSize())
            }
        }
    } else {
        Row(modifier = Modifier.fillMaxSize().background(topBarColors.containerColor)) {
            listPane(Modifier.width(if (isTablet) 270.dp else 360.dp).fillMaxHeight())
            readerPane(Modifier.weight(1f).fillMaxHeight())
        }
    }

    seriesDialogTarget?.let { (sid, title) ->
        PtiloNovelSeriesDialog(
            seriesId = sid,
            initialTitle = title,
            pixivUseCases = pixivUseCases,
            onOpenNovel = { loadNovel(it) },
            onDismiss = { seriesDialogTarget = null }
        )
    }

    // 章节与进度跳转弹窗
    if (showChapterJumpDialog && readingContent != null) {
        Dialog(onDismissRequest = { showChapterJumpDialog = false }) {
            Surface(
                shape = shapes.extraLargeIncreased,
                color = colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                modifier = Modifier.width(420.dp).wrapContentHeight().padding(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("章节与进度跳转", style = typography.titleLargeEmphasized)
                        IconButton(onClick = { showChapterJumpDialog = false }) {
                            Icon(painterResource(Res.drawable.clear), contentDescription = "关闭")
                        }
                    }

                    // 进度跳转滑块
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val currentPercent = if (scrollState.maxValue > 0) {
                            (scrollState.value.toFloat() / scrollState.maxValue * 100).toInt()
                        } else 0
                        Text("当前进度：$currentPercent%", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                        var sliderPercent by remember { mutableFloatStateOf(currentPercent.toFloat()) }
                        Slider(
                            value = sliderPercent,
                            onValueChange = { sliderPercent = it },
                            valueRange = 0f..100f,
                            onValueChangeFinished = {
                                val target = (scrollState.maxValue * (sliderPercent / 100f)).toInt()
                                scope.launch { scrollState.scrollTo(target) }
                            }
                        )
                    }

                    // 系列章节跳转列表
                    val seriesNovels = seriesDetailForJump?.novels.orEmpty()
                    if (seriesNovels.isNotEmpty()) {
                        HorizontalDivider()
                        Text("系列所有章节 (${seriesNovels.size})", style = typography.titleSmallEmphasized)
                        LazyColumn(
                            modifier = Modifier.heightIn(max = 240.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            itemsIndexed(seriesNovels) { idx, nov ->
                                val isCurrent = nov.id == readingContent?.id
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isCurrent) colorScheme.primaryContainer else Color.Transparent,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            showChapterJumpDialog = false
                                            loadNovel(nov.id)
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${idx + 1}. ${nov.title}",
                                            style = typography.bodyMedium,
                                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = "${nov.textLength}字",
                                            style = typography.labelSmall,
                                            color = colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Button(onClick = { showChapterJumpDialog = false }, shape = CircleShape) {
                            Text("确定")
                        }
                    }
                }
            }
        }
    }
}
