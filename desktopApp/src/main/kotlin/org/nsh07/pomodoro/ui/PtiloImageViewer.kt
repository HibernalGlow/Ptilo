package org.nsh07.pomodoro.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.arrow_forward_big
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.folder
import tomato.shared.generated.resources.gavel
import tomato.shared.generated.resources.globe

/**
 * 全屏多页图片查看器（Material 3 Expressive 规范）：
 * - 顶部使用紧凑胶囊悬浮操作条
 * - 缩放按钮采用 `motionScheme.fastSpatialSpec()` 弹性缩放，`graphicsLayer` 零重组变换
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PtiloImageViewerOverlay(
    illust: IllustSummaryDto,
    pageUrls: List<String>,
    initialPage: Int = 0,
    settings: PtiloSettings,
    onClose: () -> Unit,
    onDownload: () -> Unit
) {
    val urls = remember(illust.id, pageUrls) {
        pageUrls.ifEmpty { listOf(illust.previewUrl) }
    }
    var pageIndex by remember(illust.id, initialPage) { mutableIntStateOf(initialPage.coerceIn(0, (urls.size - 1).coerceAtLeast(0))) }
    var targetScale by remember(illust.id, pageIndex) { mutableFloatStateOf(1f) }
    var offsetX by remember(illust.id, pageIndex) { mutableFloatStateOf(0f) }
    var offsetY by remember(illust.id, pageIndex) { mutableFloatStateOf(0f) }
    var showMuteDialog by remember { mutableStateOf(false) }
    var showReverseSearchDialog by remember { mutableStateOf(false) }
    val watchLaterItems by PtiloWatchLaterStore.items.collectAsState()
    val isWatchLater = remember(watchLaterItems, illust.id) {
        watchLaterItems.any { it.id == illust.id }
    }

    val animatedScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "viewerScale"
    )

    // 预加载相邻页，切页零等待
    LaunchedEffect(illust.id, pageIndex, urls) {
        val neighbors = listOfNotNull(urls.getOrNull(pageIndex + 1), urls.getOrNull(pageIndex - 1))
        if (neighbors.isNotEmpty()) PtiloDesktopImageCache.prefetch(neighbors, settings, maxCount = 2)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xEB0E100C))
            .pointerInput(illust.id, pageIndex) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val nextScale = (targetScale * zoom).coerceIn(0.6f, 4.5f)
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
        PtiloAsyncImage(
            url = urls.getOrElse(pageIndex) { "" },
            settings = settings,
            contentDescription = illust.title,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 56.dp, vertical = 72.dp)
                .graphicsLayer {
                    scaleX = animatedScale
                    scaleY = animatedScale
                    translationX = offsetX
                    translationY = offsetY
                }
        )

        // 顶部 Expressive 紧凑悬浮胶囊工具栏
        Surface(
            shape = CircleShape,
            color = colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
            contentColor = colorScheme.onSurface,
            tonalElevation = 3.dp,
            shadowElevation = 6.dp,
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
                Text(
                    text = "${illust.title.ifBlank { "无题" }} (${pageIndex + 1}/${urls.size})",
                    style = typography.titleSmallEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 260.dp).padding(start = 8.dp, end = 4.dp)
                )
                FilledTonalIconButton(
                    onClick = { targetScale = (targetScale - 0.25f).coerceAtLeast(0.6f) },
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(36.dp)
                ) {
                    Text("-", style = typography.titleMedium)
                }
                Text(
                    text = "${(targetScale * 100).toInt()}%",
                    style = typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                FilledTonalIconButton(
                    onClick = { targetScale = (targetScale + 0.25f).coerceAtMost(4.5f) },
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(36.dp)
                ) {
                    Text("+", style = typography.titleMedium)
                }
                FilledTonalIconButton(
                    onClick = onDownload,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(painterResource(Res.drawable.arrow_down), contentDescription = "下载原图")
                }
                FilledTonalIconButton(
                    onClick = { PtiloWatchLaterStore.toggle(illust) },
                    shapes = IconButtonDefaults.shapes(),
                    colors = if (isWatchLater) IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = colorScheme.primaryContainer,
                        contentColor = colorScheme.onPrimaryContainer
                    ) else IconButtonDefaults.filledTonalIconButtonColors(),
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(painterResource(Res.drawable.folder), contentDescription = "稍后再看")
                }
                FilledTonalIconButton(
                    onClick = { showReverseSearchDialog = true },
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(painterResource(Res.drawable.globe), contentDescription = "以图搜图")
                }
                FilledTonalIconButton(
                    onClick = { showMuteDialog = true },
                    shapes = IconButtonDefaults.shapes(),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = colorScheme.errorContainer.copy(alpha = 0.5f),
                        contentColor = colorScheme.error
                    ),
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(painterResource(Res.drawable.gavel), contentDescription = "快捷屏蔽")
                }
                FilledTonalIconButton(
                    onClick = onClose,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(38.dp)
                ) {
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

        if (showMuteDialog) {
            PtiloMuteDialog(illust = illust, settings = settings, onDismiss = { showMuteDialog = false })
        }
        if (showReverseSearchDialog) {
            PtiloReverseSearchDialog(illust = illust, settings = settings, onDismiss = { showReverseSearchDialog = false })
        }
    }
}
