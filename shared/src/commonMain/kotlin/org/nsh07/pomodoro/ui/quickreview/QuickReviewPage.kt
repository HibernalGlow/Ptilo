package org.nsh07.pomodoro.ui.quickreview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Icon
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
import org.jetbrains.compose.resources.painterResource
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.settings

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
    data class SaveSettings(val preferences: QuickReviewPreferences) : QuickReviewCommand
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
    val batch = state.batch
    val work = batch?.works?.getOrNull(batch.currentIndex)
    var confirmClear by rememberSaveable(batch?.id) { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showFocusedWork by rememberSaveable(batch?.id, state.preferences.layout) { mutableStateOf(false) }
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
            QuickReviewToolbar(
                enabled = enabled,
                showGalleryBack = useGrid && work != null && !showGrid,
                onBackToGallery = { showFocusedWork = false },
                onOpenSettings = { showSettings = true }
            )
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
                    "第 ${batch.currentIndex + 1} / ${batch.works.size} 件作品 · 已处理 ${state.reviewedCount} 件",
                    Modifier.semantics { heading() },
                    style = typography.titleMedium
                )
                LinearWavyProgressIndicator(
                    progress = { state.reviewedCount.toFloat() / batch.works.size },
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
                        showFocusedWork = true
                        if (index != batch.currentIndex) onAction(QuickReviewCommand.SelectWork(index))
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
                QuickReviewStart(state, compact, bottomPadding, enabled, onStart = { onAction(QuickReviewAction.Start) })
            }
        }
    }

    if (showSettings) {
        QuickReviewSettingsDialog(state.preferences, hasAccount, onDismiss = { showSettings = false }) { preferences ->
            showSettings = false
            if (preferences != state.preferences) onAction(QuickReviewCommand.SaveSettings(preferences))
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
private fun QuickReviewToolbar(enabled: Boolean, showGalleryBack: Boolean, onBackToGallery: () -> Unit, onOpenSettings: () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onOpenSettings, enabled = enabled, modifier = Modifier.heightIn(min = 48.dp)) {
            Icon(painterResource(Res.drawable.settings), contentDescription = null)
            Text("回顾设置", Modifier.padding(start = 8.dp))
        }
        if (showGalleryBack) {
            TextButton(onClick = onBackToGallery, modifier = Modifier.heightIn(min = 48.dp)) { Text("返回网格") }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun QuickReviewStart(state: QuickReviewPageState, compact: Boolean, bottomPadding: Dp, enabled: Boolean, onStart: () -> Unit) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = bottomPadding + 16.dp)) {
        Surface(shape = shapes.largeIncreased, color = colorScheme.surfaceContainerLow) {
            Column(
                Modifier.fillMaxWidth().padding(if (compact) 20.dp else 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("开始一批回顾", Modifier.semantics { heading() }, style = typography.headlineSmall)
                Text("根据回顾设置创建批次。离开后可以回到上次停留的作品和图片。", style = typography.bodyLarge)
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
            enabled = enabled && batch.currentIndex > 0) { Text("上一件作品") }
        TextButton(onClick = { onAction(QuickReviewAction.Next) }, modifier = touchTarget,
            enabled = enabled && batch.currentIndex < batch.works.lastIndex) { Text("下一件作品") }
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
        QuickReviewReadState.VIEWED -> "已查看"
        QuickReviewReadState.READ -> "已读"
        QuickReviewReadState.SKIPPED -> "已跳过"
    }
