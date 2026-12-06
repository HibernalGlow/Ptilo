/*
 * Copyright (c) 2026 Nishant Mishra / Ptilo Contributors
 *
 * Licensed under the GNU General Public License v3.0 or later.
 */

package org.nsh07.pomodoro

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import io.github.vinceglb.filekit.FileKit
import org.jetbrains.compose.resources.painterResource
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
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.info

fun main() {
    PtiloDesktopCrashGuard.install()
    application {
    FileKit.init(appId = "org.ptilo.desktop")
    PtiloOAuthCallbackBus.installDesktopUriHandler()

    if (GlobalContext.getOrNull() == null) {
        startKoin {
            modules(ptiloCoreModule)
        }
    }

    LaunchedEffect(Unit) { hostDesktopPresetCollection(GlobalContext.get().get()) }

    val settingsRepository = GlobalContext.get().get<SettingsRepository>()
    val initialSettings = remember { settingsRepository.load() }

    val windowState = rememberWindowState(width = 1280.dp, height = 840.dp)
    var appTheme by remember { mutableStateOf(initialSettings.appTheme) }
    var seedColor by remember { mutableStateOf(Color(initialSettings.seedColorArgb)) }
    var blackTheme by remember { mutableStateOf(initialSettings.blackTheme) }
    var themePaletteStyle by remember { mutableStateOf(initialSettings.themePaletteStyle) }
    var themeContrastLevel by remember { mutableStateOf(initialSettings.themeContrastLevel) }
    var reducedMotion by remember { mutableStateOf(initialSettings.reducedMotion) }
    var appLanguage by remember { mutableStateOf(initialSettings.appLanguage) }
    val windowIcon = rememberPtiloWindowIconPainter()
    var showDesktopExitDialog by remember { mutableStateOf(false) }

    val handleClose = {
        if (settingsRepository.load().confirmExitEnabled) {
            showDesktopExitDialog = true
        } else {
            exitApplication()
        }
    }

    Window(
        onCloseRequest = handleClose,
        state = windowState,
        title = "Ptilo",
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
            org.ptilo.infrastructure.mediaplayer.LocalPtiloVideoPlayerBackend provides org.ptilo.infrastructure.mediaplayer.MediampVideoPlayerBackend,
            org.nsh07.pomodoro.ui.booru.LocalPtiloDesktopWebVerifyLauncher provides org.nsh07.pomodoro.ui.booru.PtiloDesktopWebVerifyLauncher { siteName, targetUrl, onExtracted, onError ->
                org.nsh07.pomodoro.ui.PtiloBooruEmbeddedVerifyBrowser.open(siteName, targetUrl, onExtracted, onError)
            },
            org.nsh07.pomodoro.ui.LocalPtiloOAuthLauncher provides org.nsh07.pomodoro.ui.PtiloOAuthLoginLauncher { loginUrl, onCallback, onError ->
                org.nsh07.pomodoro.ui.PtiloEmbeddedLoginBrowser.open(loginUrl, onCallback, onError)
            },
            org.nsh07.pomodoro.ui.LocalPtiloRustDebugController provides org.nsh07.pomodoro.di.PtiloEngineDebugController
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
                    onExitApp = handleClose,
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

                if (showDesktopExitDialog) {
                    val strings = LocalPtiloStrings.current
                    AlertDialog(
                        onDismissRequest = { showDesktopExitDialog = false },
                        icon = { Icon(painterResource(Res.drawable.info), contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        title = { Text(strings.confirmExitDialogTitle) },
                        text = { Text(strings.confirmExitDialogMessage) },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    showDesktopExitDialog = false
                                    exitApplication()
                                }
                            ) {
                                Text(strings.confirmExitDialogConfirm, color = MaterialTheme.colorScheme.error)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showDesktopExitDialog = false }) {
                                Text(strings.confirmExitDialogDismiss)
                            }
                        }
                    )
                }
            }
        }
    }
    }
}
