package org.ptilo.core.domain.media

import org.ptilo.core.domain.UgoiraFrame
import kotlin.test.Test
import kotlin.test.assertEquals

class UgoiraFrameSchedulerTest {

    @Test
    fun testEmptyScheduler() {
        val scheduler = UgoiraFrameScheduler(emptyList())
        assertEquals(0, scheduler.frameCount)
        assertEquals(0L, scheduler.totalDurationMs)
        assertEquals(0, scheduler.frameIndexAt(100L))
        assertEquals(0, scheduler.stepForward(0))
        assertEquals(0, scheduler.stepBackward(0))
    }

    @Test
    fun testVariableFrameDelaysAndBinarySearch() {
        // 4 帧，延迟分别为 50ms, 100ms, 75ms, 125ms
        // ends 累积:
        // 帧 0: ends[0] = 50ms (区间 [0, 50))
        // 帧 1: ends[1] = 150ms (区间 [50, 150))
        // 帧 2: ends[2] = 225ms (区间 [150, 225))
        // 帧 3: ends[3] = 350ms (区间 [225, 350))
        // total = 350ms
        val frames = listOf(
            UgoiraFrame("f0.jpg", 50),
            UgoiraFrame("f1.jpg", 100),
            UgoiraFrame("f2.jpg", 75),
            UgoiraFrame("f3.jpg", 125)
        )
        val scheduler = UgoiraFrameScheduler(frames)

        assertEquals(4, scheduler.frameCount)
        assertEquals(350L, scheduler.totalDurationMs)

        // 边界与中间值测试
        assertEquals(0, scheduler.frameIndexAt(0L))
        assertEquals(0, scheduler.frameIndexAt(25L))
        assertEquals(0, scheduler.frameIndexAt(49L))

        assertEquals(1, scheduler.frameIndexAt(50L))
        assertEquals(1, scheduler.frameIndexAt(100L))
        assertEquals(1, scheduler.frameIndexAt(149L))

        assertEquals(2, scheduler.frameIndexAt(150L))
        assertEquals(2, scheduler.frameIndexAt(200L))
        assertEquals(2, scheduler.frameIndexAt(224L))

        assertEquals(3, scheduler.frameIndexAt(225L))
        assertEquals(3, scheduler.frameIndexAt(300L))
        assertEquals(3, scheduler.frameIndexAt(349L))

        // 循环测试：超过 350ms 自动取模
        assertEquals(0, scheduler.frameIndexAt(350L, isLooping = true))
        assertEquals(0, scheduler.frameIndexAt(370L, isLooping = true))
        assertEquals(1, scheduler.frameIndexAt(410L, isLooping = true)) // 410 % 350 = 60ms -> 帧 1

        // 非循环测试：超过后停在最后一帧
        assertEquals(3, scheduler.frameIndexAt(350L, isLooping = false))
        assertEquals(3, scheduler.frameIndexAt(1000L, isLooping = false))
    }

    @Test
    fun testStepAndProgress() {
        val frames = listOf(
            UgoiraFrame("0.jpg", 100),
            UgoiraFrame("1.jpg", 100),
            UgoiraFrame("2.jpg", 100)
        )
        val scheduler = UgoiraFrameScheduler(frames)

        // 前进
        assertEquals(1, scheduler.stepForward(0))
        assertEquals(2, scheduler.stepForward(1))
        assertEquals(0, scheduler.stepForward(2, isLooping = true))
        assertEquals(2, scheduler.stepForward(2, isLooping = false))

        // 后退
        assertEquals(0, scheduler.stepBackward(1))
        assertEquals(2, scheduler.stepBackward(0, isLooping = true))
        assertEquals(0, scheduler.stepBackward(0, isLooping = false))

        // 时间戳
        assertEquals(0L, scheduler.frameStartMs(0))
        assertEquals(100L, scheduler.frameStartMs(1))
        assertEquals(200L, scheduler.frameStartMs(2))

        // 进度
        assertEquals(0.0f, scheduler.progressAt(0))
        assertEquals(0.5f, scheduler.progressAt(1))
        assertEquals(1.0f, scheduler.progressAt(2))
    }

    @Test
    fun testTimingQuantizerForGif() {
        // 奇数 delay 测试：25ms, 25ms, 25ms, 25ms -> 真实累积 100ms
        // 如果截断为 20ms，4 帧变成 80ms (快 20%)
        // 累积时间轴量化结果应严格保持总长 100ms
        val rawDelays = listOf(25, 25, 25, 25)
        val quantized = UgoiraTimingQuantizer.quantizeForGif(rawDelays)

        assertEquals(4, quantized.size)
        // 帧 0: 目标 30 -> 分配 30ms
        // 帧 1: 目标 50 -> 分配 20ms
        // 帧 2: 目标 80 -> 分配 30ms
        // 帧 3: 目标 100 -> 分配 20ms
        val total = quantized.sum()
        assertEquals(100, total)
        for (q in quantized) {
            assertEquals(0, q % 10, "每帧 delay 必须为 10ms 整数倍")
        }
    }
}
