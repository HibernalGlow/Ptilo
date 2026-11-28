package org.nsh07.pomodoro.ui.booru

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.PtiloAsyncImage
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.infrastructure.mediaplayer.LocalPtiloVideoPlayerBackend
import org.ptilo.infrastructure.mediaplayer.PtiloVideoPlaybackSnapshot

/**
 * Material 3 Expressive 风格模块化跨平台视频播放组件：
 * - 通过 `:infrastructure:media-player` 的 [LocalPtiloVideoPlayerBackend] 接入 `open-ani/mediamp` (Desktop libmpv + Android ExoPlayer)
 * - 原生支持 WebM (VP8/VP9) 与 MP4 (H.264/HEVC/AV1)，透传 Booru Referer/Cookie/User-Agent 请求头
 * - 提供波浪缓冲条、交互式进度拖拽、播放/暂停形变胶囊、静音、循环、倍速控制与故障安全降级
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloExpressiveVideoPlayer(
    mediaUrl: String,
    posterUrl: String,
    title: String,
    settings: PtiloSettings,
    headers: Map<String, String> = emptyMap(),
    onDownloadVideo: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val backend = LocalPtiloVideoPlayerBackend.current
    var playing by remember(mediaUrl) { mutableStateOf(true) }
    var muted by remember(mediaUrl) { mutableStateOf(false) }
    var looping by remember(mediaUrl) { mutableStateOf(true) }
    var speed by remember(mediaUrl) { mutableFloatStateOf(1.0f) }
    var controlsVisible by remember(mediaUrl) { mutableStateOf(true) }
    var seekRequestMs by remember(mediaUrl) { mutableStateOf<Long?>(null) }
    var snapshot by remember(mediaUrl) { mutableStateOf(PtiloVideoPlaybackSnapshot(isBuffering = true)) }
    val motion = motionScheme

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { controlsVisible = !controlsVisible }
    ) {
        if (backend != null && !snapshot.isError) {
            backend.VideoSurface(
                mediaUrl = mediaUrl,
                headers = headers,
                playWhenReady = playing,
                muted = muted,
                looping = looping,
                playbackSpeed = speed,
                seekRequestMs = seekRequestMs,
                onSeekConsumed = { seekRequestMs = null },
                onSnapshotChange = { snapshot = it },
                modifier = Modifier.fillMaxSize()
            )

            if (snapshot.isBuffering) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize()
                ) {
                    ContainedLoadingIndicator()
                }
            }

            // 顶部引擎标识徽章
            AnimatedVisibility(
                visible = controlsVisible,
                enter = fadeIn(motion.fastEffectsSpec()),
                exit = fadeOut(motion.fastEffectsSpec()),
                modifier = Modifier.align(Alignment.TopEnd).padding(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.62f)
                ) {
                    Text(
                        text = backend.backendName,
                        style = typography.labelSmall,
                        color = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // Expressive 底部悬浮胶囊控制栏 + 进度条
            AnimatedVisibility(
                visible = controlsVisible,
                enter = fadeIn(motion.fastEffectsSpec()),
                exit = fadeOut(motion.fastEffectsSpec()),
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                            )
                        )
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    if (snapshot.durationMs > 0L) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = formatVideoTime(snapshot.currentPositionMs),
                                style = typography.labelSmall,
                                color = Color.White
                            )
                            Slider(
                                value = snapshot.progressFraction,
                                onValueChange = { frac ->
                                    seekRequestMs = (frac * snapshot.durationMs).toLong()
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = colorScheme.primary,
                                    activeTrackColor = colorScheme.primary,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.32f)
                                ),
                                modifier = Modifier.weight(1f).height(24.dp)
                            )
                            Text(
                                text = formatVideoTime(snapshot.durationMs),
                                style = typography.labelSmall,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    } else if (snapshot.isBuffering) {
                        LinearWavyProgressIndicator(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
                        )
                    }

                    Surface(
                        shape = CircleShape,
                        color = colorScheme.surfaceContainerHigh.copy(alpha = 0.9f),
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            FilledTonalButton(
                                onClick = { playing = !playing },
                                shape = if (playing) RoundedCornerShape(12.dp) else CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Text(if (playing) "暂停" else "播放", style = typography.labelMedium)
                            }
                            FilledTonalButton(
                                onClick = { muted = !muted },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Text(if (muted) "已静音" else "声音", style = typography.labelMedium)
                            }
                            FilledTonalButton(
                                onClick = { looping = !looping },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Text(if (looping) "循环" else "单次", style = typography.labelMedium)
                            }
                            FilledTonalButton(
                                onClick = {
                                    speed = when (speed) {
                                        1.0f -> 1.5f
                                        1.5f -> 2.0f
                                        2.0f -> 0.5f
                                        else -> 1.0f
                                    }
                                },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Text("${speed}x", style = typography.labelMedium)
                            }
                            if (onDownloadVideo != null) {
                                FilledTonalButton(
                                    onClick = onDownloadVideo,
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    modifier = Modifier.height(30.dp)
                                ) {
                                    Text("下载", style = typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            if (posterUrl.isNotBlank()) {
                PtiloAsyncImage(
                    url = posterUrl,
                    settings = settings,
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.Black.copy(alpha = 0.76f),
                modifier = Modifier.align(Alignment.BottomCenter).padding(10.dp).fillMaxWidth()
            ) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (snapshot.isError) "视频流播放受限" else "WebM / MP4 视频媒体",
                            style = typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = snapshot.errorMessage
                                ?: "未挂载 MediaMP 播放后端，可直接下载至本地播放",
                            style = typography.labelSmall,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (snapshot.isError && backend != null) {
                            FilledTonalButton(
                                onClick = { snapshot = PtiloVideoPlaybackSnapshot(isBuffering = true) },
                                shape = CircleShape
                            ) { Text("重试") }
                        }
                        if (onDownloadVideo != null) {
                            FilledTonalButton(onClick = onDownloadVideo, shape = CircleShape) {
                                Text("下载视频")
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatVideoTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "${min.toString().padStart(2, '0')}:${sec.toString().padStart(2, '0')}"
}
