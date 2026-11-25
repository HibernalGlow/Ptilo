package org.nsh07.pomodoro.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.workspace.BubbleBarVisualState
import org.nsh07.pomodoro.ui.workspace.PtiloBottomBarWorkspaceChip
import org.nsh07.pomodoro.ui.workspace.PtiloTopBarInPlaceWorkspaceBubble
import org.nsh07.pomodoro.ui.workspace.WorkspaceManager
import org.ptilo.core.domain.DockProfile
import org.ptilo.core.domain.MobileBubblePlacement
import org.ptilo.core.domain.PtiloSettings

/** Animated left inset for the sidebar overlay, shared by the host screen. */
@Composable
internal fun animateSidebarInset(
    effectiveSidebar: Boolean,
    expanded: Boolean,
    isTablet: Boolean,
    spec: FiniteAnimationSpec<Dp>,
): Dp {
    val target = if (effectiveSidebar) SidebarMetrics.contentInset(expanded, isTablet) else 0.dp
    return animateDpAsState(targetValue = target, animationSpec = spec).value
}

/** Whether the workspace bubble chip belongs in the bottom dock for the current platform. */
internal fun DockProfile.bubblesInBottomDock(isPhone: Boolean): Boolean =
    if (isPhone) mobileBubblePlacement == MobileBubblePlacement.IN_BOTTOM_DOCK else workspaceBubblesInBottomDock

/** Whether the independent floating phone capsule must be suppressed for the current placement. */
internal fun DockProfile.suppressPhoneFloatingBubble(isPhone: Boolean): Boolean =
    isPhone && mobileBubblePlacement != MobileBubblePlacement.FLOATING_ABOVE_DOCK

/** Whether the bottom dock must hide when bubbles expand. Top-bar bubbles expand in-place and never hide the dock. */
internal fun shouldHideDockForExpandedBubbles(
    workspacesNotEmpty: Boolean,
    barState: BubbleBarVisualState,
    profile: DockProfile,
    isPhone: Boolean,
    topBarCollapsed: Boolean = false
): Boolean = workspacesNotEmpty && barState == BubbleBarVisualState.EXPANDED &&
    (!isPhone || profile.mobileBubblePlacement != MobileBubblePlacement.IN_TOP_BAR || topBarCollapsed)

/**
 * Whether a special panel's own bottom bar (e.g. quick review) should repeat the workspace chip.
 * On phones the chip lives in exactly one place: the title bar when that placement is chosen,
 * otherwise the bottom bar. Tablet/desktop keep their independent bottom-dock setting.
 */
internal fun shouldShowQuickReviewBottomBarBubble(
    hasWorkspaces: Boolean,
    isPhone: Boolean,
    profile: DockProfile
): Boolean = hasWorkspaces && if (isPhone) {
    profile.mobileBubblePlacement != MobileBubblePlacement.IN_TOP_BAR
} else {
    profile.workspaceBubblesInBottomDock
}

/** Top-bar workspace bubble chip, used when the phone places bubbles in the title bar (with in-place expansion). */
@Composable
internal fun PtiloTopBarWorkspaceBubble(
    manager: WorkspaceManager,
    settings: PtiloSettings,
    placement: MobileBubblePlacement,
    allowInPlaceExpand: Boolean = true
) {
    if (placement != MobileBubblePlacement.IN_TOP_BAR || manager.workspaces.isEmpty()) return
    PtiloTopBarInPlaceWorkspaceBubble(manager, settings, allowInPlaceExpand = allowInPlaceExpand)
}
