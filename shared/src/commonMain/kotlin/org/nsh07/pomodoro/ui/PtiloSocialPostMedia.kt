package org.nsh07.pomodoro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.MultiImageLayoutMode
import org.ptilo.core.domain.PtiloSettings

@Composable
internal fun SocialPostMedia(illust: IllustSummaryDto, settings: PtiloSettings) {
    val urls = remember(illust.pageUrls, illust.previewUrl, illust.pageCount) { resolveIllustMediaUrls(illust) }
    val shape = RoundedCornerShape(settings.cardCornerRadiusDp.coerceIn(6, 18).dp)
    when {
        urls.isEmpty() -> Box(
            modifier = Modifier.fillMaxWidth().height(96.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) { Text("暂无预览", style = MaterialTheme.typography.labelMedium) }
        urls.size == 1 -> PtiloAsyncImage(
            url = urls.single(),
            settings = settings,
            contentDescription = illust.title,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp)
                .aspectRatio(illustMediaAspectRatio(illust)).clip(shape)
        )
        settings.multiImageLayoutMode == MultiImageLayoutMode.GRID -> SocialGridMedia(urls, shape, settings)
        else -> LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            itemsIndexed(urls, key = { _, url -> url }) { index, url ->
                PtiloAsyncImage(
                    url = url,
                    settings = settings,
                    contentDescription = "第 ${index + 1} 张图片，共 ${urls.size} 张",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.height(210.dp).width(164.dp).clip(shape)
                )
            }
        }
    }
}

@Composable
private fun SocialGridMedia(urls: List<String>, shape: RoundedCornerShape, settings: PtiloSettings) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val visible = if (expanded) urls else urls.take(INITIAL_SOCIAL_GRID_IMAGES)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        visible.chunked(2).forEachIndexed { rowIndex, row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEachIndexed { columnIndex, url ->
                    val imageIndex = rowIndex * 2 + columnIndex + 1
                    PtiloAsyncImage(
                        url = url,
                        settings = settings,
                        contentDescription = "第 $imageIndex 张图片，共 ${urls.size} 张",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.weight(1f).aspectRatio(1f).clip(shape)
                    )
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        if (urls.size > INITIAL_SOCIAL_GRID_IMAGES) {
            TextButton(
                onClick = { expanded = !expanded },
                modifier = Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp)
            ) {
                Text(if (expanded) "收起图片" else "展开其余 ${urls.size - INITIAL_SOCIAL_GRID_IMAGES} 张")
            }
        }
    }
}
