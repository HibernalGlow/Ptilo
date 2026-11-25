package org.nsh07.pomodoro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.domain.FeedProgressCheckpoint
import org.ptilo.core.domain.currentTimeMillis

private val previewNow: Long = currentTimeMillis()

private val localCheckpoint = FeedProgressCheckpoint(
    streamKey = "ranking:day:all",
    anchorWorkId = 10042L,
    neighborWorkIds = listOf(10040L, 10041L, 10043L, 10044L),
    approxIndex = 41, // 渲染为第 42 项
    scrollOffsetRatio = 0.2f,
    updatedAt = previewNow - 12 * 60 * 1000L, // 12 分钟前
    deviceId = "android-client",
    deviceLabel = "Android"
)

private val macRelayCheckpoint = FeedProgressCheckpoint(
    streamKey = "ranking:day:all",
    anchorWorkId = 20088L,
    neighborWorkIds = listOf(20086L, 20087L, 20089L, 20090L),
    approxIndex = 87, // 渲染为第 88 项
    scrollOffsetRatio = 0.1f,
    updatedAt = previewNow - 35 * 60 * 1000L,
    deviceId = "macos-client",
    deviceLabel = "Mac"
)

@Preview(name = "本地断点 · 标准宽 400dp · 浅色", widthDp = 400, heightDp = 160)
@Composable
private fun ResumeBannerLocalRegularLightPreview() {
    TomatoTheme(darkTheme = false, dynamicColor = false) {
        PreviewContainer {
            PtiloResumeProgressBannerContent(
                targetCheckpoint = localCheckpoint,
                currentDeviceId = "android-client",
                isLocating = false,
                locatingPage = 1,
                showUndoTop = false,
                onResume = {},
                onEnableAutoResume = {},
                onCancelLocating = {},
                onUndoToTop = {},
                onDismiss = {}
            )
        }
    }
}

@Preview(name = "本地断点 · 标准宽 400dp · 深色", widthDp = 400, heightDp = 160)
@Composable
private fun ResumeBannerLocalRegularDarkPreview() {
    TomatoTheme(darkTheme = true, dynamicColor = false) {
        PreviewContainer {
            PtiloResumeProgressBannerContent(
                targetCheckpoint = localCheckpoint,
                currentDeviceId = "android-client",
                isLocating = false,
                locatingPage = 1,
                showUndoTop = false,
                onResume = {},
                onEnableAutoResume = {},
                onCancelLocating = {},
                onUndoToTop = {},
                onDismiss = {}
            )
        }
    }
}

@Preview(name = "本地断点 · 窄屏 360dp · 浅色", widthDp = 360, heightDp = 160)
@Composable
private fun ResumeBannerLocalNarrowLightPreview() {
    TomatoTheme(darkTheme = false, dynamicColor = false) {
        PreviewContainer {
            PtiloResumeProgressBannerContent(
                targetCheckpoint = localCheckpoint,
                currentDeviceId = "android-client",
                isLocating = false,
                locatingPage = 1,
                showUndoTop = false,
                onResume = {},
                onEnableAutoResume = {},
                onCancelLocating = {},
                onUndoToTop = {},
                onDismiss = {}
            )
        }
    }
}

@Preview(name = "本地断点 · 窄屏 360dp · 深色", widthDp = 360, heightDp = 160)
@Composable
private fun ResumeBannerLocalNarrowDarkPreview() {
    TomatoTheme(darkTheme = true, dynamicColor = false) {
        PreviewContainer {
            PtiloResumeProgressBannerContent(
                targetCheckpoint = localCheckpoint,
                currentDeviceId = "android-client",
                isLocating = false,
                locatingPage = 1,
                showUndoTop = false,
                onResume = {},
                onEnableAutoResume = {},
                onCancelLocating = {},
                onUndoToTop = {},
                onDismiss = {}
            )
        }
    }
}

@Preview(name = "跨端接力 · 窄屏 360dp · 浅色", widthDp = 360, heightDp = 160)
@Composable
private fun ResumeBannerRelayNarrowLightPreview() {
    TomatoTheme(darkTheme = false, dynamicColor = false) {
        PreviewContainer {
            PtiloResumeProgressBannerContent(
                targetCheckpoint = macRelayCheckpoint,
                currentDeviceId = "android-client",
                isLocating = false,
                locatingPage = 1,
                showUndoTop = false,
                onResume = {},
                onEnableAutoResume = {},
                onCancelLocating = {},
                onUndoToTop = {},
                onDismiss = {}
            )
        }
    }
}

@Preview(name = "跨端接力 · 标准宽 400dp · 深色", widthDp = 400, heightDp = 160)
@Composable
private fun ResumeBannerRelayRegularDarkPreview() {
    TomatoTheme(darkTheme = true, dynamicColor = false) {
        PreviewContainer {
            PtiloResumeProgressBannerContent(
                targetCheckpoint = macRelayCheckpoint,
                currentDeviceId = "android-client",
                isLocating = false,
                locatingPage = 1,
                showUndoTop = false,
                onResume = {},
                onEnableAutoResume = {},
                onCancelLocating = {},
                onUndoToTop = {},
                onDismiss = {}
            )
        }
    }
}

@Preview(name = "翻页定位中 · 窄屏 360dp", widthDp = 360, heightDp = 160)
@Composable
private fun ResumeBannerLocatingNarrowPreview() {
    TomatoTheme(darkTheme = false, dynamicColor = false) {
        PreviewContainer {
            PtiloResumeProgressBannerContent(
                targetCheckpoint = localCheckpoint,
                currentDeviceId = "android-client",
                isLocating = true,
                locatingPage = 3,
                showUndoTop = false,
                onResume = {},
                onCancelLocating = {},
                onUndoToTop = {},
                onDismiss = {}
            )
        }
    }
}

@Preview(name = "恢复撤销回到顶部 · 窄屏 360dp", widthDp = 360, heightDp = 160)
@Composable
private fun ResumeBannerUndoNarrowPreview() {
    TomatoTheme(darkTheme = true, dynamicColor = false) {
        PreviewContainer {
            PtiloResumeProgressBannerContent(
                targetCheckpoint = localCheckpoint,
                currentDeviceId = "android-client",
                isLocating = false,
                locatingPage = 1,
                showUndoTop = true,
                onResume = {},
                onCancelLocating = {},
                onUndoToTop = {},
                onDismiss = {}
            )
        }
    }
}

@Composable
private fun PreviewContainer(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        content()
    }
}
