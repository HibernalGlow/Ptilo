package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.contracts.IllustSummaryDto
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.gavel

/**
 * 瀑布流插画卡片防误触磨砂毛玻璃遮罩（Frosted Glass Mute Overlay）：
 * - 当作品命中标签/画师/作品 ID 屏蔽规则时，卡片呈现高雅磨砂遮罩与屏蔽原因提示
 * - 支持「点击临时查看 (Tap-to-reveal)」，用户再次点击可重新遮罩
 */
@Composable
fun PtiloMuteOverlay(
    reason: MuteReason,
    onReveal: () -> Unit,
    modifier: Modifier = Modifier,
    onUnmute: (() -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colorScheme.surfaceContainerHighest.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onReveal)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            colorScheme.surface.copy(alpha = 0.85f),
                            colorScheme.surfaceContainerHigh.copy(alpha = 0.96f)
                        )
                    )
                )
                .padding(14.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = colorScheme.errorContainer.copy(alpha = 0.85f),
                    modifier = Modifier.size(40.dp)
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
                    text = "已根据您的规则屏蔽",
                    style = typography.labelMedium,
                    color = colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium
                )

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = colorScheme.errorContainer.copy(alpha = 0.4f)
                ) {
                    Text(
                        text = reason.description,
                        style = typography.bodySmall,
                        color = colorScheme.error,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }

                Spacer(Modifier.height(2.dp))

                Surface(
                    shape = CircleShape,
                    color = colorScheme.primaryContainer.copy(alpha = 0.8f),
                    modifier = Modifier.clip(CircleShape)
                ) {
                    Text(
                        text = "点击查看",
                        style = typography.labelSmall,
                        color = colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}

/**
 * 智能包装器：自动响应 PtiloMuteStore 中的屏蔽规则并为卡片添加 Tap-to-Reveal 交互
 */
@Composable
fun PtiloMutedCardContainer(
    illust: IllustSummaryDto,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val mutedUsers by PtiloMuteStore.mutedUsers.collectAsState()
    val mutedWorks by PtiloMuteStore.mutedWorks.collectAsState()
    val mutedTags by PtiloMuteStore.mutedTags.collectAsState()

    val muteReason = remember(illust, mutedUsers, mutedWorks, mutedTags) {
        PtiloMuteStore.checkMuteReason(illust)
    }

    var isRevealed by remember(illust.id) { mutableStateOf(false) }

    Box(modifier = modifier) {
        // 卡片主体内容
        content()

        // 屏蔽叠层状态
        if (muteReason != null) {
            AnimatedVisibility(
                visible = !isRevealed,
                enter = fadeIn(motionScheme.fastEffectsSpec()),
                exit = fadeOut(motionScheme.fastEffectsSpec()),
                modifier = Modifier.matchParentSize()
            ) {
                PtiloMuteOverlay(
                    reason = muteReason,
                    onReveal = { isRevealed = true },
                    onUnmute = {
                        when (muteReason) {
                            is MuteReason.TagMuted -> PtiloMuteStore.unmuteTag(muteReason.tag)
                            is MuteReason.UserMuted -> PtiloMuteStore.unmuteUser(muteReason.userId)
                            is MuteReason.WorkMuted -> PtiloMuteStore.unmuteWork(muteReason.workId)
                        }
                    }
                )
            }

            // 若用户临时点开查看，在卡片右上角显示微型“重新遮罩”按钮
            if (isRevealed) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .clip(CircleShape)
                        .clickable { isRevealed = false }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.gavel),
                            contentDescription = "重新遮罩",
                            tint = Color.White,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "已临时显隐 · 重新屏蔽",
                            style = typography.labelSmall.copy(fontSize = 10.sp),
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}
