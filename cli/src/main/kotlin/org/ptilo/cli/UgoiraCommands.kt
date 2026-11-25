package org.ptilo.cli

import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.requireObject
import com.github.ajalt.clikt.parameters.arguments.argument
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.types.int
import com.github.ajalt.clikt.parameters.types.long
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import okhttp3.Request
import org.ptilo.core.application.exportUgoira
import org.ptilo.core.application.getUgoiraMetadata
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.FileOutputInfo
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.UgoiraFrame
import org.ptilo.core.domain.defaultPlatformFileSystem
import org.ptilo.core.domain.media.UgoiraFrameScheduler
import org.ptilo.infrastructure.network.PixivNetworkFactory
import org.ptilo.infrastructure.network.PixivUgoiraMetadataLoader
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO

@Serializable
data class UgoiraVerifyStage(
    val name: String,
    val ok: Boolean,
    val durationMs: Long,
    val detail: String
)

@Serializable
data class UgoiraVerifyReport(
    val illustId: Long,
    val title: String = "",
    val artworkType: String = "",
    val isUgoira: Boolean = false,
    val zipUrl: String = "",
    val cacheDir: String = "",
    val frameCount: Int = 0,
    val validFrameFiles: Int = 0,
    val decodedSampleCount: Int = 0,
    val decodedWidth: Int = 0,
    val decodedHeight: Int = 0,
    val totalDurationMs: Long = 0L,
    val schedulerDistinctFrames: Int = 0,
    val allPassed: Boolean = false,
    val stages: List<UgoiraVerifyStage> = emptyList()
)

class UgoiraCommand : CliktCommand(name = "ugoira") {
    override fun help(context: Context) = "Pixiv Ugoira 动图管理、导出与全链路验证"
    override fun run() = Unit
}

class UgoiraExportCommand : CliktCommand(name = "export") {
    override fun help(context: Context) = "下载并导出动图为动态 GIF 或原始帧 ZIP 包"
    private val rt by requireObject<CliRuntime>()
    private val illustId by argument(help = "动图插画 ID").long()
    private val format by option("--format", help = "导出格式: gif, zip 或 webp").default("")
    private val outputDir by option("--output", "-o", help = "输出保存目录")

    override fun run() = runBlocking {
        val resp = rt.pixiv.exportUgoira(illustId, format, outputDir)
        rt.emit(resp, FileOutputInfo.serializer()) { file ->
            "已导出动图: ${file.path} (${file.format}, ${file.sizeBytes} bytes)"
        }
    }
}

class UgoiraVerifyCommand : CliktCommand(name = "verify") {
    override fun help(context: Context) = "端到端验证动图识别、元数据拉取、ZIP 下载解压、真实帧解码与时间轴播放调度"
    private val rt by requireObject<CliRuntime>()
    private val illustId by argument(help = "动图插画 ID").long()
    private val noCache by option("--no-cache", help = "忽略并清理已有本地帧缓存，强制重新下载解压").flag(default = false)
    private val sampleFrames by option("--sample-frames", help = "抽样真解码验证的帧数（默认 5）").int().default(5)

    override fun run() = runBlocking {
        if (illustId <= 0L) {
            rt.emit(
                PtiloResponse.failure<UgoiraVerifyReport>(ErrorCode.INVALID_ARGUMENT, "illustId 必须为正整数"),
                UgoiraVerifyReport.serializer()
            ) { "" }
            return@runBlocking
        }
        if (sampleFrames < 1 || sampleFrames > 60) {
            rt.emit(
                PtiloResponse.failure<UgoiraVerifyReport>(ErrorCode.INVALID_ARGUMENT, "--sample-frames 取值范围须在 1..60"),
                UgoiraVerifyReport.serializer()
            ) { "" }
            return@runBlocking
        }

        val stages = mutableListOf<UgoiraVerifyStage>()
        val settings: PtiloSettings = rt.pixiv.settingsRepository.load()
        val fs = defaultPlatformFileSystem()
        val cacheDirPath = fs.ensureDirectory(fs.defaultUgoiraDir(illustId))
        val cacheDir = File(cacheDirPath)

        // Stage 1: 作品详情与 isUgoira 识别
        var title = ""
        var artworkType = ""
        var isUgoira = false
        val tDetail = System.nanoTime()
        val detailResp = runCatching { rt.pixiv.getIllustrationDetail(illustId) }.getOrNull()
        val detailMs = (System.nanoTime() - tDetail) / 1_000_000L
        if (detailResp?.ok == true && detailResp.data != null) {
            val summary = detailResp.data!!.summary
            title = summary.title
            artworkType = summary.type
            isUgoira = summary.isUgoira
            stages += UgoiraVerifyStage(
                name = "detail_type",
                ok = isUgoira,
                durationMs = detailMs,
                detail = "title=\"$title\", type=$artworkType, isUgoira=$isUgoira"
            )
        } else {
            stages += UgoiraVerifyStage(
                name = "detail_type",
                ok = false,
                durationMs = detailMs,
                detail = detailResp?.error?.message ?: "获取详情失败（继续尝试拉取动图元数据）"
            )
        }

        // Stage 2: 动图元数据拉取（优先已登录 App API，回退 Web Ajax）
        val tMeta = System.nanoTime()
        val metaResp = rt.pixiv.getUgoiraMetadata(illustId)
        val meta = metaResp.data ?: runCatching {
            val fallback = PixivUgoiraMetadataLoader.fetch(settings, illustId)
            org.ptilo.core.contracts.UgoiraMetadataDto(
                zipUrl = fallback.zipUrl,
                frames = fallback.frames.map { org.ptilo.core.contracts.UgoiraFrameDto(it.file, it.delay) }
            )
        }.getOrNull()
        val metaMs = (System.nanoTime() - tMeta) / 1_000_000L

        if (meta == null || meta.frames.isEmpty() || meta.zipUrl.isBlank()) {
            val reason = metaResp.error?.message ?: "动图元数据为空"
            stages += UgoiraVerifyStage("metadata", false, metaMs, reason)
            val report = UgoiraVerifyReport(
                illustId = illustId,
                title = title,
                artworkType = artworkType,
                isUgoira = isUgoira,
                cacheDir = cacheDirPath,
                allPassed = false,
                stages = stages
            )
            rt.emit(
                PtiloResponse.failure(ErrorCode.NETWORK_ERROR, "动图元数据验证失败: $reason"),
                UgoiraVerifyReport.serializer()
            ) { formatVerifyReport(report) }
            return@runBlocking
        }

        val frames = meta.frames.map { UgoiraFrame(it.file, it.delay) }
        val minDelay = frames.minOf { it.delay }
        val maxDelay = frames.maxOf { it.delay }
        stages += UgoiraVerifyStage(
            name = "metadata",
            ok = true,
            durationMs = metaMs,
            detail = "frames=${frames.size}, delay=${minDelay}..${maxDelay}ms, zipUrl=${meta.zipUrl}"
        )

        // Stage 3 & 4: 下载 ZIP 并解压校验帧文件
        if (noCache && cacheDir.exists()) {
            cacheDir.deleteRecursively()
            cacheDir.mkdirs()
        }
        val alreadyCached = !noCache && frames.all { f ->
            val file = File(cacheDir, f.file)
            file.isFile && file.length() > 0L
        }

        if (alreadyCached) {
            stages += UgoiraVerifyStage("download_zip", true, 0L, "命中本地非空缓存 (${frames.size} 帧)")
            stages += UgoiraVerifyStage("extract_zip", true, 0L, "已跳过解压，全部帧文件完整")
        } else {
            val tDl = System.nanoTime()
            val tempZip = File(cacheDir, "verify_${illustId}_tmp.zip")
            val dlError = withContext(Dispatchers.IO) {
                runCatching {
                    val client = PixivNetworkFactory.createImageClient(settings)
                        .newBuilder()
                        .readTimeout(120L, TimeUnit.SECONDS)
                        .build()
                    val req = Request.Builder()
                        .url(meta.zipUrl)
                        .header("Referer", "https://app-api.pixiv.net/")
                        .header("Accept-Encoding", "identity")
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) error("HTTP ${resp.code}")
                        val body = resp.body ?: error("响应体为空")
                        body.byteStream().use { input ->
                            FileOutputStream(tempZip).use { output -> input.copyTo(output) }
                        }
                    }
                    if (!tempZip.isFile || tempZip.length() == 0L) error("下载的 ZIP 为空文件")
                }.exceptionOrNull()
            }
            val dlMs = (System.nanoTime() - tDl) / 1_000_000L
            if (dlError != null) {
                tempZip.delete()
                stages += UgoiraVerifyStage("download_zip", false, dlMs, dlError.message ?: dlError.javaClass.simpleName)
                val report = UgoiraVerifyReport(
                    illustId = illustId, title = title, artworkType = artworkType, isUgoira = isUgoira,
                    zipUrl = meta.zipUrl, cacheDir = cacheDirPath, frameCount = frames.size,
                    allPassed = false, stages = stages
                )
                rt.emit(
                    PtiloResponse.failure(ErrorCode.NETWORK_ERROR, "ZIP 下载失败: ${dlError.message}"),
                    UgoiraVerifyReport.serializer()
                ) { formatVerifyReport(report) }
                return@runBlocking
            }
            stages += UgoiraVerifyStage("download_zip", true, dlMs, "${tempZip.length()} bytes")

            val tExt = System.nanoTime()
            val extractErr = withContext(Dispatchers.IO) {
                runCatching { fs.extractZipSafely(tempZip.absolutePath, cacheDirPath) }.exceptionOrNull()
            }
            tempZip.delete()
            val extMs = (System.nanoTime() - tExt) / 1_000_000L
            if (extractErr != null) {
                stages += UgoiraVerifyStage("extract_zip", false, extMs, extractErr.message ?: "解压失败")
                val report = UgoiraVerifyReport(
                    illustId = illustId, title = title, artworkType = artworkType, isUgoira = isUgoira,
                    zipUrl = meta.zipUrl, cacheDir = cacheDirPath, frameCount = frames.size,
                    allPassed = false, stages = stages
                )
                rt.emit(
                    PtiloResponse.failure(ErrorCode.IO_ERROR, "ZIP 解压失败: ${extractErr.message}"),
                    UgoiraVerifyReport.serializer()
                ) { formatVerifyReport(report) }
                return@runBlocking
            }
            stages += UgoiraVerifyStage("extract_zip", true, extMs, "解压完成 -> $cacheDirPath")
        }

        val validFiles = frames.map { File(cacheDir, it.file) }.filter { it.isFile && it.length() > 0L }
        val filesOk = validFiles.size == frames.size
        stages += UgoiraVerifyStage(
            name = "frame_files",
            ok = filesOk,
            durationMs = 0L,
            detail = "valid=${validFiles.size}/${frames.size}"
        )

        // Stage 5: 真实图像解码抽样校验 + Shaft 绝对时间轴调度验证
        val tDec = System.nanoTime()
        val sampleIndices = buildSampleIndices(frames.size, sampleFrames)
        var decodedCount = 0
        var decodedW = 0
        var decodedH = 0
        val decodeErrors = mutableListOf<String>()
        withContext(Dispatchers.IO) {
            for (idx in sampleIndices) {
                val f = File(cacheDir, frames[idx].file)
                val img = runCatching { ImageIO.read(f) }.getOrNull()
                if (img != null && img.width > 0 && img.height > 0) {
                    decodedCount++
                    if (decodedW == 0) {
                        decodedW = img.width
                        decodedH = img.height
                    }
                } else {
                    decodeErrors += frames[idx].file
                }
            }
        }
        val decMs = (System.nanoTime() - tDec) / 1_000_000L
        val decodeOk = decodedCount == sampleIndices.size && decodedW > 0 && decodedH > 0
        stages += UgoiraVerifyStage(
            name = "decode_frames",
            ok = decodeOk,
            durationMs = decMs,
            detail = if (decodeOk) {
                "decoded=$decodedCount/${sampleIndices.size} (${decodedW}x${decodedH})"
            } else {
                "decoded=$decodedCount/${sampleIndices.size}, failed=${decodeErrors.joinToString(",")}"
            }
        )

        val scheduler = UgoiraFrameScheduler(frames)
        val probeTimes = listOf(
            0L,
            (frames.first().delay.coerceAtLeast(10) + 1).toLong(),
            scheduler.totalDurationMs / 2L,
            (scheduler.totalDurationMs - 1L).coerceAtLeast(0L),
            scheduler.totalDurationMs + (frames.first().delay.coerceAtLeast(10) + 1).toLong()
        )
        val visited = probeTimes.map { scheduler.frameIndexAt(it, isLooping = true) }
        val distinctVisited = visited.toSet().size
        val schedulerOk = if (frames.size >= 2) {
            distinctVisited >= 2 && visited.first() == 0 && visited.last() == visited[1]
        } else {
            frames.size == 1 && visited.all { it == 0 }
        }
        stages += UgoiraVerifyStage(
            name = "timeline_scheduler",
            ok = schedulerOk,
            durationMs = 0L,
            detail = "totalDurationMs=${scheduler.totalDurationMs}, visited=$visited (distinct=$distinctVisited)"
        )

        val allPassed = filesOk && decodeOk && schedulerOk
        val report = UgoiraVerifyReport(
            illustId = illustId,
            title = title,
            artworkType = artworkType,
            isUgoira = isUgoira || frames.isNotEmpty(),
            zipUrl = meta.zipUrl,
            cacheDir = cacheDirPath,
            frameCount = frames.size,
            validFrameFiles = validFiles.size,
            decodedSampleCount = decodedCount,
            decodedWidth = decodedW,
            decodedHeight = decodedH,
            totalDurationMs = scheduler.totalDurationMs,
            schedulerDistinctFrames = distinctVisited,
            allPassed = allPassed,
            stages = stages
        )

        val response = if (allPassed) {
            PtiloResponse.success(report)
        } else {
            PtiloResponse(
                ok = false,
                data = report,
                error = org.ptilo.core.contracts.PtiloError(
                    code = ErrorCode.INTERNAL_ERROR,
                    message = "动图全链路验证存在失败阶段，请查看 stages 详情"
                )
            )
        }
        rt.emit(response, UgoiraVerifyReport.serializer()) { formatVerifyReport(it) }
    }

    private fun buildSampleIndices(total: Int, maxSamples: Int): List<Int> {
        if (total <= 0) return emptyList()
        if (total <= maxSamples) return (0 until total).toList()
        val result = linkedSetOf(0, 1.coerceAtMost(total - 1), total / 2, total - 1)
        val step = (total - 1).toDouble() / (maxSamples - 1).coerceAtLeast(1)
        var i = 0
        while (result.size < maxSamples && i < maxSamples) {
            result += (i * step).toInt().coerceIn(0, total - 1)
            i++
        }
        return result.sorted()
    }

    private fun formatVerifyReport(r: UgoiraVerifyReport): String = buildString {
        appendLine("Ugoira 验证 #${r.illustId} ${if (r.allPassed) "PASS" else "FAIL"}")
        if (r.title.isNotBlank()) appendLine("  作品: ${r.title} (type=${r.artworkType}, isUgoira=${r.isUgoira})")
        appendLine("  帧数: ${r.validFrameFiles}/${r.frameCount} 帧, 尺寸=${r.decodedWidth}x${r.decodedHeight}, 一圈=${r.totalDurationMs}ms")
        appendLine("  缓存: ${r.cacheDir}")
        r.stages.forEach { st ->
            val icon = if (st.ok) "[OK]" else "[FAIL]"
            appendLine("  $icon ${st.name} (${st.durationMs}ms): ${st.detail}")
        }
    }.trimEnd()
}
