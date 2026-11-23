package org.ptilo.core.domain.media

import org.ptilo.core.domain.UgoiraFrame

/**
 * Ugoira 绝对时间轴帧调度器（纯 Kotlin CommonMain，无平台 UI 依赖）。
 *
 * 核心原理（参考 Shaft FrameSequencePlayer & Pixiv 官方 zip_player）：
 * 1. **绝对时间轴**：基于每帧 delay 预计算累积时间数组 [ends]。
 *    使用开播至今的绝对流逝时间 (elapsedMs % totalDurationMs) 二分反查当前帧，
 *    彻底避免逐帧 relative delay 累加导致的累积延迟和越播越慢问题。
 * 2. **跳帧保速率**：当解码速度或渲染帧率不足时，时间轴自然前进，
 *    跳过滞后帧，确保动画整体速率与真实物理时间严格同步。
 * 3. **完整播控状态计算**：支持倍速（0.25x ~ 2.0x）、单帧步进、拖拽 Seek、循环与单次播放。
 */
class UgoiraFrameScheduler(
    val frames: List<UgoiraFrame>
) {
    companion object {
        const val MIN_DELAY_MS = 10
        const val DEFAULT_DELAY_MS = 100
    }

    /**
     * ends[i] = 第 i 帧结束时的累积物理毫秒。
     * 严格单调递增，用于二分查找。
     */
    val ends: LongArray = LongArray(frames.size).also { arr ->
        var acc = 0L
        for (i in frames.indices) {
            val d = frames[i].delay.coerceAtLeast(MIN_DELAY_MS)
            acc += d
            arr[i] = acc
        }
    }

    /** 一圈完整播放的总时长（毫秒） */
    val totalDurationMs: Long = ends.lastOrNull() ?: 0L

    val frameCount: Int get() = frames.size

    val isEmpty: Boolean get() = frames.isEmpty()

    /**
     * 给定从开播算起的累积流逝毫秒（已乘倍速后），通过二分查找反查应该呈现第几帧。
     *
     * @param elapsedScaledMs 从开播算起的有效毫秒数
     * @param isLooping 是否循环播放
     * @return 对应的帧索引（0 .. frameCount - 1）
     */
    fun frameIndexAt(elapsedScaledMs: Long, isLooping: Boolean = true): Int {
        if (isEmpty || totalDurationMs <= 0L) return 0
        if (elapsedScaledMs < 0L) return 0

        val targetMs = if (isLooping) {
            elapsedScaledMs % totalDurationMs
        } else {
            if (elapsedScaledMs >= totalDurationMs) return frameCount - 1
            elapsedScaledMs
        }

        // 二分查找第一个 ends[i] > targetMs 的位置
        var low = 0
        var high = ends.size - 1
        var result = high

        while (low <= high) {
            val mid = (low + high) ushr 1
            if (ends[mid] > targetMs) {
                result = mid
                high = mid - 1
            } else {
                low = mid + 1
            }
        }
        return result.coerceIn(0, frameCount - 1)
    }

    /**
     * 获取指定帧的起始时间戳（毫秒）
     */
    fun frameStartMs(index: Int): Long {
        if (index <= 0 || isEmpty) return 0L
        val safeIdx = index.coerceAtMost(frameCount - 1)
        return ends[safeIdx - 1]
    }

    /**
     * 单帧前进
     */
    fun stepForward(currentIndex: Int, isLooping: Boolean = true): Int {
        if (isEmpty) return 0
        return if (currentIndex < frameCount - 1) {
            currentIndex + 1
        } else if (isLooping) {
            0
        } else {
            currentIndex
        }
    }

    /**
     * 单帧后退
     */
    fun stepBackward(currentIndex: Int, isLooping: Boolean = true): Int {
        if (isEmpty) return 0
        return if (currentIndex > 0) {
            currentIndex - 1
        } else if (isLooping) {
            frameCount - 1
        } else {
            0
        }
    }

    /**
     * 计算某帧在特定倍速下的有效延迟（毫秒）
     */
    fun effectiveDelayMs(index: Int, speedMultiplier: Float = 1.0f): Long {
        val raw = frames.getOrNull(index)?.delay ?: DEFAULT_DELAY_MS
        val speed = speedMultiplier.coerceIn(0.1f, 10.0f)
        return ((raw / speed).toLong()).coerceAtLeast(MIN_DELAY_MS.toLong())
    }

    /**
     * 计算当前帧在全篇进度比例（0.0f ~ 1.0f）
     */
    fun progressAt(index: Int): Float {
        if (frameCount <= 1) return 1.0f
        return (index.toFloat() / (frameCount - 1)).coerceIn(0.0f, 1.0f)
    }
}
