package org.ptilo.core.application

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.FileOutputInfo
import org.ptilo.core.contracts.PtiloMeta
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.core.contracts.UgoiraFrameDto
import org.ptilo.core.contracts.UgoiraMetadataDto
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipFile

/**
 * 动图（Ugoira）元数据获取与分帧解包 Use Cases。
 */
suspend fun PixivUseCases.getUgoiraMetadata(illustId: Long): PtiloResponse<UgoiraMetadataDto> {
    val start = System.currentTimeMillis()
    val settings = settingsRepository.load()
    return runCatching {
        val meta = pixivGateway.getUgoiraMetadata(settings, illustId)
        val dto = UgoiraMetadataDto(
            zipUrl = meta.zipUrl,
            frames = meta.frames.map { UgoiraFrameDto(it.file, it.delay) }
        )
        PtiloResponse.success(
            data = dto,
            meta = PtiloMeta(command = "ugoira.metadata", durationMs = System.currentTimeMillis() - start)
        )
    }.getOrElse { err ->
        PtiloResponse.failure(
            code = ErrorCode.NETWORK_ERROR,
            message = err.message ?: "获取动图元数据失败",
            retryable = true,
            meta = PtiloMeta(command = "ugoira.metadata", durationMs = System.currentTimeMillis() - start)
        )
    }
}

suspend fun PixivUseCases.downloadUgoiraFrames(
    illustId: Long,
    outputDir: String? = null
): PtiloResponse<FileOutputInfo> = withContext(Dispatchers.IO) {
    val start = System.currentTimeMillis()
    val settings = settingsRepository.load()

    val metaResp = getUgoiraMetadata(illustId)
    val meta = metaResp.data ?: return@withContext PtiloResponse.failure(
        code = metaResp.error?.code ?: ErrorCode.NETWORK_ERROR,
        message = metaResp.error?.message ?: "无法获取动图元数据"
    )

    if (meta.zipUrl.isBlank()) {
        return@withContext PtiloResponse.failure(ErrorCode.NOT_FOUND, "作品 #$illustId 没有可用的动图 ZIP 数据")
    }

    val baseDir = if (!outputDir.isNullOrBlank()) {
        File(outputDir)
    } else {
        File(System.getProperty("user.home"), "Downloads/PtiloUgoira/$illustId")
    }
    baseDir.mkdirs()

    val tempZip = File(baseDir, "ugoira_${illustId}_tmp.zip")

    try {
        if (downloadGateway != null) {
            val dlRes = downloadGateway.downloadFile(meta.zipUrl, tempZip, settings) { _, _ -> }
            if (dlRes.isFailure) {
                throw dlRes.exceptionOrNull() ?: IOException("动图 zip 下载失败")
            }
        } else {
            // 直连降级下载
            val conn = (URL(meta.zipUrl).openConnection() as HttpURLConnection).apply {
                setRequestProperty("Referer", "https://app-api.pixiv.net/")
                setRequestProperty("User-Agent", "PixivAndroidApp/5.0.234")
                connectTimeout = 15000
                readTimeout = 60000
            }
            conn.inputStream.use { input ->
                FileOutputStream(tempZip).use { output ->
                    input.copyTo(output)
                }
            }
        }

        var totalBytes = 0L
        ZipFile(tempZip).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.isDirectory) continue
                val targetFile = File(baseDir, entry.name)
                // 防止 Zip Slip 漏洞
                if (!targetFile.canonicalPath.startsWith(baseDir.canonicalPath)) {
                    continue
                }
                zip.getInputStream(entry).use { inStream ->
                    FileOutputStream(targetFile).use { outStream ->
                        inStream.copyTo(outStream)
                    }
                }
                totalBytes += targetFile.length()
            }
        }
        tempZip.delete()

        PtiloResponse.success(
            data = FileOutputInfo(
                path = baseDir.absolutePath,
                format = "ugoira_frames",
                sizeBytes = totalBytes
            ),
            meta = PtiloMeta(command = "ugoira.download_frames", durationMs = System.currentTimeMillis() - start)
        )
    } catch (e: Exception) {
        tempZip.delete()
        PtiloResponse.failure(
            code = ErrorCode.NETWORK_ERROR,
            message = e.message ?: "下载并解压动图分帧失败",
            retryable = true,
            meta = PtiloMeta(command = "ugoira.download_frames", durationMs = System.currentTimeMillis() - start)
        )
    }
}
