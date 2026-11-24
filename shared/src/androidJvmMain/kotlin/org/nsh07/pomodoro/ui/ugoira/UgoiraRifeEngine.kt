package org.nsh07.pomodoro.ui.ugoira

import java.io.File

/**
 * Ugoira RIFE AI 补帧跨平台引擎契约。
 *
 * Android 端直接委托上游 `upstream/pixiv-shaft` 的 `ceui.pixiv.ui.interpolate.RifeInterpolator`
 * 与 `ceui.pixiv.ui.interpolate.RifeModelManager` 原生源码；
 * JVM 桌面端提供容灾与外部命令行适配器。
 */
interface UgoiraRifeEngine {

    /** 设备环境是否支持 RIFE（如 Vulkan 驱动与原生执行体就位） */
    val isSupported: Boolean

    /** RIFE v4.6 模型是否已落盘就位 */
    fun isModelReady(): Boolean

    /** 是否值得对当前动图补帧（单帧延时 >= 40ms，总帧数 <= 300） */
    fun worthInterpolating(delays: List<Int>): Boolean

    /** 下载并解压 RIFE v4.6 模型 */
    suspend fun downloadModel(onProgress: (bytesRead: Long, totalBytes: Long) -> Unit): Boolean

    /**
     * 执行 RIFE 补帧。
     * @param unzipFolder 原始未补帧图片帧目录
     * @param delays 原始帧延时列表
     * @param workRoot 临时工作目录
     * @param isActive 存活探针（取消时迅速销毁子进程）
     * @param onProgress 补帧进度 0..100
     */
    suspend fun interpolate(
        unzipFolder: File,
        delays: List<Int>,
        workRoot: File,
        isActive: () -> Boolean = { true },
        onProgress: (Int) -> Unit = {}
    ): UgoiraRifeResult?
}

/**
 * 补帧产物元数据。
 */
data class UgoiraRifeResult(
    val framesDir: File,
    val delaysMs: List<Int>
)
