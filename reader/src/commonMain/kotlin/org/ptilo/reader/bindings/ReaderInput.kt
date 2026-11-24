package org.ptilo.reader.bindings

/*
 * Kototoro / Operation bindings 注释停用，目前暂时用不上。
 */
/*

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import org.ptilo.core.inputbindings.model.InputDescriptor
import org.ptilo.core.inputbindings.model.KeyTrigger

/**
 * Compose key event → Rossi input descriptor. Codes follow the platform-neutral names used by
 * Rossi's default table (`ArrowLeft`, `KeyA`, `Space`, …). Unknown keys fall back to toString().
 */
fun KeyEvent.toInputDescriptor(): InputDescriptor.Keyboard? {
    if (type != KeyEventType.KeyDown) return null
    return InputDescriptor.Keyboard(
        code = key.toBindingCode(),
        trigger = KeyTrigger.Down,
        ctrl = isCtrlPressed,
        alt = isAltPressed,
        shift = isShiftPressed,
        meta = isMetaPressed,
    )
}

private fun Key.toBindingCode(): String = when (this) {
    Key.DirectionLeft -> "ArrowLeft"
    Key.DirectionRight -> "ArrowRight"
    Key.DirectionUp -> "ArrowUp"
    Key.DirectionDown -> "ArrowDown"
    Key.Spacebar -> "Space"
    Key.Enter -> "Enter"
    Key.Escape -> "Escape"
    Key.Tab -> "Tab"
    Key.PageUp -> "PageUp"
    Key.PageDown -> "PageDown"
    Key.MoveHome -> "Home"
    Key.MoveEnd -> "End"
    Key.F11 -> "F11"
    Key.Zero -> "Digit0"
    Key.Minus -> "Minus"
    Key.Equals -> "Equal"
    else -> toString().removePrefix("Key.").let {
        if (it.length == 1 && it[0].isLetter()) "Key${it.uppercase()}" else it
    }
}

/**
 * Feed key events through the operation-binding dispatcher and emit reader commands.
 * Returning `true` means the event was consumed by a binding.
 */
fun Modifier.readerKeyInput(
    dispatcher: ReaderActionDispatcher?,
    onCommand: (ReaderCommand) -> Unit,
): Modifier = if (dispatcher == null) this else onKeyEvent { event ->
    val descriptor = event.toInputDescriptor() ?: return@onKeyEvent false
    val commands = dispatcher.dispatch(descriptor)
    if (commands.isEmpty()) return@onKeyEvent false
    commands.forEach(onCommand)
    true
}

/** Map a relative (x, y) point in a 3×3 tap grid to the Kototoro area id. */
fun tapGridArea(x: Float, y: Float, width: Float, height: Float): String {
    if (width <= 0f || height <= 0f) return "middle-center"
    val col = (x / width * 3f).toInt().coerceIn(0, 2)
    val row = (y / height * 3f).toInt().coerceIn(0, 2)
    val rows = arrayOf("top", "middle", "bottom")
    val cols = arrayOf("left", "center", "right")
    return "${rows[row]}-${cols[col]}"
}

*/
