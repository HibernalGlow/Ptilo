package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.FloatingToolbarDefaults.ScreenOffset
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.domain.DockLabelMode
import org.ptilo.core.domain.DockStyle
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.menu
import tomato.shared.generated.resources.monitoring
import tomato.shared.generated.resources.query_stats
import tomato.shared.generated.resources.recommend
import tomato.shared.generated.resources.settings
import tomato.shared.generated.resources.settings_filled
import tomato.shared.generated.resources.view_day

enum class PtiloTab(
    val icon: DrawableResource,
    val selectedIcon: DrawableResource = icon
) {
    RECOMMEND(Res.drawable.recommend),
    DISCOVER(Res.drawable.grid_view),
    RANKING(Res.drawable.monitoring),
    FOLLOWING(Res.drawable.view_day),
    ME(Res.drawable.menu),
    SEARCH(Res.drawable.query_stats),
    LIBRARY(Res.drawable.favorite),
    DOWNLOADS(Res.drawable.download),
    STATS(Res.drawable.monitoring),
    SETTINGS(Res.drawable.settings, Res.drawable.settings_filled);

    fun label(s: PtiloStrings): String = when (this) {
        RECOMMEND -> s.tabRecommend
        DISCOVER -> s.tabDiscover
        RANKING -> s.tabRanking
        FOLLOWING -> s.tabFollowing
        ME -> s.tabMe
        SEARCH -> s.tabSearch
        LIBRARY -> s.tabLibrary
        DOWNLOADS -> s.tabDownloads
        STATS -> s.tabStats
        SETTINGS -> s.tabSettings
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)
@Composable
fun PtiloNavigationRailBar(
    visibleTabs: List<PtiloTab>,
    activeTab: PtiloTab,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    onTabSelect: (PtiloTab) -> Unit,
    onOpenDockCustomize: () -> Unit,
    onToggleExpand: (() -> Unit)? = null,
    workspaceBubbleSlot: (@Composable (Boolean) -> Unit)? = null
) {
    val profile = settings.activeDockProfile
    val strings = LocalPtiloStrings.current
    val motion = motionScheme
    val haptic = LocalHapticFeedback.current
    val isTablet = windowTier == PtiloWindowTier.TABLET

    var localExpanded by remember(profile.sidebarExpanded) { mutableStateOf(profile.sidebarExpanded) }
    val isExpanded = localExpanded

    val toggleExpand: () -> Unit = {
        localExpanded = !localExpanded
        onToggleExpand?.invoke()
    }

    val targetWidth = if (isExpanded) {
        if (isTablet) 200.dp else 220.dp
    } else {
        80.dp
    }
    val animatedWidth by animateDpAsState(
        targetValue = targetWidth,
        animationSpec = motion.defaultSpatialSpec()
    )

    Surface(
        color = if (profile.vibrant) colorScheme.surfaceContainerLow else colorScheme.surfaceContainer,
        tonalElevation = 2.dp,
        modifier = Modifier.width(animatedWidth).fillMaxHeight()
    ) {
        Column(
            modifier = Modifier.fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 顶部 Logo 与应用名称（展开时呈现标题，收起时居中图标）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 32.dp, bottom = 12.dp),
                contentAlignment = if (isExpanded) Alignment.CenterStart else Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = if (isExpanded) 18.dp else 0.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PtiloExpressiveLogo(size = if (isTablet) 32.dp else 36.dp)
                    AnimatedVisibility(
                        visible = isExpanded,
                        enter = expandHorizontally(motion.defaultSpatialSpec()) + fadeIn(),
                        exit = shrinkHorizontally(motion.defaultSpatialSpec()) + fadeOut()
                    ) {
                        Text(
                            text = "Ptilo",
                            style = typography.titleLargeEmphasized,
                            color = colorScheme.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // 导航项列表（展开时为带有横向文本的抽屉项，收起时为标准 Rail 项）
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                visibleTabs.forEach { tab ->
                    val selected = activeTab == tab
                    val tabLabel = tab.label(strings)
                    if (isExpanded) {
                        NavigationDrawerItem(
                            selected = selected,
                            onClick = { onTabSelect(tab) },
                            icon = {
                                Icon(
                                    painter = painterResource(if (selected) tab.selectedIcon else tab.icon),
                                    contentDescription = tabLabel
                                )
                            },
                            label = {
                                Text(
                                    text = tabLabel,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    style = typography.labelLarge
                                )
                            },
                            modifier = Modifier
                                .padding(horizontal = 12.dp, vertical = 2.dp)
                                .fillMaxWidth()
                                .height(48.dp),
                            colors = NavigationDrawerItemDefaults.colors(
                                selectedContainerColor = if (profile.vibrant) colorScheme.primaryContainer else colorScheme.secondaryContainer,
                                selectedIconColor = if (profile.vibrant) colorScheme.onPrimaryContainer else colorScheme.onSecondaryContainer,
                                selectedTextColor = if (profile.vibrant) colorScheme.onPrimaryContainer else colorScheme.onSecondaryContainer,
                                unselectedContainerColor = Color.Transparent,
                                unselectedIconColor = colorScheme.onSurfaceVariant,
                                unselectedTextColor = colorScheme.onSurfaceVariant
                            ),
                            shape = CircleShape
                        )
                    } else {
                        NavigationRailItem(
                            selected = selected,
                            onClick = { onTabSelect(tab) },
                            icon = {
                                Icon(
                                    painter = painterResource(if (selected) tab.selectedIcon else tab.icon),
                                    contentDescription = tabLabel
                                )
                            },
                            label = if (profile.labelMode == DockLabelMode.ICON_ONLY) null else ({ Text(tabLabel, maxLines = 1) }),
                            alwaysShowLabel = profile.labelMode == DockLabelMode.ALWAYS
                        )
                    }
                }
            }

            workspaceBubbleSlot?.invoke(isExpanded)

            // 底部操作区：单击展开/收起侧栏，长按进入自定义 Dock
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                if (isExpanded) {
                    TooltipBox(
                        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.End),
                        tooltip = { PlainTooltip { Text(strings.sidebarCollapseTip) } },
                        state = rememberTooltipState()
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Transparent,
                            contentColor = colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .padding(horizontal = 12.dp)
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(CircleShape)
                                .combinedClickable(
                                    onClick = toggleExpand,
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onOpenDockCustomize()
                                    }
                                )
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    painter = painterResource(Res.drawable.menu),
                                    contentDescription = strings.sidebarCollapseTip,
                                    modifier = Modifier.size(24.dp)
                                )
                                Text(
                                    text = strings.sidebarCollapse,
                                    style = typography.labelLarge,
                                    color = colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                } else {
                    TooltipBox(
                        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.End),
                        tooltip = { PlainTooltip { Text(strings.sidebarExpandTip) } },
                        state = rememberTooltipState()
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Transparent,
                            contentColor = colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .combinedClickable(
                                    onClick = toggleExpand,
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onOpenDockCustomize()
                                    }
                                )
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(
                                    painter = painterResource(Res.drawable.menu),
                                    contentDescription = strings.sidebarExpandTip,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }
                }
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
    workspaceSlot: (@Composable () -> Unit)? = null
) {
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
                shapes = ToggleButtonShapes(CircleShape, CircleShape, CircleShape),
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
                verticalAlignment = Alignment.CenterVertically
            ) {
                visibleTabs.forEach { dockItemContent(it) }
                workspaceSlot?.invoke()
            }
        }
    } else {
        // 原版 Tomato 底部悬浮胶囊 Dock（HorizontalFloatingToolbar + 导航栏安全区）
        Box(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            HorizontalFloatingToolbar(
                expanded = true,
                colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(
                    toolbarContainerColor = dockContainer,
                    toolbarContentColor = dockContent
                ),
                modifier = Modifier.padding(top = ScreenOffset, bottom = if (isPhone) 10.dp else 18.dp).zIndex(2f)
            ) {
                visibleTabs.forEach { dockItemContent(it) }
                workspaceSlot?.let {
                    Spacer(Modifier.width(4.dp))
                    it()
                }
            }
        }
    }
}
