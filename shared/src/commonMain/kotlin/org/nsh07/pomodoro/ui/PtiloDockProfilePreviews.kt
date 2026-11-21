package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.domain.DockPlatform
import org.ptilo.core.domain.DockStyle
import org.ptilo.core.domain.NavigationSettings
import org.ptilo.core.domain.PtiloSettings

@Preview(name = "Dock profile — mobile light", widthDp = 360, heightDp = 680)
@Composable
private fun MobileDockProfilePreview() = DockProfilePreview(DockPlatform.MOBILE, PtiloWindowTier.PHONE, dark = false)

@Preview(name = "Dock profile — desktop dark", widthDp = 560, heightDp = 760)
@Composable
private fun DesktopDockProfilePreview() = DockProfilePreview(DockPlatform.DESKTOP, PtiloWindowTier.DESKTOP, dark = true)

@Composable
private fun DockProfilePreview(platform: DockPlatform, tier: PtiloWindowTier, dark: Boolean) {
    val settings = PtiloSettings(
        navigation = NavigationSettings(
            mobileDockProfile = DockPlatform.MOBILE.defaultProfile(),
            desktopDockProfile = DockPlatform.DESKTOP.defaultProfile().copy(
                style = DockStyle.SIDE_RAIL,
                sidebarExpanded = true,
                startupTab = PtiloTab.FOLLOWING.name
            ),
        ),
    )
    TomatoTheme(dynamicColor = false, darkTheme = dark) {
        Surface {
            Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(if (tier == PtiloWindowTier.PHONE) 32.dp else 20.dp)) {
                PtiloDockProfileEditor(settings, platform, platform, tier, onSelectPlatform = {}, onUpdateProfile = {})
            }
        }
    }
}
