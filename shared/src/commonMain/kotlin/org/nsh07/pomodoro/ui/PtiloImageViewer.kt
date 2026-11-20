package org.nsh07.pomodoro.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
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
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.folder
import tomato.shared.generated.resources.gavel
import tomato.shared.generated.resources.globe

/**
 * 全屏多页图片与 Ugoira 动图查看器（Material 3 Expressive 规范）：
 * - 动图模式：自动加载 Ugoira 交互式 Canvas 逐帧播放器、倍速、循环与帧导出
 * - 静态图模式：高保真缩放、相邻页预加载、双指平移，大图解码完成前保留缩略图，切换无缝
 * - 底部紧凑悬浮操作条集成 AI 增强（超分放大、漫画汉化与智能抠图）与动图导出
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
    // 弹窗状态与附加功能
    var showAiEnhanceDialog by remember { mutableStateOf(false) }
    var showUgoiraExportDialog by remember { mutableStateOf(false) }
    var exportFrames by remember { mutableStateOf<List<PtiloUgoiraDecodedFrame>>(emptyList()) }
    var showMuteDialog by remember { mutableStateOf(false) }
    var showReverseSearchDialog by remember { mutableStateOf(false) }
    val watchLaterItems by PtiloWatchLaterStore.items.collectAsState()
    val isWatchLater = remember(watchLaterItems, illust.id) {
        watchLaterItems.any { it.id == illust.id }
    }

    // 判断作品是否为动图 (Ugoira)
    val isUgoira = remember(illust.id) {
        illust.isUgoira || illust.type.equals("ugoira", ignoreCase = true) || illust.tags.any {
            it.contains("うごイラ") || it.equals("ugoira", ignoreCase = true) || it.contains("动图") || it.contains("動图")
        }
    }

    if (isUgoira) {
        // 渲染 Ugoira 动图专属播放器
        PtiloUgoiraPlayer(
            illust = illust,
            settings = settings,
            onClose = onClose,
            onDownload = onDownload,
            onOpenAiEnhance = { showAiEnhanceDialog = true },
            onOpenExporter = { frames ->
                exportFrames = frames
                showUgoiraExportDialog = true
            }
        )
    } else {
        // 渲染普通插画 / 漫画多页查看器
        val urls = remember(illust.id, pageUrls) {
            pageUrls.ifEmpty { listOf(illust.previewUrl) }
        }
        var pageIndex by remember(illust.id, initialPage) {
            mutableIntStateOf(initialPage.coerceIn(0, (urls.size - 1).coerceAtLeast(0)))
        }
        var targetScale by remember(illust.id, pageIndex) { mutableFloatStateOf(1f) }
        var offsetX by remember(illust.id, pageIndex) { mutableFloatStateOf(0f) }
        var offsetY by remember(illust.id, pageIndex) { mutableFloatStateOf(0f) }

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
                placeholderUrl = if (pageIndex == 0) illust.previewUrl else null,
                backgroundColor = Color.Transparent,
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

            // 底部 Expressive 操作条：标题、缩放与全部功能按钮都在拇指可及处，并避开系统导航栏
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                contentColor = colorScheme.onSurface,
                tonalElevation = 3.dp,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 12.dp)
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${illust.title.ifBlank { "无题" }} (${pageIndex + 1}/${urls.size})",
                            style = typography.titleSmallEmphasized,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(start = 8.dp, end = 8.dp)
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
                            onClick = onClose,
                            shapes = IconButtonDefaults.shapes(),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(painterResource(Res.drawable.clear), contentDescription = "关闭")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // AI 增强入口按钮
                        FilledTonalIconButton(
                            onClick = { showAiEnhanceDialog = true },
                            shapes = IconButtonDefaults.shapes(),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(painterResource(Res.drawable.bolt), contentDescription = "AI 增强画质", tint = colorScheme.primary)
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

    // 动图导出弹窗
    if (showUgoiraExportDialog && exportFrames.isNotEmpty()) {
        PtiloUgoiraExportDialog(
            illust = illust,
            frames = exportFrames,
            onDismiss = { showUgoiraExportDialog = false }
        )
    }

    // AI 画质增强工坊弹窗
    if (showAiEnhanceDialog) {
        val currentPreviewBitmap = PtiloDesktopImageCache.peek(illust.previewUrl)
        PtiloAiEnhanceDialog(
            illust = illust,
            settings = settings,
            previewBitmap = currentPreviewBitmap,
            onDismiss = { showAiEnhanceDialog = false }
        )
    }
}
}
