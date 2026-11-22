package org.nsh07.pomodoro.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.workspace.PtiloBottomBarWorkspaceChip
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

/** Top-bar workspace bubble chip, used when the phone places bubbles in the title bar. */
@Composable
internal fun PtiloTopBarWorkspaceBubble(manager: WorkspaceManager, settings: PtiloSettings, placement: MobileBubblePlacement) {
    if (placement != MobileBubblePlacement.IN_TOP_BAR || manager.workspaces.isEmpty()) return
    PtiloBottomBarWorkspaceChip(manager, settings)
}
