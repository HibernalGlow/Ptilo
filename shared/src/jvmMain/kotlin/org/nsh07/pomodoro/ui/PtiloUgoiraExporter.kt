package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.contracts.IllustSummaryDto
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.folder
import java.awt.Desktop
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageReader
import javax.imageio.ImageTypeSpecifier
import javax.imageio.ImageWriter
import javax.imageio.metadata.IIOMetadataNode
import javax.imageio.stream.FileImageOutputStream

/**
 * 动图导出目标格式
 */
enum class PtiloUgoiraExportFormat(val displayName: String, val extension: String, val description: String) {
    GIF("动态 GIF", "gif", "兼容性极佳，支持网页与社交软件直接发送"),
    APNG("无损 APNG", "png", "全彩 24 位/32 位无损画质，无颜色阶梯与颗粒感"),
    WEBP("WebP 序列", "webp", "现代化高效压缩格式，附带 animation.json 帧定义"),
    ZIP("逐帧 Zip 包", "zip", "原始逐帧图片与 Pixiv 标准帧延时配置文件")
}

/**
 * Ugoira 动图导出对话框（Material 3 Expressive 风格）：
 * - 支持 GIF / APNG / WebP / Zip 四种格式导出
 * - 导出画质与缩放选择（100% 原始、75% 平衡、50% 紧凑）
 * - 倍速控制（0.5x..2.0x）
 * - 实时逐帧编码进度指示
 * - 导出完成后提供一键在系统文件管理器（Finder / Explorer）中定位
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
actual fun PtiloUgoiraExportDialog(
    illust: IllustSummaryDto,
    frames: List<PtiloUgoiraDecodedFrame>,
    onDismiss: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()

    var selectedFormat by remember { mutableStateOf(PtiloUgoiraExportFormat.GIF) }
    var scalePercentage by remember { mutableIntStateOf(100) } // 100%, 75%, 50%
    var speedMultiplier by remember { mutableFloatStateOf(1.0f) }

    // 默认输出目录：~/Pictures/Ptilo 或系统默认下载目录
    val defaultDir = remember {
        val userHome = System.getProperty("user.home")
        val picturesDir = File(userHome, "Pictures/Ptilo").also { it.mkdirs() }
        picturesDir.absolutePath
    }
    var outputDirPath by remember { mutableStateOf(defaultDir) }

    // 导出状态
    var isExporting by remember { mutableStateOf(false) }
    var exportProgress by remember { mutableFloatStateOf(0f) }
    var statusText by remember { mutableStateOf("") }
    var completedFile by remember { mutableStateOf<File?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = { if (!isExporting) onDismiss() }) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            shadowElevation = 12.dp,
            modifier = Modifier.widthIn(min = 480.dp, max = 560.dp).padding(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 顶部标题与关闭
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "导出动图 (Export Ugoira)",
                            style = typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${illust.title.ifBlank { "无题" }} (${frames.size} 帧)",
                            style = typography.bodySmall,
                            color = colorScheme.outline,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    FilledTonalIconButton(
                        onClick = onDismiss,
                        enabled = !isExporting,
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(painterResource(Res.drawable.clear), contentDescription = "关闭")
                    }
                }

                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.5f))

                if (completedFile != null) {
                    // 导出完成结果展示
                    val file = completedFile!!
                    val sizeMb = String.format("%.2f MB", file.length() / (1024f * 1024f))
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.primaryContainer,
                            modifier = Modifier.size(56.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painterResource(Res.drawable.check),
                                    contentDescription = null,
                                    tint = colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }

                        Text(
                            text = "导出成功！",
                            style = typography.titleSmallEmphasized,
                            color = colorScheme.primary
                        )

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colorScheme.surfaceContainerHighest,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = file.name,
                                    style = typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "大小: $sizeMb  •  格式: ${selectedFormat.displayName}",
                                    style = typography.bodySmall,
                                    color = colorScheme.outline
                                )
                                Text(
                                    text = file.absolutePath,
                                    style = typography.labelSmall,
                                    color = colorScheme.outline.copy(alpha = 0.8f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        if (Desktop.isDesktopSupported()) {
                                            Desktop.getDesktop().open(file.parentFile)
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(painterResource(Res.drawable.folder), contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("在文件夹中显示")
                            }

                            Button(
                                onClick = onDismiss,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("完成")
                            }
                        }
                    }
                } else {
                    // 配置面板
                    // 1. 格式选择
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(text = "导出格式", style = typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            PtiloUgoiraExportFormat.entries.forEach { fmt ->
                                FilterChip(
                                    selected = selectedFormat == fmt,
                                    onClick = { selectedFormat = fmt },
                                    label = { Text(fmt.displayName) },
                                    enabled = !isExporting,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        Text(
                            text = selectedFormat.description,
                            style = typography.bodySmall,
                            color = colorScheme.outline
                        )
                    }

                    // 2. 分辨率缩放
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(text = "输出画质与缩放", style = typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            listOf(
                                100 to "100% 原始尺寸",
                                75 to "75% 平衡画质",
                                50 to "50% 紧凑体积"
                            ).forEach { (scale, label) ->
                                FilterChip(
                                    selected = scalePercentage == scale,
                                    onClick = { scalePercentage = scale },
                                    label = { Text(label) },
                                    enabled = !isExporting,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // 3. 倍速选择
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(text = "播放速度", style = typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            listOf(0.5f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                                FilterChip(
                                    selected = speedMultiplier == spd,
                                    onClick = { speedMultiplier = spd },
                                    label = { Text("${spd}x") },
                                    enabled = !isExporting,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // 4. 输出路径
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(text = "保存位置", style = typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = colorScheme.surfaceContainerHighest,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = outputDirPath,
                                    style = typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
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

                    // 导出进度条
                    if (isExporting) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(text = statusText, style = typography.bodySmall)
                                Text(
                                    text = "${(exportProgress * 100).toInt()}%",
                                    style = typography.labelSmall,
                                    color = colorScheme.primary
                                )
                            }
                            LinearProgressIndicator(
                                progress = { exportProgress },
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape)
                            )
                        }
                    }

                    // 底部操作按钮
                    Row(
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    ) {
                        TextButton(
                            onClick = onDismiss,
                            enabled = !isExporting
                        ) {
                            Text("取消")
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                isExporting = true
                                errorMessage = null
                                exportProgress = 0f
                                statusText = "准备导出..."

                                coroutineScope.launch {
                                    try {
                                        val output = performUgoiraExport(
                                            illust = illust,
                                            frames = frames,
                                            format = selectedFormat,
                                            scale = scalePercentage / 100f,
                                            speedMultiplier = speedMultiplier,
                                            outputDir = File(outputDirPath),
                                            onProgress = { phase, prog ->
                                                statusText = phase
                                                exportProgress = prog
                                            }
                                        )
                                        completedFile = output
                                        isExporting = false
                                    } catch (e: Exception) {
                                        errorMessage = e.message ?: "导出失败"
                                        isExporting = false
                                    }
                                }
                            },
                            enabled = !isExporting
                        ) {
                            Text(if (isExporting) "正在导出..." else "开始导出")
                        }
                    }
                }
            }
        }
    }
}

/**
 * 执行 Ugoira 动图序列导出核心逻辑
 */
private suspend fun performUgoiraExport(
    illust: IllustSummaryDto,
    frames: List<PtiloUgoiraDecodedFrame>,
    format: PtiloUgoiraExportFormat,
    scale: Float,
    speedMultiplier: Float,
    outputDir: File,
    onProgress: (String, Float) -> Unit
): File = withContext(Dispatchers.IO) {
    outputDir.mkdirs()
    val baseName = "${illust.id}_${illust.title.replace(Regex("[^a-zA-Z0-9\\u4e00-\\u9fa5_\\-]"), "_").take(30)}"
    val targetFile = File(outputDir, "$baseName.${format.extension}")

    // 本地缓存目录（含原始 JPEG 帧）
    val cacheDir = File(System.getProperty("user.home"), ".ptilo/ugoira_cache/${illust.id}")

    when (format) {
        PtiloUgoiraExportFormat.GIF -> {
            exportToAnimatedGif(frames, cacheDir, targetFile, scale, speedMultiplier, onProgress)
        }
        PtiloUgoiraExportFormat.APNG -> {
            exportToApng(frames, cacheDir, targetFile, scale, speedMultiplier, onProgress)
        }
        PtiloUgoiraExportFormat.WEBP -> {
            exportToWebpSequence(illust, frames, cacheDir, outputDir, baseName, onProgress)
        }
        PtiloUgoiraExportFormat.ZIP -> {
            exportToZip(illust, frames, cacheDir, targetFile, onProgress)
        }
    }

    targetFile
}

/**
 * 导出动态 GIF（利用 Java 原生 ImageIO GIF 写入器，支持帧延迟与 Netscape 2.0 无限循环）
 */
private fun exportToAnimatedGif(
    frames: List<PtiloUgoiraDecodedFrame>,
    cacheDir: File,
    outputFile: File,
    scale: Float,
    speedMultiplier: Float,
    onProgress: (String, Float) -> Unit
) {
    val writers = ImageIO.getImageWritersByFormatName("gif")
    if (!writers.hasNext()) {
        throw java.io.IOException("系统未找到 GIF 图像写入器")
    }
    val writer: ImageWriter = writers.next()
    val ios = FileImageOutputStream(outputFile)
    writer.output = ios
    writer.prepareWriteSequence(null)

    val total = frames.size

    try {
        frames.forEachIndexed { index, frame ->
            onProgress("正在编码 GIF (${index + 1}/$total 帧)...", index.toFloat() / total)

            // 读取或缩放帧图像
            val originalBmp = readFrameBufferedImage(cacheDir, frame)
            val scaledBmp = if (scale < 0.99f) resizeBufferedImage(originalBmp, scale) else originalBmp

            // 转为标准 8 位颜色索引图以保证 GIF 写入效率与品质
            val rgbBmp = BufferedImage(scaledBmp.width, scaledBmp.height, BufferedImage.TYPE_INT_RGB)
            val g2d = rgbBmp.createGraphics()
            g2d.drawImage(scaledBmp, 0, 0, null)
            g2d.dispose()

            val iioImage = createGifIIOImage(
                writer = writer,
                image = rgbBmp,
                delayMs = frame.delayMs,
                speedMultiplier = speedMultiplier,
                isFirstFrame = (index == 0)
            )
            writer.writeToSequence(iioImage, null)
        }
        writer.endWriteSequence()
    } finally {
        ios.close()
        writer.dispose()
    }

    onProgress("GIF 动图合成完毕！", 1.0f)
}

/**
 * 配置 GIF 序列的单帧 Metadata（延时毫秒与无限循环扩展头）
 */
private fun createGifIIOImage(
    writer: ImageWriter,
    image: BufferedImage,
    delayMs: Int,
    speedMultiplier: Float,
    isFirstFrame: Boolean
): IIOImage {
    val imageType = ImageTypeSpecifier.createFromRenderedImage(image)
    val metadata = writer.getDefaultImageMetadata(imageType, null)
    val metaFormat = metadata.nativeMetadataFormatName
    val root = metadata.getAsTree(metaFormat) as IIOMetadataNode

    // 寻找或创建 GraphicControlExtension 节点以注入帧延迟 (单位为 1/100 秒)
    var gceNode: IIOMetadataNode? = null
    for (i in 0 until root.length) {
        if (root.item(i).nodeName.equals("GraphicControlExtension", ignoreCase = true)) {
            gceNode = root.item(i) as IIOMetadataNode
            break
        }
    }
    if (gceNode == null) {
        gceNode = IIOMetadataNode("GraphicControlExtension")
        root.appendChild(gceNode)
    }

    val delayHundredths = ((delayMs / speedMultiplier) / 10).toInt().coerceAtLeast(1)
    gceNode.setAttribute("disposalMethod", "restoreToBackgroundColor")
    gceNode.setAttribute("userInputFlag", "FALSE")
    gceNode.setAttribute("transparentColorFlag", "FALSE")
    gceNode.setAttribute("delayTime", delayHundredths.toString())
    gceNode.setAttribute("transparentColorIndex", "0")

    // 首帧注入 Netscape 2.0 ApplicationExtension 实现无缝无限循环
    if (isFirstFrame) {
        val appExts = IIOMetadataNode("ApplicationExtensions")
        val appExt = IIOMetadataNode("ApplicationExtension")
        appExt.setAttribute("applicationID", "NETSCAPE")
        appExt.setAttribute("authenticationCode", "2.0")
        appExt.userObject = byteArrayOf(0x01, 0x00, 0x00) // 0x0000 = 无限循环
        appExts.appendChild(appExt)
        root.appendChild(appExts)
    }

    metadata.setFromTree(metaFormat, root)
    return IIOImage(image, null, metadata)
}

/**
 * 导出无损 APNG（全彩 24 位/32 位标准 Animated PNG，支持透明度与高帧率）
 */
private fun exportToApng(
    frames: List<PtiloUgoiraDecodedFrame>,
    cacheDir: File,
    outputFile: File,
    scale: Float,
    speedMultiplier: Float,
    onProgress: (String, Float) -> Unit
) {
    val total = frames.size
    val firstFrameBmp = readFrameBufferedImage(cacheDir, frames[0])
    val scaledFirst = if (scale < 0.99f) resizeBufferedImage(firstFrameBmp, scale) else firstFrameBmp

    val width = scaledFirst.width
    val height = scaledFirst.height

    FileOutputStream(outputFile).use { fos ->
        val dos = DataOutputStream(fos)

        // 1. PNG 签名 (8 字节)
        dos.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))

        // 2. IHDR Chunk
        val ihdrData = ByteBuffer.allocate(13).apply {
            putInt(width)
            putInt(height)
            put(8.toByte()) // bit depth
            put(6.toByte()) // RGBA color type
            put(0.toByte()) // compression
            put(0.toByte()) // filter
            put(0.toByte()) // interlace
        }.array()
        writePngChunk(dos, "IHDR", ihdrData)

        // 3. acTL Chunk (Animation Control)
        val actlData = ByteBuffer.allocate(8).apply {
            putInt(total) // num_frames
            putInt(0)     // num_plays: 0 = 无限循环
        }.array()
        writePngChunk(dos, "acTL", actlData)

        var sequenceNumber = 0

        // 4. 逐帧写入 fcTL 与图像数据 (首帧用 IDAT，后续帧用 fdAT)
        frames.forEachIndexed { index, frame ->
            onProgress("正在生成 APNG (${index + 1}/$total 帧)...", index.toFloat() / total)

            val frameBmp = if (index == 0) scaledFirst else {
                val orig = readFrameBufferedImage(cacheDir, frame)
                if (scale < 0.99f) resizeBufferedImage(orig, scale) else orig
            }

            // 计算帧延迟 (分母 1000 即毫秒)
            val effectiveDelayMs = ((frame.delayMs / speedMultiplier).toInt()).coerceAtLeast(10)

            // fcTL Chunk (Frame Control)
            val fctlData = ByteBuffer.allocate(26).apply {
                putInt(sequenceNumber++)
                putInt(width)
                putInt(height)
                putInt(0) // x_offset
                putInt(0) // y_offset
                putShort(effectiveDelayMs.toShort()) // delay_num
                putShort(1000.toShort())            // delay_den (1000 = ms)
                put(0.toByte()) // dispose_op: none
                put(0.toByte()) // blend_op: source
            }.array()
            writePngChunk(dos, "fcTL", fctlData)

            // 将单帧渲染为 PNG 内存字节流提取其 IDAT 数据
            val framePngBytes = ByteArrayOutputStream().use { baos ->
                ImageIO.write(frameBmp, "png", baos)
                baos.toByteArray()
            }
            val idatBytesList = extractIdatBytes(framePngBytes)

            idatBytesList.forEach { idat ->
                if (index == 0) {
                    writePngChunk(dos, "IDAT", idat)
                } else {
                    val fdatData = ByteBuffer.allocate(4 + idat.size).apply {
                        putInt(sequenceNumber++)
                        put(idat)
                    }.array()
                    writePngChunk(dos, "fdAT", fdatData)
                }
            }
        }

        // 5. IEND Chunk
        writePngChunk(dos, "IEND", ByteArray(0))
        dos.flush()
    }

    onProgress("APNG 动图导出完毕！", 1.0f)
}

/**
 * 写入标准带 CRC32 校验的 PNG Chunk
 */
private fun writePngChunk(dos: DataOutputStream, type: String, data: ByteArray) {
    dos.writeInt(data.size)
    val typeBytes = type.toByteArray(Charsets.US_ASCII)
    dos.write(typeBytes)
    dos.write(data)

    val crc = CRC32()
    crc.update(typeBytes)
    crc.update(data)
    dos.writeInt(crc.value.toInt())
}

/**
 * 从普通 PNG 文件字节中提取 IDAT 数据块内容
 */
private fun extractIdatBytes(pngBytes: ByteArray): List<ByteArray> {
    val idats = mutableListOf<ByteArray>()
    var offset = 8 // 跳过 PNG 头部 8 字节
    val buffer = ByteBuffer.wrap(pngBytes)

    while (offset + 8 <= pngBytes.size) {
        val length = buffer.getInt(offset)
        val type = String(pngBytes, offset + 4, 4, Charsets.US_ASCII)
        if (type == "IDAT") {
            val chunkData = ByteArray(length)
            System.arraycopy(pngBytes, offset + 8, chunkData, 0, length)
            idats.add(chunkData)
        }
        offset += 12 + length // 4 字节长 + 4 字节类型 + 数据长 + 4 字节 CRC
    }
    return idats
}

/**
 * 导出 WebP 序列与 JSON 配置
 */
private fun exportToWebpSequence(
    illust: IllustSummaryDto,
    frames: List<PtiloUgoiraDecodedFrame>,
    cacheDir: File,
    outputDir: File,
    baseName: String,
    onProgress: (String, Float) -> Unit
) {
    val targetFolder = File(outputDir, "${baseName}_webp").also { it.mkdirs() }
    val total = frames.size

    frames.forEachIndexed { index, frame ->
        onProgress("正在导出 WebP 帧 (${index + 1}/$total)...", index.toFloat() / total)
        val sourceFile = File(cacheDir, frame.file)
        val targetWebpFile = File(targetFolder, frame.file.replace(".jpg", ".webp"))
        val bmp = if (sourceFile.exists()) ImageIO.read(sourceFile) else readFrameBufferedImage(cacheDir, frame)
        ImageIO.write(bmp, "webp", targetWebpFile)
    }

    // 写入 animation.json 帧定义
    val animJson = File(targetFolder, "animation.json")
    val jsonContent = buildString {
        append("{\n  \"illust_id\": ${illust.id},\n  \"title\": \"${illust.title}\",\n  \"frames\": [\n")
        frames.forEachIndexed { i, f ->
            append("    {\"file\": \"${f.file.replace(".jpg", ".webp")}\", \"delay\": ${f.delayMs}}")
            if (i < frames.lastIndex) append(",")
            append("\n")
        }
        append("  ]\n}")
    }
    animJson.writeText(jsonContent)
    onProgress("WebP 动图序列导出完毕！", 1.0f)
}

/**
 * 导出逐帧 Zip 压缩包（包含原始帧图片与标准 animation.json 元数据）
 */
private fun exportToZip(
    illust: IllustSummaryDto,
    frames: List<PtiloUgoiraDecodedFrame>,
    cacheDir: File,
    outputFile: File,
    onProgress: (String, Float) -> Unit
) {
    val total = frames.size
    ZipOutputStream(FileOutputStream(outputFile).buffered()).use { zos ->
        frames.forEachIndexed { index, frame ->
            onProgress("正在打包 Zip 帧 (${index + 1}/$total)...", index.toFloat() / total)
            val frameFile = File(cacheDir, frame.file)
            val bytes = if (frameFile.exists()) frameFile.readBytes() else {
                ByteArrayOutputStream().use { baos ->
                    val bmp = readFrameBufferedImage(cacheDir, frame)
                    ImageIO.write(bmp, "jpg", baos)
                    baos.toByteArray()
                }
            }
            zos.putNextEntry(ZipEntry(frame.file))
            zos.write(bytes)
            zos.closeEntry()
        }

        // 写入 animation.json
        val animJsonBytes = buildString {
            append("{\n  \"illust_id\": ${illust.id},\n  \"title\": \"${illust.title}\",\n  \"frames\": [\n")
            frames.forEachIndexed { i, f ->
                append("    {\"file\": \"${f.file}\", \"delay\": ${f.delayMs}}")
                if (i < frames.lastIndex) append(",")
                append("\n")
            }
            append("  ]\n}")
        }.toByteArray(Charsets.UTF_8)

        zos.putNextEntry(ZipEntry("animation.json"))
        zos.write(animJsonBytes)
        zos.closeEntry()
    }
    onProgress("Zip 逐帧包导出完毕！", 1.0f)
}

/**
 * 安全读取帧图像为 BufferedImage
 */
private fun readFrameBufferedImage(cacheDir: File, frame: PtiloUgoiraDecodedFrame): BufferedImage {
    val file = File(cacheDir, frame.file)
    if (file.exists()) {
        val read = ImageIO.read(file)
        if (read != null) return read
    }
    // 降级使用内置空图片
    return BufferedImage(400, 400, BufferedImage.TYPE_INT_RGB)
}

/**
 * 双线性插值平滑缩放 BufferedImage
 */
private fun resizeBufferedImage(source: BufferedImage, scale: Float): BufferedImage {
    val targetWidth = (source.width * scale).toInt().coerceAtLeast(1)
    val targetHeight = (source.height * scale).toInt().coerceAtLeast(1)
    val target = BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_RGB)
    val g2d: Graphics2D = target.createGraphics()
    g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
    g2d.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
    g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    g2d.drawImage(source, 0, 0, targetWidth, targetHeight, null)
    g2d.dispose()
    return target
}
