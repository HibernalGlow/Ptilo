package org.nsh07.pomodoro.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 预测性返回物理纯函数回归：曲线、缩放、竖向跟手边距、惯性速度 clamp。
 * 全部为 commonMain 的纯函数，无需 Compose 宿主。
 */
class PtiloBackMathTest {

    @Test
    fun easedProgressIsClampedAndMonotonic() {
        assertEquals(0f, ptiloBackEasedProgress(-1f), 0.0001f)
        assertEquals(0f, ptiloBackEasedProgress(0f), 0.0001f)
        assertEquals(1f, ptiloBackEasedProgress(2f), 0.0001f)
        var previous = -1f
        for (i in 0..20) {
            val value = ptiloBackEasedProgress(i / 20f)
            assertTrue(value >= previous - 0.0001f, "easing must be monotonic at $i")
            previous = value
        }
    }

    @Test
    fun closingScaleTargets085AtFullProgress() {
        assertEquals(1f, ptiloBackClosingScale(0f), 0.0001f)
        assertEquals(PTILO_BACK_TARGET_SCALE, ptiloBackClosingScale(1f), 0.0001f)
        assertEquals(0.925f, ptiloBackClosingScale(0.5f), 0.0001f)
    }

    @Test
    fun lerpInterpolatesLinearly() {
        assertEquals(2f, ptiloBackLerp(0f, 4f, 0.5f), 0.0001f)
        assertEquals(0f, ptiloBackLerp(0f, 4f, 0f), 0.0001f)
        assertEquals(4f, ptiloBackLerp(0f, 4f, 1f), 0.0001f)
    }

    @Test
    fun previewScaleContinuesEnteringAndRestoresExiting() {
        // entering：从 enterStartScale 继续缩到 enterStartScale*TARGET
        assertEquals(
            PTILO_BACK_ENTERING_START_SCALE * PTILO_BACK_TARGET_SCALE,
            ptiloBackPreviewScale(1f, isEntering = true, startScale = 1f, enterStartScale = PTILO_BACK_ENTERING_START_SCALE),
            0.0001f,
        )
        // exiting：从 startScale 回到 1
        assertEquals(
            1f,
            ptiloBackPreviewScale(1f, isEntering = false, startScale = 0.95f, enterStartScale = PTILO_BACK_ENTERING_START_SCALE),
            0.0001f,
        )
    }

    @Test
    fun yOffsetRespectsDisplayMarginAndFollowsFinger() {
        val margin = 8f
        val height = 480f
        val down = ptiloBackYOffset(360f, height, margin)
        val up = ptiloBackYOffset(-360f, height, margin)
        assertTrue(down > 0f, "downward finger yields positive Y")
        assertTrue(up < 0f, "upward finger yields negative Y")
        assertEquals(down, -up, 0.0001f)
        // 下沉量受 (height*(1-0.85)/2 - margin) 上限约束
        val cap = height * (1f - PTILO_BACK_TARGET_SCALE) / 2f - margin
        assertTrue(down <= cap + 0.0001f, "Y offset must not exceed display margin cap")
        assertEquals(0f, ptiloBackYOffset(0f, height, margin), 0.0001f)
        assertEquals(0f, ptiloBackYOffset(360f, 0f, margin), 0.0001f)
    }

    @Test
    fun releaseVelocityClampsToUnitRange() {
        assertEquals(0f, ptiloBackReleaseVelocity(-5f, 0.5f), 0.0001f)
        assertEquals(1f, ptiloBackReleaseVelocity(100f, 0.5f), 0.0001f)
        assertEquals(0.3f, ptiloBackReleaseVelocity(1f, 0.5f), 0.0001f)
    }

    @Test
    fun earlyReleaseGetsImpulseFloorOnlyBelowProgressThreshold() {
        assertEquals(0.12f, ptiloBackReleaseVelocity(0f, 0.05f), 0.0001f)
        assertEquals(0f, ptiloBackReleaseVelocity(0f, 0.5f), 0.0001f)
        // 禁用 quick back 时早释放下限为 0
        assertEquals(0f, ptiloBackReleaseVelocity(0f, 0.05f, earlyImpulse = 0f), 0.0001f)
    }
}
