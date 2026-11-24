package org.nsh07.pomodoro.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.domain.PtiloSettings

/**
 * Two independent floating navigation islands: brand + primary navigation at the top,
 * actions at the bottom. The space between them is transparent and the layer floats
 * above content. Expand/collapse and embedded workspace bubbles behave exactly like
 * the classic rail — both renderers share [SidebarNavItem], [SidebarToggleButton] etc.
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
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onTabSelect: (PtiloTab) -> Unit,
    onOpenDockCustomize: () -> Unit,
    workspaceBubbleSlot: (@Composable (Boolean) -> Unit)? = null,
    quickActionsSlot: (@Composable (Boolean) -> Unit)? = null,
    pulseHubSlot: (@Composable (Boolean, Modifier) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val strings = LocalPtiloStrings.current
    val motion = motionScheme
    val isTablet = windowTier == PtiloWindowTier.TABLET
    val (primaryTabs, actionTabs) = visibleTabs.partitionForFloatingIslands()
    val profile = settings.activeDockProfile
    val selectedContainer = if (profile.vibrant) colorScheme.primaryContainer else colorScheme.secondaryContainer
    val selectedContent = if (profile.vibrant) colorScheme.onPrimaryContainer else colorScheme.onSecondaryContainer

    val targetWidth = SidebarMetrics.width(expanded, isTablet)
    val animatedWidth by animateDpAsState(targetValue = targetWidth, animationSpec = motion.defaultSpatialSpec())

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .zIndex(8f)
    ) {
        // Each island gets a bounded slice of height and scrolls internally, so a short
        // window (or many workspaces) can never make the two islands overlap.
        val navListMaxHeight = (maxHeight * 0.38f).coerceAtLeast(100.dp)
        val bottomMaxHeight = (maxHeight * 0.42f).coerceAtLeast(140.dp)

        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(start = SidebarMetrics.Edge, top = SidebarMetrics.Edge, bottom = SidebarMetrics.Edge),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.Start,
        ) {
            IslandSurface(modifier = Modifier.width(animatedWidth)) {
                Column(
                    modifier = Modifier.padding(vertical = 8.dp),
                    horizontalAlignment = if (expanded) Alignment.Start else Alignment.CenterHorizontally,
                ) {
                    SidebarBrand(expanded = expanded, isTablet = isTablet)
                    Spacer(Modifier.height(8.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = navListMaxHeight)
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = if (expanded) Alignment.Start else Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        primaryTabs.forEach { tab ->
                            SidebarNavItem(
                                icon = painterResource(if (tab == activeTab) tab.selectedIcon else tab.icon),
                                label = tab.label(strings),
                                selected = tab == activeTab,
                                expanded = expanded,
                                selectedContainer = selectedContainer,
                                selectedContent = selectedContent,
                                onClick = { onTabSelect(tab) },
                            )
                        }
                    }
                }
            }

            if (pulseHubSlot != null) {
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier
                        .weight(1f)
                        .width(animatedWidth)
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    pulseHubSlot(expanded, Modifier.fillMaxSize())
                }
            }

            IslandSurface(modifier = Modifier.width(animatedWidth)) {
                Column(
                    modifier = Modifier
                        .padding(vertical = 8.dp)
                        .heightIn(max = bottomMaxHeight)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = if (expanded) Alignment.Start else Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    actionTabs.forEach { tab ->
                        SidebarNavItem(
                            icon = painterResource(if (tab == activeTab) tab.selectedIcon else tab.icon),
                            label = tab.label(strings),
                            selected = tab == activeTab,
                            expanded = expanded,
                            selectedContainer = selectedContainer,
                            selectedContent = selectedContent,
                            onClick = { onTabSelect(tab) },
                        )
                    }
                    quickActionsSlot?.invoke(expanded)
                    workspaceBubbleSlot?.invoke(expanded)
                    SidebarToggleButton(
                        expanded = expanded,
                        onToggleExpand = onToggleExpand,
                        onOpenDockCustomize = onOpenDockCustomize,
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
        shape = SidebarMetrics.Corner,
        color = colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
        tonalElevation = SidebarMetrics.Elevation,
        modifier = modifier.clip(SidebarMetrics.Corner),
        content = content,
    )
}
