package org.ptilo.mediaai.comic

import org.ptilo.mediaai.core.comic.DetectionBox
import org.ptilo.mediaai.core.comic.OcrTextRegion
import kotlin.math.max
import kotlin.math.min

object BubbleAreaFinder {

    /**
     * 将检测出的文字框 (classId=0) 与气泡框 (classId=1) 进行几何关联与空间拓展，
     * 并统一按日漫阅读顺序（由上至下、由右至左）输出 OcrTextRegion 列表。
     */
    fun matchBoxesToBubbles(
        boxes: List<DetectionBox>
    ): List<OcrTextRegion> {
        val balloons = boxes.filter { it.classId == 1 }
        val texts = boxes.filter { it.classId == 0 }

        // 若同时存在文字框和气泡框，以文字框为核心，用相交气泡扩展边界
        val sourceBoxes = if (texts.isNotEmpty()) {
            texts.map { textBox ->
                // 查找包含或最大相交的气泡框
                val enclosingBalloon = balloons.firstOrNull { b ->
                    textBox.x1 >= b.x1 - 10f && textBox.x2 <= b.x2 + 10f &&
                            textBox.y1 >= b.y1 - 10f && textBox.y2 <= b.y2 + 10f
                } ?: balloons.maxByOrNull { b -> computeIoU(textBox, b) }
                    ?.takeIf { computeIoU(textBox, it) > 0.15f }

                if (enclosingBalloon != null) {
                    // 采用气泡框的边界作为可排版区域，保留文字框的高置信度
                    textBox.copy(
                        x1 = min(textBox.x1, enclosingBalloon.x1),
                        y1 = min(textBox.y1, enclosingBalloon.y1),
                        x2 = max(textBox.x2, enclosingBalloon.x2),
                        y2 = max(textBox.y2, enclosingBalloon.y2),
                        score = max(textBox.score, enclosingBalloon.score)
                    )
                } else {
                    textBox
                }
            }
        } else if (balloons.isNotEmpty()) {
            balloons
        } else {
            boxes
        }

        val regions = sourceBoxes.map { box ->
            val w = max(1f, box.x2 - box.x1)
            val h = max(1f, box.y2 - box.y1)
            val cx = box.x1 + w / 2f
            val cy = box.y1 + h / 2f
            val orientation = if (h > w * 1.2f) 1 else 0

            OcrTextRegion(
                text = "",
                cx = cx,
                cy = cy,
                width = w,
                height = h,
                angle = 0f,
                orientation = orientation,
                prob = box.score,
                corners = listOf(
                    box.x1 to box.y1,
                    box.x2 to box.y1,
                    box.x2 to box.y2,
                    box.x1 to box.y2
                )
            )
        }

        return mangaReadingOrder(regions)
    }

    /**
     * 日漫标准阅读顺序：
     * cy 升序贪心分行，每一行内按 cx 由右至左倒序排列。
     */
    fun mangaReadingOrder(regions: List<OcrTextRegion>): List<OcrTextRegion> {
        if (regions.size <= 1) return regions
        val byCy = regions.sortedBy { it.cy }
        val rows = mutableListOf<MutableList<OcrTextRegion>>()
        for (r in byCy) {
            val cur = rows.lastOrNull()
            if (cur == null) {
                rows += mutableListOf(r)
                continue
            }
            val rowBottom = cur.maxOf { it.cy + it.height / 2f }
            if (r.cy - r.height / 2f < rowBottom) {
                cur += r
            } else {
                rows += mutableListOf(r)
            }
        }
        return rows.flatMap { row -> row.sortedByDescending { it.cx } }
    }

    private fun computeIoU(a: DetectionBox, b: DetectionBox): Float {
        val interX1 = max(a.x1, b.x1)
        val interY1 = max(a.y1, b.y1)
        val interX2 = min(a.x2, b.x2)
        val interY2 = min(a.y2, b.y2)

        val interArea = max(0f, interX2 - interX1) * max(0f, interY2 - interY1)
        val areaA = max(0f, a.x2 - a.x1) * max(0f, a.y2 - a.y1)
        val areaB = max(0f, b.x2 - b.x1) * max(0f, b.y2 - b.y1)
        val union = areaA + areaB - interArea
        return if (union > 0f) interArea / union else 0f
    }
}

