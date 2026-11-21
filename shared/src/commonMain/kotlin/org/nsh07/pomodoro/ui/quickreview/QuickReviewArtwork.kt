package org.nsh07.pomodoro.ui.quickreview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.ptilo.core.contracts.IllustSummaryDto

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuickReviewArtwork(
    work: IllustSummaryDto,
    state: QuickReviewPageState,
    compact: Boolean,
    onAction: (QuickReviewCommand) -> Unit,
    artwork: ReviewArt
) {
    val isNovel = state.batch?.media == QuickReviewMedia.NOVELS
    val urls = work.reviewPageUrls()
    val imageCount = work.reviewPageCount
    val pageIndex = (state.batch?.lastPageByWork?.get(work.id) ?: 0).coerceIn(0, imageCount - 1)
    val pageUrl = urls.getOrNull(pageIndex)
    val title = work.title.ifBlank { "作品 #${work.id}" }
    val enabled = !state.busy && !state.requiresRestart
    // Some feed snapshots only include a cover. Fetch the missing page rather than
    // showing the cover again when resuming a partially read work.
    LaunchedEffect(work.id, pageIndex, pageUrl, enabled, state.error) {
        if (pageUrl == null && work.needsReviewPages() && enabled && state.error == null) {
            onAction(QuickReviewAction.LoadImages)
        }
    }
    val touchTarget = Modifier.heightIn(min = 48.dp)
    Surface(shape = shapes.largeIncreased, color = colorScheme.surfaceContainerLow) {
        Column {
            if (pageUrl != null) {
                artwork(pageUrl, if (isNovel) "《$title》封面" else "《$title》第 ${pageIndex + 1} 张图",
                    Modifier.fillMaxWidth().height(if (compact) 216.dp else 320.dp),
                    if (enabled && !isNovel) ReviewImageVisit(work.id, pageIndex) else null)
            }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = typography.titleLarge)
                Text(work.authorName.ifBlank { "未知作者" } + " · " + state.status.label,
                    color = colorScheme.onSurfaceVariant, style = typography.bodyMedium)
                if (imageCount > 1) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                        Text("图片 ${pageIndex + 1} / $imageCount", style = typography.labelLarge)
                        TextButton(onClick = { onAction(QuickReviewCommand.SelectPage(pageIndex - 1)) },
                            enabled = enabled && pageIndex - 1 in urls.indices, modifier = touchTarget) { Text("上一张图") }
                        TextButton(onClick = { onAction(QuickReviewCommand.SelectPage(pageIndex + 1)) },
                            enabled = enabled && pageIndex < urls.lastIndex, modifier = touchTarget) { Text("下一张图") }
                    }
                }
                if (work.needsReviewPages()) {
                    TextButton(onClick = { onAction(QuickReviewAction.LoadImages) }, enabled = enabled, modifier = touchTarget) {
                        Text(if (state.busy) "正在处理…" else "加载作品图片")
                    }
                }
            }
        }
    }
}
