package org.nsh07.pomodoro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.nsh07.pomodoro.ui.workspace.PtiloSpecialPanelBubbleActions
import org.ptilo.core.domain.PresetRankTotals
import org.ptilo.core.domain.SearchPreset
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.restore
import tomato.shared.generated.resources.search

/**
 * 进入「本地热度榜」时的预设先选落脚页：
 * - 不再默认加载首个预设或提前触发阅读进度恢复，而是等待用户明确选择一个预设；
 * - 若记录有上次浏览预设（[lastPresetId]），在顶部提供一键直达的「上次浏览」卡片，减少重复操作。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloLocalRankingPresetSelector(
    presets: List<SearchPreset>,
    lastPresetId: String?,
    activeSearchPresetId: String?,
    summaries: Map<String, PresetRankTotals>,
    windowTier: PtiloWindowTier,
    isPremium: Boolean,
    canOverwriteWithCurrent: Boolean,
    bottomPadding: Dp,
    onSelectPreset: (SearchPreset) -> Unit,
    onEditPreset: (SearchPreset) -> Unit,
    onOverwritePreset: (SearchPreset) -> Unit,
    onPopOutToBubble: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var filterText by remember { mutableStateOf("") }
    val lastPreset = remember(presets, lastPresetId) {
        lastPresetId?.let { id -> presets.firstOrNull { it.id == id } }
    }
    val filteredPresets = remember(presets, filterText) {
        val needle = filterText.trim().lowercase()
        if (needle.isEmpty()) presets
        else presets.filter {
            it.name.lowercase().contains(needle) || it.query.lowercase().contains(needle)
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("local_ranking_preset_selector"),
        contentPadding = PaddingValues(start = 16.dp, top = 4.dp, end = 16.dp, bottom = bottomPadding + 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "selector_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "选择本地热度预设",
                        style = typography.titleLargeEmphasized,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "先选定预设再加载榜单与恢复阅读进度",
                        style = typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(shape = CircleShape, color = colorScheme.surfaceContainerHighest) {
                        Text(
                            text = "${presets.size} 个",
                            style = typography.labelMedium,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                    if (onPopOutToBubble != null) {
                        PtiloSpecialPanelBubbleActions(onPopOutToBubble = onPopOutToBubble)
                    }
                }
            }
        }

        if (lastPreset != null) {
            item(key = "last_preset_card") {
                LastRankingPresetCard(
                    preset = lastPreset,
                    summary = summaries[lastPreset.id],
                    isPremium = isPremium,
                    onClick = {
                        haptic.performSegmentTick()
                        onSelectPreset(lastPreset)
                    }
                )
            }
        }

        if (presets.size >= 6) {
            item(key = "preset_filter_box") {
                OutlinedTextField(
                    value = filterText,
                    onValueChange = { filterText = it },
                    placeholder = { Text("筛选预设名称或关键词…") },
                    singleLine = true,
                    shape = CircleShape,
                    leadingIcon = {
                        Icon(
                            painter = painterResource(Res.drawable.search),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = if (filterText.isNotEmpty()) {
                        {
                            IconButton(onClick = { filterText = "" }) {
                                Icon(
                                    painter = painterResource(Res.drawable.clear),
                                    contentDescription = "清除筛选",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    } else null,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        item(key = "all_presets_section_label") {
            Text(
                text = if (lastPreset != null) "全部预设" else "点击任意预设进入本地榜",
                style = typography.titleSmall,
                color = colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }

        if (filteredPresets.isEmpty()) {
            item(key = "empty_filter_match") {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "没有匹配的搜索预设",
                        style = typography.bodyMedium,
                        color = colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            itemsIndexed(filteredPresets, key = { _, preset -> preset.id }) { index, preset ->
                val badgeLabel = when {
                    preset.id == lastPreset?.id -> "上次"
                    preset.id == activeSearchPresetId -> "当前搜索"
                    else -> null
                }
                PresetPickerListItem(
                    preset = preset,
                    index = index,
                    totalCount = filteredPresets.size,
                    selected = false,
                    collection = summaries[preset.id],
                    isPremium = isPremium,
                    canOverwriteWithCurrent = canOverwriteWithCurrent,
                    badgeLabel = badgeLabel,
                    onSelect = {
                        haptic.performSegmentTick()
                        onSelectPreset(preset)
                    },
                    onOverwrite = if (canOverwriteWithCurrent) ({ onOverwritePreset(preset) }) else null,
                    onEdit = { onEditPreset(preset) },
                    onToggleAutoCheck = null,
                    onDelete = null,
                    modifier = Modifier.testTag("local_ranking_preset_item_${preset.id}")
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LastRankingPresetCard(
    preset: SearchPreset,
    summary: PresetRankTotals?,
    isPremium: Boolean,
    onClick: () -> Unit
) {
    val provider = LocalExpressiveShapeProvider.current
    val badgeShape = if (provider.isRoleEnabled(ExpressiveShapeRole.FEATURE_BADGE)) {
        rememberRoleMorphShape(
            role = ExpressiveShapeRole.FEATURE_BADGE,
            groupKey = "local_ranking_last_preset_badge",
            index = 0
        )
    } else {
        RoundedCornerShape(12.dp)
    }
    val unread = summary?.unread ?: preset.unreadNewCount.toLong()

    Surface(
        shape = shapes.extraLarge,
        color = colorScheme.primaryContainer.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shapes.extraLarge)
            .clickable(onClick = onClick)
            .testTag("local_ranking_continue_last_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(badgeShape)
                    .background(colorScheme.primary)
            ) {
                Icon(
                    painter = painterResource(Res.drawable.restore),
                    contentDescription = null,
                    tint = colorScheme.onPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "上次浏览",
                        style = typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.primary,
                        maxLines = 1
                    )
                    if (unread > 0) {
                        Surface(shape = CircleShape, color = colorScheme.primary) {
                            Text(
                                text = "+$unread",
                                style = typography.labelSmall,
                                color = colorScheme.onPrimary,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Text(
                    text = preset.name,
                    style = typography.titleMediumEmphasized,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatSearchPresetSubtitle(preset, summary, isPremium),
                    style = typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(shape = CircleShape, color = colorScheme.primary) {
                Text(
                    text = "继续",
                    style = typography.labelLarge,
                    color = colorScheme.onPrimary,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                )
            }
        }
    }
}

@Preview(name = "本地榜先选预设 · 手机基准 360dp · 亮色", widthDp = 360, heightDp = 680)
@Preview(name = "本地榜先选预设 · 手机基准 400dp · 暗色", widthDp = 400, heightDp = 760)
@Composable
private fun LocalRankingPresetSelectorPhonePreview() {
    val samplePresets = listOf(
        SearchPreset(id = "p1", name = "明日方舟 超长标签预设名称防挤压测试 10000users入り", query = "アークナイツ 10000users入り", minBookmarks = 10000, unreadNewCount = 2),
        SearchPreset(id = "p2", name = "白面鸮 · 精选", query = "フィリオプシス", minBookmarks = 1000, unreadNewCount = 5),
        SearchPreset(id = "p3", name = "雪景与建筑光影", query = "雪景色 建築")
    )
    val summaries = mapOf(
        "p1" to PresetRankTotals(1496, 1496, 420.0, 25000, 1_795_219_200_000L, 2),
        "p2" to PresetRankTotals(384, 384, 310.0, 14000, 1_795_219_200_000L, 5)
    )
    TomatoTheme(darkTheme = false, dynamicColor = false) {
        Surface(color = colorScheme.surface, modifier = Modifier.fillMaxSize()) {
            Box(Modifier.padding(12.dp)) {
                PtiloLocalRankingPresetSelector(
                    presets = samplePresets,
                    lastPresetId = "p2",
                    activeSearchPresetId = "p1",
                    summaries = summaries,
                    windowTier = PtiloWindowTier.PHONE,
                    isPremium = false,
                    canOverwriteWithCurrent = true,
                    bottomPadding = 24.dp,
                    onSelectPreset = {},
                    onEditPreset = {},
                    onOverwritePreset = {},
                    onPopOutToBubble = {}
                )
            }
        }
    }
}

@Preview(name = "本地榜先选预设 · 无上次记录 360dp · 暗色", widthDp = 360, heightDp = 640)
@Preview(name = "本地榜先选预设 · 平板桌面 840dp · 亮色", widthDp = 840, heightDp = 600)
@Composable
private fun LocalRankingPresetSelectorColdPreview() {
    val samplePresets = (1..7).map { idx ->
        SearchPreset(
            id = "p$idx",
            name = "预设 $idx · 示例标签合集",
            query = "tag_$idx",
            minBookmarks = if (idx % 2 == 0) 1000 else 0,
            unreadNewCount = if (idx == 3) 4 else 0
        )
    }
    TomatoTheme(darkTheme = true, dynamicColor = false) {
        Surface(color = colorScheme.surface, modifier = Modifier.fillMaxSize()) {
            Box(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                PtiloLocalRankingPresetSelector(
                    presets = samplePresets,
                    lastPresetId = null,
                    activeSearchPresetId = "p3",
                    summaries = emptyMap(),
                    windowTier = PtiloWindowTier.DESKTOP,
                    isPremium = false,
                    canOverwriteWithCurrent = false,
                    bottomPadding = 16.dp,
                    onSelectPreset = {},
                    onEditPreset = {},
                    onOverwritePreset = {}
                )
            }
        }
    }
}
