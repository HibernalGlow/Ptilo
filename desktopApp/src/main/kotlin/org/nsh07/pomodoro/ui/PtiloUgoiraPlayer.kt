package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.skia.Image as SkiaImage
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.UgoiraFrameDto
import org.ptilo.core.contracts.UgoiraMetadataDto
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.infrastructure.network.PixivNetworkFactory
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.arrow_forward_big
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.refresh
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

/**
 * Pixiv Ugoira 动图帧数据
 */
data class PtiloUgoiraDecodedFrame(
    val file: String,
    val delayMs: Int,
    val bitmap: ImageBitmap
)

/**
 * Ugoira 动图交互式 Canvas 逐帧播放器：
 * - 智能加载缓存/网络帧包（Zip 下载 -> 解压 -> Skia 高效解码）
 * - 精准帧延时调度播放循环（支持 0.5x..2.0x 倍速、循环切换、逐帧步进）
 * - 交互式 Canvas 缩放与平移（双击复位、双指/滚轮缩放）
 * - 紧凑 Expressive 悬浮控制胶囊工具栏
 * - 深度集成动图导出与 AI 超分画质增强弹窗
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PtiloUgoiraPlayer(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    onClose: () -> Unit,
    onDownload: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenAiEnhance: (() -> Unit)? = null,
    onOpenExporter: ((List<PtiloUgoiraDecodedFrame>) -> Unit)? = null
) {
    // 播放核心状态
    var decodedFrames by remember(illust.id) { mutableStateOf<List<PtiloUgoiraDecodedFrame>>(emptyList()) }
    var currentFrameIndex by remember(illust.id) { mutableIntStateOf(0) }
    var isPlaying by remember(illust.id) { mutableStateOf(true) }
    var speedMultiplier by remember(illust.id) { mutableFloatStateOf(1.0f) }
    var isLooping by remember(illust.id) { mutableStateOf(true) }

    // 加载状态
    var isLoading by remember(illust.id) { mutableStateOf(true) }
    var loadingPhase by remember(illust.id) { mutableStateOf("正在获取动图元数据...") }
    var downloadProgress by remember(illust.id) { mutableFloatStateOf(0f) }
    var errorMessage by remember(illust.id) { mutableStateOf<String?>(null) }
    var reloadTrigger by remember { mutableIntStateOf(0) }

    // 交互式缩放平移状态
    var targetScale by remember(illust.id) { mutableFloatStateOf(1f) }
    var offsetX by remember(illust.id) { mutableFloatStateOf(0f) }
    var offsetY by remember(illust.id) { mutableFloatStateOf(0f) }

    val animatedScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "ugoiraScale"
    )

    // 加载动图帧数据
    LaunchedEffect(illust.id, reloadTrigger) {
        isLoading = true
        errorMessage = null
        downloadProgress = 0f
        loadingPhase = "正在检查本地帧缓存..."

        try {
            val frames = loadOrFetchUgoiraFrames(
                illust = illust,
                settings = settings,
                onPhase = { phase, progress ->
                    loadingPhase = phase
                    downloadProgress = progress
                }
            )
            decodedFrames = frames
            currentFrameIndex = 0
            isPlaying = true
            isLoading = false
        } catch (e: Exception) {
            errorMessage = e.message ?: "加载动图失败"
            isLoading = false
        }
    }

    // 逐帧精确播放调度循环
    LaunchedEffect(isPlaying, decodedFrames, speedMultiplier, isLooping) {
        if (!isPlaying || decodedFrames.isEmpty()) return@LaunchedEffect

        while (isActive && isPlaying) {
            val count = decodedFrames.size
            if (count == 0) break
            val frame = decodedFrames.getOrNull(currentFrameIndex) ?: break
            val effectiveDelay = ((frame.delayMs / speedMultiplier).toLong()).coerceAtLeast(10L)
            delay(effectiveDelay)

            if (currentFrameIndex < count - 1) {
                currentFrameIndex++
            } else if (isLooping) {
                currentFrameIndex = 0
            } else {
                isPlaying = false
                break
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xF00A0C0E))
            .pointerInput(illust.id) {
                detectTapGestures(
                    onDoubleTap = {
                        targetScale = if (targetScale > 1.2f) 1f else 2.0f
                        offsetX = 0f
                        offsetY = 0f
                    }
                )
            }
            .pointerInput(illust.id) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val nextScale = (targetScale * zoom).coerceIn(0.6f, 5.0f)
                    targetScale = nextScale
                    if (nextScale > 1f) {
                        offsetX += pan.x
                        offsetY += pan.y
                    } else {
                        offsetX = 0f
                        offsetY = 0f
                    }
                }
            }
    ) {
        // 主画面：Canvas 逐帧渲染
        if (decodedFrames.isNotEmpty()) {
            val currentFrame = decodedFrames.getOrNull(currentFrameIndex)
            if (currentFrame != null) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 48.dp, vertical = 76.dp)
                        .graphicsLayer {
                            scaleX = animatedScale
                            scaleY = animatedScale
                            translationX = offsetX
                            translationY = offsetY
                        }
                ) {
                    val canvasWidth = size.width
                    val canvasHeight = size.height
                    val imgWidth = currentFrame.bitmap.width.toFloat()
                    val imgHeight = currentFrame.bitmap.height.toFloat()

                    if (imgWidth > 0 && imgHeight > 0) {
                        val scaleFactor = (canvasWidth / imgWidth).coerceAtMost(canvasHeight / imgHeight)
                        val drawWidth = (imgWidth * scaleFactor).toInt()
                        val drawHeight = (imgHeight * scaleFactor).toInt()
                        val dstOffset = IntOffset(
                            x = ((canvasWidth - drawWidth) / 2f).toInt(),
                            y = ((canvasHeight - drawHeight) / 2f).toInt()
                        )
                        val dstSize = IntSize(drawWidth, drawHeight)

                        drawImage(
                            image = currentFrame.bitmap,
                            dstOffset = dstOffset,
                            dstSize = dstSize
                        )
                    }
                }
            }
        }

        // 加载与进度提示
        if (isLoading) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
                modifier = Modifier.align(Alignment.Center).padding(24.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.padding(28.dp).widthIn(min = 260.dp, max = 340.dp)
                ) {
                    CircularProgressIndicator(
                        progress = { if (downloadProgress > 0f) downloadProgress else 0.5f },
                        strokeWidth = 3.5.dp,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = loadingPhase,
                        style = typography.bodyMedium,
                        color = colorScheme.onSurface
                    )
                    if (downloadProgress > 0f) {
                        LinearProgressIndicator(
                            progress = { downloadProgress },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape)
                        )
                        Text(
                            text = "${(downloadProgress * 100).toInt()}%",
                            style = typography.labelSmall,
                            color = colorScheme.outline
                        )
                    }
                }
            }
        }

        // 错误与重试
        if (errorMessage != null && !isLoading) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = colorScheme.errorContainer.copy(alpha = 0.95f),
                tonalElevation = 6.dp,
                modifier = Modifier.align(Alignment.Center).padding(24.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(24.dp).widthIn(max = 320.dp)
                ) {
                    Text(
                        text = "动图加载失败",
                        style = typography.titleSmallEmphasized,
                        color = colorScheme.onErrorContainer
                    )
                    Text(
                        text = errorMessage ?: "",
                        style = typography.bodySmall,
                        color = colorScheme.onErrorContainer.copy(alpha = 0.85f)
                    )
                    FilledTonalButton(
                        onClick = { reloadTrigger++ },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = colorScheme.error,
                            contentColor = colorScheme.onError
                        )
                    ) {
                        Icon(painterResource(Res.drawable.refresh), contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("重试下载")
                    }
                }
            }
        }

        // 顶部 Expressive 紧凑悬浮工具栏
        Surface(
            shape = CircleShape,
            color = colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
            contentColor = colorScheme.onSurface,
            tonalElevation = 4.dp,
            shadowElevation = 8.dp,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 14.dp, start = 16.dp, end = 16.dp)
                .height(52.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 8.dp)
            ) {
                // UGOIRA 动图专属芯片标签
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = colorScheme.primaryContainer,
                    contentColor = colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(start = 4.dp, end = 2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "UGOIRA 动图",
                            style = typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        )
                    }
                }

                Text(
                    text = illust.title.ifBlank { "无题" },
                    style = typography.titleSmallEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 220.dp).padding(start = 4.dp, end = 4.dp)
                )

                // 帧与时长指示
                if (decodedFrames.isNotEmpty()) {
                    Text(
                        text = "${currentFrameIndex + 1}/${decodedFrames.size}",
                        style = typography.labelMedium,
                        color = colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }

                // AI 增强入口按钮
                if (onOpenAiEnhance != null) {
                    FilledTonalIconButton(
                        onClick = onOpenAiEnhance,
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(painterResource(Res.drawable.bolt), contentDescription = "AI 增强画质", tint = colorScheme.primary)
                    }
                }

                // 导出动图入口按钮
                if (onOpenExporter != null && decodedFrames.isNotEmpty()) {
                    FilledTonalButton(
                        onClick = { onOpenExporter(decodedFrames) },
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Text("导出动图", style = typography.labelMedium)
                    }
                }

                // 下载原图/压缩包
                FilledTonalIconButton(
                    onClick = onDownload,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(painterResource(Res.drawable.arrow_down), contentDescription = "下载原包")
                }

                // 关闭查看器
                FilledTonalIconButton(
                    onClick = onClose,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(painterResource(Res.drawable.clear), contentDescription = "关闭")
                }
            }
        }

        // 底部 Expressive 悬浮播放控制台
        if (decodedFrames.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = colorScheme.surfaceContainerHigh.copy(alpha = 0.95f),
                contentColor = colorScheme.onSurface,
                tonalElevation = 5.dp,
                shadowElevation = 10.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 20.dp, start = 20.dp, end = 20.dp)
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // 进度条与当前帧快速拖拽
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "${currentFrameIndex + 1}",
                            style = typography.labelSmall,
                            modifier = Modifier.width(32.dp)
                        )
                        Slider(
                            value = currentFrameIndex.toFloat(),
                            onValueChange = {
                                isPlaying = false
                                currentFrameIndex = it.toInt().coerceIn(0, decodedFrames.lastIndex)
                            },
                            valueRange = 0f..(decodedFrames.size - 1).toFloat(),
                            steps = (decodedFrames.size - 2).coerceAtLeast(0),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${decodedFrames.size} 帧",
                            style = typography.labelSmall,
                            color = colorScheme.outline,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }

                    // 播放控制器（播放/暂停、逐帧进退、倍速、循环）
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            // 单帧后退
                            FilledTonalIconButton(
                                onClick = {
                                    isPlaying = false
                                    currentFrameIndex = (currentFrameIndex - 1 + decodedFrames.size) % decodedFrames.size
                                },
                                shapes = IconButtonDefaults.shapes(),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Text("⏮", style = typography.bodyMedium)
                            }

                            // 播放 / 暂停
                            FilledIconButton(
                                onClick = { isPlaying = !isPlaying },
                                shapes = IconButtonDefaults.shapes(),
                                modifier = Modifier.size(42.dp)
                            ) {
                                Text(
                                    text = if (isPlaying) "⏸" else "▶",
                                    style = typography.titleMedium,
                                    color = colorScheme.onPrimary
                                )
                            }

                            // 单帧前进
                            FilledTonalIconButton(
                                onClick = {
                                    isPlaying = false
                                    currentFrameIndex = (currentFrameIndex + 1) % decodedFrames.size
                                },
                                shapes = IconButtonDefaults.shapes(),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Text("⏭", style = typography.bodyMedium)
                            }

                            // 循环播放切换
                            FilterChip(
                                selected = isLooping,
                                onClick = { isLooping = !isLooping },
                                label = { Text(if (isLooping) "循环" else "单次") },
                                modifier = Modifier.height(32.dp)
                            )
                        }

                        // 倍速选择
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val speedOptions = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
                            var showSpeedMenu by remember { mutableStateOf(false) }

                            Box {
                                OutlinedButton(
                                    onClick = { showSpeedMenu = true },
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Text("${speedMultiplier}x", style = typography.labelMedium)
                                }
                                DropdownMenu(
                                    expanded = showSpeedMenu,
                                    onDismissRequest = { showSpeedMenu = false }
                                ) {
                                    speedOptions.forEach { spd ->
                                        DropdownMenuItem(
                                            text = { Text("${spd}x") },
                                            onClick = {
                                                speedMultiplier = spd
                                                showSpeedMenu = false
                                            },
                                            leadingIcon = if (spd == speedMultiplier) {
                                                { Text("✓", color = colorScheme.primary) }
                                            } else null
                                        )
                                    }
                                }
                            }

                            // 帧延时信息
                            val currentDelay = decodedFrames.getOrNull(currentFrameIndex)?.delayMs ?: 0
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = colorScheme.surfaceContainerHighest,
                                modifier = Modifier.padding(start = 4.dp)
                            ) {
                                Text(
                                    text = "${currentDelay}ms",
                                    style = typography.labelSmall,
                                    color = colorScheme.outline,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 加载或下载 Ugoira 动图帧序列（优先读取本地磁盘缓存）
 */
private suspend fun loadOrFetchUgoiraFrames(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    onPhase: (String, Float) -> Unit
): List<PtiloUgoiraDecodedFrame> = withContext(Dispatchers.IO) {
    val cacheBaseDir = File(System.getProperty("user.home"), ".ptilo/ugoira_cache/${illust.id}").also { it.mkdirs() }
    val metaFile = File(cacheBaseDir, "metadata.json")
    val json = Json { ignoreUnknownKeys = true }

    // 1. 如果本地缓存目录已有完备的元数据和解压图片，直接命中读取
    if (metaFile.exists()) {
        onPhase("从本地缓存加载帧序列...", 0.1f)
        val cachedMeta = runCatching {
            json.decodeFromString<UgoiraMetadataDto>(metaFile.readText())
        }.getOrNull()

        if (cachedMeta != null && cachedMeta.frames.isNotEmpty()) {
            val allCachedFilesExist = cachedMeta.frames.all { File(cacheBaseDir, it.file).exists() }
            if (allCachedFilesExist) {
                return@withContext decodeFramesFromDirectory(cacheBaseDir, cachedMeta.frames, onPhase)
            }
        }
    }

    // 2. 本地无缓存，向 Pixiv App API 请求 v1/ugoira/metadata
    onPhase("正在获取 Pixiv 动图元数据...", 0.15f)
    val apiClient = PixivNetworkFactory.createApiClient(settings)
    val metaUrl = "https://app-api.pixiv.net/v1/ugoira/metadata?illust_id=${illust.id}"
    val metaReq = Request.Builder().url(metaUrl).get().build()

    val metadataJsonString = apiClient.newCall(metaReq).execute().use { resp ->
        val body = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) {
            throw java.io.IOException("获取动图元数据失败 (HTTP ${resp.code})")
        }
        body
    }

    val rootObj = json.parseToJsonElement(metadataJsonString).jsonObject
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

    // 3. 使用 ImageClient 下载 zip 压缩包（需带上 Referer: https://app-api.pixiv.net/）
    onPhase("正在下载动图逐帧压缩包...", 0.25f)
    val imageClient = PixivNetworkFactory.createImageClient(settings)
    val zipReq = Request.Builder()
        .url(zipUrl)
        .header("Referer", "https://app-api.pixiv.net/")
        .build()

    val tempZipFile = File(cacheBaseDir, "frames.zip")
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
                val buffer = ByteArray(8192)
                var bytesCopied = 0L
                var read: Int
                while (input.read(buffer).also { read = it } >= 0) {
                    output.write(buffer, 0, read)
                    bytesCopied += read
                    if (contentLength > 0) {
                        val progress = 0.25f + (bytesCopied.toFloat() / contentLength) * 0.45f
                        onPhase("正在下载逐帧包: ${(bytesCopied / 1024)} KB...", progress)
                    }
                }
            }
        }
    }

    // 4. 解压 zip 压缩包至缓存目录
    onPhase("正在解压动图逐帧文件...", 0.75f)
    unzipToDirectory(tempZipFile, cacheBaseDir)
    tempZipFile.delete() // 解压完成后删除临时 zip，节省空间

    // 保存元数据至磁盘
    metaFile.writeText(json.encodeToString(UgoiraMetadataDto.serializer(), metadataDto))

    // 5. 解码并载入 Skia / Compose ImageBitmap
    return@withContext decodeFramesFromDirectory(cacheBaseDir, metadataDto.frames, onPhase)
}

/**
 * 从本地目录将 JPEG 帧解码为 Compose ImageBitmap
 */
private fun decodeFramesFromDirectory(
    dir: File,
    frames: List<UgoiraFrameDto>,
    onPhase: (String, Float) -> Unit
): List<PtiloUgoiraDecodedFrame> {
    val total = frames.size
    return frames.mapIndexed { index, frameDto ->
        val frameFile = File(dir, frameDto.file)
        if (!frameFile.exists()) {
            throw java.io.IOException("动图帧文件不存在: ${frameDto.file}")
        }
        if (index % 5 == 0 || index == total - 1) {
            val progress = 0.8f + (index.toFloat() / total) * 0.2f
            onPhase("正在解码动图帧 (${index + 1}/$total)...", progress)
        }
        val bytes = frameFile.readBytes()
        val skiaImg = SkiaImage.makeFromEncoded(bytes)
        PtiloUgoiraDecodedFrame(
            file = frameDto.file,
            delayMs = frameDto.delay,
            bitmap = skiaImg.toComposeImageBitmap()
        )
    }
}

/**
 * 纯 JVM 标准 Zip 流解压
 */
private fun unzipToDirectory(zipFile: File, targetDir: File) {
    ZipInputStream(zipFile.inputStream().buffered()).use { zis ->
        var entry: ZipEntry?
        while (zis.nextEntry.also { entry = it } != null) {
            val cur = entry ?: break
            val outFile = File(targetDir, cur.name)
            if (cur.isDirectory) {
                outFile.mkdirs()
            } else {
                outFile.parentFile?.mkdirs()
                FileOutputStream(outFile).use { fos ->
                    zis.copyTo(fos)
                }
            }
            zis.closeEntry()
        }
    }
}
