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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics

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
    val withKeyboardMenu = if (onOpenMenu == null) this else onPreviewKeyEvent { event ->
        if (event.type == KeyEventType.KeyDown && event.key == Key.F10 && event.isShiftPressed) {
            openMenu?.invoke()
            true
        } else false
    }.semantics {
        customActions = listOf(CustomAccessibilityAction("打开标签菜单") {
            openMenu?.invoke()
            true
        })
    }
    val clickable = withKeyboardMenu.clickable(
        interactionSource = interactionSource,
        onClick = onClick,
        onClickLabel = onClickLabel,
        role = role
    )
    if (onOpenMenu == null) return clickable
    return clickable.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                if (event.type == PointerEventType.Press && event.button == PointerButton.Secondary &&
                    event.changes.any { !it.isConsumed }
                ) {
                    event.changes.forEach { it.consume() }
                    openMenu?.invoke()
                }
            }
        }
    }
}
