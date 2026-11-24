package org.nsh07.pomodoro.ui.ugoira

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.Request
import org.koin.mp.KoinPlatformTools
import org.ptilo.core.contracts.UgoiraFrameDto
import org.ptilo.core.contracts.UgoiraMetadataDto
import org.ptilo.core.domain.PixivGateway
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.UgoiraFrame
import org.ptilo.core.domain.defaultPlatformFileSystem
import org.ptilo.infrastructure.network.PixivNetworkFactory
import org.ptilo.infrastructure.network.PixivUgoiraMetadataLoader
import java.io.File
import java.io.FileOutputStream

/**
 * Ugoira 动图源加载与缓存解析器（支持 Android 与 JVM 桌面端）。
 *
 * 遵循三层缓存与双通道容灾策略：
 * 1. 优先命中本地磁盘缓存（metadata.json + 全部解压帧已就绪）。
 * 2. 远端获取：优先走 PixivGateway (App API 带 Token 与自动刷新)，容灾回退走 Web Ajax 免鉴权通道。
 * 3. 避开一次性全帧解码，返回轻量级 [UgoiraSourceInfo]，由上层按需有界解码。
 */
object UgoiraSourceLoader {

    suspend fun resolveSource(
        illustId: Long,
        settings: PtiloSettings,
        fs: PlatformFileSystem = defaultPlatformFileSystem(),
        pixivGateway: PixivGateway? = null,
        onPhase: (phase: String, progress: Float) -> Unit
    ): UgoiraSourceInfo = withContext(Dispatchers.IO) {
        val baseDirStr = fs.ensureDirectory(fs.defaultUgoiraDir(illustId))
        val baseDir = File(baseDirStr)
        val metaFile = File(baseDir, "metadata.json")
        val json = Json { ignoreUnknownKeys = true }

        // 1. 本地缓存检查
        if (metaFile.exists()) {
            onPhase("正在读取本地帧缓存...", 0.1f)
            val cachedMeta = runCatching {
                json.decodeFromString<UgoiraMetadataDto>(metaFile.readText())
            }.getOrNull()

            if (cachedMeta != null && cachedMeta.frames.isNotEmpty()) {
                val allCachedFilesExist = cachedMeta.frames.all { File(baseDir, it.file).exists() }
                if (allCachedFilesExist) {
                    onPhase("本地缓存就绪", 1.0f)
                    return@withContext UgoiraSourceInfo(
                        illustId = illustId,
                        baseDir = baseDirStr,
                        zipUrl = cachedMeta.zipUrl,
                        mimeType = "image/jpeg",
                        frames = cachedMeta.frames.map { UgoiraFrame(it.file, it.delay) }
                    )
                }
            }
        }

        // 2. 本地无缓存，获取 Pixiv 动图元数据（双通道：App API + Web Ajax 回退）
        onPhase("正在获取 Pixiv 动图元数据...", 0.15f)
        val gateway = pixivGateway
            ?: runCatching { KoinPlatformTools.defaultContext().getOrNull()?.getOrNull<PixivGateway>() }.getOrNull()

        val meta = runCatching {
            gateway?.getUgoiraMetadata(settings, illustId)
        }.getOrNull() ?: PixivUgoiraMetadataLoader.fetch(settings, illustId)

        if (meta.frames.isEmpty() || meta.zipUrl.isBlank()) {
            throw java.io.IOException("动图元数据为空或作品不包含动图帧")
        }

        val metadataDto = UgoiraMetadataDto(
            zipUrl = meta.zipUrl,
            frames = meta.frames.map { UgoiraFrameDto(it.file, it.delay) }
        )

        // 3. 流式下载 ZIP 逐帧压缩包
        onPhase("正在下载逐帧压缩包...", 0.25f)
        val imageClient = PixivNetworkFactory.createImageClient(settings)
        val zipReq = Request.Builder()
            .url(meta.zipUrl)
            .header("Referer", "https://app-api.pixiv.net/")
            .build()

        val tempZipFile = File(baseDir, "frames_${illustId}_tmp.zip")
        try {
            imageClient.newCall(zipReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw java.io.IOException("下载动图 Zip 失败 (HTTP ${resp.code})")
                }
                val body = resp.body ?: throw java.io.IOException("下载动图 Zip 内容为空")
                val contentLength = body.contentLength()
                val inputStream = body.byteStream()
                val outputStream = FileOutputStream(tempZipFile)

                inputStream.use { input ->
                    outputStream.use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var bytesCopied = 0L
                        var read: Int
                        while (input.read(buffer).also { read = it } >= 0) {
                            output.write(buffer, 0, read)
                            bytesCopied += read
                            if (contentLength > 0) {
                                val progress = 0.25f + (bytesCopied.toFloat() / contentLength) * 0.45f
                                onPhase("下载进度: ${bytesCopied / 1024} KB / ${contentLength / 1024} KB", progress)
                            }
                        }
                    }
                }
            }

            // 4. 解压 ZIP 到 baseDir
            onPhase("正在解压动图逐帧文件...", 0.75f)
            fs.extractZipSafely(tempZipFile.absolutePath, baseDirStr)

            // 5. 持久化 metadata.json
            metaFile.writeText(json.encodeToString(UgoiraMetadataDto.serializer(), metadataDto))
        } catch (t: Throwable) {
            tempZipFile.delete()
            throw t
        } finally {
            if (tempZipFile.exists()) tempZipFile.delete()
        }

        onPhase("动图加载完成", 1.0f)
        return@withContext UgoiraSourceInfo(
            illustId = illustId,
            baseDir = baseDirStr,
            zipUrl = meta.zipUrl,
            mimeType = "image/jpeg",
            frames = meta.frames
        )
    }
}
