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
    fun collapsedActionsRespectIndividualTopBarToggles() {
        val settings = PtiloSettings(
            navigation = NavigationSettings(
                topBarShowSearch = true,
                topBarShowQuickReview = false,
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
        assertTrue(actions.showDownloads)
        assertTrue(actions.showSettings)
        assertFalse(actions.showAccount)
        assertEquals(3, actions.enabledToolCount)
        assertTrue(actions.hasAnyTool)
    }
}
