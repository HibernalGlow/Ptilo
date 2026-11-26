package org.nsh07.pomodoro.ui.workspace

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.DetailMetricPill
import org.nsh07.pomodoro.ui.ExpressiveEmptyCard
import org.nsh07.pomodoro.ui.PtiloAsyncImage
import org.ptilo.core.contracts.UserMangaSeriesItemDto
import org.ptilo.core.contracts.UserNovelSeriesItemDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.keyboard_arrow_right
import tomato.shared.generated.resources.mobile_text
import kotlin.math.floor

@Composable
internal fun ArtistTagFilterStrip(
    tags: List<Pair<String, Int>>,
    selectedTag: String?,
    onSelectTag: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    if (tags.isEmpty()) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selectedTag != null) {
            FilterChip(
                selected = true,
                onClick = { onSelectTag(null) },
                label = { Text("✕ $selectedTag", style = typography.labelSmall) },
                shape = CircleShape,
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = colorScheme.tertiaryContainer,
                    selectedLabelColor = colorScheme.onTertiaryContainer
                )
            )
        }
        tags.forEach { (tag, count) ->
            if (selectedTag != tag) {
                FilterChip(
                    selected = false,
                    onClick = { onSelectTag(tag) },
                    label = { Text("#$tag ($count)", style = typography.labelSmall) },
                    shape = CircleShape
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ArtistMangaSeriesTabContent(
    items: List<UserMangaSeriesItemDto>,
    loading: Boolean,
    settings: PtiloSettings,
    bottomPadding: Dp,
    onOpenSeries: (Long, String) -> Unit
) {
    when {
        loading && items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            ContainedLoadingIndicator()
        }
        items.isEmpty() -> ExpressiveEmptyCard(
            title = "暂无漫画系列",
            subtitle = "该画师尚未创建公开漫画系列。",
            actionLabel = null,
            onAction = {}
        )
        else -> LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(items, key = { "manga_series_${it.id}" }) { series ->
                Surface(
                    onClick = { onOpenSeries(series.id, series.title) },
                    shape = RoundedCornerShape(22.dp),
                    color = colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.22f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (series.coverUrl.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .size(width = 68.dp, height = 90.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(colorScheme.surfaceContainerHighest)
                            ) {
                                PtiloAsyncImage(
                                    url = series.coverUrl,
                                    settings = settings,
                                    contentDescription = series.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = series.title.ifBlank { "漫画系列 #${series.id}" },
                                style = typography.titleSmallEmphasized,
                                color = colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (series.caption.isNotBlank()) {
                                Text(
                                    text = series.caption,
                                    style = typography.bodySmall,
                                    color = colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            DetailMetricPill(
                                text = "共 ${series.workCount} 话",
                                containerColor = colorScheme.secondaryContainer,
                                contentColor = colorScheme.onSecondaryContainer
                            )
                        }
                        Icon(
                            painterResource(Res.drawable.keyboard_arrow_right),
                            contentDescription = null,
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun ArtistNovelSeriesTabContent(
    items: List<UserNovelSeriesItemDto>,
    loading: Boolean,
    bottomPadding: Dp,
    onOpenNovelSeries: (Long, String) -> Unit
) {
    when {
        loading && items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            ContainedLoadingIndicator()
        }
        items.isEmpty() -> ExpressiveEmptyCard(
            title = "暂无小说系列",
            subtitle = "该作者尚未创建公开小说系列。",
            actionLabel = null,
            onAction = {}
        )
        else -> LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(items, key = { "novel_series_${it.id}" }) { series ->
                val minutes = series.totalCharacterCount / 500f
                val hours = floor(minutes / 60f).toInt()
                val remMin = (minutes % 60f).toInt()
                val durationText = when {
                    hours > 0 -> "约 ${hours}h ${remMin}m"
                    remMin > 0 -> "约 ${remMin} 分钟"
                    else -> null
                }
                Surface(
                    onClick = { onOpenNovelSeries(series.id, series.title) },
                    shape = RoundedCornerShape(22.dp),
                    color = colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.22f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colorScheme.tertiaryContainer,
                            contentColor = colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painterResource(Res.drawable.mobile_text),
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = series.title.ifBlank { "小说系列 #${series.id}" },
                                style = typography.titleSmallEmphasized,
                                color = colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (series.caption.isNotBlank()) {
                                Text(
                                    text = series.caption,
                                    style = typography.bodySmall,
                                    color = colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                DetailMetricPill(
                                    text = "共 ${series.contentCount} 章",
                                    containerColor = colorScheme.primaryContainer.copy(alpha = 0.78f),
                                    contentColor = colorScheme.onPrimaryContainer
                                )
                                if (series.totalCharacterCount > 0) {
                                    DetailMetricPill(
                                        text = "${series.totalCharacterCount} 字",
                                        containerColor = colorScheme.secondaryContainer,
                                        contentColor = colorScheme.onSecondaryContainer
                                    )
                                }
                                if (durationText != null) {
                                    DetailMetricPill(
                                        text = durationText,
                                        containerColor = colorScheme.surfaceContainerHigh,
                                        contentColor = colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        Icon(
                            painterResource(Res.drawable.keyboard_arrow_right),
                            contentDescription = null,
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
