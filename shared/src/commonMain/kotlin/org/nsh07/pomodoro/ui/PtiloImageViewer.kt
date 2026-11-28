package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.runtime.*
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
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.nsh07.pomodoro.ui.contextmenu.PtiloMenuSceneContext
import org.nsh07.pomodoro.ui.contextmenu.PtiloSceneContextMenuHost
import org.nsh07.pomodoro.ui.contextmenu.rememberPtiloContextMenuState
import org.nsh07.pomodoro.ui.danmaku.DanmakuAction
import org.nsh07.pomodoro.ui.danmaku.PtiloDanmakuConfigDialog
import org.nsh07.pomodoro.ui.danmaku.PtiloDanmakuOverlay
import org.nsh07.pomodoro.ui.danmaku.rememberPtiloDanmakuController
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.DanmakuSourceType
import org.ptilo.core.domain.PtiloSettings

/**
 * 全屏多页图片与 Ugoira 动图查看器（Material 3 Expressive + 对齐 Shaft 原版交互）：
 * - 画布 0 边距铺满可用空间，翻页控件与单行 Expressive 胶囊栏都独立位于画布下方，零遮挡作品；
 * - 单击画面空白背景直接关闭；单击图片本体切换沉浸全屏；双击平滑缩放 100% ↔ 220%；
 * - 原生鼠标滚轮缩放（Shift+滚轮切页）、双指捏合平移、键盘 Esc/方向键/+/-/0/R/H/F 快捷键；
 * - 完整移植 Shaft 能力：收藏同步、下载原图、旋转/水平镜像、多页缩略图网格快跳、作品信息/复制链接、AI 增强、以图搜图与快捷屏蔽。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloImageViewerOverlay(
    illust: IllustSummaryDto,
    pageUrls: List<String>,
    initialPage: Int = 0,
    settings: PtiloSettings,
    isPhone: Boolean = false,
    pixivUseCases: org.ptilo.core.application.PixivUseCases? = null,
    onClose: () -> Unit,
    onDownload: () -> Unit,
    onBookmark: (() -> Unit)? = null,
    onOpenArtist: (() -> Unit)? = null,
    onPageChange: ((Int) -> Unit)? = null,
    onUpdateSettings: ((PtiloSettings) -> Unit)? = null,
    onSwitchToComicReader: ((Int) -> Unit)? = null,
    onShowMessage: (String) -> Unit = {}
) {
    var showAiEnhanceDialog by remember { mutableStateOf(false) }
    var showUgoiraExportDialog by remember { mutableStateOf(false) }
    var exportFrames by remember { mutableStateOf<List<PtiloUgoiraDecodedFrame>>(emptyList()) }
    var showMuteDialog by remember { mutableStateOf(false) }
    var showReverseSearchDialog by remember { mutableStateOf(false) }
    var showThumbsDialog by remember { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf(false) }
    var showDanmakuConfig by remember { mutableStateOf(false) }

    val watchLaterItems by PtiloWatchLaterStore.items.collectAsState()
    val isWatchLater = remember(watchLaterItems, illust.id) {
        watchLaterItems.any { it.id == illust.id }
    }
    val bookmarkOverrides by PtiloBookmarkStore.overrides.collectAsState()
    val isBookmarked = bookmarkOverrides[illust.id] ?: illust.isBookmarked
    val keptIds by PtiloKeepStore.keptIds.collectAsState()
    val isKept = illust.id in keptIds
    val viewerMenuState = rememberPtiloContextMenuState(PtiloMenuSceneContext.MENU_KEY_IMAGE_READER)
    val clipboard = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current

    val isUgoira = remember(illust.id, illust.type, illust.tags) {
        illust.isUgoira || illust.type.equals("ugoira", ignoreCase = true) || illust.tags.any {
            it.contains("うごイラ") || it.equals("ugoira", ignoreCase = true) || it.contains("动图") || it.contains("動图")
        }
    }
    val ugoiraHandle = rememberPtiloUgoiraPlaybackHandle(
        illust = illust,
        settings = settings,
        enabled = isUgoira
    )

    key(illust.id) {
            val scope = rememberCoroutineScope()
            val sequenceFlow = remember(illust.id) {
                PtiloArtworkImageManager.getOrCreateSequenceFlow(illust, pageUrls)
            }
            val sequence by sequenceFlow.collectAsState()
            val pageCount = sequence.pageCount.coerceAtLeast(1)

            val pagerState = rememberPagerState(
                initialPage = initialPage.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
            ) { pageCount }
            val pageIndex = pagerState.currentPage

            var targetScale by remember(illust.id, pageIndex) { mutableFloatStateOf(1f) }
            var offsetX by remember(illust.id, pageIndex) { mutableFloatStateOf(0f) }
            var offsetY by remember(illust.id, pageIndex) { mutableFloatStateOf(0f) }
            var rotationDeg by remember(illust.id, pageIndex) { mutableFloatStateOf(0f) }
            var isMirrored by remember(illust.id, pageIndex) { mutableStateOf(false) }
            var showChrome by remember(illust.id) { mutableStateOf(true) }
            val aiEnhancedMap by PtiloAiEnhanceResultStore.results.collectAsState()
            val activeAiEnhanced = aiEnhancedMap[illust.id to pageIndex]
            var aiCompareMode by remember(illust.id, pageIndex, activeAiEnhanced?.createdAtMs) {
                mutableStateOf(PtiloAiCompareMode.SPLIT)
            }
            var aiSplitPosition by remember(illust.id, pageIndex, activeAiEnhanced?.createdAtMs) {
                mutableFloatStateOf(0.5f)
            }
            var viewportSize by remember { mutableStateOf(IntSize.Zero) }
            val focusRequester = remember { FocusRequester() }

            val animatedScale by animateFloatAsState(
                targetValue = targetScale,
                animationSpec = motionScheme.fastSpatialSpec(),
                label = "viewerScale"
            )
            val animatedRotation by animateFloatAsState(
                targetValue = rotationDeg,
                animationSpec = motionScheme.fastSpatialSpec(),
                label = "viewerRotation"
            )
            val animatedMirrorX by animateFloatAsState(
                targetValue = if (isMirrored) -1f else 1f,
                animationSpec = motionScheme.fastSpatialSpec(),
                label = "viewerMirror"
            )

            fun resetTransform() {
                targetScale = 1f
                offsetX = 0f
                offsetY = 0f
                rotationDeg = 0f
                isMirrored = false
            }

            fun isTapInsideArtwork(tap: Offset): Boolean {
                val vw = viewportSize.width.toFloat()
                val vh = viewportSize.height.toFloat()
                if (vw <= 0f || vh <= 0f) return true
                val isRotated90 = ((rotationDeg.toInt() % 180) + 180) % 180 == 90
                val rawW = if (illust.width > 0) illust.width.toFloat() else vw
                val rawH = if (illust.height > 0) illust.height.toFloat() else vh
                val aspect = if (isRotated90) rawH / rawW else rawW / rawH
                val viewAspect = vw / vh
                val fittedW = if (aspect > viewAspect) vw else vh * aspect
                val fittedH = if (aspect > viewAspect) vw / aspect else vh
                val halfW = (fittedW * animatedScale) / 2f
                val halfH = (fittedH * animatedScale) / 2f
                val cx = vw / 2f + offsetX
                val cy = vh / 2f + offsetY
                return tap.x in (cx - halfW)..(cx + halfW) && tap.y in (cy - halfH)..(cy + halfH)
            }

            LaunchedEffect(illust.id, initialPage, pageCount) {
                val target = initialPage.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
                if (pagerState.currentPage != target) {
                    pagerState.scrollToPage(target)
                }
            }
            LaunchedEffect(illust.id) {
                pixivUseCases?.let {
                    PtiloArtworkImageManager.ensureDetailLoaded(illust.id, it, scope)
                }
            }
            LaunchedEffect(illust.id, pageIndex, settings) {
                onPageChange?.invoke(pageIndex)
                PtiloArtworkImageManager.updateViewerFocus(illust.id, pageIndex, settings)
            }
            DisposableEffect(illust.id) {
                onDispose {
                    PtiloArtworkImageManager.detachViewer(illust.id)
                }
            }
            LaunchedEffect(illust.id) {
                runCatching { focusRequester.requestFocus() }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xF20B0D0A))
                    .focusRequester(focusRequester)
                    .focusable()
                    .onPreviewKeyEvent { keyEvent ->
                        if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (keyEvent.key) {
                            Key.Escape -> { onClose(); true }
                            Key.Spacebar -> {
                                if (ugoiraHandle != null) {
                                    ugoiraHandle.togglePlay()
                                    true
                                } else false
                            }
                            Key.DirectionLeft -> {
                                if (ugoiraHandle != null) {
                                    ugoiraHandle.stepBackward()
                                } else if (pageIndex > 0) {
                                    scope.launch { pagerState.animateScrollToPage(pageIndex - 1) }
                                }
                                true
                            }
                            Key.DirectionRight -> {
                                if (ugoiraHandle != null) {
                                    ugoiraHandle.stepForward()
                                } else if (pageIndex < pageCount - 1) {
                                    scope.launch { pagerState.animateScrollToPage(pageIndex + 1) }
                                }
                                true
                            }
                            Key.Equals, Key.NumPadAdd -> { targetScale = (targetScale + 0.25f).coerceAtMost(6f); true }
                            Key.Minus, Key.NumPadSubtract -> {
                                targetScale = (targetScale - 0.25f).coerceAtLeast(0.5f)
                                if (targetScale <= 1.01f) { offsetX = 0f; offsetY = 0f }
                                true
                            }
                            Key.Zero, Key.NumPad0 -> { resetTransform(); true }
                            Key.R -> { rotationDeg += 90f; true }
                            Key.H -> { isMirrored = !isMirrored; true }
                            Key.F -> { showChrome = !showChrome; true }
                            else -> false
                        }
                    }
            ) {
                val danmakuSettings = settings.artworkDetail.danmaku
                val viewerDanmakuController = rememberPtiloDanmakuController(
                    artworkKey = "viewer:${illust.id}",
                    danmakuSettings = danmakuSettings,
                    ptiloSettings = settings,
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
                            if (danmakuSettings.isSourceEnabled(DanmakuSourceType.RELATED_WORKS)) {
                                val res = uc.getRelatedIllustrations(illust.id, limit = 12)
                                if (res.ok) viewerDanmakuController.updateRelatedWorks(res.data?.items.orEmpty())
                            }
                            if (danmakuSettings.isSourceEnabled(DanmakuSourceType.ARTIST_WORKS) && illust.authorId > 0L) {
                                val res = uc.getUserIllustrations(illust.authorId, limit = 16)
                                if (res.ok) viewerDanmakuController.updateArtistWorks(res.data?.items.orEmpty(), excludeIllustId = illust.id)
                            }
                        }
                    }
                }

                // 主画布：支持触控左右滑动翻页（HorizontalPager），与双击缩放、平移手势平滑共存
                Box(modifier = Modifier.weight(1f).fillMaxWidth().statusBarsPadding()) {
                HorizontalPager(
                    state = pagerState,
                    userScrollEnabled = (targetScale <= 1.01f && rotationDeg % 360f == 0f && !(activeAiEnhanced != null && aiCompareMode == PtiloAiCompareMode.SPLIT)),
                    beyondViewportPageCount = 1,
                    pageSpacing = 16.dp,
                    modifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged { viewportSize = it }
                        .pointerInput(illust.id, pageIndex, pageCount) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    if (event.type == PointerEventType.Scroll) {
                                        val delta = event.changes.firstOrNull()?.scrollDelta ?: Offset.Zero
                                        if (event.keyboardModifiers.isShiftPressed && pageCount > 1) {
                                            if (delta.y > 0f && pageIndex < pageCount - 1) {
                                                scope.launch { pagerState.animateScrollToPage(pageIndex + 1) }
                                            } else if (delta.y < 0f && pageIndex > 0) {
                                                scope.launch { pagerState.animateScrollToPage(pageIndex - 1) }
                                            }
                                        } else if (delta.y != 0f) {
                                            val zoomFactor = (1f - delta.y * 0.14f).coerceIn(0.7f, 1.35f)
                                            val nextScale = (targetScale * zoomFactor).coerceIn(0.5f, 6f)
                                            targetScale = nextScale
                                            if (nextScale <= 1.01f) { offsetX = 0f; offsetY = 0f }
                                        }
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            }
                        }
                ) { page ->
                    val isCurrent = (page == pagerState.currentPage)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (isCurrent) {
                                    Modifier
                                        .pointerInput(illust.id, page) {
                                            detectViewerTransformGestures(
                                                canPan = { targetScale > 1.01f },
                                                onTransform = { pan, zoom ->
                                                    val nextScale = (targetScale * zoom).coerceIn(0.5f, 6f)
                                                    targetScale = nextScale
                                                    if (nextScale > 1.01f) {
                                                        offsetX += pan.x
                                                        offsetY += pan.y
                                                    } else {
                                                        offsetX = 0f
                                                        offsetY = 0f
                                                    }
                                                }
                                            )
                                        }
                                        .pointerInput(illust.id, page, viewportSize) {
                                            detectTapGestures(
                                                onTap = { tap ->
                                                    if (!isTapInsideArtwork(tap)) {
                                                        onClose()
                                                    } else {
                                                        showChrome = !showChrome
                                                    }
                                                },
                                                onDoubleTap = { tap ->
                                                    if (targetScale > 1.15f) {
                                                        targetScale = 1f
                                                        offsetX = 0f
                                                        offsetY = 0f
                                                    } else {
                                                        targetScale = 2.2f
                                                        val cx = viewportSize.width / 2f
                                                        val cy = viewportSize.height / 2f
                                                        offsetX = (cx - tap.x) * 0.9f
                                                        offsetY = (cy - tap.y) * 0.9f
                                                    }
                                                },
                                                onLongPress = { tap ->
                                                    viewerMenuState.show(tap)
                                                }
                                            )
                                        }
                                } else {
                                    Modifier
                                }
                            ),
                        contentAlignment = Alignment.Center
                        ) {
                            val pageTransformModifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    if (isCurrent) {
                                        scaleX = animatedScale * animatedMirrorX
                                        scaleY = animatedScale
                                        rotationZ = animatedRotation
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
                                    modifier = pageTransformModifier
                                )
                            } else {
                                PtiloViewerPageContent(
                                    illust = illust,
                                    pageIndex = page,
                                    pageResource = sequence.pages.getOrNull(page),
                                    settings = settings,
                                    isCurrent = isCurrent,
                                    onRetry = {
                                        PtiloArtworkImageManager.retryOriginal(illust.id, page, settings)
                                    },
                                    modifier = pageTransformModifier
                                )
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
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showChrome,
                        enter = fadeIn(motionScheme.fastEffectsSpec()),
                        exit = fadeOut(motionScheme.fastEffectsSpec()),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 12.dp, start = 12.dp, end = 12.dp)
                    ) {
                        PtiloAiCompareControlPill(
                            page = activeAiEnhanced,
                            mode = aiCompareMode,
                            onSelectMode = { aiCompareMode = it },
                            onExitCompare = { PtiloAiEnhanceResultStore.clear(illust.id, pageIndex) }
                        )
                    }
                }
                val pixivUrl = "https://www.pixiv.net/artworks/${illust.id}"
                PtiloSceneContextMenuHost(
                    state = viewerMenuState,
                    context = PtiloMenuSceneContext.ImageReader(
                        illust = illust,
                        pageIndex = pageIndex,
                        pageCount = pageCount,
                        isV3Reader = false,
                        bookmarked = isBookmarked,
                        isKept = isKept,
                        isWatchLater = isWatchLater,
                        showChrome = showChrome,
                        onToggleChrome = { showChrome = !showChrome },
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
                        onJumpFirstPage = if (pageCount > 1) { { scope.launch { pagerState.animateScrollToPage(0) } } } else null,
                        onOpenThumbs = if (pageCount > 1) { { showThumbsDialog = true } } else null,
                        onOpenAiEnhance = { showAiEnhanceDialog = true },
                        onOpenReverseSearch = { showReverseSearchDialog = true },
                        onOpenInfo = { showInfoDialog = true },
                        onOpenArtist = onOpenArtist,
                        onSwitchReaderMode = onSwitchToComicReader?.let { fn -> { fn(pageIndex) } },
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

                // 动图播控胶囊：直接内嵌于 Classic 查看器底部栏上方，与所有原版工具按钮共享同一阅读器
                if (isUgoira && ugoiraHandle != null) {
                    AnimatedVisibility(
                        visible = showChrome && ugoiraHandle.totalFrames > 0,
                        enter = fadeIn(motionScheme.fastEffectsSpec()) + expandVertically(motionScheme.fastSpatialSpec()),
                        exit = fadeOut(motionScheme.fastEffectsSpec()) + shrinkVertically(motionScheme.fastSpatialSpec())
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            PtiloUgoiraPlaybackBar(
                                handle = ugoiraHandle,
                                onUserInteract = { showChrome = true }
                            )
                        }
                    }
                }

                // 多页翻页条：独立于画布，位于底部控制栏上方；图标统一且不再压在图片上。
                AnimatedVisibility(
                    visible = showChrome && !isUgoira && pageCount > 1,
                    enter = fadeIn(motionScheme.fastEffectsSpec()) + expandVertically(motionScheme.fastSpatialSpec()),
                    exit = fadeOut(motionScheme.fastEffectsSpec()) + shrinkVertically(motionScheme.fastSpatialSpec())
                ) {
                    ViewerPageNavigation(
                        pageIndex = pageIndex,
                        pageCount = pageCount,
                        onPrevious = {
                            if (pageIndex > 0) {
                                scope.launch { pagerState.animateScrollToPage(pageIndex - 1) }
                            }
                        },
                        onNext = {
                            if (pageIndex < pageCount - 1) {
                                scope.launch { pagerState.animateScrollToPage(pageIndex + 1) }
                            }
                        }
                    )
                }

                // 底部独立单行 Expressive 胶囊控制栏（位于画布下方，零遮挡；沉浸模式平滑收起）
                AnimatedVisibility(
                    visible = showChrome,
                    enter = fadeIn(motionScheme.fastEffectsSpec()) + expandVertically(motionScheme.fastSpatialSpec()),
                    exit = fadeOut(motionScheme.fastEffectsSpec()) + shrinkVertically(motionScheme.fastSpatialSpec())
                ) {
                    ViewerExpressiveBottomBar(
                        illust = illust,
                        settings = settings,
                        pageIndex = pageIndex,
                        pageCount = pageCount,
                        scale = targetScale,
                        isBookmarked = isBookmarked,
                        isWatchLater = isWatchLater,
                        isMirrored = isMirrored,
                        rotationDeg = rotationDeg,
                        isPhone = isPhone,
                        onZoomOut = {
                            targetScale = (targetScale - 0.25f).coerceAtLeast(0.5f)
                            if (targetScale <= 1.01f) { offsetX = 0f; offsetY = 0f }
                        },
                        onZoomIn = { targetScale = (targetScale + 0.25f).coerceAtMost(6f) },
                        onResetTransform = ::resetTransform,
                        onRotate90 = { rotationDeg += 90f },
                        onToggleMirror = { isMirrored = !isMirrored },
                        onToggleBookmark = { onBookmark?.invoke() },
                        onOpenArtist = onOpenArtist,
                        onDownload = onDownload,
                        onToggleWatchLater = {
                            PtiloWatchLaterStore.toggle(illust)
                            onShowMessage(if (isWatchLater) "已移出稍后再看" else "已加入稍后再看")
                        },
                        onOpenThumbsSheet = { showThumbsDialog = true },
                        onOpenAiEnhance = { showAiEnhanceDialog = true },
                        onOpenReverseSearch = { showReverseSearchDialog = true },
                        onOpenMuteDialog = { showMuteDialog = true },
                        onOpenInfoDialog = { showInfoDialog = true },
                        onToggleImmersive = { showChrome = false },
                        danmakuEnabled = danmakuSettings.enabled && danmakuSettings.showInViewer,
                        onToggleDanmaku = {
                            val next = danmakuSettings.copy(enabled = !danmakuSettings.enabled)
                            onUpdateSettings?.invoke(settings.copy(artworkDetail = settings.artworkDetail.copy(danmaku = next)))
                        },
                        onOpenDanmakuConfig = { showDanmakuConfig = true },
                        onSwitchToComicReader = onSwitchToComicReader?.let { switchFn -> { switchFn(pageIndex) } },
                        onClose = onClose
                    )
                }
            }

            if (showThumbsDialog) {
                ViewerPageThumbsDialog(
                    urls = sequence.pages.map { it.thumbnailUrl },
                    currentIndex = pageIndex,
                    settings = settings,
                    onSelectPage = { idx ->
                        scope.launch { pagerState.scrollToPage(idx) }
                        showThumbsDialog = false
                    },
                    onDismiss = { showThumbsDialog = false }
                )
            }
            if (showInfoDialog) {
                ViewerArtworkInfoDialog(
                    illust = illust,
                    pageIndex = pageIndex,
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
            if (showDanmakuConfig) {
                PtiloDanmakuConfigDialog(
                    danmaku = settings.artworkDetail.danmaku,
                    onUpdate = { next ->
                        onUpdateSettings?.invoke(settings.copy(artworkDetail = settings.artworkDetail.copy(danmaku = next)))
                    },
                    onDismiss = { showDanmakuConfig = false },
                )
            }
            if (showAiEnhanceDialog) {
                val pageRes = sequence.pages.getOrNull(pageIndex)
                val readyOriginal = (pageRes?.originalStatus as? PageOriginalImageStatus.Success)?.bitmap
                val activeUrl = pageRes?.originalUrl ?: pageRes?.thumbnailUrl ?: illust.previewUrl
                val currentPreviewBitmap = readyOriginal ?: PtiloDesktopImageCache.peek(activeUrl) ?: PtiloDesktopImageCache.peek(illust.previewUrl)
                PtiloAiEnhanceDialog(
                    illust = illust,
                    settings = settings,
                    previewBitmap = currentPreviewBitmap,
                    pageIndex = pageIndex,
                    sourceImageUrl = activeUrl,
                    onOpenCompareViewer = { showAiEnhanceDialog = false },
                    onDismiss = { showAiEnhanceDialog = false }
                )
            }
        }

    if (showUgoiraExportDialog && exportFrames.isNotEmpty()) {
        PtiloUgoiraExportDialog(
            illust = illust,
            frames = exportFrames,
            onDismiss = { showUgoiraExportDialog = false }
        )
    }
}

/**
 * 专为支持外层 HorizontalPager 触控滑动翻页定制的手势检测器：
 * - 当 scale <= 1.01f 且仅有 1 根手指滑动时：完全不消费事件，交由外层 HorizontalPager 平滑切页；
 * - 当多指缩放（pinch-to-zoom）时：消费事件并触发缩放，防止外层 Pager 误切页；
 * - 当 scale > 1.01f（已放大态）时：消费单指拖拽事件，用于平移画面（pan）。
 */
private suspend fun PointerInputScope.detectViewerTransformGestures(
    canPan: () -> Boolean,
    onTransform: (pan: Offset, zoom: Float) -> Unit
) {
    awaitEachGesture {
        var zoom = 1f
        var pan = Offset.Zero
        var pastTouchSlop = false
        val touchSlop = viewConfiguration.touchSlop

        awaitFirstDown(requireUnconsumed = false)

        do {
            val event = awaitPointerEvent()
            val canceled = event.changes.any { it.isConsumed }
            if (!canceled) {
                val activePointers = event.changes.filter { it.pressed }
                val pointerCount = activePointers.size
                val isMultiTouch = pointerCount >= 2
                val isZoomed = canPan()

                if (isMultiTouch || isZoomed) {
                    val zoomChange = if (isMultiTouch) event.calculateZoom() else 1f
                    val panChange = event.calculatePan()

                    if (!pastTouchSlop) {
                        zoom *= zoomChange
                        pan += panChange
                        val centroidSize = event.calculateCentroidSize(useCurrent = false)
                        val zoomMotion = kotlin.math.abs(1f - zoom) * centroidSize
                        val panMotion = pan.getDistance()

                        if (zoomMotion > touchSlop || panMotion > touchSlop) {
                            pastTouchSlop = true
                        }
                    }

                    if (pastTouchSlop) {
                        if (zoomChange != 1f || panChange != Offset.Zero) {
                            onTransform(panChange, zoomChange)
                        }
                        event.changes.forEach {
                            if (it.positionChanged()) {
                                it.consume()
                            }
                        }
                    }
                }
            }
        } while (!canceled && event.changes.any { it.pressed })
    }
}

/**
 * 查看器单页渲染容器：
 * - 缩略图即时渲染：直接读取已有的内存或磁盘缩略图缓存，零空白展现；
 * - 原图自动升级：原图下载就绪后平滑交叉淡入，不重建外层查看器，手势/缩放/平移完全保留；
 * - 异步进度与重试：下载中显示进度环，下载失败继续保持缩略图底图并提供重试入口。
 */
@Composable
internal fun PtiloViewerPageContent(
    illust: IllustSummaryDto,
    pageIndex: Int,
    pageResource: ArtworkPageResource?,
    settings: PtiloSettings,
    isCurrent: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    preferOriginal: Boolean = true
) {
    val thumbnailUrl = pageResource?.thumbnailUrl?.takeIf(String::isNotBlank)
        ?: if (pageIndex == 0) illust.previewUrl else ""
    val originalStatus = if (preferOriginal) (pageResource?.originalStatus ?: PageOriginalImageStatus.Idle) else PageOriginalImageStatus.Idle

    var thumbnailBitmap by remember(thumbnailUrl) {
        mutableStateOf(if (thumbnailUrl.isNotBlank()) PtiloDesktopImageCache.peek(thumbnailUrl) else null)
    }
    LaunchedEffect(thumbnailUrl, settings) {
        if (thumbnailBitmap == null && thumbnailUrl.isNotBlank()) {
            thumbnailBitmap = PtiloDesktopImageCache.load(thumbnailUrl, settings)
        }
    }

    val readyOriginal = (originalStatus as? PageOriginalImageStatus.Success)?.bitmap
    val fromCache = (originalStatus as? PageOriginalImageStatus.Success)?.fromCache == true

    val alpha by animateFloatAsState(
        targetValue = if (readyOriginal != null) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "viewerCrossfade"
    )

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        // 1. 底层缩略图：在大图完全淡入前始终显示，避免黑块
        if (readyOriginal == null || (!fromCache && alpha < 1f)) {
            val thumb = thumbnailBitmap
            if (thumb != null) {
                Image(
                    bitmap = thumb,
                    contentDescription = "${illust.title} (${pageIndex + 1})",
                    contentScale = contentScale,
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        if (readyOriginal != null && !fromCache) {
                            this.alpha = 1f - alpha
                        }
                    }
                )
            } else if (thumbnailUrl.isNotBlank()) {
                PtiloAsyncImage(
                    url = thumbnailUrl,
                    settings = settings,
                    contentDescription = "${illust.title} (${pageIndex + 1})",
                    contentScale = contentScale,
                    backgroundColor = Color.Transparent,
                    showProgress = false,
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        if (readyOriginal != null && !fromCache) {
                            this.alpha = 1f - alpha
                        }
                    }
                )
            }
        }

        // 2. 顶层原图：加载完毕后平滑淡入
        if (readyOriginal != null) {
            Image(
                bitmap = readyOriginal,
                contentDescription = "${illust.title} (${pageIndex + 1})",
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    this.alpha = if (fromCache) 1f else alpha
                }
            )
        }

        // 3. 原图加载中进度或失败重试按钮
        when (originalStatus) {
            is PageOriginalImageStatus.Loading -> {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.58f),
                    contentColor = Color.White
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val progress = originalStatus.progress
                        if (progress != null) {
                            CircularProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.size(44.dp),
                                color = Color.White,
                                trackColor = Color.White.copy(alpha = 0.28f),
                                strokeWidth = 4.dp
                            )
                            Text(
                                text = "${(progress * 100).toInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White
                            )
                        } else {
                            CircularProgressIndicator(
                                modifier = Modifier.size(44.dp),
                                color = Color.White,
                                trackColor = Color.White.copy(alpha = 0.28f),
                                strokeWidth = 4.dp
                            )
                        }
                        Text(
                            text = "加载原图中",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.86f)
                        )
                    }
                }
            }
            is PageOriginalImageStatus.Failed -> {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.65f),
                    contentColor = Color.White
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = originalStatus.error ?: "原图加载失败",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                        TextButton(
                            onClick = onRetry,
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primaryContainer)
                        ) {
                            Text("重试", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
            else -> Unit
        }
    }
}

