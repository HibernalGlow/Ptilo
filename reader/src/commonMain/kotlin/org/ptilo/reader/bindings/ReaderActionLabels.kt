package org.ptilo.reader.bindings

/*
 * Kototoro / Operation bindings 注释停用，目前暂时用不上。
 */
/*

/** Human labels for every reader action id, used by the binding editor and radial slot editor. */

private val labels: Map<String, String> = mapOf(
    ReaderActions.NEXT_PAGE to "下一页",
    ReaderActions.PREVIOUS_PAGE to "上一页",
    ReaderActions.FIRST_PAGE to "第一页",
    ReaderActions.LAST_PAGE to "最后一页",
    ReaderActions.PAGE_LEFT to "向左翻页",
    ReaderActions.PAGE_RIGHT to "向右翻页",
    ReaderActions.NEXT_BOOK to "下一部作品",
    ReaderActions.PREVIOUS_BOOK to "上一部作品",
    ReaderActions.ZOOM_IN to "放大",
    ReaderActions.ZOOM_OUT to "缩小",
    ReaderActions.FIT_WINDOW to "适应窗口",
    ReaderActions.ACTUAL_SIZE to "原始尺寸",
    ReaderActions.RESET_VIEW to "重置视图",
    ReaderActions.FULLSCREEN to "全屏",
    ReaderActions.TOGGLE_READING_DIRECTION to "切换阅读方向",
    ReaderActions.TOGGLE_BOOK_MODE to "单页/双页切换",
    ReaderActions.ROTATE_CLOCKWISE to "顺时针旋转",
    ReaderActions.ROTATE_180 to "旋转 180°",
    ReaderActions.TOGGLE_CONTROLS to "唤出/收起工具栏",
    ReaderActions.OPEN_SETTINGS to "打开设置",
    ReaderActions.OPEN_RADIAL_MENU to "打开轮盘菜单",
    ReaderActions.CONFIRM_RADIAL_MENU to "确认轮盘选择",
    ReaderActions.TOGGLE_LIBRARY to "切换书库",
)

/** Fall back to the raw id so unknown/custom actions remain visible. */
fun readerActionLabel(actionId: String): String = labels[actionId] ?: actionId

/** Stable option list for editor dropdowns, covering all known reader actions. */
val readerActionOptions: List<Pair<String, String>> =
    ReaderActions.all.sorted().map { it to readerActionLabel(it) }

*/
