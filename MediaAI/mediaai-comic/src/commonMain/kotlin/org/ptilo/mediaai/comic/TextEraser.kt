package org.ptilo.mediaai.comic

import org.ptilo.mediaai.core.comic.OcrTextRegion
import org.ptilo.mediaai.core.comic.TextMask
import org.ptilo.mediaai.core.image.ColorRgb
import org.ptilo.mediaai.core.image.MediaImageBuffer
import kotlin.math.abs
import kotlin.math.roundToInt

object TextEraser {

    private const val AABB_PAD_PX = 2
    private const val INK_THRESHOLD = 64
    private const val DILATE_PX = 1
    private const val BG_SAMPLE_MARGIN_PX = 6
    private const val BG_SAMPLE_STEP_PX = 2

    fun eraseText(
        image: MediaImageBuffer,
        regions: List<OcrTextRegion>,
        textMask: TextMask? = null,
        pxScale: Float = 1f
    ) {
        val pad = scaledPx(AABB_PAD_PX, pxScale)
        val dilate = scaledPx(DILATE_PX, pxScale)

        val bgColors = regions.map { sampleBackgroundColor(image, it, pxScale) }
        for (i in regions.indices) {
            val region = regions[i]
            val bgColor = bgColors[i]
            if (textMask != null) {
                eraseRegionByMask(image, region, bgColor, textMask, pad, dilate)
            } else {
                eraseRegionByThreshold(image, region, bgColor, pad, dilate)
            }
        }
    }

    private fun eraseRegionByMask(
        image: MediaImageBuffer,
        region: OcrTextRegion,
        bgColor: ColorRgb,
        textMask: TextMask,
        pad: Int,
        dilate: Int
    ) {
        val aabb = regionAabb(region, image.width, image.height, pad) ?: return
        val x0 = aabb[0]
        val y0 = aabb[1]
        val x1 = aabb[2]
        val y1 = aabb[3]
        val w = x1 - x0 + 1
        val h = y1 - y0 + 1
        if (w <= 1 || h <= 1) return

        var local = BooleanArray(w * h)
        for (dy in 0 until h) {
            val maskY = ((y0 + dy).toFloat() * textMask.height / image.height).toInt().coerceIn(0, textMask.height - 1)
            val dstRow = dy * w
            for (dx in 0 until w) {
                val maskX = ((x0 + dx).toFloat() * textMask.width / image.width).toInt().coerceIn(0, textMask.width - 1)
                if (textMask.isText(maskX, maskY)) {
                    local[dstRow + dx] = true
                }
            }
        }

        repeat(dilate) { local = dilate8(local, w, h) }

        for (dy in 0 until h) {
            for (dx in 0 until w) {
                if (local[dy * w + dx]) {
                    image.setPixel(x0 + dx, y0 + dy, bgColor)
                }
            }
        }
    }

    private fun eraseRegionByThreshold(
        image: MediaImageBuffer,
        region: OcrTextRegion,
        bgColor: ColorRgb,
        pad: Int,
        dilate: Int
    ) {
        val aabb = regionAabb(region, image.width, image.height, pad) ?: return
        val x0 = aabb[0]
        val y0 = aabb[1]
        val x1 = aabb[2]
        val y1 = aabb[3]
        val w = x1 - x0 + 1
        val h = y1 - y0 + 1
        if (w <= 1 || h <= 1) return

        var mask = BooleanArray(w * h)
        for (dy in 0 until h) {
            for (dx in 0 until w) {
                val p = image.getPixel(x0 + dx, y0 + dy)
                val dr = abs(p.r - bgColor.r)
                val dg = abs(p.g - bgColor.g)
                val db = abs(p.b - bgColor.b)
                if (maxOf(dr, dg, db) > INK_THRESHOLD) {
                    mask[dy * w + dx] = true
                }
            }
        }

        repeat(dilate) { mask = dilate8(mask, w, h) }

        for (dy in 0 until h) {
            for (dx in 0 until w) {
                if (mask[dy * w + dx]) {
                    image.setPixel(x0 + dx, y0 + dy, bgColor)
                }
            }
        }
    }

    private fun sampleBackgroundColor(
        image: MediaImageBuffer,
        region: OcrTextRegion,
        pxScale: Float
    ): ColorRgb {
        val margin = scaledPx(BG_SAMPLE_MARGIN_PX, pxScale)
        val aabb = regionAabb(region, image.width, image.height, margin) ?: return ColorRgb(255, 255, 255)
        val x0 = aabb[0]
        val y0 = aabb[1]
        val x1 = aabb[2]
        val y1 = aabb[3]

        var sumR = 0L
        var sumG = 0L
        var sumB = 0L
        var count = 0

        val step = scaledPx(BG_SAMPLE_STEP_PX, pxScale)
        for (x in x0..x1 step step) {
            val topP = image.getPixel(x, y0)
            val botP = image.getPixel(x, y1)
            sumR += topP.r + botP.r
            sumG += topP.g + botP.g
            sumB += topP.b + botP.b
            count += 2
        }
        for (y in y0..y1 step step) {
            val leftP = image.getPixel(x0, y)
            val rightP = image.getPixel(x1, y)
            sumR += leftP.r + rightP.r
            sumG += leftP.g + rightP.g
            sumB += leftP.b + rightP.b
            count += 2
        }

        return if (count > 0) {
            ColorRgb((sumR / count).toInt(), (sumG / count).toInt(), (sumB / count).toInt())
        } else {
            ColorRgb(255, 255, 255)
        }
    }

    private fun regionAabb(region: OcrTextRegion, w: Int, h: Int, pad: Int): IntArray? {
        if (region.corners.size < 4) {
            val x0 = (region.cx - region.width / 2f - pad).toInt().coerceIn(0, w - 1)
            val y0 = (region.cy - region.height / 2f - pad).toInt().coerceIn(0, h - 1)
            val x1 = (region.cx + region.width / 2f + pad).toInt().coerceIn(0, w - 1)
            val y1 = (region.cy + region.height / 2f + pad).toInt().coerceIn(0, h - 1)
            return intArrayOf(x0, y0, x1, y1)
        }
        val xs = region.corners.map { it.first }
        val ys = region.corners.map { it.second }
        val x0 = (xs.min().toInt() - pad).coerceIn(0, w - 1)
        val y0 = (ys.min().toInt() - pad).coerceIn(0, h - 1)
        val x1 = (xs.max().toInt() + pad).coerceIn(0, w - 1)
        val y1 = (ys.max().toInt() + pad).coerceIn(0, h - 1)
        return intArrayOf(x0, y0, x1, y1)
    }

    private fun dilate8(src: BooleanArray, w: Int, h: Int): BooleanArray {
        val dst = src.copyOf()
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                if (!src[row + x]) continue
                for (dy in -1..1) {
                    val ny = y + dy
                    if (ny !in 0 until h) continue
                    val nRow = ny * w
                    for (dx in -1..1) {
                        val nx = x + dx
                        if (nx in 0 until w) {
                            dst[nRow + nx] = true
                        }
                    }
                }
            }
        }
        return dst
    }

    private fun scaledPx(px: Int, pxScale: Float): Int = (px * pxScale).roundToInt().coerceAtLeast(1)
}
