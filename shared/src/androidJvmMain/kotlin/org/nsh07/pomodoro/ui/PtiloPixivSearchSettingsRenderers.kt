package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.nsh07.pomodoro.ui.novelfeed.NovelFeedSource
import org.nsh07.pomodoro.ui.workspace.SpecialPanelContentSlots
import org.ptilo.core.application.SettingsUseCases
import org.ptilo.core.contracts.DiagnosticReportDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.TrendingTagDto
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SearchPreset
import org.ptilo.core.domain.SearchSortType
import org.ptilo.core.domain.SettingsRepository
import org.ptilo.core.domain.ShaftSearchFilterV3
import org.ptilo.core.domain.ShaftSearchOptionsResponse
import org.ptilo.core.domain.filterFromSearchPreset
import org.ptilo.core.domain.withKeywordBucketFrom

/**
 * 封装搜索界面的统一状态与委托，供 Tab 态与特殊气泡态共享渲染。
 */
internal data class PtiloPixivSearchDelegate(
    val presetCollection: PresetSearchBinding?,
    val mode: Int,
    val novelSearch: NovelFeedSource.Search?,
    val query: String,
    val sort: SearchSortType,
    val items: List<IllustSummaryDto>,
    val userItems: List<UserSummaryDto>,
    val trendingTags: List<TrendingTagDto>,
    val hasMore: Boolean,
    val settings: PtiloSettings,
    val windowTier: PtiloWindowTier,
    val isLoading: Boolean,
    val checkingPresets: Boolean,
    val error: String?,
    val filterV3: ShaftSearchFilterV3,
    val searchOptions: ShaftSearchOptionsResponse?,
    val isPremium: Boolean,
    val onModeChange: (Int) -> Unit,
    val onQueryChange: (String) -> Unit,
    val onSearch: (String) -> Unit,
    val onSearchFavoriteTags: (String) -> Unit,
    val onLoadMore: () -> Unit,
    val onSortChange: (SearchSortType) -> Unit,
    val onFilterV3Change: (ShaftSearchFilterV3) -> Unit,
    val onOpenArtist: (Long, String) -> Unit,
    val onQuickDownload: (IllustSummaryDto) -> Unit,
    val onOpenLogin: () -> Unit,
    val onCheckPresetsNow: () -> Unit,
    val onUpdateSettings: (PtiloSettings) -> Unit,
    val activeAccountId: Long?,
    val presetFirstPage: SearchPresetFirstPage?,
    val activePresetId: String?,
    val onActivePresetIdChange: (String?) -> Unit,
    val onExecutePresetSearch: (query: String, filter: ShaftSearchFilterV3) -> Unit,
    val onShowMessage: (String) -> Unit
) {
    @Composable
    fun Content(
        selectedId: Long?,
        bottomPadding: Dp,
        onPopOutToBubble: (() -> Unit)? = null,
        onMinimizeBubble: (() -> Unit)? = null,
        onCloseBubble: (() -> Unit)? = null,
        onSelectIllust: (IllustSummaryDto) -> Unit
    ) {
        SearchPage(
            presetCollection = presetCollection,
            mode = mode,
            novelSearch = novelSearch,
            query = query,
            sort = sort,
            items = items,
            userItems = userItems,
            trendingTags = trendingTags,
            hasMore = hasMore,
            selectedId = selectedId,
            settings = settings,
            windowTier = windowTier,
            isLoading = isLoading,
            checkingPresets = checkingPresets,
            error = error,
            bottomPadding = bottomPadding,
            onPopOutToBubble = onPopOutToBubble,
            onMinimizeBubble = onMinimizeBubble,
            onCloseBubble = onCloseBubble,
            onModeChange = onModeChange,
            onQueryChange = onQueryChange,
            onSearch = onSearch,
            onSearchFavoriteTags = onSearchFavoriteTags,
            onTogglePinQuery = { q ->
                val nextPinned = if (q in settings.pinnedSearches) {
                    settings.pinnedSearches - q
                } else {
                    (listOf(q) + settings.pinnedSearches).take(16)
                }
                onUpdateSettings(settings.copy(search = settings.search.copy(pinnedSearches = nextPinned)))
            },
            onClearSearchHistory = {
                onUpdateSettings(settings.copy(search = settings.search.copy(searchHistory = emptyList())))
            },
            onRemoveSearchHistoryItem = { item ->
                onUpdateSettings(settings.copy(search = settings.search.copy(searchHistory = settings.searchHistory.filterNot { it == item })))
            },
            onLoadMore = onLoadMore,
            onSortChange = onSortChange,
            onSavePreset = { presetName, autoCheck ->
                val savedFilter = filterV3.withKeywordBucketFrom(query)
                val (updated, newPreset) = addSearchPresetToSettings(
                    settings, presetName, query, savedFilter,
                    presetFirstPage?.itemsFor(activeAccountId, query, savedFilter), autoCheck
                )
                onUpdateSettings(updated)
                PresetCollectionPlatform.settingsChanged()
                onActivePresetIdChange(newPreset.id)
                onShowMessage("已保存搜索预设「$presetName」")
            },
            onOverwritePresetWithCurrent = { target ->
                val savedFilter = filterV3.withKeywordBucketFrom(query)
                updateSearchPresetInSettings(
                    settings, target.id, target.name, query, savedFilter, target.autoCheckEnabled,
                    presetFirstPage?.itemsFor(activeAccountId, query, savedFilter)
                )?.let { (updated, updatedPreset) ->
                    onUpdateSettings(updated)
                    PresetCollectionPlatform.settingsChanged()
                    onActivePresetIdChange(updatedPreset.id)
                    onShowMessage("已将当前条件更新到预设「${updatedPreset.name}」")
                }
            },
            onUpdatePreset = { presetId, name, presetQuery, filter, autoCheck ->
                val savedFilter = filter.withKeywordBucketFrom(presetQuery)
                updateSearchPresetInSettings(
                    settings, presetId, name, presetQuery, savedFilter, autoCheck,
                    presetFirstPage?.itemsFor(activeAccountId, presetQuery, savedFilter)
                )?.let { (updated, updatedPreset) ->
                    onUpdateSettings(updated)
                    PresetCollectionPlatform.settingsChanged()
                    if (activePresetId == presetId) {
                        onQueryChange(updatedPreset.query)
                    }
                    onShowMessage("已更新搜索预设「${updatedPreset.name}」")
                }
            },
            onApplyPreset = { preset ->
                onActivePresetIdChange(preset.id)
                onExecutePresetSearch(preset.query, filterFromSearchPreset(preset))
            },
            onDeletePreset = { presetId ->
                onUpdateSettings(deleteSearchPresetFromSettings(settings, presetId))
                PresetCollectionPlatform.settingsChanged()
                if (activePresetId == presetId) {
                    onActivePresetIdChange(null)
                }
                onShowMessage("已删除搜索预设")
            },
            onTogglePresetAutoCheck = { presetId ->
                onUpdateSettings(toggleSearchPresetAutoCheckInSettings(settings, presetId))
            },
            onCheckPresetsNow = onCheckPresetsNow,
            onOpenLogin = onOpenLogin,
            onSelectIllust = onSelectIllust,
            onOpenArtist = { user -> onOpenArtist(user.id, user.name) },
            onQuickDownload = onQuickDownload,
            filterV3 = filterV3,
            searchOptions = searchOptions,
            isPremium = isPremium,
            onFilterV3Change = onFilterV3Change,
            onUpdateSettings = onUpdateSettings
        )
    }
}

/**
 * 封装设置界面的统一状态与委托，供 Tab 态、「我的」子页态与特殊气泡态共享渲染。
 */
internal data class PtiloPixivSettingsDelegate(
    val settings: PtiloSettings,
    val diagnostics: DiagnosticReportDto?,
    val diagLoading: Boolean,
    val appTheme: String,
    val seedColor: Color,
    val blackTheme: Boolean,
    val appLanguage: String,
    val windowTier: PtiloWindowTier,
    val onThemeChange: (String) -> Unit,
    val onSeedColorChange: (Color) -> Unit,
    val onBlackThemeChange: (Boolean) -> Unit,
    val onLanguageChange: (String) -> Unit,
    val onUpdateSettings: (PtiloSettings) -> Unit,
    val onOpenDockCustomize: () -> Unit,
    val onOpenCardCustomize: () -> Unit = {},
    val onRunDiagnostics: () -> Unit,
    val onExportJson: () -> String,
    val onImportJson: (String) -> Boolean,
    val onAccountRestored: () -> Unit = {}
) {
    @Composable
    fun Content(
        bottomPadding: Dp,
        onBack: (() -> Unit)? = null,
        onPopOutToBubble: (() -> Unit)? = null,
        onMinimizeBubble: (() -> Unit)? = null,
        onCloseBubble: (() -> Unit)? = null,
        onSubPageActiveChange: (Boolean) -> Unit = {}
    ) {
        PtiloSettingsScreen(
            settings = settings,
            diagnostics = diagnostics,
            diagLoading = diagLoading,
            appTheme = appTheme,
            seedColor = seedColor,
            blackTheme = blackTheme,
            appLanguage = appLanguage,
            windowTier = windowTier,
            bottomPadding = bottomPadding,
            onBack = onBack,
            onPopOutToBubble = onPopOutToBubble,
            onMinimizeBubble = onMinimizeBubble,
            onCloseBubble = onCloseBubble,
            onThemeChange = onThemeChange,
            onSeedColorChange = onSeedColorChange,
            onBlackThemeChange = onBlackThemeChange,
            onLanguageChange = onLanguageChange,
            onUpdateSettings = onUpdateSettings,
            onOpenDockCustomize = onOpenDockCustomize,
            onOpenCardCustomize = onOpenCardCustomize,
            onRunDiagnostics = onRunDiagnostics,
            onExportJson = onExportJson,
            onImportJson = onImportJson,
            onAccountRestored = onAccountRestored,
            onSubPageActiveChange = onSubPageActiveChange
        )
    }
}

/**
 * 构造特殊界面气泡内容插槽，绑定搜索与设置委托。
 */
internal fun createSpecialPanelSlots(
    searchDelegate: PtiloPixivSearchDelegate,
    settingsDelegate: PtiloPixivSettingsDelegate
): SpecialPanelContentSlots = SpecialPanelContentSlots(
    searchPanelContent = { selectedIllustId, onSelectIllust, onMinimize, onClose ->
        searchDelegate.Content(
            selectedId = selectedIllustId,
            bottomPadding = 16.dp,
            onPopOutToBubble = null,
            onMinimizeBubble = onMinimize,
            onCloseBubble = onClose,
            onSelectIllust = onSelectIllust
        )
    },
    settingsPanelContent = { onMinimize, onClose, onSubPageActiveChange ->
        settingsDelegate.Content(
            bottomPadding = 16.dp,
            onBack = null,
            onPopOutToBubble = null,
            onMinimizeBubble = onMinimize,
            onCloseBubble = onClose,
            onSubPageActiveChange = onSubPageActiveChange
        )
    }
)

/**
 * 记忆化构建 PtiloPixivSettingsDelegate，集中收敛设置持久化、备份与诊断逻辑。
 */
@Composable
internal fun rememberPixivSettingsDelegate(
    settings: PtiloSettings,
    diagnostics: DiagnosticReportDto?,
    diagLoading: Boolean,
    appTheme: String,
    seedColor: Color,
    blackTheme: Boolean,
    appLanguage: String,
    windowTier: PtiloWindowTier,
    scope: CoroutineScope,
    strings: PtiloStrings,
    settingsUseCases: SettingsUseCases,
    settingsRepository: SettingsRepository,
    onThemeChange: (String) -> Unit,
    onSeedColorChange: (Color) -> Unit,
    onBlackThemeChange: (Boolean) -> Unit,
    onLanguageChange: (String) -> Unit,
    onSyncPersistedAppearance: (PtiloSettings) -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onOpenDockCustomize: () -> Unit,
    onOpenCardCustomize: () -> Unit,
    onUpdateDiagnostics: (DiagnosticReportDto?) -> Unit,
    onUpdateDiagLoading: (Boolean) -> Unit,
    onRefreshAuth: () -> Unit,
    onShowMessage: (String) -> Unit
): PtiloPixivSettingsDelegate {
    return remember(
        settings, diagnostics, diagLoading, appTheme, seedColor, blackTheme, appLanguage, windowTier
    ) {
        PtiloPixivSettingsDelegate(
            settings = settings,
            diagnostics = diagnostics,
            diagLoading = diagLoading,
            appTheme = appTheme,
            seedColor = seedColor,
            blackTheme = blackTheme,
            appLanguage = appLanguage,
            windowTier = windowTier,
            onThemeChange = onThemeChange,
            onSeedColorChange = onSeedColorChange,
            onBlackThemeChange = onBlackThemeChange,
            onLanguageChange = onLanguageChange,
            onUpdateSettings = { updated ->
                onUpdateSettings(updated)
                settingsRepository.save(updated)
                onSyncPersistedAppearance(updated)
                onShowMessage(strings.settingsSaved)
            },
            onOpenDockCustomize = onOpenDockCustomize,
            onOpenCardCustomize = onOpenCardCustomize,
            onRunDiagnostics = {
                onUpdateDiagLoading(true)
                scope.launch {
                    onUpdateDiagnostics(settingsUseCases.runDiagnostics().data)
                    onUpdateDiagLoading(false)
                }
            },
            onExportJson = { settingsUseCases.exportJson(includeAccount = settings.syncIncludeAccount).data?.get("json").orEmpty() },
            onImportJson = { raw ->
                val res = settingsUseCases.importJson(raw)
                if (res.ok) {
                    val reloaded = settingsRepository.load()
                    onUpdateSettings(reloaded)
                    onSyncPersistedAppearance(reloaded)
                    onShowMessage(strings.restoreFileSuccess)
                    if ((res.data?.get("restoredAccount") ?: 0) > 0) onRefreshAuth()
                }
                res.ok
            },
            onAccountRestored = onRefreshAuth
        )
    }
}

/**
 * 记忆化构建 PtiloPixivSearchDelegate，集中收敛搜索状态传递与委托。
 */
@Composable
internal fun rememberPixivSearchDelegate(
    presetCollection: PresetSearchBinding?,
    mode: Int,
    novelSearch: NovelFeedSource.Search?,
    query: String,
    sort: SearchSortType,
    items: List<IllustSummaryDto>,
    userItems: List<UserSummaryDto>,
    trendingTags: List<TrendingTagDto>,
    hasMore: Boolean,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    isLoading: Boolean,
    checkingPresets: Boolean,
    error: String?,
    filterV3: ShaftSearchFilterV3,
    searchOptions: ShaftSearchOptionsResponse?,
    isPremium: Boolean,
    activeAccountId: Long?,
    presetFirstPage: SearchPresetFirstPage?,
    activePresetId: String?,
    onExecuteSearch: (query: String, append: Boolean) -> Unit,
    onExecuteSearchCurrent: () -> Unit,
    onExecuteSearchFilterOverride: (ShaftSearchFilterV3) -> Unit,
    onExecutePresetSearch: (query: String, filter: ShaftSearchFilterV3) -> Unit,
    onUpdateMode: (Int) -> Unit,
    onUpdateQuery: (String) -> Unit,
    onSortChange: (SearchSortType) -> Unit,
    onOpenArtist: (Long, String) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    onOpenLogin: () -> Unit,
    onCheckPresetsNow: () -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onActivePresetIdChange: (String?) -> Unit,
    onResetNovelSearch: () -> Unit,
    onShowMessage: (String) -> Unit
): PtiloPixivSearchDelegate {
    return remember(
        presetCollection, mode, novelSearch, query, sort, items, userItems, trendingTags,
        hasMore, settings, windowTier, isLoading, checkingPresets, error, filterV3, searchOptions,
        isPremium, activeAccountId, presetFirstPage, activePresetId
    ) {
        PtiloPixivSearchDelegate(
            presetCollection = presetCollection,
            mode = mode,
            novelSearch = novelSearch,
            query = query,
            sort = sort,
            items = items,
            userItems = userItems,
            trendingTags = trendingTags,
            hasMore = hasMore,
            settings = settings,
            windowTier = windowTier,
            isLoading = isLoading,
            checkingPresets = checkingPresets,
            error = error,
            filterV3 = filterV3,
            searchOptions = searchOptions,
            isPremium = isPremium,
            onModeChange = { next ->
                onUpdateMode(next)
                if (query.isNotBlank()) onExecuteSearch(query, false)
            },
            onQueryChange = {
                onUpdateQuery(it)
                onActivePresetIdChange(null)
                if (it.isBlank()) onResetNovelSearch()
            },
            onSearch = { onExecuteSearch(it, false) },
            onSearchFavoriteTags = { tags ->
                if (mode == 1) onUpdateMode(0) // Tags search artworks, not artist names.
                onActivePresetIdChange(null)
                onExecuteSearch(tags, false)
            },
            onLoadMore = { onExecuteSearch(query, true) },
            onSortChange = {
                onSortChange(it)
                onExecuteSearchCurrent()
            },
            onFilterV3Change = { next ->
                onActivePresetIdChange(null)
                onExecuteSearchFilterOverride(next)
            },
            onOpenArtist = onOpenArtist,
            onQuickDownload = onQuickDownload,
            onOpenLogin = onOpenLogin,
            onCheckPresetsNow = onCheckPresetsNow,
            onUpdateSettings = onUpdateSettings,
            activeAccountId = activeAccountId,
            presetFirstPage = presetFirstPage,
            activePresetId = activePresetId,
            onActivePresetIdChange = onActivePresetIdChange,
            onExecutePresetSearch = { presetQuery, filter ->
                onUpdateMode(0)
                onExecutePresetSearch(presetQuery, filter)
            },
            onShowMessage = onShowMessage
        )
    }
}
