package org.nsh07.pomodoro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.theme.CustomColors.detailPaneTopBarColors
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.CustomColors.topBarColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.NovelReadDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.mobile_text
import tomato.shared.generated.resources.query_stats
import tomato.shared.generated.resources.refresh

/**
 * 桌面端/移动端自适应小说工作区（Material 3 Expressive 规范）：
 * - 宽屏：双栏目录 + 大屏纸感阅读器
 * - 窄屏 (`isCompact`)：单栏列表，点选小说后进入全屏阅读器并提供返回按钮（侧栏不常驻）
 * - 支持「小说搜索 / 我的小说收藏」切换、阅读器一键收藏、以及「小说系列目录」弹窗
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
    var novelTab by remember { mutableIntStateOf(0) } // 0 = 搜索, 1 = 我的小说收藏
    var query by remember { mutableStateOf("") }
    var searchNovels by remember { mutableStateOf<List<NovelSummaryDto>>(emptyList()) }
    var bookmarkNovels by remember { mutableStateOf<List<NovelSummaryDto>>(emptyList()) }
    var bookmarksLoaded by remember { mutableStateOf(false) }
    var selectedNovelId by remember { mutableStateOf<Long?>(null) }
    var readingContent by remember { mutableStateOf<NovelReadDto?>(null) }
    var isSearching by remember { mutableStateOf(false) }
    var isReading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var seriesDialogTarget by remember { mutableStateOf<Pair<Long, String>?>(null) }

    fun loadNovel(id: Long) {
        selectedNovelId = id
        isReading = true
        scope.launch {
            val res = pixivUseCases.readNovel(id)
            if (res.ok) {
                readingContent = res.data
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

    val activeList = if (novelTab == 0) searchNovels else bookmarkNovels
    val showReaderOnCompact = isCompact && (readingContent != null || isReading)

    val listPane: @Composable (Modifier) -> Unit = { paneModifier ->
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
                SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1f)) {
                    listOf("搜索小说", "我的收藏").forEachIndexed { idx, label ->
                        SegmentedButton(
                            selected = novelTab == idx,
                            onClick = {
                                novelTab = idx
                                errorMsg = null
                                if (idx == 1) loadBookmarkNovels()
                            },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = 2),
                            label = { Text(label, maxLines = 1) }
                        )
                    }
                }
                if (novelTab == 1) {
                    Spacer(Modifier.width(8.dp))
                    FilledTonalIconButton(onClick = { loadBookmarkNovels(force = true) }, shapes = IconButtonDefaults.shapes()) {
                        Icon(painterResource(Res.drawable.refresh), contentDescription = "刷新小说收藏")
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
                        "输入作品名、角色名或标签关键词即可开始搜索与沉浸阅读。"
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
                                        append("${novel.authorName} • ${novel.textLength}字 • ♥${novel.totalBookmarks}")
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
                    subtitle = "在左侧选择任意一篇小说，支持收藏、查看系列目录、自定义字号与导出 TXT / Markdown。",
                    actionLabel = null,
                    onAction = {}
                )
                else -> {
                    val content = readingContent!!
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
                                        Text(if (content.isBookmarked) "已收藏 ♥" else "收藏 ♡", style = typography.labelMedium)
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
                                            Icon(painterResource(Res.drawable.arrow_down), contentDescription = null, modifier = Modifier.size(16.dp))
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
                                    .verticalScroll(rememberScrollState())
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
}
