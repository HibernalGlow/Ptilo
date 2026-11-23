package org.nsh07.pomodoro.ui.widgets

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned

/** Handles own the gesture; the stationary canvas owns the coordinates and the layout preview. */
internal class WidgetGridDragInput(
    val canvas: () -> LayoutCoordinates?,
    val start: (id: String, resize: Boolean, position: Offset) -> Unit,
    val move: (Offset) -> Unit,
    val finish: (cancelled: Boolean) -> Unit
)

internal val LocalWidgetGridDragInput = compositionLocalOf<WidgetGridDragInput?> { null }

@Composable
internal fun Modifier.widgetGridDragHandle(id: String, resize: Boolean = false): Modifier {
    val input = LocalWidgetGridDragInput.current ?: return this
    val latest by rememberUpdatedState(input)
    var handle by remember { mutableStateOf<LayoutCoordinates?>(null) }
    return onGloballyPositioned { handle = it }.pointerInput(id, resize) {
        fun canvasPosition(point: Offset): Offset? {
            val from = handle?.takeIf { it.isAttached } ?: return null
            return latest.canvas()?.takeIf { it.isAttached }?.localPositionOf(from, point)
        }
        detectDragGestures(
            orientationLock = null,
            onDragStart = { down, _, _ ->
                canvasPosition(down.position)?.let { latest.start(id, resize, it) }
            },
            onDragEnd = { latest.finish(false) },
            onDragCancel = { latest.finish(true) },
            onDrag = { change, _ -> canvasPosition(change.position)?.let(latest.move) }
        )
    }
}
