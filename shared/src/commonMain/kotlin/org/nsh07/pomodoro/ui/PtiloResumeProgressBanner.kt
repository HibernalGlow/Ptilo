package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.domain.FeedProgressCheckpoint
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.restore

/**
 * 独立使用场景的阅读进度恢复提示条：
 * - 在主界面内存在 [LocalPulseHubHost] 时，由顶栏悬浮通知层 [PtiloTopNotificationOverlayHost]
 *   或桌面侧栏中枢统一承载，此处自动静默，不再悬浮遮挡下方瀑布流卡片；
 * - 独立预览或无宿主页面仍可复用同一套 Rhythm 风格 Expressive 悬浮胶囊视觉。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloResumeProgressBanner(
    controller: PtiloFeedProgressController,
    modifier: Modifier = Modifier
) {
    val notificationCenter = org.nsh07.pomodoro.ui.notification.LocalNotificationCenter.current
        ?: LocalPulseHubHost.current?.notificationCenter
    val updateSettings = LocalPtiloUpdateSettings.current
    val suppressedByCenter = notificationCenter?.shouldSuppressInlineBanner(controller) == true
    val visible = !suppressedByCenter &&
        !PtiloNotificationDndStore.mutedForSession &&
        (controller.shouldShowBanner || controller.isLocating || controller.showUndoTop)

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            animationSpec = motionScheme.defaultSpatialSpec(),
            initialOffsetY = { -it }
        ) + scaleIn(
            animationSpec = motionScheme.defaultSpatialSpec(),
            initialScale = 0.90f
        ) + fadeIn(animationSpec = motionScheme.fastEffectsSpec()),
        exit = slideOutVertically(
            animationSpec = motionScheme.defaultSpatialSpec(),
            targetOffsetY = { -it }
        ) + scaleOut(
            animationSpec = motionScheme.fastSpatialSpec(),
            targetScale = 0.92f
        ) + fadeOut(animationSpec = motionScheme.fastEffectsSpec()),
        modifier = modifier
    ) {
        PtiloResumeProgressBannerContent(
            targetCheckpoint = controller.targetCheckpoint,
            currentDeviceId = controller.currentDeviceId,
            isLocating = controller.isLocating,
            locatingPage = controller.locatingPage,
            showUndoTop = controller.showUndoTop,
            onResume = { controller.resume() },
            onEnableAutoResume = { controller.enableAutoResume(updateSettings) },
            onCancelLocating = { controller.cancelLocating() },
            onUndoToTop = { controller.undoToTop() },
            onMuteForSession = { controller.muteForSession() },
            onDismiss = {
                if (controller.showUndoTop) {
                    controller.dismissUndo()
                } else {
                    controller.dismissBanner()
                }
            }
        )
    }
}

/**
 * 参考 Rhythm（cromaguy/Rhythm）设计的顶栏悬浮通知胶囊：
 * 左侧为持续形变的 Expressive 形状动画徽标，右侧提供「每次自动恢复」「恢复」按钮、勿扰铃铛按钮与关闭按钮。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloResumeProgressBannerContent(
    targetCheckpoint: FeedProgressCheckpoint?,
    currentDeviceId: String,
    isLocating: Boolean,
    locatingPage: Int,
    showUndoTop: Boolean,
    onResume: () -> Unit,
    onCancelLocating: () -> Unit,
    onUndoToTop: () -> Unit,
    onDismiss: () -> Unit,
    onMuteForSession: (() -> Unit)? = null,
    onEnableAutoResume: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = shapes.extraLarge,
        color = colorScheme.secondaryContainer,
        contentColor = colorScheme.onSecondaryContainer,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.24f)),
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp)
            .padding(horizontal = 14.dp, vertical = 4.dp)
            .semantics { contentDescription = "阅读进度恢复通知" }
    ) {
        when {
            // 状态 1：翻页定位中（Expressive 形状加载动画）
            isLocating -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LoadingIndicator(
                        modifier = Modifier.size(28.dp),
                        color = colorScheme.primary
                    )
                    Text(
                        text = "正在定位第 $locatingPage/5 页…",
                        style = typography.labelLarge,
                        color = colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onCancelLocating,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text("停止", style = typography.labelMedium)
                    }
                }
            }

            // 状态 2：恢复成功后 3 秒撤销回到顶部
            showUndoTop -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RhythmExpressiveShapeBadge(
                        icon = Res.drawable.restore,
                        contentDescription = null,
                        containerColor = colorScheme.primaryContainer,
                        contentColor = colorScheme.onPrimaryContainer,
                        size = 32.dp,
                        iconSize = 16.dp,
                        seedIndex = 2
                    )

                    Text(
                        text = "已恢复到上次阅读位置",
                        style = typography.labelLarge,
                        color = colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Button(
                        onClick = onUndoToTop,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colorScheme.primary,
                            contentColor = colorScheme.onPrimary
                        ),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text("回顶部", style = typography.labelMedium)
                    }

                    if (onMuteForSession != null) {
                        IconButton(
                            onClick = onMuteForSession,
                            modifier = Modifier
                                .size(30.dp)
                                .semantics { contentDescription = "本次运行勿扰" }
                        ) {
                            ExpressiveBellDndIcon(
                                tint = colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.clear),
                            contentDescription = "关闭提示",
                            tint = colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // 状态 3：常态断点恢复提示（双行防挤压布局，360dp 窄屏下按钮与文案互不遮挡）
            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RhythmExpressiveShapeBadge(
                            icon = Res.drawable.restore,
                            contentDescription = null,
                            containerColor = colorScheme.primary,
                            contentColor = colorScheme.onPrimary,
                            size = 32.dp,
                            iconSize = 16.dp,
                            seedIndex = 0
                        )

                        val cp = targetCheckpoint
                        val displayText = when {
                            cp == null -> "上次看到历史位置"
                            cp.deviceId.isNotBlank() && cp.deviceId != currentDeviceId -> {
                                val deviceName = cp.deviceLabel.ifBlank { "其他设备" }
                                "接力 $deviceName · 第 ${cp.approxIndex + 1} 项"
                            }
                            else -> {
                                val timeDesc = formatFeedRelativeTime(cp.updatedAt)
                                "上次看到第 ${cp.approxIndex + 1} 项 · $timeDesc"
                            }
                        }

                        Text(
                            text = displayText,
                            style = typography.labelLarge,
                            color = colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )

                        if (onMuteForSession != null) {
                            IconButton(
                                onClick = onMuteForSession,
                                modifier = Modifier
                                    .size(30.dp)
                                    .semantics { contentDescription = "本次运行勿扰" }
                            ) {
                                ExpressiveBellDndIcon(
                                    tint = colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.clear),
                                contentDescription = "关闭",
                                tint = colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                    ) {
                        if (onEnableAutoResume != null) {
                            FilledTonalButton(
                                onClick = onEnableAutoResume,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = colorScheme.surfaceContainerHigh,
                                    contentColor = colorScheme.onSurface
                                ),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Text("每次自动恢复", style = typography.labelMedium, maxLines = 1)
                            }
                        }

                        Button(
                            onClick = onResume,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colorScheme.primary,
                                contentColor = colorScheme.onPrimary
                            ),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Text("恢复", style = typography.labelMedium, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
