package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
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
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.arrow_forward_big

/**
 * 全屏多页图片与 Ugoira 动图查看器（Material 3 Expressive + 对齐 Shaft 原版交互）：
 * - 画布 0 边距铺满可用空间，底部单行 Expressive 胶囊栏独立位于画布下方，零遮挡作品；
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
    onClose: () -> Unit,
    onDownload: () -> Unit,
    onBookmark: (() -> Unit)? = null,
    onOpenArtist: (() -> Unit)? = null,
    onShowMessage: (String) -> Unit = {}
) {
    var showAiEnhanceDialog by remember { mutableStateOf(false) }
    var showUgoiraExportDialog by remember { mutableStateOf(false) }
    var exportFrames by remember { mutableStateOf<List<PtiloUgoiraDecodedFrame>>(emptyList()) }
    var showMuteDialog by remember { mutableStateOf(false) }
    var showReverseSearchDialog by remember { mutableStateOf(false) }
    var showThumbsDialog by remember { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf(false) }

    val watchLaterItems by PtiloWatchLaterStore.items.collectAsState()
    val isWatchLater = remember(watchLaterItems, illust.id) {
        watchLaterItems.any { it.id == illust.id }
    }
    val bookmarkOverrides by PtiloBookmarkStore.overrides.collectAsState()
    val isBookmarked = bookmarkOverrides[illust.id] ?: illust.isBookmarked

    val isUgoira = remember(illust.id) {
        illust.isUgoira || illust.type.equals("ugoira", ignoreCase = true) || illust.tags.any {
            it.contains("うごイラ") || it.equals("ugoira", ignoreCase = true) || it.contains("动图") || it.contains("動图")
        }
    }

    if (isUgoira) {
        PtiloUgoiraPlayer(
            illust = illust,
            settings = settings,
            onClose = onClose,
            onDownload = onDownload,
            onOpenAiEnhance = { showAiEnhanceDialog = true },
            onOpenExporter = { frames ->
                exportFrames = frames
                showUgoiraExportDialog = true
            }
        )
    } else {
        val urls = remember(illust.id, pageUrls) { pageUrls.ifEmpty { listOf(illust.previewUrl) } }
        var pageIndex by remember(illust.id, initialPage) {
            mutableIntStateOf(initialPage.coerceIn(0, (urls.size - 1).coerceAtLeast(0)))
        }
        var targetScale by remember(illust.id, pageIndex) { mutableFloatStateOf(1f) }
        var offsetX by remember(illust.id, pageIndex) { mutableFloatStateOf(0f) }
        var offsetY by remember(illust.id, pageIndex) { mutableFloatStateOf(0f) }
        var rotationDeg by remember(illust.id, pageIndex) { mutableFloatStateOf(0f) }
        var isMirrored by remember(illust.id, pageIndex) { mutableStateOf(false) }
        var showChrome by remember(illust.id) { mutableStateOf(true) }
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

        LaunchedEffect(illust.id, pageIndex, urls) {
            val neighbors = listOfNotNull(urls.getOrNull(pageIndex + 1), urls.getOrNull(pageIndex - 1))
            if (neighbors.isNotEmpty()) PtiloDesktopImageCache.prefetch(neighbors, settings, maxCount = 2)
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
                        Key.DirectionLeft -> { if (pageIndex > 0) pageIndex--; true }
                        Key.DirectionRight -> { if (pageIndex < urls.lastIndex) pageIndex++; true }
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
            // 主画布：占满 100% 剩余空间，零留白、零遮挡
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .onSizeChanged { viewportSize = it }
                    .pointerInput(illust.id, pageIndex, urls.size) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.type == PointerEventType.Scroll) {
                                    val delta = event.changes.firstOrNull()?.scrollDelta ?: Offset.Zero
                                    if (event.keyboardModifiers.isShiftPressed && urls.size > 1) {
                                        if (delta.y > 0f && pageIndex < urls.lastIndex) pageIndex++
                                        else if (delta.y < 0f && pageIndex > 0) pageIndex--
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
                    .pointerInput(illust.id, pageIndex) {
                        detectTransformGestures { _, pan, zoom, _ ->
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
                    }
                    .pointerInput(illust.id, pageIndex, viewportSize) {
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
                            }
                        )
                    }
            ) {
                PtiloAsyncImage(
                    url = urls.getOrElse(pageIndex) { "" },
                    settings = settings,
                    contentDescription = illust.title,
                    contentScale = ContentScale.Fit,
                    placeholderUrl = if (pageIndex == 0) illust.previewUrl else null,
                    backgroundColor = Color.Transparent,
                    showProgress = true,
                    onImageDisplayed = { org.nsh07.pomodoro.ui.quickreview.RememberDisplayedReviewPage(illust.id, pageIndex) },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = animatedScale * animatedMirrorX
                            scaleY = animatedScale
                            rotationZ = animatedRotation
                            translationX = offsetX
                            translationY = offsetY
                        }
                )

                // 左右翻页按钮（仅多页且非沉浸态显示）
                if (urls.size > 1 && showChrome) {
                    if (pageIndex > 0) {
                        FilledTonalIconButton(
                            onClick = { pageIndex-- },
                            shapes = IconButtonDefaults.shapes(),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = colorScheme.surfaceContainerHigh.copy(alpha = 0.86f),
                                contentColor = colorScheme.onSurface
                            ),
                            modifier = Modifier.align(Alignment.CenterStart).padding(start = 12.dp).size(42.dp)
                        ) {
                            Icon(painterResource(Res.drawable.arrow_back), contentDescription = "上一页")
                        }
                    }
                    if (pageIndex < urls.lastIndex) {
                        FilledTonalIconButton(
                            onClick = { pageIndex++ },
                            shapes = IconButtonDefaults.shapes(),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = colorScheme.surfaceContainerHigh.copy(alpha = 0.86f),
                                contentColor = colorScheme.onSurface
                            ),
                            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp).size(42.dp)
                        ) {
                            Icon(painterResource(Res.drawable.arrow_forward_big), contentDescription = "下一页")
                        }
                    }
                }
            }

            // 底部独立单行 Expressive 胶囊控制栏（位于画布下方，零遮挡；沉浸模式平滑收起）
            AnimatedVisibility(
                visible = showChrome,
                enter = fadeIn(motionScheme.fastEffectsSpec()) + expandVertically(motionScheme.fastSpatialSpec()),
                exit = fadeOut(motionScheme.fastEffectsSpec()) + shrinkVertically(motionScheme.fastSpatialSpec())
            ) {
                ViewerExpressiveBottomBar(
                    illust = illust,
                    pageIndex = pageIndex,
                    pageCount = urls.size,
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
                    onClose = onClose
                )
            }
        }

        if (showThumbsDialog) {
            ViewerPageThumbsDialog(
                urls = urls,
                currentIndex = pageIndex,
                settings = settings,
                onSelectPage = { idx -> pageIndex = idx; showThumbsDialog = false },
                onDismiss = { showThumbsDialog = false }
            )
        }
        if (showInfoDialog) {
            ViewerArtworkInfoDialog(
                illust = illust,
                pageIndex = pageIndex,
                pageCount = urls.size,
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
    }

    if (showUgoiraExportDialog && exportFrames.isNotEmpty()) {
        PtiloUgoiraExportDialog(
            illust = illust,
            frames = exportFrames,
            onDismiss = { showUgoiraExportDialog = false }
        )
    }

    if (showAiEnhanceDialog) {
        val currentPreviewBitmap = PtiloDesktopImageCache.peek(illust.previewUrl)
        PtiloAiEnhanceDialog(
            illust = illust,
            settings = settings,
            previewBitmap = currentPreviewBitmap,
            onDismiss = { showAiEnhanceDialog = false }
        )
    }
}
