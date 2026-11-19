package org.nsh07.pomodoro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.arrow_forward_big
import tomato.shared.generated.resources.clear

/**
 * 全屏多页图片查看器：支持缩放、平移、多页切换与一键原图下载。
 */
@Composable
fun PtiloImageViewerOverlay(
    illust: IllustSummaryDto,
    pageUrls: List<String>,
    settings: PtiloSettings,
    onClose: () -> Unit,
    onDownload: () -> Unit
) {
    val urls = remember(illust.id, pageUrls) {
        pageUrls.ifEmpty { listOf(illust.previewUrl) }
    }
    var pageIndex by remember(illust.id) { mutableIntStateOf(0) }
    var scale by remember(illust.id, pageIndex) { mutableFloatStateOf(1f) }
    var offsetX by remember(illust.id, pageIndex) { mutableFloatStateOf(0f) }
    var offsetY by remember(illust.id, pageIndex) { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xEB0E100C))
            .pointerInput(illust.id, pageIndex) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val nextScale = (scale * zoom).coerceIn(0.6f, 4.5f)
                    scale = nextScale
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
        PtiloAsyncImage(
            url = urls.getOrElse(pageIndex) { "" },
            settings = settings,
            contentDescription = illust.title,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .padding(56.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offsetX
                    translationY = offsetY
                }
        )

        // 顶部悬浮操作胶囊
        Surface(
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 18.dp),
            shape = CircleShape,
            color = colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
            tonalElevation = 4.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "${illust.title.ifBlank { "无题" }} (${pageIndex + 1}/${urls.size})",
                    style = typography.titleSmall
                )
                TextButton(onClick = { scale = (scale - 0.25f).coerceAtLeast(0.6f) }) { Text("-") }
                Text("${(scale * 100).toInt()}%", style = typography.labelMedium)
                TextButton(onClick = { scale = (scale + 0.25f).coerceAtMost(4.5f) }) { Text("+") }
                FilledTonalIconButton(onClick = onDownload, shapes = IconButtonDefaults.shapes()) {
                    Icon(painterResource(Res.drawable.arrow_down), contentDescription = "下载原图")
                }
                FilledTonalIconButton(onClick = onClose, shapes = IconButtonDefaults.shapes()) {
                    Icon(painterResource(Res.drawable.clear), contentDescription = "关闭")
                }
            }
        }

        if (urls.size > 1) {
            if (pageIndex > 0) {
                FilledTonalIconButton(
                    onClick = { pageIndex-- },
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.align(Alignment.CenterStart).padding(start = 20.dp)
                ) {
                    Icon(painterResource(Res.drawable.arrow_back), contentDescription = "上一页")
                }
            }
            if (pageIndex < urls.lastIndex) {
                FilledTonalIconButton(
                    onClick = { pageIndex++ },
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 20.dp)
                ) {
                    Icon(painterResource(Res.drawable.arrow_forward_big), contentDescription = "下一页")
                }
            }
        }
    }
}
