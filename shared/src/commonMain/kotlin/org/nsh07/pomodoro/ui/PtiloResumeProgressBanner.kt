package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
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
 * Material 3 Expressive 浮动阅读进度恢复胶囊条。
 *
 * 规范与特性：
 * 1. 动效遵循 Expressive Motion：入场与出场采用 motionScheme.defaultSpatialSpec() 纵向滑入滑出。
 * 2. 视觉层级：shapes.extraLarge 胶囊圆角，secondaryContainer 容器色与 tonalElevation 6.dp。
 * 3. 左侧徽标：采用 ExpressiveShapeRole.FEATURE_BADGE 形状点缀。
 * 4. 中间文案：自动区分本机恢复（'上次看到第 X 项 · Y 分钟前'）与跨设备接力（'接力 Mac · 第 X 项'），且用 weight(1f) 自适应 360dp 窄屏。
 * 5. 定位态：轻量环形进度条 + '正在定位第 3/5 页…' + '停止' 按钮。
 * 6. 恢复撤销：恢复定位后提供 3 秒 '回到顶部' 快速回退入口。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloResumeProgressBanner(
    controller: PtiloFeedProgressController,
    modifier: Modifier = Modifier
) {
    val pulseHubHost = LocalPulseHubHost.current
    val suppressedByHub = pulseHubHost?.shouldSuppressFloatingBanner(controller) == true
    val visible = !suppressedByHub && (controller.shouldShowBanner || controller.isLocating || controller.showUndoTop)

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            animationSpec = motionScheme.defaultSpatialSpec(),
            initialOffsetY = { -it }
        ) + fadeIn(animationSpec = motionScheme.defaultEffectsSpec()),
        exit = slideOutVertically(
            animationSpec = motionScheme.defaultSpatialSpec(),
            targetOffsetY = { -it }
        ) + fadeOut(animationSpec = motionScheme.defaultEffectsSpec()),
        modifier = modifier
    ) {
        PtiloResumeProgressBannerContent(
            targetCheckpoint = controller.targetCheckpoint,
            currentDeviceId = controller.currentDeviceId,
            isLocating = controller.isLocating,
            locatingPage = controller.locatingPage,
            showUndoTop = controller.showUndoTop,
            onResume = { controller.resume() },
            onCancelLocating = { controller.cancelLocating() },
            onUndoToTop = { controller.undoToTop() },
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
 * 无状态纯展示版阅读进度恢复条，供 Preview 与测试直接调用。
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
    modifier: Modifier = Modifier
) {
    Surface(
        shape = shapes.extraLarge,
        color = colorScheme.secondaryContainer,
        contentColor = colorScheme.onSecondaryContainer,
        tonalElevation = 6.dp,
        shadowElevation = 3.dp,
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp)
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .semantics { contentDescription = "阅读进度恢复提示" }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when {
                // 状态 1：翻页定位中
                isLocating -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.5.dp,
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
                        shape = CircleShape
                    ) {
                        Text("停止", style = typography.labelMedium)
                    }
                }

                // 状态 2：恢复成功后 3 秒撤销回到顶部
                showUndoTop -> {
                    val badgeShape = rememberRoleMorphShape(
                        role = ExpressiveShapeRole.FEATURE_BADGE,
                        groupKey = "feed_resume_badge",
                        index = 0
                    )
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(badgeShape)
                            .background(colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.restore),
                            contentDescription = null,
                            tint = colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    Text(
                        text = "已定位到上次阅读位置",
                        style = typography.labelLarge,
                        color = colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Button(
                        onClick = onUndoToTop,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colorScheme.primary,
                            contentColor = colorScheme.onPrimary
                        )
                    ) {
                        Text("回到顶部", style = typography.labelMedium)
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.clear),
                            contentDescription = "关闭提示",
                            tint = colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                // 状态 3：常态断点恢复提示
                else -> {
                    val badgeShape = rememberRoleMorphShape(
                        role = ExpressiveShapeRole.FEATURE_BADGE,
                        groupKey = "feed_resume_badge",
                        index = 1
                    )
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(badgeShape)
                            .background(colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.restore),
                            contentDescription = null,
                            tint = colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }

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

                    Button(
                        onClick = onResume,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colorScheme.primary,
                            contentColor = colorScheme.onPrimary
                        )
                    ) {
                        Text("继续", style = typography.labelMedium)
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.clear),
                            contentDescription = "忽略",
                            tint = colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}
