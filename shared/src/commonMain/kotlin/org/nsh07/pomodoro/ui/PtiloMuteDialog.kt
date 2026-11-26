package org.nsh07.pomodoro.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.contracts.IllustSummaryDto
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.gavel

/**
 * 快捷屏蔽模态弹窗：
 * - 针对当前选中的作品，快速屏蔽其画师、作品 ID、或特定标签
 * - 实时同步至 PtiloMuteStore 与本地 SQLite
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloMuteDialog(
    illust: IllustSummaryDto,
    settings: org.ptilo.core.domain.PtiloSettings = org.ptilo.core.domain.PtiloSettings(),
    onDismiss: () -> Unit
) {
    val mutedUsers by PtiloMuteStore.mutedUsers.collectAsState()
    val mutedWorks by PtiloMuteStore.mutedWorks.collectAsState()
    val mutedTags by PtiloMuteStore.mutedTags.collectAsState()

    val isUserMuted = remember(mutedUsers, illust.authorId) {
        mutedUsers.any { it.userId == illust.authorId }
    }
    val isWorkMuted = remember(mutedWorks, illust.id) {
        mutedWorks.any { it.workId == illust.id }
    }

    var customTagInput by remember { mutableStateOf("") }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }

    PtiloExpressiveDialog(onDismissRequest = onDismiss) { entrance ->
        Surface(
            shape = shapes.extraLarge,
            color = colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 520.dp)
                .wrapContentHeight()
                .padding(8.dp)
                .then(entrance)
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 顶栏标题
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.errorContainer,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(Res.drawable.gavel),
                                    contentDescription = null,
                                    tint = colorScheme.onErrorContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Text(
                            text = "快捷屏蔽规则",
                            style = typography.titleLargeEmphasized,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    FilledTonalIconButton(onClick = onDismiss, shapes = IconButtonDefaults.shapes()) {
                        Icon(painterResource(Res.drawable.clear), contentDescription = "关闭")
                    }
                }

                // 作品简要卡片
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colorScheme.surfaceContainerLowest,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colorScheme.surfaceContainer)
                        ) {
                            PtiloAsyncImage(
                                url = illust.previewUrl,
                                settings = settings,
                                contentDescription = illust.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = illust.title.ifBlank { "无题 (ID: ${illust.id})" },
                                style = typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "作者: ${illust.authorName} (UID: ${illust.authorId})",
                                style = typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // 反馈提示
                if (feedbackMessage != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = feedbackMessage!!,
                            style = typography.bodySmall,
                            color = colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.5f))

                // 1. 屏蔽画师
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("画师屏蔽", style = typography.labelLarge, color = colorScheme.primary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(illust.authorName, style = typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text("UID: ${illust.authorId}", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                        }
                        Button(
                            onClick = {
                                if (isUserMuted) {
                                    PtiloMuteStore.unmuteUser(illust.authorId)
                                    feedbackMessage = "已解除画师「${illust.authorName}」的屏蔽"
                                } else {
                                    PtiloMuteStore.muteUser(illust.authorId, illust.authorName)
                                    feedbackMessage = "已屏蔽画师「${illust.authorName}」的所有作品"
                                }
                            },
                            colors = if (isUserMuted) ButtonDefaults.filledTonalButtonColors(
                                containerColor = colorScheme.errorContainer,
                                contentColor = colorScheme.onErrorContainer
                            ) else ButtonDefaults.buttonColors(),
                            shape = CircleShape
                        ) {
                            Text(if (isUserMuted) "已屏蔽 (点击解除)" else "屏蔽此画师")
                        }
                    }
                }

                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.5f))

                // 2. 屏蔽作品
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("单品屏蔽", style = typography.labelLarge, color = colorScheme.primary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(illust.title.ifBlank { "作品 #${illust.id}" }, style = typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Work ID: ${illust.id}", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                        }
                        Button(
                            onClick = {
                                if (isWorkMuted) {
                                    PtiloMuteStore.unmuteWork(illust.id)
                                    feedbackMessage = "已解除作品 #${illust.id} 的屏蔽"
                                } else {
                                    PtiloMuteStore.muteWork(illust.id, illust.title)
                                    feedbackMessage = "已屏蔽作品 #${illust.id}"
                                }
                            },
                            colors = if (isWorkMuted) ButtonDefaults.filledTonalButtonColors(
                                containerColor = colorScheme.errorContainer,
                                contentColor = colorScheme.onErrorContainer
                            ) else ButtonDefaults.buttonColors(),
                            shape = CircleShape
                        ) {
                            Text(if (isWorkMuted) "已屏蔽 (点击解除)" else "屏蔽此作品")
                        }
                    }
                }

                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.5f))

                // 3. 屏蔽标签
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("标签屏蔽 (点击加入/移出黑名单)", style = typography.labelLarge, color = colorScheme.primary)
                    if (illust.tags.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            illust.tags.forEach { tag ->
                                val isTagMuted = mutedTags.any { it.tag.trim().equals(tag.trim(), ignoreCase = true) }
                                FilterChip(
                                    selected = isTagMuted,
                                    onClick = {
                                        if (isTagMuted) {
                                            PtiloMuteStore.unmuteTag(tag)
                                            feedbackMessage = "已移出标签「$tag」"
                                        } else {
                                            PtiloMuteStore.muteTag(tag)
                                            feedbackMessage = "已屏蔽标签「$tag」"
                                        }
                                    },
                                    label = { Text("#$tag") },
                                    leadingIcon = if (isTagMuted) {
                                        { Icon(painterResource(Res.drawable.check), contentDescription = null, modifier = Modifier.size(16.dp)) }
                                    } else null,
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = colorScheme.errorContainer,
                                        selectedLabelColor = colorScheme.onErrorContainer
                                    )
                                )
                            }
                        }
                    } else {
                        Text("该作品无可用标签", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                    }

                    // 添加自定义标签输入框（M3E 填充型胶囊输入框 + 按钮）
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.surfaceContainerHighest,
                            modifier = Modifier.weight(1f)
                        ) {
                            TextField(
                                value = customTagInput,
                                onValueChange = { customTagInput = it },
                                placeholder = {
                                    Text(
                                        "输入自定义标签...",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                singleLine = true,
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                val tag = customTagInput.trim()
                                if (tag.isNotBlank()) {
                                    PtiloMuteStore.muteTag(tag)
                                    feedbackMessage = "已屏蔽标签「$tag」"
                                    customTagInput = ""
                                }
                            },
                            enabled = customTagInput.isNotBlank(),
                            shape = CircleShape
                        ) {
                            Text("添加", maxLines = 1, softWrap = false)
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))

                // 底部完成按钮
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape
                ) {
                    Text("完成")
                }
            }
        }
    }
}
