package org.ptilo.core.domain.media

/**
 * Ugoira 动图时间轴量化工具（借鉴自 Shaft `gifFrameDelaysMs`）。
 *
 * GIF 容器的帧延迟规范最小刻度为 10ms (cs)，且标准播放器通常为向下取整或截断。
 * 如果对每帧独立取整，会导致整部动图的总时长发生累积漂移（例如 25ms 全被截成 20ms 会快 20%）。
 *
 * 本算法按 **累积时间轴 (Cumulative Timeline)** 量化：
 * 第 i 帧的目标结束时刻四舍五入到最近的 10ms，与上一帧写入的结束时刻相减作为本帧延迟。
 * 单帧误差 ≤ 5ms 且不累积，总播放时长与原始帧序列及 MP4 严格一致。
 */
object UgoiraTimingQuantizer {

    private const val MIN_GIF_DELAY_MS = 10

    /**
     * 将真实的逐帧延迟量化为 GIF 格式兼容的延迟列表（毫秒，全为 10 的倍数且 ≥ 10ms）。
     */
    fun quantizeForGif(delaysMs: List<Int>): List<Int> {
        if (delaysMs.isEmpty()) return emptyList()
        val out = ArrayList<Int>(delaysMs.size)
        var elapsedMs = 0   // 原始真实累积时刻
        var assignedMs = 0  // 写入 GIF 的累积时刻（10 的倍数）

        for (delay in delaysMs) {
            val safeDelay = delay.coerceAtLeast(MIN_GIF_DELAY_MS)
            elapsedMs += safeDelay
            // 四舍五入到最近的 10ms 桶
            val target = ((elapsedMs + 5) / 10) * 10
            val frameDelay = (target - assignedMs).coerceAtLeast(MIN_GIF_DELAY_MS)
            assignedMs += frameDelay
            out.add(frameDelay)
        }
        return out
    }
}
