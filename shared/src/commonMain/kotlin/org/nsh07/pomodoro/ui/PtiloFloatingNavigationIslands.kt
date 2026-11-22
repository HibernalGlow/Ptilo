package org.nsh07.pomodoro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.menu
import tomato.shared.generated.resources.pfp

/** Single source of truth for the floating navigation islands' geometry. */
internal object FloatingIslandsMetrics {
    val Edge = 16.dp
    val IslandWidth = 64.dp
    val IconTarget = 48.dp
    val Corner = RoundedCornerShape(24.dp)
    val Elevation = 2.dp
    val ContentInset: Dp get() = Edge + IslandWidth + 8.dp
}

/**
 * Two independent floating navigation islands: primary navigation at the top,
 * actions (playback, workspaces, menu, settings) at the bottom. The space between
 * them is fully transparent and the whole layer floats above the content.
 *
 * Tablet/desktop only — callers gate on `effectiveSidebar` (phone uses the bottom dock).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PtiloFloatingNavigationIslands(
    visibleTabs: List<PtiloTab>,
    activeTab: PtiloTab,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    workspaceBubbleCount: Int,
    workspaceBubblesExpanded: Boolean,
    onTabSelect: (PtiloTab) -> Unit,
    onToggleWorkspaceBubbles: () -> Unit,
    onOpenDockCustomize: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalPtiloStrings.current
    val (primaryTabs, actionTabs) = visibleTabs.partitionForFloatingIslands()
    val profile = settings.activeDockProfile
    val selectedContainer = if (profile.vibrant) colorScheme.primaryContainer else colorScheme.secondaryContainer
    val selectedContent = if (profile.vibrant) colorScheme.onPrimaryContainer else colorScheme.onSecondaryContainer

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .zIndex(8f)
    ) {
        // Reserve room for the bottom island + top logo so a short window never
        // lets the two islands collide; the top list scrolls within its budget.
        val tabListMaxHeight = (maxHeight - 320.dp).coerceAtLeast(120.dp)
        val logoSize = if (windowTier == PtiloWindowTier.TABLET) 32.dp else 36.dp

        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(
                    start = FloatingIslandsMetrics.Edge,
                    top = FloatingIslandsMetrics.Edge,
                    bottom = FloatingIslandsMetrics.Edge,
                ),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.Start,
        ) {
            IslandSurface(modifier = Modifier.width(FloatingIslandsMetrics.IslandWidth)) {
                Column(
                    modifier = Modifier.padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PtiloExpressiveLogo(size = logoSize)
                    Spacer(Modifier.height(8.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = tabListMaxHeight)
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        primaryTabs.forEach { tab ->
                            IslandTabIcon(
                                tab = tab,
                                label = tab.label(strings),
                                selected = tab == activeTab,
                                selectedContainer = selectedContainer,
                                selectedContent = selectedContent,
                                onClick = { onTabSelect(tab) },
                            )
                        }
                    }
                }
            }

            IslandSurface(modifier = Modifier.width(FloatingIslandsMetrics.IslandWidth)) {
                Column(
                    modifier = Modifier.padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    actionTabs.forEach { tab ->
                        IslandTabIcon(
                            tab = tab,
                            label = tab.label(strings),
                            selected = tab == activeTab,
                            selectedContainer = selectedContainer,
                            selectedContent = selectedContent,
                            onClick = { onTabSelect(tab) },
                        )
                    }
                    if (workspaceBubbleCount > 0) {
                        IslandActionIcon(
                            icon = painterResource(Res.drawable.pfp),
                            label = strings.navWorkspaceTip,
                            selected = workspaceBubblesExpanded,
                            selectedContainer = selectedContainer,
                            selectedContent = selectedContent,
                            badgeCount = workspaceBubbleCount,
                            onClick = onToggleWorkspaceBubbles,
                        )
                    }
                    IslandActionIcon(
                        icon = painterResource(Res.drawable.menu),
                        label = strings.navCustomizeTip,
                        selected = false,
                        selectedContainer = selectedContainer,
                        selectedContent = selectedContent,
                        onClick = onOpenDockCustomize,
                    )
                }
            }
        }
    }
}

@Composable
private fun IslandSurface(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = FloatingIslandsMetrics.Corner,
        color = colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
        tonalElevation = FloatingIslandsMetrics.Elevation,
        modifier = modifier.clip(FloatingIslandsMetrics.Corner),
        content = content,
    )
}

@Composable
private fun IslandTabIcon(
    tab: PtiloTab,
    label: String,
    selected: Boolean,
    selectedContainer: Color,
    selectedContent: Color,
    onClick: () -> Unit,
) {
    IslandActionIcon(
        icon = painterResource(if (selected) tab.selectedIcon else tab.icon),
        label = label,
        selected = selected,
        selectedContainer = selectedContainer,
        selectedContent = selectedContent,
        onClick = onClick,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IslandActionIcon(
    icon: Painter,
    label: String,
    selected: Boolean,
    selectedContainer: Color,
    selectedContent: Color,
    onClick: () -> Unit,
    badgeCount: Int = 0,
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
            tonalElevation = if (selected) 1.dp else 0.dp,
            modifier = Modifier
                .size(FloatingIslandsMetrics.IconTarget)
                .clip(shapes.large)
                .clickable(onClick = onClick)
                .semantics {
                    contentDescription = label
                    this.selected = selected
                },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = icon,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                )
                if (badgeCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 4.dp, end = 4.dp)
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (badgeCount > 9) "9+" else badgeCount.toString(),
                            style = typography.labelSmall,
                            color = colorScheme.onPrimary,
                        )
                    }
                }
            }
        }
    }
}
