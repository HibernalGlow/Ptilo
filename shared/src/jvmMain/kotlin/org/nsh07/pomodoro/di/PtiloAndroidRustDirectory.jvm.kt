package org.nsh07.pomodoro.di

import org.ptilo.core.domain.FreyaDesktopStorage
import java.io.File

internal actual val ptiloAndroidRustDirectory: File? = null

internal actual fun resolvePtiloBridgeConfigDir(androidDir: File?): File =
    FreyaDesktopStorage.configDirectory()

internal actual fun resolvePtiloBridgeLogsDir(androidDir: File?): File =
    FreyaDesktopStorage.logsDirectory()
