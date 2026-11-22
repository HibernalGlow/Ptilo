package org.nsh07.pomodoro.ui.settingsScreen.readerBindings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.ptilo.reader.bindings.tapGridArea
import org.ptilo.core.inputbindings.model.InputDescriptor
import org.ptilo.core.inputbindings.model.WheelDirection
import org.ptilo.reader.bindings.toInputDescriptor

/** A tile that waits for the user's next keyboard/mouse/wheel/touch input and records it. */
@Composable
internal fun InputRecorderTile(
    label: String,
    testTag: String,
    onRecorded: (InputDescriptor) -> Unit,
    modifier: Modifier = Modifier,
) {
    var recording by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }

    LaunchedEffect(recording) { if (recording) runCatching { focus.requestFocus() } }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(shapes.medium)
            .border(1.dp, if (recording) colorScheme.primary else colorScheme.outlineVariant, shapes.medium)
            .background(if (recording) colorScheme.primaryContainer else colorScheme.surfaceContainerLow)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (!recording) return@onPreviewKeyEvent false
                val descriptor = event.toInputDescriptor() ?: return@onPreviewKeyEvent false
                recording = false
                onRecorded(descriptor)
                true
            }
            .pointerInput(recording) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (!recording) return@awaitEachGesture
                    var released = false
                    while (!released) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        when (event.type) {
                            PointerEventType.Release -> {
                                released = true
                                val change = event.changes.firstOrNull()
                                if (change != null) {
                                    val area = tapGridArea(change.position.x, change.position.y, size.width.toFloat(), size.height.toFloat())
                                    onRecorded(InputDescriptor.Touch(area = area, gesture = org.ptilo.core.inputbindings.model.TouchGesture.Tap, fingers = 1))
                                }
                            }
                            PointerEventType.Scroll -> {
                                val delta = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                                if (delta != 0f) {
                                    released = true
                                    onRecorded(InputDescriptor.Wheel(direction = if (delta > 0f) WheelDirection.Down else WheelDirection.Up))
                                }
                            }
                            else -> {}
                        }
                    }
                    recording = false
                }
            }
            .testTag(testTag)
            .padding(12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (recording) "按下按键 / 点击 / 滚动…" else label,
            color = if (recording) colorScheme.onPrimaryContainer else colorScheme.onSurface,
        )
    }
}
