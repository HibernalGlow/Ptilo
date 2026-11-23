package org.nsh07.pomodoro.ui.ugoira

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import org.ptilo.core.contracts.UgoiraFrameDto
import org.ptilo.core.contracts.UgoiraMetadataDto
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.UgoiraFrame
import org.ptilo.core.domain.defaultPlatformFileSystem
import org.ptilo.infrastructure.network.PixivNetworkFactory
import java.io.File
import java.io.FileOutputStream

/**
 * Ugoira 动图源加载与缓存解析器（支持 Android 与 JVM 桌面端）。
 *
 * 遵循三层缓存策略：
 * 1. 优先命中本地磁盘缓存（metadata.json + 全部解压帧已就绪）。
 * 2. 远端获取：通过 ApiClient 获取元数据，通过 ImageClient 流式下载 ZIP，解压至磁盘并保存 metadata.json。
 * 3. 避免一次性全帧解码，返回轻量级的 [UgoiraSourceInfo]，由上层 [UgoiraBoundedDecoder] 按需解码。
 */
object UgoiraSourceLoader {

    suspend fun resolveSource(
        illustId: Long,
        settings: PtiloSettings,
        fs: PlatformFileSystem = defaultPlatformFileSystem(),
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

        // 2. 本地无缓存，向 Pixiv App API 请求 v1/ugoira/metadata
        onPhase("正在获取 Pixiv 动图元数据...", 0.15f)
        val apiClient = PixivNetworkFactory.createApiClient(settings)
        val metaUrl = "https://app-api.pixiv.net/v1/ugoira/metadata?illust_id=$illustId"
        val metaReq = Request.Builder().url(metaUrl).get().build()

        val metaJsonString = apiClient.newCall(metaReq).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw java.io.IOException("获取动图元数据失败 (HTTP ${resp.code})")
            }
            resp.body?.string().orEmpty()
        }

        val rootObj = json.parseToJsonElement(metaJsonString).jsonObject
        val metaObj = rootObj["ugoira_metadata"]?.jsonObject
            ?: throw java.io.IOException("返回结果中无 ugoira_metadata 节点")

        val zipUrls = metaObj["zip_urls"]?.jsonObject
        val zipUrl = zipUrls?.get("medium")?.jsonPrimitive?.content
            ?: zipUrls?.get("original")?.jsonPrimitive?.content
            ?: throw java.io.IOException("未找到 Ugoira zip 下载地址")

        val rawFrames = metaObj["frames"]?.jsonArray?.map { el ->
            val obj = el.jsonObject
            UgoiraFrameDto(
                file = obj["file"]?.jsonPrimitive?.content.orEmpty(),
                delay = obj["delay"]?.jsonPrimitive?.intOrNull ?: 100
            )
        } ?: emptyList()

        if (rawFrames.isEmpty()) {
            throw java.io.IOException("动图帧列表为空")
        }

        val metadataDto = UgoiraMetadataDto(zipUrl = zipUrl, frames = rawFrames)

        // 3. 流式下载 ZIP 逐帧压缩包
        onPhase("正在下载逐帧压缩包...", 0.25f)
        val imageClient = PixivNetworkFactory.createImageClient(settings)
        val zipReq = Request.Builder()
            .url(zipUrl)
            .header("Referer", "https://app-api.pixiv.net/")
            .build()

        val tempZipFile = File(baseDir, "frames.zip")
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
        tempZipFile.delete()

        // 5. 持久化 metadata.json
        metaFile.writeText(json.encodeToString(UgoiraMetadataDto.serializer(), metadataDto))

        onPhase("动图加载完成", 1.0f)
        return@withContext UgoiraSourceInfo(
            illustId = illustId,
            baseDir = baseDirStr,
            zipUrl = zipUrl,
            mimeType = "image/jpeg",
            frames = rawFrames.map { UgoiraFrame(it.file, it.delay) }
        )
    }
}
