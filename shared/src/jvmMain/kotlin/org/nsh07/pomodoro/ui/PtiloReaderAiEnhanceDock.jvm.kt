package org.nsh07.pomodoro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.mediaai.MediaAiFeatureModelCheck
import org.nsh07.pomodoro.ui.mediaai.MediaAiMissingModelPromptDialog
import org.nsh07.pomodoro.ui.mediaai.MediaAiModelCoordinator
import org.nsh07.pomodoro.ui.mediaai.MediaAiModelStatusBanner
import org.nsh07.pomodoro.ui.mediaai.resolveOriginalImageBytesForAi
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.infrastructure.sync.createDefaultSyncCredentialStore
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.folder
import java.awt.Desktop
import java.io.ByteArrayInputStream
import java.io.File
import javax.imageio.ImageIO

/**
 * Desktop 阅读器内联 AI 增强停靠栏（Material 3 Expressive）：
 * - 不再弹出遮挡主画布的居中覆盖弹窗，直接悬浮停靠在阅读器底部，保留主画布完全可见与可操作；
 * - 处理完成后自动写入 [PtiloAiEnhanceResultStore]，原地作用在当前阅读器画布上并激活顶部分屏对比胶囊。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
actual fun PtiloReaderAiEnhanceDock(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    previewBitmap: ImageBitmap?,
    pageIndex: Int,
    sourceImageUrl: String?,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    val processor = remember(settings) { PtiloMediaAiProcessor(settings) }
    val hasCloudTranslateKey = remember {
        runCatching { createDefaultSyncCredentialStore().load().aiTranslateApiKey.isNotBlank() }.getOrDefault(false)
    }

    var selectedType by remember { mutableStateOf(PtiloAiEnhanceType.SUPER_RESOLUTION) }
    var scaleFactor by remember { mutableIntStateOf(2) }
    var selectedSrModel by remember { mutableStateOf(PtiloSrModel.REAL_ESRGAN_ANIME) }
    var denoiseLevel by remember { mutableIntStateOf(1) }
    var selectedCutoutModel by remember { mutableStateOf(PtiloCutoutModel.ISNET_ANIME) }
    var targetLang by remember { mutableStateOf(PtiloMangaTargetLang.ZH_CN) }

    var isProcessing by remember { mutableStateOf(false) }
    var progressVal by remember { mutableFloatStateOf(0f) }
    var progressStatus by remember { mutableStateOf("") }
    var enhanceResult by remember(illust.id, pageIndex) { mutableStateOf<PtiloAiEnhanceResult?>(null) }
    var savedFilePath by remember(illust.id, pageIndex) { mutableStateOf<String?>(null) }
    var errorMessage by remember(illust.id, pageIndex) { mutableStateOf<String?>(null) }

    val modelStates by MediaAiModelCoordinator.modelStates.collectAsState()
    val githubProxyPrefix by MediaAiModelCoordinator.githubProxyPrefix.collectAsState()
    var pendingModelPromptCheck by remember { mutableStateOf<MediaAiFeatureModelCheck?>(null) }
    var isDownloadingPromptBatch by remember { mutableStateOf(false) }
    var promptBatchError by remember { mutableStateOf<String?>(null) }
    var promptDownloadJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(Unit) {
        MediaAiModelCoordinator.refreshAll()
    }

    val currentModelCheck = remember(selectedType, selectedSrModel, selectedCutoutModel, modelStates) {
        MediaAiModelCoordinator.checkEnhanceRequirement(
            type = selectedType,
            srModel = selectedSrModel,
            cutoutModel = selectedCutoutModel
        )
    }

    fun launchProcessing() {
        isProcessing = true
        errorMessage = null
        savedFilePath = null
        progressVal = 0.04f
        progressStatus = "正在准备高清原图..."

        coroutineScope.launch {
            try {
                val resolved = resolveOriginalImageBytesForAi(
                    illust = illust,
                    pageIndex = pageIndex,
                    sourceImageUrl = sourceImageUrl,
                    settings = settings,
                    onProgress = { phase, prog ->
                        progressStatus = phase
                        if (prog != null) progressVal = (prog * 0.15f).coerceIn(0.04f, 0.15f)
                    }
                )
                val finalSrc = resolved?.let {
                    withContext(Dispatchers.IO) {
                        runCatching { ImageIO.read(ByteArrayInputStream(it.bytes)) }.getOrNull()
                    }
                } ?: throw IllegalStateException("无法拉取当前页高清原图，请检查网络后重试")

                val origBmp = resolved.let { decodePtiloImageBitmap(it.bytes) } ?: previewBitmap

                val req = PtiloAiEnhanceRequest(
                    type = selectedType,
                    sourceImage = finalSrc,
                    scaleFactor = scaleFactor,
                    srModel = selectedSrModel,
                    denoiseLevel = denoiseLevel,
                    cutoutModel = selectedCutoutModel,
                    targetLang = targetLang
                )
                val res = processor.process(req) { phase, prog ->
                    progressStatus = phase
                    progressVal = (0.15f + prog * 0.85f).coerceIn(0.15f, 1f)
                }
                enhanceResult = res
                if (origBmp != null) {
                    PtiloAiEnhanceResultStore.put(
                        PtiloAiEnhancedPage(
                            illustId = illust.id,
                            pageIndex = pageIndex,
                            originalBitmap = origBmp,
                            enhancedBitmap = res.processedBitmap,
                            summary = res.summary,
                            type = selectedType,
                            createdAtMs = System.currentTimeMillis()
                        )
                    )
                }
                onShowMessage(res.summary)
            } catch (e: Exception) {
                errorMessage = e.message ?: "处理失败"
            } finally {
                isProcessing = false
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
        tonalElevation = 6.dp,
        shadowElevation = 12.dp,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 1. 顶部模式切换 + 收起按钮
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                PtiloConnectedTabGroup(
                    items = PtiloAiEnhanceType.entries,
                    selectedItem = selectedType,
                    label = { it.title },
                    onSelect = { type ->
                        if (!isProcessing) {
                            selectedType = type
                            errorMessage = null
                            savedFilePath = null
                        }
                    },
                    compact = true,
                    fillWidth = true,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalIconButton(
                    onClick = onDismiss,
                    enabled = !isProcessing,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(painterResource(Res.drawable.clear), contentDescription = "收起 AI 面板", modifier = Modifier.size(18.dp))
                }
            }

            // 2. 紧凑单行参数芯片条
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
            ) {
                when (selectedType) {
                    PtiloAiEnhanceType.SUPER_RESOLUTION -> {
                        listOf(2 to "2x", 4 to "4x").forEach { (sc, label) ->
                            FilterChip(
                                selected = scaleFactor == sc,
                                onClick = { scaleFactor = sc },
                                label = { Text(label, style = typography.labelSmall) },
                                enabled = !isProcessing,
                                shape = CircleShape
                            )
                        }
                        listOf(0 to "无降噪", 1 to "低降噪", 2 to "中降噪", 3 to "强降噪").forEach { (lvl, label) ->
                            FilterChip(
                                selected = denoiseLevel == lvl,
                                onClick = { denoiseLevel = lvl },
                                label = { Text(label, style = typography.labelSmall) },
                                enabled = !isProcessing,
                                shape = CircleShape
                            )
                        }
                        PtiloSrModel.entries.forEach { model ->
                            FilterChip(
                                selected = selectedSrModel == model,
                                onClick = { selectedSrModel = model },
                                label = { Text(model.displayName, style = typography.labelSmall) },
                                enabled = !isProcessing,
                                shape = CircleShape
                            )
                        }
                    }
                    PtiloAiEnhanceType.MANGA_TRANSLATION -> {
                        PtiloMangaTargetLang.entries.forEach { lang ->
                            FilterChip(
                                selected = targetLang == lang,
                                onClick = { targetLang = lang },
                                label = { Text(lang.displayName, style = typography.labelSmall) },
                                enabled = !isProcessing,
                                shape = CircleShape
                            )
                        }
                    }
                    PtiloAiEnhanceType.SMART_CUTOUT -> {
                        PtiloCutoutModel.entries.forEach { model ->
                            FilterChip(
                                selected = selectedCutoutModel == model,
                                onClick = { selectedCutoutModel = model },
                                label = { Text("${model.displayName} (${model.sizeLabel})", style = typography.labelSmall) },
                                enabled = !isProcessing,
                                shape = CircleShape
                            )
                        }
                    }
                }
            }

            if (!currentModelCheck.isAllReady) {
                MediaAiModelStatusBanner(
                    check = currentModelCheck,
                    modelStates = modelStates,
                    onDownloadMissing = {
                        promptBatchError = null
                        pendingModelPromptCheck = currentModelCheck
                    },
                    onCancelDownload = { modelId ->
                        MediaAiModelCoordinator.cancelDownload(modelId)
                    }
                )
            }

            if (isProcessing) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinearProgressIndicator(
                        progress = { progressVal },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = progressStatus.ifBlank { "正在处理当前页..." },
                        style = typography.labelSmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage!!,
                    style = typography.bodySmall,
                    color = colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                val res = enhanceResult
                Text(
                    text = if (res != null) "已应用到画布 · ${res.durationMs}ms" else "直接作用在当前阅读页（支持分屏对比）",
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                if (res != null && !isProcessing) {
                    FilledTonalButton(
                        onClick = {
                            runCatching {
                                val outDir = File(System.getProperty("user.home"), "Pictures/Ptilo").also { it.mkdirs() }
                                val ext = if (selectedType == PtiloAiEnhanceType.SMART_CUTOUT) "png" else "jpg"
                                val outFile = File(outDir, "${illust.id}_ai_${selectedType.name.lowercase()}_${System.currentTimeMillis()}.$ext")
                                ImageIO.write(res.processedImage, ext, outFile)
                                savedFilePath = outFile.absolutePath
                                if (Desktop.isDesktopSupported()) {
                                    runCatching { Desktop.getDesktop().open(outFile.parentFile) }
                                }
                                onShowMessage("已保存至 ${outFile.name}")
                            }.onFailure {
                                errorMessage = "保存失败: ${it.message}"
                            }
                        },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            painterResource(if (savedFilePath != null) Res.drawable.check else Res.drawable.folder),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (savedFilePath != null) "已保存" else "保存", style = typography.labelMedium)
                    }
                }

                Button(
                    onClick = {
                        val check = MediaAiModelCoordinator.checkEnhanceRequirement(
                            type = selectedType,
                            srModel = selectedSrModel,
                            cutoutModel = selectedCutoutModel
                        )
                        val shouldAutoPrompt = check.hasDownloadableMissing &&
                            !(selectedType == PtiloAiEnhanceType.MANGA_TRANSLATION && hasCloudTranslateKey)
                        if (shouldAutoPrompt) {
                            promptBatchError = null
                            pendingModelPromptCheck = check
                        } else {
                            launchProcessing()
                        }
                    },
                    enabled = !isProcessing,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Icon(painterResource(Res.drawable.bolt), contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (isProcessing) "处理中..." else if (res != null) "重新处理" else "应用到当前页",
                        style = typography.labelMedium,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }

    pendingModelPromptCheck?.let { check ->
        MediaAiMissingModelPromptDialog(
            check = check,
            modelStates = modelStates,
            githubProxyPrefix = githubProxyPrefix,
            isDownloadingBatch = isDownloadingPromptBatch,
            batchError = promptBatchError,
            onSelectGithubProxy = { MediaAiModelCoordinator.setGithubProxyPrefix(it) },
            onStartDownloadAndContinue = {
                if (isDownloadingPromptBatch) return@MediaAiMissingModelPromptDialog
                isDownloadingPromptBatch = true
                promptBatchError = null
                promptDownloadJob = coroutineScope.launch {
                    val ok = MediaAiModelCoordinator.downloadModelsSequentially(check.missingDownloadable)
                    isDownloadingPromptBatch = false
                    promptDownloadJob = null
                    if (ok) {
                        pendingModelPromptCheck = null
                        launchProcessing()
                    } else {
                        promptBatchError = "部分模型下载未完成，可切换加速线路重试"
                    }
                }
            },
            onCancelDownload = {
                promptDownloadJob?.cancel()
                promptDownloadJob = null
                check.missingDownloadable.forEach { MediaAiModelCoordinator.cancelDownload(it.id) }
                isDownloadingPromptBatch = false
            },
            onDismiss = {
                if (!isDownloadingPromptBatch) pendingModelPromptCheck = null
            }
        )
    }
}
