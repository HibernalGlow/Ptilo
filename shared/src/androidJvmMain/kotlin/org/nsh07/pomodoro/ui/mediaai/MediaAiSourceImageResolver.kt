package org.nsh07.pomodoro.ui.mediaai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.mp.KoinPlatformTools
import org.nsh07.pomodoro.ui.PtiloArtworkImageManager
import org.nsh07.pomodoro.ui.PtiloDesktopImageCache
import org.nsh07.pomodoro.ui.fetchPtiloImageBytes
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.defaultPlatformFileSystem
import java.io.File

data class ResolvedAiSourceImage(
    val bytes: ByteArray,
    val resolvedUrl: String,
    val isOriginal: Boolean
)

/**
 * 为 MediaAI 解析并拉取当前作品/页码的真实原图字节（禁止默默用缩略图跑 AI）：
 * 1. 优先复用 PtiloArtworkImageManager 中已解析的 originalUrl 或调用方传入的原图地址；
 * 2. 若尚未拉取详情原图列表，自动通过 PixivUseCases.getIllustrationDetail 补全该页原图 URL；
 * 3. 命中本地磁盘缓存直接零流量读取，未命中则走 fetchPtiloImageBytes 拉取完整原图并落盘缓存。
 */
suspend fun resolveOriginalImageBytesForAi(
    illust: IllustSummaryDto,
    pageIndex: Int,
    sourceImageUrl: String?,
    settings: PtiloSettings,
    onProgress: (phase: String, progress: Float?) -> Unit = { _, _ -> }
): ResolvedAiSourceImage? = withContext(Dispatchers.IO) {
    fun looksLikeOriginal(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        return url.contains("img-original", ignoreCase = true) ||
            (url.contains("_p") && url.endsWith(".png", ignoreCase = true)) ||
            url.contains("original", ignoreCase = true)
    }

    var targetUrl = sourceImageUrl?.takeIf { looksLikeOriginal(it) }
        ?: PtiloArtworkImageManager.getSequenceSnapshot(illust.id)
            ?.pages?.getOrNull(pageIndex)?.originalUrl?.takeIf { it.isNotBlank() }
        ?: illust.pageUrls.getOrNull(pageIndex)?.takeIf { looksLikeOriginal(it) }

    if (targetUrl.isNullOrBlank()) {
        onProgress("正在获取作品原图地址...", null)
        val useCases = runCatching {
            KoinPlatformTools.defaultContext().getOrNull()?.getOrNull<PixivUseCases>()
        }.getOrNull()
        if (useCases != null) {
            val detailRes = runCatching { useCases.getIllustrationDetail(illust.id) }.getOrNull()
            val detail = detailRes?.data
            if (detailRes?.ok == true && detail != null && detail.pageUrls.isNotEmpty()) {
                PtiloArtworkImageManager.updateDetail(illust.id, detail.pageUrls, detail.summary.pageUrls)
                targetUrl = detail.pageUrls.getOrNull(pageIndex) ?: detail.pageUrls.firstOrNull()
            }
        }
    }

    val isOriginal = looksLikeOriginal(targetUrl)
    val finalUrl = targetUrl?.takeIf { it.isNotBlank() }
        ?: sourceImageUrl?.takeIf { it.isNotBlank() }
        ?: illust.pageUrls.getOrNull(pageIndex)?.takeIf { it.isNotBlank() }
        ?: illust.previewUrl.takeIf { it.isNotBlank() }
        ?: return@withContext null

    val cachedFile = runCatching { File(PtiloDesktopImageCache.cacheFilePath(finalUrl)) }.getOrNull()
    if (cachedFile != null && cachedFile.isFile && cachedFile.length() > 0L) {
        onProgress("已命中本地原图缓存", 1f)
        return@withContext ResolvedAiSourceImage(
            bytes = cachedFile.readBytes(),
            resolvedUrl = finalUrl,
            isOriginal = isOriginal
        )
    }

    onProgress(if (isOriginal) "正在下载高清原图..." else "正在拉取图像...", 0f)
    val downloaded = fetchPtiloImageBytes(finalUrl, settings) { read, total ->
        val prog = if (total > 0L) (read.toFloat() / total.toFloat()).coerceIn(0f, 1f) else null
        onProgress(
            if (isOriginal) "正在下载高清原图..." else "正在拉取图像...",
            prog
        )
    } ?: return@withContext null

    if (downloaded.isEmpty()) return@withContext null

    runCatching {
        val fs = defaultPlatformFileSystem()
        fs.writeBytes(PtiloDesktopImageCache.cacheFilePath(finalUrl), downloaded)
    }

    ResolvedAiSourceImage(
        bytes = downloaded,
        resolvedUrl = finalUrl,
        isOriginal = isOriginal
    )
}
