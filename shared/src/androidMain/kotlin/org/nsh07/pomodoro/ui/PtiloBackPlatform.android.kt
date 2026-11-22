package org.nsh07.pomodoro.ui

import android.os.SystemClock
import android.view.MotionEvent
import android.view.VelocityTracker
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.core.view.RoundedCornerCompat
import androidx.core.view.ViewCompat

internal actual fun createPtiloBackVelocityTracker(startTimeMillis: Long): PtiloBackVelocityTracker =
    AndroidBackVelocityTracker(startTimeMillis)

internal actual fun ptiloBackNowMillis(): Long = SystemClock.uptimeMillis()

private class AndroidBackVelocityTracker(
    startTime: Long,
) : PtiloBackVelocityTracker {
    private var tracker: VelocityTracker? = VelocityTracker.obtain()
    private val startTime = startTime.coerceAtLeast(0L).let { if (it > 0L) it else SystemClock.uptimeMillis() }

    override fun addMovement(timeMillis: Long, progress: Float) {
        val time = timeMillis.coerceAtLeast(0L).let { if (it > 0L) it else SystemClock.uptimeMillis() }
        val sample =
            MotionEvent.obtain(startTime, time, MotionEvent.ACTION_MOVE, progress, 0f, 0)
        try {
            tracker?.addMovement(sample)
        } finally {
            sample.recycle()
        }
    }

    override fun rawVelocity(): Float {
        tracker?.computeCurrentVelocity(1000)
        return tracker?.xVelocity ?: 0f
    }

    override fun dispose() {
        tracker?.recycle()
        tracker = null
    }
}

/** 移植自 Flare Router.kt 的设备物理圆角；在分屏/大屏下由调用方决定是否使用。 */
@Composable
internal actual fun rememberPtiloDeviceCornerShape(): Shape? {
    val view = LocalView.current
    val density = LocalDensity.current
    var rootWindowInsets by
        remember(view) {
            mutableStateOf(ViewCompat.getRootWindowInsets(view))
        }
    val configuration = LocalConfiguration.current
    LaunchedEffect(view, configuration) {
        withFrameNanos { _ -> }
        rootWindowInsets = ViewCompat.getRootWindowInsets(view)
    }

    fun cornerRadius(position: Int) =
        with(density) {
            (rootWindowInsets?.getRoundedCorner(position)?.radius ?: 0).toDp()
        }

    return AbsoluteRoundedCornerShape(
        topLeft = cornerRadius(RoundedCornerCompat.POSITION_TOP_LEFT),
        topRight = cornerRadius(RoundedCornerCompat.POSITION_TOP_RIGHT),
        bottomRight = cornerRadius(RoundedCornerCompat.POSITION_BOTTOM_RIGHT),
        bottomLeft = cornerRadius(RoundedCornerCompat.POSITION_BOTTOM_LEFT),
    )
}
