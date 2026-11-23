package org.nsh07.pomodoro.ui.contextmenu

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.pointerInput

/**
 * Desktop / JVM 平台上下文菜单触发实现：
 * 支持鼠标右键点击（Secondary Button）即刻触发，亦兼容长按手势。
 */
@OptIn(ExperimentalComposeUiApi::class)
actual fun Modifier.ptiloContextMenuTrigger(
    state: PtiloContextMenuState,
    enabled: Boolean,
    onSingleClick: (() -> Unit)?
): Modifier = this
    .pointerInput(enabled, state) {
        if (!enabled) return@pointerInput

        // 监听鼠标右键 (Secondary Button) 点击
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                val isSecondary = event.button == PointerButton.Secondary
                if (isSecondary) {
                    val change = event.changes.firstOrNull()
                    if (change != null) {
                        val pos = change.position
                        state.show(pos)
                        change.consume()
                    }
                }
            }
        }
    }
    .pointerInput(enabled, state) {
        if (!enabled) return@pointerInput

        // 兼容普通点击与触控板长按
        detectTapGestures(
            onTap = {
                onSingleClick?.invoke()
            },
            onLongPress = { localOffset ->
                state.show(localOffset)
            }
        )
    }
