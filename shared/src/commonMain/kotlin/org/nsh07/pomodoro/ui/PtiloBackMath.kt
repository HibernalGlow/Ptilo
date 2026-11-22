package org.nsh07.pomodoro.ui

import kotlin.math.abs
import kotlin.math.sign

/**
 * 预测性返回的纯数学函数，从 Flare 的 AndroidBackGesture / AndroidBackScene 抽出。
 * 不含 Compose 状态，便于 jvmTest 直接断言手势物理。
 */

/** 线性插值，替代 androidx.compose.ui.util.lerp 以免引入额外依赖。 */
internal fun ptiloBackLerp(
    start: Float,
    end: Float,
    fraction: Float,
): Float = start + (end - start) * fraction

/** 手势进度经曲线缓动；Flare 用 ptiloBackEasing(0.1,0.1,0,1)。 */
internal fun ptiloBackEasedProgress(rawProgress: Float): Float =
    ptiloBackEasing.transform(rawProgress.coerceIn(0f, 1f))

/** 离开页面在进度 p 下的缩放：1 -> TARGET_SCALE。 */
internal fun ptiloBackClosingScale(progress: Float): Float =
    1f + (PTILO_BACK_TARGET_SCALE - 1f) * progress

/**
 * 预览页面缩放：进入页从 [enterStartScale] 继续缩小到 enterStartScale*TARGET_SCALE；
 * 离开页从 [startScale] 回到 1。
 */
internal fun ptiloBackPreviewScale(
    progress: Float,
    isEntering: Boolean,
    startScale: Float,
    enterStartScale: Float,
): Float {
    val from = if (isEntering) enterStartScale else startScale
    val to = if (isEntering) enterStartScale * PTILO_BACK_TARGET_SCALE else 1f
    return from + (to - from) * progress
}

/**
 * 竖向跟手位移。dyRatio = |deltaY|*2/height ∈ [0,1]，用 (1-(1-r)^2) 平滑；
 * 位移上限由屏幕高度与缩放下沉量决定，并保留 [marginPx] 的显示边距。
 */
internal fun ptiloBackYOffset(
    deltaY: Float,
    heightPx: Float,
    marginPx: Float,
): Float {
    if (heightPx <= 0f) return 0f
    val closingScale = ptiloBackClosingScale(1f)
    val yRatio = (abs(deltaY) * 2f / heightPx).coerceIn(0f, 1f)
    val cap = (heightPx * (1f - closingScale) / 2f - marginPx).coerceAtLeast(0f)
    val eased = 1f - (1f - yRatio) * (1f - yRatio)
    return cap * eased * sign(deltaY)
}

/**
 * 提交时带入的惯性速度。raw 来自 VelocityTracker 的 xVelocity（px/s 等价），
 * 乘 0.3f 缩放到 progress 速度并 clamp 到 [0,1]；早_release 时给 [earlyImpulse] 下限。
 */
internal fun ptiloBackReleaseVelocity(
    rawVelocity: Float,
    progress: Float,
    earlyImpulse: Float = 0.12f,
): Float {
    val scaled = rawVelocity * 0.3f
    val lowerBound = if (progress < 0.1f) earlyImpulse else 0f
    return scaled.coerceIn(lowerBound, 1f)
}
