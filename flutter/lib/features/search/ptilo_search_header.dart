part of 'ptilo_search_view.dart';

mixin _SearchHeader on _SearchInteraction {
  ({
    List<PtiloHeaderActionSpec> searchActionSpecs,
    List<PtiloHeaderTabOption<int>> searchPreviewTabs,
    Widget pageTitle,
    bool isCompactResultsMode,
    Widget? resultsMoreMenu,
    Widget topTabs,
  })
  _buildSearchHeader(
    BuildContext context, {
    required bool isCompact,
    required bool hasBrandHost,
    required bool isExternalSource,
    required bool showResultsMode,
    required int activeResultCount,
    required int activeFilters,
    required List<PtiloArtworkItem> results,
    required Future<void> Function() refreshSearchPage,
    required VoidCallback? Function() savePresetCallback,
  }) {
    final c = widget.controller;
    final store = widget.settingsStore;
    final headerConfig = store != null
        ? loadPtiloTopBarCustomization(store)
              .resolveForPage(PtiloTopBarPageIds.search)
        : null;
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
          defaultPlacement: PtiloHeaderItemPlacement.overflow,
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
      if (showResultsMode && !isExternalSource) ...[
        PtiloHeaderActionSpec(
          id: 'searchBoard',
          key: const ValueKey('ptilo_search_back_to_board'),
          label: siteStrings(context).searchBoard,
          icon: const Icon(Icons.dashboard_outlined, size: 18),
          defaultPlacement: PtiloHeaderItemPlacement.overflow,
          onPressed: () {
            c.clearAutocomplete();
            setState(() => _showSearchResults = false);
          },
        ),
        if (c.searchQuery.trim().isNotEmpty)
          PtiloHeaderActionSpec(
            id: 'openBrowser',
            key: const ValueKey('ptilo_pixiv_search_open_browser_btn'),
            label: siteStrings(context).openBrowser,
            icon: const Icon(Icons.open_in_new_rounded, size: 18),
            defaultPlacement: PtiloHeaderItemPlacement.overflow,
            onPressed: () => c.openTagInBrowser(c.searchQuery),
          ),
      ],
      if (!_isLocalTab && (!showResultsMode || !isExternalSource))
        PtiloHeaderActionSpec(
          id: 'filter',
          key: const ValueKey('ptilo_search_filter_header_action_btn'),
          label: activeFilters > 0 ? '筛选 ($activeFilters)' : '筛选',
          icon: const GlyphIcon(AppGlyphs.sliders, size: 18),
          selected: activeFilters > 0,
          defaultPlacement: PtiloHeaderItemPlacement.visible,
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
      if (showResultsMode && !isExternalSource)
        ..._feedNav.buildHeaderActions(
          context,
          itemCount: results.length,
          onLoadMore: c.searchNextCursor != null
              ? () => c.executeRemoteSearch(refresh: false, mode: _searchMode)
              : null,
          defaultResumePlacement: PtiloHeaderItemPlacement.overflow,
          defaultJumpPlacement: PtiloHeaderItemPlacement.overflow,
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
            const PtiloPageBadge(PtiloTopBarPageIds.search),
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
    final isCompactResultsMode =
        showResultsMode &&
        !_isLocalTab &&
        (isCompact || widget.isFloatingWindow);
    final resultsMoreMenu = showResultsMode
        ? VenireMoreMenuButton(
            key: const ValueKey('ptilo_search_results_more_btn'),
            tooltip: siteStrings(context).moreActions,
            icon: Icons.more_horiz_rounded,
            size: 32,
            itemsBuilder: (_) {
              final s = siteStrings(context);
              final savePreset = savePresetCallback();
              final canRead =
                  !isExternalSource &&
                  _searchMode == 0 &&
                  activeResultCount > 0 &&
                  !c.loadingSearch;
              final toolSpecs = buildPtiloSearchToolActionSpecs(
                context: context,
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
              );
              return [
                if (savePreset != null)
                  VenireMoreMenuItem(
                    key: const ValueKey('ptilo_search_save_preset_chip'),
                    sectionTitle: '结果操作',
                    icon: Icons.bookmark_add_outlined,
                    label: s.savePreset,
                    onPressed: savePreset,
                  ),
                if (canRead)
                  VenireMoreMenuItem(
                    key: const ValueKey('ptilo_search_quick_review_btn'),
                    sectionTitle: savePreset == null ? '结果操作' : null,
                    icon: Icons.slideshow_rounded,
                    label: t.ptilo.quick_review,
                    onPressed: () => openPtiloScopedQuickReview(
                      context,
                      controller: c,
                      works: results,
                      title: c.searchQuery.isEmpty
                          ? t.ptilo.quick_review
                          : c.searchQuery,
                      onOpenDetail: widget.onOpenDetail,
                    ),
                  ),
                if (canRead && widget.onHandoffWorks != null)
                  VenireMoreMenuItem(
                    key: const ValueKey('ptilo_search_handoff_rossi'),
                    icon: Icons.menu_book_rounded,
                    label: t.ptilo.reader_handoff_search,
                    onPressed: () => widget.onHandoffWorks!(
                      PtiloReaderWorks(
                        title: c.searchQuery,
                        items: results,
                        cursor: c.searchNextCursor,
                        loadPage: c.captureReaderSearchPages(),
                      ),
                    ),
                  ),
                VenireMoreMenuItem(
                  key: const ValueKey('ptilo_search_save_bubble_btn'),
                  icon: isSavedInBubble
                      ? Icons.check_circle_outline_rounded
                      : Icons.bubble_chart_outlined,
                  label: isSavedInBubble ? '已在气泡' : '保存到气泡',
                  checked: isSavedInBubble,
                  onPressed: () =>
                      _saveCurrentSearchToBubble(context, c, activeResultCount),
                ),
                if (!isExternalSource)
                  VenireMoreMenuItem(
                    key: const ValueKey('ptilo_search_back_to_board'),
                    sectionTitle: '视图与导航',
                    dividerBefore: true,
                    icon: Icons.dashboard_outlined,
                    label: s.searchBoard,
                    onPressed: () {
                      c.clearAutocomplete();
                      setState(() => _showSearchResults = false);
                    },
                  ),
                VenireMoreMenuItem(
                  key: const ValueKey('ptilo_search_switch_local_tab'),
                  sectionTitle: isExternalSource ? '视图与导航' : null,
                  dividerBefore: isExternalSource,
                  icon: Icons.view_agenda_outlined,
                  label: '本地热度榜',
                  onPressed: () {
                    c.clearAutocomplete();
                    setState(() {
                      _isLocalTab = true;
                      _isEditingBoard = false;
                    });
                    if (c.searchPresets.isNotEmpty) {
                      final targetId =
                          c.activeSearchPresetId ?? c.searchPresets.first.id;
                      c.loadLocalRankingForPreset(targetId);
                    }
                  },
                ),
                if (!isExternalSource && c.searchQuery.trim().isNotEmpty)
                  VenireMoreMenuItem(
                    key: const ValueKey('ptilo_pixiv_search_open_browser_btn'),
                    icon: Icons.open_in_new_rounded,
                    label: s.openBrowser,
                    onPressed: () => c.openTagInBrowser(c.searchQuery),
                  ),
                VenireMoreMenuItem(
                  icon: Icons.refresh_rounded,
                  label: t.ptilo.refresh,
                  onPressed: () => refreshSearchPage(),
                ),
                for (var i = 0; i < toolSpecs.length; i++)
                  VenireMoreMenuItem(
                    key: toolSpecs[i].key,
                    sectionTitle: i == 0 ? '工具' : null,
                    dividerBefore: i == 0,
                    icon: switch (toolSpecs[i].id) {
                      'webMediaBrowser' => Icons.language_rounded,
                      'artists' => Icons.person_outline_rounded,
                      'localPools' => Icons.inventory_2_outlined,
                      'sourceVisibility' => Icons.visibility_outlined,
                      'tagWorkspace' => Icons.sell_outlined,
                      'subscriptions' => Icons.notifications_outlined,
                      _ => Icons.tune_rounded,
                    },
                    label: toolSpecs[i].label,
                    onPressed: toolSpecs[i].onPressed,
                  ),
                if (openSearchCustomizer != null)
                  VenireMoreMenuItem(
                    icon: Icons.tune_rounded,
                    label: '自定义顶部功能区',
                    onPressed: openSearchCustomizer,
                  ),
              ];
            },
          )
        : null;
    final actions =
        headerConfig != null ||
            _isLocalTab ||
            (showResultsMode && !isExternalSource)
        ? searchActionSpecs
        : searchActionSpecs.where((a) => a.id == 'webMediaBrowser').toList();
    // The workspace handle owns the window controls. Main tabs may already
    // expose the pop-out command in their configurable action group.
    final hosted =
        WorkspaceStageScope.maybeOf(context)?.hostsWindowActions ?? false;
    final showBubbleActions = hasFloatingWindowControls
        ? !hosted && !widget.isFloatingWindow
        : effectivePopOut != null &&
              !actions.any((a) => a.id == 'popOutBubble');
    final topTabs = PtiloSearchTopTabsRow(
      isLocalTab: _isLocalTab,
      isCompact: isCompact,
      showResultsMode: showResultsMode,
      isExternalSource: isExternalSource,
      loadingSearch: c.loadingSearch,
      headerConfig: headerConfig,
      translateAction: PtiloDetailTranslateAction(
        size: isCompact && showResultsMode
            ? ConnectedButtonSize.xs
            : ConnectedButtonSize.s,
        height: isCompact && showResultsMode
            ? kPtiloCompactConnectedTabHeight
            : kPtiloConnectedTabHeight,
      ),
      actionSpecs: actions,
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
      bubbleActions: !showBubbleActions
          ? null
          : PtiloSpecialPanelBubbleActions(
              onPopOutToBubble: effectivePopOut,
              onMinimizeBubble: widget.onMinimizeBubble,
              onCloseBubble: widget.onCloseBubble,
              onToggleFloating: widget.onToggleFloating,
              isFloating: widget.isFloatingWindow,
            ),
    );

    return (
      searchActionSpecs: searchActionSpecs,
      searchPreviewTabs: searchPreviewTabs,
      pageTitle: pageTitle,
      isCompactResultsMode: isCompactResultsMode,
      resultsMoreMenu: resultsMoreMenu,
      topTabs: topTabs,
    );
  }
}
