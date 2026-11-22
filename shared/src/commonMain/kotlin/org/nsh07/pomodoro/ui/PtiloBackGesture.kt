package org.nsh07.pomodoro.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.navigationevent.NavigationEvent

/**
 * 一次返回手势的状态与物理，移植自 Flare 的 AndroidBackGesture。
 * 速度追踪通过 [PtiloBackVelocityTracker] 平台抽象，缩放/clamp 在 [ptiloBackReleaseVelocity]。
 */
internal class PtiloBackGesture(
    val exiting: Any,
    val entering: Any,
    event: NavigationEvent,
    private val earlyImpulse: Float = 0.12f,
) {
    val edge: Int = event.swipeEdge
    val initialTouchY: Float = event.touchY

    var progress by mutableFloatStateOf(0f)
        private set
    var deltaY by mutableFloatStateOf(0f)
        private set
    var dragging by mutableStateOf(true)
    var completed = false

    val settle = Animatable(0f)
    val fling = Animatable(1f)

    val isInProgress: Boolean
        get() = dragging || settle.value < 1f || fling.isRunning

    private val startTime = event.frameTimeMillis.takeIf { it > 0 } ?: ptiloBackNowMillis()
    private val tracker = createPtiloBackVelocityTracker(startTime)

    fun update(event: NavigationEvent) {
        progress = ptiloBackEasedProgress(event.progress)
        deltaY = event.touchY - initialTouchY
        val time = event.frameTimeMillis.takeIf { it > 0 } ?: ptiloBackNowMillis()
        tracker.addMovement(time, progress)
    }

    fun releaseVelocity(): Float = ptiloBackReleaseVelocity(tracker.rawVelocity(), progress, earlyImpulse)

    fun dispose() {
        tracker.dispose()
    }
}
