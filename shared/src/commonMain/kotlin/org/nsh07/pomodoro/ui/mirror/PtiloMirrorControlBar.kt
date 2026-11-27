package org.nsh07.pomodoro.ui.mirror

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.PtiloConnectedTabGroup
import org.ptilo.core.domain.mirror.BookmarkFilter
import org.ptilo.core.domain.mirror.BookmarkMirrorState
import org.ptilo.core.domain.mirror.BookmarkSort
import org.ptilo.core.domain.mirror.MirrorPhase
import org.ptilo.core.domain.mirror.MirrorRestrict
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.refresh
import tomato.shared.generated.resources.search
import tomato.shared.generated.resources.settings

/**
 * 本地镜像紧凑控制条（Material 3 Expressive）：
 * - 第一行合并：公开/悄悄分段 + 单行同步计数/状态 + 重建/在线列表/立即同步
 * - 第二行合并：纯本地实时搜索框 + 排序切换 + 多维筛选入口，彻底消除移动端多行堆叠与大面积留白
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
        shape = RoundedCornerShape(16.dp),
        color = colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val availableWidth = maxWidth
                val compact = availableWidth < 460.dp
                val veryNarrow = availableWidth < 360.dp
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MirrorRestrictSegment(
                        profile = profile,
                        restrict = restrict,
                        shortLabels = veryNarrow,
                        onSelectRestrict = onSelectRestrict
                    )
                    MirrorStatusStrip(
                        profile = profile,
                        shelfState = shelfState,
                        isActiveSyncing = isActiveSyncing,
                        totalInShelf = totalInShelf,
                        matchedCount = matchedCount,
                        hasFilter = filter.hasAnyCondition,
                        compact = compact,
                        allowRebuild = !compact || availableWidth >= 420.dp,
                        onRebuildShelf = onRebuildShelf,
                        modifier = Modifier.weight(1f)
                    )
                    MirrorSyncActions(
                        compact = compact,
                        isSyncing = isActiveSyncing,
                        onSyncNow = onSyncNow,
                        onSwitchToOnline = onSwitchToOnline
                    )
                }
            }

            if (isBackfilling) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(2.dp),
                    color = colorScheme.primary,
                    trackColor = colorScheme.surfaceContainerHighest
                )
            }

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val compact = maxWidth < 460.dp
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MirrorSearchInput(
                        hint = if (compact) "搜索镜像 / 标签 / ID..." else profile.searchHint,
                        value = filter.keyword,
                        onValueChange = onKeywordChange,
                        modifier = Modifier.weight(1f)
                    )
                    MirrorQuickFilterRow(
                        profile = profile,
                        filter = filter,
                        compact = compact,
                        onQuickToggleReverse = onQuickToggleReverse,
                        onOpenFilterSheet = onOpenFilterSheet,
                        onClearFilter = onClearFilter
                    )
                }
            }
        }
    }
}

@Composable
private fun MirrorRestrictSegment(
    profile: PtiloMirrorProfile,
    restrict: MirrorRestrict,
    shortLabels: Boolean,
    onSelectRestrict: (MirrorRestrict) -> Unit,
    modifier: Modifier = Modifier
) {
    val items = listOf(MirrorRestrict.PUBLIC, MirrorRestrict.PRIVATE)
    PtiloConnectedTabGroup(
        items = items,
        selectedItem = restrict,
        label = { value ->
            when (value) {
                MirrorRestrict.PUBLIC -> if (shortLabels) "公开" else profile.publicShelfLabel
                MirrorRestrict.PRIVATE -> if (shortLabels) "悄悄" else profile.privateShelfLabel
            }
        },
        onSelect = onSelectRestrict,
        compact = true,
        modifier = modifier
    )
}

@Composable
private fun MirrorStatusStrip(
    profile: PtiloMirrorProfile,
    shelfState: BookmarkMirrorState?,
    isActiveSyncing: Boolean,
    totalInShelf: Int,
    matchedCount: Int,
    hasFilter: Boolean,
    compact: Boolean,
    allowRebuild: Boolean,
    onRebuildShelf: () -> Unit,
    modifier: Modifier = Modifier
) {
    val statusText = if (compact) {
        when {
            shelfState == null -> "准备中…"
            shelfState.phase == MirrorPhase.BACKFILLING && isActiveSyncing -> "$totalInShelf · 补齐"
            shelfState.phase == MirrorPhase.BACKFILLING -> "$totalInShelf · 待续"
            shelfState.phase == MirrorPhase.RESWEEPING -> "$totalInShelf · 校准"
            isActiveSyncing -> "$totalInShelf · 同步"
            hasFilter -> "$matchedCount / $totalInShelf"
            else -> "$totalInShelf ${profile.unitLabel}"
        }
    } else {
        when {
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
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = statusText,
            style = if (compact) typography.labelSmall else typography.labelMedium,
            color = colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (!compact && shelfState?.lastError != null && !isActiveSyncing) {
            Text(
                text = "· 暂停",
                style = typography.labelSmall,
                color = colorScheme.error,
                maxLines = 1
            )
        }
        if (allowRebuild && shelfState?.isFirstSyncDone == true && !isActiveSyncing) {
            TextButton(
                onClick = onRebuildShelf,
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                modifier = Modifier.height(24.dp)
            ) {
                Text("重建", style = typography.labelSmall)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MirrorSyncActions(
    compact: Boolean,
    isSyncing: Boolean,
    onSyncNow: () -> Unit,
    onSwitchToOnline: (() -> Unit)?
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onSwitchToOnline != null) {
            TextButton(
                onClick = onSwitchToOnline,
                contentPadding = PaddingValues(horizontal = if (compact) 6.dp else 10.dp, vertical = 2.dp),
                modifier = Modifier.height(30.dp)
            ) {
                Text(
                    text = if (compact) "在线" else "在线列表",
                    style = typography.labelMedium,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
        FilledTonalIconButton(
            onClick = onSyncNow,
            enabled = !isSyncing,
            shapes = IconButtonDefaults.shapes(),
            modifier = Modifier.size(30.dp)
        ) {
            Icon(
                painter = painterResource(Res.drawable.refresh),
                contentDescription = "立即同步本地镜像",
                modifier = Modifier.size(16.dp)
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
        modifier = modifier.height(36.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                painter = painterResource(Res.drawable.search),
                contentDescription = null,
                tint = colorScheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp)
            )
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (value.isEmpty()) {
                    Text(
                        text = hint,
                        style = typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = typography.bodySmall.copy(color = colorScheme.onSurface),
                    cursorBrush = SolidColor(colorScheme.primary),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (value.isNotEmpty()) {
                IconButton(onClick = { onValueChange("") }, modifier = Modifier.size(22.dp)) {
                    Icon(
                        painter = painterResource(Res.drawable.clear),
                        contentDescription = "清空搜索",
                        modifier = Modifier.size(13.dp)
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
    compact: Boolean,
    onQuickToggleReverse: () -> Unit,
    onOpenFilterSheet: () -> Unit,
    onClearFilter: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeCount = filter.activeConditionCount
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        FilterChip(
            selected = filter.sort == BookmarkSort.BOOKMARK_OLDEST,
            onClick = onQuickToggleReverse,
            label = {
                Text(
                    text = profile.sortLabel(filter.sort),
                    style = typography.labelMedium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            },
            shape = CircleShape,
            modifier = Modifier.height(32.dp)
        )
        FilledTonalButton(
            onClick = onOpenFilterSheet,
            shape = CircleShape,
            contentPadding = PaddingValues(horizontal = if (compact) 10.dp else 12.dp, vertical = 2.dp),
            modifier = Modifier.height(32.dp)
        ) {
            Icon(
                painter = painterResource(Res.drawable.settings),
                contentDescription = null,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = if (activeCount > 0) "筛选 · $activeCount" else "筛选",
                style = typography.labelMedium,
                maxLines = 1,
                softWrap = false
            )
        }
        if (filter.hasAnyCondition) {
            if (compact) {
                IconButton(onClick = onClearFilter, modifier = Modifier.size(28.dp)) {
                    Icon(
                        painter = painterResource(Res.drawable.clear),
                        contentDescription = "清空筛选",
                        modifier = Modifier.size(15.dp)
                    )
                }
            } else {
                TextButton(
                    onClick = onClearFilter,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Text("清空", style = typography.labelMedium, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}
