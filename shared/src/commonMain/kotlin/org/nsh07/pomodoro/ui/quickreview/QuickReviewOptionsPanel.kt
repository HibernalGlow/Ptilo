package org.nsh07.pomodoro.ui.quickreview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.domain.FeedLayoutMode
import org.ptilo.core.domain.ImageReaderMode
import org.ptilo.core.domain.ReaderBindingPreset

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
    imageReaderMode: ImageReaderMode = ImageReaderMode.PAGED,
    onImageReaderModeChange: (ImageReaderMode) -> Unit = {},
    bindingPreset: ReaderBindingPreset = ReaderBindingPreset.DEFAULT,
    onBindingPresetChange: (ReaderBindingPreset) -> Unit = {},
    readingDirection: Int = 1,
    onReadingDirectionChange: (Int) -> Unit = {},
    onOpenBindingEditor: () -> Unit = {},
    autoAdvance: Boolean = false,
    onAutoAdvanceChange: (Boolean) -> Unit = {}
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        QuickReviewOptionsContent(
            preferences, hasAccount, hasBatch, busy, onDismiss, onSave, onReset,
            feedLayout, onFeedLayoutChange, imageReaderMode, onImageReaderModeChange,
            bindingPreset, onBindingPresetChange, readingDirection, onReadingDirectionChange,
            onOpenBindingEditor, autoAdvance, onAutoAdvanceChange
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
    imageReaderMode: ImageReaderMode = ImageReaderMode.PAGED,
    onImageReaderModeChange: (ImageReaderMode) -> Unit = {},
    bindingPreset: ReaderBindingPreset = ReaderBindingPreset.DEFAULT,
    onBindingPresetChange: (ReaderBindingPreset) -> Unit = {},
    readingDirection: Int = 1,
    onReadingDirectionChange: (Int) -> Unit = {},
    onOpenBindingEditor: () -> Unit = {},
    autoAdvance: Boolean = false,
    onAutoAdvanceChange: (Boolean) -> Unit = {}
) {
    Column(
        Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("回顾设置", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("关闭") }
        }
        QuickReviewSettingsContent(
            preferences, hasAccount, onSave, busy = busy, saveLabel = "保存并应用",
            feedLayout = feedLayout, onFeedLayoutChange = onFeedLayoutChange,
            imageReaderMode = imageReaderMode, onImageReaderModeChange = onImageReaderModeChange,
            bindingPreset = bindingPreset, onBindingPresetChange = onBindingPresetChange,
            readingDirection = readingDirection, onReadingDirectionChange = onReadingDirectionChange,
            onOpenBindingEditor = onOpenBindingEditor,
            autoAdvance = autoAdvance, onAutoAdvanceChange = onAutoAdvanceChange
        )
        QuickReviewResetSection(hasBatch, hasAccount, busy, onReset)
    }
}

@Composable
internal fun QuickReviewResetSection(
    hasBatch: Boolean,
    hasAccount: Boolean,
    busy: Boolean,
    onReset: (QuickReviewResetScope) -> Unit
) {
    var pending by rememberSaveable { mutableStateOf<QuickReviewResetScope?>(null) }
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("修复已读记录", style = MaterialTheme.typography.titleMedium)
            Text(
                "清除误标的已读及逐页阅读进度，同时移除旧回顾批次。不会取消收藏、删除作品或推荐历史，也不影响其他账号；已跳过记录保留。",
                style = MaterialTheme.typography.bodyMedium
            )
            if (hasBatch) {
                OutlinedButton(onClick = { pending = QuickReviewResetScope.CURRENT_BATCH }, enabled = !busy) {
                    Text("重置本批已读")
                }
            }
            TextButton(onClick = { pending = QuickReviewResetScope.ACCOUNT }, enabled = !busy) {
                Text(if (hasAccount) "重置当前账号全部已读" else "重置本机游客已读")
            }
        }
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
