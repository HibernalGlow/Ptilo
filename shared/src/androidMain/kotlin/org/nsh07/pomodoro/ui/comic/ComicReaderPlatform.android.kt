package org.nsh07.pomodoro.ui.comic

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import org.ptilo.core.domain.reader.ComicReaderPreferences

private tailrec fun Context.comicActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.comicActivity()
    else -> null
}

@Composable
internal actual fun rememberComicReaderPlatformCapabilities(): ComicReaderPlatformCapabilities = remember {
    ComicReaderPlatformCapabilities(
        supportsBrightness = true,
        supportsKeepScreenOn = true,
        supportsImmersiveBars = true,
        supportsAutoRotate = true,
        supportsVolumeKeyFlip = true
    )
}

@Composable
internal actual fun ComicReaderWindowEffect(
    preferences: ComicReaderPreferences,
    chromeVisible: Boolean,
    imageWidth: Int,
    imageHeight: Int
) {
    val activity = LocalContext.current.comicActivity()
    DisposableEffect(
        activity,
        preferences.keepScreenOn,
        preferences.useSystemBrightness,
        preferences.customBrightness,
        preferences.immersive,
        preferences.autoRotateImage,
        chromeVisible,
        imageWidth,
        imageHeight
    ) {
        val window = activity?.window
        val oldBrightness = window?.attributes?.screenBrightness
        val oldKeep = window?.attributes?.flags?.and(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0
        val oldOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        val oldBehavior = controller?.systemBarsBehavior

        if (window != null) {
            if (preferences.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

            window.attributes = window.attributes.apply {
                screenBrightness = if (preferences.useSystemBrightness) -1f else preferences.customBrightness.coerceIn(0.01f, 1f)
            }

            controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            // 始终保护系统状态栏可见性，沉浸模式仅隐藏底部导航栏
            controller?.show(WindowInsetsCompat.Type.statusBars())
            if (preferences.immersive && !chromeVisible) controller?.hide(WindowInsetsCompat.Type.navigationBars())
            else controller?.show(WindowInsetsCompat.Type.navigationBars())
        }

        if (activity != null && preferences.autoRotateImage && imageWidth > 0 && imageHeight > 0) {
            activity.requestedOrientation = if (imageWidth > imageHeight * 1.1f) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            }
        }

        onDispose {
            if (window != null) {
                if (oldKeep) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                window.attributes = window.attributes.apply { screenBrightness = oldBrightness ?: -1f }
                oldBehavior?.let { controller?.systemBarsBehavior = it }
                controller?.show(WindowInsetsCompat.Type.statusBars())
                controller?.show(WindowInsetsCompat.Type.navigationBars())
            }
            if (activity != null && preferences.autoRotateImage) {
                activity.requestedOrientation = oldOrientation
            }
        }
    }
}
