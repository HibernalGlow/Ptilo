package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.domain.DockPlatform
import org.ptilo.core.domain.DockStyle
import org.ptilo.core.domain.NavigationSettings
import org.ptilo.core.domain.PtiloSettings

@Preview(name = "Floating islands — light", widthDp = 900, heightDp = 640, showBackground = true)
@Composable
private fun FloatingIslandsLightPreview() = FloatingIslandsPreview(dark = false, allTabs = false)

@Preview(name = "Floating islands — dark", widthDp = 900, heightDp = 640, showBackground = true)
@Composable
private fun FloatingIslandsDarkPreview() = FloatingIslandsPreview(dark = true, allTabs = false)

@Preview(name = "Floating islands — many tabs, short window", widthDp = 720, heightDp = 420, showBackground = true)
@Composable
private fun FloatingIslandsScrollPreview() = FloatingIslandsPreview(dark = false, allTabs = true)

@Composable
private fun FloatingIslandsPreview(dark: Boolean, allTabs: Boolean) {
    TomatoTheme(dynamicColor = false, darkTheme = dark) {
        Surface(color = colorScheme.surface) {
            Box(Modifier.fillMaxSize()) {
                // Faux waterfall cards: deliberately flow under the islands so the
                // preview shows both the transparent gap and that the cards' text
                // stays clear of the islands via the production content inset.
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = FloatingIslandsMetrics.ContentInset, top = 8.dp, end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    repeat(6) { index ->
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth().height(if (index % 2 == 0) 120.dp else 96.dp),
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.fillMaxWidth().height(if (index % 2 == 0) 68.dp else 46.dp),
                                ) {}
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("画师 $index", color = colorScheme.onSurface, style = typography.labelLarge)
                                    Text("收藏 ${(index + 1) * 37}", color = colorScheme.onSurfaceVariant, style = typography.labelMedium)
                                }
                            }
                        }
                    }
                }
                PtiloFloatingNavigationIslands(
                    visibleTabs = if (allTabs) PtiloTab.entries.toList() else listOf(
                        PtiloTab.RECOMMEND, PtiloTab.DISCOVER, PtiloTab.ME,
                        PtiloTab.QUICK_REVIEW, PtiloTab.SETTINGS,
                    ),
                    activeTab = PtiloTab.DISCOVER,
                    settings = PtiloSettings(
                        navigation = NavigationSettings(
                            desktopDockProfile = DockPlatform.DESKTOP.defaultProfile().copy(style = DockStyle.SIDE_RAIL, vibrant = true),
                        ),
                    ),
                    windowTier = if (allTabs) PtiloWindowTier.TABLET else PtiloWindowTier.DESKTOP,
                    workspaceBubbleCount = 4,
                    workspaceBubblesExpanded = false,
                    onTabSelect = {},
                    onToggleWorkspaceBubbles = {},
                    onOpenDockCustomize = {},
                    modifier = Modifier.zIndex(8f),
                )
            }
        }
    }
}
