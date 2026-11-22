package org.nsh07.pomodoro.ui.widgets

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import org.nsh07.pomodoro.ui.PtiloWindowTier
import org.ptilo.core.domain.WidgetPlacement
import org.ptilo.core.domain.WidgetSpan

/**
 * 小组件响应式尺寸分级：
 * 每个小组件根据实际分配到的网格跨度自动切换布局与就地操作密度，无需进入二级页面。
 */
enum class PtiloWidgetSizeClass {
    /** 1×1 紧凑磁贴：核心数值 / 快捷状态 / 一键触发 */
    COMPACT,
    /** 2×1 或 4×1 宽条控制：标题 + 内联胶囊切换 / 实时进度条 */
    WIDE,
    /** 2×2 或 3×2 标准微面板：多组就地控件 / 缩略图条 / 迷你统计 */
    MEDIUM,
    /** 4×2 宽幅画布：完整横向预览 / 多列画师或发现模块 */
    EXPANDED
}

/**
 * 小组件卡片的 M3E 语义色阶角色。
 */
enum class PtiloWidgetAccentRole {
    PRIMARY,
    SECONDARY,
    TERTIARY,
    NEUTRAL
}

/**
 * 传入每个小组件内容渲染器的响应式上下文。
 */
data class PtiloWidgetScope(
    val id: String,
    val effectiveSpan: WidgetSpan,
    val declaredSpan: WidgetSpan,
    val sizeClass: PtiloWidgetSizeClass,
    val widthDp: Dp,
    val heightDp: Dp,
    val isEditing: Boolean,
    val flexibleHeight: Boolean = false
) {
    val isCompact: Boolean get() = sizeClass == PtiloWidgetSizeClass.COMPACT
    val isWide: Boolean get() = sizeClass == PtiloWidgetSizeClass.WIDE
    val isMedium: Boolean get() = sizeClass == PtiloWidgetSizeClass.MEDIUM
    val isExpanded: Boolean get() = sizeClass == PtiloWidgetSizeClass.EXPANDED
    val supportsRichControls: Boolean get() = effectiveSpan.cols >= 2 || effectiveSpan.rows >= 2
}

/**
 * 单个小组件的元数据与渲染注册项。
 * 「我的」「发现」「数据中心」「动态推荐画师」共享同一注册契约，支持跨面板复用。
 */
data class PtiloWidgetDescriptor(
    val id: String,
    val title: String,
    val subtitle: String,
    val defaultSpan: WidgetSpan,
    val supportedSpans: List<WidgetSpan>,
    val accentRole: PtiloWidgetAccentRole = PtiloWidgetAccentRole.PRIMARY,
    val flexibleHeight: Boolean = false,
    val content: @Composable PtiloWidgetScope.() -> Unit
) {
    fun toDefaultPlacement(): WidgetPlacement = WidgetPlacement(
        id = id,
        cols = defaultSpan.cols,
        rows = defaultSpan.rows,
        visible = true
    )
}

fun resolveWidgetSizeClass(effectiveSpan: WidgetSpan): PtiloWidgetSizeClass = when {
    effectiveSpan.cols >= 4 && effectiveSpan.rows >= 2 -> PtiloWidgetSizeClass.EXPANDED
    effectiveSpan.cols >= 2 && effectiveSpan.rows >= 2 -> PtiloWidgetSizeClass.MEDIUM
    effectiveSpan.cols >= 2 -> PtiloWidgetSizeClass.WIDE
    else -> PtiloWidgetSizeClass.COMPACT
}

fun defaultWidgetColumnsForTier(windowTier: PtiloWindowTier): Int = when (windowTier) {
    PtiloWindowTier.PHONE -> 2
    PtiloWindowTier.TABLET -> 4
    PtiloWindowTier.DESKTOP -> 4
}

/**
 * 从小组件支持的尺寸列表中筛选当前列数下有效的尺寸档位，并去重排序。
 */
fun availableSpansForColumns(
    supportedSpans: List<WidgetSpan>,
    columns: Int
): List<WidgetSpan> {
    val filtered = supportedSpans.filter { it.cols <= columns }
    return (filtered.ifEmpty {
        supportedSpans.map { it.copy(cols = it.cols.coerceAtMost(columns)) }
    }).distinct().sortedWith(compareBy<WidgetSpan> { it.cols * it.rows }.thenBy { it.cols })
}
