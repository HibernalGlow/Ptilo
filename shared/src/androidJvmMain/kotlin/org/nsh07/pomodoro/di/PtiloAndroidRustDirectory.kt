package org.nsh07.pomodoro.di

import java.io.File

internal expect val ptiloAndroidRustDirectory: File?

internal expect fun resolvePtiloBridgeConfigDir(androidDir: File?): File

internal expect fun resolvePtiloBridgeLogsDir(androidDir: File?): File
