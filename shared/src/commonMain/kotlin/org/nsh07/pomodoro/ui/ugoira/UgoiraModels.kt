package org.nsh07.pomodoro.ui.ugoira

import androidx.compose.ui.graphics.ImageBitmap
import org.ptilo.core.domain.UgoiraFrame

/**
 * Ugoira 动图源信息
 */
data class UgoiraSourceInfo(
    val illustId: Long,
    val baseDir: String,
    val zipUrl: String,
    val mimeType: String,
    val frames: List<UgoiraFrame>
)

/**
 * Ugoira 播控状态快照
 */
data class UgoiraPlayState(
    val currentFrameIndex: Int = 0,
    val currentBitmap: ImageBitmap? = null,
    val isPlaying: Boolean = true,
    val speedMultiplier: Float = 1.0f,
    val isLooping: Boolean = true,
    val isLoading: Boolean = true,
    val loadingPhase: String = "正在初始化...",
    val downloadProgress: Float = 0f,
    val errorMessage: String? = null,
    val totalFrames: Int = 0,
    val totalDurationMs: Long = 0L
)
