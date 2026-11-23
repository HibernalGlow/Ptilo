package org.nsh07.pomodoro.ui.workspace

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.LocalPtiloUpdateFeedLayout
import org.nsh07.pomodoro.ui.LocalPtiloUpdateSettings
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.domain.PtiloSettings

@Preview
@Composable
private fun PreviewArtistWorkspaceToolbarNarrow() {
    PreviewArtistWorkspaceToolbar(320.dp, dark = true)
}

@Preview
@Composable
private fun PreviewArtistWorkspaceToolbarWide() {
    PreviewArtistWorkspaceToolbar(680.dp, dark = false)
}

@Composable
private fun PreviewArtistWorkspaceToolbar(width: Dp, dark: Boolean) {
    var settings by remember(dark) { mutableStateOf(PtiloSettings()) }
    CompositionLocalProvider(
        LocalPtiloUpdateFeedLayout provides { destination, mode -> settings = destination.update(settings, mode) },
        LocalPtiloUpdateSettings provides { settings = it }
    ) {
        TomatoTheme(darkTheme = dark, dynamicColor = false) {
            Surface(Modifier.width(width)) {
                ArtistWorkspaceToolbar(
                    artistName = "很长的画师昵称 · Night Harbor",
                    artistId = 1001L,
                    avatarUrl = "",
                    settings = settings,
                    tabs = listOf(0, 2, 1),
                    selectedTab = 0,
                    workCount = 30,
                    bookmarkCount = 4,
                    followed = dark,
                    followEnabled = true,
                    onSelectTab = {},
                    onChangeFollow = {},
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
