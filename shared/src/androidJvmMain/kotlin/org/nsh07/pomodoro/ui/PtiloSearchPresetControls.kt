package org.nsh07.pomodoro.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.workspace.LocalWorkspaceActive
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.domain.*
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.bookmark
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.menu
import tomato.shared.generated.resources.refresh

/**
 * Material 3 Expressive 搜索预设切换栏：
 * - 使用自动换行的 `FlowRow` 替代纯横向滚动，支持一键展开/收起；
 * - 点击「全部」或「+N 全部」可唤起响应式 Expressive 预设切换面板（手机端底部抽屉 / 桌面端圆角弹窗）；
 * - 每个预设芯片仅保留一个溢出菜单入口，保持高信息密度下的视觉清爽。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun SearchPresetBar(
    presets: List<SearchPreset>,
    activePresetId: String?,
    summaries: Map<String, PresetRankTotals>,
    presetsWithUpdates: Int,
    checkingPresets: Boolean,
    isPremium: Boolean,
    canOverwriteWithCurrent: Boolean,
    onApplyPreset: (SearchPreset) -> Unit,
    onOverwritePreset: (SearchPreset) -> Unit,
    onEditPreset: (SearchPreset) -> Unit,
    onTogglePresetAutoCheck: (String) -> Unit,
    onDeletePreset: (String) -> Unit,
    onCheckPresetsNow: () -> Unit,
    windowTier: PtiloWindowTier = PtiloWindowTier.DESKTOP,
    hasActiveResults: Boolean = false,
    showHeader: Boolean = true,
) {
    val provider = LocalExpressiveShapeProvider.current
    val isCompact = windowTier == PtiloWindowTier.PHONE
    val compactLimit = if (isCompact) 4 else 6
    var userExpanded by remember(hasActiveResults) { mutableStateOf<Boolean?>(null) }
    val expanded = userExpanded ?: (!hasActiveResults && presets.size <= compactLimit + 2)
    var showPicker by remember { mutableStateOf(false) }

    val visiblePresets = remember(presets, activePresetId, summaries, expanded, compactLimit) {
        if (expanded || presets.size <= compactLimit) {
            presets
        } else {
            val prioritized = presets.sortedByDescending { preset ->
                val unread = summaries[preset.id]?.unread ?: preset.unreadNewCount.toLong()
                when {
                    preset.id == activePresetId -> 2
                    unread > 0 -> 1
                    else -> 0
                }
            }
            prioritized.take(compactLimit)
        }
    }
    val hiddenCount = (presets.size - visiblePresets.size).coerceAtLeast(0)
    val headerBadgeShape = if (provider.isRoleEnabled(ExpressiveShapeRole.FEATURE_BADGE)) {
        rememberRoleMorphShape(
            role = ExpressiveShapeRole.FEATURE_BADGE,
            groupKey = "search_preset_header",
            index = 0
        )
    } else {
        RoundedCornerShape(9.dp)
    }

    val innerContent: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (showHeader) Modifier.padding(horizontal = 12.dp, vertical = 9.dp) else Modifier),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = if (showHeader) Arrangement.SpaceBetween else Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showHeader) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(26.dp)
                                .clip(headerBadgeShape)
                                .background(colorScheme.primaryContainer)
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.bookmark),
                                contentDescription = null,
                                tint = colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text("搜索预设", style = typography.labelLarge, color = colorScheme.onSurface)
                        Surface(shape = CircleShape, color = colorScheme.surfaceContainerHighest) {
                            Text(
                                text = "${presets.size}",
                                style = typography.labelSmall,
                                color = colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        if (presetsWithUpdates > 0) {
                            Surface(shape = CircleShape, color = colorScheme.tertiaryContainer) {
                                Text(
                                    text = "$presetsWithUpdates 项更新",
                                    style = typography.labelSmall,
                                    color = colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (presets.size > compactLimit) {
                        FilledTonalButton(
                            onClick = { userExpanded = !expanded },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Text(if (expanded) "收起" else "展开", style = typography.labelSmall)
                        }
                    }
                    FilledTonalButton(
                        onClick = { showPicker = true },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text("全部", style = typography.labelSmall)
                    }
                    PtiloExpressiveIconAction(
                        icon = Res.drawable.refresh,
                        contentDescription = if (checkingPresets) "正在检查预设更新" else "检查预设更新",
                        tooltipText = if (checkingPresets) "检查中…" else "检查更新",
                        onClick = onCheckPresetsNow,
                        enabled = !checkingPresets,
                        size = 32.dp,
                        iconSize = 15.dp,
                        containerColor = colorScheme.surfaceContainerHigh,
                        contentColor = colorScheme.onSurfaceVariant,
                        morphGroupKey = "search_preset_bar_actions",
                        morphIndex = 0
                    )
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                visiblePresets.forEach { preset ->
                    ExpressiveSearchPresetChip(
                        preset = preset,
                        isActive = preset.id == activePresetId,
                        collection = summaries[preset.id],
                        isPremium = isPremium,
                        canOverwriteWithCurrent = canOverwriteWithCurrent,
                        onApply = { onApplyPreset(preset) },
                        onOverwrite = { onOverwritePreset(preset) },
                        onEdit = { onEditPreset(preset) },
                        onToggleAutoCheck = { onTogglePresetAutoCheck(preset.id) },
                        onDelete = { onDeletePreset(preset.id) }
                    )
                }

                if (hiddenCount > 0) {
                    Surface(
                        shape = CircleShape,
                        color = colorScheme.secondaryContainer,
                        modifier = Modifier
                            .height(34.dp)
                            .clip(CircleShape)
                            .clickable { showPicker = true }
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "+$hiddenCount 全部",
                                style = typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }
        }
    }
    if (showHeader) {
        Surface(
            shape = shapes.large,
            color = colorScheme.surfaceContainerLow,
            tonalElevation = 1.dp,
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(animationSpec = motionScheme.defaultSpatialSpec())
        ) {
            innerContent()
        }
    } else {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(animationSpec = motionScheme.defaultSpatialSpec())
        ) {
            innerContent()
        }
    }

    if (showPicker) {
        SearchPresetPickerSheet(
            title = "选择搜索预设",
            presets = presets,
            selectedPresetId = activePresetId,
            summaries = summaries,
            windowTier = windowTier,
            isPremium = isPremium,
            canOverwriteWithCurrent = canOverwriteWithCurrent,
            onDismiss = { showPicker = false },
            onSelectPreset = onApplyPreset,
            onOverwritePreset = onOverwritePreset,
            onEditPreset = onEditPreset,
            onTogglePresetAutoCheck = onTogglePresetAutoCheck,
            onDeletePreset = onDeletePreset
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ExpressiveSearchPresetChip(
    preset: SearchPreset,
    isActive: Boolean,
    collection: PresetRankTotals?,
    isPremium: Boolean,
    canOverwriteWithCurrent: Boolean,
    onApply: () -> Unit,
    onOverwrite: () -> Unit,
    onEdit: () -> Unit,
    onToggleAutoCheck: () -> Unit,
    onDelete: () -> Unit,
) {
    val motion = motionScheme
    val haptic = LocalHapticFeedback.current
    val unread = collection?.unread ?: preset.unreadNewCount.toLong()
    val hasUpdate = unread > 0
    val sort = preset.filterV3?.sort ?: ShaftSortType.fromLegacy(preset.sort)
    val isPopularPreview = ShaftSortType.usesPopularPreview(sort, isPremium)
    var menuExpanded by remember { mutableStateOf(false) }

    val bg by animateColorAsState(
        targetValue = when {
            isActive -> colorScheme.primaryContainer
            hasUpdate -> colorScheme.tertiaryContainer.copy(alpha = 0.72f)
            else -> colorScheme.surfaceContainerHigh
        },
        animationSpec = motion.fastEffectsSpec(),
        label = "search_preset_chip_bg"
    )
    val fg by animateColorAsState(
        targetValue = when {
            isActive -> colorScheme.onPrimaryContainer
            hasUpdate -> colorScheme.onTertiaryContainer
            else -> colorScheme.onSurface
        },
        animationSpec = motion.fastEffectsSpec(),
        label = "search_preset_chip_fg"
    )
    val radius by animateDpAsState(
        targetValue = if (isActive) 18.dp else 12.dp,
        animationSpec = motion.defaultSpatialSpec(),
        label = "search_preset_chip_radius"
    )
    val chipShape = RoundedCornerShape(radius)

    Box {
        Surface(
            shape = chipShape,
            color = bg,
            border = if (isActive) BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.55f)) else null,
            modifier = Modifier
                .height(34.dp)
                .clip(chipShape)
                .clickable {
                    haptic.performSegmentTick()
                    onApply()
                }
        ) {
            Row(
                modifier = Modifier.padding(start = 10.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (isActive) {
                    Icon(
                        painter = painterResource(Res.drawable.check),
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    text = preset.name,
                    style = typography.labelMedium,
                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 168.dp)
                )
                if (collection != null) {
                    Text(
                        text = "${collection.count}篇",
                        style = typography.labelSmall,
                        color = fg.copy(alpha = 0.78f),
                        maxLines = 1
                    )
                }
                if (hasUpdate) {
                    Surface(shape = CircleShape, color = colorScheme.primary) {
                        Text(
                            text = if (collection == null && isPopularPreview) "+$unread 榜" else "+$unread",
                            style = typography.labelSmall,
                            color = colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .clickable { menuExpanded = true }
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.menu),
                        contentDescription = "预设操作",
                        tint = fg.copy(alpha = 0.72f),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            shape = shapes.large,
            containerColor = colorScheme.surfaceContainerHigh
        ) {
            if (canOverwriteWithCurrent) {
                DropdownMenuItem(
                    text = { Text("用当前搜索条件更新") },
                    onClick = { menuExpanded = false; onOverwrite() }
                )
            }
            DropdownMenuItem(
                text = { Text("编辑预设") },
                onClick = { menuExpanded = false; onEdit() }
            )
            DropdownMenuItem(
                text = { Text(if (preset.autoCheckEnabled) "暂停自动监测" else "开启自动监测") },
                onClick = { menuExpanded = false; onToggleAutoCheck() }
            )
            DropdownMenuItem(
                text = { Text("删除预设", color = colorScheme.error) },
                onClick = { menuExpanded = false; onDelete() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun SaveOrUpdatePresetDialog(
    query: String,
    effectiveFilter: ShaftSearchFilterV3,
    existingPresets: List<SearchPreset>,
    activePresetId: String?,
    onDismiss: () -> Unit,
    onSaveNew: (name: String, autoCheck: Boolean) -> Unit,
    onUpdateExisting: (presetId: String, name: String, autoCheck: Boolean) -> Unit,
) {
    val suggestedName = remember(query, effectiveFilter) {
        buildList {
            add(query.trim())
            effectiveFilter.bookmarkRange?.let { add("${it.displayLabel()} 收藏") }
            if (filterDimensionActive(effectiveFilter, FilterDimension.DURATION)) {
                add(filterDimensionSummary(effectiveFilter, FilterDimension.DURATION))
            }
        }.joinToString(" · ").take(42)
    }
    // 仅当当前关键词与筛选条件已经完整落在某个预设组合里时才默认“更新已有”；
    // 用户改了标签/关键词组合后应默认新建，避免误覆盖无关预设。
    val matchedPreset = remember(query, effectiveFilter, existingPresets) {
        val trimmedQuery = query.trim()
        existingPresets.firstOrNull { preset ->
            preset.query.trim() == trimmedQuery && filterFromSearchPreset(preset) == effectiveFilter
        }
    }
    var updateExisting by remember(matchedPreset?.id, existingPresets.isNotEmpty()) {
        mutableStateOf(matchedPreset != null)
    }
    var selectedTargetId by remember(existingPresets, activePresetId, matchedPreset?.id) {
        mutableStateOf(
            matchedPreset?.id
                ?: activePresetId?.takeIf { id -> existingPresets.any { it.id == id } }
                ?: existingPresets.firstOrNull()?.id
        )
    }
    val selectedTarget = existingPresets.firstOrNull { it.id == selectedTargetId }
    var presetName by remember(suggestedName, updateExisting, selectedTarget?.id) {
        mutableStateOf(if (updateExisting && selectedTarget != null) selectedTarget.name else suggestedName)
    }
    var autoCheck by remember(updateExisting, selectedTarget?.id) {
        mutableStateOf(if (updateExisting && selectedTarget != null) selectedTarget.autoCheckEnabled else true)
    }

    if (!LocalWorkspaceActive.current) return

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = shapes.extraLargeIncreased,
        title = {
            Text(
                if (updateExisting) "更新搜索预设" else "保存搜索预设",
                style = typography.titleLargeEmphasized
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (existingPresets.isNotEmpty()) {
                    PtiloConnectedTabGroup(
                        items = listOf(false, true),
                        selectedItem = updateExisting,
                        label = { if (it) "更新已有" else "新建预设" },
                        onSelect = { updateExisting = it },
                        fillWidth = true
                    )
                }
                if (updateExisting && existingPresets.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("选择要覆盖更新的预设", style = typography.labelMedium, color = colorScheme.onSurfaceVariant)
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 150.dp)
                                .verticalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            existingPresets.forEach { item ->
                                FilterChip(
                                    selected = item.id == selectedTargetId,
                                    onClick = { selectedTargetId = item.id },
                                    label = { Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    shape = CircleShape
                                )
                            }
                        }
                        Surface(
                            shape = shapes.medium,
                            color = colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "将写入当前关键词「${query.trim()}」与当前筛选条件",
                                style = typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = presetName,
                    onValueChange = { presetName = it },
                    label = { Text("预设名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("自动检查结果数量更新", style = typography.bodyMedium)
                        Text("进入搜索页时自动静默检查是否有新作品入库", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = autoCheck, onCheckedChange = { autoCheck = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val finalName = presetName.trim().ifBlank { query.trim() }
                    onDismiss()
                    if (updateExisting && selectedTarget != null) {
                        onUpdateExisting(selectedTarget.id, finalName, autoCheck)
                    } else {
                        onSaveNew(finalName, autoCheck)
                    }
                },
                enabled = query.isNotBlank() && (!updateExisting || selectedTarget != null),
                shape = CircleShape
            ) { Text(if (updateExisting) "更新预设" else "保存预设") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun EditSearchPresetDialog(
    preset: SearchPreset,
    windowTier: PtiloWindowTier,
    currentQuery: String,
    currentFilter: ShaftSearchFilterV3,
    searchOptions: ShaftSearchOptionsResponse?,
    isPremium: Boolean,
    onDismiss: () -> Unit,
    onSave: (presetId: String, name: String, query: String, filter: ShaftSearchFilterV3, autoCheck: Boolean) -> Unit,
) {
    var draftName by remember(preset.id) { mutableStateOf(preset.name) }
    var draftQuery by remember(preset.id) { mutableStateOf(preset.query) }
    var draftFilter by remember(preset.id) { mutableStateOf(filterFromSearchPreset(preset)) }
    var draftAutoCheck by remember(preset.id) { mutableStateOf(preset.autoCheckEnabled) }
    var showFilterSheet by remember { mutableStateOf(false) }

    val activeFilterCount = remember(draftFilter) {
        FilterDimension.entries.count { filterDimensionActive(draftFilter, it) }
    }
    val filterSummary = remember(draftFilter, searchOptions, isPremium) {
        FilterDimension.entries
            .filter { filterDimensionActive(draftFilter, it) }
            .joinToString(" · ") { filterDimensionSummary(draftFilter, it, searchOptions, isPremium) }
            .ifBlank { "默认筛选（未额外限定）" }
    }

    if (!LocalWorkspaceActive.current) return

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = shapes.extraLargeIncreased,
        title = { Text("编辑搜索预设", style = typography.titleLargeEmphasized) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (currentQuery.isNotBlank()) {
                    FilledTonalButton(
                        onClick = {
                            draftQuery = currentQuery.trim()
                            draftFilter = currentFilter.withKeywordBucketFrom(currentQuery)
                        },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text("填入当前搜索条件", style = typography.labelMedium)
                    }
                }
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { draftName = it },
                    label = { Text("预设名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = draftQuery,
                    onValueChange = { draftQuery = it },
                    label = { Text("搜索关键词") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Surface(
                    shape = shapes.large,
                    color = colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = if (activeFilterCount > 0) "筛选条件（$activeFilterCount 项生效）" else "筛选条件",
                                style = typography.labelMedium,
                                color = colorScheme.onSurface
                            )
                            Text(
                                text = filterSummary,
                                style = typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        FilledTonalButton(
                            onClick = { showFilterSheet = true },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(painterResource(Res.drawable.menu), contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("编辑筛选", style = typography.labelMedium)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("自动检查结果数量更新", style = typography.bodyMedium)
                        Text("进入搜索页时自动静默检查是否有新作品入库", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = draftAutoCheck, onCheckedChange = { draftAutoCheck = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedQuery = draftQuery.trim()
                    val finalName = draftName.trim().ifBlank { trimmedQuery }
                    onDismiss()
                    onSave(preset.id, finalName, trimmedQuery, draftFilter, draftAutoCheck)
                },
                enabled = draftQuery.isNotBlank(),
                shape = CircleShape
            ) { Text("保存修改") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )

    if (showFilterSheet) {
        SearchFilterSheet(
            windowTier = windowTier,
            query = draftQuery,
            filter = draftFilter,
            searchOptions = searchOptions,
            isPremium = isPremium,
            onDismiss = { showFilterSheet = false },
            onFilterChange = { draftFilter = it },
            onSearch = {},
            confirmLabel = "完成筛选",
            onConfirm = { showFilterSheet = false }
        )
    }
}

@Preview(name = "搜索预设栏 · 亮色", widthDp = 720, heightDp = 200)
@Composable
private fun SearchPresetBarLightPreview() {
    val samplePresets = listOf(
        SearchPreset(id = "p1", name = "白面鸮 · 1000+", query = "フィリオプシス", minBookmarks = 1000, unreadNewCount = 3),
        SearchPreset(id = "p2", name = "明日方舟 风景", query = "アークナイツ 風景", autoCheckEnabled = false)
    )
    val summaries = mapOf(
        "p1" to PresetRankTotals(128, 128, 350.0, 48_000, 1_795_219_200_000L, 3)
    )
    TomatoTheme(darkTheme = false, dynamicColor = false) {
        Surface {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SearchPresetBar(
                    presets = samplePresets,
                    activePresetId = "p1",
                    summaries = summaries,
                    presetsWithUpdates = 1,
                    checkingPresets = false,
                    isPremium = false,
                    canOverwriteWithCurrent = true,
                    onApplyPreset = {},
                    onOverwritePreset = {},
                    onEditPreset = {},
                    onTogglePresetAutoCheck = {},
                    onDeletePreset = {},
                    onCheckPresetsNow = {}
                )
                LocalRankingPresetStrip(
                    presets = samplePresets,
                    selectedPreset = samplePresets.first(),
                    summaries = summaries,
                    canOverwriteWithCurrent = true,
                    onSelectPreset = {},
                    onEditPreset = {},
                    onOverwritePreset = {},
                    accountId = 10001L,
                    onOpenRecall = {}
                )
            }
        }
    }
}
