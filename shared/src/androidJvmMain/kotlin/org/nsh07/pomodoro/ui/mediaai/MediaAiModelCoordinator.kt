package org.nsh07.pomodoro.ui.mediaai

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.nsh07.pomodoro.ui.PtiloAiEnhanceType
import org.nsh07.pomodoro.ui.PtiloCutoutModel
import org.nsh07.pomodoro.ui.PtiloSrModel
import org.ptilo.mediaai.models.ComicTextDetectorModel
import org.ptilo.mediaai.models.DownloadableModel
import org.ptilo.mediaai.models.MangaOcrModel
import org.ptilo.mediaai.models.RembgModel
import org.ptilo.mediaai.models.RifeModel
import org.ptilo.mediaai.models.TranslationModel
import org.ptilo.mediaai.models.UpscaleModel
import org.ptilo.mediaai.models.download.ModelDownloadManager
import java.io.File
import java.util.concurrent.ConcurrentHashMap

expect fun resolvePlatformMediaAiModelBaseDir(): File

expect fun resolvePlatformMediaAiBinDir(): File?

expect fun syncPlatformMediaAiGithubProxy(prefix: String)

enum class MediaAiModelPhase {
    NOT_INSTALLED,
    BUNDLED_UNAVAILABLE,
    DOWNLOADING,
    EXTRACTING,
    READY,
    FAILED
}

data class MediaAiModelItemState(
    val model: DownloadableModel,
    val phase: MediaAiModelPhase,
    val progress: Float = 0f,
    val bytesRead: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSec: Double = 0.0,
    val installedSizeBytes: Long = 0L,
    val errorMessage: String? = null
) {
    val isReady: Boolean get() = phase == MediaAiModelPhase.READY
    val isBusy: Boolean get() = phase == MediaAiModelPhase.DOWNLOADING || phase == MediaAiModelPhase.EXTRACTING
}

data class MediaAiFeatureModelCheck(
    val featureTitle: String,
    val requiredModels: List<DownloadableModel>,
    val missingDownloadable: List<DownloadableModel>,
    val missingBundledOnly: List<DownloadableModel>
) {
    val isAllReady: Boolean get() = missingDownloadable.isEmpty() && missingBundledOnly.isEmpty()
    val hasDownloadableMissing: Boolean get() = missingDownloadable.isNotEmpty()
    val hasBundledOnlyMissing: Boolean get() = missingBundledOnly.isNotEmpty()

    val missingSizeSummary: String
        get() {
            val totalMb = missingDownloadable.sumOf { parseSizeLabelMb(it.sizeLabel) }
            return if (totalMb > 0) "约 ${totalMb}MB" else missingDownloadable.joinToString(" + ") { it.sizeLabel }
        }
}

/**
 * 跨平台 MediaAI 端侧模型状态与下载协调中心（桌面端 + Android 移动端共享）。
 * 所有目录模型均支持在线按需下载（含多文件直链模型与 Release ZIP 模型包）。
 */
object MediaAiModelCoordinator {

    private val upstreamRepoBase: String? by lazy {
        RifeModel.RIFE_V4_6.downloadUrl
            ?.substringBefore("/releases/download/")
            ?.takeIf { it.startsWith("https://") }
    }

    val githubMirrorPresets: List<Pair<String, String>> = listOf(
        "" to "直连 GitHub",
        "https://gh-proxy.com" to "gh-proxy 加速",
        "https://ghfast.top" to "ghfast 加速"
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val _githubProxyPrefix = MutableStateFlow("")
    val githubProxyPrefix: StateFlow<String> = _githubProxyPrefix.asStateFlow()

    private val _modelStates = MutableStateFlow<Map<String, MediaAiModelItemState>>(emptyMap())
    val modelStates: StateFlow<Map<String, MediaAiModelItemState>> = _modelStates.asStateFlow()

    fun setGithubProxyPrefix(prefix: String) {
        val normalized = prefix.trim().trimEnd('/')
        _githubProxyPrefix.value = normalized
        syncPlatformMediaAiGithubProxy(normalized)
    }

    fun wrapUrlWithProxy(rawUrl: String, prefix: String = _githubProxyPrefix.value): String {
        val cleanPrefix = prefix.trim().trimEnd('/')
        if (cleanPrefix.isEmpty()) return rawUrl
        if (rawUrl.startsWith(cleanPrefix)) return rawUrl
        return "$cleanPrefix/$rawUrl"
    }

    /**
     * 解析模型实际可下载文件列表：优先使用模型自带的 downloadUrl / downloadFileUrls，
     * 对原本随包内置的模型（Real-ESRGAN / Real-CUGAN / U2Net-P）自动派生上游文件直链，确保全端可在线下载。
     */
    fun resolveDownloadableModel(model: DownloadableModel): DownloadableModel {
        if (!model.downloadUrl.isNullOrBlank() || model.downloadFileUrls.isNotEmpty()) return model
        val repoBase = upstreamRepoBase ?: return model
        val derivedFileUrls = model.modelFiles.associateWith { fileName ->
            "$repoBase/raw/classic/app/src/main/assets/models/${model.assetDir}/$fileName"
        }
        if (derivedFileUrls.isEmpty()) return model
        return object : DownloadableModel by model {
            override val downloadFileUrls: Map<String, String> = derivedFileUrls
            override val isDownloadable: Boolean = true
        }
    }

    fun isModelDownloadable(model: DownloadableModel): Boolean {
        val resolved = resolveDownloadableModel(model)
        return !resolved.downloadUrl.isNullOrBlank() || resolved.downloadFileUrls.isNotEmpty()
    }

    fun refreshAll(baseDir: File = resolvePlatformMediaAiModelBaseDir()) {
        val existing = _modelStates.value
        val next = LinkedHashMap<String, MediaAiModelItemState>()
        for (model in ModelDownloadManager.allCatalogModels) {
            val prev = existing[model.id]
            if (prev != null && prev.isBusy && activeJobs[model.id]?.isActive == true) {
                next[model.id] = prev
            } else {
                next[model.id] = buildStaticState(baseDir, model)
            }
        }
        _modelStates.value = next
    }

    fun requiredModelsForEnhance(
        type: PtiloAiEnhanceType,
        srModel: PtiloSrModel,
        cutoutModel: PtiloCutoutModel
    ): Pair<String, List<DownloadableModel>> {
        return when (type) {
            PtiloAiEnhanceType.SUPER_RESOLUTION -> when (srModel) {
                PtiloSrModel.RIFE_INTERPOLATION -> "RIFE 动图补帧" to listOf(RifeModel.RIFE_V4_6)
                PtiloSrModel.REAL_ESRGAN_ANIME, PtiloSrModel.REAL_ESRGAN_GENERAL ->
                    "超分辨率 (${UpscaleModel.REAL_ESRGAN.displayName})" to listOf(UpscaleModel.REAL_ESRGAN)
                PtiloSrModel.WAIFU2X_CUNET ->
                    "超分辨率 (${UpscaleModel.REAL_CUGAN.displayName})" to listOf(UpscaleModel.REAL_CUGAN)
            }
            PtiloAiEnhanceType.SMART_CUTOUT -> when (cutoutModel) {
                PtiloCutoutModel.U2NETP -> "智能抠图 (U2Net-P)" to listOf(RembgModel.U2NETP)
                PtiloCutoutModel.ISNET_ANIME -> "智能抠图 (ISNet-Anime)" to listOf(RembgModel.ISNET_ANIME)
            }
            PtiloAiEnhanceType.MANGA_TRANSLATION -> "离线漫画汉化套件" to listOf(
                ComicTextDetectorModel.CTD_BASE,
                MangaOcrModel.MANGA_OCR_BASE,
                TranslationModel.OPUS_MT_JA_ZH
            )
        }
    }

    fun checkEnhanceRequirement(
        type: PtiloAiEnhanceType,
        srModel: PtiloSrModel,
        cutoutModel: PtiloCutoutModel,
        baseDir: File = resolvePlatformMediaAiModelBaseDir()
    ): MediaAiFeatureModelCheck {
        val (title, models) = requiredModelsForEnhance(type, srModel, cutoutModel)
        return evaluateRequirement(title, models, baseDir)
    }

    fun checkMangaOfflineRequirement(
        baseDir: File = resolvePlatformMediaAiModelBaseDir()
    ): MediaAiFeatureModelCheck {
        return evaluateRequirement(
            featureTitle = "离线漫画汉化模型包",
            models = listOf(
                ComicTextDetectorModel.CTD_BASE,
                MangaOcrModel.MANGA_OCR_BASE,
                TranslationModel.OPUS_MT_JA_ZH
            ),
            baseDir = baseDir
        )
    }

    fun checkRifeRequirement(
        baseDir: File = resolvePlatformMediaAiModelBaseDir()
    ): MediaAiFeatureModelCheck {
        return evaluateRequirement(
            featureTitle = "RIFE v4.6 动图补帧",
            models = listOf(RifeModel.RIFE_V4_6),
            baseDir = baseDir
        )
    }

    fun evaluateRequirement(
        featureTitle: String,
        models: List<DownloadableModel>,
        baseDir: File = resolvePlatformMediaAiModelBaseDir()
    ): MediaAiFeatureModelCheck {
        val missingDownloadable = mutableListOf<DownloadableModel>()
        val missingBundledOnly = mutableListOf<DownloadableModel>()
        for (model in models) {
            if (!ModelDownloadManager.isModelReady(baseDir, model)) {
                if (isModelDownloadable(model)) {
                    missingDownloadable.add(model)
                } else {
                    missingBundledOnly.add(model)
                }
            }
        }
        return MediaAiFeatureModelCheck(
            featureTitle = featureTitle,
            requiredModels = models,
            missingDownloadable = missingDownloadable,
            missingBundledOnly = missingBundledOnly
        )
    }

    fun startDownload(
        model: DownloadableModel,
        baseDir: File = resolvePlatformMediaAiModelBaseDir()
    ): Job {
        activeJobs[model.id]?.takeIf { it.isActive }?.let { return it }
        val job = scope.launch {
            executeSingleDownload(model, baseDir)
        }
        activeJobs[model.id] = job
        return job
    }

    suspend fun downloadModelsSequentially(
        models: List<DownloadableModel>,
        baseDir: File = resolvePlatformMediaAiModelBaseDir()
    ): Boolean {
        for (model in models) {
            if (ModelDownloadManager.isModelReady(baseDir, model)) {
                updateModelState(buildStaticState(baseDir, model))
                continue
            }
            if (!isModelDownloadable(model)) return false
            val ok = executeSingleDownload(model, baseDir)
            if (!ok) return false
        }
        return true
    }

    fun cancelDownload(
        modelId: String,
        baseDir: File = resolvePlatformMediaAiModelBaseDir()
    ) {
        activeJobs.remove(modelId)?.cancel()
        val model = ModelDownloadManager.allCatalogModels.find { it.id == modelId } ?: return
        updateModelState(buildStaticState(baseDir, model))
    }

    fun cancelAllDownloads(baseDir: File = resolvePlatformMediaAiModelBaseDir()) {
        val ids = activeJobs.keys.toList()
        ids.forEach { cancelDownload(it, baseDir) }
    }

    fun deleteModel(
        model: DownloadableModel,
        baseDir: File = resolvePlatformMediaAiModelBaseDir()
    ) {
        activeJobs.remove(model.id)?.cancel()
        ModelDownloadManager.deleteModel(baseDir, model)
        updateModelState(buildStaticState(baseDir, model))
    }

    private suspend fun executeSingleDownload(
        model: DownloadableModel,
        baseDir: File
    ): Boolean {
        if (ModelDownloadManager.isModelReady(baseDir, model)) {
            updateModelState(buildStaticState(baseDir, model))
            return true
        }
        val effectiveModel = resolveDownloadableModel(model)
        if (!effectiveModel.isDownloadable) {
            updateModelState(
                MediaAiModelItemState(
                    model = model,
                    phase = MediaAiModelPhase.BUNDLED_UNAVAILABLE,
                    errorMessage = "该模型暂未配置在线下载地址"
                )
            )
            return false
        }

        updateModelState(
            MediaAiModelItemState(
                model = model,
                phase = MediaAiModelPhase.DOWNLOADING,
                progress = 0f
            )
        )

        var lastSpeedTime = System.currentTimeMillis()
        var lastBytes = 0L
        var smoothedSpeed = 0.0
        var lastEmitTime = 0L

        return try {
            val result = ModelDownloadManager.downloadAndExtract(
                baseDir = baseDir,
                model = effectiveModel,
                urlTransformer = { raw -> wrapUrlWithProxy(raw) },
                onProgress = { tp ->
                    val now = System.currentTimeMillis()
                    val isExtracting = tp.stage.startsWith("Extracting", ignoreCase = true)
                    if (!isExtracting && now - lastEmitTime < 150 && tp.percentage < 0.99f) {
                        return@downloadAndExtract
                    }
                    lastEmitTime = now

                    val bytesRead = tp.current.toLong().coerceAtLeast(0L)
                    val totalBytes = tp.total.toLong().coerceAtLeast(0L)
                    val elapsed = now - lastSpeedTime
                    if (!isExtracting && elapsed >= 400 && bytesRead >= lastBytes) {
                        val instant = (bytesRead - lastBytes).toDouble() / elapsed * 1000.0
                        smoothedSpeed = if (smoothedSpeed == 0.0) instant else smoothedSpeed * 0.3 + instant * 0.7
                        lastSpeedTime = now
                        lastBytes = bytesRead
                    }

                    updateModelState(
                        MediaAiModelItemState(
                            model = model,
                            phase = if (isExtracting) MediaAiModelPhase.EXTRACTING else MediaAiModelPhase.DOWNLOADING,
                            progress = if (isExtracting) 1f else tp.percentage.coerceIn(0f, 1f),
                            bytesRead = bytesRead,
                            totalBytes = totalBytes,
                            speedBytesPerSec = if (isExtracting) 0.0 else smoothedSpeed
                        )
                    )
                }
            )

            result.fold(
                onSuccess = {
                    updateModelState(buildStaticState(baseDir, model))
                    true
                },
                onFailure = { err ->
                    updateModelState(
                        MediaAiModelItemState(
                            model = model,
                            phase = MediaAiModelPhase.FAILED,
                            errorMessage = err.message ?: "下载失败，请检查网络或切换镜像源"
                        )
                    )
                    false
                }
            )
        } catch (ce: CancellationException) {
            updateModelState(buildStaticState(baseDir, model))
            throw ce
        } finally {
            activeJobs.remove(model.id)
        }
    }

    private fun buildStaticState(baseDir: File, model: DownloadableModel): MediaAiModelItemState {
        val ready = ModelDownloadManager.isModelReady(baseDir, model)
        return when {
            ready -> MediaAiModelItemState(
                model = model,
                phase = MediaAiModelPhase.READY,
                progress = 1f,
                installedSizeBytes = ModelDownloadManager.getInstalledSizeBytes(baseDir, model)
            )
            !isModelDownloadable(model) -> MediaAiModelItemState(
                model = model,
                phase = MediaAiModelPhase.BUNDLED_UNAVAILABLE
            )
            else -> MediaAiModelItemState(
                model = model,
                phase = MediaAiModelPhase.NOT_INSTALLED
            )
        }
    }

    private fun updateModelState(state: MediaAiModelItemState) {
        _modelStates.update { current -> current + (state.model.id to state) }
    }
}

fun formatMediaAiBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / 1_048_576.0
    return if (mb >= 1.0) String.format("%.1f MB", mb) else String.format("%.0f KB", bytes / 1024.0)
}

fun formatMediaAiSpeed(bytesPerSec: Double): String {
    if (bytesPerSec <= 0.0) return ""
    return if (bytesPerSec >= 1_048_576.0) {
        String.format("%.1f MB/s", bytesPerSec / 1_048_576.0)
    } else {
        String.format("%.0f KB/s", bytesPerSec / 1024.0)
    }
}

private fun parseSizeLabelMb(sizeLabel: String): Int {
    val digits = sizeLabel.filter { it.isDigit() }
    return digits.toIntOrNull() ?: 0
}
