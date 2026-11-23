package org.ptilo.mediaai.runtime.onnx

import kotlinx.coroutines.ensureActive
import org.ptilo.mediaai.core.comic.DetectionBox
import org.ptilo.mediaai.core.comic.TextMask
import org.ptilo.mediaai.core.image.ColorRgb
import org.ptilo.mediaai.core.image.MediaImageBuffer
import org.ptilo.mediaai.core.image.SimpleMediaImageBuffer
import java.io.File
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.min

data class DetectionResult(
    val boxes: List<DetectionBox>,
    val mask: TextMask?
)

class ComicTextDetectorRunner(
    private val session: OnnxSessionHandle
) {
    companion object {
        const val INPUT_SIZE = 1024
        const val DEFAULT_CONF_THRESHOLD = 0.4f
        const val DEFAULT_IOU_THRESHOLD = 0.35f
        const val MASK_THRESHOLD = 0.5f
    }

    suspend fun detect(
        image: MediaImageBuffer,
        confThreshold: Float = DEFAULT_CONF_THRESHOLD,
        iouThreshold: Float = DEFAULT_IOU_THRESHOLD
    ): DetectionResult {
        coroutineContext.ensureActive()

        val scale = min(INPUT_SIZE.toFloat() / image.width, INPUT_SIZE.toFloat() / image.height)
        val scaledW = (image.width * scale).toInt().coerceAtMost(INPUT_SIZE)
        val scaledH = (image.height * scale).toInt().coerceAtMost(INPUT_SIZE)
        val padX = (INPUT_SIZE - scaledW) / 2f
        val padY = (INPUT_SIZE - scaledH) / 2f

        val inputFloats = FloatArray(1 * 3 * INPUT_SIZE * INPUT_SIZE)
        val rOffset = 0
        val gOffset = INPUT_SIZE * INPUT_SIZE
        val bOffset = 2 * INPUT_SIZE * INPUT_SIZE

        for (y in 0 until scaledH) {
            val srcY = ((y / scale).toInt()).coerceIn(0, image.height - 1)
            val destY = (padY + y).toInt()
            for (x in 0 until scaledW) {
                val srcX = ((x / scale).toInt()).coerceIn(0, image.width - 1)
                val destX = (padX + x).toInt()
                val pixel = image.getPixel(srcX, srcY)
                val idx = destY * INPUT_SIZE + destX
                inputFloats[rOffset + idx] = pixel.r / 255.0f
                inputFloats[gOffset + idx] = pixel.g / 255.0f
                inputFloats[bOffset + idx] = pixel.b / 255.0f
            }
        }

        val inputName = session.inputNames.firstOrNull() ?: "images"
        val inputs = mapOf(
            inputName to OnnxTensorData(
                shape = longArrayOf(1, 3, INPUT_SIZE.toLong(), INPUT_SIZE.toLong()),
                floatData = inputFloats
            )
        )

        val outputs = session.run(inputs)
        val blkName = session.outputNames.firstOrNull { it.contains("blk", ignoreCase = true) }
            ?: session.outputNames.firstOrNull()
            ?: throw IllegalStateException("No outputs found in CTD session")

        val blkData = outputs[blkName]?.floatData
            ?: throw IllegalStateException("Failed to read CTD detection output")

        val candidates = mutableListOf<DetectionBox>()
        val numAnchors = blkData.size / 7
        for (i in 0 until numAnchors) {
            val off = i * 7
            val obj = blkData[off + 4]
            if (obj < confThreshold) continue

            val textScore = blkData[off + 5]
            val balloonScore = blkData[off + 6]
            val maxCls = max(textScore, balloonScore)
            val conf = obj * maxCls
            if (conf < confThreshold) continue

            val clsId = if (textScore >= balloonScore) 0 else 1
            val cx = blkData[off]
            val cy = blkData[off + 1]
            val w = blkData[off + 2]
            val h = blkData[off + 3]

            val origX1 = ((cx - w / 2f - padX) / scale).coerceIn(0f, image.width.toFloat())
            val origY1 = ((cy - h / 2f - padY) / scale).coerceIn(0f, image.height.toFloat())
            val origX2 = ((cx + w / 2f - padX) / scale).coerceIn(0f, image.width.toFloat())
            val origY2 = ((cy + h / 2f - padY) / scale).coerceIn(0f, image.height.toFloat())

            candidates.add(
                DetectionBox(
                    x1 = origX1,
                    y1 = origY1,
                    x2 = origX2,
                    y2 = origY2,
                    score = conf,
                    classId = clsId
                )
            )
        }

        val kept = nms(candidates, iouThreshold)
        val maskOutputName = session.outputNames.firstOrNull { it.contains("mask", ignoreCase = true) }
        val maskData = maskOutputName?.let { outputs[it]?.floatData }
        val textMask = if (maskData != null) {
            TextMask(INPUT_SIZE, INPUT_SIZE, maskData)
        } else null

        return DetectionResult(kept, textMask)
    }

    private fun nms(boxes: List<DetectionBox>, iouThreshold: Float): List<DetectionBox> {
        val sorted = boxes.sortedByDescending { it.score }.toMutableList()
        val kept = mutableListOf<DetectionBox>()

        while (sorted.isNotEmpty()) {
            val best = sorted.removeAt(0)
            kept.add(best)
            sorted.removeAll { other -> computeIoU(best, other) > iouThreshold }
        }
        return kept
    }

    private fun computeIoU(a: DetectionBox, b: DetectionBox): Float {
        val interX1 = max(a.x1, b.x1)
        val interY1 = max(a.y1, b.y1)
        val interX2 = min(a.x2, b.x2)
        val interY2 = min(a.y2, b.y2)

        val interArea = max(0f, interX2 - interX1) * max(0f, interY2 - interY1)
        val areaA = (a.x2 - a.x1) * (a.y2 - a.y1)
        val areaB = (b.x2 - b.x1) * (b.y2 - b.y1)
        val union = areaA + areaB - interArea
        return if (union > 0f) interArea / union else 0f
    }
}
