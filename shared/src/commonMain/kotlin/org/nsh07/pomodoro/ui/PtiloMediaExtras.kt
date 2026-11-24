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
    onDismiss: () -> Unit
)

@Composable
expect fun PtiloMangaTranslateDialog(
    imageUrl: String,
    settings: PtiloSettings,
    onDismiss: () -> Unit
)
