package org.nsh07.pomodoro.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSeriesDetailDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.arrow_forward_big
import tomato.shared.generated.resources.bookmark
import tomato.shared.generated.resources.bookmark_border
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.dark_mode
import tomato.shared.generated.resources.language
import tomato.shared.generated.resources.light_mode
import tomato.shared.generated.resources.menu
import tomato.shared.generated.resources.pause
import tomato.shared.generated.resources.play
import tomato.shared.generated.resources.settings

/**
 * 漫画阅读模式
 */
enum class MangaDisplayMode(val label: String) {
    TWO_PAGE("双页跨页"),
    SINGLE_PAGE("单页翻页"),
    WEBTOON_VERTICAL("连续条漫")
}

/**
 * 漫画翻页方向
 */
enum class MangaReadingDirection(val label: String) {
    RIGHT_TO_LEFT("日漫从右往左 (RTL)"),
    LEFT_TO_RIGHT("普通从左往右 (LTR)")
}

/**
 * 漫画背景阅读色调
 */
enum class MangaTheme(val label: String, val background: Color, val surface: Color, val textColor: Color) {
    DARK("深色护眼", Color(0xFF141416), Color(0xFF222226), Color(0xFFE4E4E6)),
    OLED_BLACK("极致纯黑", Color(0xFF000000), Color(0xFF161616), Color(0xFFE0E0E0)),
    SEPIA("羊皮纸暖", Color(0xFFF6EEDB), Color(0xFFEDE0C7), Color(0xFF322718)),
    LIGHT("素雅亮白", Color(0xFFF9F9FA), Color(0xFFEAEBED), Color(0xFF1C1B1F))
}

/**
 * 专业级 Manga/漫画多模式阅读器（Material 3 Expressive 规范）：
 * - 双页展开（Two-Page Spread，支持日漫 RTL 跨页与封面单页偏移）
 * - 单页翻页（Single-Page，支持自由平移缩放、手势与快捷键）
 * - 连续条漫（Webtoon Vertical Scroll，平滑瀑布流与自动滚动）
 * - 章节/系列导航抽屉（上下话快速跳转、全话列表、缩略图跳页）
 * - 进度书签记录、夜间模式与主题色切换、全键盘快捷操作
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
fun PtiloMangaReader(
    illust: IllustSummaryDto,
    initialPageUrls: List<String> = emptyList(),
    initialPageIndex: Int = 0,
    settings: PtiloSettings,
    pixivUseCases: PixivUseCases,
    onClose: () -> Unit,
    onOpenChapter: (IllustSummaryDto) -> Unit = {},
    onShowMessage: (String) -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }

    var pageUrls by remember(illust.id, initialPageUrls) {
        mutableStateOf(initialPageUrls.ifEmpty { listOf(illust.previewUrl) })
    }
    var currentPageIndex by remember(illust.id, initialPageIndex) {
        mutableIntStateOf(initialPageIndex.coerceIn(0, (pageUrls.size - 1).coerceAtLeast(0)))
    }

    var displayMode by remember { mutableStateOf(MangaDisplayMode.TWO_PAGE) }
    var readingDirection by remember { mutableStateOf(MangaReadingDirection.RIGHT_TO_LEFT) }
    var mangaTheme by remember { mutableStateOf(MangaTheme.DARK) }
    var offsetCoverPage by remember { mutableStateOf(true) } // 封面单独右页显示
    var controlsVisible by remember { mutableStateOf(true) }
    var showChapterDrawer by remember { mutableStateOf(false) }
    var showSettingsMenu by remember { mutableStateOf(false) }
    var showMangaTranslateDialog by remember { mutableStateOf(false) }
    var isAutoScrolling by remember { mutableStateOf(false) }
    var autoScrollSpeed by remember { mutableFloatStateOf(2f) }

    var bookmarkedPage by remember(illust.id) { mutableStateOf<Int?>(null) }
    var seriesDetail by remember(illust.id) { mutableStateOf<IllustSeriesDetailDto?>(null) }

    // 动态拉取完整多页地址
    LaunchedEffect(illust.id) {
        if (illust.pageCount > 1 && pageUrls.size <= 1) {
            val detailRes = pixivUseCases.getIllustrationDetail(illust.id)
            if (detailRes.ok && !detailRes.data?.pageUrls.isNullOrEmpty()) {
                pageUrls = detailRes.data!!.pageUrls
            }
        }
        // 拉取系列信息
        if (illust.seriesId != null) {
            val seriesRes = pixivUseCases.getIllustSeries(illust.seriesId!!)
            if (seriesRes.ok) {
                seriesDetail = seriesRes.data
            }
        }
        focusRequester.requestFocus()
    }

    // 预加载相邻页码
    LaunchedEffect(currentPageIndex, pageUrls) {
        val targets = listOfNotNull(
            pageUrls.getOrNull(currentPageIndex + 1),
            pageUrls.getOrNull(currentPageIndex + 2),
            pageUrls.getOrNull(currentPageIndex - 1)
        )
        if (targets.isNotEmpty()) {
            PtiloDesktopImageCache.prefetch(targets, settings, maxCount = 3)
        }
    }

    // 自动连续滚动 (Webtoon)
    val webtoonListState = rememberLazyListState()
    LaunchedEffect(isAutoScrolling, autoScrollSpeed) {
        if (isAutoScrolling && displayMode == MangaDisplayMode.WEBTOON_VERTICAL) {
            while (isActive && isAutoScrolling) {
                delay(30)
                webtoonListState.scrollBy(autoScrollSpeed * 2.5f)
            }
        }
    }

    fun stepForward() {
        val step = if (displayMode == MangaDisplayMode.TWO_PAGE) {
            if (offsetCoverPage && currentPageIndex == 0) 1 else 2
        } else 1
        currentPageIndex = (currentPageIndex + step).coerceAtMost(pageUrls.size - 1)
    }

    fun stepBackward() {
        val step = if (displayMode == MangaDisplayMode.TWO_PAGE) {
            if (offsetCoverPage && currentPageIndex <= 1) 1 else 2
        } else 1
        currentPageIndex = (currentPageIndex - step).coerceAtLeast(0)
    }

    // 键盘导航快捷键
    fun handleKeyEvent(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown) return false
        return when (event.key) {
            Key.Escape -> {
                onClose()
                true
            }
            Key.DirectionLeft -> {
                if (readingDirection == MangaReadingDirection.RIGHT_TO_LEFT) stepForward() else stepBackward()
                true
            }
            Key.DirectionRight -> {
                if (readingDirection == MangaReadingDirection.RIGHT_TO_LEFT) stepBackward() else stepForward()
                true
            }
            Key.Spacebar, Key.PageDown -> {
                stepForward()
                true
            }
            Key.PageUp -> {
                stepBackward()
                true
            }
            Key.F -> {
                controlsVisible = !controlsVisible
                true
            }
            else -> false
        }
    }

    val isDarkReaderTheme = mangaTheme == MangaTheme.DARK || mangaTheme == MangaTheme.OLED_BLACK
    TomatoTheme(
        darkTheme = isDarkReaderTheme,
        dynamicColor = false,
        blackTheme = mangaTheme == MangaTheme.OLED_BLACK
    ) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(mangaTheme.background)
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { handleKeyEvent(it) }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { controlsVisible = !controlsVisible }
                )
            }
    ) {
        val isCompactWidth = maxWidth < 640.dp
        // 主阅读区域
        when (displayMode) {
            MangaDisplayMode.TWO_PAGE -> {
                MangaTwoPageSpreadView(
                    pageUrls = pageUrls,
                    currentIndex = currentPageIndex,
                    direction = readingDirection,
                    offsetCover = offsetCoverPage,
                    settings = settings,
                    onLeftClick = {
                        if (readingDirection == MangaReadingDirection.RIGHT_TO_LEFT) stepForward() else stepBackward()
                    },
                    onRightClick = {
                        if (readingDirection == MangaReadingDirection.RIGHT_TO_LEFT) stepBackward() else stepForward()
                    }
                )
            }
            MangaDisplayMode.SINGLE_PAGE -> {
                MangaSinglePageView(
                    url = pageUrls.getOrElse(currentPageIndex) { "" },
                    settings = settings,
                    onLeftClick = {
                        if (readingDirection == MangaReadingDirection.RIGHT_TO_LEFT) stepForward() else stepBackward()
                    },
                    onRightClick = {
                        if (readingDirection == MangaReadingDirection.RIGHT_TO_LEFT) stepBackward() else stepForward()
                    }
                )
            }
            MangaDisplayMode.WEBTOON_VERTICAL -> {
                LazyColumn(
                    state = webtoonListState,
                    modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    itemsIndexed(pageUrls) { idx, url ->
                        PtiloAsyncImage(
                            url = url,
                            settings = settings,
                            contentDescription = "第 ${idx + 1} 页",
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier
                                .fillMaxWidth(0.72f)
                                .wrapContentHeight()
                        )
                    }
                }
            }
        }

        // 顶部浮动控制胶囊工具条（宽屏单行胶囊 / 窄屏双行响应布局，避免按钮挤压导致布局循环）
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Surface(
                shape = if (isCompactWidth) RoundedCornerShape(24.dp) else CircleShape,
                color = mangaTheme.surface.copy(alpha = 0.94f),
                contentColor = mangaTheme.textColor,
                tonalElevation = 4.dp,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(top = 12.dp, start = 12.dp, end = 12.dp)
                    .fillMaxWidth()
                    .widthIn(max = 920.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalIconButton(
                            onClick = onClose,
                            shapes = IconButtonDefaults.shapes(),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(painterResource(Res.drawable.arrow_back), contentDescription = "返回")
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = illust.title,
                                style = typography.titleSmallEmphasized,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = mangaTheme.textColor
                            )
                            Text(
                                text = "${illust.authorName} · ${pageUrls.size}P",
                                style = typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = mangaTheme.textColor.copy(alpha = 0.72f)
                            )
                        }

                        Surface(
                            shape = CircleShape,
                            color = colorScheme.primaryContainer,
                            contentColor = colorScheme.onPrimaryContainer
                        ) {
                            Text(
                                text = if (isCompactWidth) "${currentPageIndex + 1}/${pageUrls.size}" else "第 ${currentPageIndex + 1} / ${pageUrls.size} 页",
                                style = typography.labelMedium,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }

                        if (!isCompactWidth) {
                            PtiloConnectedTabGroup(
                                items = MangaDisplayMode.values().toList(),
                                selectedItem = displayMode,
                                label = { it.label.take(2) },
                                onSelect = { displayMode = it },
                                compact = true
                            )
                        }

                        // 书签记录
                        FilledTonalIconButton(
                            onClick = {
                                bookmarkedPage = currentPageIndex
                                onShowMessage("已添加书签：第 ${currentPageIndex + 1} 页")
                            },
                            shapes = IconButtonDefaults.shapes(),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                painterResource(if (bookmarkedPage == currentPageIndex) Res.drawable.bookmark else Res.drawable.bookmark_border),
                                contentDescription = if (bookmarkedPage == currentPageIndex) "已加书签" else "添加书签",
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        if (!isCompactWidth) {
                            FilledTonalIconButton(
                                onClick = { showMangaTranslateDialog = true },
                                shapes = IconButtonDefaults.shapes(),
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(
                                    painterResource(Res.drawable.language),
                                    contentDescription = "AI 漫画翻译",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        // 目录抽屉
                        FilledTonalIconButton(
                            onClick = { showChapterDrawer = !showChapterDrawer },
                            shapes = IconButtonDefaults.shapes(),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(painterResource(Res.drawable.menu), contentDescription = "目录与选页")
                        }

                        // 设置菜单
                        Box {
                            FilledTonalIconButton(
                                onClick = { showSettingsMenu = true },
                                shapes = IconButtonDefaults.shapes(),
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(painterResource(Res.drawable.settings), contentDescription = "阅读设置")
                            }

                            DropdownMenu(
                                expanded = showSettingsMenu,
                                onDismissRequest = { showSettingsMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("翻页：${readingDirection.label}") },
                                    onClick = {
                                        readingDirection = if (readingDirection == MangaReadingDirection.RIGHT_TO_LEFT) {
                                            MangaReadingDirection.LEFT_TO_RIGHT
                                        } else {
                                            MangaReadingDirection.RIGHT_TO_LEFT
                                        }
                                    }
                                )
                                if (displayMode == MangaDisplayMode.TWO_PAGE) {
                                    DropdownMenuItem(
                                        text = { Text(if (offsetCoverPage) "封面：单页独立开启" else "封面：双页平铺") },
                                        onClick = { offsetCoverPage = !offsetCoverPage }
                                    )
                                }
                                HorizontalDivider()
                                MangaTheme.values().forEach { t ->
                                    DropdownMenuItem(
                                        text = { Text(t.label) },
                                        leadingIcon = {
                                            if (mangaTheme == t) Text("✓", color = colorScheme.primary)
                                        },
                                        onClick = {
                                            mangaTheme = t
                                            showSettingsMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    if (isCompactWidth) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PtiloConnectedTabGroup(
                                items = MangaDisplayMode.values().toList(),
                                selectedItem = displayMode,
                                label = { it.label.take(2) },
                                onSelect = { displayMode = it },
                                fillWidth = true,
                                compact = true,
                                modifier = Modifier.weight(1f)
                            )
                            FilledTonalButton(
                                onClick = { showMangaTranslateDialog = true },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Icon(
                                    painterResource(Res.drawable.language),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("翻译", style = typography.labelMedium, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
        }

        // 底部悬浮翻页条与进度滑块
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Surface(
                shape = CircleShape,
                color = mangaTheme.surface.copy(alpha = 0.94f),
                contentColor = mangaTheme.textColor,
                tonalElevation = 4.dp,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp, start = 12.dp, end = 12.dp)
                    .fillMaxWidth()
                    .widthIn(max = 840.dp)
                    .height(58.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // 上一页
                    FilledTonalButton(
                        onClick = { stepBackward() },
                        enabled = currentPageIndex > 0,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = if (isCompactWidth) 10.dp else 12.dp, vertical = 6.dp)
                    ) {
                        if (readingDirection == MangaReadingDirection.RIGHT_TO_LEFT) {
                            Text("后退", maxLines = 1, softWrap = false)
                            Spacer(Modifier.width(4.dp))
                            Icon(painterResource(Res.drawable.arrow_back), contentDescription = null, modifier = Modifier.size(16.dp))
                        } else {
                            Icon(painterResource(Res.drawable.arrow_back), contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("上一页", maxLines = 1, softWrap = false)
                        }
                    }

                    // 进度拖拽滑块
                    Slider(
                        value = currentPageIndex.toFloat(),
                        onValueChange = { currentPageIndex = it.toInt().coerceIn(0, pageUrls.size - 1) },
                        valueRange = 0f..(pageUrls.size - 1).coerceAtLeast(0).toFloat(),
                        steps = (pageUrls.size - 2).coerceAtLeast(0),
                        modifier = Modifier.weight(1f)
                    )

                    // 下一页
                    Button(
                        onClick = { stepForward() },
                        enabled = currentPageIndex < pageUrls.size - 1,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = if (isCompactWidth) 10.dp else 12.dp, vertical = 6.dp)
                    ) {
                        if (readingDirection == MangaReadingDirection.RIGHT_TO_LEFT) {
                            Icon(painterResource(Res.drawable.arrow_forward_big), contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("前进", maxLines = 1, softWrap = false)
                        } else {
                            Text("下一页", maxLines = 1, softWrap = false)
                            Spacer(Modifier.width(4.dp))
                            Icon(painterResource(Res.drawable.arrow_forward_big), contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }

                    // Webtoon 自动滚动开关
                    if (displayMode == MangaDisplayMode.WEBTOON_VERTICAL) {
                        FilledTonalIconButton(
                            onClick = { isAutoScrolling = !isAutoScrolling },
                            shapes = IconButtonDefaults.shapes(),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                painterResource(if (isAutoScrolling) Res.drawable.pause else Res.drawable.play),
                                contentDescription = "自动滚动"
                            )
                        }
                    }
                }
            }
        }

        // 目录与选页侧边抽屉
        if (showChapterDrawer) {
            MangaNavigationDrawer(
                illust = illust,
                pageUrls = pageUrls,
                currentPage = currentPageIndex,
                seriesDetail = seriesDetail,
                mangaTheme = mangaTheme,
                onSelectPage = { page ->
                    currentPageIndex = page
                    showChapterDrawer = false
                },
                onSelectChapter = { chapter ->
                    showChapterDrawer = false
                    onOpenChapter(chapter)
                },
                onClose = { showChapterDrawer = false }
            )
        }

        // AI 漫画翻译弹窗
        if (showMangaTranslateDialog) {
            val currentUrl = pageUrls.getOrNull(currentPageIndex) ?: illust.previewUrl
            PtiloMangaTranslateDialog(
                imageUrl = currentUrl,
                settings = settings,
                onDismiss = { showMangaTranslateDialog = false }
            )
        }
    }
    }
}

/**
 * 双页展开阅读视图（支持日漫从右往左跨页排版）
 */
@Composable
private fun MangaTwoPageSpreadView(
    pageUrls: List<String>,
    currentIndex: Int,
    direction: MangaReadingDirection,
    offsetCover: Boolean,
    settings: PtiloSettings,
    onLeftClick: () -> Unit,
    onRightClick: () -> Unit
) {
    val isRtl = direction == MangaReadingDirection.RIGHT_TO_LEFT
    val isCoverAlone = offsetCover && currentIndex == 0

    // 计算左右两侧的页面索引
    val (leftPageIdx, rightPageIdx) = remember(currentIndex, isRtl, isCoverAlone) {
        if (isCoverAlone) {
            if (isRtl) null to 0 else 0 to null
        } else {
            val base = if (offsetCover) ((currentIndex - 1) / 2) * 2 + 1 else (currentIndex / 2) * 2
            if (isRtl) {
                // 日漫 RTL：右侧为较小页码，左侧为较大页码
                (base + 1).takeIf { it < pageUrls.size } to base.takeIf { it < pageUrls.size }
            } else {
                // 普通 LTR：左侧为较小页码，右侧为较大页码
                base.takeIf { it < pageUrls.size } to (base + 1).takeIf { it < pageUrls.size }
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 68.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 左半屏（点击响应翻页）
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clickable { onLeftClick() },
            contentAlignment = Alignment.CenterEnd
        ) {
            if (leftPageIdx != null && leftPageIdx in pageUrls.indices) {
                PtiloAsyncImage(
                    url = pageUrls[leftPageIdx],
                    settings = settings,
                    contentDescription = "第 ${leftPageIdx + 1} 页",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxHeight().wrapContentWidth()
                )
            }
        }

        Spacer(Modifier.width(4.dp))

        // 右半屏（点击响应翻页）
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clickable { onRightClick() },
            contentAlignment = Alignment.CenterStart
        ) {
            if (rightPageIdx != null && rightPageIdx in pageUrls.indices) {
                PtiloAsyncImage(
                    url = pageUrls[rightPageIdx],
                    settings = settings,
                    contentDescription = "第 ${rightPageIdx + 1} 页",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxHeight().wrapContentWidth()
                )
            }
        }
    }
}

/**
 * 单页平移缩放阅读视图
 */
@Composable
private fun MangaSinglePageView(
    url: String,
    settings: PtiloSettings,
    onLeftClick: () -> Unit,
    onRightClick: () -> Unit
) {
    var scale by remember(url) { mutableFloatStateOf(1f) }
    var offsetX by remember(url) { mutableFloatStateOf(0f) }
    var offsetY by remember(url) { mutableFloatStateOf(0f) }

    val animatedScale by animateFloatAsState(
        targetValue = scale,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "singleMangaScale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp, vertical = 68.dp)
            .pointerInput(url) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val nextScale = (scale * zoom).coerceIn(0.7f, 4f)
                    scale = nextScale
                    if (nextScale > 1f) {
                        offsetX += pan.x
                        offsetY += pan.y
                    } else {
                        offsetX = 0f
                        offsetY = 0f
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        PtiloAsyncImage(
            url = url,
            settings = settings,
            contentDescription = "漫画正文",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = animatedScale
                    scaleY = animatedScale
                    translationX = offsetX
                    translationY = offsetY
                }
        )

        // 左右轻击隐形感应区
        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable { onLeftClick() }
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable { onRightClick() }
            )
        }
    }
}

/**
 * 漫画章节与页码导航抽屉
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MangaNavigationDrawer(
    illust: IllustSummaryDto,
    pageUrls: List<String>,
    currentPage: Int,
    seriesDetail: IllustSeriesDetailDto?,
    mangaTheme: MangaTheme,
    onSelectPage: (Int) -> Unit,
    onSelectChapter: (IllustSummaryDto) -> Unit,
    onClose: () -> Unit
) {
    var drawerTab by remember { mutableIntStateOf(0) } // 0 = 缩略选页, 1 = 系列话数

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.5f))
            .clickable { onClose() },
        contentAlignment = Alignment.CenterEnd
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth(0.92f)
                .fillMaxHeight()
                .clickable(enabled = false) {}, // 拦截遮罩点击
            color = mangaTheme.surface,
            contentColor = mangaTheme.textColor,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "漫画导航与选页",
                        style = typography.titleMediumEmphasized,
                        color = mangaTheme.textColor
                    )
                    IconButton(onClick = onClose) {
                        Icon(painterResource(Res.drawable.clear), contentDescription = "关闭抽屉")
                    }
                }

                PtiloConnectedTabGroup(
                    items = listOf(0, 1),
                    selectedItem = drawerTab,
                    label = { tab ->
                        if (tab == 0) "页面缩略 (${pageUrls.size})" else "系列话数 (${seriesDetail?.illusts?.size ?: 1})"
                    },
                    onSelect = { drawerTab = it },
                    fillWidth = true,
                    wrapWhenNarrow = true
                )

                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.3f))

                if (drawerTab == 0) {
                    // 页码缩略网格
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(pageUrls) { idx, _ ->
                            val isCurrent = idx == currentPage
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isCurrent) colorScheme.primary else mangaTheme.background,
                                contentColor = if (isCurrent) colorScheme.onPrimary else mangaTheme.textColor,
                                modifier = Modifier
                                    .aspectRatio(0.85f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onSelectPage(idx) }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "P${idx + 1}",
                                        style = typography.labelLarge,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // 系列话数列表
                    val chapters = seriesDetail?.illusts.orEmpty()
                    if (chapters.isEmpty()) {
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            Text(
                                text = if (illust.seriesId == null) "本作品非系列漫画" else "正在载入系列话数...",
                                style = typography.bodyMedium,
                                color = mangaTheme.textColor.copy(alpha = 0.7f)
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            itemsIndexed(chapters) { _, chapter ->
                                val isCurrentChapter = chapter.id == illust.id
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isCurrentChapter) colorScheme.primaryContainer else mangaTheme.background,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onSelectChapter(chapter) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = chapter.title,
                                                style = typography.bodyMedium,
                                                fontWeight = if (isCurrentChapter) FontWeight.Bold else FontWeight.Normal,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${chapter.pageCount}P · ID #${chapter.id}",
                                                style = typography.labelSmall,
                                                color = mangaTheme.textColor.copy(alpha = 0.6f)
                                            )
                                        }
                                        if (isCurrentChapter) {
                                            Text("正在阅读", style = typography.labelSmall, color = colorScheme.primary)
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
}
