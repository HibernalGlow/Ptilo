/*
 * Copyright (c) 2025-2026 Nishant Mishra / Ptilo Contributors
 *
 * Licensed under the GNU General Public License v3.0 or later.
 */

package org.nsh07.pomodoro

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import org.koin.android.ext.android.inject
import org.nsh07.pomodoro.ui.LocalIsPlus
import org.nsh07.pomodoro.ui.LocalPtiloStrings
import org.nsh07.pomodoro.ui.PtiloMainScreen
import org.nsh07.pomodoro.ui.PtiloOAuthCallbackBus
import org.nsh07.pomodoro.ui.PtiloTomatoTheme
import org.nsh07.pomodoro.ui.ptiloStringsFor
import org.nsh07.pomodoro.service.AndroidWorkManagerSyncScheduler
import org.ptilo.core.domain.SettingsRepository
import org.ptilo.infrastructure.sync.AndroidSyncHostBridge

/**
 * Android 薄入口（与 Desktop 共用同一套 `:shared` Compose Multiplatform UI、KMP Core、
 * Room 3 KMP 存储、Shaft 双通道网络与 Zipline 插件宿主）。
 */
class MainActivity : ComponentActivity() {

    private val settingsRepository: SettingsRepository by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AndroidSyncHostBridge.init(applicationContext, AndroidWorkManagerSyncScheduler(applicationContext))
        dispatchOAuthCallback(intent)

        setContent {
            val initialSettings = remember { settingsRepository.load() }
            var appTheme by remember { mutableStateOf(initialSettings.appTheme) }
            var seedColor by remember { mutableStateOf(Color(initialSettings.seedColorArgb)) }
            var blackTheme by remember { mutableStateOf(initialSettings.blackTheme) }
            var themePaletteStyle by remember { mutableStateOf(initialSettings.themePaletteStyle) }
            var themeContrastLevel by remember { mutableStateOf(initialSettings.themeContrastLevel) }
            var reducedMotion by remember { mutableStateOf(initialSettings.reducedMotion) }
            var appLanguage by remember { mutableStateOf(initialSettings.appLanguage) }

            val darkTheme = when (appTheme) {
                "dark" -> true
                "light" -> false
                else -> isSystemInDarkTheme()
            }

            val view = LocalView.current
            if (!view.isInEditMode) {
                SideEffect {
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = !darkTheme
                    controller.isAppearanceLightNavigationBars = !darkTheme
                    controller.show(WindowInsetsCompat.Type.statusBars())
                }
            }

            CompositionLocalProvider(
                org.nsh07.pomodoro.ui.LocalPtiloRustDebugController provides
                    if (BuildConfig.PTILO_RUST_STRICT_QA) org.nsh07.pomodoro.di.PtiloEngineDebugController else null,
                LocalIsPlus provides true,
                LocalPtiloStrings provides ptiloStringsFor(appLanguage),
                org.ptilo.infrastructure.mediaplayer.LocalPtiloVideoPlayerBackend provides org.ptilo.infrastructure.mediaplayer.MediampVideoPlayerBackend
            ) {
                PtiloTomatoTheme(
                    darkTheme = darkTheme,
                    seedColor = seedColor,
                    blackTheme = blackTheme,
                    paletteStyle = themePaletteStyle,
                    contrastLevel = themeContrastLevel,
                    reducedMotion = reducedMotion
                ) {
                    PtiloMainScreen(
                        appTheme = appTheme,
                        seedColor = seedColor,
                        blackTheme = blackTheme,
                        appLanguage = appLanguage,
                        onExitApp = { finish() },
                        onThemeChange = { next ->
                            appTheme = next
                            settingsRepository.save(settingsRepository.load().let { current ->
                                current.copy(
                                    appearance = current.appearance.copy(appTheme = next),
                                )
                            })
                        },
                        onSeedColorChange = { next ->
                            seedColor = next
                            val argb = next.toArgb().toLong() and 0xFFFFFFFFL
                            settingsRepository.save(settingsRepository.load().let { current ->
                                current.copy(
                                    appearance = current.appearance.copy(seedColorArgb = argb),
                                )
                            })
                        },
                        onBlackThemeChange = { next ->
                            blackTheme = next
                            settingsRepository.save(settingsRepository.load().let { current ->
                                current.copy(
                                    appearance = current.appearance.copy(blackTheme = next),
                                )
                            })
                        },
                        onLanguageChange = { next ->
                            appLanguage = next
                            settingsRepository.save(settingsRepository.load().let { current ->
                                current.copy(
                                    appearance = current.appearance.copy(appLanguage = next),
                                )
                            })
                        },
                        onSyncPersistedAppearance = { restored ->
                            appTheme = restored.appTheme
                            seedColor = Color(restored.seedColorArgb)
                            blackTheme = restored.blackTheme
                            themePaletteStyle = restored.themePaletteStyle
                            themeContrastLevel = restored.themeContrastLevel
                            reducedMotion = restored.reducedMotion
                            appLanguage = restored.appLanguage
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        dispatchOAuthCallback(intent)
    }

    private fun dispatchOAuthCallback(intent: Intent?) {
        val uri = intent?.dataString ?: return
        if (PtiloOAuthCallbackBus.isPixivCallback(uri)) {
            PtiloOAuthCallbackBus.emit(uri)
        }
    }
}
