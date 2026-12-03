package dev.gestureengine.compose

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Defines how a pointer or touch interaction activates the gesture command overlay without
 * conflicting with normal scrolling, text selection, or image panning.
 */
@Immutable
sealed interface GestureActivationMode {
    /**
     * Desktop-friendly default: press and drag with the secondary (right) mouse button.
     * Short right-clicks below [touchSlop] pass through untouched to normal context menus.
     */
    data object SecondaryMouseDrag : GestureActivationMode

    /**
     * Press and drag with the tertiary (middle) mouse button.
     */
    data object TertiaryMouseDrag : GestureActivationMode

    /**
     * Trackpad-friendly desktop mode: hold Alt/Option while dragging with the primary button.
     */
    data object AltPrimaryDrag : GestureActivationMode

    /**
     * Direct primary-button / single-finger drag. Best suited for dedicated gesture recording
     * pads, modal gesture overlays, or non-scrollable canvases.
     */
    data object PrimaryDrag : GestureActivationMode

    /**
     * Touch-friendly conflict-free mode: press and hold without moving for [holdTimeoutMs]
     * to activate gesture capture, then draw directly without lifting the finger.
     */
    data class LongPressThenDrag(
        val holdTimeoutMs: Long = 220L,
    ) : GestureActivationMode

    /**
     * Combines multiple activation modes (e.g. [SecondaryMouseDrag] for desktop mice +
     * [AltPrimaryDrag] for MacBook trackpads + [LongPressThenDrag] for touchscreens).
     */
    data class Combined(
        val modes: List<GestureActivationMode>,
    ) : GestureActivationMode

    companion object {
        /**
         * Recommended cross-platform default for CMP apps targeting both Desktop and Mobile:
         * - Mouse: right-click drag OR Alt + left-drag
         * - Touch: hold 220ms then draw directly
         */
        val CrossPlatformDefault: GestureActivationMode = Combined(
            listOf(
                SecondaryMouseDrag,
                AltPrimaryDrag,
                LongPressThenDrag(holdTimeoutMs = 220L),
            ),
        )
    }
}

/**
 * Visual styling for the live gesture trail and floating command HUD.
 */
@Immutable
data class GestureOverlayStyle(
    val strokeColor: Color = Color(0xFF4F8CFF),
    val glowColor: Color = Color(0x4D4F8CFF),
    val strokeWidth: Dp = 4.dp,
    val glowWidth: Dp = 12.dp,
    val showLiveHud: Boolean = true,
    val showDirectionChainOnUnbound: Boolean = true,
    val trailFadeDurationMs: Int = 220,
    val resultHoldDurationMs: Long = 650L,
)
