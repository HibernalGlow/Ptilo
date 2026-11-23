package org.nsh07.pomodoro.ui.contextmenu

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput

/**
 * Android 平台上下文菜单触发实现：
 * 通过触控长按（Long Press）手势捕获触控坐标并呼出菜单。
 */
actual fun Modifier.ptiloContextMenuTrigger(
    state: PtiloContextMenuState,
    enabled: Boolean,
    onSingleClick: (() -> Unit)?
): Modifier = this.pointerInput(enabled, state) {
    if (!enabled) return@pointerInput

    detectTapGestures(
        onTap = {
            onSingleClick?.invoke()
        },
        onLongPress = { localOffset ->
            state.show(localOffset)
        }
    )
}
