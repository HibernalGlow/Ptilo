package org.nsh07.pomodoro.ui.contextmenu

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics

/**
 * 桌面端实现（与 Android 的 `combinedClickable` 对齐）：
 * - 主键单击 = [onClick]。标签胶囊现在把“打开标签菜单”作为主操作传进来，所以桌面端同样是单击打开菜单，
 *   多选模式下调用方仍传“切换选中”，保持单击语义可预期。
 * - 右键 = [onOpenMenu]，保留为桌面快捷入口（对应移动端长按）。
 * - `Shift + F10` 与无障碍自定义操作等价于右键，保证键盘与读屏用户可打开菜单。
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal actual fun Modifier.ptiloTagMenuClickable(
    onClick: () -> Unit,
    onOpenMenu: (() -> Unit)?,
    interactionSource: MutableInteractionSource?,
    onClickLabel: String?,
    role: Role?
): Modifier {
    val openMenu by rememberUpdatedState(onOpenMenu)
    val withMenuShortcuts = if (onOpenMenu == null) {
        this
    } else {
        onPreviewKeyEvent { event ->
            if (event.type == KeyEventType.KeyDown && event.key == Key.F10 && event.isShiftPressed) {
                openMenu?.invoke()
                true
            } else {
                false
            }
        }.semantics {
            customActions = listOf(
                CustomAccessibilityAction("打开标签菜单") {
                    openMenu?.invoke()
                    true
                }
            )
        }
    }
    val withSecondaryTrigger = if (onOpenMenu == null) {
        withMenuShortcuts
    } else {
        withMenuShortcuts.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    if (event.type == PointerEventType.Press &&
                        (event.button == PointerButton.Secondary || event.buttons.isSecondaryPressed) &&
                        event.changes.any { !it.isConsumed }
                    ) {
                        event.changes.forEach { it.consume() }
                        openMenu?.invoke()
                    }
                }
            }
        }
    }
    return withSecondaryTrigger.clickable(
        interactionSource = interactionSource,
        onClick = onClick,
        onClickLabel = onClickLabel,
        role = role
    )
}

internal actual val ptiloPreferRightClickMenu: Boolean = true

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal actual fun Modifier.ptiloSecondaryMenuTrigger(
    onOpenMenu: (() -> Unit)?
): Modifier {
    if (onOpenMenu == null) return this
    val openMenu by rememberUpdatedState(onOpenMenu)
    return this
        .onPreviewKeyEvent { event ->
            if (event.type == KeyEventType.KeyDown && event.key == Key.F10 && event.isShiftPressed) {
                openMenu?.invoke()
                true
            } else {
                false
            }
        }
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    if (event.type == PointerEventType.Press &&
                        (event.button == PointerButton.Secondary || event.buttons.isSecondaryPressed) &&
                        event.changes.any { !it.isConsumed }
                    ) {
                        event.changes.forEach { it.consume() }
                        openMenu?.invoke()
                    }
                }
            }
        }
}
