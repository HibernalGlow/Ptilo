package org.nsh07.pomodoro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.RecommendationBatch
import org.ptilo.core.domain.RecommendationStatus
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.palette

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun ExpressiveRecommendationBatchCard(
    batch: RecommendationBatch,
    previews: List<IllustSummaryDto>,
    settings: PtiloSettings,
    isPhone: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = shapes.extraLargeIncreased,
        color = colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        if (isPhone) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BatchThumbnailStrip(
                    previews = previews,
                    totalCount = batch.itemCount,
                    settings = settings,
                    modifier = Modifier.fillMaxWidth().height(84.dp)
                )
                BatchCardInfo(batch = batch)
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                BatchThumbnailStrip(
                    previews = previews,
                    totalCount = batch.itemCount,
                    settings = settings,
                    modifier = Modifier.width(232.dp).height(92.dp)
                )
                BatchCardInfo(batch = batch, modifier = Modifier.weight(1f))
                Surface(
                    shape = CircleShape,
                    color = colorScheme.surfaceContainerHigh,
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("›", style = typography.titleMedium, color = colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun BatchThumbnailStrip(
    previews: List<IllustSummaryDto>,
    totalCount: Int,
    settings: PtiloSettings,
    modifier: Modifier = Modifier
) {
    if (previews.isEmpty()) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = colorScheme.surfaceContainerHighest,
            modifier = modifier
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painterResource(Res.drawable.palette),
                    contentDescription = null,
                    tint = colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        return
    }

    val shown = previews.take(4)
    val overflow = (totalCount - shown.size).coerceAtLeast(0)
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        shown.forEachIndexed { index, illust ->
            val shape = when {
                shown.size == 1 -> RoundedCornerShape(18.dp)
                index == 0 -> RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp, topEnd = 6.dp, bottomEnd = 6.dp)
                index == shown.lastIndex -> RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 18.dp, bottomEnd = 18.dp)
                else -> RoundedCornerShape(6.dp)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(shape)
                    .background(colorScheme.surfaceContainerHighest)
            ) {
                if (illust.previewUrl.isNotBlank()) {
                    PtiloAsyncImage(
                        url = illust.previewUrl,
                        contentDescription = illust.title,
                        contentScale = ContentScale.Crop,
                        settings = settings,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (index == shown.lastIndex && overflow > 0) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.42f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "+$overflow",
                            style = typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BatchCardInfo(
    batch: RecommendationBatch,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        RecommendationBatchIdentity(batch)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            BatchMetaPill(
                text = recommendationType(batch),
                containerColor = colorScheme.secondaryContainer,
                contentColor = colorScheme.onSecondaryContainer
            )
            BatchMetaPill(
                text = "${batch.itemCount} 件",
                containerColor = colorScheme.primaryContainer,
                contentColor = colorScheme.onPrimaryContainer
            )
            BatchMetaPill(
                text = recommendationStatus(batch),
                containerColor = if (batch.status == RecommendationStatus.COMPLETE) {
                    colorScheme.tertiaryContainer
                } else {
                    colorScheme.surfaceContainerHigh
                },
                contentColor = if (batch.status == RecommendationStatus.COMPLETE) {
                    colorScheme.onTertiaryContainer
                } else {
                    colorScheme.onSurfaceVariant
                }
            )
            if (batch.source == "shaft-first-page") {
                BatchMetaPill(
                    text = "Shaft 首屏快照",
                    containerColor = colorScheme.surfaceContainerHighest,
                    contentColor = colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun BatchMetaPill(
    text: String,
    containerColor: Color,
    contentColor: Color
) {
    Surface(shape = CircleShape, color = containerColor) {
        Text(
            text = text,
            style = typography.labelSmall,
            color = contentColor,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

internal fun recommendationType(batch: RecommendationBatch) = when (batch.recommendationType) {
    "illust" -> "插画推荐"
    "manga" -> "漫画推荐"
    "novel" -> "小说推荐"
    else -> batch.recommendationType
}

internal fun recommendationStatus(batch: RecommendationBatch) =
    if (batch.status == RecommendationStatus.COMPLETE) "已完整加载" else "部分加载 · ${batch.pageCount} 页"

@Composable
internal fun RecommendationRetentionDialog(
    settings: PtiloSettings,
    onDismiss: () -> Unit,
    onSave: (PtiloSettings) -> Unit
) {
    var count by remember { mutableStateOf(settings.recommendationHistoryMaxBatches) }
    var days by remember { mutableStateOf(settings.recommendationHistoryMaxAgeDays) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("推荐历史保留策略") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "每个账号分别保留最近的批次；达到数量或时间限制时自动清理。",
                    style = typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant
                )
                Text("最多保留 $count 批", style = typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(20, 100, 500).forEach { value ->
                        FilterChip(
                            selected = value == count,
                            onClick = { count = value },
                            label = { Text("$value") },
                            shape = CircleShape
                        )
                    }
                }
                Text(if (days == 0) "不按时间清理" else "保留 $days 天", style = typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(7, 30, 90, 0).forEach { value ->
                        FilterChip(
                            selected = value == days,
                            onClick = { days = value },
                            label = { Text(if (value == 0) "不限" else "$value 天") },
                            shape = CircleShape
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(settings.copy(
                    history = settings.history.copy(
                        recommendationHistoryMaxBatches = count,
                        recommendationHistoryMaxAgeDays = days,
                    ),
                )) },
                shape = CircleShape
            ) {
                Text("保存并清理")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
