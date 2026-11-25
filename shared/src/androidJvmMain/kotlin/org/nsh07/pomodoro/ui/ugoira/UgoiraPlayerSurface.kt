package org.nsh07.pomodoro.ui.ugoira

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.painterResource
import org.koin.mp.KoinPlatformTools
import org.nsh07.pomodoro.ui.PtiloAsyncImage
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PixivGateway
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.refresh

/**
 * Ugoira 动图播放画布（在有界解码完成前平滑展现封面，杜绝黑屏闪烁）。
 */
@Composable
fun UgoiraPlayerSurface(
    controller: UgoiraPlayerController,
    previewUrl: String,
    settings: PtiloSettings,
    modifier: Modifier = Modifier,
    compactOverlay: Boolean = false
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        val bitmap = controller.currentBitmap
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = "Ugoira Frame ${controller.currentFrameIndex + 1}",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // 首帧解码尚未就绪时，展示静态预览封面打底
            PtiloAsyncImage(
                url = previewUrl,
                settings = settings,
                contentDescription = "封面",
                contentScale = ContentScale.Fit,
                backgroundColor = Color.Transparent,
                modifier = Modifier.fillMaxSize()
            )
        }

        // 加载进度浮层（对齐 Shaft 紧凑半透明进度胶囊）
        AnimatedVisibility(
            visible = controller.isLoading,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colorScheme.surfaceContainerHigh.copy(alpha = 0.90f),
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
                modifier = Modifier.padding(14.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(
                        horizontal = if (compactOverlay) 16.dp else 24.dp,
                        vertical = if (compactOverlay) 12.dp else 18.dp
                    )
                ) {
                    if (controller.downloadProgress > 0.02f) {
                        CircularProgressIndicator(
                            progress = { controller.downloadProgress.coerceIn(0f, 1f) },
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(if (compactOverlay) 28.dp else 36.dp)
                        )
                    } else {
                        CircularProgressIndicator(
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(if (compactOverlay) 28.dp else 36.dp)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = controller.loadingPhase,
                        style = if (compactOverlay) typography.labelMedium else typography.bodyMedium,
                        color = colorScheme.onSurface
                    )
                    if (controller.downloadProgress > 0.02f) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = "${(controller.downloadProgress * 100).toInt()}%",
                            style = typography.labelSmall,
                            color = colorScheme.primary
                        )
                    }
                }
            }
        }

        // 暂停时的中心播放指示（对齐 PiPixiv / Shaft 视觉交互）
        if (!controller.isPlaying && !controller.isLoading && controller.errorMessage == null && controller.currentBitmap != null) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.48f),
                contentColor = Color.White,
                tonalElevation = 4.dp,
                shadowElevation = 8.dp,
                onClick = { controller.togglePlay() },
                modifier = Modifier.size(if (compactOverlay) 54.dp else 68.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Text(
                        text = "▶",
                        style = typography.headlineMedium.copy(fontSize = if (compactOverlay) 22.sp else 28.sp),
                        color = Color.White
                    )
                }
            }
        }

        // 错误重试浮层
        if (controller.errorMessage != null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colorScheme.errorContainer.copy(alpha = 0.96f),
                contentColor = colorScheme.onErrorContainer,
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .padding(16.dp)
                    .widthIn(max = 320.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = controller.errorMessage ?: "加载失败",
                        style = typography.bodySmall,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(8.dp))
                    FilledTonalButton(
                        onClick = { controller.loadSource() },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = colorScheme.error,
                            contentColor = colorScheme.onError
                        )
                    ) {
                        Icon(painterResource(Res.drawable.refresh), contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("重试")
                    }
                }
            }
        }
    }
}

/**
 * 作品详情页内嵌动图播放器（对齐 Shaft `UgoiraPlayerView` 与 PiPixiv `PictureScreen` 内联播放体验）：
 * - 进入详情页即通过共享 [UgoiraEngine] 自动拉取并流畅播放动图，不再停在静态封面首帧；
 * - 右下角提供轻量 Material 3 Expressive 胶囊：显示 `GIF` 帧进度、一键暂停/继续，点击画布直接进全屏看图器并秒开复用缓存。
 */
@Composable
fun InlineUgoiraPlayerBox(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    onOpenFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val pixivGateway = remember {
        runCatching { KoinPlatformTools.defaultContext().getOrNull()?.getOrNull<PixivGateway>() }.getOrNull()
    }
    val controller = remember(illust.id) {
        UgoiraPlayerController(
            illustId = illust.id,
            settings = settings,
            scope = scope,
            pixivGateway = pixivGateway,
            rifeEngine = null,
            autoPlay = true
        )
    }

    androidx.compose.runtime.LaunchedEffect(controller) {
        controller.start()
    }
    DisposableEffect(illust.id) {
        onDispose { controller.release() }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clickable(onClick = onOpenFullscreen)
    ) {
        UgoiraPlayerSurface(
            controller = controller,
            previewUrl = illust.previewUrl,
            settings = settings,
            compactOverlay = true,
            modifier = Modifier.fillMaxSize()
        )

        val totalFrames = controller.scheduler?.frameCount ?: 0
        if (totalFrames > 0 && !controller.isLoading && controller.errorMessage == null) {
            Surface(
                onClick = { controller.togglePlay() },
                shape = CircleShape,
                color = colorScheme.surfaceContainerHigh.copy(alpha = 0.86f),
                contentColor = colorScheme.onSurface,
                border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.35f)),
                tonalElevation = 4.dp,
                shadowElevation = 4.dp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = if (controller.isPlaying) "⏸" else "▶",
                        style = typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = colorScheme.primary
                    )
                    Text(
                        text = "GIF ${controller.currentFrameIndex + 1}/$totalFrames",
                        style = typography.labelSmall,
                        color = colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
