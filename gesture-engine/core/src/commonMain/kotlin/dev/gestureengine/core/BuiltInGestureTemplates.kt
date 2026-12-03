package dev.gestureengine.core

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Curated set of built-in command unistroke templates in normalized screen coordinates (Y-down).
 *
 * All built-in directional commands use [OrientationMode.Sensitive] so `>`, `<`, `V`, `^`,
 * `←`, `→`, `↑`, `↓`, `↻`, and `↺` remain cleanly separated.
 */
object BuiltInGestureTemplates {

    const val ID_CIRCLE_CW = "gesture.circle_cw"
    const val ID_CIRCLE_CCW = "gesture.circle_ccw"
    const val ID_CHEVRON_RIGHT = "gesture.chevron_right"
    const val ID_CHEVRON_LEFT = "gesture.chevron_left"
    const val ID_CARET_UP = "gesture.caret_up"
    const val ID_V_DOWN = "gesture.v_down"
    const val ID_CHECK = "gesture.check"
    const val ID_SWIPE_LEFT = "gesture.swipe_left"
    const val ID_SWIPE_RIGHT = "gesture.swipe_right"
    const val ID_SWIPE_UP = "gesture.swipe_up"
    const val ID_SWIPE_DOWN = "gesture.swipe_down"
    const val ID_L_DOWN_RIGHT = "gesture.l_down_right"
    const val ID_L_UP_RIGHT = "gesture.l_up_right"
    const val ID_Z_SHAPE = "gesture.z_shape"

    val all: List<GestureTemplate> by lazy {
        listOf(
            // Clockwise circle (starts at top, goes right -> bottom -> left -> top)
            GestureTemplate(
                id = ID_CIRCLE_CW,
                displayName = "Circle (CW)",
                symbol = "○",
                stroke = circleStroke(clockwise = true, startAngleDeg = -90.0),
                orientationMode = OrientationMode.Invariant,
                closureRequirement = ClosureRequirement.ClosedOnly,
                isBuiltIn = true,
            ),
            // Counter-clockwise circle (starts at top, goes left -> bottom -> right -> top)
            GestureTemplate(
                id = ID_CIRCLE_CCW,
                displayName = "Circle (CCW)",
                symbol = "↺",
                stroke = circleStroke(clockwise = false, startAngleDeg = -90.0),
                orientationMode = OrientationMode.Invariant,
                closureRequirement = ClosureRequirement.ClosedOnly,
                isBuiltIn = true,
            ),
            // Right chevron `>`
            GestureTemplate(
                id = ID_CHEVRON_RIGHT,
                displayName = "Chevron Right",
                symbol = ">",
                stroke = polylineStroke(0f to 0f, 100f to 60f, 0f to 120f),
                orientationMode = OrientationMode.Sensitive(28f),
                closureRequirement = ClosureRequirement.OpenOnly,
                directionChain = listOf(StrokeDirection.DownRight, StrokeDirection.DownLeft),
                isBuiltIn = true,
            ),
            // Left chevron `<`
            GestureTemplate(
                id = ID_CHEVRON_LEFT,
                displayName = "Chevron Left",
                symbol = "<",
                stroke = polylineStroke(100f to 0f, 0f to 60f, 100f to 120f),
                orientationMode = OrientationMode.Sensitive(28f),
                closureRequirement = ClosureRequirement.OpenOnly,
                directionChain = listOf(StrokeDirection.DownLeft, StrokeDirection.DownRight),
                isBuiltIn = true,
            ),
            // Caret up `^`
            GestureTemplate(
                id = ID_CARET_UP,
                displayName = "Caret Up",
                symbol = "^",
                stroke = polylineStroke(0f to 100f, 60f to 0f, 120f to 100f),
                orientationMode = OrientationMode.Sensitive(28f),
                closureRequirement = ClosureRequirement.OpenOnly,
                directionChain = listOf(StrokeDirection.UpRight, StrokeDirection.DownRight),
                isBuiltIn = true,
            ),
            // V down `V`
            GestureTemplate(
                id = ID_V_DOWN,
                displayName = "V Shape",
                symbol = "V",
                stroke = polylineStroke(0f to 0f, 60f to 110f, 120f to 0f),
                orientationMode = OrientationMode.Sensitive(25f),
                closureRequirement = ClosureRequirement.OpenOnly,
                directionChain = listOf(StrokeDirection.DownRight, StrokeDirection.UpRight),
                isBuiltIn = true,
            ),
            // Check mark `√` (short down-right stroke, long up-right stroke)
            GestureTemplate(
                id = ID_CHECK,
                displayName = "Check",
                symbol = "✓",
                stroke = polylineStroke(0f to 65f, 38f to 110f, 130f to 0f),
                orientationMode = OrientationMode.Sensitive(25f),
                closureRequirement = ClosureRequirement.OpenOnly,
                isBuiltIn = true,
            ),
            // Directional lines
            GestureTemplate(
                id = ID_SWIPE_LEFT,
                displayName = "Swipe Left",
                symbol = "←",
                stroke = polylineStroke(120f to 0f, 0f to 0f),
                orientationMode = OrientationMode.Sensitive(22f),
                closureRequirement = ClosureRequirement.OpenOnly,
                directionChain = listOf(StrokeDirection.Left),
                isBuiltIn = true,
            ),
            GestureTemplate(
                id = ID_SWIPE_RIGHT,
                displayName = "Swipe Right",
                symbol = "→",
                stroke = polylineStroke(0f to 0f, 120f to 0f),
                orientationMode = OrientationMode.Sensitive(22f),
                closureRequirement = ClosureRequirement.OpenOnly,
                directionChain = listOf(StrokeDirection.Right),
                isBuiltIn = true,
            ),
            GestureTemplate(
                id = ID_SWIPE_UP,
                displayName = "Swipe Up",
                symbol = "↑",
                stroke = polylineStroke(0f to 120f, 0f to 0f),
                orientationMode = OrientationMode.Sensitive(22f),
                closureRequirement = ClosureRequirement.OpenOnly,
                directionChain = listOf(StrokeDirection.Up),
                isBuiltIn = true,
            ),
            GestureTemplate(
                id = ID_SWIPE_DOWN,
                displayName = "Swipe Down",
                symbol = "↓",
                stroke = polylineStroke(0f to 0f, 0f to 120f),
                orientationMode = OrientationMode.Sensitive(22f),
                closureRequirement = ClosureRequirement.OpenOnly,
                directionChain = listOf(StrokeDirection.Down),
                isBuiltIn = true,
            ),
            // L-shaped command strokes (classic desktop mouse gestures)
            GestureTemplate(
                id = ID_L_DOWN_RIGHT,
                displayName = "Down then Right",
                symbol = "└",
                stroke = polylineStroke(0f to 0f, 0f to 100f, 100f to 100f),
                orientationMode = OrientationMode.Sensitive(25f),
                closureRequirement = ClosureRequirement.OpenOnly,
                directionChain = listOf(StrokeDirection.Down, StrokeDirection.Right),
                isBuiltIn = true,
            ),
            GestureTemplate(
                id = ID_L_UP_RIGHT,
                displayName = "Up then Right",
                symbol = "┌",
                stroke = polylineStroke(0f to 100f, 0f to 0f, 100f to 0f),
                orientationMode = OrientationMode.Sensitive(25f),
                closureRequirement = ClosureRequirement.OpenOnly,
                directionChain = listOf(StrokeDirection.Up, StrokeDirection.Right),
                isBuiltIn = true,
            ),
            // Z-shape
            GestureTemplate(
                id = ID_Z_SHAPE,
                displayName = "Z Shape",
                symbol = "Z",
                stroke = polylineStroke(0f to 0f, 100f to 0f, 0f to 100f, 100f to 100f),
                orientationMode = OrientationMode.Sensitive(25f),
                closureRequirement = ClosureRequirement.OpenOnly,
                directionChain = listOf(
                    StrokeDirection.Right,
                    StrokeDirection.DownLeft,
                    StrokeDirection.Right,
                ),
                isBuiltIn = true,
            ),
        )
    }

    internal fun circleStroke(
        clockwise: Boolean,
        startAngleDeg: Double = -90.0,
        radius: Float = 60f,
        steps: Int = 48,
    ): GestureStroke {
        val dir = if (clockwise) 1.0 else -1.0
        val points = List(steps + 1) { i ->
            val deg = startAngleDeg + dir * (360.0 * i / steps)
            val rad = deg * PI / 180.0
            GesturePoint(
                x = (radius + radius * cos(rad)).toFloat(),
                y = (radius + radius * sin(rad)).toFloat(),
            )
        }
        return GestureStroke(points)
    }

    internal fun polylineStroke(vararg vertices: Pair<Float, Float>, subdivisions: Int = 16): GestureStroke {
        if (vertices.isEmpty()) return GestureStroke(emptyList())
        if (vertices.size == 1) return GestureStroke(listOf(GesturePoint(vertices[0].first, vertices[0].second)))

        val points = ArrayList<GesturePoint>((vertices.size - 1) * subdivisions + 1)
        for (seg in 0 until vertices.lastIndex) {
            val (x0, y0) = vertices[seg]
            val (x1, y1) = vertices[seg + 1]
            val startStep = if (seg == 0) 0 else 1
            for (step in startStep..subdivisions) {
                val t = step.toFloat() / subdivisions
                points.add(GesturePoint(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t))
            }
        }
        return GestureStroke(points)
    }
}
