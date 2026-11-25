package org.nsh07.pomodoro.ui.ugoira

import org.nsh07.pomodoro.ui.mediaai.MediaAiModelCoordinator
import org.nsh07.pomodoro.ui.mediaai.resolvePlatformMediaAiModelBaseDir
import org.ptilo.mediaai.models.RifeModel
import org.ptilo.mediaai.models.download.ModelDownloadManager
import java.io.File

/**
 * JVM 桌面端 Ugoira RIFE 补帧引擎实现。
 *
 * 桌面端可直接复用系统 PATH 或 ~/.ptilo/bin 中的 rife-ncnn-vulkan 工具链，
 * 并通过 MediaAI ModelDownloadManager 自动下载缺失的 RIFE v4.6 光流模型。
 */
class JvmUgoiraRifeEngine : UgoiraRifeEngine {

    override val isSupported: Boolean
        get() {
            val userHome = System.getProperty("user.home") ?: ""
            val localBin = File(userHome, ".ptilo/bin/rife-ncnn-vulkan")
            if (localBin.exists() && localBin.canExecute()) return true
            val pathDirs = (System.getenv("PATH") ?: "").split(File.pathSeparatorChar)
            return pathDirs.any { dir ->
                val f = File(dir, "rife-ncnn-vulkan")
                f.exists() && f.canExecute()
            }
        }

    override fun isModelReady(): Boolean {
        val baseDir = resolvePlatformMediaAiModelBaseDir()
        return ModelDownloadManager.isModelReady(baseDir, RifeModel.RIFE_V4_6)
    }

    override fun worthInterpolating(delays: List<Int>): Boolean {
        if (delays.size < 2 || delays.size * 2 > 300) return false
        return delays.minOrNull()?.let { it >= 40 } ?: false
    }

    override suspend fun downloadModel(onProgress: (bytesRead: Long, totalBytes: Long) -> Unit): Boolean {
        val baseDir = resolvePlatformMediaAiModelBaseDir()
        val result = ModelDownloadManager.downloadAndExtract(
            baseDir = baseDir,
            model = RifeModel.RIFE_V4_6,
            urlTransformer = { MediaAiModelCoordinator.wrapUrlWithProxy(it) },
            onProgress = { tp ->
                onProgress(tp.current.toLong().coerceAtLeast(0L), tp.total.toLong().coerceAtLeast(0L))
            }
        )
        MediaAiModelCoordinator.refreshAll(baseDir)
        return result.isSuccess && isModelReady()
    }

    override suspend fun interpolate(
        unzipFolder: File,
        delays: List<Int>,
        workRoot: File,
        isActive: () -> Boolean,
        onProgress: (Int) -> Unit
    ): UgoiraRifeResult? {
        // 桌面端未配置本地 RIFE 工具链时静默降级
        return null
    }
}
