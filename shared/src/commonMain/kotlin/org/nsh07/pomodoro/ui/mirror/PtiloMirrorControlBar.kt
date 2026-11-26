package org.nsh07.pomodoro.ui.mirror

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.domain.mirror.BookmarkFilter
import org.ptilo.core.domain.mirror.BookmarkMirrorState
import org.ptilo.core.domain.mirror.BookmarkSort
import org.ptilo.core.domain.mirror.MirrorPhase
import org.ptilo.core.domain.mirror.MirrorRestrict
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.query_stats
import tomato.shared.generated.resources.refresh
import tomato.shared.generated.resources.settings

/**
 * 本地镜像顶部控制条（Material 3 Expressive）：
 * - 公开/悄悄书架切换
 * - 同步状态与一键立即同步 / 重建镜像
 * - 纯本地实时搜索框 + 一键正倒序切换 + 多维筛选面板入口
 * - 适配 360dp 窄屏：长文本配 weight + Ellipsis，按钮永不被挤出可视区
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloMirrorControlBar(
    profile: PtiloMirrorProfile,
    restrict: MirrorRestrict,
    filter: BookmarkFilter,
    shelfState: BookmarkMirrorState?,
    isActiveSyncing: Boolean,
    totalInShelf: Int,
    matchedCount: Int,
    onSelectRestrict: (MirrorRestrict) -> Unit,
    onKeywordChange: (String) -> Unit,
    onQuickToggleReverse: () -> Unit,
    onOpenFilterSheet: () -> Unit,
    onClearFilter: () -> Unit,
    onSyncNow: () -> Unit,
    onRebuildShelf: () -> Unit,
    onSwitchToOnline: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isBackfilling = shelfState?.phase == MirrorPhase.BACKFILLING ||
        shelfState?.phase == MirrorPhase.RESWEEPING ||
        isActiveSyncing

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 第一行：公开/悄悄分段 + 同步状态 + 同步/切回在线操作
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val compact = maxWidth < 460.dp
                if (compact) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MirrorRestrictSegment(
                                profile = profile,
                                restrict = restrict,
                                onSelectRestrict = onSelectRestrict,
                                modifier = Modifier.weight(1f)
                            )
                            MirrorSyncActions(
                                isSyncing = isActiveSyncing,
                                onSyncNow = onSyncNow,
                                onSwitchToOnline = onSwitchToOnline
                            )
                        }
                        MirrorStatusStrip(
                            profile = profile,
                            shelfState = shelfState,
                            isActiveSyncing = isActiveSyncing,
                            totalInShelf = totalInShelf,
                            matchedCount = matchedCount,
                            hasFilter = filter.hasAnyCondition,
                            onRebuildShelf = onRebuildShelf
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MirrorRestrictSegment(
                            profile = profile,
                            restrict = restrict,
                            onSelectRestrict = onSelectRestrict,
                            modifier = Modifier.width(210.dp)
                        )
                        MirrorStatusStrip(
                            profile = profile,
                            shelfState = shelfState,
                            isActiveSyncing = isActiveSyncing,
                            totalInShelf = totalInShelf,
                            matchedCount = matchedCount,
                            hasFilter = filter.hasAnyCondition,
                            onRebuildShelf = onRebuildShelf,
                            modifier = Modifier.weight(1f)
                        )
                        MirrorSyncActions(
                            isSyncing = isActiveSyncing,
                            onSyncNow = onSyncNow,
                            onSwitchToOnline = onSwitchToOnline
                        )
                    }
                }
            }

            if (isBackfilling) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    color = colorScheme.primary,
                    trackColor = colorScheme.surfaceContainerHighest
                )
            }

            // 第二行：本地实时搜索 + 一键倒序/排序 + 筛选按钮
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val compact = maxWidth < 480.dp
                if (compact) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        MirrorSearchInput(
                            hint = profile.searchHint,
                            value = filter.keyword,
                            onValueChange = onKeywordChange,
                            modifier = Modifier.fillMaxWidth()
                        )
                        MirrorQuickFilterRow(
                            profile = profile,
                            filter = filter,
                            onQuickToggleReverse = onQuickToggleReverse,
                            onOpenFilterSheet = onOpenFilterSheet,
                            onClearFilter = onClearFilter,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MirrorSearchInput(
                            hint = profile.searchHint,
                            value = filter.keyword,
                            onValueChange = onKeywordChange,
                            modifier = Modifier.weight(1f)
                        )
                        MirrorQuickFilterRow(
                            profile = profile,
                            filter = filter,
                            onQuickToggleReverse = onQuickToggleReverse,
                            onOpenFilterSheet = onOpenFilterSheet,
                            onClearFilter = onClearFilter
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MirrorRestrictSegment(
    profile: PtiloMirrorProfile,
    restrict: MirrorRestrict,
    onSelectRestrict: (MirrorRestrict) -> Unit,
    modifier: Modifier = Modifier
) {
    val items = listOf(
        MirrorRestrict.PUBLIC to profile.publicShelfLabel,
        MirrorRestrict.PRIVATE to profile.privateShelfLabel
    )
    SingleChoiceSegmentedButtonRow(modifier = modifier) {
        items.forEachIndexed { idx, (value, label) ->
            SegmentedButton(
                selected = restrict == value,
                onClick = { onSelectRestrict(value) },
                shape = SegmentedButtonDefaults.itemShape(index = idx, count = items.size),
                label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            )
        }
    }
}

@Composable
private fun MirrorStatusStrip(
    profile: PtiloMirrorProfile,
    shelfState: BookmarkMirrorState?,
    isActiveSyncing: Boolean,
    totalInShelf: Int,
    matchedCount: Int,
    hasFilter: Boolean,
    onRebuildShelf: () -> Unit,
    modifier: Modifier = Modifier
) {
    val statusText = when {
        shelfState == null -> "准备初始化本地镜像…"
        shelfState.phase == MirrorPhase.BACKFILLING && isActiveSyncing ->
            "正在后台补齐 · 已同步 $totalInShelf ${profile.unitLabel}"
        shelfState.phase == MirrorPhase.BACKFILLING ->
            "等待继续补齐 · 已同步 $totalInShelf ${profile.unitLabel}"
        shelfState.phase == MirrorPhase.RESWEEPING ->
            "正在全量校准 · 已同步 $totalInShelf ${profile.unitLabel}"
        isActiveSyncing ->
            "正在增量更新 · 共 $totalInShelf ${profile.unitLabel}"
        hasFilter ->
            "命中 $matchedCount / $totalInShelf ${profile.unitLabel}"
        else ->
            "本地镜像 · 共 $totalInShelf ${profile.unitLabel}"
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = statusText,
            style = typography.labelMedium,
            color = colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (shelfState?.lastError != null && !isActiveSyncing) {
            Text(
                text = "· 同步暂停",
                style = typography.labelSmall,
                color = colorScheme.error,
                maxLines = 1
            )
        }
        if (shelfState?.isFirstSyncDone == true && !isActiveSyncing) {
            TextButton(
                onClick = onRebuildShelf,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                modifier = Modifier.height(26.dp)
            ) {
                Text("重建", style = typography.labelSmall)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MirrorSyncActions(
    isSyncing: Boolean,
    onSyncNow: () -> Unit,
    onSwitchToOnline: (() -> Unit)?
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onSwitchToOnline != null) {
            TextButton(
                onClick = onSwitchToOnline,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.height(34.dp)
            ) {
                Text("在线列表", style = typography.labelMedium, maxLines = 1)
            }
        }
        FilledTonalIconButton(
            onClick = onSyncNow,
            enabled = !isSyncing,
            shapes = IconButtonDefaults.shapes(),
            modifier = Modifier.size(34.dp)
        ) {
            Icon(
                painter = painterResource(Res.drawable.refresh),
                contentDescription = "立即同步本地镜像",
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun MirrorSearchInput(
    hint: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CircleShape,
        color = colorScheme.surfaceContainerHighest,
        modifier = modifier.height(44.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                painter = painterResource(Res.drawable.query_stats),
                contentDescription = null,
                tint = colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            TextField(
                value = value,
                onValueChange = onValueChange,
                placeholder = {
                    Text(
                        text = hint,
                        style = typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                singleLine = true,
                textStyle = typography.bodyMedium,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                ),
                modifier = Modifier.weight(1f)
            )
            if (value.isNotEmpty()) {
                IconButton(onClick = { onValueChange("") }, modifier = Modifier.size(24.dp)) {
                    Icon(
                        painter = painterResource(Res.drawable.clear),
                        contentDescription = "清空搜索",
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MirrorQuickFilterRow(
    profile: PtiloMirrorProfile,
    filter: BookmarkFilter,
    onQuickToggleReverse: () -> Unit,
    onOpenFilterSheet: () -> Unit,
    onClearFilter: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeCount = filter.activeConditionCount
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FilterChip(
            selected = filter.sort == BookmarkSort.BOOKMARK_OLDEST,
            onClick = onQuickToggleReverse,
            label = {
                Text(
                    text = profile.sortLabel(filter.sort),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            shape = CircleShape
        )
        FilledTonalButton(
            onClick = onOpenFilterSheet,
            shape = CircleShape,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier = Modifier.height(34.dp)
        ) {
            Icon(
                painter = painterResource(Res.drawable.settings),
                contentDescription = null,
                modifier = Modifier.size(15.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = if (activeCount > 0) "筛选 · $activeCount" else "筛选",
                style = typography.labelMedium,
                maxLines = 1
            )
        }
        if (filter.hasAnyCondition) {
            TextButton(
                onClick = onClearFilter,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.height(34.dp)
            ) {
                Text("清空", style = typography.labelMedium, maxLines = 1)
            }
        }
    }
}
