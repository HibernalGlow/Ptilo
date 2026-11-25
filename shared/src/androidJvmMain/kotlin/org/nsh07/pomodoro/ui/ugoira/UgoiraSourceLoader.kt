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
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Ugoira 动图源加载与缓存解析器（支持 Android 与 JVM 桌面端）。
 *
 * 对齐 Shaft `UgoiraEngine` 的三层缓存与容灾策略：
 * 1. 本地磁盘缓存命中需校验每帧文件存在且非空（> 0 字节），防止残缺缓存永久卡死首帧。
 * 2. 远端获取：优先走 PixivGateway (App API 带 Token 与自动刷新)，容灾回退走 Web Ajax 免鉴权通道。
 * 3. 下载 ZIP 客户端放宽读超时至 120s（与 Shaft `ugoiraHttpClient` 一致），强制 `Accept-Encoding: identity`，
 *    解压后校验真实帧文件并原子落盘 `metadata.json`。
 */
object UgoiraSourceLoader {

    private const val ZIP_READ_TIMEOUT_SECONDS = 120L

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

        // 1. 本地缓存检查（必须校验每个帧文件存在且非空）
        if (metaFile.isFile) {
            onPhase("正在读取本地帧缓存...", 0.1f)
            val cachedMeta = runCatching {
                json.decodeFromString<UgoiraMetadataDto>(metaFile.readText())
            }.getOrNull()

            if (cachedMeta != null && cachedMeta.frames.isNotEmpty()) {
                val allCachedFilesValid = cachedMeta.frames.all { frame ->
                    val f = File(baseDir, frame.file)
                    f.isFile && f.length() > 0L
                }
                if (allCachedFilesValid) {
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

        // 2. 本地无有效缓存，获取 Pixiv 动图元数据（双通道：App API + Web Ajax 回退）
        onPhase("正在获取 Pixiv 动图元数据...", 0.15f)
        val gateway = pixivGateway
            ?: runCatching { KoinPlatformTools.defaultContext().getOrNull()?.getOrNull<PixivGateway>() }.getOrNull()

        var appApiError: Throwable? = null
        val meta = (if (gateway != null) {
            runCatching { gateway.getUgoiraMetadata(settings, illustId) }
                .onFailure { appApiError = it }
                .getOrNull()
        } else null) ?: runCatching {
            PixivUgoiraMetadataLoader.fetch(settings, illustId)
        }.getOrElse { webErr ->
            val appMsg = appApiError?.message?.let { "App API: $it; " }.orEmpty()
            throw IOException("获取动图元数据失败 (${appMsg}Web: ${webErr.message})", webErr)
        }

        if (meta.frames.isEmpty() || meta.zipUrl.isBlank()) {
            throw IOException("动图元数据为空或作品不包含动图帧")
        }

        // 3. 流式下载 ZIP 逐帧压缩包（放宽读超时至 120s，对齐 Shaft ugoiraHttpClient）
        onPhase("正在下载逐帧压缩包...", 0.25f)
        val imageClient = PixivNetworkFactory.createImageClient(settings)
            .newBuilder()
            .readTimeout(ZIP_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
        val zipReq = Request.Builder()
            .url(meta.zipUrl)
            .header("Referer", "https://app-api.pixiv.net/")
            .header("Accept-Encoding", "identity")
            .build()

        val tempZipFile = File(baseDir, "frames_${illustId}_tmp.zip")
        try {
            imageClient.newCall(zipReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("下载动图 Zip 失败 (HTTP ${resp.code})")
                }
                val body = resp.body ?: throw IOException("下载动图 Zip 内容为空")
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

            if (!tempZipFile.isFile || tempZipFile.length() == 0L) {
                throw IOException("下载的动图 Zip 文件为空")
            }

            // 4. 解压 ZIP 到 baseDir
            onPhase("正在解压动图逐帧文件...", 0.75f)
            fs.extractZipSafely(tempZipFile.absolutePath, baseDirStr)

            // 校验解压结果：若部分 metadata 帧名与解压文件名存在路径差异，按数字顺序回退匹配（对齐 Shaft sortedUgoiraFrames）
            val resolvedFrames = resolveExtractedFrames(baseDir, meta.frames)
            if (resolvedFrames.isEmpty()) {
                throw IOException("解压后未找到有效的动图帧文件")
            }

            val metadataDto = UgoiraMetadataDto(
                zipUrl = meta.zipUrl,
                frames = resolvedFrames.map { UgoiraFrameDto(it.file, it.delay) }
            )

            // 5. 原子持久化 metadata.json，防止写半截污染缓存
            val tmpMeta = File(baseDir, "metadata.json.tmp")
            tmpMeta.writeText(json.encodeToString(UgoiraMetadataDto.serializer(), metadataDto))
            if (!tmpMeta.renameTo(metaFile)) {
                metaFile.writeText(tmpMeta.readText())
                tmpMeta.delete()
            }

            onPhase("动图加载完成", 1.0f)
            return@withContext UgoiraSourceInfo(
                illustId = illustId,
                baseDir = baseDirStr,
                zipUrl = meta.zipUrl,
                mimeType = "image/jpeg",
                frames = resolvedFrames
            )
        } catch (t: Throwable) {
            tempZipFile.delete()
            throw t
        } finally {
            if (tempZipFile.exists()) tempZipFile.delete()
        }
    }

    private fun resolveExtractedFrames(baseDir: File, expected: List<UgoiraFrame>): List<UgoiraFrame> {
        val exactValid = expected.filter { frame ->
            val f = File(baseDir, frame.file)
            f.isFile && f.length() > 0L
        }
        if (exactValid.size == expected.size) return expected

        // 按文件名数字序扫描目录中的图像帧文件（对齐 Shaft sortedUgoiraFrames）
        val diskImages = baseDir.walkTopDown()
            .filter { f ->
                f.isFile && f.length() > 0L && (
                    f.extension.equals("jpg", true) ||
                        f.extension.equals("jpeg", true) ||
                        f.extension.equals("png", true) ||
                        f.extension.equals("webp", true)
                    )
            }
            .sortedBy { it.nameWithoutExtension.toIntOrNull() ?: Int.MAX_VALUE }
            .toList()
        if (diskImages.isEmpty()) return emptyList()

        return diskImages.mapIndexed { idx, file ->
            val relPath = file.relativeTo(baseDir).path.replace(File.separatorChar, '/')
            val delay = expected.getOrNull(idx)?.delay ?: expected.firstOrNull()?.delay ?: 60
            UgoiraFrame(file = relPath, delay = delay)
        }
    }

    /**
     * 解析或生成 Ugoira RIFE 补帧动图源。
     *
     * 遵循 Shaft 原生补帧缓存与回退策略：
     * 1. 独立变体缓存（`frames_${id}_rife`），不污染原速帧目录。
     * 2. 若补帧缓存已命中，直接返回补帧帧序列。
     * 3. 若未命中：
     *    - 调用 [rifeEngine] 校验是否值得补帧（worthInterpolating）。
     *    - 校验/拉取 RIFE 模型。
     *    - 执行 ProcessBuilder 补帧（含首尾闭环循环缝）。
     *    - 成功后落盘 `metadata.json` 并返回高帧率变体；异常/取消时安全删除临时文件并回落原速源。
     */
    suspend fun resolveRifeSource(
        originalSource: UgoiraSourceInfo,
        rifeEngine: UgoiraRifeEngine,
        fs: PlatformFileSystem = defaultPlatformFileSystem(),
        isActive: () -> Boolean = { true },
        onPhase: (phase: String, progress: Float) -> Unit
    ): UgoiraSourceInfo = withContext(Dispatchers.IO) {
        val illustId = originalSource.illustId
        val baseDirStr = fs.ensureDirectory(fs.defaultUgoiraDir(illustId))
        val rifeDirStr = "${baseDirStr}_rife"
        val rifeDir = File(rifeDirStr)
        val rifeMetaFile = File(rifeDir, "metadata.json")
        val json = Json { ignoreUnknownKeys = true }

        // 1. 检查已有的补帧缓存
        if (rifeMetaFile.isFile) {
            onPhase("正在读取 RIFE 补帧缓存...", 0.2f)
            val cached = runCatching {
                json.decodeFromString<UgoiraMetadataDto>(rifeMetaFile.readText())
            }.getOrNull()
            if (cached != null && cached.frames.isNotEmpty()) {
                val allExist = cached.frames.all {
                    val f = File(rifeDir, it.file)
                    f.isFile && f.length() > 0L
                }
                if (allExist) {
                    onPhase("RIFE 补帧缓存就绪", 1.0f)
                    return@withContext UgoiraSourceInfo(
                        illustId = illustId,
                        baseDir = rifeDirStr,
                        zipUrl = originalSource.zipUrl,
                        mimeType = originalSource.mimeType,
                        frames = cached.frames.map { UgoiraFrame(it.file, it.delay) }
                    )
                }
            }
        }

        // 2. 检查补帧价值与环境就绪状态
        val originalDelays = originalSource.frames.map { it.delay }
        if (!rifeEngine.worthInterpolating(originalDelays)) {
            onPhase("动图帧率已饱和或帧数超限，维持原速播放", 1.0f)
            return@withContext originalSource
        }

        // 3. 检查模型并在必要时下载
        if (!rifeEngine.isModelReady()) {
            onPhase("正在下载 RIFE v4.6 光流模型...", 0.1f)
            val downloaded = rifeEngine.downloadModel { read, total ->
                if (total > 0) {
                    val p = 0.1f + (read.toFloat() / total) * 0.4f
                    onPhase("下载模型: ${read / 1024} KB / ${total / 1024} KB", p)
                }
            }
            if (!downloaded || !rifeEngine.isModelReady()) {
                onPhase("模型下载未就绪，回落原始帧播放", 1.0f)
                return@withContext originalSource
            }
        }

        // 4. 执行 Shaft 原生补帧
        onPhase("正在执行 AI 补帧运算...", 0.5f)
        val workRoot = File(rifeDir.parentFile, "work_rife_${illustId}")
        workRoot.deleteRecursively()
        workRoot.mkdirs()

        try {
            val result = rifeEngine.interpolate(
                unzipFolder = File(originalSource.baseDir),
                delays = originalDelays,
                workRoot = workRoot,
                isActive = isActive,
                onProgress = { pct ->
                    val p = 0.5f + (pct / 100f) * 0.45f
                    onPhase("AI 补帧运算中 $pct%", p)
                }
            )

            if (result == null) {
                onPhase("补帧未完成或已取消，回落原速播放", 1.0f)
                return@withContext originalSource
            }

            // 5. 迁移生成帧至持久化目录
            rifeDir.deleteRecursively()
            rifeDir.mkdirs()

            val generatedFiles = result.framesDir.listFiles()?.filter { it.isFile }?.sortedBy { it.name } ?: emptyList()
            generatedFiles.forEach { f ->
                f.copyTo(File(rifeDir, f.name), overwrite = true)
            }

            val newFrames = result.delaysMs.mapIndexed { idx, delay ->
                val fName = generatedFiles.getOrNull(idx)?.name ?: "%08d.jpg".format(idx + 1)
                UgoiraFrame(fName, delay)
            }

            val rifeMetadataDto = UgoiraMetadataDto(
                zipUrl = originalSource.zipUrl,
                frames = newFrames.map { UgoiraFrameDto(it.file, it.delay) }
            )
            rifeMetaFile.writeText(json.encodeToString(UgoiraMetadataDto.serializer(), rifeMetadataDto))

            onPhase("AI 补帧完成，已切换为高帧率", 1.0f)
            return@withContext UgoiraSourceInfo(
                illustId = illustId,
                baseDir = rifeDirStr,
                zipUrl = originalSource.zipUrl,
                mimeType = originalSource.mimeType,
                frames = newFrames
            )
        } catch (t: Throwable) {
            rifeDir.deleteRecursively()
            onPhase("补帧异常，回落原速播放", 1.0f)
            return@withContext originalSource
        } finally {
            workRoot.deleteRecursively()
        }
    }
}
