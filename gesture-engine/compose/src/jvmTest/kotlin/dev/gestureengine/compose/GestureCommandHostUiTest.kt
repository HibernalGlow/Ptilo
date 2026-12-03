package dev.gestureengine.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.MouseButton
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.gestureengine.core.BuiltInGestureTemplates
import dev.gestureengine.core.GestureCommandBinding
import dev.gestureengine.core.GestureCommandEngine
import dev.gestureengine.core.GestureEngineConfig
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class GestureCommandHostUiTest {

    private fun createTestEngine(executedActions: MutableList<String>): GestureCommandEngine =
        GestureCommandEngine(
            initialConfig = GestureEngineConfig(
                bindings = listOf(
                    GestureCommandBinding(
                        id = "circle_bookmark",
                        gestureId = BuiltInGestureTemplates.ID_CIRCLE_CW,
                        actionId = "bookmark",
                        label = "Bookmark",
                    ),
                    GestureCommandBinding(
                        id = "chevron_top",
                        gestureId = BuiltInGestureTemplates.ID_CHEVRON_RIGHT,
                        actionId = "scroll_to_top",
                        label = "Back to Top",
                    ),
                ),
            ),
            onDispatchAction = { actionId, _ ->
                executedActions += actionId
                true
            },
        )

    @Test
    fun secondaryMouseDragExecutesGestureAndSuppressesContextMenu() = runComposeUiTest {
        val executed = mutableListOf<String>()
        var contextMenuCount = 0
        val engine = createTestEngine(executed)

        setContent {
            MaterialTheme {
                GestureCommandHost(
                    engine = engine,
                    activationMode = GestureActivationMode.SecondaryMouseDrag,
                    modifier = Modifier.size(400.dp, 400.dp).testTag("gesture_host"),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .secondaryContextMenuDetector { contextMenuCount++ },
                    )
                }
            }
        }

        onNodeWithTag("gesture_host").performMouseInput {
            moveTo(Offset(80f, 60f))
            press(MouseButton.Secondary)
            // Draw right chevron `>`
            for (i in 1..10) {
                val t = i / 10f
                moveTo(Offset(80f + 120f * t, 60f + 65f * t))
            }
            for (i in 1..10) {
                val t = i / 10f
                moveTo(Offset(200f - 120f * t, 125f + 65f * t))
            }
            release(MouseButton.Secondary)
        }

        waitForIdle()
        assertEquals(listOf("scroll_to_top"), executed)
        assertEquals(0, contextMenuCount, "Right-click drag gesture must suppress child context menu")
        onNodeWithText("Back to Top").assertIsDisplayed()
    }

    @Test
    fun secondaryMouseShortClickPassesThroughToContextMenu() = runComposeUiTest {
        val executed = mutableListOf<String>()
        var contextMenuCount = 0
        val engine = createTestEngine(executed)

        setContent {
            MaterialTheme {
                GestureCommandHost(
                    engine = engine,
                    activationMode = GestureActivationMode.SecondaryMouseDrag,
                    modifier = Modifier.size(400.dp, 400.dp).testTag("gesture_host"),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .secondaryContextMenuDetector { contextMenuCount++ },
                    )
                }
            }
        }

        onNodeWithTag("gesture_host").performMouseInput {
            moveTo(Offset(160f, 160f))
            press(MouseButton.Secondary)
            // Tiny sub-slop jitter should still count as a normal right-click.
            moveTo(Offset(162f, 161f))
            release(MouseButton.Secondary)
        }

        waitForIdle()
        assertTrue(executed.isEmpty(), "Short right-click must not trigger any gesture command")
        assertEquals(1, contextMenuCount, "Short right-click must pass through to child context menu")
    }

    @Test
    fun secondaryMouseDragCircleExecutesBookmarkAction() = runComposeUiTest {
        val executed = mutableListOf<String>()
        var contextMenuCount = 0
        val engine = createTestEngine(executed)

        setContent {
            MaterialTheme {
                GestureCommandHost(
                    engine = engine,
                    activationMode = GestureActivationMode.SecondaryMouseDrag,
                    modifier = Modifier.size(400.dp, 400.dp).testTag("gesture_host"),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .secondaryContextMenuDetector { contextMenuCount++ },
                    )
                }
            }
        }

        onNodeWithTag("gesture_host").performMouseInput {
            val cx = 180f
            val cy = 180f
            val r = 70f
            val steps = 36
            val startRad = -90.0 * PI / 180.0
            moveTo(Offset(cx + (r * cos(startRad)).toFloat(), cy + (r * sin(startRad)).toFloat()))
            press(MouseButton.Secondary)
            for (i in 1..steps) {
                val rad = (-90.0 + 360.0 * i / steps) * PI / 180.0
                moveTo(Offset(cx + (r * cos(rad)).toFloat(), cy + (r * sin(rad)).toFloat()))
            }
            release(MouseButton.Secondary)
        }

        waitForIdle()
        assertEquals(listOf("bookmark"), executed)
        assertEquals(0, contextMenuCount)
        onNodeWithText("Bookmark").assertIsDisplayed()
    }

    @Test
    fun primaryMouseDragDoesNotTriggerInSecondaryMode() = runComposeUiTest {
        val executed = mutableListOf<String>()
        val engine = createTestEngine(executed)

        setContent {
            MaterialTheme {
                GestureCommandHost(
                    engine = engine,
                    activationMode = GestureActivationMode.SecondaryMouseDrag,
                    modifier = Modifier.size(400.dp, 400.dp).testTag("gesture_host"),
                ) {
                    Box(modifier = Modifier.fillMaxSize())
                }
            }
        }

        onNodeWithTag("gesture_host").performMouseInput {
            moveTo(Offset(80f, 60f))
            press(MouseButton.Primary)
            for (i in 1..10) {
                val t = i / 10f
                moveTo(Offset(80f + 120f * t, 60f + 65f * t))
            }
            for (i in 1..10) {
                val t = i / 10f
                moveTo(Offset(200f - 120f * t, 125f + 65f * t))
            }
            release(MouseButton.Primary)
        }

        waitForIdle()
        assertTrue(executed.isEmpty(), "Left-button drag must remain free for normal app interactions")
    }
}

/**
 * Simulates a child component's right-click context menu trigger on [PointerEventPass.Main]:
 * only fires when an unconsumed secondary-button press ends with an unconsumed release.
 */
private fun Modifier.secondaryContextMenuDetector(onOpenContextMenu: () -> Unit): Modifier =
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val downEvent = awaitPointerEvent(PointerEventPass.Main)
                val down = downEvent.changes.firstOrNull {
                    it.pressed && !it.previousPressed && !it.isConsumed
                } ?: continue
                if (!downEvent.buttons.isSecondaryPressed) continue

                val pointerId = down.id
                var consumedDuringGesture = false
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                    if (change.isConsumed) consumedDuringGesture = true
                    if (!change.pressed) {
                        if (!consumedDuringGesture && !change.isConsumed) {
                            onOpenContextMenu()
                        }
                        break
                    }
                }
            }
        }
    }
