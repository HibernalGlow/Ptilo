package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.nsh07.pomodoro.ui.novelfeed.LocalNovelNavigation
import org.nsh07.pomodoro.ui.recall.PtiloRecallEntryAction
import org.nsh07.pomodoro.ui.recall.PtiloRecallSourceIds
import org.nsh07.pomodoro.ui.recall.ptiloRecallRequest
import org.nsh07.pomodoro.ui.workspace.PtiloWorkspaceContextBottomBar
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SearchPreset
import org.ptilo.core.domain.ShaftSearchFilterV3
import org.ptilo.core.domain.ShaftSearchOptionsResponse

/**
 * 本地热度榜核心内容区：预设选择条 + 采集与排行榜宿主 + 编辑预设弹窗，
 * 供「搜索/本地」Tab 复用，也可独立运行在 [SpecialPanelKind.LOCAL_RANKING] 气泡中。
 */
@Composable
internal fun PtiloLocalRankingContent(
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    selectedId: Long?,
    bottomPadding: Dp,
    presetCollection: PresetSearchBinding?,
    selectedPresetId: String?,
    onSelectPresetId: (String?) -> Unit,
    currentQuery: String,
    currentFilter: ShaftSearchFilterV3,
    searchOptions: ShaftSearchOptionsResponse?,
    isPremium: Boolean,
    canOverwriteWithCurrent: Boolean,
    onOverwritePresetWithCurrent: (SearchPreset) -> Unit,
    onUpdatePreset: (presetId: String, name: String, query: String, filter: ShaftSearchFilterV3, autoCheck: Boolean) -> Unit,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    onGoToSearch: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var editingPreset by remember { mutableStateOf<SearchPreset?>(null) }
    val selectedRankingPreset = remember(
        settings.searchPresets,
        selectedPresetId,
        presetCollection?.active?.id,
        presetCollection?.summaries
    ) {
        resolveRankingPreset(
            presets = settings.searchPresets,
            selectedId = selectedPresetId,
            activeId = presetCollection?.active?.id,
            summaries = presetCollection?.summaries.orEmpty()
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (selectedRankingPreset == null) {
            ExpressiveEmptyCard(
                title = "还没有搜索预设",
                subtitle = "在「搜索」中输入关键词并保存为预设，即可在此持续采集并查看本地热度榜。",
                actionLabel = if (onGoToSearch != null) "前往搜索" else null,
                onAction = { onGoToSearch?.invoke() }
            )
        } else {
            Column(Modifier.fillMaxSize()) {
                LocalRankingPresetStrip(
                    presets = settings.searchPresets,
                    selectedPreset = selectedRankingPreset,
                    summaries = presetCollection?.summaries.orEmpty(),
                    canOverwriteWithCurrent = canOverwriteWithCurrent,
                    onSelectPreset = { onSelectPresetId(it.id) },
                    onEditPreset = { editingPreset = it },
                    onOverwritePreset = onOverwritePresetWithCurrent,
                    windowTier = windowTier,
                    accountId = presetCollection?.accountId
                )
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    PresetRankingHost(
                        preset = selectedRankingPreset,
                        accountId = presetCollection?.accountId,
                        settings = settings,
                        windowTier = windowTier,
                        selectedId = selectedId,
                        bottomPadding = bottomPadding,
                        conditions = settings.search.collectionConditions,
                        onSelectIllust = onSelectIllust,
                        onQuickDownload = onQuickDownload,
                        onConfigure = { config, conditions ->
                            presetCollection?.configure?.invoke(selectedRankingPreset.id, config, conditions)
                        }
                    )
                }
            }
        }
    }

    editingPreset?.let { target ->
        EditSearchPresetDialog(
            preset = target,
            windowTier = windowTier,
            currentQuery = currentQuery,
            currentFilter = currentFilter,
            searchOptions = searchOptions,
            isPremium = isPremium,
            onDismiss = { editingPreset = null },
            onSave = onUpdatePreset
        )
    }
}

/**
 * 独立的本地热度榜特殊气泡宿主：
 * 状态与外部搜索气泡完全解耦，自带统一上下文悬浮胶囊底栏与气泡切换槽。
 */
@Composable
internal fun PtiloLocalRankingPanel(
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    selectedId: Long?,
    bottomPadding: Dp,
    presetCollection: PresetSearchBinding?,
    currentQuery: String,
    currentFilter: ShaftSearchFilterV3,
    searchOptions: ShaftSearchOptionsResponse?,
    isPremium: Boolean,
    canOverwriteWithCurrent: Boolean,
    onOverwritePresetWithCurrent: (SearchPreset) -> Unit,
    onUpdatePreset: (presetId: String, name: String, query: String, filter: ShaftSearchFilterV3, autoCheck: Boolean) -> Unit,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    onMinimizeBubble: (() -> Unit)? = null,
    onCloseBubble: (() -> Unit)? = null,
    onPopOutToBubble: (() -> Unit)? = null,
    bottomBarBubbleSlot: (@Composable () -> Unit)? = null,
    initialPresetId: String? = null,
    onPresetIdChange: ((String?) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val navigation = LocalNovelNavigation.current
    var localPresetId by rememberSaveable { mutableStateOf(initialPresetId) }
    LaunchedEffect(initialPresetId) {
        if (initialPresetId != null && localPresetId == null) {
            localPresetId = initialPresetId
        }
    }
    val effectivePresetId = if (onPresetIdChange != null) initialPresetId else localPresetId
    val selectedRankingPreset = remember(
        settings.searchPresets,
        effectivePresetId,
        presetCollection?.active?.id,
        presetCollection?.summaries
    ) {
        resolveRankingPreset(
            presets = settings.searchPresets,
            selectedId = effectivePresetId,
            activeId = presetCollection?.active?.id,
            summaries = presetCollection?.summaries.orEmpty()
        )
    }

    val horizontalPad = when (windowTier) {
        PtiloWindowTier.PHONE -> 12.dp
        PtiloWindowTier.TABLET -> 18.dp
        PtiloWindowTier.DESKTOP -> 24.dp
    }

    Box(modifier = modifier.fillMaxSize().padding(horizontal = horizontalPad)) {
        PtiloLocalRankingContent(
            settings = settings,
            windowTier = windowTier,
            selectedId = selectedId,
            bottomPadding = bottomPadding + 78.dp,
            presetCollection = presetCollection,
            selectedPresetId = effectivePresetId,
            onSelectPresetId = { nextId ->
                localPresetId = nextId
                onPresetIdChange?.invoke(nextId)
            },
            currentQuery = currentQuery,
            currentFilter = currentFilter,
            searchOptions = searchOptions,
            isPremium = isPremium,
            canOverwriteWithCurrent = canOverwriteWithCurrent,
            onOverwritePresetWithCurrent = onOverwritePresetWithCurrent,
            onUpdatePreset = onUpdatePreset,
            onSelectIllust = onSelectIllust,
            onQuickDownload = onQuickDownload
        )

        PtiloWorkspaceContextBottomBar(
            onMinimize = onMinimizeBubble,
            onPopOutToBubble = onPopOutToBubble,
            onClose = onCloseBubble,
            trailingBubbleSlot = bottomBarBubbleSlot,
            barTestTag = "local_ranking_context_bottom_bar",
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
                .zIndex(14f)
        ) {
            val preset = selectedRankingPreset
            if (preset != null && navigation?.accountId != null) {
                val request = ptiloRecallRequest(
                    PtiloRecallSourceIds.PRESET_RANKING,
                    navigation.accountId,
                    "presetId" to preset.id,
                    "presetName" to preset.name
                )
                PtiloRecallEntryAction(
                    request = request,
                    onOpen = navigation::openRecall,
                    contentDescription = "回顾「${preset.name}」本地热度榜",
                    tooltipText = "回顾「${preset.name}」本地热度榜",
                    size = 38.dp,
                    morphGroupKey = "local_ranking_bottom_actions",
                    morphIndex = 0
                )
            }
        }
    }
}
