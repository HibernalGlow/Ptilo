package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.nsh07.pomodoro.ui.novelfeed.CursorFeedState
import org.nsh07.pomodoro.ui.novelfeed.NovelFeedEntry
import org.nsh07.pomodoro.ui.novelfeed.NovelFeedSource
import org.nsh07.pomodoro.ui.workspace.ArtistWorkspace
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
import org.ptilo.core.domain.clearSearchHistory
import org.ptilo.core.domain.filterFromSearchPreset
import org.ptilo.core.domain.removeSearchHistoryItem
import org.ptilo.core.domain.togglePinnedSearch
import org.ptilo.core.domain.withKeywordBucketFrom

/**
 * 封装搜索界面的统一状态与委托，供 Tab 态与特殊气泡态共享渲染。
 */
internal data class PtiloPixivSearchDelegate(
    val presetCollection: PresetSearchBinding?,
    val mode: Int,
    val novelSearch: NovelFeedSource.Search?,
    val novelSearchFeed: CursorFeedState<NovelFeedSource, NovelFeedEntry>,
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
    val artistFilters: List<SearchArtistFilter> = emptyList(),
    val onArtistFiltersChange: (List<SearchArtistFilter>) -> Unit = {},
    val onRemoveArtistFilter: (Long) -> Unit = {},
    val onClearArtistFilters: () -> Unit = {},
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
    val onShowMessage: (String) -> Unit,
    val activeSourceId: String = org.ptilo.core.contracts.SourceIds.PIXIV,
    val mediaFilter: org.ptilo.core.domain.source.ArtworkMediaFilter = org.ptilo.core.domain.source.ArtworkMediaFilter.ALL,
    val searchWarnings: List<String> = emptyList(),
    val onSelectSource: (String) -> Unit = {},
    val onSelectMediaFilter: (org.ptilo.core.domain.source.ArtworkMediaFilter) -> Unit = {},
    val artworkItems: List<org.nsh07.pomodoro.ui.source.PtiloArtworkItem> = emptyList(),
    val onQuickDownloadArtwork: ((org.nsh07.pomodoro.ui.source.PtiloArtworkItem) -> Unit)? = null
) {
    @Composable
    fun Content(
        selectedId: Long?,
        selectedArtworkKey: org.ptilo.core.contracts.MediaKey? = null,
        bottomPadding: Dp,
        onPopOutToBubble: (() -> Unit)? = null,
        onMinimizeBubble: (() -> Unit)? = null,
        onCloseBubble: (() -> Unit)? = null,
        allowLocalTab: Boolean = true,
        localRankingPresetId: String? = null,
        onLocalRankingPresetIdChange: ((String?) -> Unit)? = null,
        onPopOutLocalRankingToBubble: (() -> Unit)? = null,
        bottomBarBubbleSlot: (@Composable () -> Unit)? = null,
        onSelectIllust: (IllustSummaryDto) -> Unit,
        onSelectArtwork: ((org.nsh07.pomodoro.ui.source.PtiloArtworkItem) -> Unit)? = null
    ) {
        SearchPage(
            presetCollection = presetCollection,
            mode = mode,
            novelSearch = novelSearch,
            novelSearchFeed = novelSearchFeed,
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
            allowLocalTab = allowLocalTab,
            localRankingPresetId = localRankingPresetId,
            onLocalRankingPresetIdChange = onLocalRankingPresetIdChange,
            onPopOutLocalRankingToBubble = onPopOutLocalRankingToBubble,
            bottomBarBubbleSlot = bottomBarBubbleSlot,
            onModeChange = onModeChange,
            onQueryChange = onQueryChange,
            onSearch = onSearch,
            onSearchFavoriteTags = onSearchFavoriteTags,
            onTogglePinQuery = { q ->
                onUpdateSettings(
                    settings.copy(search = settings.search.togglePinnedSearch(q, activeSourceId))
                )
            },
            onClearSearchHistory = {
                onUpdateSettings(
                    settings.copy(search = settings.search.clearSearchHistory())
                )
            },
            onRemoveSearchHistoryItem = { item ->
                onUpdateSettings(
                    settings.copy(search = settings.search.removeSearchHistoryItem(item, activeSourceId))
                )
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
            artistFilters = artistFilters,
            onArtistFiltersChange = onArtistFiltersChange,
            onRemoveArtistFilter = onRemoveArtistFilter,
            onClearArtistFilters = onClearArtistFilters,
            onUpdateSettings = onUpdateSettings,
            sessionSourceId = activeSourceId,
            mediaFilter = mediaFilter,
            searchWarnings = searchWarnings,
            onSelectSessionSource = onSelectSource,
            onSelectMediaFilter = onSelectMediaFilter,
            artworkItems = artworkItems,
            selectedArtworkKey = selectedArtworkKey,
            onSelectArtwork = onSelectArtwork,
            onQuickDownloadArtwork = onQuickDownloadArtwork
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
 * 构造特殊界面气泡内容插槽，绑定搜索、本地热度榜与设置委托。
 */
internal fun createSpecialPanelSlots(
    searchDelegate: @Composable (ArtistWorkspace) -> PtiloPixivSearchDelegate,
    localRankingDelegate: (@Composable (ArtistWorkspace) -> PtiloPixivSearchDelegate)? = null,
    settingsDelegate: PtiloPixivSettingsDelegate,
    localRankingPresetId: String? = null,
    onLocalRankingPresetIdChange: ((String?) -> Unit)? = null
): SpecialPanelContentSlots = SpecialPanelContentSlots(
    searchPanelContent = { workspace, selectedIllustId, onSelectIllust, onMinimize, onClose, bottomBarBubbleSlot ->
        searchDelegate(workspace).Content(
            selectedId = selectedIllustId,
            bottomPadding = 16.dp,
            onPopOutToBubble = null,
            onMinimizeBubble = onMinimize,
            onCloseBubble = onClose,
            allowLocalTab = false,
            bottomBarBubbleSlot = bottomBarBubbleSlot,
            onSelectIllust = onSelectIllust
        )
    },
    localRankingPanelContent = { workspace, selectedIllustId, onSelectIllust, onMinimize, onClose, bottomBarBubbleSlot ->
        val delegate = (localRankingDelegate ?: searchDelegate)(workspace)
        PtiloLocalRankingPanel(
            settings = delegate.settings,
            windowTier = delegate.windowTier,
            selectedId = selectedIllustId,
            bottomPadding = 16.dp,
            presetCollection = delegate.presetCollection,
            currentQuery = delegate.query,
            currentFilter = delegate.filterV3,
            searchOptions = delegate.searchOptions,
            isPremium = delegate.isPremium,
            canOverwriteWithCurrent = delegate.query.isNotBlank(),
            onOverwritePresetWithCurrent = { target ->
                val savedFilter = delegate.filterV3.withKeywordBucketFrom(delegate.query)
                updateSearchPresetInSettings(
                    delegate.settings, target.id, target.name, delegate.query, savedFilter, target.autoCheckEnabled,
                    delegate.presetFirstPage?.itemsFor(delegate.activeAccountId, delegate.query, savedFilter)
                )?.let { (updated, updatedPreset) ->
                    delegate.onUpdateSettings(updated)
                    PresetCollectionPlatform.settingsChanged()
                    delegate.onActivePresetIdChange(updatedPreset.id)
                    delegate.onShowMessage("已将当前条件更新到预设「${updatedPreset.name}」")
                }
            },
            onUpdatePreset = { presetId, name, presetQuery, filter, autoCheck ->
                val savedFilter = filter.withKeywordBucketFrom(presetQuery)
                updateSearchPresetInSettings(
                    delegate.settings, presetId, name, presetQuery, savedFilter, autoCheck,
                    delegate.presetFirstPage?.itemsFor(delegate.activeAccountId, presetQuery, savedFilter)
                )?.let { (updated, updatedPreset) ->
                    delegate.onUpdateSettings(updated)
                    PresetCollectionPlatform.settingsChanged()
                    if (delegate.activePresetId == presetId) {
                        delegate.onQueryChange(updatedPreset.query)
                    }
                    delegate.onShowMessage("已更新搜索预设「${updatedPreset.name}」")
                }
            },
            onSelectIllust = onSelectIllust,
            onQuickDownload = delegate.onQuickDownload,
            onMinimizeBubble = onMinimize,
            onCloseBubble = onClose,
            onPopOutToBubble = null,
            bottomBarBubbleSlot = bottomBarBubbleSlot,
            initialPresetId = localRankingPresetId,
            onPresetIdChange = onLocalRankingPresetIdChange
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

/** The Tab and bubbles render the same UI with their own search controller. */
@Composable
internal fun pixivSearchDelegate(
    session: PtiloSearchSession,
    presetCollection: PresetSearchBinding,
    trendingTags: List<TrendingTagDto>,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    checkingPresets: Boolean,
    searchOptions: ShaftSearchOptionsResponse?,
    isPremium: Boolean,
    onOpenArtist: (Long, String) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    onQuickDownloadArtwork: ((org.nsh07.pomodoro.ui.source.PtiloArtworkItem) -> Unit)? = null,
    onOpenLogin: () -> Unit,
    onCheckPresetsNow: () -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onShowMessage: (String) -> Unit
): PtiloPixivSearchDelegate = PtiloPixivSearchDelegate(
    presetCollection = presetCollection.forSession(settings, session.activePresetId),
    mode = session.mode,
    novelSearch = session.novelSearch,
    novelSearchFeed = session.novelFeed,
    query = session.query,
    sort = session.novelSort,
    items = session.items,
    userItems = session.userItems,
    trendingTags = trendingTags,
    hasMore = session.hasMore,
    settings = settings,
    windowTier = windowTier,
    isLoading = session.loading,
    checkingPresets = checkingPresets,
    error = session.error,
    filterV3 = session.filter,
    searchOptions = searchOptions,
    isPremium = isPremium,
    artistFilters = session.artistFilters,
    onArtistFiltersChange = { session.setArtistFilters(it) },
    onRemoveArtistFilter = { session.removeArtistFilter(it) },
    onClearArtistFilters = { session.clearArtistFilters() },
    onModeChange = { next ->
        session.mode = next
        if (session.query.isNotBlank() || (next == 0 && session.artistFilters.isNotEmpty())) session.submit()
    },
    onQueryChange = session::updateQuery,
    onSearch = {
        session.activePresetId = null
        session.submit(it)
    },
    onSearchFavoriteTags = { tags ->
        if (session.mode == 1) session.mode = 0 // Tags search artworks, not artist names.
        session.activePresetId = null
        session.submit(tags)
    },
    onLoadMore = session::loadMore,
    onSortChange = {
        session.novelSort = it
        session.submit()
    },
    onFilterV3Change = { next ->
        session.activePresetId = null
        session.submit(filterOverride = next)
    },
    onOpenArtist = onOpenArtist,
    onQuickDownload = onQuickDownload,
    onOpenLogin = onOpenLogin,
    onCheckPresetsNow = onCheckPresetsNow,
    onUpdateSettings = onUpdateSettings,
    activeAccountId = presetCollection.accountId,
    presetFirstPage = session.presetFirstPage,
    activePresetId = session.activePresetId,
    onActivePresetIdChange = { session.activePresetId = it },
    onExecutePresetSearch = { presetQuery, filter ->
        session.mode = 0
        session.submit(presetQuery, filterOverride = filter)
    },
    onShowMessage = onShowMessage,
    activeSourceId = session.activeSourceId,
    mediaFilter = session.mediaFilter,
    searchWarnings = session.searchWarnings,
    onSelectSource = { session.selectSource(it) },
    onSelectMediaFilter = { session.selectMediaFilter(it) },
    artworkItems = session.artworkItems,
    onQuickDownloadArtwork = onQuickDownloadArtwork
)
