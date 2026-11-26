package org.nsh07.pomodoro.ui.quickreview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.domain.FeedLayoutMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuickReviewOptionsPanel(
    preferences: QuickReviewPreferences,
    hasAccount: Boolean,
    hasBatch: Boolean,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (QuickReviewPreferences) -> Unit,
    onReset: (QuickReviewResetScope) -> Unit,
    feedLayout: FeedLayoutMode = FeedLayoutMode.MASONRY,
    onFeedLayoutChange: (FeedLayoutMode) -> Unit = {},
    useStackMode: Boolean = false,
    onUseStackModeChange: (Boolean) -> Unit = {},
    autoAdvance: Boolean = false,
    onAutoAdvanceChange: (Boolean) -> Unit = {},
    fixedSourceLabel: String? = null
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        QuickReviewOptionsContent(
            preferences = preferences,
            hasAccount = hasAccount,
            hasBatch = hasBatch,
            busy = busy,
            onDismiss = onDismiss,
            onSave = onSave,
            onReset = onReset,
            feedLayout = feedLayout,
            onFeedLayoutChange = onFeedLayoutChange,
            useStackMode = useStackMode,
            onUseStackModeChange = onUseStackModeChange,
            autoAdvance = autoAdvance,
            onAutoAdvanceChange = onAutoAdvanceChange,
            fixedSourceLabel = fixedSourceLabel
        )
    }
}

@Composable
private fun QuickReviewOptionsContent(
    preferences: QuickReviewPreferences,
    hasAccount: Boolean,
    hasBatch: Boolean,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (QuickReviewPreferences) -> Unit,
    onReset: (QuickReviewResetScope) -> Unit,
    feedLayout: FeedLayoutMode = FeedLayoutMode.MASONRY,
    onFeedLayoutChange: (FeedLayoutMode) -> Unit = {},
    useStackMode: Boolean = false,
    onUseStackModeChange: (Boolean) -> Unit = {},
    autoAdvance: Boolean = false,
    onAutoAdvanceChange: (Boolean) -> Unit = {},
    fixedSourceLabel: String? = null
) {
    Column(
        Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("回顾设置", Modifier.weight(1f).semantics { heading() }, style = typography.headlineSmall)
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("关闭") }
        }
        QuickReviewSettingsContent(
            saved = preferences,
            hasAccount = hasAccount,
            onSave = onSave,
            busy = busy,
            saveLabel = "保存并应用",
            feedLayout = feedLayout,
            onFeedLayoutChange = onFeedLayoutChange,
            useStackMode = useStackMode,
            onUseStackModeChange = onUseStackModeChange,
            autoAdvance = autoAdvance,
            onAutoAdvanceChange = onAutoAdvanceChange,
            fixedSourceLabel = fixedSourceLabel
        )
        QuickReviewResetSection(hasBatch, hasAccount, busy, onReset)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuickReviewResetSection(
    hasBatch: Boolean,
    hasAccount: Boolean,
    busy: Boolean,
    onReset: (QuickReviewResetScope) -> Unit
) {
    var pending by rememberSaveable { mutableStateOf<QuickReviewResetScope?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = "修复已读记录",
            style = typography.titleMediumEmphasized,
            color = colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
        )
        SegmentedListItem(
            onClick = {},
            colors = listItemColors,
            shapes = segmentedListItemShapes(0, 1),
            content = {
                Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "清除误标的已读及逐页阅读进度，同时移除旧回顾批次。不会取消收藏、删除作品或推荐历史，也不影响其他账号；已跳过记录保留。",
                        style = typography.bodyMedium,
                        color = colorScheme.onSurfaceVariant
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (hasBatch) {
                            OutlinedButton(
                                onClick = { pending = QuickReviewResetScope.CURRENT_BATCH },
                                enabled = !busy,
                                shape = CircleShape
                            ) {
                                Text("重置本批已读")
                            }
                        }
                        TextButton(
                            onClick = { pending = QuickReviewResetScope.ACCOUNT },
                            enabled = !busy
                        ) {
                            Text(if (hasAccount) "重置当前账号全部已读" else "重置本机游客已读")
                        }
                    }
                }
            }
        )
    }
    pending?.let { scope ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(if (scope == QuickReviewResetScope.CURRENT_BATCH) "重置本批已读？" else "重置全部已读？") },
            text = { Text("此操作无法撤销。旧批次缓存会一并清除，按已保存的设置生成新回顾；若网络不可用，下次开始时会重新生成。重新打开或收藏作品后仍会正常记录已读。") },
            confirmButton = {
                TextButton(enabled = !busy, onClick = { pending = null; onReset(scope) }) { Text("重置已读") }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("取消") } }
        )
    }
}

@Preview(name = "Review settings — phone light", widthDp = 400, heightDp = 850)
@Composable
private fun QuickReviewOptionsPhonePreview() = QuickReviewOptionsPreview(false)

@Preview(name = "Review settings — expanded dark", widthDp = 720, heightDp = 900)
@Composable
private fun QuickReviewOptionsDarkPreview() = QuickReviewOptionsPreview(true)

@Composable
private fun QuickReviewOptionsPreview(dark: Boolean) {
    TomatoTheme(darkTheme = dark, dynamicColor = false) {
        Surface {
            QuickReviewOptionsContent(
                preferences = QuickReviewPreferences(batchSize = 37), hasAccount = true, hasBatch = true,
                busy = false, onDismiss = {}, onSave = {}, onReset = {}
            )
        }
    }
}
