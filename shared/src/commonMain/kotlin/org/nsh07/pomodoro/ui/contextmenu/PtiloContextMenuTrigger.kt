package org.nsh07.pomodoro.ui.contextmenu

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * 跨平台上下文菜单手势触发修饰符：
 * 1. Desktop 平台：右键（Secondary Button）点击即刻触发；
 * 2. Android / iOS 平台：长按（Long Press）手势触发；
 * 3. 自动记录触发点在当前窗口内的绝对坐标，驱动自适应定位。
 */
expect fun Modifier.ptiloContextMenuTrigger(
    state: PtiloContextMenuState,
    enabled: Boolean = true,
    onSingleClick: (() -> Unit)? = null
): Modifier

/**
 * 上下文菜单高阶组合组件：
 * 将触发内容与弹出菜单无缝绑定在一起，极大简化业务端调用。
 */
@Composable
fun PtiloContextMenuArea(
    state: PtiloContextMenuState,
    items: List<PtiloContextMenuItem>,
    modifier: Modifier = Modifier,
    headerTitle: String? = null,
    enabled: Boolean = true,
    onSingleClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier.ptiloContextMenuTrigger(
            state = state,
            enabled = enabled,
            onSingleClick = onSingleClick
        )
    ) {
        content()

        PtiloContextMenuContainer(
            state = state,
            items = items,
            headerTitle = headerTitle
        )
    }
}
