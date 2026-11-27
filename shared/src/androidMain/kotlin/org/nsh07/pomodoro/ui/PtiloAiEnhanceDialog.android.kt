package org.nsh07.pomodoro.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.os.Environment
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
import org.nsh07.pomodoro.ui.theme.TomatoTheme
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
 * Android 平台 AI 画质增强与处理工坊对话框
 * - 自动拉取当前作品/页码的真实高清原图作为 AI 输入（绝不使用缩略图跑 AI）
 * - 接入 MediaAI 全量模型状态检测、缺失自动弹窗引导与一键下载（无本地假兜底）
 * - 增强结果自动写入 PtiloAiEnhanceResultStore，支持点开进入同一全屏查看器进行缩放与分屏/原图对比
 */
@Composable
fun PtiloAiEnhanceDialogAndroid(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    previewBitmap: ImageBitmap?,
    onDismiss: () -> Unit,
    pageIndex: Int = 0,
    sourceImageUrl: String? = null,
    onOpenCompareViewer: (() -> Unit)? = null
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

    var splitPosition by remember { mutableFloatStateOf(0.5f) }

    // 真实原图加载状态（避免用缩略图跑 AI）
    var originalAndroidBitmap by remember(illust.id, pageIndex) { mutableStateOf<Bitmap?>(null) }
    var originalImageBitmap by remember(illust.id, pageIndex) { mutableStateOf<ImageBitmap?>(null) }
    var isOriginalTrueRes by remember(illust.id, pageIndex) { mutableStateOf(false) }
    var isLoadingOriginal by remember(illust.id, pageIndex) { mutableStateOf(false) }
    var originalLoadStatus by remember(illust.id, pageIndex) { mutableStateOf("") }

    var isProcessing by remember { mutableStateOf(false) }
    var progressVal by remember { mutableFloatStateOf(0f) }
    var progressStatus by remember { mutableStateOf("") }
    var enhancedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var enhancedImageBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var resultSummary by remember { mutableStateOf<String?>(null) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var savedFilePath by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val modelStates by MediaAiModelCoordinator.modelStates.collectAsState()
    val githubProxyPrefix by MediaAiModelCoordinator.githubProxyPrefix.collectAsState()
    var pendingModelPromptCheck by remember { mutableStateOf<MediaAiFeatureModelCheck?>(null) }
    var isDownloadingPromptBatch by remember { mutableStateOf(false) }
    var promptBatchError by remember { mutableStateOf<String?>(null) }
    var promptDownloadJob by remember { mutableStateOf<Job?>(null) }
    var showFallbackViewerOverlay by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        MediaAiModelCoordinator.refreshAll()
    }

    // 进入弹窗自动拉取当前页真实原图
    LaunchedEffect(illust.id, pageIndex, sourceImageUrl, settings) {
        if (originalAndroidBitmap != null) return@LaunchedEffect
        isLoadingOriginal = true
        originalLoadStatus = "正在拉取高清原图..."
        val resolved = runCatching {
            resolveOriginalImageBytesForAi(
                illust = illust,
                pageIndex = pageIndex,
                sourceImageUrl = sourceImageUrl,
                settings = settings,
                onProgress = { phase, prog ->
                    originalLoadStatus = if (prog != null && prog > 0f && prog < 1f) {
                        "$phase ${(prog * 100).toInt()}%"
                    } else phase
                }
            )
        }.getOrNull()
        if (resolved != null) {
            val decoded = withContext(Dispatchers.Default) {
                BitmapFactory.decodeByteArray(resolved.bytes, 0, resolved.bytes.size)
            }
            if (decoded != null) {
                originalAndroidBitmap = decoded
                originalImageBitmap = decoded.asImageBitmap()
                isOriginalTrueRes = resolved.isOriginal
            }
        }
        isLoadingOriginal = false
        originalLoadStatus = ""
    }

    val currentModelCheck = remember(selectedType, selectedSrModel, selectedCutoutModel, modelStates) {
        MediaAiModelCoordinator.checkEnhanceRequirement(
            type = selectedType,
            srModel = selectedSrModel,
            cutoutModel = selectedCutoutModel
        )
    }

    fun openUnifiedCompareViewer() {
        val enhImg = enhancedImageBitmap ?: return
        val origImg = originalImageBitmap ?: previewBitmap ?: return
        PtiloAiEnhanceResultStore.put(
            PtiloAiEnhancedPage(
                illustId = illust.id,
                pageIndex = pageIndex,
                originalBitmap = origImg,
                enhancedBitmap = enhImg,
                summary = resultSummary.orEmpty(),
                type = selectedType,
                createdAtMs = System.currentTimeMillis()
            )
        )
        if (onOpenCompareViewer != null) {
            onOpenCompareViewer()
        } else {
            showFallbackViewerOverlay = true
        }
    }

    fun launchProcessing() {
        isProcessing = true
        errorMessage = null
        resultSummary = null
        savedFilePath = null
        progressVal = 0f
        progressStatus = "正在准备高清原图..."

        coroutineScope.launch {
            val start = System.currentTimeMillis()
            try {
                // 确保一定用高清原图执行 AI，而不是缩略图
                var sourceBmp = originalAndroidBitmap
                if (sourceBmp == null) {
                    val resolved = resolveOriginalImageBytesForAi(
                        illust = illust,
                        pageIndex = pageIndex,
                        sourceImageUrl = sourceImageUrl,
                        settings = settings,
                        onProgress = { phase, prog ->
                            progressStatus = phase
                            if (prog != null) progressVal = (prog * 0.15f).coerceIn(0f, 0.15f)
                        }
                    )
                    if (resolved != null) {
                        val decoded = withContext(Dispatchers.Default) {
                            BitmapFactory.decodeByteArray(resolved.bytes, 0, resolved.bytes.size)
                        }
                        if (decoded != null) {
                            sourceBmp = decoded
                            originalAndroidBitmap = decoded
                            originalImageBitmap = decoded.asImageBitmap()
                            isOriginalTrueRes = resolved.isOriginal
                        }
                    }
                }
                val finalSource = sourceBmp
                    ?: previewBitmap?.asAndroidBitmap()
                    ?: throw IllegalStateException("无法获取当前作品原图，请检查网络后重试")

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
                        progressVal = prog
                    }
                )
                val outImgBmp = output.bitmap.asImageBitmap()
                val origImgBmp = originalImageBitmap ?: finalSource.asImageBitmap()
                enhancedBitmap = output.bitmap
                enhancedImageBitmap = outImgBmp
                resultSummary = output.summary
                durationMs = System.currentTimeMillis() - start

                // 同步写入全屏查看器共享结果库，随时可在同一查看器里对比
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
                isProcessing = false
            } catch (e: Exception) {
                errorMessage = e.message ?: "处理失败"
                isProcessing = false
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!isProcessing && !isDownloadingPromptBatch) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            shadowElevation = 14.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 20.dp)
                .heightIn(max = 760.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 1. 顶部标题栏
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = colorScheme.primaryContainer,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        painterResource(Res.drawable.bolt),
                                        contentDescription = null,
                                        tint = colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "AI 画质增强工坊",
                                    style = typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${illust.title.ifBlank { "作品 #${illust.id}" }} • ${selectedType.subtitle}",
                                    style = typography.bodySmall,
                                    color = colorScheme.outline,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        FilledTonalIconButton(
                            onClick = onDismiss,
                            enabled = !isProcessing,
                            shapes = IconButtonDefaults.shapes(),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(painterResource(Res.drawable.clear), contentDescription = "关闭")
                        }
                    }

                    // 2. 核心模式切换选项卡
                    PtiloConnectedTabGroup(
                        items = PtiloAiEnhanceType.entries,
                        selectedItem = selectedType,
                        label = { it.title },
                        onSelect = { type ->
                            if (!isProcessing) {
                                selectedType = type
                                enhancedBitmap = null
                                enhancedImageBitmap = null
                                resultSummary = null
                                savedFilePath = null
                                errorMessage = null
                            }
                        },
                        fillWidth = true
                    )

                    // 3. 中部分屏滑动对比视窗（有结果时单击可直接调起同一全屏查看器对比）
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF14171A))
                    ) {
                        val displayBaseBmp = originalImageBitmap ?: previewBitmap
                        val resultBmp = enhancedImageBitmap

                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(resultBmp) {
                                    if (resultBmp != null) {
                                        detectDragGestures { change, _ ->
                                            change.consume()
                                            splitPosition = (change.position.x / size.width).coerceIn(0.05f, 0.95f)
                                        }
                                    }
                                }
                                .pointerInput(resultBmp) {
                                    if (resultBmp != null) {
                                        detectTapGestures(onTap = { openUnifiedCompareViewer() })
                                    }
                                }
                        ) {
                            val canvasW = size.width
                            val canvasH = size.height

                            if (displayBaseBmp != null) {
                                val imgW = displayBaseBmp.width.toFloat()
                                val imgH = displayBaseBmp.height.toFloat()
                                val scale = (canvasW / imgW).coerceAtMost(canvasH / imgH)
                                val drawW = (imgW * scale).toInt()
                                val drawH = (imgH * scale).toInt()
                                val dstOffset = IntOffset(((canvasW - drawW) / 2f).toInt(), ((canvasH - drawH) / 2f).toInt())

                                drawImage(
                                    image = displayBaseBmp,
                                    dstOffset = dstOffset,
                                    dstSize = IntSize(drawW, drawH)
                                )
                            }

                            if (resultBmp != null) {
                                val splitX = canvasW * splitPosition

                                clipRect(left = splitX, top = 0f, right = canvasW, bottom = canvasH) {
                                    val rW = resultBmp.width.toFloat()
                                    val rH = resultBmp.height.toFloat()
                                    val rScale = (canvasW / rW).coerceAtMost(canvasH / rH)
                                    val rDrawW = (rW * rScale).toInt()
                                    val rDrawH = (rH * rScale).toInt()
                                    val rOffset = IntOffset(((canvasW - rDrawW) / 2f).toInt(), ((canvasH - rDrawH) / 2f).toInt())

                                    drawImage(
                                        image = resultBmp,
                                        dstOffset = rOffset,
                                        dstSize = IntSize(rDrawW, rDrawH)
                                    )
                                }

                                drawLine(
                                    color = Color.White,
                                    start = Offset(splitX, 0f),
                                    end = Offset(splitX, canvasH),
                                    strokeWidth = 3.dp.toPx()
                                )

                                drawCircle(
                                    color = Color.White,
                                    radius = 12.dp.toPx(),
                                    center = Offset(splitX, canvasH / 2f)
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth().padding(10.dp)
                        ) {
                            val origLabel = when {
                                isLoadingOriginal -> originalLoadStatus.ifBlank { "加载原图中..." }
                                originalAndroidBitmap != null -> {
                                    val prefix = if (isOriginalTrueRes) "原图" else "图像"
                                    "$prefix ${originalAndroidBitmap!!.width}×${originalAndroidBitmap!!.height}"
                                }
                                else -> "预览图（处理时自动拉原图）"
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0x99000000)
                            ) {
                                Text(
                                    text = origLabel,
                                    style = typography.labelSmall,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }

                            if (resultBmp != null) {
                                Surface(
                                    onClick = { openUnifiedCompareViewer() },
                                    shape = RoundedCornerShape(8.dp),
                                    color = colorScheme.primary.copy(alpha = 0.92f)
                                ) {
                                    Text(
                                        text = "AI ${resultBmp.width}×${resultBmp.height} · 点此全屏对比",
                                        style = typography.labelSmall,
                                        color = colorScheme.onPrimary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        if (resultBmp == null && !isProcessing) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colorScheme.surfaceContainerHighest.copy(alpha = 0.9f),
                                modifier = Modifier.align(Alignment.Center).padding(16.dp)
                            ) {
                                Text(
                                    text = if (isLoadingOriginal) "正在拉取高清原图..." else "点击下方「开始 AI 处理」基于原图增强",
                                    style = typography.bodySmall,
                                    color = colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }

                        if (isProcessing) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = colorScheme.surfaceContainerHigh.copy(alpha = 0.95f),
                                modifier = Modifier.align(Alignment.Center).padding(16.dp)
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(16.dp).widthIn(min = 200.dp)
                                ) {
                                    CircularProgressIndicator(
                                        progress = { progressVal },
                                        modifier = Modifier.size(32.dp)
                                    )
                                    Text(
                                        text = progressStatus,
                                        style = typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // 4. MediaAI 模型就绪状态与一键下载提示条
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

                    // 5. 参数控制区
                    when (selectedType) {
                        PtiloAiEnhanceType.SUPER_RESOLUTION -> {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(text = "超分放大倍率", style = typography.labelMedium)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(2 to "2x 快速超分", 4 to "4x 极致超分").forEach { (sc, title) ->
                                            FilterChip(
                                                selected = scaleFactor == sc,
                                                onClick = { scaleFactor = sc },
                                                label = { Text(title) },
                                                enabled = !isProcessing
                                            )
                                        }
                                    }
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(text = "动漫降噪等级", style = typography.labelMedium)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf(0 to "无", 1 to "低", 2 to "中", 3 to "强").forEach { (lvl, title) ->
                                            FilterChip(
                                                selected = denoiseLevel == lvl,
                                                onClick = { denoiseLevel = lvl },
                                                label = { Text(title) },
                                                enabled = !isProcessing
                                            )
                                        }
                                    }
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(text = "推理引擎与神经网络模型", style = typography.labelMedium)
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.horizontalScroll(rememberScrollState())
                                    ) {
                                        listOf(
                                            PtiloSrModel.REAL_ESRGAN_ANIME,
                                            PtiloSrModel.REAL_ESRGAN_GENERAL,
                                            PtiloSrModel.WAIFU2X_CUNET
                                        ).forEach { model ->
                                            FilterChip(
                                                selected = selectedSrModel == model,
                                                onClick = { selectedSrModel = model },
                                                label = { Text(model.displayName) },
                                                enabled = !isProcessing
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        PtiloAiEnhanceType.MANGA_TRANSLATION -> {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(text = "目标汉化语言", style = typography.labelMedium)
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.horizontalScroll(rememberScrollState())
                                ) {
                                    PtiloMangaTargetLang.entries.forEach { lang ->
                                        FilterChip(
                                            selected = targetLang == lang,
                                            onClick = { targetLang = lang },
                                            label = { Text(lang.displayName) },
                                            enabled = !isProcessing
                                        )
                                    }
                                }
                                Text(
                                    text = if (hasCloudTranslateKey) {
                                        "已检测到云端多模态 API Key，可直接识图翻译；也可下载离线模型无网使用"
                                    } else {
                                        "支持下载离线漫画模型套件（CTD + Manga-OCR + Opus-MT）或在设置中配置多模态 API Key"
                                    },
                                    style = typography.bodySmall,
                                    color = colorScheme.outline
                                )
                            }
                        }

                        PtiloAiEnhanceType.SMART_CUTOUT -> {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(text = "前景抠图模型", style = typography.labelMedium)
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.horizontalScroll(rememberScrollState())
                                ) {
                                    PtiloCutoutModel.entries.forEach { model ->
                                        FilterChip(
                                            selected = selectedCutoutModel == model,
                                            onClick = { selectedCutoutModel = model },
                                            label = { Text("${model.displayName} (${model.sizeLabel})") },
                                            enabled = !isProcessing
                                        )
                                    }
                                }
                                Text(
                                    text = selectedCutoutModel.description,
                                    style = typography.bodySmall,
                                    color = colorScheme.outline
                                )
                            }
                        }
                    }

                    if (!resultSummary.isNullOrBlank()) {
                        Text(
                            text = resultSummary!!,
                            style = typography.bodySmall,
                            color = colorScheme.primary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (errorMessage != null) {
                        Text(
                            text = errorMessage ?: "",
                            style = typography.bodySmall,
                            color = colorScheme.error
                        )
                    }
                }

                // 6. 底部固定操作栏（360dp 移动端窄屏防挤压布局）
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (durationMs > 0 || enhancedBitmap != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (durationMs > 0) "处理耗时: ${durationMs}ms" else "",
                                style = typography.labelSmall,
                                color = colorScheme.outline
                            )
                            if (enhancedBitmap != null) {
                                TextButton(
                                    onClick = { openUnifiedCompareViewer() },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text("在查看器全屏对比", style = typography.labelMedium, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TextButton(
                            onClick = onDismiss,
                            enabled = !isProcessing,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Text("关闭", maxLines = 1, softWrap = false)
                        }

                        if (enhancedBitmap != null) {
                            Button(
                                onClick = {
                                    runCatching {
                                        val path = saveEnhancedImageAndroid(
                                            context = context,
                                            bitmap = enhancedBitmap!!,
                                            illustId = illust.id,
                                            type = selectedType
                                        )
                                        savedFilePath = path
                                    }.onFailure {
                                        errorMessage = "保存失败: ${it.message}"
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    painterResource(if (savedFilePath != null) Res.drawable.check else Res.drawable.folder),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (savedFilePath != null) "已保存" else "保存相册",
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        FilledTonalButton(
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
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (isProcessing) "处理中..." else "开始 AI 处理",
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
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
                if (!isDownloadingPromptBatch) {
                    pendingModelPromptCheck = null
                }
            }
        )
    }

    // 当调用方未注入 onOpenCompareViewer 时，直接拉起同一套全屏查看器 PtiloImageViewerOverlay
    if (showFallbackViewerOverlay) {
        Dialog(
            onDismissRequest = { showFallbackViewerOverlay = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            PtiloImageViewerOverlay(
                illust = illust,
                pageUrls = listOfNotNull(sourceImageUrl).ifEmpty { illust.pageUrls },
                initialPage = pageIndex,
                settings = settings,
                isPhone = true,
                onClose = { showFallbackViewerOverlay = false },
                onDownload = {}
            )
        }
    }
}

private fun saveEnhancedImageAndroid(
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
    FileOutputStream(outFile).use { fos ->
        bitmap.compress(format, 95, fos)
    }
    AndroidPlatformPaths.notifyMediaScan(outFile.absolutePath)
    return outFile.absolutePath
}

private fun createFallbackBitmap(title: String): Bitmap {
    val bmp = Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    canvas.drawColor(AndroidColor.rgb(40, 44, 52))
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.rgb(220, 220, 220)
        textSize = 36f
        textAlign = Paint.Align.CENTER
    }
    canvas.drawText(title.take(16), 300f, 300f, textPaint)
    return bmp
}

@Preview
@Composable
private fun PreviewPtiloAiEnhanceDialogAndroid() {
    val dummyIllust = IllustSummaryDto(
        id = 12345678L,
        title = "星空下的魔女",
        authorId = 987654L,
        authorName = "Pixiv Artist",
        width = 1200,
        height = 1600,
        pageCount = 1,
        totalBookmarks = 100,
        totalViews = 1000,
        isBookmarked = false,
        isAi = false,
        isR18 = false,
        tags = emptyList(),
        previewUrl = ""
    )
    val dummySettings = PtiloSettings()
    TomatoTheme(darkTheme = true) {
        Box(modifier = Modifier.size(width = 360.dp, height = 740.dp)) {
            PtiloAiEnhanceDialogAndroid(
                illust = dummyIllust,
                settings = dummySettings,
                previewBitmap = null,
                onDismiss = {}
            )
        }
    }
}
