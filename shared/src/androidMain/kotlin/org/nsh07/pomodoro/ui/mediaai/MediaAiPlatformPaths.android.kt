package org.nsh07.pomodoro.ui.mediaai

import ceui.lisa.http.GithubProxy
import org.ptilo.core.domain.AndroidPlatformPaths
import java.io.File

actual fun resolvePlatformMediaAiModelBaseDir(): File {
    val root = AndroidPlatformPaths.appContext?.filesDir ?: File(AndroidPlatformPaths.appFilesDir)
    return File(root, "mediaai/models").apply { mkdirs() }
}

actual fun resolvePlatformMediaAiBinDir(): File? {
    val nativeDir = AndroidPlatformPaths.appContext?.applicationInfo?.nativeLibraryDir ?: return null
    return File(nativeDir).takeIf { it.isDirectory }
}

actual fun syncPlatformMediaAiGithubProxy(prefix: String) {
    GithubProxy.customPrefix = prefix
}
