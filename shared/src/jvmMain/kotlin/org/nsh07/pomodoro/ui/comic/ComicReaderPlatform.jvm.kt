package org.nsh07.pomodoro.ui.comic

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import org.ptilo.core.domain.reader.ComicReaderPreferences

@Composable
internal actual fun rememberComicReaderPlatformCapabilities(): ComicReaderPlatformCapabilities = remember {
    ComicReaderPlatformCapabilities(
        supportsBrightness = false,
        supportsKeepScreenOn = false,
        supportsImmersiveBars = false,
        supportsAutoRotate = false,
        supportsVolumeKeyFlip = false
    )
}

@Composable
internal actual fun ComicReaderWindowEffect(
    preferences: ComicReaderPreferences,
    chromeVisible: Boolean,
    imageWidth: Int,
    imageHeight: Int
) {
    // 桌面端由键盘/鼠标控制，不需要修改系统屏幕亮度或方向
}
