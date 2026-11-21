package org.nsh07.pomodoro.ui.quickreview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun QuickReviewSettingsDialog(
    preferences: QuickReviewPreferences,
    hasAccount: Boolean,
    onDismiss: () -> Unit,
    onSave: (QuickReviewPreferences) -> Unit
) {
    var draft by remember(preferences) { mutableStateOf(preferences) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("回顾设置") },
        text = {
            QuickReviewSettingsContent(draft, hasAccount, { draft = it }, Modifier.verticalScroll(rememberScrollState()))
        },
        confirmButton = { Button(onClick = { onSave(draft) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("取消") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuickReviewSettingsContent(
    draft: QuickReviewPreferences,
    hasAccount: Boolean,
    onChange: (QuickReviewPreferences) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("浏览布局", style = typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuickReviewLayout.entries.forEach { layout ->
                ReviewOption(layout.label, layout == draft.layout) { onChange(draft.copy(layout = layout)) }
            }
        }
        Text("新批次的作品来源", style = typography.titleSmall)
        if (hasAccount) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickReviewSource.entries.forEach { source ->
                    ReviewOption(source.label, source == draft.source) { onChange(draft.copy(source = source)) }
                }
            }
        } else {
            Text("未登录时仅使用本机浏览历史。", color = colorScheme.onSurfaceVariant)
        }
        Text("每批作品上限", style = typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(12, 24, 48, 100).forEach { size ->
                ReviewOption("$size 件", size == draft.batchSize) { onChange(draft.copy(batchSize = size)) }
            }
        }
        Text("布局立即生效；来源和数量只影响新批次，不会重排当前批次。", color = colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ReviewOption(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(label) }, modifier = Modifier.heightIn(min = 48.dp))
}

internal val QuickReviewLayout.label: String
    get() = when (this) {
        QuickReviewLayout.GRID -> "网格总览"
        QuickReviewLayout.FOCUSED -> "逐件回顾"
    }

private val QuickReviewSource.label: String
    get() = when (this) {
        QuickReviewSource.BOTH -> "收藏与历史"
        QuickReviewSource.BOOKMARKS -> "近期收藏"
        QuickReviewSource.HISTORY -> "浏览历史"
    }
