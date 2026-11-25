package org.nsh07.pomodoro.ui.mediaai

import org.ptilo.mediaai.models.download.ModelDownloadManager
import java.io.File

@Volatile
private var syncedBundledOnce = false

actual fun resolvePlatformMediaAiModelBaseDir(): File {
    val dir = ModelDownloadManager.getDefaultModelDir().apply { mkdirs() }
    if (!syncedBundledOnce) {
        syncedBundledOnce = true
        runCatching { ModelDownloadManager.copyBundledModelsIfPresent(dir) }
    }
    return dir
}

actual fun resolvePlatformMediaAiBinDir(): File? {
    val home = System.getProperty("user.home") ?: return null
    return File(home, ".ptilo/bin").takeIf { it.isDirectory }
}

actual fun syncPlatformMediaAiGithubProxy(prefix: String) {
    // Desktop 端直接由 MediaAiModelCoordinator.wrapUrlWithProxy 处理加速镜像前缀
}
