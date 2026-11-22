package org.nsh07.pomodoro.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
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
    val activeDownloadCount: Int = 0,
    val authStatus: AuthStatusDto? = null,
    val onOpenSearch: () -> Unit = {},
    val onOpenQuickReview: () -> Unit = {},
    val onOpenDownloads: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    val onAccountClick: () -> Unit = {},
    val onRestoreTopBar: () -> Unit = {}
) {
    val enabledToolCount: Int
        get() = listOf(showSearch, showQuickReview, showDownloads, showSettings, showAccount).count { it }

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
        activeDownloadCount = activeDownloadCount,
        authStatus = authStatus,
        onOpenSearch = onOpenSearch,
        onOpenQuickReview = onOpenQuickReview,
        onOpenDownloads = onOpenDownloads,
        onOpenSettings = onOpenSettings,
        onAccountClick = onAccountClick,
        onRestoreTopBar = onRestoreTopBar
    )
}

/**
 * 手机端标题栏嵌套滚动状态机：
 * - 仅响应用户主动滚动（NestedScrollSource.UserInput），过滤布局调整与回弹惯性；
 * - 向上滑动超过阈值（30dp）后收起顶栏，向下滑动超过阈值（18dp）后恢复顶栏；
 * - 内置 260ms 切换冷却窗口，防止临界点来回抖动。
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

    private var accumulatedDelta: Float = 0f
    private var lastToggleTimeMs: Long = 0L

    fun expand() {
        isCollapsed = false
        accumulatedDelta = 0f
        lastToggleTimeMs = clockMillis()
    }

    fun collapse() {
        if (enabled) {
            isCollapsed = true
            accumulatedDelta = 0f
            lastToggleTimeMs = clockMillis()
        }
    }

    fun reset() {
        isCollapsed = false
        accumulatedDelta = 0f
        lastToggleTimeMs = 0L
    }

    val nestedScrollConnection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource
        ): Offset {
            if (!enabled || source != NestedScrollSource.UserInput) return Offset.Zero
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
 * - 顶栏与内容区均通过 GPU `graphicsLayer { translationY }` + `alpha` 配合 `motionScheme.defaultSpatialSpec()` 弹簧联动；
 * - 仅在本组件内部读取 `scrollState.isCollapsed`，避免触发外层主界面重组。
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
    val collapseProgress by animateFloatAsState(
        targetValue = if (scrollState.isCollapsed) 1f else 0f,
        animationSpec = motion.defaultSpatialSpec(),
        label = "mobile_topbar_collapse_progress"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .clipToBounds()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val shift = (1f - collapseProgress).coerceAtLeast(0f) * topBarHeightPx
                    translationY = shift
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
                    }
                }
                .graphicsLayer {
                    val progress = collapseProgress.coerceIn(0f, 1.15f)
                    translationY = -progress * topBarHeightPx
                    alpha = (1f - progress * 1.15f).coerceIn(0f, 1f)
                }
                .background(containerColor)
        ) {
            topBar()
        }
    }
}
