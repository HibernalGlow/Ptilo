package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Shape

/**
 * Desktop 无系统返回手势：速度追踪用两帧差分估算（便于 jvmTest 观察惯性），
 * 物理圆角返回 null（桌面窗口无设备圆角）。
 */
internal actual fun createPtiloBackVelocityTracker(startTimeMillis: Long): PtiloBackVelocityTracker =
    JvmBackVelocityTracker()

internal actual fun ptiloBackNowMillis(): Long = System.nanoTime() / 1_000_000L

private class JvmBackVelocityTracker : PtiloBackVelocityTracker {
    private var lastProgress = 0f
    private var lastTime = -1L
    private var lastVelocity = 0f

    override fun addMovement(timeMillis: Long, progress: Float) {
        if (lastTime >= 0L && timeMillis > lastTime) {
            lastVelocity = (progress - lastProgress) * 1000f / (timeMillis - lastTime).toFloat()
        }
        lastProgress = progress
        lastTime = timeMillis
    }

    override fun rawVelocity(): Float = lastVelocity

    override fun dispose() = Unit
}

@Composable
internal actual fun rememberPtiloDeviceCornerShape(): Shape? = null
