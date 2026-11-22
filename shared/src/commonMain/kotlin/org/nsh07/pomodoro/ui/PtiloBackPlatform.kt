package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Shape

/**
 * 预测性返回所需的平台能力：
 * - 惯性速度追踪：Android 用 VelocityTracker，Desktop 用两帧估算；
 * - 设备物理圆角：Android 读 WindowInsets 圆角，Desktop 返回 null。
 * 缩放系数与 clamp 统一在 [ptiloBackReleaseVelocity]（commonMain）处理，actual 只返回原始速度。
 */
internal interface PtiloBackVelocityTracker {
    /** 记录一帧进度样本。 */
    fun addMovement(timeMillis: Long, progress: Float)

    /** 返回原始 x 方向速度（progress/s 等价），不做缩放。 */
    fun rawVelocity(): Float

    fun dispose()
}

internal expect fun createPtiloBackVelocityTracker(startTimeMillis: Long): PtiloBackVelocityTracker

internal expect fun ptiloBackNowMillis(): Long

@Composable
internal expect fun rememberPtiloDeviceCornerShape(): Shape?
