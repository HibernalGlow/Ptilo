package org.nsh07.pomodoro.ui.comic

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import ceui.pixiv.ui.comic.reader.ComicPagePrefetcher
import ceui.pixiv.ui.comic.reader.ComicReaderSettings
import ceui.pixiv.ui.comic.reader.ComicReaderV3ViewModel
import ceui.pixiv.ui.comic.reader.ComicStatsRepository
import ceui.pixiv.ui.comic.reader.ComicStatsTracker
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.nsh07.pomodoro.ui.PageOriginalImageStatus
import org.nsh07.pomodoro.ui.PtiloAiCompareControlPill
import org.nsh07.pomodoro.ui.PtiloAiCompareMode
import org.nsh07.pomodoro.ui.PtiloAiComparePageCanvas
import org.nsh07.pomodoro.ui.PtiloAiEnhanceDialog
import org.nsh07.pomodoro.ui.PtiloAiEnhanceResultStore
import org.nsh07.pomodoro.ui.PtiloArtworkImageManager
import org.nsh07.pomodoro.ui.PtiloBookmarkStore
import org.nsh07.pomodoro.ui.PtiloDesktopImageCache
import org.nsh07.pomodoro.ui.PtiloKeepStore
import org.nsh07.pomodoro.ui.PtiloMuteDialog
import org.nsh07.pomodoro.ui.PtiloReverseSearchDialog
import org.nsh07.pomodoro.ui.PtiloUgoiraCanvas
import org.nsh07.pomodoro.ui.PtiloUgoiraDecodedFrame
import org.nsh07.pomodoro.ui.PtiloUgoiraExportDialog
import org.nsh07.pomodoro.ui.PtiloUgoiraPlaybackBar
import org.nsh07.pomodoro.ui.PtiloUgoiraPlayer
import org.nsh07.pomodoro.ui.PtiloViewerPageContent
import org.nsh07.pomodoro.ui.rememberPtiloUgoiraPlaybackHandle
import org.nsh07.pomodoro.ui.PtiloWatchLaterStore
import org.nsh07.pomodoro.ui.contextmenu.PtiloMenuSceneContext
import org.nsh07.pomodoro.ui.contextmenu.PtiloSceneContextMenuHost
import org.nsh07.pomodoro.ui.contextmenu.rememberPtiloContextMenuState
import org.nsh07.pomodoro.ui.ViewerArtworkInfoDialog
import org.nsh07.pomodoro.ui.ViewerPageThumbsDialog
import org.nsh07.pomodoro.ui.danmaku.DanmakuAction
import org.nsh07.pomodoro.ui.danmaku.PtiloDanmakuConfigDialog
import org.nsh07.pomodoro.ui.danmaku.PtiloDanmakuOverlay
import org.nsh07.pomodoro.ui.danmaku.rememberPtiloDanmakuController
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.DanmakuSourceType
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.reader.ComicReaderPreferences

private enum class ComicSheetPanel(val title: String) {
    SETTINGS("阅读设置与外观"),
    BOOKMARKS("页内书签"),
    SERIES("系列目录"),
    MORE("更多操作")
}


/**
 * 移植自 `upstream/pixiv-shaft` 的全屏漫画/长图阅读器 V3（Material 3 Expressive，与小说阅读器 V3 同源交互范式）：
 * - 非对称悬浮岛：左上角紧凑返回+标题胶囊、宽屏右侧悬浮工具岛+变形主 FAB、底部精简书签进度胶囊（窄屏配 FloatingToolbar+FAB）；
 * - 直接复用上游同步的 [ComicReaderSettings] 枚举、[ComicPagePrefetcher] 与 [ComicStatsTracker]；
 * - 与原生默认查看器共用图片管线与工具弹窗，支持一键热切换并保留当前页码，进度与书签自动云端同步。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloComicReaderV3Overlay(
    illust: IllustSummaryDto,
    pageUrls: List<String>,
    initialPage: Int,
    accountId: Long?,
    settings: PtiloSettings,
    isPhone: Boolean,
    pixivUseCases: PixivUseCases? = null,
    onClose: () -> Unit,
    onDownload: () -> Unit,
    onBookmark: (() -> Unit)? = null,
    onOpenArtist: (() -> Unit)? = null,
    onOpenSeriesIllust: ((IllustSummaryDto) -> Unit)? = null,
    onPageChange: ((Int) -> Unit)? = null,
    onUpdateSettings: ((PtiloSettings) -> Unit)? = null,
    onSwitchToNativeViewer: ((Int) -> Unit)? = null,
    onShowMessage: (String) -> Unit = {}
) {
    val isUgoira = remember(illust.id, illust.type, illust.tags) {
        illust.isUgoira || illust.type.equals("ugoira", ignoreCase = true) || illust.tags.any {
            it.contains("うごイラ") || it.equals("ugoira", ignoreCase = true) || it.contains("动图") || it.contains("動图")
        }
    }
    var showAiEnhanceDialog by remember { mutableStateOf(false) }
    var showUgoiraExportDialog by remember { mutableStateOf(false) }
    var exportFrames by remember { mutableStateOf<List<PtiloUgoiraDecodedFrame>>(emptyList()) }

    val motion = motionScheme
    val store = remember { ComicReaderStore() }
    val importedRevision by importedComicReaderRevision.collectAsState()
    var prefs by remember(importedRevision) { mutableStateOf(store.preferences()) }
    var bookmarks by remember(illust.id, accountId, importedRevision) {
        mutableStateOf(store.bookmarks(accountId, illust.id))
    }

    fun updatePrefs(next: ComicReaderPreferences) {
        val normalized = next.normalized()
        prefs = normalized
        store.savePreferences(normalized, notifyAccount = accountId)
    }

    LaunchedEffect(prefs.preloadAhead, prefs.loadOriginal) {
        ComicReaderSettings.preloadAhead = prefs.preloadAhead
        ComicReaderSettings.loadOriginal = prefs.loadOriginal
    }

    val readingMode = remember(prefs.readingMode) {
        runCatching { ComicReaderSettings.ReadingMode.valueOf(prefs.readingMode) }
            .getOrDefault(ComicReaderSettings.ReadingMode.Paged)
    }
    val pageDirection = remember(prefs.pageDirection) {
        runCatching { ComicReaderSettings.PageDirection.valueOf(prefs.pageDirection) }
            .getOrDefault(ComicReaderSettings.PageDirection.LTR)
    }
    val fitMode = remember(prefs.fitMode) {
        runCatching { ComicReaderSettings.FitMode.valueOf(prefs.fitMode) }
            .getOrDefault(ComicReaderSettings.FitMode.FitWidth)
    }
    val flipAnim = remember(prefs.flipAnim) {
        runCatching { ComicReaderSettings.FlipAnim.valueOf(prefs.flipAnim) }
            .getOrDefault(ComicReaderSettings.FlipAnim.Slide)
    }
    val capabilities = rememberComicReaderPlatformCapabilities()

    key(illust.id) {
        val scope = rememberCoroutineScope()
        val ugoiraHandle = rememberPtiloUgoiraPlaybackHandle(
            illust = illust,
            settings = settings,
            enabled = isUgoira
        )
        val sequenceFlow = remember(illust.id) {
            PtiloArtworkImageManager.getOrCreateSequenceFlow(illust, pageUrls)
        }
        val sequence by sequenceFlow.collectAsState()
        val pageCount = sequence.pageCount.coerceAtLeast(1)

        val resolvedStartPage = remember(illust.id, accountId) {
            val saved = store.progress(accountId, illust.id)?.pageIndex ?: 0
            val candidate = if (initialPage > 0) initialPage else saved
            candidate.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
        }

        var currentPage by remember(illust.id) { mutableIntStateOf(resolvedStartPage) }
        val pagerState = rememberPagerState(initialPage = resolvedStartPage) { pageCount }
        val webtoonListState = rememberLazyListState(initialFirstVisibleItemIndex = resolvedStartPage)

        var showChrome by remember(illust.id) { mutableStateOf(true) }
        var chromeAutoHidePending by remember(illust.id) { mutableStateOf(true) }
        var activePanel by remember(illust.id) { mutableStateOf<ComicSheetPanel?>(null) }
        var showThumbsDialog by remember { mutableStateOf(false) }
        var showInfoDialog by remember { mutableStateOf(false) }
        var showMuteDialog by remember { mutableStateOf(false) }
        var showReverseSearchDialog by remember { mutableStateOf(false) }
        var showDanmakuConfig by remember { mutableStateOf(false) }

        var targetScale by remember(illust.id, currentPage) { mutableFloatStateOf(1f) }
        var offsetX by remember(illust.id, currentPage) { mutableFloatStateOf(0f) }
        var offsetY by remember(illust.id, currentPage) { mutableFloatStateOf(0f) }
        val aiEnhancedMap by PtiloAiEnhanceResultStore.results.collectAsState()
        val activeAiEnhanced = aiEnhancedMap[illust.id to currentPage]
        var aiCompareMode by remember(illust.id, currentPage, activeAiEnhanced?.createdAtMs) {
            mutableStateOf(PtiloAiCompareMode.SPLIT)
        }
        var aiSplitPosition by remember(illust.id, currentPage, activeAiEnhanced?.createdAtMs) {
            mutableFloatStateOf(0.5f)
        }
        var viewportSize by remember { mutableStateOf(IntSize.Zero) }
        val focusRequester = remember { FocusRequester() }

        val animatedScale by animateFloatAsState(
            targetValue = targetScale,
            animationSpec = motion.fastSpatialSpec(),
            label = "comicV3Scale"
        )

        val bookmarkOverrides by PtiloBookmarkStore.overrides.collectAsState()
        val isBookmarked = bookmarkOverrides[illust.id] ?: illust.isBookmarked
        val keptIds by PtiloKeepStore.keptIds.collectAsState()
        val isKept = illust.id in keptIds
        val watchLaterItems by PtiloWatchLaterStore.items.collectAsState()
        val isWatchLater = remember(watchLaterItems, illust.id) { watchLaterItems.any { it.id == illust.id } }
        val readerMenuState = rememberPtiloContextMenuState(PtiloMenuSceneContext.MENU_KEY_IMAGE_READER)
        val clipboard = LocalClipboardManager.current
        val uriHandler = LocalUriHandler.current

        val upstreamPrefetcher = remember(illust.id) { ComicPagePrefetcher(scope) }
        val upstreamStatsTracker = remember(illust.id, accountId) {
            ComicStatsTracker(
                illustId = illust.id,
                repo = ComicStatsRepository { id, page, total, _, _, _ ->
                    store.saveProgress(accountId, id, page, total, notify = true)
                }
            )
        }

        DisposableEffect(illust.id) {
            upstreamStatsTracker.start()
            onDispose {
                upstreamStatsTracker.flush(currentPage, pageCount)
                PtiloArtworkImageManager.detachViewer(illust.id)
            }
        }

        LaunchedEffect(illust.id) {
            pixivUseCases?.let { PtiloArtworkImageManager.ensureDetailLoaded(illust.id, it, scope) }
            runCatching { focusRequester.requestFocus() }
        }

        LaunchedEffect(illust.id, chromeAutoHidePending, showChrome) {
            if (chromeAutoHidePending && showChrome) {
                delay(3_000L)
                if (chromeAutoHidePending) {
                    chromeAutoHidePending = false
                    showChrome = false
                }
            }
        }

        fun cancelAutoHide() { chromeAutoHidePending = false }

        LaunchedEffect(readingMode, pageCount) {
            val safe = currentPage.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
            if (readingMode == ComicReaderSettings.ReadingMode.Paged) {
                if (pagerState.currentPage != safe) pagerState.scrollToPage(safe)
            } else {
                if (webtoonListState.firstVisibleItemIndex != safe) webtoonListState.scrollToItem(safe)
            }
        }

        LaunchedEffect(pagerState, readingMode) {
            if (readingMode != ComicReaderSettings.ReadingMode.Paged) return@LaunchedEffect
            snapshotFlow { pagerState.currentPage }.distinctUntilChanged().collect { page ->
                if (page != currentPage) {
                    currentPage = page
                    upstreamStatsTracker.recordFlip()
                }
            }
        }

        LaunchedEffect(webtoonListState, readingMode) {
            if (readingMode != ComicReaderSettings.ReadingMode.Webtoon) return@LaunchedEffect
            snapshotFlow { webtoonListState.firstVisibleItemIndex }.distinctUntilChanged().collect { page ->
                val clamped = page.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
                if (clamped != currentPage) {
                    currentPage = clamped
                    upstreamStatsTracker.recordFlip()
                }
            }
        }

        LaunchedEffect(illust.id, isUgoira, currentPage, pageCount, prefs.preloadAhead, prefs.loadOriginal, settings) {
            onPageChange?.invoke(currentPage)
            if (isUgoira) return@LaunchedEffect
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                store.saveProgress(accountId, illust.id, currentPage, pageCount, notify = true)
            }
            PtiloArtworkImageManager.updateViewerFocus(illust.id, currentPage, settings)
            val comicPages = sequence.pages.mapIndexed { idx, res ->
                ComicReaderV3ViewModel.ComicPage(
                    index = idx,
                    previewUrl = res.thumbnailUrl,
                    originalUrl = res.originalUrl?.takeIf(String::isNotBlank) ?: res.thumbnailUrl
                )
            }
            upstreamPrefetcher.prefetchAround(comicPages, currentPage) { _, url ->
                if (url.isNotBlank()) {
                    PtiloDesktopImageCache.prefetch(listOf(url), settings, maxCount = 1)
                }
            }
        }

        fun jumpToPage(target: Int, animated: Boolean = false) {
            val clamped = target.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
            currentPage = clamped
            targetScale = 1f
            offsetX = 0f
            offsetY = 0f
            scope.launch {
                if (readingMode == ComicReaderSettings.ReadingMode.Paged) {
                    if (animated) pagerState.animateScrollToPage(clamped) else pagerState.scrollToPage(clamped)
                } else {
                    if (animated) webtoonListState.animateScrollToItem(clamped) else webtoonListState.scrollToItem(clamped)
                }
            }
        }

        fun stepPage(forward: Boolean) {
            val next = if (forward) currentPage + 1 else currentPage - 1
            if (next in 0 until pageCount) jumpToPage(next, animated = true)
        }

        fun handleTapAt(tap: Offset, isLandscape: Boolean) {
            if (readingMode == ComicReaderSettings.ReadingMode.Webtoon) {
                cancelAutoHide(); showChrome = !showChrome; return
            }
            if (showChrome) {
                cancelAutoHide(); showChrome = false; return
            }
            if (!prefs.landscapeTapFlip && isLandscape) {
                cancelAutoHide(); showChrome = true; return
            }
            val vw = viewportSize.width.toFloat().coerceAtLeast(1f)
            val ratio = tap.x / vw
            val zone = when {
                ratio < 0.30f -> -1
                ratio > 0.70f -> 1
                else -> 0
            }
            if (zone == 0) {
                cancelAutoHide(); showChrome = true
            } else {
                val rtlFlip = pageDirection == ComicReaderSettings.PageDirection.RTL
                val reversed = prefs.tapZoneReversed xor rtlFlip
                stepPage(forward = if (reversed) zone < 0 else zone > 0)
            }
        }

        ComicReaderWindowEffect(
            preferences = prefs,
            chromeVisible = showChrome,
            imageWidth = illust.width,
            imageHeight = illust.height
        )

        val canvasBg = if (prefs.backgroundDark) Color(0xFF0B0D0A) else Color(0xFFF6F6F4)

        val danmakuSettings = settings.artworkDetail.danmaku
        val viewerDanmakuController = rememberPtiloDanmakuController(
            artworkKey = "comicv3:${illust.id}",
            danmakuSettings = danmakuSettings,
        ) { action ->
            when (action) {
                is DanmakuAction.OpenComment -> onShowMessage("评论详情请在作品页查看")
                is DanmakuAction.SearchTag -> onShowMessage("标签 #${action.tag}")
                is DanmakuAction.OpenArtwork -> onShowMessage("${action.illust.title} (#${action.illust.id})")
            }
        }
        LaunchedEffect(illust.id, danmakuSettings.enabled, danmakuSettings.showInViewer) {
            if (danmakuSettings.enabled && danmakuSettings.showInViewer) {
                viewerDanmakuController.updateTags(illust.tagDetails, illust.tags)
                pixivUseCases?.let { uc ->
                    if (danmakuSettings.isSourceEnabled(DanmakuSourceType.COMMENTS)) {
                        val res = uc.getIllustComments(illust.id)
                        if (res.ok) viewerDanmakuController.updateComments(res.data.orEmpty())
                    }
                }
            }
        }

        val modeLabel = when {
            readingMode == ComicReaderSettings.ReadingMode.Webtoon -> "条漫"
            pageDirection == ComicReaderSettings.PageDirection.RTL -> "右开分页"
            else -> "左开分页"
        }
        val hasSeries = (illust.seriesId ?: 0L) > 0L
        val currentPageBookmarked = bookmarks.any { it.pageIndex == currentPage }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(canvasBg)
                .onSizeChanged { viewportSize = it }
                .focusRequester(focusRequester)
                .focusable()
                .onPreviewKeyEvent { keyEvent ->
                    if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val isRtl = pageDirection == ComicReaderSettings.PageDirection.RTL
                    when (keyEvent.key) {
                        Key.Escape -> {
                            if (activePanel != null) activePanel = null else onClose()
                            true
                        }
                        Key.DirectionLeft -> {
                            if (ugoiraHandle != null) ugoiraHandle.stepBackward() else stepPage(forward = isRtl)
                            true
                        }
                        Key.DirectionRight -> {
                            if (ugoiraHandle != null) ugoiraHandle.stepForward() else stepPage(forward = !isRtl)
                            true
                        }
                        Key.PageUp, Key.DirectionUp -> { stepPage(forward = false); true }
                        Key.PageDown, Key.DirectionDown -> { stepPage(forward = true); true }
                        Key.Spacebar -> {
                            if (ugoiraHandle != null) ugoiraHandle.togglePlay() else stepPage(forward = true)
                            true
                        }
                        Key.F -> { cancelAutoHide(); showChrome = !showChrome; true }
                        Key.B -> { activePanel = ComicSheetPanel.BOOKMARKS; true }
                        Key.S -> { activePanel = ComicSheetPanel.SETTINGS; true }
                        Key.T -> { showThumbsDialog = true; true }
                        Key.V -> { onSwitchToNativeViewer?.invoke(currentPage); true }
                        Key.VolumeDown -> if (prefs.volumeKeyFlip) { stepPage(forward = true); true } else false
                        Key.VolumeUp -> if (prefs.volumeKeyFlip) { stepPage(forward = false); true } else false
                        else -> false
                    }
                }
        ) {
            val isWide = maxWidth >= 720.dp
            val isLandscape = maxWidth > maxHeight
            // 宽屏/横屏分页模式下若使用 FillWidth 会把竖图按窗口宽度放大并裁掉上下半身，自动降级为完整自适应 Fit
            val contentScale = when (fitMode) {
                ComicReaderSettings.FitMode.FitWidth -> if (isWide || isLandscape) ContentScale.Fit else ContentScale.FillWidth
                ComicReaderSettings.FitMode.FitScreen -> ContentScale.Fit
                ComicReaderSettings.FitMode.FitOriginal -> ContentScale.Inside
            }

            // 全屏主阅读画布
            if (readingMode == ComicReaderSettings.ReadingMode.Paged) {
                val wheelPageStepper = remember(illust.id) { ComicWheelPageStepper() }
                HorizontalPager(
                    state = pagerState,
                    reverseLayout = pageDirection == ComicReaderSettings.PageDirection.RTL,
                    userScrollEnabled = targetScale <= 1.01f && !(activeAiEnhanced != null && aiCompareMode == PtiloAiCompareMode.SPLIT),
                    beyondViewportPageCount = prefs.preloadAhead.coerceIn(1, 3),
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(illust.id, pageCount) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    if (event.type == PointerEventType.Scroll) {
                                        val delta = event.changes.firstOrNull()?.scrollDelta ?: Offset.Zero
                                        if (event.keyboardModifiers.isShiftPressed || targetScale <= 1.01f) {
                                            val nowMs = System.nanoTime() / 1_000_000L
                                            val step = wheelPageStepper.onScroll(delta.y, nowMs)
                                            if (step > 0) stepPage(forward = true)
                                            else if (step < 0) stepPage(forward = false)
                                        } else if (delta.y != 0f) {
                                            val factor = (1f - delta.y * 0.14f).coerceIn(0.7f, 1.35f)
                                            targetScale = (targetScale * factor).coerceIn(1f, 5f)
                                            if (targetScale <= 1.01f) { offsetX = 0f; offsetY = 0f }
                                        }
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            }
                        }
                ) { page ->
                    val isCurrent = page == pagerState.currentPage
                    val pageOffset by remember(pagerState, page) {
                        derivedStateOf { (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { applyComicFlipAnimation(flipAnim, -pageOffset, size.width) }
                            .then(
                                if (isCurrent) {
                                    Modifier
                                        .pointerInput(illust.id, page) {
                                            detectComicTransformGestures(
                                                canPan = { targetScale > 1.01f },
                                                onTransform = { pan, zoom ->
                                                    val next = (targetScale * zoom).coerceIn(1f, 5f)
                                                    targetScale = next
                                                    if (next > 1.01f) { offsetX += pan.x; offsetY += pan.y }
                                                    else { offsetX = 0f; offsetY = 0f }
                                                }
                                            )
                                        }
                                        .pointerInput(illust.id, page, isLandscape, prefs.tapZoneReversed, prefs.landscapeTapFlip, pageDirection) {
                                            detectTapGestures(
                                                onTap = { tap -> handleTapAt(tap, isLandscape) },
                                                onDoubleTap = { tap ->
                                                    if (targetScale > 1.15f) {
                                                        targetScale = 1f; offsetX = 0f; offsetY = 0f
                                                    } else {
                                                        targetScale = prefs.doubleTapZoomLevel
                                                        offsetX = (viewportSize.width / 2f - tap.x) * 0.85f
                                                        offsetY = (viewportSize.height / 2f - tap.y) * 0.85f
                                                    }
                                                },
                                                onLongPress = { tap ->
                                                    cancelAutoHide()
                                                    readerMenuState.show(tap)
                                                }
                                            )
                                        }
                                } else Modifier
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        val pageTransformModifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                if (isCurrent) {
                                    scaleX = animatedScale
                                    scaleY = animatedScale
                                    translationX = offsetX
                                    translationY = offsetY
                                }
                            }
                        val pageAiResult = aiEnhancedMap[illust.id to page]
                        if (isUgoira && ugoiraHandle != null && page == 0) {
                            PtiloUgoiraCanvas(
                                handle = ugoiraHandle,
                                previewUrl = illust.previewUrl,
                                settings = settings,
                                modifier = pageTransformModifier
                            )
                        } else if (pageAiResult != null) {
                            PtiloAiComparePageCanvas(
                                page = pageAiResult,
                                mode = aiCompareMode,
                                splitPosition = aiSplitPosition,
                                onSplitPositionChange = { aiSplitPosition = it },
                                contentScale = contentScale,
                                modifier = pageTransformModifier
                            )
                        } else {
                            PtiloViewerPageContent(
                                illust = illust,
                                pageIndex = page,
                                pageResource = sequence.pages.getOrNull(page),
                                settings = settings,
                                isCurrent = isCurrent,
                                preferOriginal = prefs.loadOriginal,
                                contentScale = contentScale,
                                onRetry = { PtiloArtworkImageManager.retryOriginal(illust.id, page, settings) },
                                modifier = pageTransformModifier
                            )
                        }
                    }
                }
            } else {
                val fallbackAspect = remember(illust.width, illust.height) {
                    if (illust.width > 0 && illust.height > 0) {
                        (illust.width.toFloat() / illust.height.toFloat()).coerceIn(0.35f, 2.2f)
                    } else 0.72f
                }
                LazyColumn(
                    state = webtoonListState,
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(illust.id, readingMode) {
                            detectTapGestures(
                                onTap = { cancelAutoHide(); showChrome = !showChrome },
                                onLongPress = { tap -> cancelAutoHide(); readerMenuState.show(tap) }
                            )
                        }
                ) {
                    items(count = pageCount, key = { idx -> "${illust.id}_webtoon_$idx" }) { page ->
                        Box(
                            modifier = Modifier
                                .then(if (isWide) Modifier.widthIn(max = 920.dp) else Modifier)
                                .fillMaxWidth()
                                .aspectRatio(fallbackAspect),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isUgoira && ugoiraHandle != null && page == 0) {
                                PtiloUgoiraCanvas(
                                    handle = ugoiraHandle,
                                    previewUrl = illust.previewUrl,
                                    settings = settings,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                PtiloViewerPageContent(
                                    illust = illust,
                                    pageIndex = page,
                                    pageResource = sequence.pages.getOrNull(page),
                                    settings = settings,
                                    isCurrent = page == currentPage,
                                    preferOriginal = prefs.loadOriginal,
                                    contentScale = ContentScale.FillWidth,
                                    onRetry = { PtiloArtworkImageManager.retryOriginal(illust.id, page, settings) },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }
            }

            PtiloDanmakuOverlay(
                controller = viewerDanmakuController,
                settings = settings,
                isViewerScene = true,
                modifier = Modifier.fillMaxSize(),
            )
            if (activeAiEnhanced != null) {
                AnimatedVisibility(
                    visible = showChrome,
                    enter = fadeIn(motion.fastEffectsSpec()),
                    exit = fadeOut(motion.fastEffectsSpec()),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 64.dp, start = 12.dp, end = 12.dp)
                ) {
                    PtiloAiCompareControlPill(
                        page = activeAiEnhanced,
                        mode = aiCompareMode,
                        onSelectMode = { aiCompareMode = it },
                        onExitCompare = { PtiloAiEnhanceResultStore.clear(illust.id, currentPage) }
                    )
                }
            }

            if (prefs.warmFilterStrength > 0.005f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFFFF9800).copy(alpha = (prefs.warmFilterStrength * 0.45f).coerceIn(0f, 0.35f)))
                )
            }

            // 操作栏收起时的右上角页码浮标
            if (prefs.showPageNumber && pageCount > 1 && !showChrome) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.56f),
                    contentColor = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(top = 12.dp, end = 14.dp)
                ) {
                    Text(
                        text = "${currentPage + 1} / $pageCount",
                        style = typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // 左上角紧凑返回与标题浮岛（对齐小说阅读器 V3）
            AnimatedVisibility(
                visible = showChrome,
                enter = fadeIn(motion.fastEffectsSpec()) + slideInVertically(motion.defaultSpatialSpec()) { -it / 2 } + scaleIn(motion.defaultSpatialSpec(), initialScale = 0.94f),
                exit = fadeOut(motion.fastEffectsSpec()) + slideOutVertically(motion.defaultSpatialSpec()) { -it / 2 } + scaleOut(motion.defaultSpatialSpec(), targetScale = 0.94f),
                modifier = Modifier.align(Alignment.TopStart)
            ) {
                // 严禁在外层 BoxWithConstraints 中读取 ugoiraHandle.currentFrameIndex（会触发 60fps 全树重组卡死），
                // 实时帧进度已由底部独立作用域的 PtiloUgoiraPlaybackBar 呈现。
                val headerSubtitle = if (isUgoira) "动图 · $modeLabel" else "$modeLabel · ${currentPage + 1}/$pageCount"
                ComicFloatingHeaderPill(
                    title = illust.title,
                    subtitle = headerSubtitle,
                    isPhone = isPhone,
                    onInteract = ::cancelAutoHide,
                    onClose = onClose,
                    onSwitchToNativeViewer = onSwitchToNativeViewer?.let { fn -> { fn(currentPage) } }
                )
            }

            // 宽屏：右侧悬浮 Expressive 纵向工具岛 + 独立变形主 FAB
            if (isWide) {
                AnimatedVisibility(
                    visible = showChrome && activePanel == null,
                    enter = fadeIn(motion.fastEffectsSpec()) + slideInHorizontally(motion.defaultSpatialSpec()) { it },
                    exit = fadeOut(motion.fastEffectsSpec()) + slideOutHorizontally(motion.defaultSpatialSpec()) { it },
                    modifier = Modifier.align(Alignment.CenterEnd)
                ) {
                    ComicFloatingSideRail(
                        illust = illust,
                        settings = settings,
                        isBookmarked = isBookmarked,
                        bookmarkCount = bookmarks.size,
                        currentPageBookmarked = currentPageBookmarked,
                        hasSeries = hasSeries,
                        backgroundDark = prefs.backgroundDark,
                        onInteract = ::cancelAutoHide,
                        onToggleBookmark = { onBookmark?.invoke() },
                        onOpenArtist = onOpenArtist,
                        onDownload = onDownload,
                        onOpenThumbs = { showThumbsDialog = true },
                        onOpenBookmarks = { activePanel = ComicSheetPanel.BOOKMARKS },
                        onOpenSeries = { activePanel = ComicSheetPanel.SERIES },
                        onToggleTheme = { updatePrefs(prefs.copy(backgroundDark = !prefs.backgroundDark)) },
                        onOpenMore = { activePanel = ComicSheetPanel.MORE },
                        onOpenSettings = { activePanel = ComicSheetPanel.SETTINGS }
                    )
                }
            }

            // 底部精简悬浮进度胶囊（窄屏附带 M3E FloatingToolbar + 分离变形主 FAB）
            AnimatedVisibility(
                visible = showChrome,
                enter = fadeIn(motion.fastEffectsSpec()) + slideInVertically(motion.defaultSpatialSpec()) { it },
                exit = fadeOut(motion.fastEffectsSpec()) + slideOutVertically(motion.defaultSpatialSpec()) { it },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .safeDrawingPadding()
                    .padding(bottom = if (isWide) 14.dp else 4.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isUgoira && ugoiraHandle != null) {
                        PtiloUgoiraPlaybackBar(
                            handle = ugoiraHandle,
                            onUserInteract = ::cancelAutoHide
                        )
                    } else {
                        ComicFloatingScrubberCapsule(
                            currentPage = currentPage,
                            pageCount = pageCount,
                            bookmarks = bookmarks,
                            onInteract = ::cancelAutoHide,
                            onJumpPage = { jumpToPage(it, animated = false) }
                        )
                    }
                    if (!isWide) {
                        ComicCompactFloatingToolbar(
                            illust = illust,
                            settings = settings,
                            isBookmarked = isBookmarked,
                            currentPageBookmarked = currentPageBookmarked,
                            hasSeries = hasSeries,
                            backgroundDark = prefs.backgroundDark,
                            onInteract = ::cancelAutoHide,
                            onOpenThumbs = { showThumbsDialog = true },
                            onOpenBookmarks = { activePanel = ComicSheetPanel.BOOKMARKS },
                            onOpenSeries = { activePanel = ComicSheetPanel.SERIES },
                            onToggleBookmark = { onBookmark?.invoke() },
                            onOpenArtist = onOpenArtist,
                            onToggleTheme = { updatePrefs(prefs.copy(backgroundDark = !prefs.backgroundDark)) },
                            onOpenMore = { activePanel = ComicSheetPanel.MORE },
                            onOpenSettings = { activePanel = ComicSheetPanel.SETTINGS }
                        )
                    }
                }
            }

            // 自适应 Expressive 侧卡 / 底抽屉（宽屏实时预览，不遮挡画布）
            val panel = activePanel
            if (panel != null) {
                val closePanel = { activePanel = null }
                val sheetTitle = if (panel == ComicSheetPanel.SERIES && !illust.seriesTitle.isNullOrBlank()) {
                    illust.seriesTitle!!
                } else panel.title
                ComicExpressiveSheet(title = sheetTitle, isWide = isWide, close = closePanel) {
                    when (panel) {
                        ComicSheetPanel.SETTINGS -> ComicReaderV3SettingsContent(
                            preferences = prefs,
                            capabilities = capabilities,
                            onUpdate = ::updatePrefs
                        )
                        ComicSheetPanel.BOOKMARKS -> ComicReaderV3BookmarksContent(
                            bookmarks = bookmarks,
                            currentPage = currentPage,
                            totalPages = pageCount,
                            settings = settings,
                            onAddBookmark = { note ->
                                val previewUrl = sequence.pages.getOrNull(currentPage)?.thumbnailUrl
                                    ?.ifBlank { illust.previewUrl }
                                    ?: illust.previewUrl
                                bookmarks = store.addBookmark(
                                    accountId = accountId,
                                    illustId = illust.id,
                                    pageIndex = currentPage,
                                    totalPages = pageCount,
                                    previewUrl = previewUrl,
                                    note = note,
                                    notify = true
                                )
                                onShowMessage("已添加第 ${currentPage + 1} 页书签（将同步至云端）")
                            },
                            onJumpBookmark = { entry -> jumpToPage(entry.pageIndex, animated = false); closePanel() },
                            onDeleteBookmark = { entry -> bookmarks = store.removeBookmark(accountId, illust.id, entry.id, notify = true) }
                        )
                        ComicSheetPanel.SERIES -> ComicReaderV3SeriesContent(
                            seriesId = illust.seriesId ?: 0L,
                            currentIllustId = illust.id,
                            pixivUseCases = pixivUseCases,
                            onSelectIllust = { target ->
                                closePanel()
                                onOpenSeriesIllust?.invoke(target) ?: onShowMessage("已选择《${target.title}》")
                            }
                        )
                        ComicSheetPanel.MORE -> ComicReaderV3MoreContent(
                            illust = illust,
                            isWatchLater = isWatchLater,
                            danmakuEnabled = danmakuSettings.enabled && danmakuSettings.showInViewer,
                            onSwitchToNativeViewer = onSwitchToNativeViewer?.let { fn -> { closePanel(); fn(currentPage) } },
                            onDownload = { closePanel(); onDownload() },
                            onToggleWatchLater = {
                                PtiloWatchLaterStore.toggle(illust)
                                onShowMessage(if (isWatchLater) "已移出稍后再看" else "已加入稍后再看")
                            },
                            onToggleDanmaku = {
                                val next = danmakuSettings.copy(enabled = !danmakuSettings.enabled)
                                onUpdateSettings?.invoke(settings.copy(artworkDetail = settings.artworkDetail.copy(danmaku = next)))
                            },
                            onOpenDanmakuConfig = { closePanel(); showDanmakuConfig = true },
                            onOpenAiEnhance = { closePanel(); showAiEnhanceDialog = true },
                            onOpenReverseSearch = { closePanel(); showReverseSearchDialog = true },
                            onOpenInfo = { closePanel(); showInfoDialog = true },
                            onOpenMute = { closePanel(); showMuteDialog = true }
                        )
                    }
                }
            }

            val pixivUrl = "https://www.pixiv.net/artworks/${illust.id}"
            PtiloSceneContextMenuHost(
                state = readerMenuState,
                context = PtiloMenuSceneContext.ImageReader(
                    illust = illust,
                    pageIndex = currentPage,
                    pageCount = pageCount,
                    isV3Reader = true,
                    bookmarked = isBookmarked,
                    isKept = isKept,
                    isWatchLater = isWatchLater,
                    showChrome = showChrome,
                    onToggleChrome = { cancelAutoHide(); showChrome = !showChrome },
                    onToggleBookmark = { onBookmark?.invoke() ?: PtiloBookmarkStore.toggle(illust) },
                    onToggleKeep = {
                        val kept = PtiloKeepStore.toggle(illust)
                        onShowMessage(if (kept) "已加入本地留存" else "已移出本地留存")
                    },
                    onToggleWatchLater = {
                        PtiloWatchLaterStore.toggle(illust)
                        onShowMessage(if (isWatchLater) "已移出稍后再看" else "已加入稍后再看")
                    },
                    onDownload = onDownload,
                    onJumpFirstPage = if (pageCount > 1) { { jumpToPage(0, animated = true) } } else null,
                    onOpenThumbs = if (pageCount > 1) { { showThumbsDialog = true } } else null,
                    onOpenBookmarks = { activePanel = ComicSheetPanel.BOOKMARKS },
                    onOpenSettings = { activePanel = ComicSheetPanel.SETTINGS },
                    onOpenAiEnhance = { showAiEnhanceDialog = true },
                    onOpenReverseSearch = { showReverseSearchDialog = true },
                    onOpenInfo = { showInfoDialog = true },
                    onOpenArtist = onOpenArtist,
                    onSwitchReaderMode = onSwitchToNativeViewer?.let { fn -> { fn(currentPage) } },
                    onCopyLink = {
                        clipboard.setText(AnnotatedString(pixivUrl))
                        onShowMessage("已复制作品链接")
                    },
                    onOpenInBrowser = { runCatching { uriHandler.openUri(pixivUrl) } },
                    onOpenMute = { showMuteDialog = true },
                    onCloseReader = onClose
                )
            )
        }

        if (showThumbsDialog) {
            ViewerPageThumbsDialog(
                urls = sequence.pages.map { it.thumbnailUrl },
                currentIndex = currentPage,
                settings = settings,
                onSelectPage = { idx -> jumpToPage(idx, animated = false); showThumbsDialog = false },
                onDismiss = { showThumbsDialog = false }
            )
        }
        if (showInfoDialog) {
            ViewerArtworkInfoDialog(
                illust = illust,
                pageIndex = currentPage,
                pageCount = pageCount,
                onOpenArtist = onOpenArtist,
                onShowMessage = onShowMessage,
                onDismiss = { showInfoDialog = false }
            )
        }
        if (showMuteDialog) {
            PtiloMuteDialog(illust = illust, settings = settings, onDismiss = { showMuteDialog = false })
        }
        if (showReverseSearchDialog) {
            PtiloReverseSearchDialog(illust = illust, settings = settings, onDismiss = { showReverseSearchDialog = false })
        }
        if (showAiEnhanceDialog) {
            val pageRes = sequence.pages.getOrNull(currentPage)
            val readyOriginal = (pageRes?.originalStatus as? PageOriginalImageStatus.Success)?.bitmap
            val activeUrl = pageRes?.originalUrl ?: pageRes?.thumbnailUrl ?: illust.previewUrl
            val currentPreviewBitmap = readyOriginal ?: PtiloDesktopImageCache.peek(activeUrl) ?: PtiloDesktopImageCache.peek(illust.previewUrl)
            PtiloAiEnhanceDialog(
                illust = illust,
                settings = settings,
                previewBitmap = currentPreviewBitmap,
                pageIndex = currentPage,
                sourceImageUrl = activeUrl,
                onOpenCompareViewer = { showAiEnhanceDialog = false },
                onDismiss = { showAiEnhanceDialog = false }
            )
        }
        if (showDanmakuConfig) {
            PtiloDanmakuConfigDialog(
                danmaku = settings.artworkDetail.danmaku,
                onUpdate = { next ->
                    onUpdateSettings?.invoke(settings.copy(artworkDetail = settings.artworkDetail.copy(danmaku = next)))
                },
                onDismiss = { showDanmakuConfig = false }
            )
        }
    }
}
