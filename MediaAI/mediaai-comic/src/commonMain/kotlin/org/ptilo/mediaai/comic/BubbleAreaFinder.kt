package org.ptilo.mediaai.comic

import org.ptilo.mediaai.core.comic.DetectionBox
import org.ptilo.mediaai.core.comic.OcrTextRegion

object BubbleAreaFinder {

    fun matchBoxesToBubbles(
        boxes: List<DetectionBox>
    ): List<OcrTextRegion> {
        val balloons = boxes.filter { it.classId == 1 }
        val texts = boxes.filter { it.classId == 0 }

        return boxes.mapIndexed { idx, box ->
            val w = box.x2 - box.x1
            val h = box.y2 - box.y1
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
    }
}
