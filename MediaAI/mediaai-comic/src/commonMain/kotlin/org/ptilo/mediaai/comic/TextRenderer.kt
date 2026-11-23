package org.ptilo.mediaai.comic

import org.ptilo.mediaai.core.comic.OcrTextRegion
import kotlin.math.max
import kotlin.math.min

data class TextRenderBlock(
    val regionIndex: Int,
    val lines: List<String>,
    val fontSize: Float,
    val strokeWidth: Float,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val isDarkBackground: Boolean
)

object TextRenderer {

    private const val PADDING_RATIO = 0.08f
    private const val MIN_FONT_SIZE = 6f
    private const val MAX_FONT_SIZE = 80f
    private const val ABSOLUTE_MIN_FONT_SIZE = 3f
    private const val LINE_SPACING_MULT = 1.15f

    fun layoutTranslations(
        regions: List<OcrTextRegion>,
        translations: Map<Int, String>,
        pxScale: Float = 1f
    ): List<TextRenderBlock> {
        val blocks = mutableListOf<TextRenderBlock>()

        for ((index, region) in regions.withIndex()) {
            val text = translations[index] ?: continue
            if (text.isBlank()) continue

            val corners = region.corners
            val regionLeft: Float
            val regionTop: Float
            val regionWidth: Float
            val regionHeight: Float

            if (corners.size >= 4) {
                val xs = corners.map { it.first }
                val ys = corners.map { it.second }
                regionLeft = xs.min()
                regionTop = ys.min()
                regionWidth = xs.max() - regionLeft
                regionHeight = ys.max() - regionTop
            } else {
                regionLeft = region.cx - region.width / 2f
                regionTop = region.cy - region.height / 2f
                regionWidth = region.width
                regionHeight = region.height
            }

            val padX = regionWidth * PADDING_RATIO
            val padY = regionHeight * PADDING_RATIO
            val innerWidth = regionWidth - padX * 2
            val innerHeight = regionHeight - padY * 2
            if (innerWidth <= 0f || innerHeight <= 0f) continue

            val fitted = fitFontSizeAndLines(
                text = text,
                targetWidth = innerWidth,
                targetHeight = innerHeight,
                minFontSize = MIN_FONT_SIZE * pxScale,
                maxFontSize = MAX_FONT_SIZE * pxScale
            )

            blocks.add(
                TextRenderBlock(
                    regionIndex = index,
                    lines = fitted.lines,
                    fontSize = fitted.fontSize,
                    strokeWidth = max(1f, fitted.fontSize * 0.15f),
                    x = regionLeft + padX,
                    y = regionTop + padY,
                    width = innerWidth,
                    height = innerHeight,
                    isDarkBackground = false
                )
            )
        }
        return blocks
    }

    private data class FitResult(val fontSize: Float, val lines: List<String>)

    private fun fitFontSizeAndLines(
        text: String,
        targetWidth: Float,
        targetHeight: Float,
        minFontSize: Float,
        maxFontSize: Float
    ): FitResult {
        var low = minFontSize
        var high = maxFontSize
        var bestSize = low
        var bestLines = wrapLines(text, bestSize, targetWidth)

        for (i in 0 until 12) {
            val mid = (low + high) / 2f
            val lines = wrapLines(text, mid, targetWidth)
            val totalH = lines.size * mid * LINE_SPACING_MULT

            if (totalH <= targetHeight) {
                bestSize = mid
                bestLines = lines
                low = mid + 0.5f
            } else {
                high = mid - 0.5f
            }
        }

        if (bestLines.size * bestSize * LINE_SPACING_MULT > targetHeight) {
            val ratio = targetHeight / (bestLines.size * bestSize * LINE_SPACING_MULT)
            bestSize = max(ABSOLUTE_MIN_FONT_SIZE, bestSize * ratio)
            bestLines = wrapLines(text, bestSize, targetWidth)
        }

        return FitResult(bestSize, bestLines)
    }

    private fun wrapLines(text: String, fontSize: Float, maxWidth: Float): List<String> {
        val lines = mutableListOf<String>()
        val charsPerLine = max(1, (maxWidth / fontSize).toInt())
        val clean = text.replace("\r", "")

        for (paragraph in clean.split("\n")) {
            var start = 0
            while (start < paragraph.length) {
                val end = min(start + charsPerLine, paragraph.length)
                lines.add(paragraph.substring(start, end))
                start = end
            }
        }
        return lines.ifEmpty { listOf(text) }
    }
}
