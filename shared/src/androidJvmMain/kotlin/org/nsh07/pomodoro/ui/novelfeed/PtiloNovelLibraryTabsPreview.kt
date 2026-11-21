package org.nsh07.pomodoro.ui.novelfeed

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme

@Preview(name = "Novel history tabs · compact", widthDp = 360, heightDp = 100, fontScale = 1.3f)
@Composable
private fun NovelLibraryTabsLightPreview() {
    NovelLibraryTabsPreview(dark = false)
}

@Preview(name = "Novel history tabs · expanded dark", widthDp = 840, heightDp = 100)
@Composable
private fun NovelLibraryTabsDarkPreview() {
    NovelLibraryTabsPreview(dark = true)
}

@Composable
private fun NovelLibraryTabsPreview(dark: Boolean) {
    TomatoTheme(darkTheme = dark, dynamicColor = false) {
        Surface {
            Box(Modifier.padding(horizontal = 16.dp)) {
                NovelLibraryTabs(NovelLibraryTab.RECOMMENDATION_HISTORY, {}, contentSwitch = {
                    PtiloContentSwitch(PtiloContentType.NOVELS) {}
                })
            }
        }
    }
}
