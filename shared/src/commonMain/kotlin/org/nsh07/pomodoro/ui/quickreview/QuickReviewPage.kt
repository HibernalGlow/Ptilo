package org.nsh07.pomodoro.ui.quickreview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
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

internal const val QUICK_REVIEW_RESTART_MESSAGE = "应用组件版本不一致。请完全退出 Ptilo，再重新启动。"

internal data class QuickReviewPageState(
    val batch: QuickReviewBatchSnapshot? = null,
    val status: QuickReviewReadState = QuickReviewReadState.UNREAD,
    val reviewedCount: Int = 0,
    val busy: Boolean = false,
    val canUndo: Boolean = false,
    val error: String? = null,
    val requiresRestart: Boolean = false,
    val preferences: QuickReviewPreferences = QuickReviewPreferences(),
    val statuses: Map<Long, QuickReviewReadState> = emptyMap()
)

internal sealed interface QuickReviewCommand {
    data class SelectWork(val index: Int) : QuickReviewCommand
    data class SelectPage(val index: Int) : QuickReviewCommand
    data class SavePreferences(val preferences: QuickReviewPreferences) : QuickReviewCommand
    data class ResetRead(val scope: QuickReviewResetScope) : QuickReviewCommand
}

internal enum class QuickReviewAction : QuickReviewCommand {
    Start, Previous, Next, Open, Read, Skip, Undo, Clear, LoadImages
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun QuickReviewPage(
    state: QuickReviewPageState,
    bottomPadding: Dp,
    hasAccount: Boolean,
    onAction: (QuickReviewCommand) -> Unit,
    artwork: ReviewArt
) {
    var showOptions by rememberSaveable { mutableStateOf(false) }
    if (showOptions) {
        QuickReviewOptionsPanel(
            state.preferences, hasAccount, state.batch != null, state.busy,
            onDismiss = { showOptions = false },
            onSave = { showOptions = false; onAction(QuickReviewCommand.SavePreferences(it)) },
            onReset = { showOptions = false; onAction(QuickReviewCommand.ResetRead(it)) }
        )
    }
    val batch = state.batch
    val work = batch?.displayWorks?.getOrNull(batch.currentIndex)
    var confirmClear by rememberSaveable(batch?.id) { mutableStateOf(false) }
    var showFocusedWork by rememberSaveable(batch?.id, state.preferences.layout) { mutableStateOf(false) }
    var pendingFocus by rememberSaveable(batch?.id) { mutableStateOf<Int?>(null) }
    LaunchedEffect(pendingFocus, batch?.currentIndex, state.busy) {
        val target = pendingFocus
        if (target != null && !state.busy) {
            if (target == batch?.currentIndex) showFocusedWork = true
            pendingFocus = null
        }
    }
    val useGrid = state.preferences.layout == QuickReviewLayout.GRID
    val showGrid = batch != null && useGrid && !showFocusedWork
    val enabled = !state.busy && !state.requiresRestart

    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val compact = maxWidth < 600.dp
        Column(
            Modifier.widthIn(max = if (showGrid) 1040.dp else 688.dp).fillMaxSize()
                .padding(start = 16.dp, end = 16.dp, top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { showOptions = true }, enabled = enabled, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("回顾设置")
                }
            }
            if (useGrid && work != null && !showGrid) {
                TextButton(onClick = { showFocusedWork = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text("返回网格") }
            }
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
                    (batch.source?.let { "${it.label} · " } ?: "") + "第 ${batch.currentIndex + 1} / ${batch.displayWorks.size} 件作品 · 已处理 ${state.reviewedCount} 件",
                    Modifier.semantics { heading() },
                    style = typography.titleMedium
                )
                LinearWavyProgressIndicator(
                    progress = { state.reviewedCount.toFloat() / batch.displayWorks.size },
                    modifier = Modifier.fillMaxWidth()
                )
                val gridState = key(batch.id) { rememberLazyGridState(batch.currentIndex) }
                if (showGrid) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { showFocusedWork = true }, enabled = enabled, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("继续回顾")
                        }
                        TextButton(onClick = { confirmClear = true }, enabled = enabled, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("结束批次")
                        }
                    }
                    QuickReviewGallery(batch, state.statuses, gridState, compact, bottomPadding, enabled, onSelect = { index ->
                        if (index == batch.currentIndex) showFocusedWork = true else {
                            pendingFocus = index
                            onAction(QuickReviewCommand.SelectWork(index))
                        }
                    }, artwork = artwork)
                } else {
                    val scroll = rememberScrollState()
                    Column(
                        Modifier.fillMaxWidth().verticalScroll(scroll).padding(bottom = bottomPadding + 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        QuickReviewArtwork(work, state, compact, onAction, artwork)
                        QuickReviewControls(state, batch, onAction, onClearRequest = { confirmClear = true })
                    }
                }
            } else {
                QuickReviewStart(state, if (hasAccount) state.preferences.source else QuickReviewSource.HISTORY, compact, bottomPadding, enabled, onStart = { onAction(QuickReviewAction.Start) })
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("结束当前批次？") },
            text = { Text("会清除这批作品的顺序与停留位置，保留已读记录和跳过标记。") },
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun QuickReviewStart(state: QuickReviewPageState, source: QuickReviewSource, compact: Boolean, bottomPadding: Dp, enabled: Boolean, onStart: () -> Unit) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = bottomPadding + 16.dp)) {
        Surface(shape = shapes.largeIncreased, color = colorScheme.surfaceContainerLow) {
            Column(
                Modifier.fillMaxWidth().padding(if (compact) 20.dp else 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("开始一批回顾", Modifier.semantics { heading() }, style = typography.headlineSmall)
                Text("${state.preferences.media.label} · ${source.label} · ${state.preferences.batchSize.takeIf { it > 0 }?.let { "最多 $it 件" } ?: "不限数量"}", style = typography.bodyLarge)
                Text("在设置 → 浏览与过滤 → 快速回顾中更改。", style = typography.bodyMedium)
                if (state.busy) {
                    Box(contentAlignment = Alignment.CenterStart) { LoadingIndicator() }
                } else if (enabled) {
                    Button(onClick = onStart, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(if (state.error == null) "开始回顾" else "重试")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickReviewControls(
    state: QuickReviewPageState,
    batch: QuickReviewBatchSnapshot,
    onAction: (QuickReviewCommand) -> Unit,
    onClearRequest: () -> Unit
) {
    val enabled = !state.busy && !state.requiresRestart
    val touchTarget = Modifier.heightIn(min = 48.dp)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { onAction(QuickReviewAction.Open) }, modifier = touchTarget, enabled = enabled) {
            Text(if (batch.media == QuickReviewMedia.NOVELS) "打开小说详情" else "打开作品")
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
            enabled = enabled && batch.currentIndex > 0) { Text("上一件作品") }
        TextButton(onClick = { onAction(QuickReviewAction.Next) }, modifier = touchTarget,
            enabled = enabled && batch.currentIndex < batch.displayWorks.lastIndex) { Text("下一件作品") }
        if (state.canUndo) {
            TextButton(onClick = { onAction(QuickReviewAction.Undo) }, modifier = touchTarget, enabled = enabled) {
                Text("撤销已读")
            }
        }
        TextButton(onClick = onClearRequest, modifier = touchTarget, enabled = enabled) { Text("结束批次") }
    }
}

internal val QuickReviewReadState.label: String
    get() = when (this) {
        QuickReviewReadState.UNREAD -> "未读"
        QuickReviewReadState.VIEWED -> "部分已读"
        QuickReviewReadState.READ -> "已读"
        QuickReviewReadState.SKIPPED -> "已跳过"
    }
