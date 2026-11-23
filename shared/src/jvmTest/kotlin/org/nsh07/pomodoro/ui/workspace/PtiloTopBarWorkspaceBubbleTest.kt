package org.nsh07.pomodoro.ui.workspace

import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.shouldHideDockForExpandedBubbles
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
}
