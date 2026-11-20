/*
 * Copyright (c) 2026 Nishant Mishra / Ptilo Contributors
 *
 * Licensed under the GNU General Public License v3.0 or later.
 */

package org.nsh07.pomodoro

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import io.github.vinceglb.filekit.FileKit
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.nsh07.pomodoro.di.ptiloCoreModule
import org.nsh07.pomodoro.ui.LocalIsPlus
import org.nsh07.pomodoro.ui.LocalPtiloStrings
import org.nsh07.pomodoro.ui.PtiloMainScreen
import org.nsh07.pomodoro.ui.PtiloOAuthCallbackBus
import org.nsh07.pomodoro.ui.PtiloTomatoTheme
import org.nsh07.pomodoro.ui.ptiloStringsFor
import org.nsh07.pomodoro.ui.installDesktopUriHandler
import org.nsh07.pomodoro.ui.rememberPtiloWindowIconPainter
import org.nsh07.pomodoro.utils.OS
import org.nsh07.pomodoro.utils.currentOS
import org.ptilo.core.domain.SettingsRepository

fun main() = application {
    FileKit.init(appId = "org.ptilo.desktop")
    PtiloOAuthCallbackBus.installDesktopUriHandler()

    if (GlobalContext.getOrNull() == null) {
        startKoin {
            modules(ptiloCoreModule)
        }
    }

    val settingsRepository = GlobalContext.get().get<SettingsRepository>()
    val initialSettings = remember { settingsRepository.load() }

    val windowState = rememberWindowState(width = 1280.dp, height = 840.dp)
    var appTheme by remember { mutableStateOf(initialSettings.appTheme) }
    var seedColor by remember { mutableStateOf(Color(initialSettings.seedColorArgb)) }
    var blackTheme by remember { mutableStateOf(initialSettings.blackTheme) }
    var themePaletteStyle by remember { mutableStateOf(initialSettings.themePaletteStyle) }
    var themeContrastLevel by remember { mutableStateOf(initialSettings.themeContrastLevel) }
    var appLanguage by remember { mutableStateOf(initialSettings.appLanguage) }
    val windowIcon = rememberPtiloWindowIconPainter()

    Window(
        onCloseRequest = ::exitApplication,
        state = windowState,
        title = "Ptilo — Pixiv Client",
        icon = windowIcon
    ) {
        if (currentOS == OS.MACOS) {
            window.rootPane.apply {
                putClientProperty("apple.awt.fullWindowContent", true)
                putClientProperty("apple.awt.transparentTitleBar", true)
                putClientProperty("apple.awt.windowTitleVisible", false)
            }
        }

        val darkTheme = when (appTheme) {
            "dark" -> true
            "light" -> false
            else -> isSystemInDarkTheme()
        }

        CompositionLocalProvider(
            LocalIsPlus provides true,
            LocalPtiloStrings provides ptiloStringsFor(appLanguage),
            org.nsh07.pomodoro.ui.LocalPtiloOAuthLauncher provides org.nsh07.pomodoro.ui.PtiloOAuthLoginLauncher { loginUrl, onCallback, onError ->
                org.nsh07.pomodoro.ui.PtiloEmbeddedLoginBrowser.open(loginUrl, onCallback, onError)
            }
        ) {
            PtiloTomatoTheme(
                darkTheme = darkTheme,
                seedColor = seedColor,
                blackTheme = blackTheme,
                paletteStyle = themePaletteStyle,
                contrastLevel = themeContrastLevel
            ) {
                PtiloMainScreen(
                    appTheme = appTheme,
                    seedColor = seedColor,
                    blackTheme = blackTheme,
                    appLanguage = appLanguage,
                    onThemeChange = { next ->
                        appTheme = next
                        settingsRepository.save(settingsRepository.load().copy(appTheme = next))
                    },
                    onSeedColorChange = { next ->
                        seedColor = next
                        val argb = next.toArgb().toLong() and 0xFFFFFFFFL
                        settingsRepository.save(settingsRepository.load().copy(seedColorArgb = argb))
                    },
                    onBlackThemeChange = { next ->
                        blackTheme = next
                        settingsRepository.save(settingsRepository.load().copy(blackTheme = next))
                    },
                    onLanguageChange = { next ->
                        appLanguage = next
                        settingsRepository.save(settingsRepository.load().copy(appLanguage = next))
                    },
                    onSyncPersistedAppearance = { restored ->
                        appTheme = restored.appTheme
                        seedColor = Color(restored.seedColorArgb)
                        blackTheme = restored.blackTheme
                        themePaletteStyle = restored.themePaletteStyle
                        themeContrastLevel = restored.themeContrastLevel
                        appLanguage = restored.appLanguage
                    }
                )
            }
        }
    }
}
