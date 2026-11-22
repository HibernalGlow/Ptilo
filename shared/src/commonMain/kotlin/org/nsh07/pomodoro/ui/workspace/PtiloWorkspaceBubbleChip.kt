package org.nsh07.pomodoro.ui.workspace

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.ptilo.core.domain.PtiloSettings

/**
 * 嵌入底栏（主底部 Dock 与工作区底部胶囊）的紧凑工作区气泡入口：
 * - 单个工作区时展示 1 个画师头像；多个工作区时展示最多 2 个重叠堆叠头像 + 数量角标；
 * - 点击：展开/收起完整 Bubble Bar 面板以切换、新建或关闭；
 * - 左右滑动手势：直接在上/下一个工作区之间快速切换。
 *
 * 仅用于平板/桌面等非手机形态；手机端改用浮在底栏右上方的 [PtiloFloatingWorkspaceBubble]。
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

    var dragAccumulatedX by remember { mutableFloatStateOf(0f) }
    var swipeTriggered by remember { mutableStateOf(false) }

    Surface(
        shape = CircleShape,
        color = if (manager.isWorkspaceFocused) colorScheme.primaryContainer else colorScheme.surfaceContainerHighest,
        contentColor = if (manager.isWorkspaceFocused) colorScheme.onPrimaryContainer else colorScheme.onSurface,
        border = BorderStroke(1.dp, if (manager.isWorkspaceFocused) colorScheme.primary else colorScheme.outlineVariant),
        modifier = modifier
            .height(40.dp)
            .clip(CircleShape)
            .pointerInput(manager.workspaces.size, manager.selectedWorkspaceId, manager.isWorkspaceFocused) {
                detectHorizontalDragGestures(
                    onDragStart = {
                        dragAccumulatedX = 0f
                        swipeTriggered = false
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        if (swipeTriggered) return@detectHorizontalDragGestures
                        dragAccumulatedX += dragAmount
                        if (kotlin.math.abs(dragAccumulatedX) >= swipeThresholdPx) {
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
                )
            }
            .clickable {
                if (manager.workspaces.size == 1) {
                    val only = manager.workspaces.first()
                    if (manager.isWorkspaceFocused) manager.collapseToFeed()
                    else manager.selectWorkspace(only.workspaceId, collapseBar = true)
                } else {
                    val nextState = if (manager.barState == BubbleBarVisualState.EXPANDED) BubbleBarVisualState.COLLAPSED else BubbleBarVisualState.EXPANDED
                    manager.setBarState(nextState)
                }
            }
            .semantics {
                contentDescription = if (manager.workspaces.size == 1) {
                    "点击返回 ${manager.workspaces.first().displayTitle}"
                } else "画师工作区入口（点击展开，左右滑动切换），当前共 ${manager.workspaces.size} 个"
            }
    ) {
        Row(
            modifier = Modifier.padding(
                start = 5.dp,
                end = if (extra > 0) 9.dp else 5.dp,
                top = 4.dp,
                bottom = 4.dp
            ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            visible.forEachIndexed { idx, ws ->
                val isCurrent = manager.isWorkspaceFocused && ws.workspaceId == manager.selectedWorkspaceId
                Box(modifier = Modifier.offset(x = (-10 * idx).dp)) {
                    BubbleAvatarImage(workspace = ws, settings = settings, selected = isCurrent, sizeDp = 30.dp)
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
}
