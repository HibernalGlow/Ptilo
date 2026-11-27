package org.nsh07.pomodoro.ui.quickreview.stack

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * StackReviewEngine 状态机与动效调度器：
 * - 维护显式 [ReviewPhase]，在过渡动画期间屏蔽冲突手势；
 * - 维护稳定 ID 恢复与不可变历史栈，短拖/长拖均将 A 压入历史而非删除数据；
 * - 拖拽时 0 延迟跟手，松手后通过可配置 Spring 动画平滑吸附，完成后再提交数据索引。
 */
@Stable
class StackReviewState<T>(
    initialItems: List<StackReviewItem<T>>,
    initialConfig: StackReviewConfig,
    private val scope: CoroutineScope,
    private val onCommitHistory: ((StackReviewItem<T>) -> Unit)? = null,
) {
    var items by mutableStateOf(initialItems)
        private set

    var currentIndex by mutableIntStateOf(0)
        private set

    var historyIds by mutableStateOf<List<String>>(emptyList())
        private set

    var phase by mutableStateOf(ReviewPhase.Collapsed)
        private set

    var config by mutableStateOf(initialConfig.normalized())
        private set

    /** 当前实际渲染的纵向拖拽位移（像素）；拖拽态同步跟手，松手后交由弹簧驱动 */
    private val dragAnim = Animatable(0f)
    private var liveDragOffsetPx by mutableFloatStateOf(0f)
    val dragOffsetPx: Float get() = if (phase == ReviewPhase.Dragging) liveDragOffsetPx else dragAnim.value

    /** 展开/收起过渡进度（0 = Collapsed，1 = Expanded） */
    private val expandAnim = Animatable(0f)
    val expandProgress: Float get() = expandAnim.value

    /** 原始未阻尼累计拖拽量（用于精确橡皮筋计算） */
    private var rawDragAccumulated by mutableFloatStateOf(0f)

    /** 最近一次测量的视口度量 */
    var metrics by mutableStateOf(
        StackGeometry.computeMetrics(
            viewportHeightPx = 1200f,
            cardHeightPx = 800f,
            config = initialConfig
        )
    )
        private set

    private var activeAnimationJob: Job? = null

    val deck: StackReviewDeck<T>
        get() = StackReviewDeck(items = items, currentIndex = currentIndex, historyIds = historyIds)

    val currentItem: StackReviewItem<T>? get() = items.getOrNull(currentIndex)
    val hasNext: Boolean get() = currentIndex < items.lastIndex
    val canUndo: Boolean get() = historyIds.isNotEmpty()

    val isSettling: Boolean
        get() = phase == ReviewPhase.SettlingReturn ||
            phase == ReviewPhase.SettlingSwitch ||
            phase == ReviewPhase.SettlingExpand ||
            phase == ReviewPhase.SettlingCollapse

    val dragProgress: Float
        get() = StackGeometry.computeDragProgress(dragOffsetPx, metrics.maxDragPx)

    val previewTarget: SettleTarget
        get() = StackGeometry.resolveSettleTarget(
            distancePx = dragOffsetPx,
            velocityY = 0f,
            metrics = metrics,
            config = config,
            hasNext = hasNext
        )

    fun updateConfig(newConfig: StackReviewConfig) {
        config = newConfig.normalized()
        metrics = StackGeometry.computeMetrics(
            viewportHeightPx = metrics.viewportHeightPx,
            cardHeightPx = metrics.cardHeightPx,
            config = config
        )
    }

    fun updateMetrics(viewportHeightPx: Float, cardHeightPx: Float) {
        if (viewportHeightPx <= 1f || cardHeightPx <= 1f) return
        metrics = StackGeometry.computeMetrics(
            viewportHeightPx = viewportHeightPx,
            cardHeightPx = cardHeightPx,
            config = config
        )
    }

    /**
     * 外部列表变化时，按稳定 ID 恢复当前卡片位置，避免索引漂移。
     */
    fun syncItems(newItems: List<StackReviewItem<T>>) {
        if (newItems == items) return
        val currentId = currentItem?.id
        items = newItems
        currentIndex = when {
            newItems.isEmpty() -> 0
            currentId != null -> newItems.indexOfFirst { it.id == currentId }
                .takeIf { it >= 0 }
                ?: currentIndex.coerceIn(0, newItems.lastIndex)
            else -> currentIndex.coerceIn(0, newItems.lastIndex)
        }
        val validIds = newItems.asSequence().map { it.id }.toHashSet()
        historyIds = historyIds.filter { it in validIds }
    }

    fun onDragStart(): Boolean {
        if (phase != ReviewPhase.Collapsed || items.isEmpty()) return false
        activeAnimationJob?.cancel()
        liveDragOffsetPx = dragAnim.value
        rawDragAccumulated = dragAnim.value
        phase = ReviewPhase.Dragging
        return true
    }

    fun onDragDelta(deltaY: Float) {
        if (phase != ReviewPhase.Dragging) return
        rawDragAccumulated += deltaY
        liveDragOffsetPx = StackGeometry.applyRubberBand(
            rawDragPx = rawDragAccumulated,
            maxDragPx = metrics.maxDragPx,
            enabled = config.enableRubberBand
        )
    }

    fun onDragCancel() {
        if (phase != ReviewPhase.Dragging) return
        settleToReturn(startOffset = liveDragOffsetPx)
    }

    fun onDragEnd(velocityY: Float) {
        if (phase != ReviewPhase.Dragging) return
        val currentDistance = liveDragOffsetPx
        val target = StackGeometry.resolveSettleTarget(
            distancePx = currentDistance,
            velocityY = velocityY,
            metrics = metrics,
            config = config,
            hasNext = hasNext
        )
        when (target) {
            SettleTarget.Return -> settleToReturn(startOffset = currentDistance)
            SettleTarget.Switch -> settleToSwitch(velocityY, startOffset = currentDistance)
            SettleTarget.Expand -> settleToExpand(velocityY, startOffset = currentDistance)
        }
    }

    /**
     * 程序化触发短切换（例如底部快捷按钮或键盘快捷键）。
     */
    fun triggerSwitchNext() {
        if (phase != ReviewPhase.Collapsed || !hasNext) return
        settleToSwitch(initialVelocity = config.switchVelocityPxPerSec * 0.5f)
    }

    /**
     * 程序化进入展开态。
     */
    fun triggerExpand() {
        if (phase != ReviewPhase.Collapsed || !hasNext) return
        settleToExpand(initialVelocity = 0f)
    }

    /**
     * 展开态点击收起把手回到堆叠态。
     */
    fun collapse() {
        if (phase != ReviewPhase.Expanded) return
        activeAnimationJob?.cancel()
        phase = ReviewPhase.SettlingCollapse
        activeAnimationJob = scope.launch {
            expandAnim.animateTo(0f, animationSpec = springSpec())
            dragAnim.snapTo(0f)
            rawDragAccumulated = 0f
            phase = ReviewPhase.Collapsed
        }
    }

    /**
     * 展开态点击任意卡片：将该卡片提拔为当前焦点卡并平滑收起回堆叠态。
     */
    fun selectCardInExpanded(itemId: String) {
        if (phase != ReviewPhase.Expanded) return
        val targetIdx = items.indexOfFirst { it.id == itemId }
        if (targetIdx < 0) return
        activeAnimationJob?.cancel()
        currentIndex = targetIdx
        phase = ReviewPhase.SettlingCollapse
        activeAnimationJob = scope.launch {
            expandAnim.animateTo(0f, animationSpec = springSpec())
            dragAnim.snapTo(0f)
            rawDragAccumulated = 0f
            phase = ReviewPhase.Collapsed
        }
    }

    /**
     * 撤销最近一次切卡：从历史栈弹出上一张 ID 并恢复为当前卡片。
     */
    fun undo(): Boolean {
        if (isSettling || historyIds.isEmpty()) return false
        val lastId = historyIds.last()
        val targetIdx = items.indexOfFirst { it.id == lastId }
        historyIds = historyIds.dropLast(1)
        if (targetIdx < 0) return false
        activeAnimationJob?.cancel()
        currentIndex = targetIdx
        phase = ReviewPhase.SettlingReturn
        activeAnimationJob = scope.launch {
            if (expandAnim.value > 0f) {
                expandAnim.animateTo(0f, animationSpec = springSpec())
            }
            dragAnim.snapTo(metrics.switchThresholdPx * 0.85f)
            dragAnim.animateTo(0f, animationSpec = springSpec())
            rawDragAccumulated = 0f
            phase = ReviewPhase.Collapsed
        }
        return true
    }

    fun resetDeck() {
        activeAnimationJob?.cancel()
        currentIndex = 0
        historyIds = emptyList()
        rawDragAccumulated = 0f
        phase = ReviewPhase.Collapsed
        scope.launch {
            dragAnim.snapTo(0f)
            expandAnim.snapTo(0f)
        }
    }

    private fun settleToReturn(startOffset: Float = dragAnim.value) {
        activeAnimationJob?.cancel()
        phase = ReviewPhase.SettlingReturn
        activeAnimationJob = scope.launch {
            dragAnim.snapTo(startOffset)
            dragAnim.animateTo(0f, animationSpec = springSpec())
            liveDragOffsetPx = 0f
            rawDragAccumulated = 0f
            phase = ReviewPhase.Collapsed
        }
    }

    private fun settleToSwitch(initialVelocity: Float, startOffset: Float = dragAnim.value) {
        activeAnimationJob?.cancel()
        phase = ReviewPhase.SettlingSwitch
        val leavingItem = currentItem
        activeAnimationJob = scope.launch {
            dragAnim.snapTo(startOffset)
            val exitDistance = (metrics.cardHeightPx + 140f).coerceAtLeast(metrics.maxDragPx * 1.25f)
            dragAnim.animateTo(
                targetValue = exitDistance,
                initialVelocity = initialVelocity.coerceAtLeast(0f),
                animationSpec = springSpec(dampingBoost = 0.06f)
            )
            commitCurrentToHistoryAndAdvance(leavingItem)
            dragAnim.snapTo(0f)
            liveDragOffsetPx = 0f
            rawDragAccumulated = 0f
            phase = ReviewPhase.Collapsed
        }
    }

    private fun settleToExpand(initialVelocity: Float, startOffset: Float = dragAnim.value) {
        activeAnimationJob?.cancel()
        phase = ReviewPhase.SettlingExpand
        val leavingItem = currentItem
        activeAnimationJob = scope.launch {
            dragAnim.snapTo(startOffset)
            val exitDistance = (metrics.cardHeightPx + 140f).coerceAtLeast(metrics.maxDragPx * 1.25f)
            dragAnim.animateTo(
                targetValue = exitDistance,
                initialVelocity = initialVelocity.coerceAtLeast(0f),
                animationSpec = springSpec(dampingBoost = 0.06f)
            )
            commitCurrentToHistoryAndAdvance(leavingItem)
            dragAnim.snapTo(0f)
            liveDragOffsetPx = 0f
            rawDragAccumulated = 0f
            expandAnim.snapTo(0.2f)
            expandAnim.animateTo(1f, animationSpec = springSpec(dampingBoost = 0.06f))
            phase = ReviewPhase.Expanded
        }
    }

    private fun commitCurrentToHistoryAndAdvance(leavingItem: StackReviewItem<T>?) {
        if (leavingItem != null) {
            historyIds = historyIds + leavingItem.id
            onCommitHistory?.invoke(leavingItem)
        }
        if (currentIndex < items.lastIndex) {
            currentIndex += 1
        }
    }

    private fun springSpec(dampingBoost: Float = 0f): SpringSpec<Float> = spring(
        dampingRatio = (config.springDampingRatio + dampingBoost).coerceIn(0.65f, 1.0f),
        stiffness = config.springStiffness
    )
}

@Composable
fun <T> rememberStackReviewState(
    items: List<StackReviewItem<T>>,
    config: StackReviewConfig = StackReviewConfig(),
    onCommitHistory: ((StackReviewItem<T>) -> Unit)? = null,
): StackReviewState<T> {
    val scope = rememberCoroutineScope()
    val state = remember(scope) {
        StackReviewState(
            initialItems = items,
            initialConfig = config,
            scope = scope,
            onCommitHistory = onCommitHistory
        )
    }
    LaunchedEffect(items) { state.syncItems(items) }
    LaunchedEffect(config) { state.updateConfig(config) }
    return state
}
