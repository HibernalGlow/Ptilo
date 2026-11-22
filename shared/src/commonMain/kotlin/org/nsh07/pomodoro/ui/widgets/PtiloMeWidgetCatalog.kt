package org.nsh07.pomodoro.ui.widgets

import org.ptilo.core.domain.WidgetPlacement
import org.ptilo.core.domain.WidgetSpan

/**
 * 「我的 (Me)」小组件面板的标准 ID 定义。
 */
object MeWidgetIds {
    const val LIBRARY = "me_library"
    const val DOWNLOADS = "me_downloads"
    const val CARD_STYLE = "me_card_style"
    const val APPEARANCE = "me_appearance"
    const val DOCK_NAV = "me_dock_nav"
    const val SYSTEM_QUICK = "me_system_quick"
    const val QUICK_REVIEW = "me_quick_review"
    const val STATISTICS = "me_statistics"
    const val FOLLOWING_ARTISTS = "me_following_artists"
}

/**
 * 「我的」页默认小组件编排：
 * - 桌面/平板 4 列下 0 空隙紧密拼合（Row 0-1: 收藏 2×2 + 下载 2×1 + 卡片 2×1；Row 2-3: 外观 2×2 + Dock 2×1 + 网络系统 2×1；Row 4: 快速回顾 2×1 + 数据中心 1×1 + 关注画师 1×1）；
 * - 手机 2 列下自动折行且保持 0 空隙。
 */
val DEFAULT_ME_WIDGET_PLACEMENTS: List<WidgetPlacement> = listOf(
    WidgetPlacement(id = MeWidgetIds.LIBRARY, cols = 2, rows = 2, visible = true),
    WidgetPlacement(id = MeWidgetIds.DOWNLOADS, cols = 2, rows = 1, visible = true),
    WidgetPlacement(id = MeWidgetIds.CARD_STYLE, cols = 2, rows = 1, visible = true),
    WidgetPlacement(id = MeWidgetIds.APPEARANCE, cols = 2, rows = 2, visible = true),
    WidgetPlacement(id = MeWidgetIds.DOCK_NAV, cols = 2, rows = 1, visible = true),
    WidgetPlacement(id = MeWidgetIds.SYSTEM_QUICK, cols = 2, rows = 1, visible = true),
    WidgetPlacement(id = MeWidgetIds.QUICK_REVIEW, cols = 2, rows = 1, visible = true),
    WidgetPlacement(id = MeWidgetIds.STATISTICS, cols = 1, rows = 1, visible = true),
    WidgetPlacement(id = MeWidgetIds.FOLLOWING_ARTISTS, cols = 1, rows = 1, visible = true)
)

internal val ME_STANDARD_SPANS = listOf(
    WidgetSpan.COMPACT_1X1,
    WidgetSpan.WIDE_2X1,
    WidgetSpan.WIDE_3X1,
    WidgetSpan.BANNER_4X1,
    WidgetSpan.SQUARE_2X2,
    WidgetSpan.EXPANDED_4X2
)

internal val ME_COMPACT_TO_SQUARE_SPANS = listOf(
    WidgetSpan.COMPACT_1X1,
    WidgetSpan.WIDE_2X1,
    WidgetSpan.WIDE_3X1,
    WidgetSpan.BANNER_4X1,
    WidgetSpan.SQUARE_2X2
)
