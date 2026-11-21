package org.nsh07.pomodoro.ui

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.contracts.DownloadTaskDto
import org.ptilo.core.contracts.FileOutputInfo
import org.ptilo.core.domain.PtiloSettings

private val sampleDownloadTasks = listOf(
    DownloadTaskDto(
        taskId = "t-running",
        workId = 152180001L,
        title = "白面鸮 · 抚云间",
        workType = "illust",
        state = "RUNNING",
        downloadedBytes = 1_450_000L,
        totalBytes = 2_900_000L,
        authorName = "Ptilopsis",
        createdAt = 1_760_000_000_000L
    ),
    DownloadTaskDto(
        taskId = "t-completed-illust",
        workId = 152171590L,
        title = "431 Aris(アリス)",
        workType = "illust",
        state = "COMPLETED",
        downloadedBytes = 26_295_296L,
        totalBytes = 26_295_296L,
        files = listOf(FileOutputInfo("/tmp/431_Aris.png", "png", 26_295_296L)),
        authorName = "SampleArtist",
        createdAt = 1_759_999_000_000L
    ),
    DownloadTaskDto(
        taskId = "t-cancelled",
        workId = 152168323L,
        title = "均妈妈篇",
        workType = "illust",
        state = "CANCELLED",
        downloadedBytes = 748_544L,
        totalBytes = 6_394_880L,
        authorName = "SampleAuthor",
        createdAt = 1_759_998_000_000L
    ),
    DownloadTaskDto(
        taskId = "t-completed-novel",
        workId = 24801122L,
        title = "星海与黎明的通信记录",
        workType = "novel",
        state = "COMPLETED",
        downloadedBytes = 184_320L,
        totalBytes = 184_320L,
        files = listOf(FileOutputInfo("/tmp/novel_24801122.txt", "txt", 184_320L)),
        authorName = "NovelWriter",
        createdAt = 1_759_997_000_000L
    )
)

@Preview(name = "Downloads · desktop dark", widthDp = 1100, heightDp = 760)
@Composable
private fun DownloadsDesktopDarkPreview() {
    TomatoTheme(darkTheme = true, dynamicColor = false) {
        Surface {
            DownloadsPage(
                tasks = sampleDownloadTasks,
                settings = PtiloSettings(),
                bottomPadding = 24.dp,
                onRefresh = {},
                onCancel = {},
                onOpenFolder = {},
                windowTier = PtiloWindowTier.DESKTOP
            )
        }
    }
}

@Preview(name = "Downloads · phone light", widthDp = 412, heightDp = 892)
@Composable
private fun DownloadsPhoneLightPreview() {
    TomatoTheme(darkTheme = false, dynamicColor = false) {
        Surface {
            DownloadsPage(
                tasks = sampleDownloadTasks,
                settings = PtiloSettings(),
                bottomPadding = 24.dp,
                onRefresh = {},
                onCancel = {},
                onOpenFolder = {},
                windowTier = PtiloWindowTier.PHONE
            )
        }
    }
}
