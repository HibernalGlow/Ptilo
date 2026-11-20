package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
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
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        PtiloAsyncImage(
            url = illust.previewUrl,
            settings = settings,
            contentDescription = illust.title,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.align(Alignment.BottomCenter).padding(20.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("动图 #${illust.id}（Android 端展示封面，可下载原帧包）", style = MaterialTheme.typography.bodySmall)
                FilledTonalButton(onClick = onDownload) { Text("下载") }
                TextButton(onClick = onClose) { Text("关闭") }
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
