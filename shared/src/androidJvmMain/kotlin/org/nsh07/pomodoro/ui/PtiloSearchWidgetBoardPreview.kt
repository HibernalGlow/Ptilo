package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.nsh07.pomodoro.ui.widgets.PtiloWidgetGrid
import org.nsh07.pomodoro.ui.widgets.defaultWidgetColumnsForTier
import org.ptilo.core.contracts.TrendingTagDto
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SearchPreset
import org.ptilo.core.domain.ShaftSearchFilterV3

@Preview(name = "Search widgets · desktop dark", widthDp = 1120, heightDp = 960)
@Composable
private fun SearchWidgetsDesktopDarkPreview() =
    SearchWidgetsPreviewHost(dark = true, tier = PtiloWindowTier.DESKTOP)

@Preview(name = "Search widgets · phone light (400x890 baseline)", widthDp = 400, heightDp = 890)
@Composable
private fun SearchWidgetsPhoneLightPreview() =
    SearchWidgetsPreviewHost(dark = false, tier = PtiloWindowTier.PHONE)

// 360dp 窄屏验收：根据 AGENTS.md 规范检查胶囊、按钮、边距不被遮挡挤出（阅读态与编辑态）
@Preview(name = "Search widgets · narrow phone reading (360dp)", widthDp = 360, heightDp = 780)
@Composable
private fun SearchWidgetsNarrowPhoneReadingPreview() =
    SearchWidgetsPreviewHost(dark = false, tier = PtiloWindowTier.PHONE, editing = false)

@Preview(name = "Search widgets · narrow phone editing (360dp)", widthDp = 360, heightDp = 780)
@Composable
private fun SearchWidgetsNarrowPhoneEditingPreview() =
    SearchWidgetsPreviewHost(dark = true, tier = PtiloWindowTier.PHONE, editing = true)

@Preview(name = "Search widgets · phone dark (400x890 baseline)", widthDp = 400, heightDp = 890)
@Composable
private fun SearchWidgetsPhoneDarkPreview() =
    SearchWidgetsPreviewHost(dark = true, tier = PtiloWindowTier.PHONE)

@Composable
internal fun SearchWidgetsPreviewHost(
    dark: Boolean,
    tier: PtiloWindowTier,
    editing: Boolean = false
) {
    val settings = remember { PtiloSettings() }
    val isPhone = tier == PtiloWindowTier.PHONE
    val cols = defaultWidgetColumnsForTier(tier)
    var placements by remember { mutableStateOf(DEFAULT_SEARCH_WIDGET_PLACEMENTS) }
    var isEditing by remember { mutableStateOf(editing) }

    val samplePreset = remember {
        SearchPreset(
            id = "preset_miku",
            name = "初音未来 1000users",
            query = "初音ミク 1000users入り",
            autoCheckEnabled = true,
            unreadNewCount = 3
        )
    }
    val sampleTrending = remember {
        listOf(
            TrendingTagDto(tag = "初音ミク", translatedName = "初音未来", previewUrl = ""),
            TrendingTagDto(tag = "アークナイツ", translatedName = "明日方舟", previewUrl = ""),
            TrendingTagDto(tag = "ブルーアーカイブ", translatedName = "蔚蓝档案", previewUrl = ""),
            TrendingTagDto(tag = "原神", translatedName = "原神", previewUrl = "")
        )
    }

    val descriptors = remember(tier) {
        buildSearchWidgetDescriptors(
            mode = 0,
            query = "初音ミク",
            searchDraft = "",
            onDraftChange = {},
            searchChips = listOf("初音ミク"),
            onQueryChange = {},
            onSearch = {},
            commitSearchDraft = { "初音ミク" },
            isLoading = false,
            orderedSearchModes = listOf(0 to "插画", 1 to "画师", 2 to "小说"),
            onModeChange = {},
            activeFilterCount = 1,
            onOpenFilter = {},
            onSavePresetClick = {},
            settings = settings,
            effectiveFilter = ShaftSearchFilterV3(),
            searchOptions = null,
            isPremium = false,
            autocompleteState = null,
            windowTier = tier,
            presets = listOf(samplePreset),
            activePresetId = samplePreset.id,
            summaries = emptyMap(),
            presetsWithUpdates = 1,
            checkingPresets = false,
            onApplyPreset = {},
            onOverwritePreset = {},
            onEditPreset = {},
            onTogglePresetAutoCheck = {},
            onDeletePreset = {},
            onCheckPresetsNow = {},
            hasActiveResults = false,
            pinnedSearches = listOf("初音ミク", "明日方舟"),
            searchHistory = listOf("Miku", "Arknights", "Blue Archive"),
            onTogglePinQuery = {},
            onRemoveHistoryItem = {},
            onClearSearchHistory = {},
            trendingTags = sampleTrending,
            onSearchTag = {},
            favoriteTags = listOf("初音ミク", "夜空", "原创插画")
        )
    }

    CompositionLocalProvider(
        LocalInspectionMode provides true,
        LocalPtiloOpenArtist provides { _, _ -> }
    ) {
        TomatoTheme(darkTheme = dark, dynamicColor = false) {
            ProvideExpressiveShapes(settings = settings) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp)
                    ) {
                        PtiloWidgetGrid(
                            placements = placements,
                            descriptors = descriptors,
                            columns = cols,
                            isEditing = isEditing,
                            onEditingChange = { isEditing = it },
                            onPlacementsChange = { next, _ -> placements = next },
                            onResetDefault = { placements = DEFAULT_SEARCH_WIDGET_PLACEMENTS },
                            cellHeight = if (isPhone) 132.dp else 144.dp,
                            spacing = if (isPhone) 10.dp else 12.dp,
                            headerTitle = "搜索小组件看板"
                        )
                    }
                }
            }
        }
    }
}
