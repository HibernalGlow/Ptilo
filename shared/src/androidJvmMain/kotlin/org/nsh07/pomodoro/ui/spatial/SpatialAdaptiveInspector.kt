package org.nsh07.pomodoro.ui.spatial

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.DetailStyleSwitcher
import org.nsh07.pomodoro.ui.ExpressiveDetailThumbnailStrip
import org.nsh07.pomodoro.ui.IllustMediaShowcase
import org.nsh07.pomodoro.ui.InspectorCommentStrip
import org.nsh07.pomodoro.ui.InspectorLoadStatus
import org.nsh07.pomodoro.ui.InspectorRelatedPreview
import org.nsh07.pomodoro.ui.InspectorTagsModule
import org.nsh07.pomodoro.ui.PtiloKeepStore
import org.nsh07.pomodoro.ui.PtiloMuteStore
import org.nsh07.pomodoro.ui.PtiloWatchLaterStore
import org.nsh07.pomodoro.ui.contextmenu.PtiloMenuSceneContext
import org.nsh07.pomodoro.ui.contextmenu.PtiloSceneContextMenuHost
import org.nsh07.pomodoro.ui.contextmenu.ptiloContextMenuTrigger
import org.nsh07.pomodoro.ui.contextmenu.rememberPtiloContextMenuState
import org.nsh07.pomodoro.ui.PtiloAsyncImage
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.nsh07.pomodoro.ui.selection.PtiloSelectionContainer
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.WorkTagDto
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import org.ptilo.core.domain.DetailSpotlightContext
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.clear
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * SpatialAdaptiveInspector（空间自适应多方向作品详情画布）：
 *
 * - **初见即充分利用空间**：图片以最大 Fit（多图吃满全宽使用 Expressive 露边轮播）展示，下方/侧边剩余空间直接展示标题、画师、快捷操作与标签预览，无大片黑边浪费。
 * - **手势分区隔离**：图片本体横向滑动 100% 留给多图轮播切页，纵向从上往下拉触发 3D 翻折直达顶部缩略图列与评论；**右滑展开 / 左滑收起 X 轴侧栏**的判定区放在底部信息区。
 * - **快速一键收起**：无论上滑、右滑或下拉翻折展开，均在底部与最右侧提供悬浮「收起回原图 / 收起侧栏」按钮，点按直接复位。
 * - **桌面端多模态触发**：滚轮/触控板双指连续驱动、边缘悬停露头单击展开、`Esc`/方向键快捷键。
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SpatialAdaptiveInspector(
    illust: IllustSummaryDto,
    detailTags: List<WorkTagDto>,
    detailCaption: String,
    pageUrls: List<String>,
    activePageIndex: Int,
    resolvedSeries: Pair<Long, String>?,
    relatedItems: List<IllustSummaryDto>,
    relatedStatus: InspectorLoadStatus,
    comments: List<IllustCommentDto>,
    commentsStatus: InspectorLoadStatus,
    bookmarked: Boolean,
    isWatchLater: Boolean,
    settings: PtiloSettings,
    isPhone: Boolean,
    presentationStyle: DetailPresentationStyle,
    sidebarSide: DetailSidebarSide,
    artworkTabs: (@Composable () -> Unit)? = null,
    onChangeStyle: (DetailPresentationStyle, DetailSidebarSide) -> Unit,
    onSelectPage: (Int) -> Unit,
    onOpenViewer: (List<String>, Int) -> Unit,
    onOpenArtist: () -> Unit,
    onOpenSeries: (Long, String) -> Unit,
    onSelectRelated: (IllustSummaryDto) -> Unit,
    onRetryRelated: () -> Unit,
    onTagClick: (String) -> Unit,
    onBookmark: () -> Unit,
    onDownload: () -> Unit,
    onOpenComments: (Long?) -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onOpenFileWithProgram: suspend (String?) -> Result<Unit>,
    onMessage: (String?) -> Unit,
    onClose: () -> Unit,
    pixivUseCases: PixivUseCases? = null,
    spotlightContext: DetailSpotlightContext = DetailSpotlightContext.DISCOVER,
    showTopControls: Boolean = !isPhone,
    bottomPadding: Dp = 0.dp
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val spatialSpec = motionScheme.defaultSpatialSpec<Float>()
    val fastSpatialSpec = motionScheme.fastSpatialSpec<Float>()

    val totalCount = maxOf(illust.pageCount, pageUrls.size, 1)
    val urls = remember(illust.id, pageUrls, totalCount) {
        if (pageUrls.size >= totalCount) {
            pageUrls
        } else {
            List(totalCount) { index ->
                pageUrls.getOrNull(index)?.takeIf(String::isNotBlank)
                    ?: if (index == 0) illust.previewUrl else illust.pageUrls.getOrNull(index)?.takeIf(String::isNotBlank) ?: illust.previewUrl
            }
        }
    }
    val imageRatio = remember(illust.id, illust.width, illust.height) {
        if (illust.width > 0 && illust.height > 0) {
            (illust.width.toFloat() / illust.height.toFloat()).coerceIn(0.32f, 2.4f)
        } else 0.85f
    }

    val expandX = remember(illust.id) { Animatable(0f) }
    val expandY = remember(illust.id) { Animatable(0f) }
    val flipProgress = remember(illust.id) { Animatable(0f) }
    val viewerSwipeProgress = remember(illust.id) { Animatable(0f) }

    val leftResidualInteraction = remember { MutableInteractionSource() }
    val leftHovered by leftResidualInteraction.collectIsHoveredAsState()

    var showAllPagesGallery by remember(illust.id) { mutableStateOf(false) }
    var showThumbnailCustomizeDialog by remember(illust.id) { mutableStateOf(false) }
    val bottomScrollState = rememberScrollState()
    val sideScrollState = rememberScrollState()
    val leftWingScrollState = rememberScrollState()
    val detailMenuState = rememberPtiloContextMenuState(PtiloMenuSceneContext.MENU_KEY_ARTWORK_DETAIL)
    val keptIds by PtiloKeepStore.keptIds.collectAsState()
    val isKept = illust.id in keptIds
    val clipboard = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current
    LaunchedEffect(illust.id) {
        bottomScrollState.scrollTo(0)
        sideScrollState.scrollTo(0)
        leftWingScrollState.scrollTo(0)
    }
    val artistState = rememberSpatialArtistState(illust, pixivUseCases, onMessage)

    fun restoreToFull() {
        scope.launch { expandX.animateTo(0f, spatialSpec) }
        scope.launch { expandY.animateTo(0f, spatialSpec) }
        scope.launch { flipProgress.animateTo(0f, spatialSpec) }
    }



    fun toggleFlipToThumbnail() {
        val target = if (flipProgress.value > 0.5f || expandY.value > 0.8f) 0f else 1f
        scope.launch {
            if (target == 0f) expandY.animateTo(0f, spatialSpec)
            flipProgress.animateTo(target, spatialSpec)
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(colorScheme.surfaceContainerLowest)) {
        if (artworkTabs != null) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
                artworkTabs()
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .focusable()
                .onPreviewKeyEvent { keyEvent ->
                    if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (keyEvent.key) {
                        Key.Escape -> {
                            if (expandX.value > 0.02f || expandY.value > 0.02f || flipProgress.value > 0.02f) {
                                restoreToFull()
                                true
                            } else false
                        }
                        Key.DirectionDown -> {
                            if (expandY.value < 0.1f && flipProgress.value < 0.5f) {
                                scope.launch { flipProgress.animateTo(1f, spatialSpec) }
                                true
                            } else false
                        }
                        Key.DirectionUp -> {
                            if (flipProgress.value > 0.5f) {
                                scope.launch { flipProgress.animateTo(0f, spatialSpec) }
                                true
                            } else false
                        }
                        else -> false
                    }
                }
        ) {
            val canvasW = maxWidth.value
            val canvasH = maxHeight.value
            val isCompact = isPhone || canvasW < 640f
            val isMultiPage = urls.size > 1
            val thumbnailBarHeight = if (isMultiPage) 66f else 60f

            val geom = SpatialAdaptiveEngine.computeLayout(
                canvasWidth = canvasW,
                canvasHeight = canvasH,
                imageAspectRatio = imageRatio,
                expandX = expandX.value,
                expandY = expandY.value,
                flipProgress = flipProgress.value,
                hoverPeekX = 0f,
                hoverPeekY = 0f,
                isCompactScreen = isCompact,
                isMultiPage = isMultiPage,
                thumbnailBarHeight = thumbnailBarHeight
            )

            val latestGeom by rememberUpdatedState(geom)
            val latestPageIndex by rememberUpdatedState(activePageIndex)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(illust.id, isMultiPage, canvasW, canvasH, geom.isSideFirstLayout) {
                        if (geom.isSideFirstLayout) return@pointerInput
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            val startDpX = down.position.x / density.density
                            val startDpY = down.position.y / density.density
                            val startExpandX = expandX.value
                            val startExpandY = expandY.value
                            val startFlip = flipProgress.value
                            val startedAboveBottomPanel = startDpY < latestGeom.bottomPanelRect.top - 4f
                            val startRegion = SpatialAdaptiveEngine.hitTestResidualRegion(
                                x = startDpX,
                                y = startDpY,
                                baseImageRect = latestGeom.baseImageRect,
                                bottomPanelTop = latestGeom.bottomPanelRect.top
                            )
                            var lock = SpatialAxisLock.NONE
                            var accumDx = 0f
                            var accumDy = 0f
                            var lastDy = 0f
                            var lastDx = 0f

                            while (true) {
                                // 使用 Initial 阶段观察：仅在明确锁定到空间画布轴时才 consume，绝不拦截轮播横向滑与内部列表滚动
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                val delta = change.positionChange()
                                if (delta.x == 0f && delta.y == 0f) continue

                                accumDx += delta.x
                                accumDy += delta.y
                                lastDx = delta.x
                                lastDy = delta.y

                                if (lock == SpatialAxisLock.NONE) {
                                    val draggingUp = accumDy < 0f
                                    val inOpenBottom = !startedAboveBottomPanel && (startExpandY > 0.85f || startFlip > 0.85f)
                                    val shouldLetBottomScroll = inOpenBottom &&
                                        abs(accumDy) >= abs(accumDx) &&
                                        (draggingUp || bottomScrollState.value > 0)
                                    val inOpenSide = latestGeom.sidePanelRect.width > 40f &&
                                        startDpX <= latestGeom.sidePanelRect.right &&
                                        startExpandX > 0.85f
                                    val shouldLetSideScroll = inOpenSide && abs(accumDy) >= abs(accumDx)

                                    if (!shouldLetBottomScroll && !shouldLetSideScroll) {
                                        lock = SpatialAdaptiveEngine.resolveDirectionLock(
                                            startRegion = startRegion,
                                            dx = accumDx / density.density,
                                            dy = accumDy / density.density,
                                            isMultiPage = isMultiPage,
                                            atFirstPage = latestPageIndex <= 0,
                                            atLastPage = latestPageIndex >= urls.lastIndex,
                                            expandX = expandX.value,
                                            expandY = expandY.value,
                                            flipProgress = flipProgress.value,
                                            startedAboveBottomPanel = startedAboveBottomPanel
                                        )
                                    }
                                }

                                if (lock != SpatialAxisLock.NONE) {
                                    change.consume()
                                    val dxDp = delta.x / density.density
                                    val dyDp = delta.y / density.density
                                    when (lock) {
                                        SpatialAxisLock.HORIZONTAL_X -> {
                                            val span = if (isCompact) 165f else (canvasW * 0.42f).coerceAtLeast(180f)
                                            val next = (expandX.value + dxDp / span).coerceIn(0f, 1f)
                                            scope.launch { expandX.snapTo(next) }
                                        }
                                        SpatialAxisLock.VERTICAL_Y -> {
                                            val span = if (isCompact) 210f else (canvasH * 0.54f).coerceAtLeast(220f)
                                            val next = (expandY.value - dyDp / span).coerceIn(0f, 1f)
                                            scope.launch { expandY.snapTo(next) }
                                        }
                                        SpatialAxisLock.FLIP_FOLD -> {
                                            val span = (canvasH * 0.30f).coerceAtLeast(150f)
                                            val sign = if (startFlip > 0.5f && !startedAboveBottomPanel) -1f else 1f
                                            val next = (flipProgress.value + sign * dyDp / span).coerceIn(0f, 1f)
                                            scope.launch { flipProgress.snapTo(next) }
                                        }
                                        SpatialAxisLock.OPEN_VIEWER -> {
                                            val next = (viewerSwipeProgress.value - dxDp / 135f).coerceIn(0f, 1f)
                                            scope.launch { viewerSwipeProgress.snapTo(next) }
                                        }
                                        SpatialAxisLock.NONE -> Unit
                                    }
                                }
                            }

                            when (lock) {
                                SpatialAxisLock.HORIZONTAL_X -> {
                                    val target = SpatialAdaptiveEngine.snapAxisProgress(
                                        progress = expandX.value,
                                        velocityRatio = (lastDx / density.density) / 20f,
                                        isCompactScreen = isCompact,
                                        wasExpanded = startExpandX > 0.5f
                                    )
                                    scope.launch { expandX.animateTo(target, spatialSpec) }
                                }
                                SpatialAxisLock.VERTICAL_Y -> {
                                    val target = SpatialAdaptiveEngine.snapAxisProgress(
                                        progress = expandY.value,
                                        velocityRatio = (-lastDy / density.density) / 20f,
                                        isCompactScreen = isCompact,
                                        wasExpanded = startExpandY > 0.5f
                                    )
                                    scope.launch { expandY.animateTo(target, spatialSpec) }
                                }
                                SpatialAxisLock.FLIP_FOLD -> {
                                    val sign = if (startFlip > 0.5f && !startedAboveBottomPanel) -1f else 1f
                                    val target = SpatialAdaptiveEngine.snapFlipProgress(
                                        progress = flipProgress.value,
                                        velocityRatio = (sign * lastDy / density.density) / 20f,
                                        wasFlipped = startFlip > 0.5f
                                    )
                                    scope.launch { flipProgress.animateTo(target, spatialSpec) }
                                }
                                SpatialAxisLock.OPEN_VIEWER -> {
                                    val trigger = SpatialAdaptiveEngine.shouldTriggerOpenViewer(viewerSwipeProgress.value, (-lastDx / density.density) / 20f)
                                    scope.launch {
                                        if (trigger) { viewerSwipeProgress.snapTo(0f); onOpenViewer(urls, latestPageIndex) }
                                        else viewerSwipeProgress.animateTo(0f, fastSpatialSpec)
                                    }
                                }
                                SpatialAxisLock.NONE -> Unit
                            }
                        }
                    }
                    .pointerInput(illust.id, canvasW, canvasH, geom.isSideFirstLayout) {
                        if (geom.isSideFirstLayout) return@pointerInput
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Final)
                                if (event.type == PointerEventType.Scroll) {
                                    val change = event.changes.firstOrNull() ?: continue
                                    if (change.isConsumed) continue
                                    val delta = change.scrollDelta
                                    val posDpX = change.position.x / density.density
                                    val posDpY = change.position.y / density.density
                                    val region = SpatialAdaptiveEngine.hitTestResidualRegion(
                                        x = posDpX,
                                        y = posDpY,
                                        baseImageRect = latestGeom.baseImageRect,
                                        bottomPanelTop = latestGeom.bottomPanelRect.top
                                    )
                                    if (abs(delta.x) > abs(delta.y) && abs(delta.x) > 0.01f) {
                                        if (region != ResidualRegion.IMAGE_CORE || expandX.value > 0.05f) {
                                            val nextX = (expandX.value - delta.x * 0.12f).coerceIn(0f, 1f)
                                            scope.launch { expandX.animateTo(nextX, fastSpatialSpec) }
                                        }
                                    } else if (abs(delta.y) > 0.01f) {
                                        if (flipProgress.value > 0.05f && delta.y < 0f) {
                                            val nextFlip = (flipProgress.value + delta.y * 0.16f).coerceIn(0f, 1f)
                                            scope.launch { flipProgress.animateTo(nextFlip, fastSpatialSpec) }
                                        } else {
                                            val nextY = (expandY.value + delta.y * 0.14f).coerceIn(0f, 1f)
                                            scope.launch { expandY.animateTo(nextY, fastSpatialSpec) }
                                        }
                                    }
                                }
                            }
                        }
                    }
            ) {
                // 层 1：连续变换图片层（多图始终使用全宽 Expressive 露边轮播）
                if (geom.mediaContentAlpha > 0.01f) {
                    val mediaW = geom.mediaRect.width.dp
                    val mediaH = geom.mediaRect.height.dp
                    Box(
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    x = (geom.mediaRect.left * density.density).roundToInt(),
                                    y = (geom.mediaRect.top * density.density).roundToInt()
                                )
                            }
                            .size(width = mediaW, height = mediaH)
                            .graphicsLayer {
                                alpha = geom.mediaContentAlpha
                                rotationX = -geom.flipTiltDegrees
                                cameraDistance = 14f * density.density
                                transformOrigin = TransformOrigin(0.5f, 0.08f)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        IllustMediaShowcase(
                            illust = illust,
                            pageUrls = urls,
                            settings = settings,
                            fillAvailableHeight = true,
                            isPhone = isPhone,
                            maxHeightDp = mediaH,
                            carouselHeightDp = mediaH,
                            onOpenViewer = onOpenViewer,
                            onCurrentPageChange = onSelectPage,
                            modifier = Modifier
                                .fillMaxSize()
                                .ptiloContextMenuTrigger(state = detailMenuState, enabled = true),
                            activePageIndex = activePageIndex,
                            // 多图必须保留轮播项底板与描边，这样相邻页面露出边缘才清晰可见
                            spotlightExpanded = !isMultiPage && geom.stage == ImagePresentationStage.FULL,
                            // 空间详情页已配备底部/侧栏缩略图列，隐藏轮播图左下角冗余指示点
                            showPageDots = false,
                            onLongClick = { detailMenuState.show(Offset.Zero) }
                        )
                        // 弹出模式快捷工具条覆盖层已注释停用
                        // LocalDetailSpotlightToolbarOverlay.current?.invoke(this)
                    }
                }

                // 层 2：桌面端左侧边缘悬停露头 & 单击展开侧栏（非左右双栏模式时生效）
                if (!isPhone && !geom.isSideFirstLayout && expandX.value < 0.08f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .width(36.dp)
                            .fillMaxHeight(0.65f)
                            .hoverable(leftResidualInteraction)
                            .clickable(interactionSource = leftResidualInteraction, indication = null) {
                                scope.launch { expandX.animateTo(SpatialAdaptiveEngine.SNAP_DOCK, spatialSpec) }
                            },
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (leftHovered) {
                            Surface(
                                shape = CircleShape,
                                color = colorScheme.secondaryContainer.copy(alpha = 0.92f),
                                contentColor = colorScheme.onSecondaryContainer,
                                tonalElevation = 4.dp,
                                modifier = Modifier.padding(start = 8.dp)
                            ) {
                                Text(
                                    text = "‹ 作者 · 推荐",
                                    style = typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                // 层 3：顶部停靠缩略图条（Y 轴展开 / 翻折收起态；若已融进侧栏则交由侧栏顶部渲染）
                if (geom.thumbnailDockAlpha > 0.02f && !geom.thumbnailMergedIntoSidePanel) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .width((if (isCompact) canvasW else canvasW - geom.sidePanelRect.width).coerceAtLeast(180f).dp)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .alpha(geom.thumbnailDockAlpha)
                    ) {
                        SpatialThumbnailDockBar(
                            illust = illust,
                            urls = urls,
                            activePageIndex = activePageIndex,
                            settings = settings,
                            onSelectPage = onSelectPage,
                            onRestoreToFull = ::restoreToFull,
                            onOpenAllPages = { showAllPagesGallery = true },
                            onOpenCustomization = { showThumbnailCustomizeDialog = true }
                        )
                    }
                }

                // 层 4：Y 轴底部便当区（超宽横图在宽屏 >= 680dp 下去掉外层大矩形壳，直接以无外框双列独立浮卡呈现）
                if (geom.bottomPanelRect.height > 2f) {
                    val panelH = geom.bottomPanelRect.height.dp
                    val panelW = geom.bottomPanelRect.width.dp
                    val useTwoColumnBento = panelW >= 680.dp
                    val framelessBottomBento = useTwoColumnBento && !isCompact
                    val panelCorner by animateDpAsState(
                        targetValue = if (geom.stage == ImagePresentationStage.THUMBNAIL) 24.dp else 26.dp,
                        animationSpec = motionScheme.fastSpatialSpec(),
                        label = "spatial_bottom_corner"
                    )
                    Surface(
                        shape = RoundedCornerShape(
                            topStart = panelCorner,
                            topEnd = panelCorner,
                            bottomStart = if (useTwoColumnBento) 22.dp else 0.dp,
                            bottomEnd = if (useTwoColumnBento) 22.dp else 0.dp
                        ),
                        color = if (framelessBottomBento) Color.Transparent else colorScheme.surfaceContainerLow.copy(alpha = 0.96f),
                        tonalElevation = if (framelessBottomBento) 0.dp else 3.dp,
                        border = if (framelessBottomBento) null else BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.22f)),
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    x = (geom.bottomPanelRect.left * density.density).roundToInt(),
                                    y = (geom.bottomPanelRect.top * density.density).roundToInt()
                                )
                            }
                            .size(width = panelW, height = panelH)
                            .padding(horizontal = if (useTwoColumnBento) 10.dp else 0.dp, vertical = if (useTwoColumnBento) 4.dp else 0.dp)
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (geom.stage == ImagePresentationStage.THUMBNAIL) restoreToFull()
                                        else scope.launch { expandY.animateTo(1f, spatialSpec) }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (expandX.value < 0.1f) "右滑作者 ›" else "‹ 左滑收起",
                                    style = typography.labelSmall,
                                    color = colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = colorScheme.outlineVariant.copy(alpha = 0.55f),
                                    modifier = Modifier.size(width = 36.dp, height = 4.dp)
                                ) {}
                                Text(
                                    text = if (geom.showUnifiedCollapsePill) "下滑收起 ⌄" else "左滑阅读 · 上滑更多 ⌃",
                                    style = typography.labelSmall,
                                    color = colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                    modifier = Modifier.clickable {
                                        if (geom.showUnifiedCollapsePill) restoreToFull() else toggleFlipToThumbnail()
                                    }
                                )
                            }

                            if (isMultiPage && geom.thumbnailDockAlpha < 0.45f) {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    ExpressiveDetailThumbnailStrip(
                                        pageUrls = urls,
                                        activePageIndex = activePageIndex,
                                        settings = settings,
                                        onSelectPage = onSelectPage,
                                        onOpenAllPages = { showAllPagesGallery = true },
                                        onOpenCustomization = { showThumbnailCustomizeDialog = true }
                                    )
                                }
                            }

                            val hasAmpleBottomSpace = geom.bottomPanelRect.height >= 340f || geom.stage == ImagePresentationStage.THUMBNAIL
                            val heroBlock: @Composable () -> Unit = {
                                SpatialBentoCard {
                                    SpatialActionAndHeroBlock(
                                        illust = illust, bookmarked = bookmarked, isWatchLater = isWatchLater,
                                        resolvedSeries = resolvedSeries, settings = settings, spotlightContext = spotlightContext,
                                        showCompactHeader = geom.stage != ImagePresentationStage.THUMBNAIL || isMultiPage,
                                        artistFollowed = artistState.followed, followBusy = artistState.followBusy,
                                        onToggleFollowArtist = artistState.onToggleFollow, onOpenArtist = onOpenArtist,
                                        onOpenSeries = onOpenSeries, onBookmark = onBookmark, onDownload = onDownload,
                                        onUpdateSettings = onUpdateSettings, onOpenFileWithProgram = onOpenFileWithProgram,
                                        onMessage = onMessage
                                    )
                                }
                            }
                            val tagsBlock: @Composable () -> Unit = {
                                SpatialBentoCard { PtiloSelectionContainer { InspectorTagsModule(illust, detailTags, onTagClick, initialExpanded = true) } }
                            }
                            val commentsBlock: @Composable () -> Unit = {
                                SpatialBentoCard { PtiloSelectionContainer { InspectorCommentStrip(comments, commentsStatus, settings, onOpenComments) } }
                            }
                            val artistWorksBlock: @Composable () -> Unit = {
                                if (pixivUseCases != null) {
                                    SpatialBentoCard {
                                        PtiloDisableSelection {
                                            SpatialArtistWorksStrip(
                                                authorName = illust.authorName, works = artistState.works, status = artistState.status,
                                                settings = settings, onSelectWork = onSelectRelated, onOpenArtist = onOpenArtist,
                                                onRetry = artistState.onRetryWorks
                                            )
                                        }
                                    }
                                }
                            }
                            val relatedBlock: @Composable () -> Unit = {
                                SpatialBentoCard {
                                    PtiloDisableSelection {
                                        InspectorRelatedPreview(
                                            items = relatedItems, status = relatedStatus, settings = settings,
                                            availableHeight = if (hasAmpleBottomSpace) 240.dp else 130.dp,
                                            onSelect = onSelectRelated, onRetry = onRetryRelated,
                                            showTitle = true, initialExpanded = hasAmpleBottomSpace
                                        )
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .verticalScroll(bottomScrollState)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (useTwoColumnBento) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            heroBlock()
                                            if (expandX.value < 0.25f) {
                                                SpatialMetadataCard(illust = illust, detailCaption = detailCaption)
                                                artistWorksBlock()
                                            }
                                        }
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            tagsBlock()
                                            commentsBlock()
                                            if (expandX.value < 0.25f) relatedBlock()
                                        }
                                    }
                                } else {
                                    heroBlock()
                                    if (flipProgress.value > 0.35f) { commentsBlock(); tagsBlock() } else { tagsBlock(); commentsBlock() }
                                    if (expandX.value < 0.25f) {
                                        if (hasAmpleBottomSpace) artistWorksBlock()
                                        relatedBlock()
                                        SpatialMetadataCard(illust = illust, detailCaption = detailCaption)
                                    }
                                }
                                Spacer(Modifier.height(maxOf(52.dp, bottomPadding + 16.dp)))
                            }
                        }
                    }
                }

                // 层 5：桌面端无外框自适应便当（方案 A 三栏翼式 / 方案 B 贴左双栏与单栏）+ 移动端/紧凑态 X 轴抽屉
                val sideHeroBlock: @Composable () -> Unit = {
                    SpatialBentoCard {
                        SpatialActionAndHeroBlock(
                            illust = illust, bookmarked = bookmarked, isWatchLater = isWatchLater,
                            resolvedSeries = resolvedSeries, settings = settings, spotlightContext = spotlightContext,
                            showCompactHeader = true, artistFollowed = artistState.followed, followBusy = artistState.followBusy,
                            onToggleFollowArtist = artistState.onToggleFollow, onOpenArtist = onOpenArtist,
                            onOpenSeries = onOpenSeries, onBookmark = onBookmark, onDownload = onDownload,
                            onUpdateSettings = onUpdateSettings, onOpenFileWithProgram = onOpenFileWithProgram, onMessage = onMessage
                        )
                    }
                }
                val sideTagsBlock: @Composable () -> Unit = {
                    SpatialBentoCard { PtiloSelectionContainer { InspectorTagsModule(illust, detailTags, onTagClick, initialExpanded = true) } }
                }
                val isSpaciousBento = geom.bentoTopology == SpatialBentoTopology.FLANKING_THREE_COLUMN ||
                    geom.bentoTopology == SpatialBentoTopology.LEFT_HERO_DUAL_BENTO
                val sideCommentsBlock: @Composable () -> Unit = {
                    SpatialBentoCard {
                        PtiloSelectionContainer {
                            InspectorCommentStrip(
                                comments = comments,
                                status = commentsStatus,
                                settings = settings,
                                onOpenComments = onOpenComments,
                                expandedList = isSpaciousBento,
                                maxListHeight = if (geom.bentoTopology == SpatialBentoTopology.FLANKING_THREE_COLUMN) 260.dp else 220.dp
                            )
                        }
                    }
                }
                val sideArtistWorksBlock: @Composable () -> Unit = {
                    if (pixivUseCases != null) {
                        SpatialBentoCard {
                            PtiloDisableSelection {
                                SpatialArtistWorksStrip(
                                    authorName = illust.authorName, works = artistState.works, status = artistState.status,
                                    settings = settings, onSelectWork = onSelectRelated, onOpenArtist = onOpenArtist,
                                    onRetry = artistState.onRetryWorks,
                                    gridMode = isSpaciousBento
                                )
                            }
                        }
                    }
                }
                val sideRelatedBlock: @Composable () -> Unit = {
                    SpatialBentoCard {
                        PtiloDisableSelection {
                            InspectorRelatedPreview(
                                items = relatedItems, status = relatedStatus, settings = settings,
                                availableHeight = if (isSpaciousBento) 440.dp else 280.dp,
                                onSelect = onSelectRelated, onRetry = onRetryRelated,
                                showTitle = true, initialExpanded = true,
                                preferLargerTiles = isSpaciousBento
                            )
                        }
                    }
                }
                val sideMetadataBlock: @Composable () -> Unit = {
                    SpatialMetadataCard(illust = illust, detailCaption = detailCaption)
                }
                val sideMultiPageStrip: (@Composable () -> Unit)? = if (isMultiPage) {
                    {
                        SpatialBentoCard {
                            ExpressiveDetailThumbnailStrip(
                                pageUrls = urls, activePageIndex = activePageIndex, settings = settings,
                                onSelectPage = onSelectPage, onOpenAllPages = { showAllPagesGallery = true },
                                onOpenCustomization = { showThumbnailCustomizeDialog = true }
                            )
                        }
                    }
                } else null

                // 方案 A 左翼（三栏翼式便当：作者操作 + 标签 + 元数据 + 画师更多作品）
                if (geom.bentoTopology == SpatialBentoTopology.FLANKING_THREE_COLUMN && geom.leftWingPanelRect.width > 2f) {
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(x = (geom.leftWingPanelRect.left * density.density).roundToInt(), y = 0) }
                            .size(width = geom.leftWingPanelRect.width.dp, height = geom.leftWingPanelRect.height.dp)
                    ) {
                        SpatialFlankingLeftWing(
                            scrollState = leftWingScrollState,
                            heroBlock = sideHeroBlock,
                            tagsBlock = sideTagsBlock,
                            metadataBlock = sideMetadataBlock,
                            artistWorksBlock = sideArtistWorksBlock
                        )
                    }
                }

                if (geom.sidePanelRect.width > 2f) {
                    val sideW = geom.sidePanelRect.width.dp
                    val sideH = geom.sidePanelRect.height.dp
                    when (geom.bentoTopology) {
                        SpatialBentoTopology.FLANKING_THREE_COLUMN -> {
                            Box(
                                modifier = Modifier
                                    .offset { IntOffset(x = (geom.sidePanelRect.left * density.density).roundToInt(), y = 0) }
                                    .size(width = sideW, height = sideH)
                            ) {
                                SpatialFlankingRightWing(
                                    scrollState = sideScrollState,
                                    showTopControls = showTopControls,
                                    presentationStyle = presentationStyle,
                                    sidebarSide = sidebarSide,
                                    onChangeStyle = onChangeStyle,
                                    onToggleCollapse = { scope.launch { expandX.animateTo(1f, spatialSpec) } },
                                    onClose = onClose,
                                    commentsBlock = sideCommentsBlock,
                                    relatedBlock = sideRelatedBlock
                                )
                            }
                        }
                        SpatialBentoTopology.LEFT_HERO_DUAL_BENTO -> {
                            Box(
                                modifier = Modifier
                                    .offset { IntOffset(x = (geom.sidePanelRect.left * density.density).roundToInt(), y = 0) }
                                    .size(width = sideW, height = sideH)
                            ) {
                                SpatialDualColumnRightBento(
                                    leftColScrollState = leftWingScrollState,
                                    rightColScrollState = sideScrollState,
                                    showTopControls = showTopControls,
                                    presentationStyle = presentationStyle,
                                    sidebarSide = sidebarSide,
                                    onChangeStyle = onChangeStyle,
                                    onToggleCollapse = { scope.launch { expandX.animateTo(1f, spatialSpec) } },
                                    onClose = onClose,
                                    multiPageStripBlock = sideMultiPageStrip,
                                    heroBlock = sideHeroBlock,
                                    tagsBlock = sideTagsBlock,
                                    metadataBlock = sideMetadataBlock,
                                    commentsBlock = sideCommentsBlock,
                                    artistWorksBlock = sideArtistWorksBlock,
                                    relatedBlock = sideRelatedBlock
                                )
                            }
                        }
                        SpatialBentoTopology.LEFT_HERO_SINGLE_BENTO -> {
                            Box(
                                modifier = Modifier
                                    .offset { IntOffset(x = (geom.sidePanelRect.left * density.density).roundToInt(), y = 0) }
                                    .size(width = sideW, height = sideH)
                            ) {
                                SpatialSingleColumnRightBento(
                                    scrollState = sideScrollState,
                                    showTopControls = showTopControls,
                                    presentationStyle = presentationStyle,
                                    sidebarSide = sidebarSide,
                                    onChangeStyle = onChangeStyle,
                                    onToggleCollapse = { scope.launch { expandX.animateTo(1f, spatialSpec) } },
                                    onClose = onClose,
                                    multiPageStripBlock = sideMultiPageStrip,
                                    heroBlock = sideHeroBlock,
                                    tagsBlock = sideTagsBlock,
                                    commentsBlock = sideCommentsBlock,
                                    artistWorksBlock = sideArtistWorksBlock,
                                    relatedBlock = sideRelatedBlock,
                                    metadataBlock = sideMetadataBlock
                                )
                            }
                        }
                        SpatialBentoTopology.STACKED_BOTTOM -> {
                            SpatialCompactSideDrawer(
                                scrollState = sideScrollState,
                                isFullWidth = isCompact && expandX.value > 0.85f,
                                onCollapse = { scope.launch { expandX.animateTo(0f, spatialSpec) } },
                                thumbnailHeaderBlock = if (geom.thumbnailMergedIntoSidePanel && geom.thumbnailDockAlpha > 0.05f) {
                                    {
                                        SpatialThumbnailDockBar(
                                            illust = illust, urls = urls, activePageIndex = activePageIndex, settings = settings,
                                            onSelectPage = onSelectPage, onRestoreToFull = ::restoreToFull,
                                            onOpenAllPages = { showAllPagesGallery = true },
                                            onOpenCustomization = { showThumbnailCustomizeDialog = true },
                                            modifier = Modifier.alpha(geom.thumbnailDockAlpha)
                                        )
                                    }
                                } else null,
                                heroBlock = sideHeroBlock,
                                artistWorksBlock = sideArtistWorksBlock,
                                relatedBlock = sideRelatedBlock,
                                metadataBlock = sideMetadataBlock,
                                modifier = Modifier
                                    .offset { IntOffset(x = (geom.sidePanelRect.left * density.density).roundToInt(), y = 0) }
                                    .size(width = sideW, height = sideH)
                            )
                        }
                    }
                }

                // 层 6 & 层 7：底部收起胶囊、右侧展开胶囊与右上角浮动控制条
                SpatialInspectorOverlayControls(
                    showUnifiedCollapsePill = geom.showUnifiedCollapsePill,
                    isSideFirstLayout = geom.isSideFirstLayout,
                    isSidePanelCollapsed = expandX.value > 0.5f,
                    showTopControls = showTopControls,
                    isPhone = isPhone,
                    presentationStyle = presentationStyle,
                    sidebarSide = sidebarSide,
                    viewerSwipeProgress = viewerSwipeProgress.value,
                    onChangeStyle = onChangeStyle,
                    onRestoreToFull = ::restoreToFull,
                    onExpandSidePanel = { scope.launch { expandX.animateTo(0f, spatialSpec) } },
                    onClose = onClose
                )

                val pixivUrl = "https://www.pixiv.net/artworks/${illust.id}"
                val isMuted = PtiloMuteStore.isWorkMuted(illust.id)
                PtiloSceneContextMenuHost(
                    state = detailMenuState,
                    context = PtiloMenuSceneContext.ArtworkDetail(
                        illust = illust,
                        activePageIndex = activePageIndex,
                        pageCount = urls.size,
                        bookmarked = bookmarked,
                        isKept = isKept,
                        isWatchLater = isWatchLater,
                        isMuted = isMuted,
                        onOpenViewer = { onOpenViewer(urls, activePageIndex) },
                        onToggleBookmark = onBookmark,
                        onToggleKeep = {
                            val kept = PtiloKeepStore.toggle(illust)
                            onMessage(if (kept) "已加入本地留存" else "已移出本地留存")
                        },
                        onToggleWatchLater = {
                            PtiloWatchLaterStore.toggle(illust)
                            onMessage(if (isWatchLater) "已移出稍后再看" else "已加入稍后再看")
                        },
                        onDownload = onDownload,
                        onOpenArtist = onOpenArtist,
                        onOpenComments = { onOpenComments(null) },
                        onOpenSeries = resolvedSeries?.let { (sid, title) -> { onOpenSeries(sid, title) } },
                        onScrollToTop = {
                            scope.launch { bottomScrollState.animateScrollTo(0) }
                            scope.launch { sideScrollState.animateScrollTo(0) }
                            scope.launch { leftWingScrollState.animateScrollTo(0) }
                        },
                        onRestoreLayout = ::restoreToFull,
                        onCopyLink = {
                            clipboard.setText(AnnotatedString(pixivUrl))
                            onMessage("已复制作品链接")
                        },
                        onOpenInBrowser = { runCatching { uriHandler.openUri(pixivUrl) } },
                        onToggleMuteWork = {
                            if (isMuted) {
                                PtiloMuteStore.unmuteWork(illust.id)
                                onMessage("已解除屏蔽")
                            } else {
                                PtiloMuteStore.muteWork(illust.id, illust.title)
                                onMessage("已屏蔽该作品")
                            }
                        },
                        onCloseDetail = onClose
                    )
                )
            }
        }
        // 弹出模式底部快捷工具条已注释停用
        // LocalDetailSpotlightToolbarBar.current?.invoke()
    }

    SpatialAdaptiveInspectorDialogs(
        showAllPagesGallery = showAllPagesGallery,
        urls = urls,
        activePageIndex = activePageIndex,
        settings = settings,
        onSelectPage = onSelectPage,
        onDismissGallery = { showAllPagesGallery = false },
        showThumbnailCustomizeDialog = showThumbnailCustomizeDialog,
        onUpdateSettings = onUpdateSettings,
        onDismissCustomize = { showThumbnailCustomizeDialog = false }
    )
}
