package dev.gestureengine.core

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-Kotlin implementation of the Protractor unistroke vectorization and closed-form
 * optimal angular distance algorithm (Yang Li, CHI 2010), extended with configurable
 * per-template orientation sensitivity so directional commands (`>`, `<`, `V`, `^`, `←`, `→`,
 * `↻`, `↺`) never collide with rotated variants.
 */
object ProtractorMath {

    const val DEFAULT_SAMPLE_COUNT: Int = 64

    /**
     * Resamples [stroke] into exactly [sampleCount] equidistant points along its arc length.
     */
    fun resample(stroke: GestureStroke, sampleCount: Int = DEFAULT_SAMPLE_COUNT): List<GesturePoint> {
        require(sampleCount >= 2) { "sampleCount must be >= 2" }
        val src = stroke.points
        if (src.isEmpty()) return emptyList()
        if (src.size == 1) return List(sampleCount) { src.first() }

        val totalLength = stroke.pathLength()
        if (totalLength <= 1e-5f) {
            return List(sampleCount) { src.first() }
        }

        val interval = totalLength / (sampleCount - 1)
        val result = ArrayList<GesturePoint>(sampleCount)
        result.add(src.first())

        var accumulated = 0f
        var prev = src.first()
        var i = 1
        while (i < src.size && result.size < sampleCount) {
            val curr = src[i]
            val segLen = prev.distanceTo(curr)
            if (segLen <= 1e-6f) {
                i++
                continue
            }
            if (accumulated + segLen >= interval) {
                val t = ((interval - accumulated) / segLen).coerceIn(0f, 1f)
                val interpolated = GesturePoint(
                    x = prev.x + t * (curr.x - prev.x),
                    y = prev.y + t * (curr.y - prev.y),
                    timestampMs = prev.timestampMs + ((curr.timestampMs - prev.timestampMs) * t).toLong(),
                )
                result.add(interpolated)
                prev = interpolated
                accumulated = 0f
            } else {
                accumulated += segLen
                prev = curr
                i++
            }
        }

        while (result.size < sampleCount) {
            result.add(src.last())
        }
        return result
    }

    /**
     * Converts a raw [stroke] into an L2-normalized flat `[x0, y0, x1, y1, ...]` vector centered
     * at the origin. Does NOT rotate to indicative angle so original orientation is preserved.
     */
    fun vectorize(stroke: GestureStroke, sampleCount: Int = DEFAULT_SAMPLE_COUNT): FloatArray {
        val points = resample(stroke, sampleCount)
        if (points.isEmpty()) return FloatArray(0)

        var cx = 0f
        var cy = 0f
        for (p in points) {
            cx += p.x
            cy += p.y
        }
        val invN = 1f / points.size
        cx *= invN
        cy *= invN

        val vector = FloatArray(points.size * 2)
        var sumSq = 0.0
        for (i in points.indices) {
            val dx = points[i].x - cx
            val dy = points[i].y - cy
            vector[i * 2] = dx
            vector[i * 2 + 1] = dy
            sumSq += (dx * dx + dy * dy).toDouble()
        }

        val magnitude = sqrt(sumSq).toFloat()
        if (magnitude > 1e-6f) {
            val invMag = 1f / magnitude
            for (i in vector.indices) {
                vector[i] *= invMag
            }
        }
        return vector
    }

    /**
     * Computes similarity in `[0.0, 1.0]` between two unit-normalized Protractor vectors [v1] and [v2]
     * under [orientationMode].
     *
     * Closed-form optimal rotation angle: `theta = atan2(b, a)` where
     * `a = sum(x1*x2 + y1*y2)` and `b = sum(x1*y2 - y1*x2)`.
     * Under [OrientationMode.Sensitive], `theta` is clamped to `[-maxAngle, +maxAngle]` so
     * slightly tilted human strokes are forgiven while 90°/180° rotated commands stay distinct.
     */
    fun similarity(
        v1: FloatArray,
        v2: FloatArray,
        orientationMode: OrientationMode,
    ): Float {
        if (v1.isEmpty() || v1.size != v2.size) return 0f

        var a = 0.0
        var b = 0.0
        var i = 0
        while (i < v1.size) {
            val x1 = v1[i].toDouble()
            val y1 = v1[i + 1].toDouble()
            val x2 = v2[i].toDouble()
            val y2 = v2[i + 1].toDouble()
            a += x1 * x2 + y1 * y2
            b += x1 * y2 - y1 * x2
            i += 2
        }

        val optimalAngle = atan2(b, a)
        val clampedAngle = when (orientationMode) {
            is OrientationMode.Invariant -> optimalAngle
            is OrientationMode.Sensitive -> {
                val maxRad = orientationMode.maxAngleDegrees.coerceIn(0f, 180f) * PI / 180.0
                optimalAngle.coerceIn(-maxRad, maxRad)
            }
        }

        val cosine = (a * cos(clampedAngle) + b * sin(clampedAngle)).coerceIn(-1.0, 1.0)
        // Map angular distance [0, PI] to normalized score [1.0, 0.0].
        val angularDistance = acos(cosine)
        return (1.0 - angularDistance / PI).toFloat().coerceIn(0f, 1f)
    }
}
