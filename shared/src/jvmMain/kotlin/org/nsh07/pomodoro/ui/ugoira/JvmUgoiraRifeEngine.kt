package org.nsh07.pomodoro.ui.ugoira

import java.io.File

/**
 * JVM 桌面端 Ugoira RIFE 补帧引擎实现。
 *
 * 桌面端可直接复用系统 PATH 或 ~/.ptilo/bin 中的 rife-ncnn-vulkan 工具链；
 * 若未安装则安全静默降级，不阻断正常帧序列播放。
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
        val userHome = System.getProperty("user.home") ?: ""
        val modelDir = File(userHome, ".ptilo/models/rife-v4.6")
        return File(modelDir, "flownet.param").exists() && File(modelDir, "flownet.bin").exists()
    }

    override fun worthInterpolating(delays: List<Int>): Boolean {
        if (delays.size < 2 || delays.size * 2 > 300) return false
        return delays.minOrNull()?.let { it >= 40 } ?: false
    }

    override suspend fun downloadModel(onProgress: (bytesRead: Long, totalBytes: Long) -> Unit): Boolean {
        // 桌面端可通过用户外部配置或离线资产放置，暂不自动拉取
        return isModelReady()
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
