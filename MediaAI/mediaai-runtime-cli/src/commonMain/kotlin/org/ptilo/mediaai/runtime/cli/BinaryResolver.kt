package org.ptilo.mediaai.runtime.cli

import org.ptilo.mediaai.core.device.DeviceDetector
import org.ptilo.mediaai.core.device.PlatformType
import java.io.File

object BinaryResolver {

    fun resolveNcnnExecutable(
        baseBinDir: File?,
        toolName: String
    ): File? {
        val platform = DeviceDetector.detect().platform
        val exeName = when (platform) {
            PlatformType.ANDROID -> "lib${toolName}_ncnn.so"
            PlatformType.WINDOWS -> "$toolName-ncnn-vulkan.exe"
            PlatformType.MACOS, PlatformType.LINUX -> "$toolName-ncnn-vulkan"
            PlatformType.UNKNOWN -> toolName
        }

        if (baseBinDir != null && baseBinDir.isDirectory) {
            val candidate = File(baseBinDir, exeName)
            if (candidate.exists()) return candidate
        }

        val systemPath = System.getenv("PATH") ?: ""
        val paths = systemPath.split(File.pathSeparatorChar)
        for (p in paths) {
            val f = File(p, exeName)
            if (f.exists() && f.canExecute()) return f
        }

        return null
    }
}
