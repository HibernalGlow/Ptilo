package org.nsh07.pomodoro.ui.quickreview

import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.workspace.PtiloWorkspaceContextBottomBar
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.keyboard_arrow_right
import tomato.shared.generated.resources.stop

/**
 * 快速回顾底部悬浮 MD3E 胶囊操作栏：
 * 直接复用统一的 [PtiloWorkspaceContextBottomBar]，注入上一批、下一批、本批标为已读与结束批次动作。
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
    onMinimize: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null,
    trailingBubbleSlot: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val actionSize = 38.dp
    PtiloWorkspaceContextBottomBar(
        onMinimize = onMinimize,
        onClose = onClose,
        trailingBubbleSlot = trailingBubbleSlot,
        hasContextActions = hasActiveBatch,
        actionSize = actionSize,
        barTestTag = "quick_review_bottom_bar",
        minimizeTestTag = "quick_review_minimize",
        closeTestTag = "quick_review_close",
        modifier = modifier
    ) {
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
    }
}
