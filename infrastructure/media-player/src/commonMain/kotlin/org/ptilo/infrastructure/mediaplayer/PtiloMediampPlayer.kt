package org.ptilo.infrastructure.mediaplayer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import kotlinx.coroutines.flow.filterIsInstance
import org.openani.mediamp.MediaStatus
import org.openani.mediamp.PlaybackEvent
import org.openani.mediamp.compose.MediampPlayerSurface
import org.openani.mediamp.compose.rememberMediampPlayer
import org.openani.mediamp.features.AudioLevelController
import org.openani.mediamp.features.PlaybackSpeed
import org.openani.mediamp.source.UriMediaData

/**
 * 跨平台视频播放实时状态快照，供 Material 3 Expressive 播控 UI 渲染波浪进度条、缓冲环与时长。
 */
@Stable
data class PtiloVideoPlaybackSnapshot(
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isError: Boolean = false,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val errorMessage: String? = null
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

/**
 * 模块化视频播放后端端口：将底层播放器（open-ani/mediamp: Desktop libmpv + Android ExoPlayer）与业务 UI 完全隔离。
 */
interface PtiloVideoPlayerBackend {
    val backendName: String

    @Composable
    fun VideoSurface(
        mediaUrl: String,
        headers: Map<String, String>,
        playWhenReady: Boolean,
        muted: Boolean,
        looping: Boolean,
        playbackSpeed: Float,
        seekRequestMs: Long?,
        onSeekConsumed: () -> Unit,
        onSnapshotChange: (PtiloVideoPlaybackSnapshot) -> Unit,
        modifier: Modifier
    )
}

val LocalPtiloVideoPlayerBackend = staticCompositionLocalOf<PtiloVideoPlayerBackend?> { null }

/**
 * 基于 `open-ani/mediamp` (0.5.1) 的默认跨平台视频播放后端：
 * - Desktop JVM：内置 `libmpv` + `FFmpeg` + `dav1d`，原生硬件解码 WebM (VP8/VP9)、MP4 (H.264/HEVC/AV1)
 * - Android：内置 Media3 `ExoPlayer`，原生支持 WebM / MP4 / HLS
 * - 支持自定义 HTTP 请求头（Referer / Cookie / User-Agent）以兼容 Booru 防盗链与 Cloudflare 站点
 */
object MediampVideoPlayerBackend : PtiloVideoPlayerBackend {
    override val backendName: String = "MediaMP (libmpv / ExoPlayer)"

    @Composable
    override fun VideoSurface(
        mediaUrl: String,
        headers: Map<String, String>,
        playWhenReady: Boolean,
        muted: Boolean,
        looping: Boolean,
        playbackSpeed: Float,
        seekRequestMs: Long?,
        onSeekConsumed: () -> Unit,
        onSnapshotChange: (PtiloVideoPlaybackSnapshot) -> Unit,
        modifier: Modifier
    ) {
        val player = rememberMediampPlayer()
        val playerState by player.state.collectAsState()
        val positionMs by player.currentPositionMillis.collectAsState()
        val properties by player.mediaProperties.collectAsState()

        LaunchedEffect(mediaUrl, headers) {
            runCatching {
                player.setMediaData(
                    UriMediaData(
                        uri = mediaUrl,
                        headers = headers
                    )
                )
                if (playWhenReady) {
                    player.resume()
                }
            }.onFailure { err ->
                onSnapshotChange(
                    PtiloVideoPlaybackSnapshot(
                        isError = true,
                        errorMessage = err.message ?: "视频加载失败"
                    )
                )
            }
        }

        LaunchedEffect(playWhenReady) {
            runCatching {
                if (playWhenReady) player.resume() else player.pause()
            }
        }

        LaunchedEffect(muted) {
            runCatching {
                player.features[AudioLevelController]?.setMute(muted)
            }
        }

        LaunchedEffect(playbackSpeed) {
            runCatching {
                player.features[PlaybackSpeed]?.set(playbackSpeed)
            }
        }

        LaunchedEffect(seekRequestMs) {
            val target = seekRequestMs ?: return@LaunchedEffect
            runCatching { player.seekTo(target.coerceAtLeast(0L)) }
            onSeekConsumed()
        }

        LaunchedEffect(player, looping) {
            player.events
                .filterIsInstance<PlaybackEvent.MediaEnded>()
                .collect {
                    if (looping) {
                        runCatching {
                            player.seekTo(0L)
                            player.resume()
                        }
                    }
                }
        }

        val durationMs = properties?.durationMillis ?: 0L
        LaunchedEffect(playerState, positionMs, durationMs) {
            val errStatus = playerState.mediaStatus as? MediaStatus.Error
            onSnapshotChange(
                PtiloVideoPlaybackSnapshot(
                    isPlaying = playerState.playWhenReady && playerState.mediaStatus == MediaStatus.Ready,
                    isBuffering = playerState.isBuffering || playerState.mediaStatus == MediaStatus.Opening,
                    isError = errStatus != null,
                    currentPositionMs = positionMs.coerceAtLeast(0L),
                    durationMs = durationMs.coerceAtLeast(0L),
                    errorMessage = if (errStatus != null) "视频解码或网络流异常" else null
                )
            )
        }

        MediampPlayerSurface(
            mediampPlayer = player,
            modifier = modifier
        )
    }
}
