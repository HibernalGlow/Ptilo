package org.ptilo.core.domain

import kotlinx.serialization.Serializable

/**
 * 统一的小组件面板标识符：
 * 首发用于「我的 (ME)」，后续「发现」「数据中心」「动态推荐画师」可直接复用同一套持久化与布局引擎。
 */
object PtiloWidgetBoardIds {
    const val ME = "me"
    const val DISCOVER = "discover"
    const val STATS = "stats"
    const val FOLLOWING_RECOMMENDED_ARTISTS = "following_recommended_artists"
    const val SEARCH = "search"
}

/**
 * 小组件占用的网格跨度（列数 × 行数）。
 * 派生排布引擎只持久化顺序与跨度，不存绝对坐标，从而在手机 / 平板 / 桌面间自适应无冲突。
 */
@Serializable
data class WidgetSpan(
    val cols: Int,
    val rows: Int
) {
    val label: String get() = "${cols}×${rows}"

    companion object {
        val COMPACT_1X1 = WidgetSpan(cols = 1, rows = 1)
        val WIDE_2X1 = WidgetSpan(cols = 2, rows = 1)
        val WIDE_3X1 = WidgetSpan(cols = 3, rows = 1)
        val SQUARE_2X2 = WidgetSpan(cols = 2, rows = 2)
        val BANNER_4X1 = WidgetSpan(cols = 4, rows = 1)
        val EXPANDED_4X2 = WidgetSpan(cols = 4, rows = 2)

        const val MIN_COLS = 1
        const val MAX_COLS = 6
        const val MIN_ROWS = 1
        const val MAX_ROWS = 4
    }
}

/**
 * 单个小组件在面板中的持久化配置。
 */
@Serializable
data class WidgetPlacement(
    val id: String,
    val cols: Int = 2,
    val rows: Int = 1,
    val visible: Boolean = true
) {
    val span: WidgetSpan
        get() = WidgetSpan(
            cols = cols.coerceIn(WidgetSpan.MIN_COLS, WidgetSpan.MAX_COLS),
            rows = rows.coerceIn(WidgetSpan.MIN_ROWS, WidgetSpan.MAX_ROWS)
        )

    fun withSpan(next: WidgetSpan): WidgetPlacement = copy(
        cols = next.cols.coerceIn(WidgetSpan.MIN_COLS, WidgetSpan.MAX_COLS),
        rows = next.rows.coerceIn(WidgetSpan.MIN_ROWS, WidgetSpan.MAX_ROWS)
    )
}

/**
 * 某个页面的小组件面板布局配置。
 */
@Serializable
data class WidgetBoardLayout(
    val items: List<WidgetPlacement> = emptyList()
)

fun defaultPtiloWidgetBoards(): Map<String, WidgetBoardLayout> = emptyMap()
