package org.nsh07.pomodoro.ui.quickreview.stack

import androidx.compose.runtime.Immutable

/**
 * 卡片栈回顾引擎的显式交互状态机阶段。
 */
enum class ReviewPhase {
    Collapsed,
    Dragging,
    SettlingReturn,
    SettlingSwitch,
    SettlingExpand,
    Expanded,
    SettlingCollapse
}

/**
 * 拖拽释放后由距离与速度共同裁决的目标行为。
 */
enum class SettleTarget {
    Return,
    Switch,
    Expand
}

/**
 * StackReviewEngine 可自定义物理与布局参数，直接复用 core:domain 的持久化模型 [org.ptilo.core.domain.StackReviewSettings]。
 */
typealias StackReviewConfig = org.ptilo.core.domain.StackReviewSettings

/**
 * 当前视口下的有效拖拽与阈值度量（像素单位）。
 */
@Immutable
data class StackMetrics(
    val viewportHeightPx: Float,
    val cardHeightPx: Float,
    val maxDragPx: Float,
    val switchThresholdPx: Float,
    val expandThresholdPx: Float,
)

/**
 * 统一卡片视觉几何模型：每张卡片（当前卡 A 与后续卡 B/C/D）均由进度驱动生成。
 */
@Immutable
data class CardGeometry(
    val offsetY: Float,
    val scale: Float,
    val alpha: Float,
    val rotationZ: Float,
    val elevationDp: Float,
    val cornerRadiusDp: Float,
)

/**
 * 回顾队列卡片包装：UI 引擎只维护稳定 ID 与索引，不直接修改业务数据。
 */
@Immutable
data class StackReviewItem<T>(
    val id: String,
    val content: T,
)

/**
 * 回顾队列不可变快照。
 */
@Immutable
data class StackReviewDeck<T>(
    val items: List<StackReviewItem<T>>,
    val currentIndex: Int = 0,
    val historyIds: List<String> = emptyList(),
) {
    val currentItem: StackReviewItem<T>? get() = items.getOrNull(currentIndex)
    val hasNext: Boolean get() = currentIndex < items.lastIndex
    val canUndo: Boolean get() = historyIds.isNotEmpty()
}
