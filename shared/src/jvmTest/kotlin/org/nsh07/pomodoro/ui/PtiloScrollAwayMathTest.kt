package org.nsh07.pomodoro.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class PtiloScrollAwayMathTest {

    private val phasePre = PtiloCollapsePhase.PRE
    private val phasePost = PtiloCollapsePhase.POST

    @Test
    fun downwardScrollCollapsesHeaderUpToItsHeight() {
        val height = 480f
        // 一次 120px 的下滑
        assertEquals(120f, ptiloCollapseTarget(0f, -120f, height, phasePre))
        // 连续下滑累计到顶部
        assertEquals(480f, ptiloCollapseTarget(360f, -200f, height, phasePre))
        // 超过头部高度后钳制
        assertEquals(480f, ptiloCollapseTarget(480f, -200f, height, phasePre))
    }

    @Test
    fun upwardScrollDoesNotConsumeInPrePhase() {
        // 默认模式下向上滑由列表先消费，头部只在滚到顶部后的 POST 阶段展开
        assertEquals(320f, ptiloCollapseTarget(320f, 80f, 480f, phasePre))
    }

    @Test
    fun upwardScrollExpandsInPrePhaseWhenRevealOnScrollUpEnabled() {
        assertEquals(240f, ptiloCollapseTarget(320f, 80f, 480f, phasePre, revealOnScrollUp = true))
        assertEquals(0f, ptiloCollapseTarget(60f, 200f, 480f, phasePre, revealOnScrollUp = true))
        assertEquals(0f, ptiloCollapseTarget(0f, 80f, 480f, phasePre, revealOnScrollUp = true))
    }

    @Test
    fun upwardScrollExpandsHeaderInPostPhase() {
        assertEquals(400f, ptiloCollapseTarget(480f, 80f, 480f, phasePost))
        assertEquals(0f, ptiloCollapseTarget(60f, 200f, 480f, phasePost))
        assertEquals(0f, ptiloCollapseTarget(0f, 80f, 480f, phasePost))
    }

    @Test
    fun downwardScrollDoesNotExpandInPostPhase() {
        assertEquals(240f, ptiloCollapseTarget(240f, -90f, 480f, phasePost))
    }

    @Test
    fun zeroHeightHeaderIsAlwaysExpanded() {
        assertEquals(0f, ptiloCollapseTarget(0f, -100f, 0f, phasePre))
        assertEquals(0f, ptiloCollapseTarget(120f, 100f, 0f, phasePost))
    }

    @Test
    fun shrinkingHeaderClampsExistingCollapse() {
        // 清空筛选后头部从 480 变成 200，已收起的 360 应回落到 200
        assertEquals(200f, ptiloCollapseTarget(360f, 0f, 200f, phasePre))
        assertEquals(200f, ptiloCollapseTarget(360f, 0f, 200f, phasePost))
    }

    @Test
    fun flickSequenceCollapsesThenExpandsAtTop() {
        val height = 420f
        var collapse = 0f
        // 连续下滑 3 次，每次 100px
        listOf(-100f, -100f, -100f).forEach { delta ->
            collapse = ptiloCollapseTarget(collapse, delta, height, phasePre)
        }
        assertEquals(300f, collapse)
        // 列表滚回顶部后，POST 阶段逐段展开
        listOf(120f, 120f, 120f).forEach { delta ->
            collapse = ptiloCollapseTarget(collapse, delta, height, phasePost)
        }
        assertEquals(0f, collapse)
    }

    @Test
    fun compactAndLargeHeadersStayWithinBounds() {
        // 覆盖 phone / tablet 宽度与 1.0 / 1.3 / 1.5 字体缩放下的典型头部高度
        val headerHeights = listOf(320f, 400f, 480f, 560f, 680f)
        headerHeights.forEach { height ->
            var collapse = 0f
            repeat(50) {
                collapse = ptiloCollapseTarget(collapse, -40f, height, phasePre)
                assertEquals(true, collapse in 0f..height)
            }
            assertEquals(height, collapse)
            repeat(50) {
                collapse = ptiloCollapseTarget(collapse, 40f, height, phasePost)
                assertEquals(true, collapse in 0f..height)
            }
            assertEquals(0f, collapse)
        }
    }

    @Test
    fun roundingNeverProducesNegativeCollapse() {
        listOf(-0.1f, -0.4f, -1f, -2.5f).forEach { delta ->
            val result = ptiloCollapseTarget(0f, delta, 400f, phasePre)
            assertEquals(true, result >= 0f)
        }
    }
}
