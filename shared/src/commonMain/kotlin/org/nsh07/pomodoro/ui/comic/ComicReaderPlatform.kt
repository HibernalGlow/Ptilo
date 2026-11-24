package org.nsh07.pomodoro.ui.comic

import androidx.compose.runtime.Composable
import org.ptilo.core.domain.reader.ComicReaderPreferences

/** 漫画阅读器跨平台窗口能力探测：Desktop 端不展示不支持的手机硬件开关（如屏幕亮度/自动横屏/音量键）。 */
internal data class ComicReaderPlatformCapabilities(
    val supportsBrightness: Boolean,
    val supportsKeepScreenOn: Boolean,
    val supportsImmersiveBars: Boolean,
    val supportsAutoRotate: Boolean,
    val supportsVolumeKeyFlip: Boolean
)

@Composable
internal expect fun rememberComicReaderPlatformCapabilities(): ComicReaderPlatformCapabilities

@Composable
internal expect fun ComicReaderWindowEffect(
    preferences: ComicReaderPreferences,
    chromeVisible: Boolean,
    imageWidth: Int,
    imageHeight: Int
)
