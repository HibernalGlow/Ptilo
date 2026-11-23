package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

internal enum class PtiloTagBatchAction(val label: String, val result: String) {
    FAVORITE("收藏标签", "已收藏"),
    UNFAVORITE("取消收藏", "已取消收藏"),
    MUTE("屏蔽标签", "已屏蔽"),
    UNMUTE("解除屏蔽", "已解除屏蔽"),
    COPY("复制标签名", "已复制")
}

internal data class PtiloTagBatchActions(
    val favoriteKeys: Set<String>,
    val mutedKeys: Set<String>,
    val apply: (PtiloTagBatchAction, List<String>) -> Unit
) {
    /** A mixed selection can be set to either state; only tags that need the change are updated. */
    fun targets(action: PtiloTagBatchAction, selected: List<String>): List<String> = selected.filter {
        val key = normalizeTagKey(it)
        when (action) {
            PtiloTagBatchAction.FAVORITE -> key !in favoriteKeys
            PtiloTagBatchAction.UNFAVORITE -> key in favoriteKeys
            PtiloTagBatchAction.MUTE -> key !in mutedKeys
            PtiloTagBatchAction.UNMUTE -> key in mutedKeys
            PtiloTagBatchAction.COPY -> true
        }
    }
}

@Composable
internal fun rememberTagBatchActions(): PtiloTagBatchActions {
    val favorites by PtiloFavoriteTagStore.tags.collectAsState()
    val muted by PtiloMuteStore.mutedTags.collectAsState()
    val mutedByKey = remember(muted) { muted.groupBy { normalizeTagKey(it.tag) } }
    val clipboard = LocalClipboardManager.current
    val favoriteSource = LocalTagFavoriteSource.current
    return PtiloTagBatchActions(favorites.keys, mutedByKey.keys) { action, tags ->
        when (action) {
            PtiloTagBatchAction.FAVORITE -> PtiloFavoriteTagStore.setFavorite(tags, true, favoriteSource)
            PtiloTagBatchAction.UNFAVORITE -> PtiloFavoriteTagStore.setFavorite(tags, false)
            PtiloTagBatchAction.MUTE -> tags.forEach(PtiloMuteStore::muteTag)
            PtiloTagBatchAction.UNMUTE -> tags.forEach { tag ->
                mutedByKey[normalizeTagKey(tag)].orEmpty().forEach { PtiloMuteStore.unmuteTag(it.tag) }
            }
            PtiloTagBatchAction.COPY -> clipboard.setText(AnnotatedString(tags.joinToString("\n")))
        }
    }
}

@Composable
internal fun PtiloTagSelectionActions(
    selected: List<String>,
    onClear: () -> Unit,
    onSearch: () -> Unit,
    actions: PtiloTagBatchActions = rememberTagBatchActions()
) {
    var menuOpen by remember { mutableStateOf(false) }
    var feedback by remember(selected) { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val count = if (selected.isEmpty()) "点选要操作的标签" else "已选 ${selected.size} 个标签"
            Text(
                text = feedback?.let { "$count · $it" } ?: count,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }
            )
            if (selected.isNotEmpty()) {
                TextButton(onClick = onClear, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("清空", maxLines = 1)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onSearch,
                enabled = selected.isNotEmpty(),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
            ) {
                Text("搜索所选", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.weight(1f)) {
                FilledTonalButton(
                    onClick = { menuOpen = true },
                    enabled = selected.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text("批量操作", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                DropdownMenu(expanded = menuOpen && selected.isNotEmpty(), onDismissRequest = { menuOpen = false }) {
                    PtiloTagBatchAction.entries.forEach { action ->
                        val targets = actions.targets(action, selected)
                        if (targets.isNotEmpty()) {
                            DropdownMenuItem(
                                text = { Text("${action.label}（${targets.size}）") },
                                onClick = {
                                    menuOpen = false
                                    feedback = "${action.result} ${targets.size} 个"
                                    actions.apply(action, targets)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
