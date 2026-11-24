package org.nsh07.pomodoro.ui.ugoira

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.PtiloAsyncImage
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
    modifier: Modifier = Modifier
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
                modifier = Modifier.fillMaxSize()
            )
        }

        // 加载进度浮层（带毛玻璃或半透明背景）
        AnimatedVisibility(
            visible = controller.isLoading,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
                modifier = Modifier.padding(16.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp)
                ) {
                    CircularProgressIndicator(
                        progress = { if (controller.downloadProgress > 0f) controller.downloadProgress else 0.5f },
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = controller.loadingPhase,
                        style = typography.bodyMedium,
                        color = colorScheme.onSurface
                    )
                    if (controller.downloadProgress > 0f) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${(controller.downloadProgress * 100).toInt()}%",
                            style = typography.labelSmall,
                            color = colorScheme.primary
                        )
                    }
                }
            }
        }

        // 暂停时的中心播放指示（对齐 PiPixiv 视觉交互）
        if (!controller.isPlaying && !controller.isLoading && controller.errorMessage == null && controller.currentBitmap != null) {
            Surface(
                shape = androidx.compose.foundation.shape.CircleShape,
                color = Color.Black.copy(alpha = 0.45f),
                contentColor = Color.White,
                tonalElevation = 4.dp,
                shadowElevation = 8.dp,
                onClick = { controller.togglePlay() },
                modifier = Modifier.size(68.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Text(
                        text = "▶",
                        style = typography.headlineMedium.copy(fontSize = 28.sp),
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
                    .widthIn(max = 340.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    Text(
                        text = controller.errorMessage ?: "加载失败",
                        style = typography.bodyMedium,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Spacer(Modifier.height(10.dp))
                    FilledTonalButton(
                        onClick = { controller.loadSource() },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = colorScheme.error,
                            contentColor = colorScheme.onError
                        )
                    ) {
                        Icon(painterResource(Res.drawable.refresh), contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("重试")
                    }
                }
            }
        }
    }
}
