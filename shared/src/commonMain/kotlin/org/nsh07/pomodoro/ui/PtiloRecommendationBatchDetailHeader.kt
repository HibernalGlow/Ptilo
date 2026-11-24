package org.nsh07.pomodoro.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.recall.PtiloRecallEntryAction
import org.nsh07.pomodoro.ui.recall.PtiloRecallSourceIds
import org.nsh07.pomodoro.ui.recall.ptiloRecallRequest
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.application.RecommendationHistoryUseCase
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.RecommendationBatch
import org.ptilo.core.domain.RecommendationStatus
import org.ptilo.core.domain.recall.RecallContentTypes
import org.ptilo.core.domain.recall.RecallSessionRequest
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.check

/**
 * 紧凑型批次详情头部卡片（Material 3 Expressive 规范）：
 * - 空间极致压缩：时间、技术元数据（批次 ID、毫秒时间戳）与操作整合为轻量流式卡片；
 * - 技术诊断信息做成微型可复制胶囊，点击即复制，杜绝大按钮和长文本占据半屏；
 * - 作为作品瀑布流列表的 header，向上滑动时自然随列表滚出屏幕隐藏，下滑时丝滑回落。
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BatchDetailHeaderCard(
    batch: RecommendationBatch,
    settings: PtiloSettings,
    onRecall: ((RecallSessionRequest) -> Unit)?,
    modifier: Modifier = Modifier
) {
    val type = when (batch.recommendationType) {
        RecommendationHistoryUseCase.NOVEL -> RecallContentTypes.NOVEL
        RecommendationHistoryUseCase.ARTIST -> RecallContentTypes.ARTIST
        else -> RecallContentTypes.ARTWORK
    }

    Surface(
        shape = shapes.large,
        color = colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // 第一行：时间与操作入口
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = recommendationBatchTime(batch.createdAt),
                    style = typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (onRecall != null && batch.itemCount > 0) {
                        PtiloRecallEntryAction(
                            ptiloRecallRequest(
                                PtiloRecallSourceIds.RECOMMENDATION_BATCH, batch.accountId,
                                "batchId" to batch.id, "contentType" to type
                            ),
                            onOpen = onRecall,
                            contentDescription = "回顾这个推荐批次",
                            size = 36.dp
                        )
                    }
                    if (type == RecallContentTypes.ARTWORK) {
                        PtiloFeedLayoutSwitch(
                            destination = FeedLayoutDestination.RECOMMENDATION_HISTORY,
                            settings = settings
                        )
                    }
                }
            }

            // 第二行：紧凑微型复制胶囊与分类标签合并展示，零空间浪费
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                // 批次类型
                BatchMetaPill(
                    text = recommendationType(batch),
                    containerColor = colorScheme.secondaryContainer,
                    contentColor = colorScheme.onSecondaryContainer
                )

                // 件数
                BatchMetaPill(
                    text = if (batch.recommendationType == RecommendationHistoryUseCase.ARTIST) {
                        "${batch.itemCount} 位画师"
                    } else {
                        "${batch.itemCount} 件作品"
                    },
                    containerColor = colorScheme.primaryContainer,
                    contentColor = colorScheme.onPrimaryContainer
                )

                // 批次状态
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

                // 微型批次 ID 复制胶囊
                BatchCopyPill(
                    label = "ID: #${batch.id.take(8)}",
                    fullText = batch.id,
                    successMessage = "已复制批次 ID",
                    tooltip = "点击复制完整批次 ID (${batch.id})"
                )

                // 微型时间戳复制胶囊
                BatchCopyPill(
                    label = "⏱ ${batch.createdAt}",
                    fullText = batch.createdAt.toString(),
                    successMessage = "已复制毫秒时间戳",
                    tooltip = "点击复制毫秒时间戳 (${batch.createdAt})"
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BatchCopyPill(
    label: String,
    fullText: String,
    successMessage: String,
    tooltip: String
) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1500)
            copied = false
        }
    }

    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(tooltip) } },
        state = rememberTooltipState()
    ) {
        Surface(
            shape = CircleShape,
            color = if (copied) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
            contentColor = if (copied) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
            modifier = Modifier
                .clip(CircleShape)
                .clickable {
                    clipboard.setText(AnnotatedString(fullText))
                    copied = true
                }
                .semantics {
                    role = Role.Button
                    contentDescription = tooltip
                }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                if (copied) {
                    Icon(
                        painter = painterResource(Res.drawable.check),
                        contentDescription = null,
                        modifier = Modifier.size(12.dp)
                    )
                }
                Text(
                    text = if (copied) "已复制" else label,
                    style = typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    fontWeight = if (copied) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}

@Preview(name = "批次详情精简卡片 · 360dp", widthDp = 360, heightDp = 90)
@Composable
private fun BatchDetailHeaderCardPreview() {
    TomatoTheme {
        Surface {
            CompositionLocalProvider(LocalPtiloUpdateFeedLayout provides { _, _ -> }) {
                BatchDetailHeaderCard(
                    batch = RecommendationBatch(
                        id = "05cb22ac-90c6-4f86-acab-70f2c0888868",
                        accountId = 1L,
                        recommendationType = RecommendationHistoryUseCase.ILLUST,
                        createdAt = 1795408966388L,
                        updatedAt = 1795408966388L,
                        lastFetchedAt = 1795408966388L,
                        status = RecommendationStatus.COMPLETE,
                        nextCursor = null,
                        itemCount = 38
                    ),
                    settings = PtiloSettings(),
                    onRecall = {}
                )
            }
        }
    }
}
