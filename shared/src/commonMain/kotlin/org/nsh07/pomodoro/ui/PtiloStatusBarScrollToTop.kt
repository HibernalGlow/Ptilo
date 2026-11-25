package org.nsh07.pomodoro.ui

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.nsh07.pomodoro.ui.workspace.LocalWorkspaceActive

/**
 * 全局「双击状态栏自动回顶」事件分发器：
 * - 由根层状态栏热区触发 [trigger]，递增 [triggerCount]；
 * - 当前可见且处于前台（[LocalWorkspaceActive] == true）的列表、可收起页头与移动端顶栏
 *   通过 [PtiloScrollToTopEffect] 响应并平滑回到顶部，后台保活 Tab 不受影响。
 */
@Stable
class PtiloScrollToTopDispatcher {
    var triggerCount by mutableIntStateOf(0)
        private set

    fun trigger() {
        triggerCount += 1
    }
}

val LocalScrollToTopDispatcher = compositionLocalOf<PtiloScrollToTopDispatcher?> { null }

/**
 * 在可滚动页面或可收起头部中订阅全局回顶事件。
 * 仅当 [enabled] 为 true 且收到新事件时执行 [onScrollToTop]。
 */
@Composable
internal fun PtiloScrollToTopEffect(
    enabled: Boolean = LocalWorkspaceActive.current,
    onScrollToTop: suspend () -> Unit
) {
    val dispatcher = LocalScrollToTopDispatcher.current ?: return
    val currentEnabled by rememberUpdatedState(enabled)
    val currentAction by rememberUpdatedState(onScrollToTop)
    val count = dispatcher.triggerCount
    LaunchedEffect(count) {
        if (count > 0 && currentEnabled) {
            currentAction()
        }
    }
}

/**
 * 手机端顶部状态栏透明双击热区：
 * 在 Android Edge-to-Edge 模式下覆盖状态栏区域（不拦截普通下滑拉通知栏），
 * 双击即触发当前活跃页面的自动回顶。
 */
@Composable
internal fun BoxScope.PtiloStatusBarDoubleTapOverlay(
    enabled: Boolean,
    onDoubleTap: () -> Unit,
    minTouchHeight: Dp = 0.dp,
    modifier: Modifier = Modifier
) {
    if (!enabled) return
    val latestOnDoubleTap by rememberUpdatedState(onDoubleTap)
    Box(
        modifier = modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .windowInsetsTopHeight(WindowInsets.statusBars.union(WindowInsets.displayCutout))
            .then(if (minTouchHeight > 0.dp) Modifier.heightIn(min = minTouchHeight) else Modifier)
            .zIndex(30f)
            .testTag("status_bar_scroll_to_top_overlay")
            .semantics { contentDescription = "双击状态栏回到顶部" }
            .pointerInput(enabled) {
                detectTapGestures(
                    onDoubleTap = { latestOnDoubleTap() }
                )
            }
    )
}
