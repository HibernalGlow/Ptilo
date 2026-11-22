package org.nsh07.pomodoro.ui

import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.navigationevent.NavigationEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * 手势接管与提交动画的状态机，移植自 Flare 的 AndroidBackMotion。
 * commit map 让 pop 转场能读取速度带入的 fling 进度。
 */
internal class PtiloBackMotion(
    private val scope: CoroutineScope,
    private val enableQuickBack: Boolean = true,
) {
    var gesture by mutableStateOf<PtiloBackGesture?>(null)
        private set
    val commits = mutableStateMapOf<Any, PtiloBackGesture>()

    fun progress(
        exiting: Any,
        entering: Any,
        event: NavigationEvent,
    ) {
        var current = gesture
        if (current == null || !current.dragging || current.exiting != exiting) {
            finish(completed = false)
            current = PtiloBackGesture(exiting, entering, event, earlyImpulse = if (enableQuickBack) 0.12f else 0f)
            gesture = current
        }
        current.update(event)
    }

    fun finish(completed: Boolean) {
        val current = gesture?.takeIf { it.dragging } ?: return
        current.dragging = false
        current.completed = completed
        val velocity = current.releaseVelocity()
        current.dispose()
        if (completed) {
            commits[current.exiting] = current
            scope.launch {
                current.fling.animateTo(
                    1f,
                    spring(dampingRatio = 0.75f, stiffness = 200f, visibilityThreshold = 0.0001f),
                    initialVelocity = -velocity,
                )
            }
        }
        scope.launch {
            current.settle.animateTo(
                1f,
                if (completed) {
                    tween(PTILO_BACK_DURATION_MILLIS, easing = LinearEasing)
                } else {
                    spring(dampingRatio = 1f, stiffness = 500f)
                },
            )
            withFrameNanos { }
            if (commits[current.exiting] === current) commits.remove(current.exiting)
        }
    }
}
