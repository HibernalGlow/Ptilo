package org.nsh07.pomodoro.ui.quickreview

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal typealias ReviewArt = @Composable (url: String, description: String?, modifier: Modifier, visit: ReviewImageVisit?) -> Unit

@Composable
internal fun QuickReviewGallery(
    batch: QuickReviewBatchSnapshot,
    statuses: Map<Long, QuickReviewReadState>,
    gridState: LazyGridState,
    compact: Boolean,
    bottomPadding: Dp,
    enabled: Boolean,
    onSelect: (Int) -> Unit,
    artwork: ReviewArt
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(if (compact) 2 else 3),
        state = gridState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 4.dp, bottom = bottomPadding + 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(batch.displayWorks, key = { _, work -> work.id }) { index, work ->
            val current = index == batch.currentIndex
            Surface(
                onClick = { onSelect(index) },
                enabled = enabled,
                shape = shapes.medium,
                color = if (current) colorScheme.secondaryContainer else colorScheme.surfaceContainerLow,
                border = if (current) BorderStroke(1.dp, colorScheme.primary) else null
            ) {
                Column {
                    artwork(
                        work.previewUrl.ifBlank { work.reviewPageUrls().firstOrNull().orEmpty() },
                        null,
                        Modifier.fillMaxWidth().aspectRatio(1.2f), null
                    )
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(work.title.ifBlank { "作品 #${work.id}" }, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            style = typography.titleSmall)
                        val status = statuses[work.id] ?: QuickReviewReadState.UNREAD
                        val imageCount = maxOf(work.pageCount, work.reviewPageUrls().size)
                        val details = buildList {
                            if (current) add("当前")
                            add(status.label)
                            if (imageCount > 1) add("$imageCount 图")
                        }
                        Text(details.joinToString(" · "), style = typography.labelMedium)
                    }
                }
            }
        }
    }
}
