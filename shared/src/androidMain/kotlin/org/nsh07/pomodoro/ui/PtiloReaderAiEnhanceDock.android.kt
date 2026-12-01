package org.nsh07.pomodoro.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Environment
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
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.mediaai.AndroidMediaAiProcessor
import org.nsh07.pomodoro.ui.mediaai.MediaAiFeatureModelCheck
import org.nsh07.pomodoro.ui.mediaai.MediaAiMissingModelPromptDialog
import org.nsh07.pomodoro.ui.mediaai.MediaAiModelCoordinator
import org.nsh07.pomodoro.ui.mediaai.MediaAiModelStatusBanner
import org.nsh07.pomodoro.ui.mediaai.resolveOriginalImageBytesForAi
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.AndroidPlatformPaths
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.infrastructure.sync.createDefaultSyncCredentialStore
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.folder
import java.io.File
import java.io.FileOutputStream

/**
 * Android 阅读器内联 AI 增强停靠栏（Material 3 Expressive）：
 * - 不再弹出遮挡主画布的居中覆盖弹窗，直接悬浮停靠在阅读器底部，保留上方主画布完全可见；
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
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val processor = remember(context, settings) { AndroidMediaAiProcessor(context, settings) }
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
    var enhancedBitmap by remember(illust.id, pageIndex) { mutableStateOf<Bitmap?>(null) }
    var durationMs by remember(illust.id, pageIndex) { mutableLongStateOf(0L) }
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
            val start = System.currentTimeMillis()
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
                val sourceBmp = if (resolved != null) {
                    withContext(Dispatchers.Default) {
                        BitmapFactory.decodeByteArray(resolved.bytes, 0, resolved.bytes.size)
                    }
                } else null

                val finalSource = sourceBmp
                    ?: previewBitmap?.asAndroidBitmap()
                    ?: throw IllegalStateException("无法获取当前页原图，请检查网络后重试")

                val output = processor.process(
                    type = selectedType,
                    src = finalSource,
                    scaleFactor = scaleFactor,
                    srModel = selectedSrModel,
                    denoiseLevel = denoiseLevel,
                    cutoutModel = selectedCutoutModel,
                    targetLang = targetLang,
                    onProgress = { phase, prog ->
                        progressStatus = phase
                        progressVal = (0.15f + prog * 0.85f).coerceIn(0.15f, 1f)
                    }
                )
                val outImgBmp = output.bitmap.asImageBitmap()
                val origImgBmp = finalSource.asImageBitmap()
                enhancedBitmap = output.bitmap
                durationMs = System.currentTimeMillis() - start

                // 直接写入共享结果库，当前阅读器画布原地切为分屏对比/AI结果
                PtiloAiEnhanceResultStore.put(
                    PtiloAiEnhancedPage(
                        illustId = illust.id,
                        pageIndex = pageIndex,
                        originalBitmap = origImgBmp,
                        enhancedBitmap = outImgBmp,
                        summary = output.summary,
                        type = selectedType,
                        createdAtMs = System.currentTimeMillis()
                    )
                )
                onShowMessage(output.summary)
                isProcessing = false
            } catch (e: Exception) {
                errorMessage = e.message ?: "处理失败"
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
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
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

            // 2. 紧凑单行参数芯片条（不遮挡上方主画布）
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
                        listOf(
                            PtiloSrModel.REAL_ESRGAN_ANIME,
                            PtiloSrModel.REAL_ESRGAN_GENERAL,
                            PtiloSrModel.WAIFU2X_CUNET
                        ).forEach { model ->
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

            // 3. 缺模型时才展示紧凑下载条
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

            // 4. 处理中进度条 / 错误提示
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

            // 5. 底部单行操作区
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                val statusHint = when {
                    durationMs > 0 -> "已应用到画布 · ${durationMs}ms"
                    selectedType == PtiloAiEnhanceType.MANGA_TRANSLATION -> "结果直接叠加在当前阅读页"
                    else -> "直接作用在当前页（支持分屏对比）"
                }
                Text(
                    text = statusHint,
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                if (enhancedBitmap != null && !isProcessing) {
                    FilledTonalButton(
                        onClick = {
                            runCatching {
                                val path = saveInlineEnhancedImageAndroid(
                                    context = context,
                                    bitmap = enhancedBitmap!!,
                                    illustId = illust.id,
                                    type = selectedType
                                )
                                savedFilePath = path
                                onShowMessage("已保存 AI 结果至相册")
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
                        text = if (isProcessing) "处理中..." else if (enhancedBitmap != null) "重新处理" else "应用到当前页",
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
                        promptBatchError = "部分模型下载未完成，可切换上方加速线路后重试"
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

private fun saveInlineEnhancedImageAndroid(
    context: Context,
    bitmap: Bitmap,
    illustId: Long,
    type: PtiloAiEnhanceType
): String {
    val ext = if (type == PtiloAiEnhanceType.SMART_CUTOUT) "png" else "jpg"
    val format = if (type == PtiloAiEnhanceType.SMART_CUTOUT) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
    val outDir = AndroidPlatformPaths.publicPicturesDir?.let { File(it) }
        ?: runCatching {
            if (Environment.getExternalStorageState() == Environment.MEDIA_MOUNTED) {
                File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Ptilo")
            } else null
        }.getOrNull()
        ?: File(context.filesDir, "Pictures/Ptilo")
    outDir.mkdirs()
    val outFile = File(outDir, "${illustId}_ai_${type.name.lowercase()}_${System.currentTimeMillis()}.$ext")
    FileOutputStream(outFile).use { fos -> bitmap.compress(format, 95, fos) }
    AndroidPlatformPaths.notifyMediaScan(outFile.absolutePath)
    return outFile.absolutePath
}
