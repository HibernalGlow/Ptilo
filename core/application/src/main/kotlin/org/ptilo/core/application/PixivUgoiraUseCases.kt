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

suspend fun PixivUseCases.exportUgoira(
    illustId: Long,
    format: String = "gif",
    outputDir: String? = null
): PtiloResponse<FileOutputInfo> = withContext(Dispatchers.IO) {
    val start = System.currentTimeMillis()
    val fmt = format.lowercase().trim()
    if (fmt != "gif" && fmt != "zip") {
        return@withContext PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "动图导出格式仅支持 gif 或 zip，当前传入: $format")
    }

    val metaResp = getUgoiraMetadata(illustId)
    val meta = metaResp.data ?: return@withContext PtiloResponse.failure(
        code = metaResp.error?.code ?: ErrorCode.NETWORK_ERROR,
        message = metaResp.error?.message ?: "无法获取动图元数据"
    )

    if (meta.zipUrl.isBlank()) {
        return@withContext PtiloResponse.failure(ErrorCode.NOT_FOUND, "作品 #$illustId 没有可用的动图 ZIP 数据")
    }

    val settings = settingsRepository.load()
    val targetDir = if (!outputDir.isNullOrBlank()) {
        File(outputDir)
    } else {
        File(settings.desktopDownloadDir.ifBlank { System.getProperty("user.home") + "/Downloads/PtiloDownloads" })
    }
    targetDir.mkdirs()

    val tempZip = File.createTempFile("ugoira_${illustId}_tmp_", ".zip")
    try {
        if (downloadGateway != null) {
            val dlRes = downloadGateway.downloadFile(meta.zipUrl, tempZip, settings) { _, _ -> }
            if (dlRes.isFailure) {
                throw dlRes.exceptionOrNull() ?: IOException("动图 zip 下载失败")
            }
        } else {
            val conn = (URL(meta.zipUrl).openConnection() as HttpURLConnection).apply {
                setRequestProperty("Referer", "https://app-api.pixiv.net/")
                setRequestProperty("User-Agent", "PixivAndroidApp/5.0.234")
                connectTimeout = 15000
                readTimeout = 60000
            }
            conn.inputStream.use { input ->
                FileOutputStream(tempZip).use { output -> input.copyTo(output) }
            }
        }

        if (fmt == "zip") {
            val destFile = File(targetDir, "ugoira_${illustId}.zip")
            tempZip.copyTo(destFile, overwrite = true)
            PtiloResponse.success(
                data = FileOutputInfo(path = destFile.absolutePath, format = "zip", sizeBytes = destFile.length()),
                meta = PtiloMeta(command = "ugoira.export", durationMs = System.currentTimeMillis() - start)
            )
        } else {
            val destFile = File(targetDir, "ugoira_${illustId}.gif")
            val framesDir = File.createTempFile("ugoira_frames_${illustId}_", "_dir")
            framesDir.delete()
            framesDir.mkdirs()
            try {
                ZipFile(tempZip).use { zip ->
                    val entries = zip.entries()
                    while (entries.hasMoreElements()) {
                        val entry = entries.nextElement()
                        if (entry.isDirectory) continue
                        val tf = File(framesDir, entry.name)
                        if (!tf.canonicalPath.startsWith(framesDir.canonicalPath)) continue
                        zip.getInputStream(entry).use { inS ->
                            FileOutputStream(tf).use { outS -> inS.copyTo(outS) }
                        }
                    }
                }

                val writers = javax.imageio.ImageIO.getImageWritersByFormatName("gif")
                if (!writers.hasNext()) {
                    throw IOException("当前运行环境未找到 GIF 编码器")
                }
                val gifWriter = writers.next()
                javax.imageio.ImageIO.createImageOutputStream(destFile).use { ios ->
                    gifWriter.output = ios
                    gifWriter.prepareWriteSequence(null)
                    val imgTypeSpec = javax.imageio.ImageTypeSpecifier.createFromBufferedImageType(java.awt.image.BufferedImage.TYPE_INT_RGB)

                    for ((idx, f) in meta.frames.withIndex()) {
                        val frameFile = File(framesDir, f.file)
                        if (!frameFile.exists()) continue
                        val bImg = javax.imageio.ImageIO.read(frameFile) ?: continue
                        val iioMeta = gifWriter.getDefaultImageMetadata(imgTypeSpec, gifWriter.defaultWriteParam)
                        val metaFormat = iioMeta.nativeMetadataFormatName
                        val root = iioMeta.getAsTree(metaFormat) as org.w3c.dom.Element
                        val gce = root.getElementsByTagName("GraphicControlExtension").item(0) as? org.w3c.dom.Element
                            ?: (root.ownerDocument.createElement("GraphicControlExtension") as org.w3c.dom.Element).also {
                                root.appendChild(it)
                            }
                        val delayHundredths = (f.delay / 10).coerceAtLeast(1)
                        gce.setAttribute("delayTime", delayHundredths.toString())
                        gce.setAttribute("disposalMethod", "restoreToBackgroundColor")

                        if (idx == 0) {
                            val appExtensions = root.ownerDocument.createElement("ApplicationExtensions")
                            val appExt = root.ownerDocument.createElement("ApplicationExtension")
                            appExt.setAttribute("applicationID", "NETSCAPE")
                            appExt.setAttribute("authenticationCode", "2.0")
                            (appExt as? javax.imageio.metadata.IIOMetadataNode)?.userObject = byteArrayOf(0x1, 0x0, 0x0)
                            appExtensions.appendChild(appExt)
                            root.appendChild(appExtensions)
                        }

                        iioMeta.setFromTree(metaFormat, root)
                        gifWriter.writeToSequence(javax.imageio.IIOImage(bImg, null, iioMeta), gifWriter.defaultWriteParam)
                    }
                    gifWriter.endWriteSequence()
                }

                PtiloResponse.success(
                    data = FileOutputInfo(path = destFile.absolutePath, format = "gif", sizeBytes = destFile.length()),
                    meta = PtiloMeta(command = "ugoira.export", durationMs = System.currentTimeMillis() - start)
                )
            } finally {
                framesDir.deleteRecursively()
            }
        }
    } catch (e: Exception) {
        PtiloResponse.failure(
            code = ErrorCode.INTERNAL_ERROR,
            message = e.message ?: "动图导出失败",
            meta = PtiloMeta(command = "ugoira.export", durationMs = System.currentTimeMillis() - start)
        )
    } finally {
        tempZip.delete()
    }
}
