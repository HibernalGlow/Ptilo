package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.contextmenu.ptiloPreferRightClickMenu
import org.nsh07.pomodoro.ui.contextmenu.ptiloSecondaryMenuTrigger
import org.nsh07.pomodoro.ui.theme.LocalAppFonts
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.backup
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.menu
import tomato.shared.generated.resources.play
import tomato.shared.generated.resources.settings
import tomato.shared.generated.resources.settings_filled

/** Geometry shared by the floating-island and classic-rail renderers. */
internal object SidebarMetrics {
    val Edge = 16.dp
    val CollapsedWidth = 80.dp
    val ExpandedTabletWidth = 200.dp
    val ExpandedDesktopWidth = 220.dp
    val IconTarget = 48.dp
    val Corner = RoundedCornerShape(24.dp)
    val Elevation = 2.dp

    fun width(expanded: Boolean, isTablet: Boolean): Dp =
        if (expanded) (if (isTablet) ExpandedTabletWidth else ExpandedDesktopWidth) else CollapsedWidth

    /** Content must clear the sidebar plus a small gutter so card info is never covered. */
    fun contentInset(expanded: Boolean, isTablet: Boolean): Dp = Edge + width(expanded, isTablet) + 8.dp
}

/**
 * Brand lockup: logo + animated “Ptilo” title when expanded.
 *
 * The logo is always left-anchored and only its start padding is animated from the
 * expanded inset to the collapsed centred inset. Collapsing just shrinks the title
 * in place, so the logo never drifts left then snaps back to centre.
 */
@OptIn(ExperimentalAnimationApi::class)
@Composable
internal fun SidebarBrand(
    expanded: Boolean,
    isTablet: Boolean,
    modifier: Modifier = Modifier,
) {
    val motion = motionScheme
    val logoSize = if (isTablet) 32.dp else 36.dp
    // In the collapsed rail the logo must be centred: (railWidth - logoSize) / 2.
    val collapsedStart = (SidebarMetrics.CollapsedWidth - logoSize) / 2
    val brandStart by animateDpAsState(
        targetValue = if (expanded) 12.dp else collapsedStart,
        animationSpec = motion.defaultSpatialSpec(),
    )
    PtiloWorkspaceSwitcherAnchor(
        settings = null,
        onUpdateSettings = null,
        modifier = modifier.fillMaxWidth().padding(start = brandStart)
    ) { activeWs ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(vertical = 4.dp, horizontal = 4.dp)
        ) {
            PtiloExpressiveLogo(size = logoSize)
            AnimatedVisibility(
                visible = expanded,
                enter = expandHorizontally(motion.defaultSpatialSpec()) + fadeIn(),
                exit = shrinkHorizontally(motion.defaultSpatialSpec()) + fadeOut(),
            ) {
                androidx.compose.foundation.layout.Column {
                    Text(
                        text = activeWs?.name ?: "Ptilo",
                        style = typography.titleLargeEmphasized.copy(fontFamily = LocalAppFonts.current.topBarTitle),
                        color = colorScheme.primary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (activeWs != null && activeWs.subtitle.isNotBlank()) {
                        Text(
                            text = activeWs.subtitle,
                            style = typography.labelSmall,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** One navigation entry shared by both renderers: icon-only (tooltip) or icon + label. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SidebarNavItem(
    icon: Painter,
    label: String,
    selected: Boolean,
    expanded: Boolean,
    selectedContainer: Color,
    selectedContent: Color,
    onClick: () -> Unit,
    badgeCount: Int = 0,
    modifier: Modifier = Modifier,
) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.End),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
    ) {
        Surface(
            shape = shapes.large,
            color = if (selected) selectedContainer else Color.Transparent,
            contentColor = if (selected) selectedContent else colorScheme.onSurfaceVariant,
            modifier = modifier
                .then(if (expanded) Modifier.fillMaxWidth().padding(horizontal = 8.dp) else Modifier.size(SidebarMetrics.IconTarget))
                .height(SidebarMetrics.IconTarget)
                .clip(shapes.large)
                .clickable(onClick = onClick)
                .semantics {
                    contentDescription = label
                    this.selected = selected
                },
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                androidx.compose.material3.BadgedBox(
                    badge = {
                        if (badgeCount > 0) {
                            androidx.compose.material3.Badge(
                                containerColor = colorScheme.primary,
                                contentColor = colorScheme.onPrimary,
                            ) { Text(if (badgeCount > 99) "99+" else badgeCount.toString()) }
                        }
                    }
                ) {
                    Icon(painter = icon, contentDescription = null, modifier = Modifier.size(24.dp))
                }
                if (expanded) {
                    Text(
                        text = label,
                        style = typography.labelLarge,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Bottom action shared by both renderers: click toggles expand, long-press customizes. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun SidebarToggleButton(
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onOpenDockCustomize: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalPtiloStrings.current
    val haptic = LocalHapticFeedback.current
    val tooltip = if (expanded) strings.sidebarCollapseTip else strings.sidebarExpandTip
    val tooltipState = rememberTooltipState()
    val openCustomize: () -> Unit = {
        tooltipState.dismiss()
        onOpenDockCustomize()
    }
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.End),
        tooltip = { PlainTooltip { Text(tooltip) } },
        state = tooltipState,
        enableUserInput = ptiloPreferRightClickMenu,
    ) {
        Surface(
            shape = shapes.medium,
            color = colorScheme.surfaceContainerHigh.copy(alpha = 0.6f),
            contentColor = colorScheme.onSurfaceVariant,
            modifier = modifier
                .then(if (expanded) Modifier.fillMaxWidth().padding(horizontal = 8.dp) else Modifier.size(SidebarMetrics.IconTarget))
                .height(SidebarMetrics.IconTarget)
                .clip(shapes.medium)
                .ptiloSecondaryMenuTrigger(openCustomize)
                .combinedClickable(
                    onClick = onToggleExpand,
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        openCustomize()
                    },
                )
                .semantics { contentDescription = tooltip },
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(painter = painterResource(Res.drawable.menu), contentDescription = null, modifier = Modifier.size(24.dp))
                if (expanded) {
                    Text(
                        text = strings.sidebarCollapse,
                        style = typography.labelLarge,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Global quick actions (quick review / downloads / settings) that used to live only in
 * the top bar. When a sidebar is present they are shown here instead — deduplicated
 * against tabs already visible in the rail/dock so nothing appears twice.
 */
@Composable
internal fun SidebarQuickActions(
    activeTab: PtiloTab,
    visibleTabs: List<PtiloTab>,
    settings: PtiloSettings,
    expanded: Boolean,
    activeDownloadCount: Int,
    isSyncing: Boolean = false,
    onTriggerSync: () -> Unit = {},
    onOpenQuickReview: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val strings = LocalPtiloStrings.current
    val profile = settings.activeDockProfile
    val selectedContainer = if (profile.vibrant) colorScheme.primaryContainer else colorScheme.secondaryContainer
    val selectedContent = if (profile.vibrant) colorScheme.onPrimaryContainer else colorScheme.onSecondaryContainer
    val shown = visibleTabs.toSet()

    if (settings.navigation.topBarShowQuickReview && PtiloTab.QUICK_REVIEW !in shown) {
        SidebarNavItem(
            icon = painterResource(Res.drawable.play),
            label = strings.tabQuickReview,
            selected = activeTab == PtiloTab.QUICK_REVIEW,
            expanded = expanded,
            selectedContainer = selectedContainer,
            selectedContent = selectedContent,
            onClick = onOpenQuickReview,
        )
    }
    if (settings.navigation.topBarShowSync) {
        SidebarNavItem(
            icon = painterResource(Res.drawable.backup),
            label = if (isSyncing) "同步中…" else "立即同步",
            selected = isSyncing,
            expanded = expanded,
            selectedContainer = selectedContainer,
            selectedContent = selectedContent,
            onClick = onTriggerSync,
        )
    }
    if (settings.topBarShowDownloads && PtiloTab.DOWNLOADS !in shown) {
        SidebarNavItem(
            icon = painterResource(Res.drawable.download),
            label = strings.tabDownloads,
            selected = activeTab == PtiloTab.DOWNLOADS || activeDownloadCount > 0,
            expanded = expanded,
            selectedContainer = selectedContainer,
            selectedContent = selectedContent,
            onClick = onOpenDownloads,
            badgeCount = activeDownloadCount,
        )
    }
    if (settings.topBarShowSettings && PtiloTab.SETTINGS !in shown) {
        SidebarNavItem(
            icon = painterResource(if (activeTab == PtiloTab.SETTINGS) Res.drawable.settings_filled else Res.drawable.settings),
            label = strings.tabSettings,
            selected = activeTab == PtiloTab.SETTINGS,
            expanded = expanded,
            selectedContainer = selectedContainer,
            selectedContent = selectedContent,
            onClick = onOpenSettings,
        )
    }
}
