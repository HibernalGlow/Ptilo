package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.domain.NavigationSettings
import org.ptilo.core.domain.PtiloSettings

@Preview(name = "Mobile Top Bar · 400dp ample space (Logo + Title)", widthDp = 400, heightDp = 64, showBackground = true)
@Composable
private fun PtiloMainTopBarAmpleSpacePhonePreview() {
    val settings = PtiloSettings(
        navigation = NavigationSettings(
            topBarShowSearch = true,
            topBarShowQuickReview = true,
            topBarShowSync = false,
            topBarShowDownloads = false,
            topBarShowSettings = true,
            topBarShowAccount = true
        )
    )
    TomatoTheme(darkTheme = false) {
        ProvideExpressiveShapes(settings = settings) {
            Surface(modifier = Modifier.width(400.dp)) {
                PtiloMainTopBar(
                    activeTab = PtiloTab.RECOMMEND,
                    settings = settings,
                    windowTier = PtiloWindowTier.PHONE,
                    effectiveSidebar = false,
                    authStatus = null,
                    searchQuery = "",
                    applyStatusBarsPadding = false,
                    onSearchQueryChange = {},
                    onSubmitSearch = {},
                    onOpenSearchPage = {},
                    onAccountClick = {}
                )
            }
        }
    }
}

@Preview(name = "Mobile Top Bar · 360dp narrow phone (Title yields, Logo stays)", widthDp = 360, heightDp = 64, showBackground = true)
@Composable
private fun PtiloMainTopBarYieldTitleNarrowPhonePreview() {
    val settings = PtiloSettings(
        navigation = NavigationSettings(
            topBarShowSearch = true,
            topBarShowQuickReview = false,
            topBarShowSync = false,
            topBarShowDownloads = true,
            topBarShowSettings = true,
            topBarShowAccount = true
        )
    )
    TomatoTheme(darkTheme = false) {
        ProvideExpressiveShapes(settings = settings) {
            Surface(modifier = Modifier.width(360.dp)) {
                PtiloMainTopBar(
                    activeTab = PtiloTab.RECOMMEND,
                    settings = settings,
                    windowTier = PtiloWindowTier.PHONE,
                    effectiveSidebar = false,
                    authStatus = null,
                    searchQuery = "",
                    applyStatusBarsPadding = false,
                    onSearchQueryChange = {},
                    onSubmitSearch = {},
                    onOpenSearchPage = {},
                    onAccountClick = {}
                )
            }
        }
    }
}

@Preview(name = "Mobile Top Bar · 360dp crowded (Title & leftmost Logo yield)", widthDp = 360, heightDp = 64, showBackground = true)
@Composable
private fun PtiloMainTopBarYieldBothExtremeNarrowPhonePreview() {
    val settings = PtiloSettings(
        navigation = NavigationSettings(
            topBarShowSearch = true,
            topBarShowQuickReview = true,
            topBarShowSync = true,
            topBarShowDownloads = true,
            topBarShowSettings = true,
            topBarShowAccount = true
        )
    )
    TomatoTheme(darkTheme = false) {
        ProvideExpressiveShapes(settings = settings) {
            Surface(modifier = Modifier.width(360.dp)) {
                PtiloMainTopBar(
                    activeTab = PtiloTab.RECOMMEND,
                    settings = settings,
                    windowTier = PtiloWindowTier.PHONE,
                    effectiveSidebar = false,
                    authStatus = null,
                    searchQuery = "",
                    applyStatusBarsPadding = false,
                    onSearchQueryChange = {},
                    onSubmitSearch = {},
                    onOpenSearchPage = {},
                    onAccountClick = {}
                )
            }
        }
    }
}

@Preview(name = "Mobile Top Bar · 360dp subpage (Back button + Subpage title)", widthDp = 360, heightDp = 64, showBackground = true)
@Composable
private fun PtiloMainTopBarSubPagePreview() {
    val settings = PtiloSettings()
    TomatoTheme(darkTheme = false) {
        ProvideExpressiveShapes(settings = settings) {
            Surface(modifier = Modifier.width(360.dp)) {
                PtiloMainTopBar(
                    activeTab = PtiloTab.SETTINGS,
                    settings = settings,
                    windowTier = PtiloWindowTier.PHONE,
                    effectiveSidebar = false,
                    authStatus = null,
                    searchQuery = "",
                    showBackButton = true,
                    subPageTitle = "设置与偏好",
                    applyStatusBarsPadding = false,
                    onSearchQueryChange = {},
                    onSubmitSearch = {},
                    onOpenSearchPage = {},
                    onAccountClick = {}
                )
            }
        }
    }
}

@Preview(name = "Desktop Sidebar Root · Collapsed Top Bar (Light)", widthDp = 1000, heightDp = 24, showBackground = true)
@Composable
private fun PtiloMainTopBarDesktopSidebarCollapsedLightPreview() =
    DesktopSidebarCollapsedTopBarPreview(darkTheme = false)

@Preview(name = "Desktop Sidebar Root · Collapsed Top Bar (Dark)", widthDp = 1000, heightDp = 24, showBackground = true)
@Composable
private fun PtiloMainTopBarDesktopSidebarCollapsedDarkPreview() =
    DesktopSidebarCollapsedTopBarPreview(darkTheme = true)

@Composable
private fun DesktopSidebarCollapsedTopBarPreview(darkTheme: Boolean) {
    val settings = PtiloSettings(
        navigation = NavigationSettings(
            dockHiddenTabs = listOf("LIBRARY", "QUICK_REVIEW", "NOVELS", "DOWNLOADS", "SETTINGS")
        )
    )
    TomatoTheme(darkTheme = darkTheme) {
        ProvideExpressiveShapes(settings = settings) {
            Surface(modifier = Modifier.width(1000.dp)) {
                PtiloMainTopBar(
                    activeTab = PtiloTab.RECOMMEND,
                    settings = settings,
                    windowTier = PtiloWindowTier.DESKTOP,
                    effectiveSidebar = true,
                    authStatus = null,
                    searchQuery = "",
                    applyStatusBarsPadding = false,
                    onSearchQueryChange = {},
                    onSubmitSearch = {},
                    onOpenSearchPage = {},
                    onAccountClick = {}
                )
            }
        }
    }
}
