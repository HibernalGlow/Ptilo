package dev.gestureengine.core

import kotlinx.serialization.Serializable
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * A single 2D sample along a pointer or touch trajectory.
 */
@Serializable
data class GesturePoint(
    val x: Float,
    val y: Float,
    val timestampMs: Long = 0L,
) {
    fun distanceTo(other: GesturePoint): Float = hypot(x - other.x, y - other.y)
}

/**
 * Axis-aligned bounding box of a stroke.
 */
@Serializable
data class GestureBounds(
    val minX: Float,
    val minY: Float,
    val maxX: Float,
    val maxY: Float,
) {
    val width: Float get() = max(0f, maxX - minX)
    val height: Float get() = max(0f, maxY - minY)
    val diagonal: Float get() = hypot(width, height)
    val centerX: Float get() = (minX + maxX) * 0.5f
    val centerY: Float get() = (minY + maxY) * 0.5f
}

/**
 * A single continuous unistroke captured from mouse, pen, or touch input.
 */
@Serializable
data class GestureStroke(
    val points: List<GesturePoint>,
) {
    val isEmpty: Boolean get() = points.isEmpty()
    val size: Int get() = points.size

    fun pathLength(): Float {
        if (points.size < 2) return 0f
        var length = 0f
        for (i in 1 until points.size) {
            length += points[i - 1].distanceTo(points[i])
        }
        return length
    }

    fun bounds(): GestureBounds {
        if (points.isEmpty()) return GestureBounds(0f, 0f, 0f, 0f)
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (p in points) {
            minX = min(minX, p.x)
            minY = min(minY, p.y)
            maxX = max(maxX, p.x)
            maxY = max(maxY, p.y)
        }
        return GestureBounds(minX, minY, maxX, maxY)
    }

    fun centroid(): GesturePoint {
        if (points.isEmpty()) return GesturePoint(0f, 0f)
        var sx = 0f
        var sy = 0f
        for (p in points) {
            sx += p.x
            sy += p.y
        }
        val inv = 1f / points.size
        return GesturePoint(sx * inv, sy * inv)
    }

    /**
     * Ratio of start-to-end distance over total path length.
     * Values close to 0 indicate a closed loop (e.g. circle); values close to 1 indicate a straight line.
     */
    fun closureRatio(): Float {
        val len = pathLength()
        if (len <= 1e-4f || points.size < 2) return 1f
        return (points.first().distanceTo(points.last()) / len).coerceIn(0f, 1f)
    }

    /**
     * Signed area (shoelace formula) in screen coordinates (Y-down).
     * Positive indicates clockwise winding on screen; negative indicates counter-clockwise.
     */
    fun signedArea(): Float {
        if (points.size < 3) return 0f
        var sum = 0f
        for (i in points.indices) {
            val a = points[i]
            val b = points[(i + 1) % points.size]
            sum += (a.x * b.y - b.x * a.y)
        }
        return sum * 0.5f
    }
}
