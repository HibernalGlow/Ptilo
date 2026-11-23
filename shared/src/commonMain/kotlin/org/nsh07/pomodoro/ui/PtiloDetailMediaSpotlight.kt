package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.math.min

/**
 * 详情页大图弹开（Spotlight）时，其他组件被推向的边缘方向。
 */
internal enum class DetailSpotlightEdge {
    /** 水平双栏布局：将右侧信息栏推向右侧边缘，保留可点击回弹的露边条 */
    END,
    /** 纵向堆叠布局：将下方信息区推向底部边缘，保留可点击回弹的露边条 */
    BOTTOM
}

internal data class DetailSpotlightMetrics(
    /** 被推到边缘的辅助组件保留宽度或高度（dp），始终 > 0 以确保组件不消失、图片不占满 */
    val edgePeekDp: Float,
    /** 弹开态下主图容器的目标尺寸（END 对应宽度，BOTTOM 对应高度，单位 dp） */
    val expandedMediaSizeDp: Float
)

/**
 * 计算图片详情页「悬停/默认弹开」时的安全几何尺寸：
 * - 始终保留边缘露边带（`edgePeekDp`），保证其他组件不会完全消失、主图不会占满 100%；
 * - 纵向布局按原图比例（`imageAspectRatio`）计算自然铺满全宽后的高度，不拉出无意义的巨幅黑边，
 *   同时不超过 `containerHeightDp - edgePeekDp - gapDp` 的上限。
 */
internal fun computeDetailSpotlightMetrics(
    containerWidthDp: Float,
    containerHeightDp: Float,
    imageAspectRatio: Float,
    normalMediaSizeDp: Float,
    edge: DetailSpotlightEdge,
    gapDp: Float = 8f
): DetailSpotlightMetrics {
    val safeW = containerWidthDp.coerceAtLeast(180f)
    val safeH = containerHeightDp.coerceAtLeast(180f)
    val ratio = imageAspectRatio.coerceIn(0.32f, 2.8f)
    val safeGap = gapDp.coerceAtLeast(0f)

    return when (edge) {
        DetailSpotlightEdge.END -> {
            val maxPeek = (safeW * 0.24f).coerceAtLeast(48f)
            val edgePeek = (safeW * 0.09f).coerceIn(56f, 76f).coerceAtMost(maxPeek)
            val maxExpandedW = (safeW - edgePeek - safeGap).coerceAtLeast(1f)
            // 横向布局的高度已经受容器限制，图片能安全占用的最大宽度必须先按原图比例反算。
            // 这样竖图在当前高度已经够用时不会继续把容器无脑撑宽，也不会因超出可视区域而被裁切。
            val naturalFitW = safeH * ratio
            val currentW = normalMediaSizeDp.coerceIn(min(120f, maxExpandedW), maxExpandedW)
            val targetW = max(currentW, min(maxExpandedW, naturalFitW))
            DetailSpotlightMetrics(
                edgePeekDp = edgePeek,
                expandedMediaSizeDp = targetW
            )
        }
        DetailSpotlightEdge.BOTTOM -> {
            val maxPeek = (safeH * 0.22f).coerceAtLeast(48f)
            val edgePeek = (safeH * 0.085f).coerceIn(52f, 68f).coerceAtMost(maxPeek)
            val maxExpandedH = (safeH - edgePeek - safeGap).coerceAtLeast(1f)
            val naturalFullWidthH = safeW / ratio
            val targetH = max(
                normalMediaSizeDp.coerceAtMost(maxExpandedH),
                min(maxExpandedH, naturalFullWidthH)
            ).coerceIn(120f.coerceAtMost(maxExpandedH), maxExpandedH)
            DetailSpotlightMetrics(
                edgePeekDp = edgePeek,
                expandedMediaSizeDp = targetH
            )
        }
    }
}

internal fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction.coerceIn(0f, 1f)

/**
 * 图片详情页悬停弹开状态机：
 * - 鼠标悬停在图片上时，经轻微防抖后平滑弹开按比例放大，将其他组件推向边缘；
 * - 开启「默认弹开」时，打开作品或切换作品即处于弹开形态；
 * - 点击被推到边缘的区域即可立即回弹至标准详情布局；
 * - 非锁定态下鼠标移离图片区域后经短暂缓冲自动平滑恢复。
 */
@Stable
internal class DetailMediaSpotlightState(
    initialExpanded: Boolean
) {
    var expanded by mutableStateOf(initialExpanded)
        private set
    var pinnedOpen by mutableStateOf(initialExpanded)
        private set
    var mediaHovered by mutableStateOf(false)
        internal set
    var toolbarHovered by mutableStateOf(false)
        internal set
    internal var armedForLeaveRestore by mutableStateOf(false)
    val anyHovered: Boolean get() = mediaHovered || toolbarHovered

    fun expandFromGesture() {
        expanded = true
        pinnedOpen = true
    }

    fun collapseFromEdge() {
        expanded = false
        pinnedOpen = false
        armedForLeaveRestore = false
    }

    fun syncDefaultExpanded(enabled: Boolean) {
        expanded = enabled
        pinnedOpen = enabled
        armedForLeaveRestore = false
    }

    internal fun setExpandedFromHover(next: Boolean) {
        expanded = next
    }
}

internal val org.ptilo.core.domain.ArtworkDetailSettings.currentSpotlightProfile:
    org.ptilo.core.domain.DetailSpotlightProfile
    get() = spotlightProfile(ptiloDockPlatform)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun rememberDetailMediaSpotlightState(
    artworkKey: Any?,
    defaultExpanded: Boolean,
    hoverToRestore: Boolean = false,
    hoverRestoreDelayMs: Int = 450,
    isPhone: Boolean = false,
    seamlessExit: Boolean = false
): DetailMediaSpotlightState {
    val state = remember(artworkKey) { DetailMediaSpotlightState(initialExpanded = defaultExpanded) }
    val effectiveHoverToRestore = hoverToRestore && !isPhone && !seamlessExit
    val safeLeaveDelayMs = if (effectiveHoverToRestore) {
        hoverRestoreDelayMs.coerceIn(200, 1200).toLong()
    } else {
        140L
    }

    LaunchedEffect(
        state.mediaHovered,
        state.toolbarHovered,
        state.pinnedOpen,
        effectiveHoverToRestore,
        safeLeaveDelayMs,
        seamlessExit
    ) {
        if (state.anyHovered) {
            state.armedForLeaveRestore = true
            if (!state.expanded && state.mediaHovered) {
                delay(85L)
                if (state.mediaHovered) state.setExpandedFromHover(true)
            }
        } else if (state.expanded && !seamlessExit) {
            val shouldAutoCollapseOnLeave =
                !state.pinnedOpen || (effectiveHoverToRestore && state.armedForLeaveRestore)
            if (shouldAutoCollapseOnLeave) {
                delay(safeLeaveDelayMs)
                if (!state.anyHovered) {
                    if (effectiveHoverToRestore) {
                        state.collapseFromEdge()
                    } else if (!state.pinnedOpen) {
                        state.setExpandedFromHover(false)
                    }
                }
            }
        }
    }

    return state
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun animateSpotlightProgress(state: DetailMediaSpotlightState): Float {
    val progress by animateFloatAsState(
        targetValue = if (state.expanded) 1f else 0f,
        animationSpec = motionScheme.defaultSpatialSpec(),
        label = "detail_media_spotlight_progress"
    )
    return progress.coerceIn(0f, 1f)
}

/**
 * 为图片容器附加跨平台悬停监听，驱动 [DetailMediaSpotlightState]。
 */
@Composable
internal fun Modifier.detailSpotlightHoverTarget(
    state: DetailMediaSpotlightState,
    enabled: Boolean = true,
    enableSwipeToExpand: Boolean = false
): Modifier {
    if (!enabled) return this
    val interactionSource = remember(state) { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    LaunchedEffect(hovered) {
        state.mediaHovered = hovered
    }
    val pointerPresenceModifier = Modifier.pointerInput(state) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.changes.any { it.type == PointerType.Mouse }) {
                    when (event.type) {
                        PointerEventType.Enter, PointerEventType.Move, PointerEventType.Press -> {
                            state.mediaHovered = true
                        }
                        PointerEventType.Exit -> {
                            state.mediaHovered = false
                        }
                    }
                }
            }
        }
    }
    val swipeThresholdPx = with(LocalDensity.current) { 36.dp.toPx() }
    val swipeModifier = if (enableSwipeToExpand && !state.expanded) {
        Modifier.pointerInput(state, swipeThresholdPx) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                var totalX = 0f
                var totalY = 0f
                var directionLocked = false
                var isVerticalDownDrag = false

                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break

                    val delta = change.positionChange()
                    totalX += delta.x
                    totalY += delta.y

                    if (!directionLocked) {
                        val absX = kotlin.math.abs(totalX)
                        val absY = kotlin.math.abs(totalY)
                        val touchSlop = viewConfiguration.touchSlop
                        // 当位移超过 touchSlop 时，严格仲裁手势主方向
                        if (absX >= touchSlop || absY >= touchSlop) {
                            directionLocked = true
                            // 仅在明确向下拖拽且纵向位移明显主导（纵向超过横向的 1.5 倍）时才确认为弹开手势
                            if (totalY > 0f && absY > absX * 1.5f) {
                                isVerticalDownDrag = true
                            } else {
                                // 一旦检测为横向滑动或向上滑动，立即放弃拦截，将所有事件无阻让渡给横向轮播或普通滚动
                                break
                            }
                        }
                    }

                    if (isVerticalDownDrag) {
                        if (totalY >= swipeThresholdPx) {
                            change.consume()
                            state.expandFromGesture()
                            break
                        }
                    }
                }
            }
        }
    } else {
        Modifier
    }
    return this
        .hoverable(interactionSource = interactionSource)
        .then(pointerPresenceModifier)
        .then(swipeModifier)
}

@Composable
internal fun Modifier.detailSpotlightToolbarHoverKeeper(
    state: DetailMediaSpotlightState
): Modifier {
    val interactionSource = remember(state) { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    LaunchedEffect(hovered) {
        state.toolbarHovered = hovered
    }
    val pointerPresenceModifier = Modifier.pointerInput(state) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.changes.any { it.type == PointerType.Mouse }) {
                    when (event.type) {
                        PointerEventType.Enter, PointerEventType.Move, PointerEventType.Press -> {
                            state.toolbarHovered = true
                        }
                        PointerEventType.Exit -> {
                            state.toolbarHovered = false
                        }
                    }
                }
            }
        }
    }
    return this
        .hoverable(interactionSource = interactionSource)
        .then(pointerPresenceModifier)
}

/**
 * 覆盖在被推到边缘的组件区域上的回弹交互层：
 * - 底层真实组件仍保持柔和可见（不消失），确保视觉连续性；
 * - 桌面端「悬停恢复」热区严格收敛在恢复胶囊本身，且在工具条悬停时自动抑制，避免经过路径误触；
 * - 移动端改为滑动恢复（底边上滑 / 右边左滑）并伴随实时进度填充，点击仍可立即恢复。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DetailSpotlightEdgeOverlay(
    progress: Float,
    edge: DetailSpotlightEdge,
    onCollapse: () -> Unit,
    hoverToRestore: Boolean = false,
    hoverRestoreDelayMs: Int = 450,
    isPhone: Boolean = false,
    suppressHover: Boolean = false,
    seamlessExit: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (progress <= 0.08f) return
    if (seamlessExit) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .pointerInput(onCollapse) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.type == PointerEventType.Scroll || event.type == PointerEventType.Press) {
                                onCollapse()
                            }
                        }
                    }
                }
        )
        return
    }
    val motion = motionScheme
    val clickInteraction = remember { MutableInteractionSource() }
    val hovered by clickInteraction.collectIsHoveredAsState()
    val effectiveHoverRestore = hoverToRestore && !isPhone && !suppressHover
    val safeDelayMs = hoverRestoreDelayMs.coerceIn(200, 1200)
    val hoverFill = remember { Animatable(0f) }
    var swipeProgress by remember { mutableFloatStateOf(0f) }
    val swipeThresholdPx = with(LocalDensity.current) { 32.dp.toPx() }
    LaunchedEffect(hovered, effectiveHoverRestore, safeDelayMs) {
        if (effectiveHoverRestore && hovered) {
            hoverFill.snapTo(0f)
            hoverFill.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = safeDelayMs, easing = LinearEasing)
            )
            if (hoverFill.value >= 0.99f) {
                onCollapse()
            }
        } else {
            hoverFill.animateTo(0f, animationSpec = motion.fastEffectsSpec())
        }
    }
    val visualFill = max(hoverFill.value, swipeProgress).coerceIn(0f, 1f)
    val overlayAlpha = ((progress - 0.08f) / 0.92f).coerceIn(0f, 1f)
    val pillColor by animateColorAsState(
        targetValue = if (hovered && !isPhone && !effectiveHoverRestore) colorScheme.primaryContainer else colorScheme.surfaceContainerHighest.copy(alpha = 0.92f),
        animationSpec = motion.fastEffectsSpec(),
        label = "spotlight_edge_pill_bg"
    )
    val pillContent by animateColorAsState(
        targetValue = if ((hovered && !isPhone) || visualFill > 0.35f) colorScheme.onPrimaryContainer else colorScheme.onSurface,
        animationSpec = motion.fastEffectsSpec(),
        label = "spotlight_edge_pill_fg"
    )
    val fillColor = colorScheme.primaryContainer
    val scrimBrush = when (edge) {
        DetailSpotlightEdge.END -> Brush.horizontalGradient(
            listOf(
                colorScheme.surfaceContainerLow.copy(alpha = 0.84f * overlayAlpha),
                colorScheme.surfaceContainerLow.copy(alpha = 0.52f * overlayAlpha)
            )
        )
        DetailSpotlightEdge.BOTTOM -> Brush.verticalGradient(
            listOf(
                colorScheme.surfaceContainerLow.copy(alpha = 0.86f * overlayAlpha),
                colorScheme.surfaceContainerLow.copy(alpha = 0.56f * overlayAlpha)
            )
        )
    }
    val swipeModifier = if (isPhone) {
        Modifier.pointerInput(edge, swipeThresholdPx) {
            var dragged = 0f
            var triggered = false
            if (edge == DetailSpotlightEdge.BOTTOM) {
                detectVerticalDragGestures(
                    onDragStart = { dragged = 0f; triggered = false; swipeProgress = 0f },
                    onDragEnd = { dragged = 0f; swipeProgress = 0f },
                    onDragCancel = { dragged = 0f; swipeProgress = 0f }
                ) { _, dragAmount ->
                    if (!triggered) {
                        dragged = (dragged - dragAmount).coerceAtLeast(0f)
                        swipeProgress = (dragged / swipeThresholdPx).coerceIn(0f, 1f)
                        if (dragged >= swipeThresholdPx) {
                            triggered = true
                            swipeProgress = 0f
                            onCollapse()
                        }
                    }
                }
            } else {
                detectHorizontalDragGestures(
                    onDragStart = { dragged = 0f; triggered = false; swipeProgress = 0f },
                    onDragEnd = { dragged = 0f; swipeProgress = 0f },
                    onDragCancel = { dragged = 0f; swipeProgress = 0f }
                ) { _, dragAmount ->
                    if (!triggered) {
                        dragged = (dragged - dragAmount).coerceAtLeast(0f)
                        swipeProgress = (dragged / swipeThresholdPx).coerceIn(0f, 1f)
                        if (dragged >= swipeThresholdPx) {
                            triggered = true
                            swipeProgress = 0f
                            onCollapse()
                        }
                    }
                }
            }
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(scrimBrush)
            .then(swipeModifier)
            .clickable(
                interactionSource = clickInteraction,
                indication = null,
                role = Role.Button,
                onClickLabel = "恢复详情面板"
            ) { onCollapse() }
            .semantics {
                contentDescription = if (isPhone) {
                    if (edge == DetailSpotlightEdge.END) "左滑或点击边缘区域恢复标准详情布局" else "上滑或点击边缘区域恢复标准详情布局"
                } else {
                    "点击边缘区域恢复标准详情布局"
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = CircleShape,
            color = pillColor,
            contentColor = pillContent,
            tonalElevation = 4.dp,
            modifier = Modifier
                .alpha(overlayAlpha)
                .padding(6.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                if ((effectiveHoverRestore || isPhone) && visualFill > 0.01f) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val frac = visualFill.coerceIn(0f, 1f)
                        if (edge == DetailSpotlightEdge.END) {
                            val fillH = size.height * frac
                            drawRect(
                                color = fillColor,
                                topLeft = Offset(0f, size.height - fillH),
                                size = androidx.compose.ui.geometry.Size(size.width, fillH)
                            )
                        } else {
                            drawRect(
                                color = fillColor,
                                topLeft = Offset.Zero,
                                size = androidx.compose.ui.geometry.Size(size.width * frac, size.height)
                            )
                        }
                    }
                }
                if (edge == DetailSpotlightEdge.END) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = pillContent.copy(alpha = 0.42f),
                            modifier = Modifier.width(3.dp).height(18.dp)
                        ) {}
                        Text(if (isPhone) "左滑" else "详情", style = typography.labelSmall)
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = pillContent.copy(alpha = 0.42f),
                            modifier = Modifier.width(18.dp).height(3.dp)
                        ) {}
                        Text(
                            text = when {
                                isPhone -> "上滑或点击恢复详情"
                                effectiveHoverRestore -> "悬停或移出恢复详情"
                                else -> "点击恢复详情"
                            },
                            style = typography.labelSmall
                        )
                    }
                }
            }
        }
    }
}

/**
 * 弹开态专属全宽多图切换器：
 * 取消 84% 露边留白，让当前页占满 100% 画幅；
 * 左右边缘热区支持悬停高亮与直接点击切页，中间点击打开全屏查看器，底部悬浮紧凑页码条。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DetailSpotlightFullWidthPager(
    pageCount: Int,
    activePageIndex: Int,
    onSelectPage: (Int) -> Unit,
    onOpenViewer: (Int) -> Unit,
    modifier: Modifier = Modifier,
    pageContent: @Composable (index: Int, modifier: Modifier) -> Unit
) {
    val motion = motionScheme
    val scope = rememberCoroutineScope()
    val safeCount = pageCount.coerceAtLeast(1)
    val safeIndex = activePageIndex.coerceIn(0, safeCount - 1)
    val pagerState = rememberPagerState(initialPage = safeIndex) { safeCount }

    LaunchedEffect(safeIndex) {
        if (pagerState.currentPage != safeIndex && !pagerState.isScrollInProgress) {
            pagerState.scrollToPage(safeIndex)
        }
    }

    LaunchedEffect(pagerState.settledPage) {
        if (pagerState.settledPage != safeIndex) {
            onSelectPage(pagerState.settledPage)
        }
    }

    val canPrev = safeIndex > 0
    val canNext = safeIndex < safeCount - 1
    val leftInteraction = remember { MutableInteractionSource() }
    val rightInteraction = remember { MutableInteractionSource() }
    val leftHovered by leftInteraction.collectIsHoveredAsState()
    val rightHovered by rightInteraction.collectIsHoveredAsState()

    Box(modifier = modifier) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { pageIdx ->
            pageContent(pageIdx, Modifier.fillMaxSize())
        }

        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(0.24f)
                    .fillMaxSize()
                    .hoverable(leftInteraction)
                    .clickable(
                        interactionSource = leftInteraction,
                        indication = null,
                        enabled = canPrev,
                        role = Role.Button,
                        onClickLabel = "上一页"
                    ) {
                        val target = (safeIndex - 1).coerceAtLeast(0)
                        scope.launch {
                            pagerState.animateScrollToPage(
                                page = target,
                                animationSpec = motion.defaultSpatialSpec()
                            )
                        }
                        onSelectPage(target)
                    },
                contentAlignment = Alignment.CenterStart
            ) {
                if (canPrev) {
                    val alpha by animateFloatAsState(
                        targetValue = if (leftHovered) 0.94f else 0.34f,
                        animationSpec = motionScheme.fastEffectsSpec(),
                        label = "spotlight_prev_alpha"
                    )
                    Surface(
                        shape = CircleShape,
                        color = if (leftHovered) colorScheme.primaryContainer else Color.Black.copy(alpha = 0.42f),
                        contentColor = if (leftHovered) colorScheme.onPrimaryContainer else Color.White,
                        modifier = Modifier.padding(start = 6.dp).size(32.dp).alpha(alpha)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            ExpressiveEdgeChevronIcon(pointRight = false, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
            Box(
                modifier = Modifier
                    .weight(0.52f)
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClickLabel = "查看大图"
                    ) { onOpenViewer(safeIndex) }
            )
            Box(
                modifier = Modifier
                    .weight(0.24f)
                    .fillMaxSize()
                    .hoverable(rightInteraction)
                    .clickable(
                        interactionSource = rightInteraction,
                        indication = null,
                        enabled = canNext,
                        role = Role.Button,
                        onClickLabel = "下一页"
                    ) {
                        val target = (safeIndex + 1).coerceAtMost(safeCount - 1)
                        scope.launch {
                            pagerState.animateScrollToPage(
                                page = target,
                                animationSpec = motion.defaultSpatialSpec()
                            )
                        }
                        onSelectPage(target)
                    },
                contentAlignment = Alignment.CenterEnd
            ) {
                if (canNext) {
                    val alpha by animateFloatAsState(
                        targetValue = if (rightHovered) 0.94f else 0.34f,
                        animationSpec = motionScheme.fastEffectsSpec(),
                        label = "spotlight_next_alpha"
                    )
                    Surface(
                        shape = CircleShape,
                        color = if (rightHovered) colorScheme.primaryContainer else Color.Black.copy(alpha = 0.42f),
                        contentColor = if (rightHovered) colorScheme.onPrimaryContainer else Color.White,
                        modifier = Modifier.padding(end = 6.dp).size(32.dp).alpha(alpha)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            ExpressiveEdgeChevronIcon(pointRight = true, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        val toolbarAtBottom = LocalDetailSpotlightToolbarAtBottom.current
        Surface(
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.52f),
            contentColor = Color.White,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (toolbarAtBottom) 52.dp else 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text("${safeIndex + 1} / $safeCount", style = typography.labelSmall)
                if (safeCount <= 8) {
                    repeat(safeCount) { idx ->
                        Surface(
                            onClick = { onSelectPage(idx) },
                            shape = CircleShape,
                            color = if (idx == safeIndex) colorScheme.primaryContainer else Color.White.copy(alpha = 0.45f),
                            modifier = Modifier.size(if (idx == safeIndex) 7.dp else 5.dp)
                        ) {}
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpressiveEdgeChevronIcon(
    pointRight: Boolean,
    modifier: Modifier = Modifier
) {
    val tint = androidx.compose.material3.LocalContentColor.current
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            if (pointRight) {
                moveTo(w * 0.36f, h * 0.22f)
                lineTo(w * 0.66f, h * 0.50f)
                lineTo(w * 0.36f, h * 0.78f)
            } else {
                moveTo(w * 0.64f, h * 0.22f)
                lineTo(w * 0.34f, h * 0.50f)
                lineTo(w * 0.64f, h * 0.78f)
            }
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(width = w * 0.16f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

/**
 * 详情页顶栏「默认弹开大图」开关胶囊：
 * 开启后打开任何作品详情页即自动处于按比例弹开形态，点击边缘区域即可回到标准布局。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DetailSpotlightDefaultToggleButton(
    defaultExpanded: Boolean,
    onToggleDefault: (Boolean) -> Unit,
    contextLabel: String? = null,
    onDarkOverlay: Boolean = false,
    compactIconOnly: Boolean = false,
    modifier: Modifier = Modifier
) {
    val motion = motionScheme
    val scenePrefix = contextLabel?.let { "当前场景（$it）" } ?: "当前场景"
    val cornerRadius by animateDpAsState(
        targetValue = if (defaultExpanded) 18.dp else 11.dp,
        animationSpec = motion.fastSpatialSpec(),
        label = "spotlight_toggle_corner"
    )
    val containerColor by animateColorAsState(
        targetValue = when {
            defaultExpanded -> colorScheme.primaryContainer
            onDarkOverlay -> Color.Black.copy(alpha = 0.44f)
            else -> colorScheme.surfaceContainerHigh
        },
        animationSpec = motion.fastEffectsSpec(),
        label = "spotlight_toggle_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            defaultExpanded -> colorScheme.onPrimaryContainer
            onDarkOverlay -> Color.White
            else -> colorScheme.onSurfaceVariant
        },
        animationSpec = motion.fastEffectsSpec(),
        label = "spotlight_toggle_fg"
    )

    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below),
        tooltip = {
            PlainTooltip {
                Text(
                    if (defaultExpanded) "${scenePrefix}已默认弹开大图：打开详情直接放大图片，点边缘可恢复"
                    else "${scenePrefix}未默认弹开：悬停图片可按比例放大，点击可为本场景开启默认弹开"
                )
            }
        },
        state = rememberTooltipState()
    ) {
        Surface(
            onClick = { onToggleDefault(!defaultExpanded) },
            shape = RoundedCornerShape(cornerRadius),
            color = containerColor,
            contentColor = contentColor,
            modifier = modifier
                .height(34.dp)
                .semantics {
                    contentDescription = if (defaultExpanded) "关闭${scenePrefix}默认弹开大图" else "开启${scenePrefix}默认弹开大图"
                }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(horizontal = if (compactIconOnly) 9.dp else 10.dp)
            ) {
                ExpressiveSpotlightExpandIcon(
                    color = contentColor,
                    expanded = defaultExpanded,
                    modifier = Modifier.size(16.dp)
                )
                if (!compactIconOnly) {
                    Text(
                        text = if (defaultExpanded) "默认弹开" else "弹开",
                        style = typography.labelMedium
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExpressiveSpotlightExpandIcon(
    color: Color,
    expanded: Boolean,
    modifier: Modifier = Modifier
) {
    val spread by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "spotlight_icon_spread"
    )
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val inset = lerpFloat(w * 0.20f, w * 0.11f, spread)
        val arm = w * 0.24f
        val stroke = Stroke(width = w * 0.13f, cap = StrokeCap.Round, join = StrokeJoin.Round)

        val corners = Path().apply {
            // Top-left
            moveTo(inset, inset + arm)
            lineTo(inset, inset)
            lineTo(inset + arm, inset)
            // Top-right
            moveTo(w - inset - arm, inset)
            lineTo(w - inset, inset)
            lineTo(w - inset, inset + arm)
            // Bottom-left
            moveTo(inset, h - inset - arm)
            lineTo(inset, h - inset)
            lineTo(inset + arm, h - inset)
            // Bottom-right
            moveTo(w - inset - arm, h - inset)
            lineTo(w - inset, h - inset)
            lineTo(w - inset, h - inset - arm)
        }
        drawPath(path = corners, color = color, style = stroke)

        val dotRadius = lerpFloat(w * 0.08f, w * 0.12f, spread)
        drawCircle(color = color, radius = dotRadius, center = Offset(w * 0.5f, h * 0.5f))
    }
}
