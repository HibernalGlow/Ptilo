package org.nsh07.pomodoro.ui.quickreview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.ptilo.core.contracts.IllustSummaryDto

internal const val QUICK_REVIEW_RESTART_MESSAGE = "应用组件版本不一致。请完全退出 Ptilo，再重新启动。"

internal data class QuickReviewPageState(
    val batch: QuickReviewBatchSnapshot? = null,
    val status: QuickReviewReadState = QuickReviewReadState.UNREAD,
    val reviewedCount: Int = 0,
    val busy: Boolean = false,
    val canUndo: Boolean = false,
    val error: String? = null,
    val requiresRestart: Boolean = false
)

internal enum class QuickReviewAction { Start, Previous, Next, Open, Read, Skip, Undo, Clear }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun QuickReviewPage(
    state: QuickReviewPageState,
    bottomPadding: Dp,
    onAction: (QuickReviewAction) -> Unit,
    artwork: @Composable (IllustSummaryDto, Modifier) -> Unit
) {
    val batch = state.batch
    val work = batch?.works?.getOrNull(batch.currentIndex)
    var confirmClear by rememberSaveable(batch?.id) { mutableStateOf(false) }
    val enabled = !state.busy && !state.requiresRestart

    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val compact = maxWidth < 600.dp
        Column(
            Modifier.widthIn(max = 688.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = bottomPadding + 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            state.error?.let { error ->
                Surface(shape = shapes.medium, color = colorScheme.errorContainer) {
                    Text(
                        error,
                        Modifier.fillMaxWidth().padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite },
                        style = typography.bodyMedium
                    )
                }
            }
            if (batch != null && work != null) {
                Text(
                    "第 ${batch.currentIndex + 1} / ${batch.works.size} 张 · 已处理 ${state.reviewedCount} 张",
                    Modifier.semantics { heading() },
                    style = typography.titleMedium
                )
                LinearWavyProgressIndicator(
                    progress = { state.reviewedCount.toFloat() / batch.works.size },
                    modifier = Modifier.fillMaxWidth()
                )
                Surface(shape = shapes.largeIncreased, color = colorScheme.surfaceContainerLow) {
                    Column {
                        artwork(work, Modifier.fillMaxWidth().height(if (compact) 216.dp else 320.dp))
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(work.title.ifBlank { "作品 #${work.id}" }, style = typography.titleLarge)
                            Text(
                                work.authorName.ifBlank { "未知画师" } + " · " + state.status.label,
                                color = colorScheme.onSurfaceVariant,
                                style = typography.bodyMedium
                            )
                        }
                    }
                }
                QuickReviewControls(state, batch, onAction, onClearRequest = { confirmClear = true })
            } else {
                Surface(shape = shapes.largeIncreased, color = colorScheme.surfaceContainerLow) {
                    Column(
                        Modifier.fillMaxWidth().padding(if (compact) 20.dp else 28.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("逐张回顾作品", Modifier.semantics { heading() }, style = typography.headlineSmall)
                        Text(
                            "从近期收藏和本机浏览历史创建批次。退出后再打开，会回到上次停留的作品。",
                            style = typography.bodyLarge
                        )
                        if (state.busy) {
                            Box(contentAlignment = Alignment.CenterStart) { LoadingIndicator() }
                        } else if (enabled) {
                            Button(onClick = { onAction(QuickReviewAction.Start) }, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text(if (state.error == null) "开始回顾" else "重试")
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("结束当前批次？") },
            text = { Text("会清除这批作品的顺序与停留位置，保留已读和跳过标记。") },
            confirmButton = {
                TextButton(enabled = enabled, onClick = {
                    confirmClear = false
                    onAction(QuickReviewAction.Clear)
                }) { Text("结束批次") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("取消") } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickReviewControls(
    state: QuickReviewPageState,
    batch: QuickReviewBatchSnapshot,
    onAction: (QuickReviewAction) -> Unit,
    onClearRequest: () -> Unit
) {
    val enabled = !state.busy && !state.requiresRestart
    val touchTarget = Modifier.heightIn(min = 48.dp)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { onAction(QuickReviewAction.Open) }, modifier = touchTarget, enabled = enabled) {
            Text("打开作品")
        }
        OutlinedButton(onClick = { onAction(QuickReviewAction.Read) }, modifier = touchTarget,
            enabled = enabled && state.status != QuickReviewReadState.READ) { Text("标为已读") }
        OutlinedButton(onClick = { onAction(QuickReviewAction.Skip) }, modifier = touchTarget,
            enabled = enabled && (state.status == QuickReviewReadState.UNREAD || state.status == QuickReviewReadState.VIEWED)) {
            Text("跳过")
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = { onAction(QuickReviewAction.Previous) }, modifier = touchTarget,
            enabled = enabled && batch.currentIndex > 0) { Text("上一张") }
        TextButton(onClick = { onAction(QuickReviewAction.Next) }, modifier = touchTarget,
            enabled = enabled && batch.currentIndex < batch.works.lastIndex) { Text("下一张") }
        if (state.canUndo) {
            TextButton(onClick = { onAction(QuickReviewAction.Undo) }, modifier = touchTarget, enabled = enabled) {
                Text("撤销已读")
            }
        }
        TextButton(onClick = onClearRequest, modifier = touchTarget, enabled = enabled) { Text("结束批次") }
    }
}

private val QuickReviewReadState.label: String
    get() = when (this) {
        QuickReviewReadState.UNREAD -> "未读"
        QuickReviewReadState.VIEWED -> "已查看"
        QuickReviewReadState.READ -> "已读"
        QuickReviewReadState.SKIPPED -> "已跳过"
    }
