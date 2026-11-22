package org.nsh07.pomodoro.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.RecommendationBatch
import org.ptilo.core.domain.RecommendationStatus
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.mobile_text
import tomato.shared.generated.resources.palette
import tomato.shared.generated.resources.pfp

private enum class BatchVisualKind {
    ARTIST,
    ILLUST,
    NOVEL
}

private fun batchVisualKind(batch: RecommendationBatch): BatchVisualKind = when (batch.recommendationType) {
    "artist" -> BatchVisualKind.ARTIST
    "novel" -> BatchVisualKind.NOVEL
    else -> BatchVisualKind.ILLUST
}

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
    val kind = batchVisualKind(batch)
    val cardShape = when (kind) {
        BatchVisualKind.ARTIST -> RoundedCornerShape(28.dp)
        BatchVisualKind.ILLUST -> shapes.extraLargeIncreased
        BatchVisualKind.NOVEL -> RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp, topEnd = 26.dp, bottomEnd = 26.dp)
    }
    val cardBorder = when (kind) {
        BatchVisualKind.ARTIST -> BorderStroke(1.dp, colorScheme.secondaryContainer.copy(alpha = 0.72f))
        BatchVisualKind.ILLUST -> null
        BatchVisualKind.NOVEL -> BorderStroke(1.dp, colorScheme.tertiaryContainer.copy(alpha = 0.78f))
    }

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = cardShape,
        color = colorScheme.surfaceContainerLow,
        border = cardBorder,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        if (isPhone) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BatchVisualPreview(
                    kind = kind,
                    previews = previews,
                    totalCount = batch.itemCount,
                    settings = settings,
                    modifier = Modifier.fillMaxWidth().height(92.dp)
                )
                BatchCardInfo(batch = batch, previews = previews, kind = kind)
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                BatchVisualPreview(
                    kind = kind,
                    previews = previews,
                    totalCount = batch.itemCount,
                    settings = settings,
                    modifier = Modifier.width(244.dp).height(94.dp)
                )
                BatchCardInfo(batch = batch, previews = previews, kind = kind, modifier = Modifier.weight(1f))
                val arrowContainer = when (kind) {
                    BatchVisualKind.ARTIST -> colorScheme.secondaryContainer.copy(alpha = 0.7f)
                    BatchVisualKind.ILLUST -> colorScheme.surfaceContainerHigh
                    BatchVisualKind.NOVEL -> colorScheme.tertiaryContainer.copy(alpha = 0.7f)
                }
                val arrowTint = when (kind) {
                    BatchVisualKind.ARTIST -> colorScheme.onSecondaryContainer
                    BatchVisualKind.ILLUST -> colorScheme.onSurfaceVariant
                    BatchVisualKind.NOVEL -> colorScheme.onTertiaryContainer
                }
                Surface(
                    shape = CircleShape,
                    color = arrowContainer,
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("›", style = typography.titleMedium, color = arrowTint)
                    }
                }
            }
        }
    }
}

@Composable
private fun BatchVisualPreview(
    kind: BatchVisualKind,
    previews: List<IllustSummaryDto>,
    totalCount: Int,
    settings: PtiloSettings,
    modifier: Modifier = Modifier
) {
    when (kind) {
        BatchVisualKind.ARTIST -> ArtistBatchPreview(previews, totalCount, settings, modifier)
        BatchVisualKind.ILLUST -> IllustBatchPreview(previews, totalCount, settings, modifier)
        BatchVisualKind.NOVEL -> NovelBatchPreview(previews, totalCount, settings, modifier)
    }
}

/**
 * 画师推荐批次预览：使用交叠有机头像簇 + 二级语义色衬底，一眼区分于作品拼贴。
 */
@Composable
private fun ArtistBatchPreview(
    previews: List<IllustSummaryDto>,
    totalCount: Int,
    settings: PtiloSettings,
    modifier: Modifier = Modifier
) {
    val shown = previews.take(4)
    val overflow = (totalCount - shown.size).coerceAtLeast(0)
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = colorScheme.secondaryContainer.copy(alpha = 0.34f),
        modifier = modifier
    ) {
        if (shown.isEmpty()) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painterResource(Res.drawable.pfp),
                    contentDescription = null,
                    tint = colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(26.dp)
                )
            }
        } else {
            Box(
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy((-12).dp)
                ) {
                    shown.forEachIndexed { index, artist ->
                        val name = artist.authorName.ifBlank { artist.title }
                        val avatarUrl = artist.previewUrl.ifBlank { artist.authorAvatarUrl }
                        Box(
                            modifier = Modifier
                                .zIndex((shown.size - index).toFloat())
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(colorScheme.surfaceContainerLow)
                                .padding(2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            PtiloAuthorAvatar(
                                avatarUrl = avatarUrl,
                                authorName = name,
                                settings = settings,
                                size = 50.dp,
                                borderColor = colorScheme.secondary.copy(alpha = 0.45f),
                                groupKey = "rec_history_artist",
                                shapeIndex = index
                            )
                        }
                    }
                    if (overflow > 0) {
                        val badgeShape = rememberRoleMorphShape(
                            role = ExpressiveShapeRole.FEATURE_BADGE,
                            groupKey = "rec_history_artist_overflow",
                            index = totalCount % 8
                        )
                        Surface(
                            shape = badgeShape,
                            color = colorScheme.secondary,
                            border = BorderStroke(2.dp, colorScheme.surfaceContainerLow),
                            modifier = Modifier
                                .zIndex(0f)
                                .size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "+$overflow",
                                    style = typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colorScheme.onSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 插画·漫画推荐批次预览：采用非对称 Bento 画廊拼贴（1 张大主图 + 右侧小图），突出视觉作品流。
 */
@Composable
private fun IllustBatchPreview(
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
        val hero = shown.first()
        val heroShape = if (shown.size == 1) {
            RoundedCornerShape(18.dp)
        } else {
            RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp, topEnd = 6.dp, bottomEnd = 6.dp)
        }
        Box(
            modifier = Modifier
                .weight(if (shown.size == 1) 1f else 1.35f)
                .fillMaxHeight()
                .clip(heroShape)
                .background(colorScheme.surfaceContainerHighest)
        ) {
            if (hero.previewUrl.isNotBlank()) {
                PtiloAsyncImage(
                    url = hero.previewUrl,
                    contentDescription = hero.title,
                    contentScale = ContentScale.Crop,
                    settings = settings,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        if (shown.size == 2) {
            val second = shown[1]
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 18.dp, bottomEnd = 18.dp))
                    .background(colorScheme.surfaceContainerHighest)
            ) {
                if (second.previewUrl.isNotBlank()) {
                    PtiloAsyncImage(
                        url = second.previewUrl,
                        contentDescription = second.title,
                        contentScale = ContentScale.Crop,
                        settings = settings,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (overflow > 0) OverflowCountOverlay(overflow)
            }
        } else if (shown.size >= 3) {
            val rest = shown.drop(1)
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 18.dp, bottomStart = 6.dp, bottomEnd = 6.dp))
                        .background(colorScheme.surfaceContainerHighest)
                ) {
                    val topItem = rest[0]
                    if (topItem.previewUrl.isNotBlank()) {
                        PtiloAsyncImage(
                            url = topItem.previewUrl,
                            contentDescription = topItem.title,
                            contentScale = ContentScale.Crop,
                            settings = settings,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val bottomItems = rest.drop(1)
                    bottomItems.forEachIndexed { idx, item ->
                        val isLast = idx == bottomItems.lastIndex
                        val tileShape = if (isLast || bottomItems.size == 1) {
                            RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 6.dp, bottomEnd = 18.dp)
                        } else {
                            RoundedCornerShape(6.dp)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(tileShape)
                                .background(colorScheme.surfaceContainerHighest)
                        ) {
                            if (item.previewUrl.isNotBlank()) {
                                PtiloAsyncImage(
                                    url = item.previewUrl,
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    settings = settings,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            if (isLast && overflow > 0) OverflowCountOverlay(overflow)
                        }
                    }
                }
            }
        }
    }
}

/**
 * 小说推荐批次预览：左侧书脊造型封面 + 右侧代表篇目标题与字数摘要，突出文本阅读感。
 */
@Composable
private fun NovelBatchPreview(
    previews: List<IllustSummaryDto>,
    totalCount: Int,
    settings: PtiloSettings,
    modifier: Modifier = Modifier
) {
    val lead = previews.firstOrNull()
    val overflow = (totalCount - previews.size.coerceAtMost(4)).coerceAtLeast(0)
    val bookShape = RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp, topEnd = 12.dp, bottomEnd = 12.dp)

    Surface(
        shape = RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp, topEnd = 18.dp, bottomEnd = 18.dp),
        color = colorScheme.tertiaryContainer.copy(alpha = 0.28f),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(54.dp)
                    .fillMaxHeight()
                    .clip(bookShape)
                    .background(colorScheme.tertiaryContainer),
                contentAlignment = Alignment.Center
            ) {
                if (lead != null && lead.previewUrl.isNotBlank()) {
                    PtiloAsyncImage(
                        url = lead.previewUrl,
                        contentDescription = lead.title,
                        contentScale = ContentScale.Crop,
                        settings = settings,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        painterResource(Res.drawable.mobile_text),
                        contentDescription = null,
                        tint = colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxHeight()
                        .width(4.dp)
                        .background(colorScheme.tertiary.copy(alpha = 0.45f))
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (lead != null) {
                    Text(
                        text = lead.title.ifBlank { "小说推荐" },
                        style = typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = buildList {
                        if (lead.authorName.isNotBlank()) add(lead.authorName)
                        if (lead.width > 0) add("${lead.width} 字")
                        if (overflow > 0) add("另有 +$overflow 篇")
                    }.joinToString(" · ")
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            style = typography.labelSmall,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Text(
                        text = "小说推荐批次",
                        style = typography.labelLarge,
                        color = colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun OverflowCountOverlay(overflow: Int) {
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BatchCardInfo(
    batch: RecommendationBatch,
    previews: List<IllustSummaryDto>,
    kind: BatchVisualKind,
    modifier: Modifier = Modifier
) {
    val (typeContainer, typeContent, typeIcon) = when (kind) {
        BatchVisualKind.ARTIST -> Triple(
            colorScheme.secondaryContainer,
            colorScheme.onSecondaryContainer,
            Res.drawable.pfp
        )
        BatchVisualKind.ILLUST -> Triple(
            colorScheme.primaryContainer,
            colorScheme.onPrimaryContainer,
            Res.drawable.palette
        )
        BatchVisualKind.NOVEL -> Triple(
            colorScheme.tertiaryContainer,
            colorScheme.onTertiaryContainer,
            Res.drawable.mobile_text
        )
    }
    val countUnit = when (kind) {
        BatchVisualKind.ARTIST -> "${batch.itemCount} 位"
        BatchVisualKind.NOVEL -> "${batch.itemCount} 篇"
        BatchVisualKind.ILLUST -> "${batch.itemCount} 件"
    }
    val previewSummary = when (kind) {
        BatchVisualKind.ARTIST -> previews
            .mapNotNull { it.authorName.ifBlank { it.title }.takeIf(String::isNotBlank) }
            .distinct()
            .take(3)
            .joinToString(" · ")
        BatchVisualKind.NOVEL -> previews
            .mapNotNull { it.title.takeIf(String::isNotBlank) }
            .distinct()
            .take(2)
            .joinToString(" / ")
        BatchVisualKind.ILLUST -> ""
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            BatchTypePill(
                text = "${recommendationType(batch)} · $countUnit",
                icon = typeIcon,
                containerColor = typeContainer,
                contentColor = typeContent
            )
            if (batch.source == "shaft-first-page") {
                BatchMetaPill(
                    text = "Shaft 首屏快照",
                    containerColor = colorScheme.surfaceContainerHighest,
                    contentColor = colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = recommendationStatus(batch),
                style = typography.labelSmall,
                color = if (batch.status == RecommendationStatus.COMPLETE) typeContent else colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }

        Text(
            text = recommendationBatchTime(batch.createdAt),
            style = typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        if (previewSummary.isNotBlank()) {
            Text(
                text = previewSummary,
                style = typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Text(
            text = "批次 #${batch.id.take(8)}",
            style = typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color = colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
        )
    }
}

@Composable
private fun BatchTypePill(
    text: String,
    icon: DrawableResource,
    containerColor: Color,
    contentColor: Color
) {
    Surface(shape = CircleShape, color = containerColor) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = text,
                style = typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1
            )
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
    "artist" -> "画师推荐"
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
