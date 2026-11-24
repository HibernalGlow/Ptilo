package org.ptilo.core.application

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.FileOutputInfo
import org.ptilo.core.contracts.PtiloMeta
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.core.contracts.UgoiraFrameDto
import org.ptilo.core.contracts.UgoiraMetadataDto
import org.ptilo.core.domain.UgoiraFrame
import org.ptilo.core.domain.UgoiraMediaGateway
import org.ptilo.core.domain.media.UgoiraTimingQuantizer
import org.ptilo.core.domain.currentTimeMillis
import org.ptilo.core.domain.defaultPlatformFileSystem
import org.ptilo.core.domain.defaultUgoiraMediaGateway

/**
 * 动图（Ugoira）元数据获取与分帧解包 Use Cases（纯 KMP commonMain，平台归档与 GIF 编码通过接口委派）。
 */
suspend fun PixivUseCases.getUgoiraMetadata(illustId: Long): PtiloResponse<UgoiraMetadataDto> {
    val start = currentTimeMillis()
    val settings = settingsRepository.load()
    return runCatching {
        val meta = pixivGateway.getUgoiraMetadata(settings, illustId)
        val dto = UgoiraMetadataDto(
            zipUrl = meta.zipUrl,
            frames = meta.frames.map { UgoiraFrameDto(it.file, it.delay) }
        )
        PtiloResponse.success(
            data = dto,
            meta = PtiloMeta(command = "ugoira.metadata", durationMs = currentTimeMillis() - start)
        )
    }.getOrElse { err ->
        PtiloResponse.failure(
            code = ErrorCode.NETWORK_ERROR,
            message = err.message ?: "获取动图元数据失败",
            retryable = true,
            meta = PtiloMeta(command = "ugoira.metadata", durationMs = currentTimeMillis() - start)
        )
    }
}

suspend fun PixivUseCases.downloadUgoiraFrames(
    illustId: Long,
    outputDir: String? = null
): PtiloResponse<FileOutputInfo> = withContext(Dispatchers.Default) {
    val start = currentTimeMillis()
    val settings = settingsRepository.load()
    val fs = defaultPlatformFileSystem()

    val metaResp = getUgoiraMetadata(illustId)
    val meta = metaResp.data ?: return@withContext PtiloResponse.failure(
        code = metaResp.error?.code ?: ErrorCode.NETWORK_ERROR,
        message = metaResp.error?.message ?: "无法获取动图元数据"
    )

    if (meta.zipUrl.isBlank()) {
        return@withContext PtiloResponse.failure(ErrorCode.NOT_FOUND, "作品 #$illustId 没有可用的动图 ZIP 数据")
    }

    val gateway = downloadGateway
        ?: return@withContext PtiloResponse.failure(ErrorCode.INTERNAL_ERROR, "未配置下载网关，无法下载动图压缩包")

    val baseDir = fs.ensureDirectory(
        if (!outputDir.isNullOrBlank()) outputDir else fs.defaultUgoiraDir(illustId)
    )
    val tempZipPath = fs.joinPath(baseDir, "ugoira_${illustId}_tmp.zip")

    try {
        val dlRes = gateway.downloadFile(meta.zipUrl, tempZipPath, settings) { _, _ -> }
        if (dlRes.isFailure) {
            throw dlRes.exceptionOrNull() ?: IllegalStateException("动图 zip 下载失败")
        }

        val totalBytes = fs.extractZipSafely(tempZipPath, baseDir)
        fs.deleteFile(tempZipPath)

        PtiloResponse.success(
            data = FileOutputInfo(
                path = baseDir,
                format = "ugoira_frames",
                sizeBytes = totalBytes
            ),
            meta = PtiloMeta(command = "ugoira.download_frames", durationMs = currentTimeMillis() - start)
        )
    } catch (e: Exception) {
        fs.deleteFile(tempZipPath)
        PtiloResponse.failure(
            code = ErrorCode.NETWORK_ERROR,
            message = e.message ?: "下载并解压动图分帧失败",
            retryable = true,
            meta = PtiloMeta(command = "ugoira.download_frames", durationMs = currentTimeMillis() - start)
        )
    }
}

suspend fun PixivUseCases.exportUgoira(
    illustId: Long,
    format: String = "",
    outputDir: String? = null,
    mediaGateway: UgoiraMediaGateway = defaultUgoiraMediaGateway()
): PtiloResponse<FileOutputInfo> = withContext(Dispatchers.Default) {
    val start = currentTimeMillis()
    val settings = settingsRepository.load()
    val fmt = when {
        format.isBlank() || format.equals("default", ignoreCase = true) -> {
            when (settings.ugoiraSaveFormat) {
                0 -> "zip"
                1 -> "gif"
                2 -> "webp"
                3 -> "mp4"
                else -> "gif"
            }
        }
        else -> format.lowercase().trim()
    }
    if (fmt != "gif" && fmt != "zip" && fmt != "webp" && fmt != "mp4") {
        return@withContext PtiloResponse.failure(
            ErrorCode.INVALID_ARGUMENT,
            "动图导出格式仅支持 gif、zip、mp4 或 webp，当前传入: $format"
        )
    }

    val metaResp = getUgoiraMetadata(illustId)
    val meta = metaResp.data ?: return@withContext PtiloResponse.failure(
        code = metaResp.error?.code ?: ErrorCode.NETWORK_ERROR,
        message = metaResp.error?.message ?: "无法获取动图元数据"
    )

    if (meta.zipUrl.isBlank()) {
        return@withContext PtiloResponse.failure(ErrorCode.NOT_FOUND, "作品 #$illustId 没有可用的动图 ZIP 数据")
    }

    val gateway = downloadGateway
        ?: return@withContext PtiloResponse.failure(ErrorCode.INTERNAL_ERROR, "未配置下载网关，无法导出动图")

    val fs = defaultPlatformFileSystem()

    val configuredDir = if (fmt == "zip") {
        settings.gifZipPath.takeIf { it.isNotBlank() }
    } else {
        settings.gifResultPath.takeIf { it.isNotBlank() }
    }

    val targetDir = fs.ensureDirectory(
        when {
            !outputDir.isNullOrBlank() -> outputDir
            configuredDir != null -> configuredDir
            settings.desktopDownloadDir.isNotBlank() -> settings.desktopDownloadDir
            else -> fs.defaultDownloadsDir()
        }
    )

    val tempZipPath = fs.createTempFilePath("ugoira_${illustId}_tmp_", ".zip")
    try {
        val dlRes = gateway.downloadFile(meta.zipUrl, tempZipPath, settings) { _, _ -> }
        if (dlRes.isFailure) {
            throw dlRes.exceptionOrNull() ?: IllegalStateException("动图 zip 下载失败")
        }

        when (fmt) {
            "zip" -> {
                val destPath = fs.joinPath(targetDir, "ugoira_${illustId}.zip")
                val size = fs.copyFile(tempZipPath, destPath)
                fs.notifyMediaScan(destPath, "application/zip")
                PtiloResponse.success(
                    data = FileOutputInfo(path = destPath, format = "zip", sizeBytes = size),
                    meta = PtiloMeta(command = "ugoira.export", durationMs = currentTimeMillis() - start)
                )
            }
            "gif" -> {
                val destPath = fs.joinPath(targetDir, "ugoira_${illustId}.gif")
                val framesDirPath = fs.createTempDirPath("ugoira_frames_${illustId}_")
                try {
                    fs.extractZipSafely(tempZipPath, framesDirPath)
                    val rawDelays = meta.frames.map { it.delay }
                    val quantizedDelays = UgoiraTimingQuantizer.quantizeForGif(rawDelays)
                    val frames = meta.frames.mapIndexed { idx, frame ->
                        UgoiraFrame(file = frame.file, delay = quantizedDelays.getOrElse(idx) { frame.delay })
                    }
                    val encoded = mediaGateway.encodeGif(framesDirPath, frames, destPath)
                    if (encoded.isFailure) {
                        throw encoded.exceptionOrNull() ?: IllegalStateException("GIF 编码失败")
                    }
                    fs.notifyMediaScan(destPath, "image/gif")
                    PtiloResponse.success(
                        data = FileOutputInfo(
                            path = destPath,
                            format = "gif",
                            sizeBytes = encoded.getOrDefault(fs.fileSize(destPath))
                        ),
                        meta = PtiloMeta(command = "ugoira.export", durationMs = currentTimeMillis() - start)
                    )
                } finally {
                    fs.deleteRecursively(framesDirPath)
                }
            }
            "mp4" -> {
                val destPath = fs.joinPath(targetDir, "ugoira_${illustId}.mp4")
                val framesDirPath = fs.createTempDirPath("ugoira_frames_${illustId}_")
                try {
                    fs.extractZipSafely(tempZipPath, framesDirPath)
                    val frames = meta.frames.map { UgoiraFrame(file = it.file, delay = it.delay) }
                    val encoded = mediaGateway.encodeMp4(framesDirPath, frames, destPath)
                    if (encoded.isFailure) {
                        throw encoded.exceptionOrNull() ?: IllegalStateException("MP4 编码失败")
                    }
                    fs.notifyMediaScan(destPath, "video/mp4")
                    PtiloResponse.success(
                        data = FileOutputInfo(
                            path = destPath,
                            format = "mp4",
                            sizeBytes = encoded.getOrDefault(fs.fileSize(destPath))
                        ),
                        meta = PtiloMeta(command = "ugoira.export", durationMs = currentTimeMillis() - start)
                    )
                } finally {
                    fs.deleteRecursively(framesDirPath)
                }
            }
            "webp" -> {
                val destPath = fs.joinPath(targetDir, "ugoira_${illustId}.webp")
                val framesDirPath = fs.createTempDirPath("ugoira_frames_${illustId}_")
                try {
                    fs.extractZipSafely(tempZipPath, framesDirPath)
                    val frames = meta.frames.map { UgoiraFrame(file = it.file, delay = it.delay) }
                    val encoded = mediaGateway.encodeWebp(framesDirPath, frames, destPath)
                    if (encoded.isFailure) {
                        throw encoded.exceptionOrNull() ?: IllegalStateException("WebP 编码失败")
                    }
                    fs.notifyMediaScan(destPath, "image/webp")
                    PtiloResponse.success(
                        data = FileOutputInfo(
                            path = destPath,
                            format = "webp",
                            sizeBytes = encoded.getOrDefault(fs.fileSize(destPath))
                        ),
                        meta = PtiloMeta(command = "ugoira.export", durationMs = currentTimeMillis() - start)
                    )
                } finally {
                    fs.deleteRecursively(framesDirPath)
                }
            }
            else -> {
                PtiloResponse.failure(
                    code = ErrorCode.INVALID_ARGUMENT,
                    message = "动图导出格式仅支持 gif、zip 或 webp，当前传入: $format",
                    meta = PtiloMeta(command = "ugoira.export", durationMs = currentTimeMillis() - start)
                )
            }
        }
    } catch (e: Exception) {
        PtiloResponse.failure(
            code = ErrorCode.IO_ERROR,
            message = e.message ?: "导出动图失败",
            retryable = false,
            meta = PtiloMeta(command = "ugoira.export", durationMs = currentTimeMillis() - start)
        )
    } finally {
        fs.deleteFile(tempZipPath)
    }
}
