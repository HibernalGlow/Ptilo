import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

import 'package:ptilo_flutter/features/search/ptilo_search_super_board.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_booru_and_filter_dialogs.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_extra_dialogs.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_feature_dialogs.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_feed_density_popover.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/discover/ptilo_social_feed_layout.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_tool_action_specs.dart';
import 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_page.dart';
import 'package:ptilo_flutter/features/reader/ptilo_reader_collection.dart';
import 'package:ptilo_flutter/features/reader/ptilo_novel_series_workspace_host.dart';
import 'package:ptilo_flutter/features/search/ptilo_collection_filter_bar.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_bar_and_controls.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_board_widgets.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_chip_tray_row.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_compact_and_results.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_external_slivers.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_smart_router.dart';
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/shell/ptilo_structural_back_policy.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_host.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_special_panel_bubble_actions.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

import 'ptilo_search_source_scope_sheet.dart';
import '../../shell/ptilo_site_strings.dart';

part 'ptilo_search_interaction.dart';
part 'ptilo_search_pixiv_slivers.dart';

class PtiloSearchView extends StatefulWidget {
  const PtiloSearchView({
    super.key,
    required this.controller,
    required this.onOpenDetail,
    this.onOpenArtist,
    this.onHandoffWorks,
    this.settingsStore,
    this.initialLocalTab = false,
    this.allowSystemBack = true,
    this.onPopOutToBubble,
    this.onPopOutLocalRankingToBubble,
    this.onMinimizeBubble,
    this.onCloseBubble,
    this.onToggleFloating,
    this.isFloatingWindow = false,
    this.showBackButton = false,
    this.onBack,
    this.onSync,
    this.onOpenSettings,
    this.onOpenQuickReview,
    this.topBarBubble,
  });

  final PtiloWorkspaceController controller;
  final ValueChanged<PtiloArtworkItem> onOpenDetail;
  final ValueChanged<PtiloReaderWorks>? onHandoffWorks;
  final void Function(String artistId, String artistName)? onOpenArtist;
  final PtiloSettingsStore? settingsStore;
  final bool initialLocalTab;
  final bool allowSystemBack;
  final VoidCallback? onPopOutToBubble;
  final VoidCallback? onPopOutLocalRankingToBubble;
  final VoidCallback? onMinimizeBubble;
  final VoidCallback? onCloseBubble;
  final VoidCallback? onToggleFloating;
  final bool isFloatingWindow;
  final bool showBackButton;
  final VoidCallback? onBack;
  final VoidCallback? onSync;
  final VoidCallback? onOpenSettings;
  final VoidCallback? onOpenQuickReview;
  final Widget? topBarBubble;

  @override
  State<PtiloSearchView> createState() => _PtiloSearchViewState();
}

class _PtiloSearchViewState extends State<PtiloSearchView>
    with _SearchInteraction {
  @override
  Widget build(BuildContext context) {
    final store = widget.settingsStore;
    if (store == null) return _buildContent(context);
    return ListenableBuilder(
      listenable: store,
      builder: (context, _) => _buildContent(context),
    );
  }

  Widget _buildContent(BuildContext context) {
    final c = widget.controller;
    final scheme = Theme.of(context).colorScheme;
    final width = VenireViewportScope.widthOf(context);
    final isCompact = VenireViewportScope.isCompactOf(context);
    final horizontalPad = isCompact ? 12.0 : (width < 1000 ? 18.0 : 24.0);
    final isExternalSource = c.activeSearchSourceId != 'pixiv';
    final showResultsMode =
        !_isLocalTab && (_showSearchResults || isExternalSource);
    final activeFilters = _activeFilterCount(c);
    final chips = chipsFromSearchQuery(_queryController.text);
    final smartSuggestions = resolvePtiloSmartSuggestions(
      _queryController.text,
    );
    final canSavePreset =
        _searchMode == 0 &&
        _searchType.supportsTagChips &&
        (_queryController.text.trim().isNotEmpty ||
            c.searchQuery.trim().isNotEmpty);
    final results = isExternalSource
        ? const <PtiloArtworkItem>[]
        : c.searchResultArtworks;

    void handleRemoveSearchChip(String chip) {
      final next = chips.where((e) => e != chip).join(' ');
      _queryController.text = next;
      c.setSearchDraft(next);
      if (showResultsMode) {
        if (next.trim().isEmpty && !isExternalSource) {
          setState(() => _showSearchResults = false);
        } else {
          _submitSearch(next);
        }
      } else {
        setState(() {});
      }
    }

    void handleOpenArtist(String id, String name) {
      if (widget.onOpenArtist != null) {
        widget.onOpenArtist!(id, name);
      } else {
        c.openArtistBubble(id, name);
      }
    }

    void handleSmartSuggestion(PtiloSearchSmartSuggestion suggestion) {
      switch (suggestion.kind) {
        case PtiloSmartSuggestionKind.artwork:
          _openSmartTarget(PtiloSearchSmartRouteKind.artwork, suggestion.value);
        case PtiloSmartSuggestionKind.artist:
          _openSmartTarget(PtiloSearchSmartRouteKind.artist, suggestion.value);
        case PtiloSmartSuggestionKind.novel:
          _openSmartTarget(PtiloSearchSmartRouteKind.novel, suggestion.value);
        case PtiloSmartSuggestionKind.keyword:
          _searchWithTerm(suggestion.value);
      }
    }

    VoidCallback? savePresetCallback() => canSavePreset
        ? () => showSaveOrUpdatePresetDialog(
            context,
            controller: c,
            currentQuery: _queryController.text.trim().isNotEmpty
                ? _queryController.text.trim()
                : c.searchQuery,
          )
        : null;

    void handleAppendAutocomplete(String tag) {
      final raw = _queryController.text;
      final cleanTag = tag.trim().replaceFirst(RegExp(r'^#+'), '').trim();
      final effectiveTag = cleanTag.isEmpty ? tag.trim() : cleanTag;
      final existingChips =
          !RegExp(r'\s$').hasMatch(raw) && raw.trim().isNotEmpty
          ? chipsFromSearchQuery(raw.replaceFirst(RegExp(r'\S+$'), ''))
          : chips;
      final next =
          '${commitDraftIntoChips(existingChips, effectiveTag).join(' ')} ';
      _queryController.value = TextEditingValue(
        text: next,
        selection: TextSelection.collapsed(offset: next.length),
      );
      c.clearAutocomplete();
      c.setSearchDraft(next);
      setState(() {});
    }

    Widget buildSearchBarWidget({
      Widget? trailingAccessory,
      bool showChipTray = true,
      List<Widget> leadingTrayChips = const <Widget>[],
    }) => PtiloSearchBar(
      controller: c,
      queryTextController: _queryController,
      searchType: _searchType,
      searchMode: _searchMode,
      isCompact: isCompact,
      isLoading: c.loadingSearch,
      chips: chips,
      smartSuggestions: smartSuggestions,
      showChipTray: showChipTray,
      onSearchTypeChange: (next) => setState(() => _searchType = next),
      onDraftChanged: (val) {
        c.setSearchDraft(val);
        c.fetchAutocomplete(val);
        setState(() {});
      },
      onClear: () {
        _queryController.clear();
        c.clearAutocomplete();
        c.setSearchDraft('');
        setState(() {});
      },
      onSubmit: () => _submitSearch(_queryController.text),
      onRemoveChip: handleRemoveSearchChip,
      onSelectAutocomplete: _selectAutocompleteTag,
      onAppendAutocomplete: handleAppendAutocomplete,
      onSelectSmartSuggestion: handleSmartSuggestion,
      onSavePreset: savePresetCallback(),
      trailingAccessory: trailingAccessory,
      leadingTrayChips: leadingTrayChips,
    );

    final activeResultCount = isExternalSource
        ? c.activeExternalWorks.length
        : switch (_searchMode) {
            1 =>
              c.remoteSearchUsers.isNotEmpty
                  ? c.remoteSearchUsers.length
                  : results.map((a) => a.artistId).toSet().length,
            2 => c.searchResultNovels.length,
            _ => results.length,
          };
    final activeNextCursor = switch (_searchMode) {
      1 => c.searchUsersNextCursor,
      2 => c.searchNovelsNextCursor,
      _ => c.searchNextCursor,
    };
    final canPredictiveBack =
        c.autocompleteTagSuggestions.isNotEmpty ||
        c.autocompleteSuggestions.isNotEmpty ||
        (!_isLocalTab && showResultsMode && !isExternalSource);
    final store = widget.settingsStore;
    final hasBrandHost =
        widget.onSync != null ||
        widget.onOpenSettings != null ||
        widget.topBarBubble != null;
    final headerConfig = store != null
        ? loadPtiloTopBarCustomization(store)
              .resolveForPage(PtiloTopBarPageIds.search)
        : null;
    Future<void> refreshSearchPage() async {
      if (_isLocalTab) {
        final targetId =
            c.activeSearchPresetId ?? c.searchPresets.firstOrNull?.id;
        if (targetId != null) {
          await c.loadLocalRankingForPreset(targetId);
        }
      } else if (showResultsMode) {
        await c.executeRemoteSearch(refresh: true, mode: _searchMode);
      } else {
        await c.hydrateFromBackend();
      }
    }

    final topBarSpecs = PtiloTopBarContextRegistry.buildGlobalActions(
      pageId: PtiloTopBarPageIds.search,
      onSync: widget.onSync,
      onOpenSettings: widget.onOpenSettings,
      onOpenQuickReview: widget.onOpenQuickReview,
      onRefresh: () => refreshSearchPage(),
    );
    final isSavedInBubble = c.bubbles.workspaces.any(
      (w) => w.workspaceId == _pinnedSearchWorkspaceId(c),
    );
    final effectivePopOut = _isLocalTab
        ? (widget.onPopOutLocalRankingToBubble ?? widget.onPopOutToBubble)
        : widget.onPopOutToBubble;
    final hasFloatingWindowControls =
        widget.onMinimizeBubble != null ||
        widget.onCloseBubble != null ||
        widget.onToggleFloating != null;
    final searchActionSpecs = <PtiloHeaderActionSpec>[
      if (showResultsMode)
        PtiloHeaderActionSpec(
          id: 'saveToBubble',
          key: const ValueKey('ptilo_search_save_bubble_btn'),
          label: isSavedInBubble ? '已在气泡' : '保存到气泡',
          icon: VenireAutoGlyphIcon.fromIconData(
            isSavedInBubble
                ? Icons.check_circle_outline_rounded
                : Icons.bubble_chart_outlined,
            size: 18,
          ),
          selected: isSavedInBubble,
          onPressed: () =>
              _saveCurrentSearchToBubble(context, c, activeResultCount),
        ),
      if (!hasFloatingWindowControls && effectivePopOut != null)
        PtiloHeaderActionSpec(
          id: 'popOutBubble',
          key: const ValueKey('special_panel_pop_out_bubble'),
          label: t.ptilo.pop_out_to_bubble,
          icon: const GlyphIcon(AppGlyphs.apps, size: 18),
          onPressed: effectivePopOut,
        ),
      if (!_isLocalTab && !isExternalSource)
        PtiloHeaderActionSpec(
          id: 'filter',
          label: activeFilters > 0 ? '筛选 ($activeFilters)' : '筛选',
          icon: const GlyphIcon(AppGlyphs.sliders, size: 18),
          selected: activeFilters > 0,
          defaultPlacement: PtiloHeaderItemPlacement.overflow,
          onPressed: () => _openFilterSheet(context, c),
        ),
      if (_isLocalTab)
        PtiloHeaderActionSpec(
          id: 'localPools',
          key: const ValueKey('ptilo_search_pools_sheet_btn'),
          label: t.ptilo.on_demand_tag_pool,
          icon: const GlyphIcon(AppGlyphs.box, size: 18),
          defaultPlacement: PtiloHeaderItemPlacement.overflow,
          onPressed: () => showSharedLocalCollectionPoolSheet(context, c),
        )
      else
        ...buildPtiloSearchToolActionSpecs(
          context: context,
          controller: c,
          onOpenLocalPools: () =>
              showSharedLocalCollectionPoolSheet(context, c),
          onOpenVisibilitySettings: () => _openVisibilityDialog(context, c),
          onOpenTagWorkspace: () => showPtiloTagWorkspaceDialog(
            context,
            c,
            onSearchTag: _searchWithTerm,
          ),
          onOpenSubscriptions: () =>
              showPtiloSubscriptionCenterDialog(context, c),
        ),
      PtiloHeaderActionSpec(
        id: 'refresh',
        label: t.ptilo.refresh,
        icon: const PtiloVectorIcon(PtiloVectorIconData.refresh, size: 18),
        defaultPlacement: PtiloHeaderItemPlacement.overflow,
        onPressed: () => refreshSearchPage(),
      ),
    ];
    final searchPreviewTabs = <PtiloHeaderTabOption<int>>[
      PtiloHeaderTabOption<int>(
        value: 0,
        label: '搜索',
        iconBuilder: (_) => const GlyphIcon(AppGlyphs.search, size: 18),
      ),
      PtiloHeaderTabOption<int>(
        value: 1,
        label: '本地',
        iconBuilder: (_) =>
            const GlyphIcon(AppGlyphs.viewAgenda, fill: 1.0, size: 18),
      ),
    ];
    final openSearchCustomizer = store == null
        ? null
        : () => PtiloTopBarContextRegistry.openCustomizer<int>(
            context,
            settingsStore: store,
            pageId: PtiloTopBarPageIds.search,
            pageTitle: t.ptilo.search,
            topBarSpecs: topBarSpecs,
            pageActionSpecs: searchActionSpecs,
            tabs: searchPreviewTabs,
            showBrandBarPreview: isCompact && hasBrandHost,
            brandTitle: t.ptilo.search,
          );

    final pageTitle = Align(
      alignment: AlignmentDirectional.centerStart,
      child: PtiloWorkspaceTitleAnchor(
        child: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            const PtiloBrandLogo(size: 26),
            const SizedBox(width: 8),
            Text(
              t.ptilo.search,
              style: Theme.of(context).textTheme.headlineSmall
                  ?.copyWith(fontWeight: FontWeight.w800),
            ),
          ],
        ),
      ),
    );
    final topTabs = PtiloSearchTopTabsRow(
      isLocalTab: _isLocalTab,
      isCompact: isCompact,
      showResultsMode: showResultsMode,
      isExternalSource: isExternalSource,
      loadingSearch: c.loadingSearch,
      headerConfig: headerConfig,
      actionSpecs: headerConfig != null || _isLocalTab
          ? searchActionSpecs
          : const [],
      onOpenCustomize: openSearchCustomizer,
      onSelectLocalTab: (toLocal) {
        c.clearAutocomplete();
        setState(() {
          _isLocalTab = toLocal;
          _isEditingBoard = false;
        });
        if (toLocal && c.searchPresets.isNotEmpty) {
          final targetId = c.activeSearchPresetId ?? c.searchPresets.first.id;
          c.loadLocalRankingForPreset(targetId);
        }
      },
      isSavedInBubble: isSavedInBubble,
      onSaveToBubble: () =>
          _saveCurrentSearchToBubble(context, c, activeResultCount),
      bubbleActions: headerConfig != null && !hasFloatingWindowControls
          ? null
          : PtiloSpecialPanelBubbleActions(
              onPopOutToBubble: effectivePopOut,
              onMinimizeBubble: widget.onMinimizeBubble,
              onCloseBubble: widget.onCloseBubble,
              onToggleFloating: widget.onToggleFloating,
              isFloating: widget.isFloatingWindow,
            ),
    );

    return VenirePredictiveBackContainer(
      enabled:
          widget.allowSystemBack &&
          canPredictiveBack &&
          TickerMode.valuesOf(context).enabled,
      interceptPopScope: true,
      onBack: () {
        PtiloNestedBackScope.consume(context);
        if (c.autocompleteTagSuggestions.isNotEmpty ||
            c.autocompleteSuggestions.isNotEmpty) {
          c.clearAutocomplete();
          setState(() {});
        } else if (!_isLocalTab && showResultsMode && !isExternalSource) {
          setState(() => _showSearchResults = false);
        }
      },
      child: VenireTopEdgeRefresh(
        onRefresh: refreshSearchPage,
        child: CustomScrollView(
          key: const ValueKey('ptilo_search_page'),
          restorationId: 'search_scroll',
          slivers: [
            SliverPadding(
              padding: EdgeInsets.fromLTRB(
                horizontalPad,
                isCompact ? 10 : 16,
                horizontalPad,
                10,
              ),
              sliver: SliverToBoxAdapter(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    if (isCompact &&
                        !widget.isFloatingWindow &&
                        hasBrandHost &&
                        store != null) ...[
                      PtiloTopBarPageHost<int>(
                        pageId: PtiloTopBarPageIds.search,
                        settingsStore: store,
                        pageTitle: t.ptilo.search,
                        brandTitle: t.ptilo.search,
                        showBrandBar: true,
                        showControlRow: false,
                        showBackButton: widget.showBackButton,
                        onBack: widget.onBack,
                        topBarBubble: widget.topBarBubble,
                        onSync: widget.onSync,
                        onOpenSettings: widget.onOpenSettings,
                        onSubmitSearch: _searchWithTerm,
                        onOpenQuickReview: widget.onOpenQuickReview,
                        onRefresh: () => refreshSearchPage(),
                        tabs: searchPreviewTabs,
                        pageActionSpecs: searchActionSpecs,
                      ),
                      const SizedBox(height: 8),
                    ],
                    if (!isCompact &&
                        !widget.isFloatingWindow &&
                        (_isLocalTab || (isExternalSource && showResultsMode)))
                      Row(
                        children: [
                          pageTitle,
                          const SizedBox(width: 16),
                          Expanded(child: topTabs),
                        ],
                      )
                    else ...[
                      if (!isCompact && !widget.isFloatingWindow) ...[
                        pageTitle,
                        const SizedBox(height: 8),
                      ],
                      topTabs,
                    ],
                    if (!_isLocalTab &&
                        !isExternalSource &&
                        !(isCompact && showResultsMode)) ...[
                      const SizedBox(height: 10),
                      PtiloSearchSourceScopeStrip(
                        controller: c,
                        onOpenLocalPools: () =>
                            showSharedLocalCollectionPoolSheet(context, c),
                        onOpenVisibilitySettings: () =>
                            _openVisibilityDialog(context, c),
                        onOpenTagWorkspace: () => showPtiloTagWorkspaceDialog(
                          context,
                          c,
                          onSearchTag: _searchWithTerm,
                        ),
                        onOpenSubscriptions: () =>
                            showPtiloSubscriptionCenterDialog(context, c),
                      ),
                    ],
                    if (showResultsMode) ...[
                      const SizedBox(height: 10),
                      if (isExternalSource) ...[
                        buildSearchBarWidget(showChipTray: false),
                        if (_searchType.supportsTagChips &&
                            chips.length > 1) ...[
                          const SizedBox(height: 6),
                          SingleChildScrollView(
                            scrollDirection: Axis.horizontal,
                            child: Row(
                              spacing: 6,
                              children: [
                                for (final chip in chips)
                                  InputChip(
                                    label: Text(chip),
                                    deleteIcon: Icon(
                                      Icons.close_rounded,
                                      key: ValueKey('ptilo_remove_term_$chip'),
                                    ),
                                    onDeleted: () =>
                                        handleRemoveSearchChip(chip),
                                  ),
                              ],
                            ),
                          ),
                        ],
                      ] else if (isCompact) ...[
                        buildSearchBarWidget(showChipTray: false),
                        const SizedBox(height: 8),
                        PtiloSearchCompactContextStrip(
                          controller: c,
                          searchMode: _searchMode,
                          onSelectSearchMode: _selectSearchMode,
                          activeFilterCount: activeFilters,
                          onCycleLayout: () => _cycleSearchLayout(c),
                          onOpenLayoutPopover: (anchorOf) =>
                              _openLayoutDensityPopover(context, anchorOf),
                          searchChips: _searchType.supportsTagChips
                              ? chips
                              : const <String>[],
                          onRemoveSearchChip: handleRemoveSearchChip,
                          onOpenFilter: () => _openFilterSheet(context, c),
                          onOpenLocalPools: () =>
                              showSharedLocalCollectionPoolSheet(context, c),
                          onOpenVisibilitySettings: () =>
                              _openVisibilityDialog(context, c),
                          onOpenTagWorkspace: () => showPtiloTagWorkspaceDialog(
                            context,
                            c,
                            onSearchTag: _searchWithTerm,
                          ),
                          onOpenSubscriptions: () =>
                              showPtiloSubscriptionCenterDialog(context, c),
                          onBackToBoard: () =>
                              setState(() => _showSearchResults = false),
                          onSavePreset: savePresetCallback(),
                          showArtistScope: _searchMode == 0,
                        ),
                        if (_searchMode == 0 &&
                            (results.isNotEmpty ||
                                c.searchRefineFilter.isActive)) ...[
                          const SizedBox(height: 6),
                          Wrap(
                            spacing: 6,
                            runSpacing: 6,
                            crossAxisAlignment: WrapCrossAlignment.center,
                            children: [
                              PtiloCollectionFilterButton(
                                controller: c,
                                scopeKey: 'search_refine',
                                title: '结果内二次筛选',
                                subtitle: '共享搜索筛选全部能力，在当前结果集内即时过滤且不重发请求',
                                totalCount: results.length,
                                label: '结果内筛选',
                              ),
                              if (c.searchRefineFilter.isActive)
                                PtiloCollectionActiveFilterChips(
                                  controller: c,
                                  scopeKey: 'search_refine',
                                ),
                            ],
                          ),
                        ],
                      ] else ...[
                        Row(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            PtiloSearchModeTabs(
                              selectedMode: _searchMode,
                              onSelectMode: _selectSearchMode,
                            ),
                            const SizedBox(width: 10),
                            Expanded(
                              child: buildSearchBarWidget(showChipTray: false),
                            ),
                            if (_searchMode == 0) ...[
                              const SizedBox(width: 10),
                              SizedBox(
                                height: 44,
                                child: FilledButton.tonalIcon(
                                  key: const ValueKey(
                                    'ptilo_search_filter_sheet_btn',
                                  ),
                                  onPressed: () => _openFilterSheet(context, c),
                                  style: FilledButton.styleFrom(
                                    shape: const StadiumBorder(),
                                    backgroundColor: activeFilters > 0
                                        ? scheme.primaryContainer
                                        : null,
                                    foregroundColor: activeFilters > 0
                                        ? scheme.onPrimaryContainer
                                        : null,
                                  ),
                                  icon: const GlyphIcon(
                                    AppGlyphs.sliders,
                                    size: 16,
                                  ),
                                  label: Text(
                                    activeFilters > 0
                                        ? '全部筛选 ($activeFilters)'
                                        : '全部筛选',
                                  ),
                                ),
                              ),
                            ],
                            if (_searchMode == 0) ...[
                              const SizedBox(width: 8),
                              PtiloSearchLayoutToggleButton(
                                layoutMode: c.layoutModeFor('search'),
                                onCycleLayout: () => _cycleSearchLayout(c),
                                onOpenLayoutPopover: (anchorOf) =>
                                    _openLayoutDensityPopover(
                                      context,
                                      anchorOf,
                                    ),
                              ),
                            ],
                          ],
                        ),
                        if (_searchMode == 0 &&
                            c.searchArtistFilters.isNotEmpty) ...[
                          const SizedBox(height: 8),
                          PtiloSearchArtistScopeBar(controller: c),
                        ],
                        const SizedBox(height: 8),
                        PtiloSearchChipTrayRow(
                          chips: _searchType.supportsTagChips
                              ? chips
                              : const [],
                          onRemoveChip: handleRemoveSearchChip,
                          onSavePreset: savePresetCallback(),
                          resultTitle: t.ptilo.search_results_results_length(
                            ph1: activeResultCount,
                          ),
                          leadingChips: [
                            if (_searchMode == 0 && activeFilters > 0)
                              PtiloActiveFilterChipsBar(
                                controller: c,
                                onOpenFilter: () =>
                                    _openFilterSheet(context, c),
                              ),
                            if (_searchMode == 0 && results.isNotEmpty)
                              PtiloCollectionFilterButton(
                                controller: c,
                                scopeKey: 'search_refine',
                                title: '结果内二次筛选',
                                subtitle: '共享搜索筛选全部能力，在当前结果集内即时过滤且不重发请求',
                                totalCount: results.length,
                                label: '结果内筛选',
                              ),
                            if (_searchMode == 0 &&
                                c.searchRefineFilter.isActive)
                              PtiloCollectionActiveFilterChips(
                                controller: c,
                                scopeKey: 'search_refine',
                              ),
                            if (c.searchQuery.trim().isNotEmpty)
                              VenireSelectablePill(
                                key: const ValueKey(
                                  'ptilo_pixiv_search_open_browser_btn',
                                ),
                                selected: false,
                                icon: Icons.open_in_new_rounded,
                                label: '在浏览器打开',
                                onTap: () => c.openTagInBrowser(c.searchQuery),
                              ),
                          ],
                          quickReviewLabel: t.ptilo.quick_review,
                          onQuickReview:
                              _searchMode == 0 &&
                                  results.isNotEmpty &&
                                  !c.loadingSearch
                              ? () => openPtiloScopedQuickReview(
                                  context,
                                  controller: c,
                                  works: results,
                                  title: c.searchQuery.isEmpty
                                      ? t.ptilo.quick_review
                                      : c.searchQuery,
                                  onOpenDetail: widget.onOpenDetail,
                                )
                              : null,
                          handoffLabel: t.ptilo.reader_handoff_search,
                          onHandoff:
                              _searchMode == 0 &&
                                  results.isNotEmpty &&
                                  !c.loadingSearch &&
                                  widget.onHandoffWorks != null
                              ? () => widget.onHandoffWorks!(
                                  PtiloReaderWorks(
                                    title: c.searchQuery,
                                    items: results,
                                    cursor: c.searchNextCursor,
                                    loadPage: c.captureReaderSearchPages(),
                                  ),
                                )
                              : null,
                        ),
                      ],
                    ],
                  ],
                ),
              ),
            ),
            if (_isLocalTab)
              SliverPadding(
                padding: EdgeInsets.fromLTRB(
                  horizontalPad,
                  0,
                  horizontalPad,
                  96,
                ),
                sliver: SliverToBoxAdapter(
                  child: PtiloSearchLocalTabContent(
                    controller: c,
                    onGoToSearch: () => setState(() => _isLocalTab = false),
                    onOpenDetail: widget.onOpenDetail,
                    onOpenArtist: widget.onOpenArtist,
                    onApplyPreset: (preset) {
                      c.applySearchPreset(preset);
                      _queryController.text = preset.query;
                      setState(() {
                        _isLocalTab = false;
                        _showSearchResults = true;
                      });
                    },
                  ),
                ),
              )
            else if (!showResultsMode)
              SliverPadding(
                padding: EdgeInsets.fromLTRB(
                  horizontalPad,
                  0,
                  horizontalPad,
                  96,
                ),
                sliver: SliverToBoxAdapter(
                  child: PtiloSearchSuperBoard(
                    settingsStore: widget.settingsStore,
                    isCompact: isCompact,
                    isEditing: _isEditingBoard,
                    onToggleEditing: () =>
                        setState(() => _isEditingBoard = !_isEditingBoard),
                    hiddenIds: const <String>{},
                    buildCard: (widgetId) => switch (widgetId) {
                      'search_bar' => PtiloSearchBarWidgetCard(
                        controller: c,
                        queryTextController: _queryController,
                        searchType: _searchType,
                        searchMode: _searchMode,
                        isCompact: isCompact,
                        chips: chips,
                        smartSuggestions: smartSuggestions,
                        activeFilterCount: activeFilters,
                        onSearchTypeChange: (next) =>
                            setState(() => _searchType = next),
                        onSearchModeChange: _selectSearchMode,
                        onDraftChanged: (val) {
                          c.setSearchDraft(val);
                          c.fetchAutocomplete(val);
                          setState(() {});
                        },
                        onClear: () {
                          _queryController.clear();
                          c.clearAutocomplete();
                          c.setSearchDraft('');
                          setState(() {});
                        },
                        onSubmit: () => _submitSearch(_queryController.text),
                        onRemoveChip: handleRemoveSearchChip,
                        onSelectAutocomplete: _selectAutocompleteTag,
                        onAppendAutocomplete: handleAppendAutocomplete,
                        onSelectSmartSuggestion: handleSmartSuggestion,
                        onOpenFilter: () => _openFilterSheet(context, c),
                        onSavePreset: savePresetCallback(),
                        isEditing: _isEditingBoard,
                      ),
                      'search_preset_bar' => PtiloSearchPresetWidgetCard(
                        controller: c,
                        isCompact: isCompact,
                        canOverwrite: canSavePreset,
                        onApplyPreset: (preset) {
                          c.applySearchPreset(preset);
                          _queryController.text = preset.query;
                          setState(() => _showSearchResults = true);
                        },
                        isEditing: _isEditingBoard,
                      ),
                      'search_history_pinned' => PtiloSearchHistoryWidgetCard(
                        controller: c,
                        isCompact: isCompact,
                        onSearchTerm: _searchWithTerm,
                        onOpenVisibilitySettings: () =>
                            _openVisibilityDialog(context, c),
                        isEditing: _isEditingBoard,
                      ),
                      'search_favorite_tags' =>
                        PtiloSearchFavoriteTagsWidgetCard(
                          tags: c.favoriteTags.toList(growable: false),
                          onSearchTag: _searchWithTerm,
                          isEditing: _isEditingBoard,
                        ),
                      _ => PtiloSearchTrendingTagsWidgetCard(
                        controller: c,
                        isCompact: isCompact,
                        onSearchTag: _searchWithTerm,
                        isEditing: _isEditingBoard,
                      ),
                    },
                  ),
                ),
              )
            else if (!isExternalSource)
              ..._pixivResultSlivers(
                context: context,
                view: widget,
                horizontalPad: horizontalPad,
                searchMode: _searchMode,
                isCompact: isCompact,
                activeResultCount: activeResultCount,
                activeNextCursor: activeNextCursor,
                results: results,
                selectSearchMode: _selectSearchMode,
                searchWithTerm: _searchWithTerm,
                backToBoard: () => setState(() => _showSearchResults = false),
                handleOpenArtist: handleOpenArtist,
              )
            else
              ...buildPtiloSearchExternalSlivers(
                context: context,
                controller: c,
                horizontalPad: horizontalPad,
                onSavePreset: savePresetCallback(),
                onOpenSourceTools: () => VenireAdaptiveSheet.show<void>(
                  context: context,
                  title: siteStrings(context).sourceTools,
                  detents: const [0.58, 0.9],
                  fitsContent: true,
                  builder: (sheetContext, scrollController) =>
                      PtiloSearchSourceScopeSheet(
                        controller: c,
                        sheetContext: sheetContext,
                        scrollController: scrollController,
                        hasExternal: c.inheritedExternalSources.isNotEmpty,
                        showMediaFilter: true,
                        onOpenLocalPools: () =>
                            showSharedLocalCollectionPoolSheet(context, c),
                        onOpenVisibilitySettings: () =>
                            _openVisibilityDialog(context, c),
                        onOpenTagWorkspace: () => showPtiloTagWorkspaceDialog(
                          context,
                          c,
                          onSearchTag: _searchWithTerm,
                        ),
                        onOpenSubscriptions: () =>
                            showPtiloSubscriptionCenterDialog(context, c),
                      ),
                ),
                booruFeedMode: _booruFeedMode,
                onSelectBooruFeedMode: (m) {
                  setState(() => _booruFeedMode = m);
                  c.setExternalFeedMode(m);
                },
                onQuickReview: c.activeExternalWorks.isEmpty || c.loadingSearch
                    ? null
                    : () => openPtiloScopedQuickReview(
                        context,
                        controller: c,
                        works: [
                          for (final w in c.activeExternalWorks)
                            c.externalWorkToArtworkItem(w),
                        ],
                        title: c.searchQuery.isEmpty
                            ? c.activeSearchSourceId
                            : c.searchQuery,
                        onOpenDetail: widget.onOpenDetail,
                      ),
                onOpenLayoutPopover: (anchorOf) =>
                    _openLayoutDensityPopover(context, anchorOf),
                onHandoffResults:
                    c.activeExternalWorks.isEmpty ||
                        c.loadingSearch ||
                        widget.onHandoffWorks == null
                    ? null
                    : () => widget.onHandoffWorks!(
                        PtiloReaderWorks(
                          title: c.searchQuery.isEmpty
                              ? c.activeSearchSourceId
                              : c.searchQuery,
                          items: c.activeExternalWorks.map(
                            c.externalWorkToArtworkItem,
                          ),
                          cursor: c.activeExternalHasNextPage
                              ? '${c.activeExternalPage}'
                              : null,
                          loadPage: c.captureExternalReaderSearchPages(),
                        ),
                      ),
                onOpenDetail: widget.onOpenDetail,
                onOpenArtist: widget.onOpenArtist,
              ),
            if (showResultsMode &&
                !isExternalSource &&
                activeNextCursor != null)
              SliverPadding(
                padding: EdgeInsets.fromLTRB(
                  horizontalPad,
                  16,
                  horizontalPad,
                  96,
                ),
                sliver: SliverToBoxAdapter(
                  child: Center(
                    child: FilledButton.tonal(
                      onPressed: c.loadingSearch
                          ? null
                          : () => c.executeRemoteSearch(
                              refresh: false,
                              mode: _searchMode,
                            ),
                      child: const Text('加载更多搜索结果'),
                    ),
                  ),
                ),
              ),
          ],
        ),
      ),
    );
  }
}
