package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.novelfeed.LocalNovelNavigation
import org.nsh07.pomodoro.ui.recall.PtiloRecallEntryAction
import org.nsh07.pomodoro.ui.recall.PtiloRecallSourceIds
import org.nsh07.pomodoro.ui.recall.ptiloRecallRequest
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.domain.PresetRankTotals
import org.ptilo.core.domain.SearchPreset
import org.ptilo.core.domain.ShaftSortType
import org.ptilo.core.domain.recall.RecallSessionRequest
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.bookmark
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.edit
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.menu
import tomato.shared.generated.resources.open_in_browser
import tomato.shared.generated.resources.query_stats
import tomato.shared.generated.resources.refresh

internal fun formatSearchPresetSubtitle(
    preset: SearchPreset,
    collection: PresetRankTotals?,
    isPremium: Boolean
): String {
    val sort = preset.filterV3?.sort ?: ShaftSortType.fromLegacy(preset.sort)
    val isPopularPreview = ShaftSortType.usesPopularPreview(sort, isPremium)
    return buildList {
        if (collection == null) {
            if (isPopularPreview) add("热度预览")
            else add("上次 ${preset.lastKnownCount} 项")
        } else {
            add("已采集 ${collection.count} 篇 · ${rankDate(collection.lastObservedAt)} 更新")
        }
        if (preset.minBookmarks > 0) add("≥${preset.minBookmarks}收藏")
        if (!preset.startDate.isNullOrBlank()) add("${preset.startDate}~${preset.endDate ?: "今"}")
        add(if (preset.autoCheckEnabled) "自动监测" else "已暂停")
    }.joinToString(" · ")
}

/**
 * Material 3 Expressive 预设切换与管理面板：
 * - 手机端以 `ModalBottomSheet` 呈现，平板/桌面端以大圆角 `AlertDialog` 呈现；
 * - 使用 `SegmentedListItem` + `ExpressiveShapeRole.FEATURE_BADGE` 图标徽标纵向展示全部预设，
 *   告别横向滑动难以查找的问题，预设数量较多时自动提供即时筛选框。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SearchPresetPickerSheet(
    title: String,
    presets: List<SearchPreset>,
    selectedPresetId: String?,
    summaries: Map<String, PresetRankTotals>,
    windowTier: PtiloWindowTier,
    isPremium: Boolean = false,
    canOverwriteWithCurrent: Boolean = false,
    onDismiss: () -> Unit,
    onSelectPreset: (SearchPreset) -> Unit,
    onOverwritePreset: ((SearchPreset) -> Unit)? = null,
    onEditPreset: ((SearchPreset) -> Unit)? = null,
    onTogglePresetAutoCheck: ((String) -> Unit)? = null,
    onDeletePreset: ((String) -> Unit)? = null,
) {
    var filterText by remember { mutableStateOf("") }
    val filteredPresets = remember(presets, filterText) {
        val needle = filterText.trim().lowercase()
        if (needle.isEmpty()) presets
        else presets.filter {
            it.name.lowercase().contains(needle) || it.query.lowercase().contains(needle)
        }
    }

    val sheetBody: @Composable () -> Unit = {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (presets.size >= 6) {
                OutlinedTextField(
                    value = filterText,
                    onValueChange = { filterText = it },
                    placeholder = { Text("筛选预设名称或关键词…") },
                    singleLine = true,
                    shape = CircleShape,
                    leadingIcon = {
                        Icon(
                            painterResource(Res.drawable.query_stats),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = if (filterText.isNotEmpty()) {
                        {
                            IconButton(onClick = { filterText = "" }) {
                                Icon(
                                    painterResource(Res.drawable.clear),
                                    contentDescription = "清除筛选",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    } else null,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (filteredPresets.isEmpty()) {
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
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = if (windowTier == PtiloWindowTier.PHONE) 420.dp else 440.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    itemsIndexed(filteredPresets, key = { _, p -> p.id }) { index, preset ->
                        PresetPickerListItem(
                            preset = preset,
                            index = index,
                            totalCount = filteredPresets.size,
                            selected = preset.id == selectedPresetId,
                            collection = summaries[preset.id],
                            isPremium = isPremium,
                            canOverwriteWithCurrent = canOverwriteWithCurrent,
                            onSelect = {
                                onSelectPreset(preset)
                                onDismiss()
                            },
                            onOverwrite = onOverwritePreset?.let { fn -> { fn(preset) } },
                            onEdit = onEditPreset?.let { fn ->
                                {
                                    onDismiss()
                                    fn(preset)
                                }
                            },
                            onToggleAutoCheck = onTogglePresetAutoCheck?.let { fn -> { fn(preset.id) } },
                            onDelete = onDeletePreset?.let { fn -> { fn(preset.id) } }
                        )
                    }
                }
            }
        }
    }

    if (windowTier == PtiloWindowTier.PHONE) {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = shapes.extraLargeIncreased,
            containerColor = colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(title, style = typography.titleLargeEmphasized, color = colorScheme.onSurface)
                        Surface(shape = CircleShape, color = colorScheme.secondaryContainer) {
                            Text(
                                text = "${presets.size}",
                                style = typography.labelSmall,
                                color = colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    TextButton(onClick = onDismiss) { Text("关闭") }
                }
                sheetBody()
            }
        }
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            shape = shapes.extraLargeIncreased,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(title, style = typography.titleLargeEmphasized)
                    Surface(shape = CircleShape, color = colorScheme.secondaryContainer) {
                        Text(
                            text = "${presets.size}",
                            style = typography.labelSmall,
                            color = colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            },
            text = {
                Box(modifier = Modifier.widthIn(min = 360.dp, max = 520.dp)) {
                    sheetBody()
                }
            },
            confirmButton = {
                TextButton(onClick = onDismiss) { Text("关闭") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PresetPickerListItem(
    preset: SearchPreset,
    index: Int,
    totalCount: Int,
    selected: Boolean,
    collection: PresetRankTotals?,
    isPremium: Boolean,
    canOverwriteWithCurrent: Boolean,
    onSelect: () -> Unit,
    onOverwrite: (() -> Unit)?,
    onEdit: (() -> Unit)?,
    onToggleAutoCheck: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    badgeLabel: String? = null,
    modifier: Modifier = Modifier,
) {
    val provider = LocalExpressiveShapeProvider.current
    val badgeShape = if (provider.isRoleEnabled(ExpressiveShapeRole.FEATURE_BADGE)) {
        rememberRoleMorphShape(
            role = ExpressiveShapeRole.FEATURE_BADGE,
            groupKey = "preset_picker_badge",
            index = index
        )
    } else {
        RoundedCornerShape(10.dp)
    }
    val unread = collection?.unread ?: preset.unreadNewCount.toLong()
    val hasActions = (canOverwriteWithCurrent && onOverwrite != null) ||
        onEdit != null || onToggleAutoCheck != null || onDelete != null
    var menuExpanded by remember { mutableStateOf(false) }

    SegmentedListItem(
        onClick = onSelect,
        modifier = modifier,
        leadingContent = {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(badgeShape)
                    .background(
                        when {
                            selected -> colorScheme.primary
                            unread > 0 -> colorScheme.tertiaryContainer
                            else -> colorScheme.secondaryContainer
                        }
                    )
            ) {
                Icon(
                    painter = painterResource(if (selected) Res.drawable.check else Res.drawable.bookmark),
                    contentDescription = null,
                    tint = when {
                        selected -> colorScheme.onPrimary
                        unread > 0 -> colorScheme.onTertiaryContainer
                        else -> colorScheme.onSecondaryContainer
                    },
                    modifier = Modifier.size(17.dp)
                )
            }
        },
        content = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = preset.name,
                    style = typography.titleSmall,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) colorScheme.primary else colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!badgeLabel.isNullOrBlank()) {
                    Surface(shape = CircleShape, color = colorScheme.secondaryContainer) {
                        Text(
                            text = badgeLabel,
                            style = typography.labelSmall,
                            color = colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
                if (unread > 0) {
                    Surface(shape = CircleShape, color = colorScheme.primary) {
                        Text(
                            text = "+$unread",
                            style = typography.labelSmall,
                            color = colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
            }
        },
        supportingContent = {
            Text(
                text = formatSearchPresetSubtitle(preset, collection, isPremium),
                style = typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        trailingContent = if (hasActions) {
            {
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.menu),
                            contentDescription = "预设操作",
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        shape = shapes.large,
                        containerColor = colorScheme.surfaceContainerHigh
                    ) {
                        if (canOverwriteWithCurrent && onOverwrite != null) {
                            DropdownMenuItem(
                                text = { Text("用当前搜索条件更新") },
                                onClick = {
                                    menuExpanded = false
                                    onOverwrite()
                                }
                            )
                        }
                        if (onEdit != null) {
                            DropdownMenuItem(
                                text = { Text("编辑预设") },
                                onClick = {
                                    menuExpanded = false
                                    onEdit()
                                }
                            )
                        }
                        if (onToggleAutoCheck != null) {
                            DropdownMenuItem(
                                text = { Text(if (preset.autoCheckEnabled) "暂停自动监测" else "开启自动监测") },
                                onClick = {
                                    menuExpanded = false
                                    onToggleAutoCheck()
                                }
                            )
                        }
                        if (onDelete != null) {
                            DropdownMenuItem(
                                text = { Text("删除预设", color = colorScheme.error) },
                                onClick = {
                                    menuExpanded = false
                                    onDelete()
                                }
                            )
                        }
                    }
                }
            }
        } else null,
        colors = listItemColors,
        shapes = segmentedListItemShapes(index, totalCount)
    )
}

/**
 * Material 3 Expressive 本地热度榜预设切换器：
 * - 顶部始终提供高识别度的「当前预设主切换胶囊」（带 Expressive 形状徽标、计数、未读徽章与下拉箭头），
 *   点击即可唤起纵向分段列表面板（手机端底部抽屉 / 桌面端圆角弹窗）快速切换任意预设；
 * - 当存在多个预设时，支持一键展开/收起多行 `FlowRow` 快捷切换托盘（宽屏少项默认展开），彻底告别横向滑动；
 * - 右侧独立操作按钮复用 `PtiloExpressiveIconAction` 接入随机形状系统。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun LocalRankingPresetStrip(
    presets: List<SearchPreset>,
    selectedPreset: SearchPreset,
    summaries: Map<String, PresetRankTotals>,
    canOverwriteWithCurrent: Boolean,
    onSelectPreset: (SearchPreset) -> Unit,
    onEditPreset: (SearchPreset) -> Unit,
    onOverwritePreset: (SearchPreset) -> Unit,
    windowTier: PtiloWindowTier = PtiloWindowTier.DESKTOP,
    accountId: Long? = null,
    onOpenRecall: ((RecallSessionRequest) -> Unit)? = null,
    onPopOutToBubble: (() -> Unit)? = null,
) {
    val motion = motionScheme
    val haptic = LocalHapticFeedback.current
    val provider = LocalExpressiveShapeProvider.current
    val isPhone = windowTier == PtiloWindowTier.PHONE
    val navigation = LocalNovelNavigation.current
    val effectiveAccountId = accountId ?: navigation?.accountId
    val effectiveOnOpenRecall = onOpenRecall ?: navigation?.let { nav -> { req: RecallSessionRequest -> nav.openRecall(req) } }
    var showPicker by remember { mutableStateOf(false) }
    var inlineExpanded by remember(isPhone, presets.size) {
        mutableStateOf(!isPhone && presets.size in 2..6)
    }

    val selectedIndex = presets.indexOfFirst { it.id == selectedPreset.id }.coerceAtLeast(0)
    val selectedSummary = summaries[selectedPreset.id]
    val selectedUnread = selectedSummary?.unread ?: 0L
    val activeBadgeShape = if (provider.isRoleEnabled(ExpressiveShapeRole.FEATURE_BADGE)) {
        rememberRoleMorphShape(
            role = ExpressiveShapeRole.FEATURE_BADGE,
            groupKey = "ranking_preset_active_badge",
            index = selectedIndex
        )
    } else {
        RoundedCornerShape(10.dp)
    }
    val chevronRotation by animateFloatAsState(
        targetValue = if (showPicker) 180f else 0f,
        animationSpec = motion.fastSpatialSpec(),
        label = "ranking_preset_chevron"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = shapes.extraLarge,
                color = colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(shapes.extraLarge)
                    .clickable {
                        haptic.performSegmentTick()
                        showPicker = true
                    }
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(start = 7.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(activeBadgeShape)
                            .background(colorScheme.primaryContainer)
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.bookmark),
                            contentDescription = null,
                            tint = colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Text(
                        text = selectedPreset.name,
                        style = typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (selectedSummary != null) {
                        Text(
                            text = "${selectedSummary.count}篇",
                            style = typography.labelSmall,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    if (selectedUnread > 0) {
                        Surface(shape = CircleShape, color = colorScheme.primary) {
                            Text(
                                text = "+$selectedUnread",
                                style = typography.labelSmall,
                                color = colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                    if (presets.size > 1) {
                        Surface(shape = CircleShape, color = colorScheme.surfaceContainerHighest) {
                            Text(
                                text = "${selectedIndex + 1}/${presets.size}",
                                style = typography.labelSmall,
                                color = colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Icon(
                        painter = painterResource(Res.drawable.arrow_down),
                        contentDescription = "切换本地热度预设",
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(16.dp)
                            .graphicsLayer { rotationZ = chevronRotation }
                    )
                }
            }

            PtiloExpressiveActionGroup {
                var actionIdx = 0
                if (effectiveOnOpenRecall != null && effectiveAccountId != null) {
                    val recallRequest = ptiloRecallRequest(
                        PtiloRecallSourceIds.PRESET_RANKING,
                        effectiveAccountId,
                        "presetId" to selectedPreset.id,
                        "presetName" to selectedPreset.name
                    )
                    PtiloRecallEntryAction(
                        request = recallRequest,
                        onOpen = effectiveOnOpenRecall,
                        contentDescription = "回顾「${selectedPreset.name}」本地热度榜",
                        tooltipText = "回顾「${selectedPreset.name}」本地热度榜",
                        size = 38.dp,
                        containerColor = colorScheme.primaryContainer,
                        contentColor = colorScheme.onPrimaryContainer,
                        morphGroupKey = "ranking_preset_actions",
                        morphIndex = actionIdx++
                    )
                }
                if (onPopOutToBubble != null) {
                    PtiloExpressiveIconAction(
                        icon = Res.drawable.open_in_browser,
                        contentDescription = "在气泡中打开",
                        tooltipText = "在气泡中打开",
                        onClick = onPopOutToBubble,
                        size = 38.dp,
                        iconSize = 18.dp,
                        containerColor = colorScheme.surfaceContainerHigh,
                        contentColor = colorScheme.onSurfaceVariant,
                        morphGroupKey = "ranking_preset_actions",
                        morphIndex = actionIdx++,
                        modifier = Modifier.testTag("special_panel_pop_out_bubble")
                    )
                }
                if (presets.size > 1) {
                    PtiloExpressiveIconAction(
                        icon = Res.drawable.grid_view,
                        contentDescription = if (inlineExpanded) "收起快捷切换面板" else "展开全部预设",
                        tooltipText = if (inlineExpanded) "收起预设面板" else "展开快捷切换",
                        onClick = { inlineExpanded = !inlineExpanded },
                        selected = inlineExpanded,
                        size = 38.dp,
                        iconSize = 18.dp,
                        containerColor = colorScheme.surfaceContainerHigh,
                        contentColor = colorScheme.onSurfaceVariant,
                        morphGroupKey = "ranking_preset_actions",
                        morphIndex = actionIdx++
                    )
                }
                if (canOverwriteWithCurrent) {
                    PtiloExpressiveIconAction(
                        icon = Res.drawable.refresh,
                        contentDescription = "用当前搜索条件更新预设",
                        tooltipText = "用当前搜索条件更新",
                        onClick = { onOverwritePreset(selectedPreset) },
                        size = 38.dp,
                        iconSize = 18.dp,
                        containerColor = colorScheme.secondaryContainer,
                        contentColor = colorScheme.onSecondaryContainer,
                        morphGroupKey = "ranking_preset_actions",
                        morphIndex = actionIdx++
                    )
                }
                PtiloExpressiveIconAction(
                    icon = Res.drawable.edit,
                    contentDescription = "编辑当前预设",
                    tooltipText = "编辑预设",
                    onClick = { onEditPreset(selectedPreset) },
                    size = 38.dp,
                    iconSize = 18.dp,
                    containerColor = colorScheme.surfaceContainerHigh,
                    contentColor = colorScheme.onSurfaceVariant,
                    morphGroupKey = "ranking_preset_actions",
                    morphIndex = actionIdx++
                )
            }
        }

        AnimatedVisibility(
            visible = inlineExpanded && presets.size > 1,
            enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.fastEffectsSpec()),
            exit = shrinkVertically(motion.defaultSpatialSpec()) + fadeOut(motion.fastEffectsSpec())
        ) {
            Surface(
                shape = shapes.large,
                color = colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presets.forEach { preset ->
                        val selected = preset.id == selectedPreset.id
                        val summary = summaries[preset.id]
                        val unread = summary?.unread ?: 0L
                        val bg by animateColorAsState(
                            targetValue = if (selected) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
                            animationSpec = motion.fastEffectsSpec(),
                            label = "ranking_preset_bg"
                        )
                        val fg by animateColorAsState(
                            targetValue = if (selected) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                            animationSpec = motion.fastEffectsSpec(),
                            label = "ranking_preset_fg"
                        )
                        val radius by animateDpAsState(
                            targetValue = if (selected) 18.dp else 11.dp,
                            animationSpec = motion.defaultSpatialSpec(),
                            label = "ranking_preset_radius"
                        )
                        val shape = RoundedCornerShape(radius)
                        Surface(
                            shape = shape,
                            color = bg,
                            border = if (selected) BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.5f)) else null,
                            modifier = Modifier
                                .height(32.dp)
                                .clip(shape)
                                .clickable {
                                    haptic.performSegmentTick()
                                    onSelectPreset(preset)
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                if (selected) {
                                    Icon(
                                        painterResource(Res.drawable.check),
                                        contentDescription = null,
                                        tint = fg,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                                Text(
                                    text = preset.name,
                                    style = typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = fg,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (summary != null) {
                                    Text(
                                        text = "${summary.count}篇",
                                        style = typography.labelSmall,
                                        color = fg.copy(alpha = 0.8f),
                                        maxLines = 1
                                    )
                                }
                                if (unread > 0) {
                                    Surface(shape = CircleShape, color = colorScheme.primary) {
                                        Text(
                                            text = "+$unread",
                                            style = typography.labelSmall,
                                            color = colorScheme.onPrimary,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPicker) {
        SearchPresetPickerSheet(
            title = "切换本地热度预设",
            presets = presets,
            selectedPresetId = selectedPreset.id,
            summaries = summaries,
            windowTier = windowTier,
            canOverwriteWithCurrent = canOverwriteWithCurrent,
            onDismiss = { showPicker = false },
            onSelectPreset = onSelectPreset,
            onOverwritePreset = onOverwritePreset,
            onEditPreset = onEditPreset
        )
    }
}

@Preview(name = "本地热榜预设条 · 手机基准 360dp", widthDp = 360)
@Preview(name = "本地热榜预设条 · 手机高分 400dp", widthDp = 400)
@Composable
private fun LocalRankingPresetStripPreview() {
    val samplePreset = SearchPreset(
        id = "p1",
        name = "スー(エ...",
        query = "スー(アークナイツ)",
        minBookmarks = 1000,
        unreadNewCount = 5
    )
    val presets = listOf(
        samplePreset,
        SearchPreset(id = "p2", name = "白面鸮 · 1000+", query = "フィリオプシス")
    )
    val summaries = mapOf(
        "p1" to PresetRankTotals(
            count = 1496,
            measured = 1496,
            medianBookmarks = 420.0,
            totalViews = 25000,
            lastObservedAt = 1_795_219_200_000L,
            unread = 5
        )
    )
    TomatoTheme(darkTheme = true, dynamicColor = false) {
        Surface(color = colorScheme.surface) {
            Box(Modifier.padding(12.dp)) {
                LocalRankingPresetStrip(
                    presets = presets,
                    selectedPreset = samplePreset,
                    summaries = summaries,
                    canOverwriteWithCurrent = true,
                    onSelectPreset = {},
                    onEditPreset = {},
                    onOverwritePreset = {},
                    windowTier = PtiloWindowTier.PHONE,
                    accountId = 10001L,
                    onOpenRecall = {},
                    onPopOutToBubble = {}
                )
            }
        }
    }
}
