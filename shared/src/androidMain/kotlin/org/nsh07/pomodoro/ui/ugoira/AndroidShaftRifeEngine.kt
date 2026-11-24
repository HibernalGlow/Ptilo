package org.nsh07.pomodoro.ui.ugoira

import android.content.Context
import ceui.pixiv.ui.interpolate.RifeInterpolator
import ceui.pixiv.ui.interpolate.RifeModel
import ceui.pixiv.ui.interpolate.RifeModelManager
import java.io.File

/**
 * Android 平台 Ugoira RIFE AI 补帧原生引擎。
 *
 * 直接调用 upstream/pixiv-shaft 子仓库的原生代码：
 * - [RifeInterpolator]：多倍率自适应、首尾循环缝（Loop Seam）闭环、Vulkan 进程隔离执行与延迟精算。
 * - [RifeModelManager]：RIFE v4.6 离线光流模型校验、自动安全解压与残留防毒化恢复。
 */
class AndroidShaftRifeEngine(
    private val context: Context
) : UgoiraRifeEngine {

    override val isSupported: Boolean
        get() {
            val nativeDir = context.applicationInfo.nativeLibraryDir
            return File(nativeDir, "librife_ncnn.so").exists()
        }

    override fun isModelReady(): Boolean {
        return RifeModelManager.isModelReady(context, RifeModel.RIFE_V4_6)
    }

    override fun worthInterpolating(delays: List<Int>): Boolean {
        return RifeInterpolator.worthInterpolating(delays)
    }

    override suspend fun downloadModel(
        onProgress: (bytesRead: Long, totalBytes: Long) -> Unit
    ): Boolean {
        return RifeModelManager.downloadModel(context, RifeModel.RIFE_V4_6) { read, total ->
            onProgress(read, total)
        }
    }

    override suspend fun interpolate(
        unzipFolder: File,
        delays: List<Int>,
        workRoot: File,
        isActive: () -> Boolean,
        onProgress: (Int) -> Unit
    ): UgoiraRifeResult? {
        val result = RifeInterpolator.interpolate(
            context = context,
            unzipFolder = unzipFolder,
            delays = delays,
            workRoot = workRoot,
            isActive = isActive,
            onProgress = onProgress
        )
        return result?.let {
            UgoiraRifeResult(
                framesDir = it.framesDir,
                delaysMs = it.delaysMs
            )
        }
    }
}
