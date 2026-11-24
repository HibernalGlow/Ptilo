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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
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
import org.nsh07.pomodoro.ui.LocalDetailSpotlightToolbarBar
import org.nsh07.pomodoro.ui.LocalDetailSpotlightToolbarOverlay
import org.nsh07.pomodoro.ui.PtiloAsyncImage
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.nsh07.pomodoro.ui.selection.PtiloSelectionContainer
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
    spotlightContext: DetailSpotlightContext = DetailSpotlightContext.DISCOVER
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

    val leftResidualInteraction = remember { MutableInteractionSource() }
    val bottomResidualInteraction = remember { MutableInteractionSource() }
    val leftHovered by leftResidualInteraction.collectIsHoveredAsState()
    val bottomHovered by bottomResidualInteraction.collectIsHoveredAsState()

    val hoverPeekX by animateFloatAsState(
        targetValue = if (!isPhone && leftHovered && expandX.value < 0.08f) 1f else 0f,
        animationSpec = fastSpatialSpec,
        label = "spatial_hover_peek_x"
    )
    val hoverPeekY by animateFloatAsState(
        targetValue = if (!isPhone && bottomHovered && expandY.value < 0.08f && flipProgress.value < 0.08f) 1f else 0f,
        animationSpec = fastSpatialSpec,
        label = "spatial_hover_peek_y"
    )

    val bottomScrollState = rememberScrollState()
    val sideScrollState = rememberScrollState()
    LaunchedEffect(illust.id) {
        bottomScrollState.scrollTo(0)
        sideScrollState.scrollTo(0)
    }

    fun restoreToFull() {
        scope.launch { expandX.animateTo(0f, spatialSpec) }
        scope.launch { expandY.animateTo(0f, spatialSpec) }
        scope.launch { flipProgress.animateTo(0f, spatialSpec) }
    }

    fun collapseYAndFlip() {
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
            val isCompact = isPhone || canvasW < 600f
            val isMultiPage = urls.size > 1
            val thumbnailBarHeight = if (isMultiPage) 66f else 60f

            val geom = SpatialAdaptiveEngine.computeLayout(
                canvasWidth = canvasW,
                canvasHeight = canvasH,
                imageAspectRatio = imageRatio,
                expandX = expandX.value,
                expandY = expandY.value,
                flipProgress = flipProgress.value,
                hoverPeekX = hoverPeekX,
                hoverPeekY = hoverPeekY,
                isCompactScreen = isCompact,
                isMultiPage = isMultiPage,
                thumbnailBarHeight = thumbnailBarHeight
            )

            val latestGeom by rememberUpdatedState(geom)
            val latestPageIndex by rememberUpdatedState(activePageIndex)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(illust.id, isMultiPage, canvasW, canvasH) {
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
                                            // 未翻折时向下拉推进翻折；已翻折后在底栏顶部向下拉则反向收起回原图
                                            val sign = if (startFlip > 0.5f && !startedAboveBottomPanel) -1f else 1f
                                            val next = (flipProgress.value + sign * dyDp / span).coerceIn(0f, 1f)
                                            scope.launch { flipProgress.snapTo(next) }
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
                                SpatialAxisLock.NONE -> Unit
                            }
                        }
                    }
                    .pointerInput(illust.id, canvasW, canvasH) {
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
                            modifier = Modifier.fillMaxSize(),
                            activePageIndex = activePageIndex,
                            // 多图必须保留轮播项底板与描边，这样相邻页面露出边缘才清晰可见
                            spotlightExpanded = !isMultiPage && geom.stage == ImagePresentationStage.FULL
                        )
                        LocalDetailSpotlightToolbarOverlay.current?.invoke(this)
                    }
                }

                // 层 2：桌面端左侧边缘悬停露头 & 单击展开侧栏
                if (!isPhone && expandX.value < 0.08f) {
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
                        if (isMultiPage) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ExpressiveDetailThumbnailStrip(
                                    pageUrls = urls,
                                    activePageIndex = activePageIndex,
                                    settings = settings,
                                    onSelectPage = onSelectPage,
                                    modifier = Modifier.weight(1f)
                                )
                                FilledTonalButton(
                                    onClick = { restoreToFull() },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = colorScheme.primaryContainer,
                                        contentColor = colorScheme.onPrimaryContainer
                                    ),
                                    modifier = Modifier.height(40.dp)
                                ) {
                                    Text("展图", style = typography.labelMedium)
                                }
                            }
                        } else {
                            Surface(
                                onClick = { restoreToFull() },
                                shape = CircleShape,
                                color = colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.24f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                    ) {
                                        PtiloAsyncImage(
                                            url = urls.first(),
                                            settings = settings,
                                            contentDescription = illust.title,
                                            contentScale = ContentScale.Crop,
                                            placeholderUrl = illust.previewUrl,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = illust.title.ifBlank { "无题" },
                                            style = typography.titleSmallEmphasized,
                                            color = colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${illust.authorName.ifBlank { "画师 #${illust.authorId}" }} · 点击恢复原图",
                                            style = typography.labelSmall,
                                            color = colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = colorScheme.primaryContainer,
                                        contentColor = colorScheme.onPrimaryContainer
                                    ) {
                                        Text(
                                            text = "恢复",
                                            style = typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 层 4：Y 轴底部信息面板（初见即利用剩余空间展示，上滑/下拉翻折连续扩张）
                if (geom.bottomPanelRect.height > 2f) {
                    val panelH = geom.bottomPanelRect.height.dp
                    val panelW = geom.bottomPanelRect.width.dp
                    val panelCorner by animateDpAsState(
                        targetValue = if (geom.stage == ImagePresentationStage.THUMBNAIL) 24.dp else 28.dp,
                        animationSpec = motionScheme.fastSpatialSpec(),
                        label = "spatial_bottom_corner"
                    )
                    Surface(
                        shape = RoundedCornerShape(topStart = panelCorner, topEnd = panelCorner),
                        color = colorScheme.surfaceContainerLow,
                        tonalElevation = 3.dp,
                        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.20f)),
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    x = (geom.bottomPanelRect.left * density.density).roundToInt(),
                                    y = (geom.bottomPanelRect.top * density.density).roundToInt()
                                )
                            }
                            .size(width = panelW, height = panelH)
                            .hoverable(bottomResidualInteraction)
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            // 顶部极简握把 + 交互提示（底部区域支持右滑开侧栏、上滑展开更多）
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
                                    text = if (geom.showUnifiedCollapsePill) "下滑收起 ⌄" else "上滑更多 ⌃",
                                    style = typography.labelSmall,
                                    color = colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                    modifier = Modifier.clickable {
                                        if (geom.showUnifiedCollapsePill) restoreToFull() else toggleFlipToThumbnail()
                                    }
                                )
                            }

                            // 多图未翻折时，缩略图条紧凑嵌在底部信息区顶部，不再浪费屏幕空间
                            if (isMultiPage && geom.thumbnailDockAlpha < 0.45f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 2.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    ExpressiveDetailThumbnailStrip(
                                        pageUrls = urls,
                                        activePageIndex = activePageIndex,
                                        settings = settings,
                                        onSelectPage = onSelectPage
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .verticalScroll(bottomScrollState)
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                SpatialActionAndHeroBlock(
                                    illust = illust,
                                    bookmarked = bookmarked,
                                    isWatchLater = isWatchLater,
                                    resolvedSeries = resolvedSeries,
                                    settings = settings,
                                    spotlightContext = spotlightContext,
                                    showCompactHeader = geom.stage != ImagePresentationStage.THUMBNAIL || isMultiPage,
                                    onOpenArtist = onOpenArtist,
                                    onOpenSeries = onOpenSeries,
                                    onBookmark = onBookmark,
                                    onDownload = onDownload,
                                    onUpdateSettings = onUpdateSettings,
                                    onOpenFileWithProgram = onOpenFileWithProgram,
                                    onMessage = onMessage
                                )

                                if (flipProgress.value > 0.35f) {
                                    PtiloSelectionContainer {
                                        InspectorCommentStrip(comments, commentsStatus, settings, onOpenComments)
                                    }
                                    PtiloSelectionContainer {
                                        InspectorTagsModule(illust, detailTags, onTagClick, initialExpanded = true)
                                    }
                                } else {
                                    PtiloSelectionContainer {
                                        InspectorTagsModule(illust, detailTags, onTagClick, initialExpanded = true)
                                    }
                                    PtiloSelectionContainer {
                                        InspectorCommentStrip(comments, commentsStatus, settings, onOpenComments)
                                    }
                                }

                                if (expandX.value < 0.25f) {
                                    PtiloDisableSelection {
                                        InspectorRelatedPreview(
                                            items = relatedItems,
                                            status = relatedStatus,
                                            settings = settings,
                                            availableHeight = 116.dp,
                                            onSelect = onSelectRelated,
                                            onRetry = onRetryRelated,
                                            showTitle = true
                                        )
                                    }
                                    SpatialMetadataCard(illust = illust, detailCaption = detailCaption)
                                }
                                Spacer(Modifier.height(52.dp))
                            }
                        }
                    }
                }

                // 层 5：X 轴独立侧边面板（窄屏展开直接铺满全宽并将图片缩略图融进顶部，零黑边）
                if (geom.sidePanelRect.width > 2f) {
                    val sideW = geom.sidePanelRect.width.dp
                    val sideH = geom.sidePanelRect.height.dp
                    Surface(
                        shape = if (isCompact && expandX.value > 0.85f) RoundedCornerShape(0.dp) else RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp),
                        color = colorScheme.surfaceContainerLow,
                        tonalElevation = 5.dp,
                        border = if (isCompact && expandX.value > 0.85f) null else BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.22f)),
                        modifier = Modifier
                            .offset { IntOffset(x = 0, y = 0) }
                            .size(width = sideW, height = sideH)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(sideScrollState)
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "作者与属性",
                                    style = typography.titleSmallEmphasized,
                                    color = colorScheme.onSurface
                                )
                                FilledTonalIconButton(
                                    onClick = { scope.launch { expandX.animateTo(0f, spatialSpec) } },
                                    shapes = IconButtonDefaults.shapes(),
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        painterResource(Res.drawable.arrow_back),
                                        contentDescription = "收起侧栏",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }

                            // 窄屏右滑展开时，图片直接变成缩略图条融进侧栏顶部，不单独站在黑边里
                            if (geom.thumbnailMergedIntoSidePanel && geom.thumbnailDockAlpha > 0.05f) {
                                Box(modifier = Modifier.fillMaxWidth().alpha(geom.thumbnailDockAlpha)) {
                                    if (isMultiPage) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            ExpressiveDetailThumbnailStrip(
                                                pageUrls = urls,
                                                activePageIndex = activePageIndex,
                                                settings = settings,
                                                onSelectPage = onSelectPage,
                                                modifier = Modifier.weight(1f)
                                            )
                                            FilledTonalButton(
                                                onClick = { restoreToFull() },
                                                shape = CircleShape,
                                                colors = ButtonDefaults.filledTonalButtonColors(
                                                    containerColor = colorScheme.primaryContainer,
                                                    contentColor = colorScheme.onPrimaryContainer
                                                ),
                                                modifier = Modifier.height(40.dp)
                                            ) {
                                                Text("展图", style = typography.labelMedium)
                                            }
                                        }
                                    } else {
                                        Surface(
                                            onClick = { restoreToFull() },
                                            shape = CircleShape,
                                            color = colorScheme.surfaceContainer,
                                            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.24f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Box(modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp))) {
                                                    PtiloAsyncImage(
                                                        url = urls.first(),
                                                        settings = settings,
                                                        contentDescription = illust.title,
                                                        contentScale = ContentScale.Crop,
                                                        placeholderUrl = illust.previewUrl,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = illust.title.ifBlank { "无题" },
                                                        style = typography.titleSmallEmphasized,
                                                        color = colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = "点击恢复原图",
                                                        style = typography.labelSmall,
                                                        color = colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                Surface(
                                                    shape = CircleShape,
                                                    color = colorScheme.primaryContainer,
                                                    contentColor = colorScheme.onPrimaryContainer
                                                ) {
                                                    Text(
                                                        text = "恢复",
                                                        style = typography.labelSmall,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            SpatialActionAndHeroBlock(
                                illust = illust,
                                bookmarked = bookmarked,
                                isWatchLater = isWatchLater,
                                resolvedSeries = resolvedSeries,
                                settings = settings,
                                spotlightContext = spotlightContext,
                                showCompactHeader = true,
                                onOpenArtist = onOpenArtist,
                                onOpenSeries = onOpenSeries,
                                onBookmark = onBookmark,
                                onDownload = onDownload,
                                onUpdateSettings = onUpdateSettings,
                                onOpenFileWithProgram = onOpenFileWithProgram,
                                onMessage = onMessage
                            )

                            PtiloDisableSelection {
                                InspectorRelatedPreview(
                                    items = relatedItems,
                                    status = relatedStatus,
                                    settings = settings,
                                    availableHeight = 116.dp,
                                    onSelect = onSelectRelated,
                                    onRetry = onRetryRelated,
                                    showTitle = true
                                )
                            }

                            SpatialMetadataCard(illust = illust, detailCaption = detailCaption)
                            Spacer(Modifier.height(48.dp))
                        }
                    }
                }

                // 层 6：底部居中唯一一颗 Material 3 Expressive 浮动收起胶囊（绝不挡中右侧文字，也不会出现两个收起）
                // 用 graphicsLayer 的 alpha/scale 动画代替 AnimatedVisibility：本文件处于 ColumnScope 嵌套内，
                // AnimatedVisibility 在 Kotlin 2.4 下会被解析成 ColumnScope 扩展并触发作用域冲突。
                val collapsePillAlpha by animateFloatAsState(
                    targetValue = if (geom.showUnifiedCollapsePill) 1f else 0f,
                    animationSpec = motionScheme.fastEffectsSpec(),
                    label = "collapsePillAlpha"
                )
                val collapsePillScale by animateFloatAsState(
                    targetValue = if (geom.showUnifiedCollapsePill) 1f else 0.88f,
                    animationSpec = motionScheme.fastSpatialSpec(),
                    label = "collapsePillScale"
                )
                if (collapsePillAlpha > 0.01f) {
                    Surface(
                        onClick = { restoreToFull() },
                        shape = CircleShape,
                        color = colorScheme.primaryContainer,
                        contentColor = colorScheme.onPrimaryContainer,
                        tonalElevation = 6.dp,
                        shadowElevation = 6.dp,
                        border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.24f)),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 16.dp)
                            .graphicsLayer {
                                alpha = collapsePillAlpha
                                scaleX = collapsePillScale
                                scaleY = collapsePillScale
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                painterResource(Res.drawable.arrow_down),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Text("回到原图", style = typography.labelLarge)
                        }
                    }
                }

                // 层 7：仅桌面端右上角极简控制（无实体标题栏，手机端零遮挡）
                if (!isPhone) {
                    PtiloDisableSelection {
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            DetailStyleSwitcher(
                                presentationStyle = presentationStyle,
                                sidebarSide = sidebarSide,
                                onChangeStyle = onChangeStyle
                            )
                            FilledTonalIconButton(
                                onClick = onClose,
                                shapes = IconButtonDefaults.shapes(),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = Color.Black.copy(alpha = 0.44f),
                                    contentColor = Color.White
                                ),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    painterResource(Res.drawable.clear),
                                    contentDescription = "关闭",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
        LocalDetailSpotlightToolbarBar.current?.invoke()
    }
}
