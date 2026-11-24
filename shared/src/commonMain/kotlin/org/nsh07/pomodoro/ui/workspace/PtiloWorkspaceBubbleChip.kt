package org.nsh07.pomodoro.ui.workspace

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.ptilo.core.domain.PtiloSettings

/**
 * 嵌入顶栏或底栏的紧凑工作区气泡入口：
 * - 去除外层多余椭圆/胶囊容器，直接呈现气泡自身的 Expressive 头像形状；
 * - 单个工作区时展示 1 个画师头像；多个工作区时展示最多 2 个重叠堆叠头像 + 数量角标；
 * - 点击：展开/收起完整 Bubble Bar 面板以切换、新建或关闭；
 * - 左右滑动手势：直接在上/下一个工作区之间快速切换。
 */
@Composable
fun PtiloBottomBarWorkspaceChip(
    manager: WorkspaceManager,
    settings: PtiloSettings,
    modifier: Modifier = Modifier
) {
    if (manager.workspaces.isEmpty()) return
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { 24.dp.toPx() }
    val visible = manager.visibleCollapsedBubbles()
    val extra = (manager.workspaces.size - visible.size).coerceAtLeast(0)

    val interactionSource = remember { MutableInteractionSource() }
    val handleClick = {
        if (!manager.isWorkspaceFocused) {
            val targetId = manager.selectedWorkspaceId ?: manager.workspaces.firstOrNull()?.workspaceId
            if (targetId != null) {
                manager.selectWorkspace(targetId, collapseBar = true)
            }
        } else if (manager.workspaces.size == 1) {
            manager.collapseToFeed()
        } else {
            val nextState = if (manager.barState == BubbleBarVisualState.EXPANDED) BubbleBarVisualState.COLLAPSED else BubbleBarVisualState.EXPANDED
            manager.setBarState(nextState)
        }
    }

    Row(
        modifier = modifier
            .height(40.dp)
            .indication(interactionSource, ripple(bounded = false, radius = 22.dp))
            .pointerInput(manager.workspaces.size, manager.selectedWorkspaceId, manager.isWorkspaceFocused) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val press = PressInteraction.Press(down.position)
                    interactionSource.tryEmit(press)

                    var dragAccumulatedX = 0f
                    var dragAccumulatedY = 0f
                    var hasSlopPassed = false
                    var swipeTriggered = false
                    val touchSlop = viewConfiguration.touchSlop
                    val pointerId = down.id

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pointerId }
                        if (change == null || change.isConsumed) {
                            interactionSource.tryEmit(PressInteraction.Cancel(press))
                            break
                        }
                        if (!change.pressed) {
                            if (!hasSlopPassed && !swipeTriggered) {
                                interactionSource.tryEmit(PressInteraction.Release(press))
                                handleClick()
                            } else {
                                interactionSource.tryEmit(PressInteraction.Cancel(press))
                            }
                            break
                        }

                        val dx = change.positionChange().x
                        val dy = change.positionChange().y
                        dragAccumulatedX += dx
                        dragAccumulatedY += dy

                        if (!hasSlopPassed) {
                            if (kotlin.math.abs(dragAccumulatedX) >= touchSlop && kotlin.math.abs(dragAccumulatedX) > kotlin.math.abs(dragAccumulatedY)) {
                                hasSlopPassed = true
                                interactionSource.tryEmit(PressInteraction.Cancel(press))
                                change.consume()
                            }
                        } else {
                            change.consume()
                            if (!swipeTriggered && kotlin.math.abs(dragAccumulatedX) >= swipeThresholdPx) {
                                swipeTriggered = true
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                val list = manager.workspaces
                                if (list.size > 1) {
                                    val currentIdx = list.indexOfFirst { it.workspaceId == manager.selectedWorkspaceId }.coerceAtLeast(0)
                                    val step = if (dragAccumulatedX < 0f) 1 else -1
                                    val nextIdx = (currentIdx + step + list.size) % list.size
                                    manager.selectWorkspace(list[nextIdx].workspaceId, collapseBar = true)
                                } else if (list.size == 1) {
                                    if (manager.isWorkspaceFocused) manager.collapseToFeed()
                                    else manager.selectWorkspace(list.first().workspaceId, collapseBar = true)
                                }
                            }
                        }
                    }
                }
            }
            .semantics {
                role = Role.Button
                contentDescription = if (manager.workspaces.size == 1) {
                    if (manager.isWorkspaceFocused) "返回发现流（当前：${manager.workspaces.first().displayTitle}）"
                    else "返回 ${manager.workspaces.first().displayTitle}"
                } else "画师工作区入口（点击展开，左右滑动切换），当前共 ${manager.workspaces.size} 个"
                onClick {
                    handleClick()
                    true
                }
            }
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        visible.forEachIndexed { idx, ws ->
            val isCurrent = manager.isWorkspaceFocused && ws.workspaceId == manager.selectedWorkspaceId
            Box(modifier = Modifier.offset(x = (-10 * idx).dp)) {
                BubbleAvatarImage(workspace = ws, settings = settings, selected = isCurrent, sizeDp = 34.dp)
            }
        }
        if (extra > 0) {
            Spacer(Modifier.width((2 - visible.size * 3).coerceAtLeast(2).dp))
            Surface(shape = CircleShape, color = colorScheme.primary, contentColor = colorScheme.onPrimary) {
                Text(
                    text = "+$extra",
                    style = typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}
