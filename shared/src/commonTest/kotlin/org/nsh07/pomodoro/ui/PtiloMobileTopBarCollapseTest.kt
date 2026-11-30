package org.nsh07.pomodoro.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import org.ptilo.core.domain.NavigationSettings
import org.ptilo.core.domain.PtiloSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PtiloMobileTopBarCollapseTest {
    @Test
    fun scrollStateCollapsesAndExpandsAcrossThresholdsWithCooldown() {
        var nowMs = 1_000L
        val state = PtiloMobileTopBarScrollState(
            collapseThresholdPx = 30f,
            expandThresholdPx = 18f,
            clockMillis = { nowMs }
        )
        state.enabled = true

        state.nestedScrollConnection.onPostScroll(Offset(0f, -20f), Offset.Zero, NestedScrollSource.UserInput)
        assertFalse(state.isCollapsed)

        state.nestedScrollConnection.onPostScroll(Offset(0f, -15f), Offset.Zero, NestedScrollSource.UserInput)
        assertTrue(state.isCollapsed)

        // 冷却窗口内反向抖动不应立即反复切换
        nowMs += 100L
        state.nestedScrollConnection.onPostScroll(Offset(0f, 40f), Offset.Zero, NestedScrollSource.UserInput)
        assertTrue(state.isCollapsed)

        // 冷却过后，用户向下滚动超过阈值才恢复
        nowMs += 300L
        state.nestedScrollConnection.onPostScroll(Offset(0f, 10f), Offset.Zero, NestedScrollSource.UserInput)
        assertTrue(state.isCollapsed)

        state.nestedScrollConnection.onPostScroll(Offset(0f, 10f), Offset.Zero, NestedScrollSource.UserInput)
        assertFalse(state.isCollapsed)
    }

    @Test
    fun scrollStateIgnoresSideEffectAndDisabledInput() {
        val state = PtiloMobileTopBarScrollState(
            collapseThresholdPx = 20f,
            expandThresholdPx = 10f,
            clockMillis = { 1_000L }
        )
        state.enabled = true

        state.nestedScrollConnection.onPostScroll(Offset(0f, -100f), Offset.Zero, NestedScrollSource.SideEffect)
        assertFalse(state.isCollapsed)

        state.enabled = false
        state.nestedScrollConnection.onPostScroll(Offset(0f, -100f), Offset.Zero, NestedScrollSource.UserInput)
        assertFalse(state.isCollapsed)
    }

    @Test
    fun continuousModeConsumesPreScrollFirstAndHandsOffRemainderSeamlessly() {
        val state = PtiloMobileTopBarScrollState(
            collapseThresholdPx = 30f,
            expandThresholdPx = 18f
        )
        state.enabled = true
        state.updateTopBarHeight(100f)

        // 首次上滑 40px：顶栏 1:1 消费全部 40px，不让子级提前隐藏
        val c1 = state.nestedScrollConnection.onPreScroll(Offset(0f, -40f), NestedScrollSource.UserInput)
        assertEquals(-40f, c1.y)
        assertEquals(40f, state.collapsePx)
        assertFalse(state.isCollapsed)

        // 再上滑 90px：顶栏消费剩余 60px 后完全收起，余下 30px 同一帧交接给子级头部
        val c2 = state.nestedScrollConnection.onPreScroll(Offset(0f, -90f), NestedScrollSource.UserInput)
        assertEquals(-60f, c2.y)
        assertEquals(100f, state.collapsePx)
        assertTrue(state.isCollapsed)

        // 已完全收起后再上滑，不再消费，全部交给子级头部/列表
        val c3 = state.nestedScrollConnection.onPreScroll(Offset(0f, -50f), NestedScrollSource.UserInput)
        assertEquals(0f, c3.y)
        assertEquals(100f, state.collapsePx)

        // 往回滚时，onPreScroll 立即 1:1 消费向上位移展开顶栏，完全展开后同帧把剩余位移交接给子级头部/列表
        val u1 = state.nestedScrollConnection.onPreScroll(Offset(0f, 70f), NestedScrollSource.UserInput)
        assertEquals(70f, u1.y)
        assertEquals(30f, state.collapsePx)
        assertFalse(state.isCollapsed)

        val u2 = state.nestedScrollConnection.onPreScroll(Offset(0f, 50f), NestedScrollSource.UserInput)
        assertEquals(30f, u2.y)
        assertEquals(0f, state.collapsePx)
        assertFalse(state.isCollapsed)

        // 已完全展开后再往回滚，不再消费，全部交给子级头部/列表
        val u3 = state.nestedScrollConnection.onPreScroll(Offset(0f, 40f), NestedScrollSource.UserInput)
        assertEquals(0f, u3.y)
        assertEquals(0f, state.collapsePx)

        // 兜底路径：若子组件绕过 PRE 直接派发 POST 向上位移，同样 1:1 拉出顶栏
        state.nestedScrollConnection.onPreScroll(Offset(0f, -100f), NestedScrollSource.UserInput)
        assertEquals(100f, state.collapsePx)
        val e1 = state.nestedScrollConnection.onPostScroll(Offset.Zero, Offset(0f, 70f), NestedScrollSource.UserInput)
        assertEquals(70f, e1.y)
        assertEquals(30f, state.collapsePx)
        assertFalse(state.isCollapsed)

        val e2 = state.nestedScrollConnection.onPostScroll(Offset.Zero, Offset(0f, 50f), NestedScrollSource.UserInput)
        assertEquals(30f, e2.y)
        assertEquals(0f, state.collapsePx)
        assertFalse(state.isCollapsed)
    }

    @Test
    fun collapsedActionsRespectIndividualTopBarToggles() {
        val settings = PtiloSettings(
            navigation = NavigationSettings(
                topBarShowSearch = true,
                topBarShowQuickReview = false,
                topBarShowSync = true,
                topBarShowDownloads = true,
                topBarShowSettings = true,
                topBarShowAccount = false
            )
        )
        val actions = buildCollapsedTopBarActions(
            activeTab = PtiloTab.RECOMMEND,
            settings = settings,
            activeDownloadCount = 2,
            authStatus = null,
            onOpenSearch = {},
            onOpenQuickReview = {},
            onOpenDownloads = {},
            onOpenSettings = {},
            onAccountClick = {},
            onRestoreTopBar = {}
        )

        assertTrue(actions.showSearch)
        assertFalse(actions.showQuickReview)
        assertTrue(actions.showSync)
        assertTrue(actions.showDownloads)
        assertTrue(actions.showSettings)
        assertFalse(actions.showAccount)
        assertEquals(4, actions.enabledToolCount)
        assertTrue(actions.hasAnyTool)
    }
}
