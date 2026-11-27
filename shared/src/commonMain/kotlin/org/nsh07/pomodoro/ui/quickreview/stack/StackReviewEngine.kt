package org.nsh07.pomodoro.ui.quickreview.stack

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * PT 卡片栈回顾引擎公共入口：
 * 将堆叠刷卡（Collapsed）、跟手形变（Dragging）与多卡展开（Expanded）统一在同一空间内。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun <T> StackReviewEngine(
    state: StackReviewState<T>,
    modifier: Modifier = Modifier,
    canStartStackDrag: () -> Boolean = { true },
    emptyContent: @Composable () -> Unit = { DefaultEmptyStackContent() },
    cardContent: @Composable (item: StackReviewItem<T>, isExpanded: Boolean, isFocused: Boolean) -> Unit,
) {
    val density = LocalDensity.current
    val canDragState by rememberUpdatedState(canStartStackDrag)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("stack_review_engine")
    ) {
        val viewportHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val topPaddingDp = 12.dp
        val bottomPeekReserveDp = 36.dp
        val cardHeightDp = (maxHeight - topPaddingDp - bottomPeekReserveDp).coerceAtLeast(180.dp)
        val cardHeightPx = with(density) { cardHeightDp.toPx() }.coerceAtLeast(1f)

        LaunchedEffect(viewportHeightPx, cardHeightPx, state.config) {
            state.updateMetrics(viewportHeightPx = viewportHeightPx, cardHeightPx = cardHeightPx)
        }

        if (state.items.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                emptyContent()
            }
            return@BoxWithConstraints
        }

        if (state.phase == ReviewPhase.Expanded || state.phase == ReviewPhase.SettlingCollapse) {
            ExpandedCardsSpace(
                state = state,
                viewportHeightDp = maxHeight,
                cardContent = cardContent,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val dragModifier = Modifier.pointerInput(state, state.currentIndex) {
                val touchSlopPx = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!canDragState()) return@awaitEachGesture
                    val velocityTracker = VelocityTracker()
                    velocityTracker.addPosition(down.uptimeMillis, down.position)
                    var totalDx = 0f
                    var totalDy = 0f
                    var lockedVertical = false
                    var rejectedHorizontal = false

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            if (lockedVertical) {
                                val velocityY = velocityTracker.calculateVelocity().y
                                state.onDragEnd(velocityY)
                            }
                            break
                        }
                        val delta = change.positionChange()
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        if (!lockedVertical && !rejectedHorizontal) {
                            totalDx += delta.x
                            totalDy += delta.y
                            if (abs(totalDx) > touchSlopPx && abs(totalDx) > abs(totalDy) * 1.15f) {
                                // 水平主导手势让位给卡片内横向轮播或翻页
                                rejectedHorizontal = true
                            } else if (abs(totalDy) > touchSlopPx && abs(totalDy) >= abs(totalDx)) {
                                if (state.onDragStart()) {
                                    lockedVertical = true
                                    change.consume()
                                    state.onDragDelta(totalDy)
                                } else {
                                    break
                                }
                            }
                        } else if (lockedVertical) {
                            change.consume()
                            state.onDragDelta(delta.y)
                        }
                    }
                    if (lockedVertical && state.phase == ReviewPhase.Dragging) {
                        state.onDragCancel()
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(dragModifier)
                    .padding(top = topPaddingDp),
                contentAlignment = Alignment.TopCenter
            ) {
                val visibleCount = (state.config.visibleBackgroundCards + 1).coerceAtLeast(2)
                val endIndex = (state.currentIndex + visibleCount - 1).coerceAtMost(state.items.lastIndex)
                val visibleIndices = (state.currentIndex..endIndex).reversed()
                val progress = state.dragProgress
                val densityValue = density.density
                val cardShape = remember { RoundedCornerShape(24.dp) }

                visibleIndices.forEach { absoluteIndex ->
                    val relativeIndex = absoluteIndex - state.currentIndex
                    val item = state.items[absoluteIndex]
                    key(item.id) {
                        val geometry = StackGeometry.computeCardGeometry(
                            relativeIndex = relativeIndex,
                            dragDistancePx = state.dragOffsetPx,
                            progress = progress,
                            metrics = state.metrics,
                            config = state.config,
                            density = densityValue,
                            phase = state.phase
                        )
                        val isFocused = relativeIndex == 0

                        Surface(
                            shape = cardShape,
                            color = colorScheme.surfaceContainerLow,
                            shadowElevation = 0.dp,
                            border = BorderStroke(
                                width = if (isFocused) 1.dp else 0.75.dp,
                                color = colorScheme.outlineVariant.copy(alpha = if (isFocused) 0.55f else 0.30f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(cardHeightDp)
                                .zIndex((visibleCount - relativeIndex).toFloat())
                                .graphicsLayer {
                                    translationY = geometry.offsetY
                                    scaleX = geometry.scale
                                    scaleY = geometry.scale
                                    alpha = geometry.alpha
                                    rotationZ = geometry.rotationZ
                                    shape = cardShape
                                    clip = true
                                    shadowElevation = geometry.elevationDp * densityValue
                                }
                                .testTag("stack_card_${item.id}")
                        ) {
                            cardContent(item, false, isFocused)
                        }
                    }
                }

                // 拖拽过程实时阈值反馈胶囊（回弹 / 切下一张 / 展开多卡）
                AnimatedVisibility(
                    visible = state.phase == ReviewPhase.Dragging,
                    enter = fadeIn(motionScheme.fastEffectsSpec()),
                    exit = fadeOut(motionScheme.fastEffectsSpec()),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 10.dp)
                        .zIndex(20f)
                ) {
                    DragThresholdIndicatorPill(
                        progress = progress,
                        target = state.previewTarget,
                        hasNext = state.hasNext,
                        config = state.config
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun <T> ExpandedCardsSpace(
    state: StackReviewState<T>,
    viewportHeightDp: androidx.compose.ui.unit.Dp,
    cardContent: @Composable (item: StackReviewItem<T>, isExpanded: Boolean, isFocused: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val remainingItems = state.items.drop(state.currentIndex)
    val expandedCardHeight = (viewportHeightDp * state.config.expandedCardHeightFraction).coerceIn(156.dp, 360.dp)
    val spacing = state.config.expandedCardSpacingDp.dp
    val scaleFactor = StackGeometry.lerp(0.94f, 1f, state.expandProgress.coerceIn(0f, 1f))
    val alphaFactor = StackGeometry.lerp(0.85f, 1f, state.expandProgress.coerceIn(0f, 1f))

    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scaleFactor
                scaleY = scaleFactor
                alpha = alphaFactor
            }
            .testTag("stack_expanded_space"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 明确收起把手，避免强迫用户记忆反向手势
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = "多卡展开视图 · 剩余 ${remainingItems.size} 张",
                    style = typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "点击任意卡片即可聚焦并回到堆叠",
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            FilledTonalButton(
                onClick = { state.collapse() },
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                modifier = Modifier.testTag("stack_collapse_button")
            ) {
                Text("收起堆叠", style = typography.labelMedium, maxLines = 1, softWrap = false)
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing),
            contentPadding = PaddingValues(bottom = 12.dp)
        ) {
            itemsIndexed(remainingItems, key = { _, item -> item.id }) { idx, item ->
                val shape = RoundedCornerShape(24.dp)
                Surface(
                    shape = shape,
                    color = colorScheme.surfaceContainerLow,
                    shadowElevation = 4.dp,
                    border = BorderStroke(
                        width = if (idx == 0) 1.5.dp else 0.75.dp,
                        color = if (idx == 0) colorScheme.primary.copy(alpha = 0.65f) else colorScheme.outlineVariant.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(expandedCardHeight)
                        .clip(shape)
                        .clickable(role = Role.Button, onClickLabel = "聚焦此卡片") {
                            state.selectCardInExpanded(item.id)
                        }
                        .testTag("stack_expanded_card_${item.id}")
                ) {
                    cardContent(item, true, idx == 0)
                }
            }
        }
    }
}

@Composable
private fun DragThresholdIndicatorPill(
    progress: Float,
    target: SettleTarget,
    hasNext: Boolean,
    config: StackReviewConfig
) {
    val label = when {
        !hasNext -> "已是最后一张 · 松手回弹"
        target == SettleTarget.Expand -> "松手展开多卡 (${(progress * 100).roundToInt()}%)"
        target == SettleTarget.Switch -> "松手切换下一张 · 继续下拉展开"
        else -> "下拉切卡 (${(progress * 100).roundToInt()}%)"
    }
    val containerColor = when {
        !hasNext -> colorScheme.surfaceContainerHighest.copy(alpha = 0.94f)
        target == SettleTarget.Expand -> colorScheme.tertiaryContainer.copy(alpha = 0.96f)
        target == SettleTarget.Switch -> colorScheme.primaryContainer.copy(alpha = 0.96f)
        else -> colorScheme.surfaceContainerHighest.copy(alpha = 0.94f)
    }
    val contentColor = when {
        !hasNext -> colorScheme.onSurfaceVariant
        target == SettleTarget.Expand -> colorScheme.onTertiaryContainer
        target == SettleTarget.Switch -> colorScheme.onPrimaryContainer
        else -> colorScheme.onSurface
    }

    Surface(
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        shadowElevation = 4.dp,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(42.dp)
                    .height(5.dp)
                    .clip(CircleShape)
                    .background(contentColor.copy(alpha = 0.18f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.coerceIn(0.06f, 1f))
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(contentColor)
                )
            }
            Text(
                text = label,
                style = typography.labelSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${(config.switchThresholdFraction * 100).roundToInt()}/${(config.expandThresholdFraction * 100).roundToInt()}",
                style = typography.labelSmall,
                color = contentColor.copy(alpha = 0.72f),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun DefaultEmptyStackContent() {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = colorScheme.surfaceContainerHigh
    ) {
        Text(
            text = "当前回顾队列为空",
            style = typography.bodyMedium,
            color = colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)
        )
    }
}

@Preview(name = "StackReviewEngine · Light 360dp", widthDp = 360, heightDp = 460)
@Composable
private fun StackReviewEngineLightPreview() {
    val items = listOf(
        StackReviewItem("1", "晨雾与浮云" to listOf(Color(0xFF3E5C76), Color(0xFF748CAB))),
        StackReviewItem("2", "雨后霓虹街角" to listOf(Color(0xFF4A3B6E), Color(0xFF9D79BC))),
        StackReviewItem("3", "盛夏白昼海岸" to listOf(Color(0xFF2A6F7F), Color(0xFF68B0AB))),
    )
    TomatoTheme(darkTheme = false, dynamicColor = false) {
        val state = rememberStackReviewState(items = items)
        Surface(color = colorScheme.surface) {
            Box(Modifier.fillMaxSize().padding(14.dp)) {
                StackReviewEngine(state = state) { item, _, _ ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Brush.linearGradient(item.content.second))
                            .padding(18.dp),
                        contentAlignment = Alignment.BottomStart
                    ) {
                        Text(
                            text = item.content.first,
                            style = typography.titleLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Preview(name = "StackReviewEngine · Dark 360dp", widthDp = 360, heightDp = 460)
@Composable
private fun StackReviewEngineDarkPreview() {
    val items = listOf(
        StackReviewItem("1", "星海观测站" to listOf(Color(0xFF1D2D50), Color(0xFF133B5C))),
        StackReviewItem("2", "落日钟楼" to listOf(Color(0xFF6B2D5C), Color(0xFFF0386B))),
    )
    TomatoTheme(darkTheme = true, dynamicColor = false) {
        val state = rememberStackReviewState(items = items)
        Surface(color = colorScheme.surface) {
            Box(Modifier.fillMaxSize().padding(14.dp)) {
                StackReviewEngine(state = state) { item, _, _ ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Brush.linearGradient(item.content.second))
                            .padding(18.dp),
                        contentAlignment = Alignment.BottomStart
                    ) {
                        Text(
                            text = item.content.first,
                            style = typography.titleLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
