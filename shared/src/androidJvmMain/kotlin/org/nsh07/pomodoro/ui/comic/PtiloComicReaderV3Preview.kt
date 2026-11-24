package org.nsh07.pomodoro.ui.comic

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.reader.ComicReaderBookmark
import org.ptilo.core.domain.reader.ComicReaderPreferences

@Preview(widthDp = 360, heightDp = 760)
@Composable
internal fun ComicReaderV3SettingsSheetPhoneDarkPreview() {
    TomatoTheme(darkTheme = true) {
        ComicReaderV3SettingsSheet(
            preferences = ComicReaderPreferences(
                readingMode = "Paged",
                pageDirection = "RTL",
                fitMode = "FitWidth",
                flipAnim = "FlipBook",
                warmFilterStrength = 0.25f,
                useSystemBrightness = false,
                customBrightness = 0.65f
            ),
            capabilities = ComicReaderPlatformCapabilities(
                supportsBrightness = true,
                supportsKeepScreenOn = true,
                supportsImmersiveBars = true,
                supportsAutoRotate = true,
                supportsVolumeKeyFlip = true
            ),
            onUpdate = {},
            onDismiss = {}
        )
    }
}

@Preview(widthDp = 640, heightDp = 720)
@Composable
internal fun ComicReaderV3BookmarksSheetLightPreview() {
    TomatoTheme(darkTheme = false) {
        ComicReaderV3BookmarksSheet(
            bookmarks = listOf(
                ComicReaderBookmark(
                    id = "1",
                    illustId = 1001L,
                    pageIndex = 2,
                    totalPages = 16,
                    note = "开篇分镜很棒"
                ),
                ComicReaderBookmark(
                    id = "2",
                    illustId = 1001L,
                    pageIndex = 9,
                    totalPages = 16,
                    note = "跨页高潮"
                )
            ),
            currentPage = 2,
            totalPages = 16,
            settings = PtiloSettings(),
            onAddBookmark = {},
            onJumpBookmark = {},
            onDeleteBookmark = {},
            onDismiss = {}
        )
    }
}
