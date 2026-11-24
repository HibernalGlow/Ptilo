package org.nsh07.pomodoro.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.nsh07.pomodoro.ui.ugoira.UgoiraControlsOverlay
import org.nsh07.pomodoro.ui.ugoira.UgoiraPlayerController
import org.nsh07.pomodoro.ui.ugoira.UgoiraPlayerSurface
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings

@Composable
actual fun PtiloUgoiraPlayer(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    onClose: () -> Unit,
    onDownload: () -> Unit,
    modifier: Modifier,
    onOpenAiEnhance: (() -> Unit)?,
    onOpenExporter: ((List<PtiloUgoiraDecodedFrame>) -> Unit)?
) {
    val scope = rememberCoroutineScope()
    val controller = remember(illust.id) {
        UgoiraPlayerController(
            illustId = illust.id,
            settings = settings,
            scope = scope
        )
    }
    DisposableEffect(illust.id) {
        onDispose { controller.release() }
    }

    var showControls by remember { mutableStateOf(true) }
    var lastInteractTime by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(showControls, lastInteractTime, controller.isPlaying) {
        if (showControls && controller.isPlaying) {
            delay(3000L)
            showControls = false
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(illust.id) {
                    detectTapGestures(
                        onTap = {
                            showControls = !showControls
                            lastInteractTime = System.currentTimeMillis()
                        }
                    )
                }
        ) {
            UgoiraPlayerSurface(
                controller = controller,
                previewUrl = illust.previewUrl,
                settings = settings,
                modifier = Modifier.fillMaxSize()
            )

            UgoiraControlsOverlay(
                controller = controller,
                title = illust.title,
                visible = showControls,
                onUserInteract = {
                    showControls = true
                    lastInteractTime = System.currentTimeMillis()
                },
                onClose = onClose,
                onDownload = onDownload,
                onOpenExporter = if (onOpenExporter != null) {
                    { onOpenExporter(emptyList()) }
                } else null
            )
        }
    }
}

@Composable
private fun AndroidUgoiraCover(
    onClose: () -> Unit,
    onDownload: () -> Unit,
    modifier: Modifier = Modifier,
    artwork: @Composable (Modifier) -> Unit
) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Column(Modifier.safeDrawingPadding().padding(horizontal = 12.dp)) {
            Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) { artwork(Modifier.fillMaxSize()) }
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("动图封面", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                FilledTonalButton(onClick = onDownload) { Text("下载原帧") }
                TextButton(onClick = onClose) { Text("关闭") }
            }
        }
    }
}

@Preview
@Composable
private fun PreviewAndroidUgoiraCover() {
    TomatoTheme(darkTheme = true) {
        Box(Modifier.size(width = 360.dp, height = 620.dp)) {
            AndroidUgoiraCover(onClose = {}, onDownload = {}) { modifier ->
                Box(modifier, contentAlignment = Alignment.Center) {
                    val color = MaterialTheme.colorScheme.secondaryContainer
                    Canvas(Modifier.fillMaxHeight().aspectRatio(0.6f, matchHeightConstraintsFirst = true)) {
                        drawRect(color)
                    }
                }
            }
        }
    }
}

@Composable
actual fun PtiloUgoiraExportDialog(
    illust: IllustSummaryDto,
    frames: List<PtiloUgoiraDecodedFrame>,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("动图导出") },
        text = { Text("GIF 动画编码目前仅在桌面端支持，Android 端请直接下载动图 ZIP 原始帧包。") },
        confirmButton = { TextButton(onClick = onDismiss) { Text("知道了") } }
    )
}

@Composable
actual fun PtiloAiEnhanceDialog(
    illust: IllustSummaryDto,
    settings: PtiloSettings,
    previewBitmap: ImageBitmap?,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("AI 画质增强") },
        text = { Text("本地高倍率超分渲染目前仅在桌面端提供，Android 端可直接浏览与下载官方原图。") },
        confirmButton = { TextButton(onClick = onDismiss) { Text("知道了") } }
    )
}

@Composable
actual fun PtiloMangaTranslateDialog(
    imageUrl: String,
    settings: PtiloSettings,
    onDismiss: () -> Unit
) = PtiloMangaTranslateDialogContent(
    imageUrl = imageUrl,
    settings = settings,
    onDismiss = onDismiss
)
