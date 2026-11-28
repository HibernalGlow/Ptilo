package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.FloatingToolbarDefaults.ScreenOffset
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.domain.DockLabelMode
import org.ptilo.core.domain.DockStyle
import org.ptilo.core.domain.GlobalHubAnchor
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.leaderboard
import tomato.shared.generated.resources.leaderboard_filled
import tomato.shared.generated.resources.monitoring
import tomato.shared.generated.resources.monitoring_filled
import tomato.shared.generated.resources.person
import tomato.shared.generated.resources.person_filled
import tomato.shared.generated.resources.play
import tomato.shared.generated.resources.recommend
import tomato.shared.generated.resources.search
import tomato.shared.generated.resources.settings
import tomato.shared.generated.resources.settings_filled
import tomato.shared.generated.resources.view_day

enum class PtiloTab(
    val icon: DrawableResource,
    val selectedIcon: DrawableResource = icon
) {
    RECOMMEND(Res.drawable.recommend),
    DISCOVER(Res.drawable.grid_view),
    RANKING(Res.drawable.leaderboard, Res.drawable.leaderboard_filled),
    FOLLOWING(Res.drawable.view_day),
    ME(Res.drawable.person, Res.drawable.person_filled),
    SEARCH(Res.drawable.search),
    LIBRARY(Res.drawable.favorite),
    QUICK_REVIEW(Res.drawable.play),
    DOWNLOADS(Res.drawable.download),
    STATS(Res.drawable.monitoring, Res.drawable.monitoring_filled),
    SETTINGS(Res.drawable.settings, Res.drawable.settings_filled);

    fun label(s: PtiloStrings): String = when (this) {
        RECOMMEND -> s.tabRecommend
        DISCOVER -> s.tabDiscover
        RANKING -> s.tabRanking
        FOLLOWING -> s.tabFollowing
        ME -> s.tabMe
        SEARCH -> s.tabSearch
        LIBRARY -> s.tabLibrary
        QUICK_REVIEW -> s.tabQuickReview
        DOWNLOADS -> s.tabDownloads
        STATS -> s.tabStats
        SETTINGS -> s.tabSettings
    }
}

/**
 * Classic full-height left rail — the pre-floating-islands layout, kept switchable via
 * [SidebarStyle.CLASSIC_RAIL]. Built from the same shared pieces as the floating islands
 * so expand/collapse, selected state and the embedded workspace bubbles stay identical.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PtiloNavigationRailBar(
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
    val profile = settings.activeDockProfile
    val selectedContainer = if (profile.vibrant) colorScheme.primaryContainer else colorScheme.secondaryContainer
    val selectedContent = if (profile.vibrant) colorScheme.onPrimaryContainer else colorScheme.onSecondaryContainer

    val targetWidth = SidebarMetrics.width(expanded, isTablet)
    val animatedWidth by animateDpAsState(targetValue = targetWidth, animationSpec = motion.defaultSpatialSpec())

    Surface(
        color = if (profile.vibrant) colorScheme.surfaceContainerLow else colorScheme.surfaceContainer,
        tonalElevation = SidebarMetrics.Elevation,
        modifier = modifier.width(animatedWidth).fillMaxHeight(),
    ) {
        Column(
            modifier = Modifier.fillMaxHeight(),
            horizontalAlignment = if (expanded) Alignment.Start else Alignment.CenterHorizontally,
        ) {
            SidebarBrand(
                expanded = expanded,
                isTablet = isTablet,
                modifier = Modifier.fillMaxWidth().padding(top = 32.dp, bottom = 12.dp),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = if (expanded) Alignment.Start else Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (expanded) 2.dp else 0.dp),
            ) {
                visibleTabs.forEach { tab ->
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
            pulseHubSlot?.invoke(expanded, Modifier.padding(horizontal = 8.dp, vertical = 6.dp).heightIn(max = 148.dp))
            quickActionsSlot?.invoke(expanded)
            workspaceBubbleSlot?.invoke(expanded)
            Box(
                modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                SidebarToggleButton(
                    expanded = expanded,
                    onToggleExpand = onToggleExpand,
                    onOpenDockCustomize = onOpenDockCustomize,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloBottomDockBar(
    visibleTabs: List<PtiloTab>,
    activeTab: PtiloTab,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    onTabSelect: (PtiloTab) -> Unit,
    workspaceSlot: (@Composable () -> Unit)? = null,
    globalHubSlot: (@Composable () -> Unit)? = null,
    globalHubAnchor: GlobalHubAnchor = settings.navigation.globalHubAnchor
) {
    if (visibleTabs.isEmpty() && workspaceSlot == null && globalHubSlot == null) return
    val profile = settings.activeDockProfile
    val strings = LocalPtiloStrings.current
    val motion = motionScheme
    val isPhone = windowTier == PtiloWindowTier.PHONE
    val isTablet = windowTier == PtiloWindowTier.TABLET

    val dockContainer = if (profile.vibrant) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh
    val dockContent = if (profile.vibrant) colorScheme.onPrimaryContainer else colorScheme.onSurface
    val dockCheckedContainer = if (profile.vibrant) colorScheme.primary else colorScheme.secondaryContainer
    val dockCheckedContent = if (profile.vibrant) colorScheme.onPrimary else colorScheme.onSecondaryContainer

    val dockItemContent: @Composable (PtiloTab) -> Unit = { tab ->
        val selected = activeTab == tab
        val tabLabel = tab.label(strings)
        val showLabel = when (profile.labelMode) {
            DockLabelMode.ICON_ONLY -> false
            DockLabelMode.ALWAYS -> !isPhone || selected
            DockLabelMode.SELECTED_ONLY -> selected
        }
        TooltipBox(
            positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
            tooltip = { PlainTooltip { Text(tabLabel) } },
            state = rememberTooltipState()
        ) {
            ToggleButton(
                checked = selected,
                onCheckedChange = { onTabSelect(tab) },
                colors = ToggleButtonDefaults.colors(
                    containerColor = dockContainer,
                    contentColor = dockContent,
                    checkedContainerColor = dockCheckedContainer,
                    checkedContentColor = dockCheckedContent
                ),
                shapes = ToggleButtonShapes(
                    shape = shapes.medium,
                    pressedShape = shapes.small,
                    checkedShape = CircleShape
                ),
                contentPadding = PaddingValues(
                    horizontal = when (windowTier) {
                        PtiloWindowTier.PHONE -> 10.dp
                        PtiloWindowTier.TABLET -> 14.dp
                        PtiloWindowTier.DESKTOP -> 18.dp
                    },
                    vertical = 8.dp
                ),
                modifier = Modifier.height(if (isPhone) 46.dp else if (isTablet) 52.dp else 56.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = painterResource(if (selected) tab.selectedIcon else tab.icon),
                        contentDescription = tabLabel
                    )
                    AnimatedVisibility(
                        visible = showLabel,
                        enter = expandHorizontally(motion.defaultSpatialSpec()),
                        exit = shrinkHorizontally(motion.defaultSpatialSpec())
                    ) {
                        Text(
                            text = tabLabel,
                            fontSize = if (isPhone) 13.sp else 15.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip,
                            modifier = Modifier.padding(start = ButtonDefaults.IconSpacing)
                        )
                    }
                }
            }
        }
    }

    val renderTabsWithEmbeddedHub: @Composable RowScope.() -> Unit = {
        val centerIdx = visibleTabs.size / 2
        if (globalHubSlot != null && globalHubAnchor == GlobalHubAnchor.BOTTOM_DOCK_START) {
            globalHubSlot()
            Spacer(Modifier.width(4.dp))
        }
        visibleTabs.forEachIndexed { idx, tab ->
            if (globalHubSlot != null && globalHubAnchor == GlobalHubAnchor.BOTTOM_DOCK_CENTER && idx == centerIdx) {
                Spacer(Modifier.width(2.dp))
                globalHubSlot()
                Spacer(Modifier.width(2.dp))
            }
            dockItemContent(tab)
        }
        if (globalHubSlot != null && globalHubAnchor == GlobalHubAnchor.BOTTOM_DOCK_END) {
            Spacer(Modifier.width(4.dp))
            globalHubSlot()
        }
        workspaceSlot?.let {
            Spacer(Modifier.width(4.dp))
            it()
        }
    }

    if (profile.style == DockStyle.DOCKED_BOTTOM) {
        // 底部通栏圆角导航条（含 Android 导航栏安全区）
        Surface(
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            color = dockContainer,
            tonalElevation = 3.dp,
            modifier = Modifier.fillMaxWidth().zIndex(2f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = if (isPhone) 8.dp else 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
                content = renderTabsWithEmbeddedHub
            )
        }
    } else {
        // 原版 Tomato 底部悬浮胶囊 Dock + 可选 Rhythm 风格右侧独立大号 Expressive 悬浮按钮
        Box(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = ScreenOffset, bottom = if (isPhone) 10.dp else 18.dp).zIndex(2f)
            ) {
                HorizontalFloatingToolbar(
                    expanded = true,
                    colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(
                        toolbarContainerColor = dockContainer,
                        toolbarContentColor = dockContent
                    ),
                    content = renderTabsWithEmbeddedHub
                )
                if (globalHubSlot != null && globalHubAnchor == GlobalHubAnchor.FLOATING_BESIDE_DOCK) {
                    globalHubSlot()
                }
            }
        }
    }
}
