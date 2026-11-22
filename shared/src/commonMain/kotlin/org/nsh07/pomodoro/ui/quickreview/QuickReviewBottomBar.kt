package org.nsh07.pomodoro.ui.quickreview

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.keyboard_arrow_right
import tomato.shared.generated.resources.settings
import tomato.shared.generated.resources.stop

/**
 * 快速回顾底部悬浮 MD3E 胶囊操作栏：
 * 对齐画师工作区底栏视觉规范，将收起气泡、上一批、下一批、结束批次、回顾设置、关闭与工作区气泡入口收拢至底部。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun QuickReviewBottomBar(
    hasActiveBatch: Boolean,
    enabled: Boolean,
    canGoPreviousBatch: Boolean,
    canGoNextSavedBatch: Boolean,
    onPreviousBatch: () -> Unit,
    onNextBatch: () -> Unit,
    onCompleteBatch: () -> Unit,
    onEndBatch: () -> Unit,
    onOpenSettings: () -> Unit,
    onMinimize: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null,
    trailingBubbleSlot: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier.padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        val actionSize = 38.dp

        Surface(
            shape = CircleShape,
            color = colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            shadowElevation = 10.dp,
            border = BorderStroke(1.dp, colorScheme.outlineVariant),
            modifier = Modifier.testTag("quick_review_bottom_bar")
        ) {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (onMinimize != null) {
                    FilledTonalIconButton(
                        onClick = onMinimize,
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.size(actionSize).testTag("quick_review_minimize")
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.arrow_down),
                            contentDescription = "收起为特殊界面气泡",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                if (hasActiveBatch) {
                    FilledTonalIconButton(
                        onClick = onPreviousBatch,
                        enabled = enabled && canGoPreviousBatch,
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.size(actionSize).testTag("quick_review_prev_batch")
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.keyboard_arrow_right),
                            contentDescription = "上一批",
                            modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = 180f }
                        )
                    }

                    FilledTonalIconButton(
                        onClick = onNextBatch,
                        enabled = enabled,
                        shapes = IconButtonDefaults.shapes(),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = colorScheme.primaryContainer,
                            contentColor = colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.size(actionSize).testTag("quick_review_next_batch")
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.keyboard_arrow_right),
                            contentDescription = if (canGoNextSavedBatch) "下一批" else "快进下一批",
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    FilledTonalIconButton(
                        onClick = onCompleteBatch,
                        enabled = enabled,
                        shapes = IconButtonDefaults.shapes(),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = colorScheme.tertiaryContainer,
                            contentColor = colorScheme.onTertiaryContainer
                        ),
                        modifier = Modifier.size(actionSize).testTag("quick_review_complete_batch")
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.check),
                            contentDescription = "本批全部标为已读",
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    FilledTonalIconButton(
                        onClick = onEndBatch,
                        enabled = enabled,
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.size(actionSize).testTag("quick_review_end_batch")
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.stop),
                            contentDescription = "结束批次",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                FilledTonalIconButton(
                    onClick = onOpenSettings,
                    enabled = enabled,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(actionSize).testTag("quick_review_settings")
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.settings),
                        contentDescription = "回顾设置",
                        modifier = Modifier.size(18.dp)
                    )
                }

                if (onClose != null) {
                    FilledTonalIconButton(
                        onClick = onClose,
                        shapes = IconButtonDefaults.shapes(),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = colorScheme.errorContainer,
                            contentColor = colorScheme.onErrorContainer
                        ),
                        modifier = Modifier.size(actionSize).testTag("quick_review_close")
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.clear),
                            contentDescription = "关闭快速回顾",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                trailingBubbleSlot?.invoke()
            }
        }
    }
}
