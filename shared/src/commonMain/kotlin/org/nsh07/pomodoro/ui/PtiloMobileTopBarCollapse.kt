package org.nsh07.pomodoro.ui

import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.ptilo.core.contracts.AuthStatusDto
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.currentTimeMillis

/**
 * 手机端标题栏随滚动收起后，承接到「底栏右上角」工具胶囊的可用入口集合。
 * 每个入口严格遵循「顶部标题栏自定义」里的独立开关，不会出现被用户关闭的功能。
 */
@Immutable
data class PtiloCollapsedTopBarActions(
    val activeTab: PtiloTab,
    val showSearch: Boolean,
    val showQuickReview: Boolean,
    val showDownloads: Boolean,
    val showSettings: Boolean,
    val showAccount: Boolean,
    val showSync: Boolean = false,
    val isSyncing: Boolean = false,
    val activeDownloadCount: Int = 0,
    val authStatus: AuthStatusDto? = null,
    val onOpenSearch: () -> Unit = {},
    val onOpenQuickReview: () -> Unit = {},
    val onTriggerSync: () -> Unit = {},
    val onOpenDownloads: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    val onAccountClick: () -> Unit = {},
    val onRestoreTopBar: () -> Unit = {}
) {
    val enabledToolCount: Int
        get() = listOf(showSearch, showQuickReview, showSync, showDownloads, showSettings, showAccount).count { it }

    val hasAnyTool: Boolean
        get() = enabledToolCount > 0
}

fun buildCollapsedTopBarActions(
    activeTab: PtiloTab,
    settings: PtiloSettings,
    activeDownloadCount: Int,
    authStatus: AuthStatusDto?,
    onOpenSearch: () -> Unit,
    onOpenQuickReview: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenSettings: () -> Unit,
    onAccountClick: () -> Unit,
    isSyncing: Boolean = false,
    onTriggerSync: () -> Unit = {},
    onRestoreTopBar: () -> Unit
): PtiloCollapsedTopBarActions {
    val showTopSearch = settings.topBarShowSearch &&
        !settings.activeDockProfile.showsTab(PtiloTab.SEARCH) &&
        activeTab != PtiloTab.SEARCH
    return PtiloCollapsedTopBarActions(
        activeTab = activeTab,
        showSearch = showTopSearch,
        showQuickReview = settings.navigation.topBarShowQuickReview,
        showDownloads = settings.topBarShowDownloads,
        showSettings = settings.topBarShowSettings,
        showAccount = settings.topBarShowAccount,
        showSync = settings.navigation.topBarShowSync,
        isSyncing = isSyncing,
        activeDownloadCount = activeDownloadCount,
        authStatus = authStatus,
        onOpenSearch = onOpenSearch,
        onOpenQuickReview = onOpenQuickReview,
        onTriggerSync = onTriggerSync,
        onOpenDownloads = onOpenDownloads,
        onOpenSettings = onOpenSettings,
        onAccountClick = onAccountClick,
        onRestoreTopBar = onRestoreTopBar
    )
}

/**
 * 手机端标题栏嵌套滚动状态机：
 * - 测量到真实顶栏高度（[topBarHeightPx] > 0）时，采用连续 1:1 跟手收起/展开模式（enterAlways）：
 *   1. 下滑隐藏（`onPreScroll`, `available.y < 0`）：顶栏优先消费位移并带动下方 `PtiloScrollAwayHeader` 与内容区整体上移，
 *      顶栏完全移出后同一帧把剩余位移无缝交给子级头部继续上滑；
 *   2. 回滚恢复（`onPreScroll`, `available.y > 0`）：列表任意位置往回滚时，顶栏在 PRE 阶段优先 1:1 顺滑回现，
 *      避免位移被子级 `PtiloScrollAwayHeader` 提前吃光导致顶栏不出现；顶栏完全展开后同一帧把剩余位移无缝交接给子级头部与列表；
 *   3. 松手惯性结束（`onPostFling`）：若停在半收起状态，自动触发弹簧吸附到完全展开或完全收起。
 * - 未测量高度时保留原有阈值 + 冷却回退路径以兼容纯状态机单测。
 */
@Stable
class PtiloMobileTopBarScrollState(
    private val collapseThresholdPx: Float,
    private val expandThresholdPx: Float,
    private val clockMillis: () -> Long = { currentTimeMillis() }
) {
    var enabled: Boolean by mutableStateOf(false)
    var isCollapsed: Boolean by mutableStateOf(false)
        private set

    var topBarHeightPx: Float by mutableFloatStateOf(0f)
        private set

    var collapsePx: Float by mutableFloatStateOf(0f)
        internal set

    internal var settleTargetPx: Float? by mutableStateOf(null)
        private set

    internal var settleRequestId: Int by mutableIntStateOf(0)
        private set

    private var accumulatedDelta: Float = 0f
    private var lastToggleTimeMs: Long = 0L

    fun updateTopBarHeight(heightPx: Float) {
        val safe = heightPx.coerceAtLeast(0f)
        if (safe == topBarHeightPx) return
        val wasZero = topBarHeightPx <= 0f
        topBarHeightPx = safe
        collapsePx = when {
            safe <= 0f -> 0f
            wasZero && isCollapsed -> safe
            else -> collapsePx.coerceIn(0f, safe)
        }
        syncCollapsedFlag()
    }

    internal fun applyCollapsePx(px: Float) {
        val maxH = topBarHeightPx.coerceAtLeast(0f)
        collapsePx = px.coerceIn(0f, maxH)
        syncCollapsedFlag()
    }

    internal fun clearSettle() {
        settleTargetPx = null
    }

    private fun requestSettle(targetPx: Float) {
        settleTargetPx = targetPx.coerceIn(0f, topBarHeightPx.coerceAtLeast(0f))
        settleRequestId += 1
    }

    private fun cancelActiveSettle() {
        if (settleTargetPx != null) {
            settleTargetPx = null
            settleRequestId += 1
        }
    }

    private fun syncCollapsedFlag() {
        val maxH = topBarHeightPx
        if (maxH <= 0f) return
        // 带迟滞回差（65% 收起 / 35% 展开），防止工具胶囊在中点附近来回闪动
        isCollapsed = when {
            collapsePx >= maxH * 0.65f -> true
            collapsePx <= maxH * 0.35f -> false
            else -> isCollapsed
        }
    }

    fun expand() {
        isCollapsed = false
        accumulatedDelta = 0f
        lastToggleTimeMs = clockMillis()
        if (topBarHeightPx > 0f) {
            requestSettle(0f)
        } else {
            collapsePx = 0f
        }
    }

    fun collapse() {
        if (!enabled) return
        isCollapsed = true
        accumulatedDelta = 0f
        lastToggleTimeMs = clockMillis()
        if (topBarHeightPx > 0f) {
            requestSettle(topBarHeightPx)
        }
    }

    fun reset() {
        isCollapsed = false
        accumulatedDelta = 0f
        lastToggleTimeMs = 0L
        collapsePx = 0f
        cancelActiveSettle()
    }

    val nestedScrollConnection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (!enabled) return Offset.Zero
            val maxH = topBarHeightPx
            if (maxH <= 0f || available.y == 0f) return Offset.Zero
            // enterAlways 双向 1:1 跟手：
            // - 向下滚（available.y < 0）：顶栏优先收起，完全移出后同帧交接给子级 PtiloScrollAwayHeader；
            // - 往回滚（available.y > 0）：顶栏优先回现，避免被子级头部在 PRE 阶段吞掉全部位移，
            //   完全展开后同帧把剩余位移无缝交接给子级头部与列表。
            val next = (collapsePx - available.y).coerceIn(0f, maxH)
            val consumed = next - collapsePx
            if (consumed == 0f) return Offset.Zero
            cancelActiveSettle()
            collapsePx = next
            syncCollapsedFlag()
            return Offset(0f, -consumed)
        }

        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource
        ): Offset {
            if (!enabled) return Offset.Zero
            val maxH = topBarHeightPx
            if (maxH > 0f) {
                // 兜底：若子组件绕过 PRE 阶段直接派发 POST 向上位移，仍同步拉出顶栏
                if (available.y > 0f && collapsePx > 0f) {
                    cancelActiveSettle()
                    val next = (collapsePx - available.y).coerceIn(0f, maxH)
                    val delta = collapsePx - next
                    if (delta > 0f) {
                        collapsePx = next
                        syncCollapsedFlag()
                        return Offset(0f, delta)
                    }
                }
                if (consumed.y > 0f && collapsePx > 0f) {
                    cancelActiveSettle()
                    val next = (collapsePx - consumed.y).coerceIn(0f, maxH)
                    if (next != collapsePx) {
                        collapsePx = next
                        syncCollapsedFlag()
                    }
                }
                return Offset.Zero
            }

            // 未测量高度时的阈值回退模式（供无布局单测验证）
            if (source != NestedScrollSource.UserInput) return Offset.Zero
            val dy = consumed.y
            if (dy == 0f) return Offset.Zero
            val now = clockMillis()
            if (lastToggleTimeMs != 0L && now - lastToggleTimeMs < 260L) {
                return Offset.Zero
            }
            if (dy < 0f) {
                if (accumulatedDelta > 0f) accumulatedDelta = 0f
                accumulatedDelta += dy
                if (!isCollapsed && accumulatedDelta <= -collapseThresholdPx) {
                    isCollapsed = true
                    accumulatedDelta = 0f
                    lastToggleTimeMs = now
                }
            } else {
                if (accumulatedDelta < 0f) accumulatedDelta = 0f
                accumulatedDelta += dy
                if (isCollapsed && accumulatedDelta >= expandThresholdPx) {
                    isCollapsed = false
                    accumulatedDelta = 0f
                    lastToggleTimeMs = now
                }
            }
            return Offset.Zero
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            val maxH = topBarHeightPx
            if (!enabled || maxH <= 0f) return Velocity.Zero
            // 松手停在半收起状态时，按总惯性方向或中线弹簧吸附至完全展开/收起，避免顶栏半截悬停
            if (collapsePx > 0.5f && collapsePx < maxH - 0.5f) {
                val totalVelocityY = consumed.y + available.y
                val target = when {
                    totalVelocityY < -300f -> maxH
                    totalVelocityY > 300f -> 0f
                    collapsePx >= maxH * 0.5f -> maxH
                    else -> 0f
                }
                requestSettle(target)
            }
            return Velocity.Zero
        }
    }
}

@Composable
fun rememberPtiloMobileTopBarScrollState(enabled: Boolean): PtiloMobileTopBarScrollState {
    val density = LocalDensity.current
    val collapseThresholdPx = with(density) { 30.dp.toPx() }
    val expandThresholdPx = with(density) { 18.dp.toPx() }
    val state = remember(collapseThresholdPx, expandThresholdPx) {
        PtiloMobileTopBarScrollState(collapseThresholdPx, expandThresholdPx)
    }
    state.enabled = enabled
    LaunchedEffect(enabled) {
        if (!enabled) state.reset()
    }
    return state
}

/**
 * 手机端零重排可收起顶栏容器：
 * - 不通过 Scaffold topBar 逐帧改动子容器高度（避免 LazyVerticalStaggeredGrid 与 SubcomposeLayout 每帧重排卡死）；
 * - 拖拽期间顶栏与内容区通过 GPU `graphicsLayer { translationY }` 直接 1:1 读取 `scrollState.collapsePx`，零重组、零延迟；
 * - 松手或手动展开/收起时，由 `motionScheme.defaultSpatialSpec()` 弹簧丝滑吸附至目标位置。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloMobileCollapsibleTopBarContainer(
    scrollState: PtiloMobileTopBarScrollState,
    containerColor: Color,
    topBar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val motion = motionScheme
    var topBarHeightPx by remember { mutableIntStateOf(0) }

    PtiloScrollToTopEffect(enabled = scrollState.enabled) {
        scrollState.expand()
    }

    LaunchedEffect(scrollState.settleRequestId) {
        val target = scrollState.settleTargetPx ?: return@LaunchedEffect
        val start = scrollState.collapsePx
        if (kotlin.math.abs(start - target) <= 0.5f) {
            scrollState.applyCollapsePx(target)
            scrollState.clearSettle()
            return@LaunchedEffect
        }
        animate(
            initialValue = start,
            targetValue = target,
            animationSpec = motion.defaultSpatialSpec()
        ) { value, _ ->
            scrollState.applyCollapsePx(value)
        }
        scrollState.clearSettle()
    }

    Column(
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsTopHeight(WindowInsets.statusBars.union(WindowInsets.displayCutout))
                .background(containerColor)
                .zIndex(10f)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clipToBounds()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val h = topBarHeightPx.toFloat()
                        val c = scrollState.collapsePx.coerceIn(0f, h)
                        translationY = (h - c).coerceAtLeast(0f)
                    }
            ) {
                content()
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .zIndex(10f)
                    .onSizeChanged { size ->
                        if (size.height > 0 && size.height != topBarHeightPx) {
                            topBarHeightPx = size.height
                            scrollState.updateTopBarHeight(size.height.toFloat())
                        }
                    }
                    .graphicsLayer {
                        val h = topBarHeightPx.toFloat()
                        val c = scrollState.collapsePx.coerceIn(0f, h)
                        translationY = -c
                        val progress = if (h > 0f) (c / h).coerceIn(0f, 1f) else 0f
                        // 前 72% 保持实体随手指整体滑出，仅在末尾柔和淡出，避免视觉割裂
                        alpha = if (progress <= 0.72f) 1f else (1f - (progress - 0.72f) / 0.28f).coerceIn(0f, 1f)
                    }
                    .background(containerColor)
            ) {
                topBar()
            }
        }
    }
}
