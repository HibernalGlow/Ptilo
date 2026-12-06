package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.contracts.AccountSummaryDto
import org.ptilo.core.contracts.AuthStatusDto
import org.ptilo.core.contracts.DownloadTaskDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings

@Preview(name = "Me widgets · desktop dark", widthDp = 1120, heightDp = 920)
@Composable
private fun MeWidgetsDesktopDarkPreview() = MeWidgetsPreviewHost(
    dark = true,
    windowTier = PtiloWindowTier.DESKTOP
)

@Preview(name = "Me widgets · desktop light", widthDp = 1120, heightDp = 920)
@Composable
private fun MeWidgetsDesktopLightPreview() = MeWidgetsPreviewHost(
    dark = false,
    windowTier = PtiloWindowTier.DESKTOP
)

@Preview(name = "Me widgets · phone light", widthDp = 412, heightDp = 920)
@Composable
private fun MeWidgetsPhoneLightPreview() = MeWidgetsPreviewHost(
    dark = false,
    windowTier = PtiloWindowTier.PHONE
)

@Composable
internal fun MeWidgetsPreviewHost(
    dark: Boolean,
    windowTier: PtiloWindowTier
) {
    val settings = remember { PtiloSettings() }
    val authStatus = remember {
        AuthStatusDto(
            authenticated = true,
            activeAccount = AccountSummaryDto(
                userId = 29371886L,
                userName = "canwang",
                userAccount = "user_hzas2448",
                avatarUrl = "",
                isPremium = false,
                isActive = true
            )
        )
    }
    val sampleBookmarks = remember {
        listOf(
            IllustSummaryDto(
                id = 1001L,
                title = "星河夜曲",
                authorId = 42L,
                authorName = "Starlight",
                width = 1200,
                height = 1600,
                pageCount = 1,
                totalBookmarks = 1280,
                totalViews = 5400,
                isBookmarked = true,
                isAi = false,
                isR18 = false,
                tags = listOf("オリジナル"),
                previewUrl = ""
            ),
            IllustSummaryDto(
                id = 1002L,
                title = "雨后电车站",
                authorId = 43L,
                authorName = "Paperwind",
                width = 1600,
                height = 900,
                pageCount = 1,
                totalBookmarks = 860,
                totalViews = 3200,
                isBookmarked = true,
                isAi = false,
                isR18 = false,
                tags = listOf("風景"),
                previewUrl = ""
            )
        )
    }
    val sampleTasks = remember {
        listOf(
            DownloadTaskDto(
                taskId = "t1",
                workId = 1001L,
                title = "星河夜曲",
                authorName = "Starlight",
                workType = "illust",
                state = "COMPLETED",
                destFilePath = "/tmp/1001.png",
                downloadedBytes = 1024L,
                totalBytes = 1024L,
                createdAt = 1_700_000_000_000L
            ),
            DownloadTaskDto(
                taskId = "t2",
                workId = 1002L,
                title = "雨后电车站",
                authorName = "Paperwind",
                workType = "illust",
                state = "RUNNING",
                destFilePath = "/tmp/1002.jpg",
                downloadedBytes = 512L,
                totalBytes = 1024L,
                createdAt = 1_700_000_000_000L
            )
        )
    }

    CompositionLocalProvider(LocalInspectionMode provides true) {
        TomatoTheme(darkTheme = dark, dynamicColor = false) {
            ProvideExpressiveShapes(settings = settings) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    PtiloMePage(
                        authStatus = authStatus,
                        settings = settings,
                        windowTier = windowTier,
                        bookmarkItems = sampleBookmarks,
                        historyItems = sampleBookmarks,
                        tasks = sampleTasks,
                        bottomPadding = 24.dp,
                        onOpenAuth = {},
                        onOpenPersonalProfile = {},
                        onOpenFollowingUsers = {},
                        onNavigateSub = {},
                        onOpenCardCustomize = {},
                        onOpenDockCustomize = {}
                    )
                }
            }
        }
    }
}
