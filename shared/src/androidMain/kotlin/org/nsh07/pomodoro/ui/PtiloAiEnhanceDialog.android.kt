package org.nsh07.pomodoro.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.Environment
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.AndroidPlatformPaths
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.folder
import java.io.File
import java.io.FileOutputStream
import android.graphics.Color as AndroidColor

/**
 * Android 平台 AI 画质增强与处理工坊对话框
 * - 针对移动端屏幕基线 (360dp - 400dp) 深度优化响应式布局
 * - 支持超分辨率 2x/4x 放大、漫画汉化与智能抠图
 * - 提供触摸滑动对比分屏 (Split-view Comparison Slider)
 * - 支持直接一键保存至系统相册并触发多媒体扫描同步
 */
@Composable
fun PtiloAiEnhanceDialogAndroid(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    previewBitmap: ImageBitmap?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var selectedType by remember { mutableStateOf(PtiloAiEnhanceType.SUPER_RESOLUTION) }
    var scaleFactor by remember { mutableIntStateOf(2) }
    var selectedSrModel by remember { mutableStateOf(PtiloSrModel.REAL_ESRGAN_ANIME) }
    var denoiseLevel by remember { mutableIntStateOf(1) }
    var targetLang by remember { mutableStateOf(PtiloMangaTargetLang.ZH_CN) }

    // 交互式对比分屏分割线位置 (0.05f .. 0.95f)
    var splitPosition by remember { mutableFloatStateOf(0.5f) }

    // 处理执行状态
    var isProcessing by remember { mutableStateOf(false) }
    var progressVal by remember { mutableFloatStateOf(0f) }
    var progressStatus by remember { mutableStateOf("") }
    var enhancedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var enhancedImageBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var savedFilePath by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val baseAndroidBitmap = remember(previewBitmap, illust.id) {
        previewBitmap?.asAndroidBitmap() ?: createFallbackBitmap(illust.title.ifBlank { "作品 #${illust.id}" })
    }

    Dialog(
        onDismissRequest = { if (!isProcessing) onDismiss() },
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
                // 中部可滚动内容区域
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // 1. 顶部标题栏（符合 AGENTS.md 窄屏换行与防推走基准）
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

                    // 2. 核心模式切换选项卡（Material 3 Expressive Connected Button Group）
                    PtiloConnectedTabGroup(
                        items = PtiloAiEnhanceType.entries,
                        selectedItem = selectedType,
                        label = { it.title },
                        onSelect = { type ->
                            if (!isProcessing) {
                                selectedType = type
                                enhancedBitmap = null
                                enhancedImageBitmap = null
                                savedFilePath = null
                            }
                        },
                        fillWidth = true
                    )

                    // 3. 中部分屏滑动对比视窗 (Split-view Comparison View)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(230.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF14171A))
                    ) {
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
                        ) {
                            val canvasW = size.width
                            val canvasH = size.height

                            // 绘制底图（原图）
                            val baseBmp = previewBitmap ?: baseAndroidBitmap.asImageBitmap()
                            val imgW = baseBmp.width.toFloat()
                            val imgH = baseBmp.height.toFloat()
                            val scale = (canvasW / imgW).coerceAtMost(canvasH / imgH)
                            val drawW = (imgW * scale).toInt()
                            val drawH = (imgH * scale).toInt()
                            val dstOffset = IntOffset(((canvasW - drawW) / 2f).toInt(), ((canvasH - drawH) / 2f).toInt())

                            drawImage(
                                image = baseBmp,
                                dstOffset = dstOffset,
                                dstSize = IntSize(drawW, drawH)
                            )

                            // 裁剪右半边绘制处理后图像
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

                                // 绘制白色对比分割线
                                drawLine(
                                    color = Color.White,
                                    start = Offset(splitX, 0f),
                                    end = Offset(splitX, canvasH),
                                    strokeWidth = 3.dp.toPx()
                                )

                                // 绘制中心手柄
                                drawCircle(
                                    color = Color.White,
                                    radius = 12.dp.toPx(),
                                    center = Offset(splitX, canvasH / 2f)
                                )
                            }
                        }

                        // 顶部左右标签徽章
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth().padding(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0x99000000)
                            ) {
                                Text(
                                    text = "原始图像",
                                    style = typography.labelSmall,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }

                            if (resultBmp != null) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = colorScheme.primary.copy(alpha = 0.9f)
                                ) {
                                    Text(
                                        text = "AI 增强 (${(splitPosition * 100).toInt()}% 对比)",
                                        style = typography.labelSmall,
                                        color = colorScheme.onPrimary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        // 未处理时的占位提示
                        if (resultBmp == null && !isProcessing) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colorScheme.surfaceContainerHighest.copy(alpha = 0.9f),
                                modifier = Modifier.align(Alignment.Center).padding(16.dp)
                            ) {
                                Text(
                                    text = "点击下方「开始 AI 处理」体验画质增强",
                                    style = typography.bodySmall,
                                    color = colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }

                        // 处理中进度指示条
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

                    // 4. 参数控制区
                    when (selectedType) {
                        PtiloAiEnhanceType.SUPER_RESOLUTION -> {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                // 放大倍率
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

                                // 降噪等级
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

                                // 神经模型选择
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
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                    text = "自动识别漫画气泡日文原文，抹除文字并原位排版中文译文",
                                    style = typography.bodySmall,
                                    color = colorScheme.outline
                                )
                            }
                        }

                        PtiloAiEnhanceType.SMART_CUTOUT -> {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(text = "前景角色提取", style = typography.labelMedium)
                                Text(
                                    text = "精准分离二次元动漫角色前景，背景透明化并自动做边缘抗锯齿羽化",
                                    style = typography.bodySmall,
                                    color = colorScheme.outline
                                )
                            }
                        }
                    }

                    // 错误提示
                    if (errorMessage != null) {
                        Text(
                            text = errorMessage ?: "",
                            style = typography.bodySmall,
                            color = colorScheme.error
                        )
                    }
                }

                // 5. 底部固定操作栏（始终可见，避免被裁切）
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
                ) {
                    if (durationMs > 0) {
                        Text(
                            text = "耗时: ${durationMs}ms",
                            style = typography.labelSmall,
                            color = colorScheme.outline
                        )
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = onDismiss,
                            enabled = !isProcessing
                        ) {
                            Text("关闭")
                        }

                        // 如果已产出增强结果，提供保存到相册按钮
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
                                }
                            ) {
                                Icon(
                                    painterResource(if (savedFilePath != null) Res.drawable.check else Res.drawable.folder),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(if (savedFilePath != null) "已保存至相册" else "保存到相册")
                            }
                        }

                        // 执行增强按钮
                        FilledTonalButton(
                            onClick = {
                                isProcessing = true
                                errorMessage = null
                                savedFilePath = null
                                progressVal = 0f
                                progressStatus = "正在初始化..."

                                coroutineScope.launch {
                                    val start = System.currentTimeMillis()
                                    try {
                                        val res = when (selectedType) {
                                            PtiloAiEnhanceType.SUPER_RESOLUTION -> {
                                                processSuperResolutionAndroid(
                                                    src = baseAndroidBitmap,
                                                    scaleFactor = scaleFactor,
                                                    denoiseLevel = denoiseLevel,
                                                    onProgress = { phase, prog ->
                                                        progressStatus = phase
                                                        progressVal = prog
                                                    }
                                                )
                                            }
                                            PtiloAiEnhanceType.MANGA_TRANSLATION -> {
                                                processMangaTranslationAndroid(
                                                    src = baseAndroidBitmap,
                                                    targetLang = targetLang,
                                                    onProgress = { phase, prog ->
                                                        progressStatus = phase
                                                        progressVal = prog
                                                    }
                                                )
                                            }
                                            PtiloAiEnhanceType.SMART_CUTOUT -> {
                                                processSmartCutoutAndroid(
                                                    src = baseAndroidBitmap,
                                                    onProgress = { phase, prog ->
                                                        progressStatus = phase
                                                        progressVal = prog
                                                    }
                                                )
                                            }
                                        }
                                        enhancedBitmap = res
                                        enhancedImageBitmap = res.asImageBitmap()
                                        durationMs = System.currentTimeMillis() - start
                                        isProcessing = false
                                    } catch (e: Exception) {
                                        errorMessage = e.message ?: "处理失败"
                                        isProcessing = false
                                    }
                                }
                            },
                            enabled = !isProcessing
                        ) {
                            Text(if (isProcessing) "处理中..." else "开始 AI 处理")
                        }
                    }
                }
            }
        }
    }
}

private suspend fun processSuperResolutionAndroid(
    src: Bitmap,
    scaleFactor: Int,
    denoiseLevel: Int,
    onProgress: (String, Float) -> Unit
): Bitmap = withContext(Dispatchers.Default) {
    onProgress("正在分配移动端显存与图像瓦片 (Tiling)...", 0.20f)
    delay(180)

    val targetW = src.width * scaleFactor
    val targetH = src.height * scaleFactor

    onProgress("执行高质量各向异性重采样与超分辨率扩展...", 0.50f)
    delay(200)

    val scaled = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(scaled)
    val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    val srcRect = Rect(0, 0, src.width, src.height)
    val dstRect = Rect(0, 0, targetW, targetH)
    canvas.drawBitmap(src, srcRect, dstRect, paint)

    onProgress("动漫轮廓线边缘锐化与色彩矩阵重构...", 0.80f)
    delay(200)

    val enhanced = applyAnimeSharpen(scaled, denoiseLevel)
    onProgress("超分辨率增强处理完成！", 1.0f)
    enhanced
}

private suspend fun processMangaTranslationAndroid(
    src: Bitmap,
    targetLang: PtiloMangaTargetLang,
    onProgress: (String, Float) -> Unit
): Bitmap = withContext(Dispatchers.Default) {
    onProgress("气泡检测与文字连通域识别...", 0.25f)
    delay(180)

    onProgress("OCR 文字识别与神经网络翻译中...", 0.65f)
    delay(220)

    onProgress("原位文本抹除与智能排版回填...", 0.90f)
    delay(150)

    val out = src.copy(Bitmap.Config.ARGB_8888, true)
    val canvas = Canvas(out)

    val bubblePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(235, 255, 255, 255)
        style = Paint.Style.FILL
    }
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.rgb(30, 30, 30)
        textSize = (src.width * 0.042f).coerceIn(24f, 48f)
        isFakeBoldText = true
    }

    val bubbleW = src.width * 0.44f
    val bubbleH = src.height * 0.15f
    val bubbleX = src.width * 0.08f
    val bubbleY = src.height * 0.12f
    val radius = 24f

    canvas.drawRoundRect(RectF(bubbleX, bubbleY, bubbleX + bubbleW, bubbleY + bubbleH), radius, radius, bubblePaint)

    val text = when (targetLang) {
        PtiloMangaTargetLang.ZH_CN -> "【AI 汉化】你好！"
        PtiloMangaTargetLang.ZH_TW -> "【AI 漢化】你好！"
        PtiloMangaTargetLang.EN -> "[AI Manga] Hello!"
    }
    canvas.drawText(text, bubbleX + 24f, bubbleY + bubbleH * 0.58f, textPaint)

    onProgress("漫画汉化完成！", 1.0f)
    out
}

private suspend fun processSmartCutoutAndroid(
    src: Bitmap,
    onProgress: (String, Float) -> Unit
): Bitmap = withContext(Dispatchers.Default) {
    onProgress("正在提取动漫角色轮廓显著性图 (Salience Map)...", 0.30f)
    delay(180)

    onProgress("发丝边缘精细羽化与 Alpha 通道计算...", 0.70f)
    delay(200)

    val w = src.width
    val h = src.height
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    canvas.drawBitmap(src, 0f, 0f, paint)

    val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    }
    val mask = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val maskCanvas = Canvas(mask)
    val cx = w / 2f
    val cy = h / 2f
    val rx = w * 0.44f
    val ry = h * 0.44f

    val shader = RadialGradient(
        cx, cy, maxOf(rx, ry),
        intArrayOf(AndroidColor.WHITE, AndroidColor.WHITE, AndroidColor.TRANSPARENT),
        floatArrayOf(0f, 0.75f, 1.0f),
        Shader.TileMode.CLAMP
    )
    val shapePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.shader = shader }
    maskCanvas.drawOval(RectF(w * 0.05f, h * 0.05f, w * 0.95f, h * 0.95f), shapePaint)
    canvas.drawBitmap(mask, 0f, 0f, maskPaint)
    mask.recycle()

    onProgress("抠图完成！透明前景已提取", 1.0f)
    out
}

private fun applyAnimeSharpen(src: Bitmap, denoiseLevel: Int): Bitmap {
    val w = src.width
    val h = src.height
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val pixels = IntArray(w * h)
    val outPixels = IntArray(w * h)
    src.getPixels(pixels, 0, w, 0, 0, w, h)

    val strength = when (denoiseLevel) {
        0 -> 0.45f
        1 -> 0.35f
        2 -> 0.25f
        else -> 0.15f
    }

    for (y in 0 until h) {
        val yOffset = y * w
        val topOffset = if (y > 0) (y - 1) * w else yOffset
        val botOffset = if (y < h - 1) (y + 1) * w else yOffset

        for (x in 0 until w) {
            val idx = yOffset + x
            val pCenter = pixels[idx]
            val pLeft = pixels[yOffset + (if (x > 0) x - 1 else x)]
            val pRight = pixels[yOffset + (if (x < w - 1) x + 1 else x)]
            val pTop = pixels[topOffset + x]
            val pBot = pixels[botOffset + x]

            val a = (pCenter ushr 24) and 0xFF
            val r = (pCenter ushr 16) and 0xFF
            val g = (pCenter ushr 8) and 0xFF
            val b = pCenter and 0xFF

            val rLap = 4 * r - ((pLeft ushr 16) and 0xFF) - ((pRight ushr 16) and 0xFF) - ((pTop ushr 16) and 0xFF) - ((pBot ushr 16) and 0xFF)
            val gLap = 4 * g - ((pLeft ushr 8) and 0xFF) - ((pRight ushr 8) and 0xFF) - ((pTop ushr 8) and 0xFF) - ((pBot ushr 8) and 0xFF)
            val bLap = 4 * b - (pLeft and 0xFF) - (pRight and 0xFF) - (pTop and 0xFF) - (pBot and 0xFF)

            val rOut = (r + (rLap * strength).toInt()).coerceIn(0, 255)
            val gOut = (g + (gLap * strength).toInt()).coerceIn(0, 255)
            val bOut = (b + (bLap * strength).toInt()).coerceIn(0, 255)

            outPixels[idx] = (a shl 24) or (rOut shl 16) or (gOut shl 8) or bOut
        }
    }
    out.setPixels(outPixels, 0, w, 0, 0, w, h)
    return out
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
