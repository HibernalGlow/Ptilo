package org.nsh07.pomodoro.ui.comic

/**
 * 漫画阅读器 V3 滚轮翻页节流器：
 * - 抑制 macOS 触控板惯性滚动与 MOS/LinearMouse 等平滑滚动插件产生的连续微步事件，确保“拨一下只翻一页”；
 * - 保留普通鼠标单格滚轮（含 macOS 低速单格 0.1 delta）的即时响应；
 * - 支持反向快速回翻（更短的反向冷却）。
 */
internal class ComicWheelPageStepper(
    private val triggerThreshold: Float = 0.08f,
    private val cooldownMs: Long = 280L,
    private val reverseCooldownMs: Long = 120L,
    private val gestureGapMs: Long = 90L,
) {
    private var accumulatedDelta: Float = 0f
    private var lastEventMs: Long = Long.MIN_VALUE
    private var lastFlipMs: Long = Long.MIN_VALUE
    private var lastFlipDir: Int = 0
    private var lastAbsDelta: Float = 0f
    private var absorbingInertia: Boolean = false

    fun onScroll(deltaY: Float, nowMs: Long): Int {
        if (deltaY == 0f) return 0
        val dir = if (deltaY > 0f) 1 else -1
        val absDelta = kotlin.math.abs(deltaY)
        val gapSinceLastEvent = if (lastEventMs == Long.MIN_VALUE) Long.MAX_VALUE else nowMs - lastEventMs
        val elapsedSinceFlip = if (lastFlipMs == Long.MIN_VALUE) Long.MAX_VALUE else nowMs - lastFlipMs

        if (gapSinceLastEvent >= gestureGapMs) {
            accumulatedDelta = 0f
            absorbingInertia = false
        }

        val requiredCooldown = if (lastFlipDir != 0 && dir != lastFlipDir) reverseCooldownMs else cooldownMs
        if (elapsedSinceFlip < requiredCooldown) {
            lastEventMs = nowMs
            lastAbsDelta = absDelta
            accumulatedDelta = 0f
            return 0
        }

        if (absorbingInertia && dir == lastFlipDir && gapSinceLastEvent < gestureGapMs) {
            val isNewImpulse = absDelta > lastAbsDelta * 1.5f && absDelta >= 0.4f
            if (!isNewImpulse) {
                lastEventMs = nowMs
                lastAbsDelta = absDelta
                return 0
            }
            absorbingInertia = false
            accumulatedDelta = 0f
        }

        if ((accumulatedDelta > 0f && dir < 0) || (accumulatedDelta < 0f && dir > 0)) {
            accumulatedDelta = 0f
        }
        accumulatedDelta += deltaY
        lastEventMs = nowMs
        lastAbsDelta = absDelta

        if (kotlin.math.abs(accumulatedDelta) >= triggerThreshold) {
            accumulatedDelta = 0f
            lastFlipMs = nowMs
            lastFlipDir = dir
            absorbingInertia = true
            return dir
        }
        return 0
    }
}
