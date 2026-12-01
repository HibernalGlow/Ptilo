package org.nsh07.pomodoro.ui.workspace

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.detail_dock_bottom
import tomato.shared.generated.resources.detail_dock_center
import tomato.shared.generated.resources.open_in_browser

/**
 * 设置页等顶栏使用的特殊气泡动作组：
 * - 位于气泡宿主内时展示「悬浮台↔全屏切换」「收起为气泡」与「关闭」；
 * - 位于常规 Tab/子页且开启特殊气泡时展示「转为悬浮气泡」。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloSpecialPanelBubbleActions(
    onPopOutToBubble: (() -> Unit)? = null,
    onMinimizeBubble: (() -> Unit)? = null,
    onCloseBubble: (() -> Unit)? = null,
    onToggleFloating: (() -> Unit)? = LocalToggleWorkspaceFloating.current,
    windowMode: WorkspaceWindowMode = LocalWorkspaceWindowMode.current,
    buttonSize: Dp = 38.dp,
    modifier: Modifier = Modifier
) {
    val inBubble = onMinimizeBubble != null || onCloseBubble != null
    if (!inBubble && onPopOutToBubble == null) return
    if (inBubble && windowMode == WorkspaceWindowMode.FLOATING && LocalFloatingStageHostsWindowActions.current) {
        return
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (inBubble) {
            if (onToggleFloating != null) {
                val isFloating = windowMode == WorkspaceWindowMode.FLOATING
                FilledTonalIconButton(
                    onClick = onToggleFloating,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(buttonSize).testTag("special_panel_toggle_floating")
                ) {
                    Icon(
                        painter = painterResource(
                            if (isFloating) Res.drawable.detail_dock_center else Res.drawable.detail_dock_bottom
                        ),
                        contentDescription = if (isFloating) "切换为独占全屏" else "切换为悬浮台"
                    )
                }
            }
            if (onMinimizeBubble != null) {
                FilledTonalIconButton(
                    onClick = onMinimizeBubble,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(buttonSize).testTag("special_panel_minimize_bubble")
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.arrow_down),
                        contentDescription = "收起为气泡"
                    )
                }
            }
            if (onCloseBubble != null) {
                FilledTonalIconButton(
                    onClick = onCloseBubble,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(buttonSize).testTag("special_panel_close_bubble")
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.clear),
                        contentDescription = "关闭"
                    )
                }
            }
        } else if (onPopOutToBubble != null) {
            FilledTonalIconButton(
                onClick = onPopOutToBubble,
                shapes = IconButtonDefaults.shapes(),
                modifier = Modifier.size(buttonSize).testTag("special_panel_pop_out_bubble")
            ) {
                Icon(
                    painter = painterResource(Res.drawable.open_in_browser),
                    contentDescription = "转为悬浮气泡"
                )
            }
        }
    }
}

/**
 * 页面内部双 Tab 保活槽位：
 * - [visible] == false 时留在组合树中保留状态、列表缓存与滚动位置，但跳过测量、布局与绘制；
 * - 不修改 zIndex，避免与父容器内其他同级浮层发生层级冲突。
 */
@Composable
fun PtiloKeepAliveTabSlot(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val parentActive = LocalWorkspaceActive.current
    androidx.compose.runtime.CompositionLocalProvider(
        LocalWorkspaceActive provides (parentActive && visible)
    ) {
        Box(
            modifier = modifier.layout { measurable, constraints ->
                if (!visible) {
                    layout(0, 0) {}
                } else {
                    val placeable = measurable.measure(constraints)
                    layout(placeable.width, placeable.height) {
                        placeable.place(0, 0)
                    }
                }
            }
        ) {
            content()
        }
    }
}
