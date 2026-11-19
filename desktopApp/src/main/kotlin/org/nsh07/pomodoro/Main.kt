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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import io.github.vinceglb.filekit.FileKit
import org.koin.core.context.startKoin
import org.nsh07.pomodoro.di.ptiloCoreModule
import org.nsh07.pomodoro.ui.LocalIsPlus
import org.nsh07.pomodoro.ui.PtiloMainScreen
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.nsh07.pomodoro.utils.OS
import org.nsh07.pomodoro.utils.currentOS

fun main() = application {
    FileKit.init(appId = "org.ptilo.desktop")

    startKoin {
        modules(ptiloCoreModule)
    }

    val windowState = rememberWindowState(width = 1280.dp, height = 840.dp)
    var appTheme by remember { mutableStateOf("auto") }
    var seedColor by remember { mutableStateOf(Color.White) }
    var blackTheme by remember { mutableStateOf(false) }

    Window(
        onCloseRequest = ::exitApplication,
        state = windowState,
        title = "Ptilo — Pixiv Client"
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

        CompositionLocalProvider(LocalIsPlus provides true) {
            TomatoTheme(
                darkTheme = darkTheme,
                seedColor = seedColor,
                blackTheme = blackTheme
            ) {
                PtiloMainScreen(
                    appTheme = appTheme,
                    seedColor = seedColor,
                    blackTheme = blackTheme,
                    onThemeChange = { appTheme = it },
                    onSeedColorChange = { seedColor = it },
                    onBlackThemeChange = { blackTheme = it }
                )
            }
        }
    }
}
