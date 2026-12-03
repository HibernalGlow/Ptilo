package org.nsh07.pomodoro.ui.spatial

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.Density
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * 空间自适应详情页触控手势修饰器：
 * - `Initial` 阶段仅处理已锁定的手势与需要抢占底层垂直滚动的纵向空间手势（`VERTICAL_Y` / `FLIP_FOLD`）；
 * - 横向滑动不在 `Initial` 阶段抢先拦截，改为在 `Main` 阶段（子组件处理之后）观察：
 *   若子级横向滚动组件（画师更多作品 `LazyRow`、相关推荐 `horizontalScroll`、多图轮播、缩略图条等）
 *   已消费事件，则本手势彻底让位给内部滑动，避免误触发右滑侧栏或左滑进入 Reader。
 */
internal fun Modifier.spatialAdaptiveTouchGestures(
    illustId: Long,
    isMultiPage: Boolean,
    pageCount: Int,
    canvasW: Float,
    canvasH: Float,
    isCompact: Boolean,
    isSideFirstLayout: Boolean,
    density: Density,
    scope: CoroutineScope,
    spatialSpec: AnimationSpec<Float>,
    fastSpatialSpec: AnimationSpec<Float>,
    expandX: Animatable<Float, AnimationVector1D>,
    expandY: Animatable<Float, AnimationVector1D>,
    flipProgress: Animatable<Float, AnimationVector1D>,
    viewerSwipeProgress: Animatable<Float, AnimationVector1D>,
    bottomScrollState: ScrollState,
    latestGeomProvider: () -> SpatialCanvasGeometry,
    latestPageIndexProvider: () -> Int,
    onPressOffset: (Offset) -> Unit,
    onOpenViewerAtPage: (Int) -> Unit
): Modifier = this.pointerInput(illustId, isMultiPage, canvasW, canvasH, isSideFirstLayout) {
    if (isSideFirstLayout) return@pointerInput
    val horizontalSlopDp = maxOf(9f, viewConfiguration.touchSlop / density.density + 2f)
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        onPressOffset(down.position)
        val latestGeom = latestGeomProvider()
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
        var childClaimedHorizontal = false
        var accumDx = 0f
        var accumDy = 0f
        var lastDy = 0f
        var lastDx = 0f

        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break
            val delta = change.positionChange()
            if (delta.x == 0f && delta.y == 0f) continue

            accumDx += delta.x
            accumDy += delta.y
            lastDx = delta.x
            lastDy = delta.y

            val currentGeom = latestGeomProvider()
            val currentPageIndex = latestPageIndexProvider()

            if (lock == SpatialAxisLock.NONE && !childClaimedHorizontal) {
                val draggingUp = accumDy < 0f
                val inOpenBottom = !startedAboveBottomPanel && (startExpandY > 0.85f || startFlip > 0.85f)
                val shouldLetBottomScroll = inOpenBottom &&
                    abs(accumDy) >= abs(accumDx) &&
                    (draggingUp || bottomScrollState.value > 0)
                val inOpenSide = currentGeom.sidePanelRect.width > 40f &&
                    startDpX <= currentGeom.sidePanelRect.right &&
                    startExpandX > 0.85f
                val shouldLetSideScroll = inOpenSide && abs(accumDy) >= abs(accumDx)

                if (!shouldLetBottomScroll && !shouldLetSideScroll) {
                    val verticalCandidate = SpatialAdaptiveEngine.resolveDirectionLock(
                        startRegion = startRegion,
                        dx = accumDx / density.density,
                        dy = accumDy / density.density,
                        isMultiPage = isMultiPage,
                        atFirstPage = currentPageIndex <= 0,
                        atLastPage = currentPageIndex >= (pageCount - 1).coerceAtLeast(0),
                        expandX = expandX.value,
                        expandY = expandY.value,
                        flipProgress = flipProgress.value,
                        startedAboveBottomPanel = startedAboveBottomPanel
                    )
                    if (verticalCandidate == SpatialAxisLock.VERTICAL_Y ||
                        verticalCandidate == SpatialAxisLock.FLIP_FOLD
                    ) {
                        lock = verticalCandidate
                    }
                }
            }

            if (lock != SpatialAxisLock.NONE) {
                change.consume()
            } else {
                val mainEvent = awaitPointerEvent(PointerEventPass.Main)
                val mainChange = mainEvent.changes.firstOrNull { it.id == down.id } ?: break
                if (!mainChange.pressed) break
                if (mainChange.isConsumed) {
                    childClaimedHorizontal = true
                } else if (!childClaimedHorizontal) {
                    val horizontalCandidate = SpatialAdaptiveEngine.resolveDirectionLock(
                        startRegion = startRegion,
                        dx = accumDx / density.density,
                        dy = accumDy / density.density,
                        isMultiPage = isMultiPage,
                        atFirstPage = currentPageIndex <= 0,
                        atLastPage = currentPageIndex >= (pageCount - 1).coerceAtLeast(0),
                        expandX = expandX.value,
                        expandY = expandY.value,
                        flipProgress = flipProgress.value,
                        startedAboveBottomPanel = startedAboveBottomPanel,
                        slop = horizontalSlopDp
                    )
                    if (horizontalCandidate == SpatialAxisLock.HORIZONTAL_X ||
                        horizontalCandidate == SpatialAxisLock.OPEN_VIEWER
                    ) {
                        lock = horizontalCandidate
                        mainChange.consume()
                    }
                }
            }

            if (lock != SpatialAxisLock.NONE) {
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
                val trigger = SpatialAdaptiveEngine.shouldTriggerOpenViewer(
                    viewerSwipeProgress.value,
                    (-lastDx / density.density) / 20f
                )
                scope.launch {
                    if (trigger) {
                        viewerSwipeProgress.snapTo(0f)
                        onOpenViewerAtPage(latestPageIndexProvider())
                    } else {
                        viewerSwipeProgress.animateTo(0f, fastSpatialSpec)
                    }
                }
            }
            SpatialAxisLock.NONE -> Unit
        }
    }
}
