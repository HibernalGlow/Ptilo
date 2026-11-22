package org.nsh07.pomodoro.ui.widgets

import org.ptilo.core.domain.WidgetBoardLayout
import org.ptilo.core.domain.WidgetPlacement
import kotlin.math.hypot

/**
 * 派生排布后的单个小组件网格矩形（0-based 行列坐标）。
 */
data class WidgetSlotRect(
    val id: String,
    val index: Int,
    val col: Int,
    val row: Int,
    val colSpan: Int,
    val rowSpan: Int
)

/**
 * 派生排布结果：包含所有可见小组件的网格坐标及总行数。
 */
data class WidgetPackResult(
    val rects: List<WidgetSlotRect>,
    val totalRows: Int,
    val columns: Int
)

/**
 * 将已保存的面板配置与当前版本默认小组件列表合并：
 * - 保留用户已调整的顺序、跨度与显隐状态；
 * - 自动剔除已下线的未知 ID；
 * - 将新版本新增的默认小组件追加到末尾。
 */
fun resolveWidgetBoard(
    saved: WidgetBoardLayout?,
    defaults: List<WidgetPlacement>
): List<WidgetPlacement> {
    if (saved == null || saved.items.isEmpty()) return defaults
    val defaultById = defaults.associateBy { it.id }
    val seen = HashSet<String>()
    val merged = ArrayList<WidgetPlacement>(defaults.size)
    for (item in saved.items) {
        if (item.id in defaultById && seen.add(item.id)) {
            merged += item
        }
    }
    for (fallback in defaults) {
        if (seen.add(fallback.id)) {
            merged += fallback
        }
    }
    return merged
}

/**
 * 派生排布算法（Derived Packing，保持单调阅读顺序）：
 * - 输入有序的 [items] 与当前视口列数 [columns]，输出确定性的无碰撞网格坐标；
 * - 保持单调阅读序（第 n 个组件的起点不早于第 n-1 个组件），确保拖拽重排时的位置反馈直觉、不乱跳；
 * - 当组件声明的跨度超过当前列数时自动压缩到 [columns]（例如 4×2 在手机 2 列下自动适配为 2×2）。
 */
fun packWidgetSlots(
    items: List<WidgetPlacement>,
    columns: Int
): WidgetPackResult {
    val safeCols = columns.coerceAtLeast(1)
    if (items.isEmpty()) return WidgetPackResult(emptyList(), totalRows = 0, columns = safeCols)

    val occupied = ArrayList<BooleanArray>()
    fun ensureRows(neededRows: Int) {
        while (occupied.size < neededRows) {
            occupied.add(BooleanArray(safeCols))
        }
    }

    fun canPlace(row: Int, col: Int, colSpan: Int, rowSpan: Int): Boolean {
        if (col + colSpan > safeCols) return false
        ensureRows(row + rowSpan)
        for (r in row until row + rowSpan) {
            for (c in col until col + colSpan) {
                if (occupied[r][c]) return false
            }
        }
        return true
    }

    fun markOccupied(row: Int, col: Int, colSpan: Int, rowSpan: Int) {
        ensureRows(row + rowSpan)
        for (r in row until row + rowSpan) {
            for (c in col until col + colSpan) {
                occupied[r][c] = true
            }
        }
    }

    val rects = ArrayList<WidgetSlotRect>(items.size)
    var cursorRow = 0
    var cursorCol = 0
    var maxRowUsed = 0

    items.forEachIndexed { index, item ->
        val colSpan = item.span.cols.coerceIn(1, safeCols)
        val rowSpan = item.span.rows.coerceIn(1, 4)

        var r = cursorRow
        var c = cursorCol
        while (!canPlace(r, c, colSpan, rowSpan)) {
            c++
            if (c + colSpan > safeCols) {
                r++
                c = 0
            }
        }

        markOccupied(r, c, colSpan, rowSpan)
        rects += WidgetSlotRect(
            id = item.id,
            index = index,
            col = c,
            row = r,
            colSpan = colSpan,
            rowSpan = rowSpan
        )
        maxRowUsed = maxOf(maxRowUsed, r + rowSpan)
        // 推进单调阅读游标
        cursorRow = r
        cursorCol = c + colSpan
        if (cursorCol >= safeCols) {
            cursorRow++
            cursorCol = 0
        }
    }

    return WidgetPackResult(rects = rects, totalRows = maxRowUsed, columns = safeCols)
}

/**
 * 根据拖拽中卡片的中心坐标，计算目标插入索引：
 * 优先命中中心点落入的槽位；若落入空隙则取欧氏距离最近的槽位。
 */
fun resolveWidgetDragTargetIndex(
    dragCenterX: Float,
    dragCenterY: Float,
    rects: List<WidgetSlotRect>,
    cellWidthPx: Float,
    cellHeightPx: Float,
    spacingPx: Float,
    currentIndex: Int,
    rowTopsPx: FloatArray? = null,
    rowHeightsPx: FloatArray? = null
): Int {
    if (rects.isEmpty() || cellWidthPx <= 0f || cellHeightPx <= 0f) return currentIndex

    var bestIndex = currentIndex
    var bestDistance = Float.MAX_VALUE

    for (rect in rects) {
        val left = rect.col * (cellWidthPx + spacingPx)
        val top = if (rowTopsPx != null && rect.row in rowTopsPx.indices) {
            rowTopsPx[rect.row]
        } else {
            rect.row * (cellHeightPx + spacingPx)
        }
        val width = rect.colSpan * cellWidthPx + (rect.colSpan - 1) * spacingPx
        val height = if (rowHeightsPx != null && rect.row in rowHeightsPx.indices) {
            var sum = (rect.rowSpan - 1) * spacingPx
            for (r in rect.row until (rect.row + rect.rowSpan).coerceAtMost(rowHeightsPx.size)) {
                sum += rowHeightsPx[r]
            }
            sum
        } else {
            rect.rowSpan * cellHeightPx + (rect.rowSpan - 1) * spacingPx
        }
        val right = left + width
        val bottom = top + height

        if (dragCenterX in left..right && dragCenterY in top..bottom) {
            return rect.index
        }

        val cx = left + width * 0.5f
        val cy = top + height * 0.5f
        val dist = hypot(dragCenterX - cx, dragCenterY - cy)
        if (dist < bestDistance) {
            bestDistance = dist
            bestIndex = rect.index
        }
    }
    return bestIndex
}
