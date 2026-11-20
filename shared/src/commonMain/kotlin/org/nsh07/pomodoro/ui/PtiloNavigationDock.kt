package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.FloatingToolbarDefaults.ScreenOffset
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.runtime.Composable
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
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.menu
import tomato.shared.generated.resources.mobile_text
import tomato.shared.generated.resources.monitoring
import tomato.shared.generated.resources.query_stats
import tomato.shared.generated.resources.settings
import tomato.shared.generated.resources.settings_filled
import tomato.shared.generated.resources.view_day

enum class PtiloTab(
    val icon: DrawableResource,
    val selectedIcon: DrawableResource = icon
) {
    DISCOVER(Res.drawable.grid_view),
    RANKING(Res.drawable.monitoring),
    FOLLOWING(Res.drawable.view_day),
    ME(Res.drawable.menu),
    SEARCH(Res.drawable.query_stats),
    LIBRARY(Res.drawable.favorite),
    NOVELS(Res.drawable.mobile_text),
    DOWNLOADS(Res.drawable.arrow_down),
    SETTINGS(Res.drawable.settings, Res.drawable.settings_filled);

    fun label(s: PtiloStrings): String = when (this) {
        DISCOVER -> s.tabDiscover
        RANKING -> s.tabRanking
        FOLLOWING -> s.tabFollowing
        ME -> s.tabMe
        SEARCH -> s.tabSearch
        LIBRARY -> s.tabLibrary
        NOVELS -> s.tabNovels
        DOWNLOADS -> s.tabDownloads
        SETTINGS -> s.tabSettings
    }
}

@Composable
fun PtiloNavigationRailBar(
    visibleTabs: List<PtiloTab>,
    activeTab: PtiloTab,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    onTabSelect: (PtiloTab) -> Unit,
    onOpenDockCustomize: () -> Unit
) {
    val strings = LocalPtiloStrings.current
    val isTablet = windowTier == PtiloWindowTier.TABLET

    NavigationRail(
        containerColor = if (settings.dockVibrant) colorScheme.surfaceContainerLow else colorScheme.surfaceContainer,
        header = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 34.dp, bottom = 12.dp)
            ) {
                PtiloExpressiveLogo(size = if (isTablet) 34.dp else 40.dp)
            }
        },
        modifier = Modifier.fillMaxHeight()
    ) {
        visibleTabs.forEach { tab ->
            val selected = activeTab == tab
            val tabLabel = tab.label(strings)
            NavigationRailItem(
                selected = selected,
                onClick = { onTabSelect(tab) },
                icon = {
                    Icon(
                        painter = painterResource(if (selected) tab.selectedIcon else tab.icon),
                        contentDescription = tabLabel
                    )
                },
                label = if (settings.dockLabelMode == DockLabelMode.ICON_ONLY) null else ({ Text(tabLabel, maxLines = 1) }),
                alwaysShowLabel = settings.dockLabelMode == DockLabelMode.ALWAYS
            )
        }
        Spacer(Modifier.weight(1f))
        IconButton(
            onClick = onOpenDockCustomize,
            modifier = Modifier.padding(bottom = 14.dp)
        ) {
            Icon(painterResource(Res.drawable.menu), contentDescription = "自定义 Dock")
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
    onTabSelect: (PtiloTab) -> Unit
) {
    val strings = LocalPtiloStrings.current
    val motion = motionScheme
    val isPhone = windowTier == PtiloWindowTier.PHONE
    val isTablet = windowTier == PtiloWindowTier.TABLET

    val dockContainer = if (settings.dockVibrant) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh
    val dockContent = if (settings.dockVibrant) colorScheme.onPrimaryContainer else colorScheme.onSurface
    val dockCheckedContainer = if (settings.dockVibrant) colorScheme.primary else colorScheme.secondaryContainer
    val dockCheckedContent = if (settings.dockVibrant) colorScheme.onPrimary else colorScheme.onSecondaryContainer

    val dockItemContent: @Composable (PtiloTab) -> Unit = { tab ->
        val selected = activeTab == tab
        val tabLabel = tab.label(strings)
        val showLabel = when (settings.dockLabelMode) {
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

    if (settings.dockStyle == DockStyle.DOCKED_BOTTOM) {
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
            }
        }
    }
}
