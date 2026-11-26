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
 * StackReviewEngine 可自定义物理与布局参数：
 * 默认值按移动端 400×890dp 可视区与 MD3E 弹簧手感选定，并完整开放调参空间。
 */
@Immutable
data class StackReviewConfig(
    /** 短拖切换下一张的距离阈值（占 Dmax 比例，默认 18%） */
    val switchThresholdFraction: Float = 0.18f,
    /** 长拖完整展开多卡的距离阈值（占 Dmax 比例，默认 68%） */
    val expandThresholdFraction: Float = 0.68f,
    /** 快速甩动触发短切换的纵向速度阈值（px/s），仅触发 Switch 不误触 Expand */
    val switchVelocityPxPerSec: Float = 1300f,
    /** 堆叠态第一张背景卡的基础露边距离（dp） */
    val peekDistanceDp: Float = 12f,
    /** 堆叠态几何级数露边衰减系数 r（0.30 ~ 0.70） */
    val peekDecayRatio: Float = 0.48f,
    /** 堆叠与过渡时同时渲染的背景卡片层数（2 ~ 4） */
    val visibleBackgroundCards: Int = 3,
    /** 展开态单张卡片占视口高度的比例（默认 44%，保证首屏完整看到 2 张卡） */
    val expandedCardHeightFraction: Float = 0.44f,
    /** 展开态卡片之间的垂直间距（dp） */
    val expandedCardSpacingDp: Float = 12f,
    /** 展开插值 smoothstep 起始进度（早期以揭示为主，后期向展开布局过渡） */
    val expandSmoothstepStart: Float = 0.30f,
    /** 弹簧阻尼比（0.65 ~ 1.00，默认 0.88 兼顾利落回弹与克制过冲） */
    val springDampingRatio: Float = 0.88f,
    /** 弹簧刚度（180 ~ 700，默认 380 对应 Medium / MediumLow 手感） */
    val springStiffness: Float = 380f,
    /** 拖拽时是否叠加轻微倾斜旋转 */
    val enableRotation: Boolean = true,
    /** 超过 Dmax 或反向拖拽时是否启用橡皮筋阻尼 */
    val enableRubberBand: Boolean = true,
) {
    fun normalized(): StackReviewConfig {
        val safeSwitch = switchThresholdFraction.coerceIn(0.10f, 0.45f)
        val safeExpand = expandThresholdFraction.coerceIn((safeSwitch + 0.15f).coerceAtMost(0.90f), 0.90f)
        return copy(
            switchThresholdFraction = safeSwitch,
            expandThresholdFraction = safeExpand,
            switchVelocityPxPerSec = switchVelocityPxPerSec.coerceIn(600f, 2600f),
            peekDistanceDp = peekDistanceDp.coerceIn(6f, 24f),
            peekDecayRatio = peekDecayRatio.coerceIn(0.30f, 0.70f),
            visibleBackgroundCards = visibleBackgroundCards.coerceIn(2, 4),
            expandedCardHeightFraction = expandedCardHeightFraction.coerceIn(0.34f, 0.56f),
            expandedCardSpacingDp = expandedCardSpacingDp.coerceIn(6f, 24f),
            expandSmoothstepStart = expandSmoothstepStart.coerceIn(0.15f, 0.55f),
            springDampingRatio = springDampingRatio.coerceIn(0.65f, 1.0f),
            springStiffness = springStiffness.coerceIn(180f, 700f),
        )
    }
}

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
