package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings

data class PtiloUgoiraDecodedFrame(
    val file: String,
    val delayMs: Int,
    val bitmap: ImageBitmap
)

/**
 * 跨平台动图播放句柄，供 Classic (`PtiloImageViewerOverlay`) 与 V3 (`PtiloComicReaderV3Overlay`)
 * 直接内嵌动图画布与播控胶囊，无需跳出到第三套独立查看器。
 */
interface PtiloUgoiraPlaybackHandle {
    val isPlaying: Boolean
    val isLoading: Boolean
    val currentFrameIndex: Int
    val totalFrames: Int
    val speedMultiplier: Float
    val isLooping: Boolean
    val isRifeSupported: Boolean
    val isRifeEnabled: Boolean
    val isRifeInterpolating: Boolean
    val rifePhase: String
    val rifeProgress: Float
    val errorMessage: String?

    fun togglePlay()
    fun stepBackward()
    fun stepForward()
    fun seekTo(frameIndex: Int)
    fun setSpeed(multiplier: Float)
    fun toggleLoop()
    fun toggleRife()
    fun reload()
}

@Composable
expect fun rememberPtiloUgoiraPlaybackHandle(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    enabled: Boolean
): PtiloUgoiraPlaybackHandle?

@Composable
expect fun PtiloUgoiraCanvas(
    handle: PtiloUgoiraPlaybackHandle,
    previewUrl: String,
    settings: PtiloSettings,
    modifier: Modifier = Modifier
)

@Composable
expect fun PtiloUgoiraPlaybackBar(
    handle: PtiloUgoiraPlaybackHandle,
    onUserInteract: () -> Unit,
    onOpenExporter: (() -> Unit)? = null,
    modifier: Modifier = Modifier
)

@Composable
expect fun PtiloUgoiraPlayer(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    onClose: () -> Unit,
    onDownload: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenAiEnhance: (() -> Unit)? = null,
    onOpenExporter: ((List<PtiloUgoiraDecodedFrame>) -> Unit)? = null
)

@Composable
expect fun PtiloUgoiraExportDialog(
    illust: IllustSummaryDto,
    frames: List<PtiloUgoiraDecodedFrame>,
    onDismiss: () -> Unit
)

@Composable
expect fun PtiloAiEnhanceDialog(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    previewBitmap: ImageBitmap?,
    onDismiss: () -> Unit,
    pageIndex: Int = 0,
    sourceImageUrl: String? = null,
    onOpenCompareViewer: (() -> Unit)? = null
)

@Composable
expect fun PtiloReaderAiEnhanceDock(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    previewBitmap: ImageBitmap?,
    pageIndex: Int = 0,
    sourceImageUrl: String? = null,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier
)

@Composable
expect fun PtiloMangaTranslateDialog(
    imageUrl: String,
    settings: PtiloSettings,
    onDismiss: () -> Unit
)
