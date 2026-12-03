package dev.gestureengine.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * 8-way quantized stroke segment direction in screen coordinates (X-right, Y-down).
 */
@Serializable
enum class StrokeDirection(val symbol: String) {
    @SerialName("right") Right("→"),
    @SerialName("down-right") DownRight("↘"),
    @SerialName("down") Down("↓"),
    @SerialName("down-left") DownLeft("↙"),
    @SerialName("left") Left("←"),
    @SerialName("up-left") UpLeft("↖"),
    @SerialName("up") Up("↑"),
    @SerialName("up-right") UpRight("↗");
}

/**
 * Extracts a simplified sequence of directional segments from a raw stroke using
 * Ramer-Douglas-Peucker simplification and angular quantization.
 */
object DirectionChainExtractor {

    fun extract(
        stroke: GestureStroke,
        useEightDirections: Boolean = true,
        minSegmentLength: Float = 24f,
        simplifyEpsilonRatio: Float = 0.08f,
        maxSegments: Int = 6,
    ): List<StrokeDirection> {
        if (stroke.size < 2) return emptyList()
        val diagonal = stroke.bounds().diagonal
        if (diagonal < minSegmentLength) return emptyList()

        val epsilon = (diagonal * simplifyEpsilonRatio).coerceAtLeast(6f)
        val simplified = rdpSimplify(stroke.points, epsilon)
        if (simplified.size < 2) return emptyList()

        val directions = ArrayList<StrokeDirection>(simplified.size)
        var anchor = simplified.first()
        for (i in 1 until simplified.size) {
            val next = simplified[i]
            val dx = next.x - anchor.x
            val dy = next.y - anchor.y
            if (hypot(dx, dy) < minSegmentLength) continue

            val dir = quantize(dx, dy, useEightDirections)
            if (directions.lastOrNull() != dir) {
                directions.add(dir)
                if (directions.size >= maxSegments) break
            }
            anchor = next
        }
        return directions
    }

    internal fun quantize(dx: Float, dy: Float, useEightDirections: Boolean): StrokeDirection {
        val angleDeg = (atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI + 360.0) % 360.0
        return if (useEightDirections) {
            val sector = (((angleDeg + 22.5) % 360.0) / 45.0).toInt()
            when (sector) {
                0 -> StrokeDirection.Right
                1 -> StrokeDirection.DownRight
                2 -> StrokeDirection.Down
                3 -> StrokeDirection.DownLeft
                4 -> StrokeDirection.Left
                5 -> StrokeDirection.UpLeft
                6 -> StrokeDirection.Up
                else -> StrokeDirection.UpRight
            }
        } else {
            val sector = (((angleDeg + 45.0) % 360.0) / 90.0).toInt()
            when (sector) {
                0 -> StrokeDirection.Right
                1 -> StrokeDirection.Down
                2 -> StrokeDirection.Left
                else -> StrokeDirection.Up
            }
        }
    }

    internal fun rdpSimplify(points: List<GesturePoint>, epsilon: Float): List<GesturePoint> {
        if (points.size <= 2) return points
        var maxDist = 0f
        var index = 0
        val start = points.first()
        val end = points.last()

        for (i in 1 until points.lastIndex) {
            val d = perpendicularDistance(points[i], start, end)
            if (d > maxDist) {
                maxDist = d
                index = i
            }
        }

        return if (maxDist > epsilon) {
            val left = rdpSimplify(points.subList(0, index + 1), epsilon)
            val right = rdpSimplify(points.subList(index, points.size), epsilon)
            left.dropLast(1) + right
        } else {
            listOf(start, end)
        }
    }

    private fun perpendicularDistance(
        p: GesturePoint,
        lineStart: GesturePoint,
        lineEnd: GesturePoint,
    ): Float {
        val dx = lineEnd.x - lineStart.x
        val dy = lineEnd.y - lineStart.y
        val lenSq = dx * dx + dy * dy
        if (lenSq <= 1e-6f) return p.distanceTo(lineStart)
        val cross = abs(dy * p.x - dx * p.y + lineEnd.x * lineStart.y - lineEnd.y * lineStart.x)
        return cross / sqrt(lenSq)
    }
}
