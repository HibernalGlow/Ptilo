package org.ptilo.mediaai.core.device

import kotlinx.serialization.Serializable

@Serializable
enum class HardwareAccelerator {
    CPU,
    VULKAN,
    CUDA,
    METAL,
    CORE_ML,
    NNAPI
}

@Serializable
enum class PlatformType {
    ANDROID,
    WINDOWS,
    MACOS,
    LINUX,
    UNKNOWN
}

@Serializable
data class DeviceCapability(
    val platform: PlatformType,
    val accelerators: Set<HardwareAccelerator>,
    val totalRamMb: Long = 0L,
    val totalVramMb: Long = 0L,
    val deviceName: String = ""
) {
    val canRunGgufLlm: Boolean
        get() = totalRamMb >= 4096L || accelerators.contains(HardwareAccelerator.CUDA) || accelerators.contains(HardwareAccelerator.METAL)

    val bestVisionAccelerator: HardwareAccelerator
        get() = when {
            accelerators.contains(HardwareAccelerator.CUDA) -> HardwareAccelerator.CUDA
            accelerators.contains(HardwareAccelerator.CORE_ML) -> HardwareAccelerator.CORE_ML
            accelerators.contains(HardwareAccelerator.METAL) -> HardwareAccelerator.METAL
            accelerators.contains(HardwareAccelerator.VULKAN) -> HardwareAccelerator.VULKAN
            accelerators.contains(HardwareAccelerator.NNAPI) -> HardwareAccelerator.NNAPI
            else -> HardwareAccelerator.CPU
        }
}

object DeviceDetector {
    fun detect(): DeviceCapability {
        val os = System.getProperty("os.name")?.lowercase() ?: ""
        val platform = when {
            System.getProperty("java.vendor")?.contains("Android", ignoreCase = true) == true -> PlatformType.ANDROID
            os.contains("win") -> PlatformType.WINDOWS
            os.contains("mac") || os.contains("darwin") -> PlatformType.MACOS
            os.contains("nux") || os.contains("nix") -> PlatformType.LINUX
            else -> PlatformType.UNKNOWN
        }

        val accelerators = mutableSetOf(HardwareAccelerator.CPU)
        when (platform) {
            PlatformType.ANDROID -> {
                accelerators.add(HardwareAccelerator.VULKAN)
                accelerators.add(HardwareAccelerator.NNAPI)
            }
            PlatformType.WINDOWS -> {
                accelerators.add(HardwareAccelerator.CUDA)
                accelerators.add(HardwareAccelerator.VULKAN)
            }
            PlatformType.MACOS -> {
                accelerators.add(HardwareAccelerator.METAL)
                accelerators.add(HardwareAccelerator.CORE_ML)
                accelerators.add(HardwareAccelerator.VULKAN)
            }
            PlatformType.LINUX -> {
                accelerators.add(HardwareAccelerator.CUDA)
                accelerators.add(HardwareAccelerator.VULKAN)
            }
            PlatformType.UNKNOWN -> {}
        }

        val maxMemMb = Runtime.getRuntime().maxMemory() / (1024 * 1024)
        return DeviceCapability(
            platform = platform,
            accelerators = accelerators,
            totalRamMb = maxMemMb,
            deviceName = System.getProperty("os.arch") ?: "unknown"
        )
    }
}
