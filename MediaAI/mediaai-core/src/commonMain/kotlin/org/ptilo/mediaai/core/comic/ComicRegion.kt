package org.ptilo.mediaai.core.comic

import kotlinx.serialization.Serializable

@Serializable
data class OcrTextRegion(
    val text: String,
    val cx: Float,
    val cy: Float,
    val width: Float,
    val height: Float,
    val angle: Float,
    val orientation: Int, // 0 = horizontal, 1 = vertical
    val prob: Float,
    val corners: List<Pair<Float, Float>> = emptyList(),
    val recogConfidence: Float = 1f
)

fun OcrTextRegion.scaledBy(factor: Float): OcrTextRegion {
    if (factor == 1f) return this
    return copy(
        cx = cx * factor,
        cy = cy * factor,
        width = width * factor,
        height = height * factor,
        corners = corners.map { (x, y) -> (x * factor) to (y * factor) }
    )
}

@Serializable
data class DetectionBox(
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
    val score: Float,
    val classId: Int // 0 = text, 1 = balloon
)

class TextMask(
    val width: Int,
    val height: Int,
    val data: FloatArray
) {
    fun isText(x: Int, y: Int, threshold: Float = 0.5f): Boolean {
        if (x !in 0 until width || y !in 0 until height) return false
        return data[y * width + x] >= threshold
    }
}

@Serializable
data class MangaBubbleTranslation(
    val index: Int,
    val original: String,
    val translated: String
)
