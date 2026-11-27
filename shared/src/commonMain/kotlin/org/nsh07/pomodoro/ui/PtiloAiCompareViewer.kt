package org.nsh07.pomodoro.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.jetbrains.compose.resources.painterResource
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.clear

enum class PtiloAiCompareMode(val label: String) {
    SPLIT("分屏对比"),
    ENHANCED("AI 结果"),
    ORIGINAL("原图")
}

data class PtiloAiEnhancedPage(
    val illustId: Long,
    val pageIndex: Int,
    val originalBitmap: ImageBitmap,
    val enhancedBitmap: ImageBitmap,
    val summary: String,
    val type: PtiloAiEnhanceType,
    val createdAtMs: Long = 0L
) {
    val resolutionTransitionLabel: String
        get() = "${originalBitmap.width}×${originalBitmap.height} → ${enhancedBitmap.width}×${enhancedBitmap.height}"
}

/**
 * 跨查看器共享的 AI 增强结果缓存：
 * 让 AI 画质增强工坊、Classic 全屏查看器（PtiloImageViewerOverlay）与 V3 阅读器（PtiloComicReaderV3Overlay）
 * 无缝共用同一份原图与增强结果，实现点开即看、全屏缩放与原图/AI 分屏对比。
 */
object PtiloAiEnhanceResultStore {
    private const val MAX_ENTRIES = 12

    private val _results = MutableStateFlow<Map<Pair<Long, Int>, PtiloAiEnhancedPage>>(emptyMap())
    val results: StateFlow<Map<Pair<Long, Int>, PtiloAiEnhancedPage>> = _results.asStateFlow()

    fun put(page: PtiloAiEnhancedPage) {
        _results.update { current ->
            val next = LinkedHashMap(current)
            next[page.illustId to page.pageIndex] = page
            while (next.size > MAX_ENTRIES) {
                val eldest = next.keys.firstOrNull() ?: break
                next.remove(eldest)
            }
            next
        }
    }

    fun get(illustId: Long, pageIndex: Int): PtiloAiEnhancedPage? =
        _results.value[illustId to pageIndex]

    fun clear(illustId: Long, pageIndex: Int) {
        _results.update { current -> current - (illustId to pageIndex) }
    }
}

/**
 * 嵌入全屏查看器主画布的 AI 对比渲染器：
 * - 复用外层查看器的缩放、平移、旋转、镜像手势；
 * - 分屏模式下支持左右拖拽分割线实时对比原图与 AI 增强细节。
 */
@Composable
fun PtiloAiComparePageCanvas(
    page: PtiloAiEnhancedPage,
    mode: PtiloAiCompareMode,
    splitPosition: Float,
    onSplitPositionChange: (Float) -> Unit,
    contentScale: ContentScale = ContentScale.Fit,
    modifier: Modifier = Modifier
) {
    when (mode) {
        PtiloAiCompareMode.ORIGINAL -> {
            Image(
                bitmap = page.originalBitmap,
                contentDescription = "原始图像",
                contentScale = contentScale,
                modifier = modifier
            )
        }
        PtiloAiCompareMode.ENHANCED -> {
            Image(
                bitmap = page.enhancedBitmap,
                contentDescription = "AI 增强结果",
                contentScale = contentScale,
                modifier = modifier
            )
        }
        PtiloAiCompareMode.SPLIT -> {
            Canvas(
                modifier = modifier.pointerInput(page.illustId, page.pageIndex) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        onSplitPositionChange((change.position.x / w).coerceIn(0.04f, 0.96f))
                    }
                }
            ) {
                val canvasW = size.width
                val canvasH = size.height
                if (canvasW <= 0f || canvasH <= 0f) return@Canvas

                val orig = page.originalBitmap
                val enh = page.enhancedBitmap

                fun computeFitRect(bmp: ImageBitmap): Pair<IntOffset, IntSize> {
                    val iw = bmp.width.toFloat().coerceAtLeast(1f)
                    val ih = bmp.height.toFloat().coerceAtLeast(1f)
                    val scale = if (contentScale == ContentScale.FillWidth) {
                        canvasW / iw
                    } else {
                        minOf(canvasW / iw, canvasH / ih)
                    }
                    val dw = (iw * scale).toInt().coerceAtLeast(1)
                    val dh = (ih * scale).toInt().coerceAtLeast(1)
                    val ox = ((canvasW - dw) / 2f).toInt()
                    val oy = ((canvasH - dh) / 2f).toInt()
                    return IntOffset(ox, oy) to IntSize(dw, dh)
                }

                val (origOffset, origSize) = computeFitRect(orig)
                drawImage(image = orig, dstOffset = origOffset, dstSize = origSize)

                val splitX = canvasW * splitPosition.coerceIn(0.04f, 0.96f)
                clipRect(left = splitX, top = 0f, right = canvasW, bottom = canvasH) {
                    val (enhOffset, enhSize) = computeFitRect(enh)
                    drawImage(image = enh, dstOffset = enhOffset, dstSize = enhSize)
                }

                drawLine(
                    color = Color.White,
                    start = Offset(splitX, 0f),
                    end = Offset(splitX, canvasH),
                    strokeWidth = 2.5.dp.toPx()
                )
                drawCircle(
                    color = Color.White,
                    radius = 13.dp.toPx(),
                    center = Offset(splitX, canvasH / 2f)
                )
                drawCircle(
                    color = Color(0xFF1A1C19),
                    radius = 5.dp.toPx(),
                    center = Offset(splitX, canvasH / 2f)
                )
            }
        }
    }
}

/**
 * 悬浮于全屏查看器顶部的 AI 对比控制胶囊（支持 分屏对比 / AI 结果 / 原图 切换与退出对比）。
 */
@Composable
fun PtiloAiCompareControlPill(
    page: PtiloAiEnhancedPage,
    mode: PtiloAiCompareMode,
    onSelectMode: (PtiloAiCompareMode) -> Unit,
    onExitCompare: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CircleShape,
        color = colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
        contentColor = colorScheme.onSurface,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            PtiloAiCompareMode.entries.forEach { entry ->
                val selected = entry == mode
                Surface(
                    onClick = { onSelectMode(entry) },
                    shape = CircleShape,
                    color = if (selected) colorScheme.primaryContainer else Color.Transparent,
                    contentColor = if (selected) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant
                ) {
                    Text(
                        text = entry.label,
                        style = typography.labelSmall,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
            Text(
                text = page.resolutionTransitionLabel,
                style = typography.labelSmall,
                color = colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            IconButton(
                onClick = onExitCompare,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    painterResource(Res.drawable.clear),
                    contentDescription = "退出 AI 对比",
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
