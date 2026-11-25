package org.nsh07.pomodoro.ui.workspace

import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.shouldHideDockForExpandedBubbles
import org.nsh07.pomodoro.ui.shouldShowQuickReviewBottomBarBubble
import org.ptilo.core.domain.DockProfile
import org.ptilo.core.domain.MobileBubblePlacement
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PtiloTopBarWorkspaceBubbleTest {

    @Test
    fun dockHidingPolicy_topBarBubbleNeverHidesBottomDock() {
        val topBarProfile = DockProfile(mobileBubblePlacement = MobileBubblePlacement.IN_TOP_BAR)

        // 标题栏气泡在展开时就地展开，绝不隐藏底栏 Dock
        assertFalse(
            shouldHideDockForExpandedBubbles(
                workspacesNotEmpty = true,
                barState = BubbleBarVisualState.EXPANDED,
                profile = topBarProfile,
                isPhone = true
            )
        )

        // 收起态更不会隐藏
        assertFalse(
            shouldHideDockForExpandedBubbles(
                workspacesNotEmpty = true,
                barState = BubbleBarVisualState.COLLAPSED,
                profile = topBarProfile,
                isPhone = true
            )
        )
    }

    @Test
    fun dockHidingPolicy_bottomDockAndFloatingBubblesHideDockOnExpand() {
        val bottomDockProfile = DockProfile(mobileBubblePlacement = MobileBubblePlacement.IN_BOTTOM_DOCK)
        val floatingProfile = DockProfile(mobileBubblePlacement = MobileBubblePlacement.FLOATING_ABOVE_DOCK)

        // 嵌入底栏或底栏悬浮气泡展开时，由底部面板接管，应当隐藏 Dock
        assertTrue(
            shouldHideDockForExpandedBubbles(
                workspacesNotEmpty = true,
                barState = BubbleBarVisualState.EXPANDED,
                profile = bottomDockProfile,
                isPhone = true
            )
        )
        assertTrue(
            shouldHideDockForExpandedBubbles(
                workspacesNotEmpty = true,
                barState = BubbleBarVisualState.EXPANDED,
                profile = floatingProfile,
                isPhone = true
            )
        )

        // 工作区为空时不隐藏
        assertFalse(
            shouldHideDockForExpandedBubbles(
                workspacesNotEmpty = false,
                barState = BubbleBarVisualState.EXPANDED,
                profile = bottomDockProfile,
                isPhone = true
            )
        )
    }

    @Test
    fun quickReviewBottomBubble_hiddenOnPhoneWhenBubbleLivesInTopBar() {
        val topBar = DockProfile(mobileBubblePlacement = MobileBubblePlacement.IN_TOP_BAR)
        assertFalse(shouldShowQuickReviewBottomBarBubble(true, true, topBar))
        assertFalse(shouldShowQuickReviewBottomBarBubble(false, true, topBar))

        // 另外两种手机放置方式仍保留回顾底栏里的气泡入口，行为不变。
        assertTrue(shouldShowQuickReviewBottomBarBubble(true, true, DockProfile(mobileBubblePlacement = MobileBubblePlacement.IN_BOTTOM_DOCK)))
        assertTrue(shouldShowQuickReviewBottomBarBubble(true, true, DockProfile(mobileBubblePlacement = MobileBubblePlacement.FLOATING_ABOVE_DOCK)))
    }

    @Test
    fun quickReviewBottomBubble_desktopFollowsBottomDockSetting() {
        assertTrue(shouldShowQuickReviewBottomBarBubble(true, false, DockProfile(workspaceBubblesInBottomDock = true)))
        assertFalse(shouldShowQuickReviewBottomBarBubble(true, false, DockProfile(workspaceBubblesInBottomDock = false)))
    }

    @Test
    fun positionProvider_anchorsBelowAnchorAndRightAligned() {
        val density = Density(density = 2.0f)
        val provider = TopBarBubbleToolbarPositionProvider(density = density, gapDp = 6.dp, marginDp = 8.dp)

        // 模拟窗口 800 × 1600 px (400 × 800 dp)
        val windowSize = IntSize(800, 1600)
        // 模拟右上角气泡锚点：left = 700, right = 780, top = 40, bottom = 120 px
        val anchor = IntRect(left = 700, top = 40, right = 780, bottom = 120)
        // 模拟工具条尺寸：宽 120 px，高 400 px
        val popupSize = IntSize(width = 120, height = 400)

        val position = provider.calculatePosition(
            anchorBounds = anchor,
            windowSize = windowSize,
            layoutDirection = LayoutDirection.Ltr,
            popupContentSize = popupSize
        )

        // targetX = anchor.right - popupSize.width = 780 - 120 = 660 px
        // targetY = anchor.bottom + gapPx = 120 + 12 = 132 px
        assertEquals(IntOffset(660, 132), position)
    }

    @Test
    fun positionProvider_clampsSafelyWhenOverflowingScreen() {
        val density = Density(density = 2.0f)
        val provider = TopBarBubbleToolbarPositionProvider(density = density, gapDp = 6.dp, marginDp = 8.dp)

        val windowSize = IntSize(600, 800)
        // 极端靠右下边缘锚点
        val anchor = IntRect(left = 580, top = 700, right = 620, bottom = 780)
        // 极宽或极高弹层
        val popupSize = IntSize(width = 400, height = 500)

        val position = provider.calculatePosition(
            anchorBounds = anchor,
            windowSize = windowSize,
            layoutDirection = LayoutDirection.Ltr,
            popupContentSize = popupSize
        )

        val marginPx = 16 // 8.dp * 2
        val maxX = windowSize.width - popupSize.width - marginPx // 600 - 400 - 16 = 184
        val maxY = windowSize.height - popupSize.height - marginPx // 800 - 500 - 16 = 284

        assertTrue(position.x in marginPx..maxX)
        assertTrue(position.y in marginPx..maxY)
    }

    @Test
    fun collapsedTopBarBubbleClick_wakesWorkspaceDirectlyIntoPreferredWindowMode() {
        val manager = WorkspaceManager()
        val ws = manager.openArtist(artistId = 1001L, artistName = "Artist 1", initialWindowMode = WorkspaceWindowMode.FLOATING)
        assertEquals(WorkspaceWindowMode.FLOATING, manager.windowMode)
        assertTrue(manager.isWorkspaceFocused)

        // 收起到发现流
        manager.collapseToFeed()
        assertFalse(manager.isWorkspaceFocused)
        assertEquals(WorkspaceWindowMode.COLLAPSED, manager.windowMode)

        // 模拟收起态顶栏气泡点击（无论是单气泡还是多气泡，无论 allowInPlaceExpand 为何值）
        // 核心契约：收起态点击必须直接唤醒并聚焦目标工作区，恢复其 preferredWindowMode
        val targetId = manager.selectedWorkspaceId ?: manager.workspaces.firstOrNull()?.workspaceId
        targetId?.let { manager.selectWorkspace(it, collapseBar = true) }

        assertTrue(manager.isWorkspaceFocused)
        assertEquals(ws.workspaceId, manager.selectedWorkspaceId)
        assertEquals(WorkspaceWindowMode.FLOATING, manager.windowMode)
        assertEquals(BubbleBarVisualState.COLLAPSED, manager.barState)
    }

    @Test
    fun collapsedTopBarBubbleClick_withMultipleWorkspacesAndAllowInPlaceExpandFalse_wakesWorkspace() {
        val manager = WorkspaceManager()
        val ws1 = manager.openArtist(artistId = 1001L, artistName = "Artist 1", initialWindowMode = WorkspaceWindowMode.FLOATING)
        val ws2 = manager.openArtist(artistId = 1002L, artistName = "Artist 2", initialWindowMode = WorkspaceWindowMode.FULLSCREEN)
        assertEquals(2, manager.workspaces.size)

        // 收起
        manager.collapseToFeed()
        assertFalse(manager.isWorkspaceFocused)

        // 模拟 allowInPlaceExpand = false 下点击收起态气泡
        val allowInPlaceExpand = false
        val isExpanded = allowInPlaceExpand && manager.barState == BubbleBarVisualState.EXPANDED
        if (!manager.isWorkspaceFocused) {
            val targetId = manager.selectedWorkspaceId ?: manager.workspaces.firstOrNull()?.workspaceId
            targetId?.let { manager.selectWorkspace(it, collapseBar = true) }
        } else {
            if (allowInPlaceExpand) {
                val nextState = if (isExpanded) BubbleBarVisualState.COLLAPSED else BubbleBarVisualState.EXPANDED
                manager.setBarState(nextState)
            }
        }

        assertTrue(manager.isWorkspaceFocused)
        assertEquals(ws2.workspaceId, manager.selectedWorkspaceId)
        assertEquals(WorkspaceWindowMode.FULLSCREEN, manager.windowMode)
    }

    @Test
    fun focusedTopBarBubbleClick_withAllowInPlaceExpandTrue_togglesExpandedState() {
        val manager = WorkspaceManager()
        manager.openArtist(artistId = 1001L, artistName = "Artist 1")
        assertTrue(manager.isWorkspaceFocused)
        assertEquals(BubbleBarVisualState.COLLAPSED, manager.barState)

        val allowInPlaceExpand = true
        var isExpanded = allowInPlaceExpand && manager.barState == BubbleBarVisualState.EXPANDED

        // 已聚焦时点击：切换原地工具条展开/收起
        val nextState1 = if (isExpanded) BubbleBarVisualState.COLLAPSED else BubbleBarVisualState.EXPANDED
        manager.setBarState(nextState1)
        assertEquals(BubbleBarVisualState.EXPANDED, manager.barState)

        isExpanded = allowInPlaceExpand && manager.barState == BubbleBarVisualState.EXPANDED
        val nextState2 = if (isExpanded) BubbleBarVisualState.COLLAPSED else BubbleBarVisualState.EXPANDED
        manager.setBarState(nextState2)
        assertEquals(BubbleBarVisualState.COLLAPSED, manager.barState)
    }

    @Test
    fun collapsedBottomBarChipClick_wakesTargetWorkspace() {
        val manager = WorkspaceManager()
        manager.openArtist(artistId = 1001L, artistName = "Artist 1", initialWindowMode = WorkspaceWindowMode.FLOATING)
        manager.openArtist(artistId = 1002L, artistName = "Artist 2", initialWindowMode = WorkspaceWindowMode.FULLSCREEN)
        manager.collapseToFeed()
        assertFalse(manager.isWorkspaceFocused)

        // PtiloBottomBarWorkspaceChip 点击逻辑：当 !isWorkspaceFocused 时，直接聚焦目标工作区
        if (!manager.isWorkspaceFocused) {
            val targetId = manager.selectedWorkspaceId ?: manager.workspaces.firstOrNull()?.workspaceId
            targetId?.let { manager.selectWorkspace(it, collapseBar = true) }
        }

        assertTrue(manager.isWorkspaceFocused)
        assertEquals(WorkspaceWindowMode.FULLSCREEN, manager.windowMode)
    }

    @Test
    fun topBarBubbleOwnership_yieldsToOverlayWhenWorkspaceIsFocused() {
        // 主信息流未聚焦工作区时，标题栏模式由主顶栏原地接管气泡展开
        assertTrue(
            shouldTopBarHandleExpandedBubble(
                isPhone = true,
                placement = MobileBubblePlacement.IN_TOP_BAR,
                hideCollapsedPhoneBubble = true,
                isWorkspaceFocused = false
            )
        )
        // 进入回顾/搜索等全屏工作区后，主顶栏被遮挡，必须交由 zIndex(23) 气泡浮层展开
        assertFalse(
            shouldTopBarHandleExpandedBubble(
                isPhone = true,
                placement = MobileBubblePlacement.IN_TOP_BAR,
                hideCollapsedPhoneBubble = true,
                isWorkspaceFocused = true
            )
        )
    }
}
