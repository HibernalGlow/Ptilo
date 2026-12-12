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

/// 1:1 复刻原版 `PtiloSearchPage.kt`（顶部「搜索 / 本地」连接式胶囊 Tab + 图源作用域条 +
/// 5 枚小组件看板 + 6 模式单行 Pill 搜索条 + 结果瀑布流 / Prisma 多源继承 + 本地标签池）。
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

class _PtiloSearchViewState extends State<PtiloSearchView> {
  late final TextEditingController _queryController;
  final TextEditingController _poolSeedController = TextEditingController();

  bool _isLocalTab = false;
  bool _showSearchResults = false;
  bool _isEditingBoard = false;
  int _searchMode = 0; // 0: 插画, 1: 画师, 2: 小说
  int _booruFeedMode = 0; // 0: 最新, 1: 今日热门, 2: 本周热门, 3: 本月热门
  PtiloSearchType _searchType = PtiloSearchType.smart;

  @override
  void initState() {
    super.initState();
    _isLocalTab = widget.initialLocalTab;
    _queryController = TextEditingController(
      text: widget.controller.searchQuery,
    );
    _showSearchResults = widget.controller.searchQuery.trim().isNotEmpty;
  }

  @override
  void didUpdateWidget(covariant PtiloSearchView oldWidget) {
    super.didUpdateWidget(oldWidget);
    // 输入法组合态（拼音未上屏）期间不回写，否则会清掉 composing 区间与光标。
    final current = _queryController.value;
    final external = widget.controller.searchQuery;
    if (current.composing.isValid) return;
    if (external != current.text && external.isNotEmpty) {
      _queryController.value = TextEditingValue(
        text: external,
        selection: TextSelection.collapsed(offset: external.length),
      );
      _showSearchResults = true;
    }
  }

  @override
  void dispose() {
    _queryController.dispose();
    _poolSeedController.dispose();
    super.dispose();
  }

  int _activeFilterCount(PtiloWorkspaceController c) =>
      c.activeSearchFilterCount;

  void _selectSearchMode(int nextMode) {
    if (_searchMode == nextMode) return;
    setState(() => _searchMode = nextMode);
    widget.controller.searchMode = nextMode;
    widget.controller.clearAutocomplete();
    if (_showSearchResults && widget.controller.searchQuery.trim().isNotEmpty) {
      widget.controller.executeRemoteSearch(refresh: true, mode: nextMode);
    }
  }

  void _openSmartTarget(PtiloSearchSmartRouteKind kind, String id) {
    final c = widget.controller;
    switch (kind) {
      case PtiloSearchSmartRouteKind.artist:
        if (widget.onOpenArtist != null) {
          widget.onOpenArtist!('artist:$id', 'UID $id');
        } else {
          c.openArtistBubble('artist:$id', 'UID $id');
        }
      case PtiloSearchSmartRouteKind.artwork:
        final existing = c.knownArtworksPool
            .cast<PtiloArtworkItem?>()
            .firstWhere((a) => a?.id == id, orElse: () => null);
        widget.onOpenDetail(
          existing ??
              PtiloArtworkItem(
                id: id,
                title: 'Pixiv #$id',
                translatedTitle: 'Pixiv #$id',
                artistId: '0',
                artistName: 'Pixiv',
                translatedArtistName: 'Pixiv',
                artistStatus: const ArtistStatusSnapshot(
                  state: ArtistRelationshipState.neutral,
                ),
                width: 900,
                height: 1200,
                pageCount: 1,
                bookmarkCount: 0,
                tags: const [],
                topColor: const Color(0xFF3A4A3A),
                bottomColor: const Color(0xFF1F2B20),
              ),
        );
      case PtiloSearchSmartRouteKind.novel:
        c.openNovelBubble(ptiloNovelPlaceholderArtwork(id));
      case PtiloSearchSmartRouteKind.novelSeries:
        showPtiloNovelSeriesWorkspaceSheet(
          context,
          controller: c,
          seriesTitle: 'Series #$id',
          seriesId: id,
        );
      case PtiloSearchSmartRouteKind.pixivision:
        _searchWithTerm('pixivision:$id');
      case PtiloSearchSmartRouteKind.tag:
        _searchWithTerm(id);
      case PtiloSearchSmartRouteKind.externalUrl:
        VenireToast.show(context, '外部链接：$id');
    }
  }

  Future<void> _submitSearch(String raw) async {
    final q = raw.trim();
    if (_searchType == PtiloSearchType.illustId) {
      final digits = RegExp(r'(\d+)').firstMatch(q)?.group(1);
      if (digits != null) {
        _openSmartTarget(PtiloSearchSmartRouteKind.artwork, digits);
        return;
      }
    } else if (_searchType == PtiloSearchType.artistId) {
      final digits = RegExp(r'(\d+)').firstMatch(q)?.group(1);
      if (digits != null) {
        _openSmartTarget(PtiloSearchSmartRouteKind.artist, digits);
        return;
      }
    } else if (_searchType == PtiloSearchType.novelId) {
      final digits = RegExp(r'(\d+)').firstMatch(q)?.group(1);
      if (digits != null) {
        _openSmartTarget(PtiloSearchSmartRouteKind.novel, digits);
        return;
      }
    } else if (_searchType == PtiloSearchType.smart ||
        _searchType == PtiloSearchType.urlJump) {
      PtiloSearchSmartRoute? route;
      final rustRoute = await widget.controller.client.parseSmartSearchRoute(q);
      if (rustRoute != null && rustRoute.id.isNotEmpty) {
        final kind = switch (rustRoute.kind) {
          'artwork' => PtiloSearchSmartRouteKind.artwork,
          'artist' => PtiloSearchSmartRouteKind.artist,
          'novel' => PtiloSearchSmartRouteKind.novel,
          'novel_series' => PtiloSearchSmartRouteKind.novelSeries,
          'pixivision' => PtiloSearchSmartRouteKind.pixivision,
          'tag' => PtiloSearchSmartRouteKind.tag,
          'external_url' => PtiloSearchSmartRouteKind.externalUrl,
          _ => null,
        };
        if (kind != null) {
          route = PtiloSearchSmartRoute(kind: kind, id: rustRoute.id);
        }
      }
      route ??= PtiloSearchSmartRoute.parse(q);
      if (route != null) {
        if (!mounted) return;
        _openSmartTarget(route.kind, route.id);
        return;
      }
    }

    if (!mounted) return;
    final normalizedQuery = q.replaceFirst(RegExp(r'^#+'), '').trim();
    final effectiveQuery = normalizedQuery.isEmpty ? q : normalizedQuery;
    widget.controller.clearAutocomplete();
    widget.controller.setSearchQuery(effectiveQuery, triggerExternal: false);
    widget.controller.executeRemoteSearch(refresh: true, mode: _searchMode);
    setState(() {
      _isLocalTab = false;
      _showSearchResults = true;
    });
  }

  void _searchWithTerm(String term) {
    final clean = term.trim().replaceFirst(RegExp(r'^#+'), '').trim();
    final effective = clean.isEmpty ? term.trim() : clean;
    _queryController.value = TextEditingValue(
      text: effective,
      selection: TextSelection.collapsed(offset: effective.length),
    );
    _submitSearch(effective);
  }

  void _selectAutocompleteTag(String tag) {
    final raw = _queryController.text;
    final trimmed = raw.trim();
    final cleanTag = tag.trim().replaceFirst(RegExp(r'^#+'), '').trim();
    final effectiveTag = cleanTag.isEmpty ? tag.trim() : cleanTag;
    final hasMultipleTokens =
        trimmed.isNotEmpty &&
        RegExp(r'\s').hasMatch(trimmed) &&
        !RegExp(r'\s$').hasMatch(raw);
    final nextQuery = hasMultipleTokens
        ? '${trimmed.replaceFirst(RegExp(r'\S+$'), '').trimRight()} $effectiveTag'
              .trim()
        : effectiveTag;
    _queryController.value = TextEditingValue(
      text: nextQuery,
      selection: TextSelection.collapsed(offset: nextQuery.length),
    );
    widget.controller.clearAutocomplete();
    _submitSearch(nextQuery);
  }

  void _openFilterSheet(BuildContext context, PtiloWorkspaceController c) {
    final store = widget.settingsStore ?? PtiloSettingsStore(client: c.client);
    showPtiloSearchFilterSheet(
      context,
      store,
      query: _queryController.text.trim().isNotEmpty
          ? _queryController.text.trim()
          : c.searchQuery,
      onApply: () {
        final rawSort = store.stringValue('search.sort', c.searchSort);
        final mappedSort = switch (rawSort) {
          'popular_male' => 'popular_male_desc',
          'popular_female' => 'popular_female_desc',
          'preview' => 'popular_preview',
          _ => rawSort,
        };
        final aiMode = store.stringValue('search.aiMode', 'ALL');
        final r18Mode = store.stringValue('search.r18Mode', 'ALL');
        final workType = store.stringValue('search.workType', 'illust_ugoira');
        final minBmRaw = store.stringValue('search.minBookmarks', 'none');
        final mediaLens = switch (workType) {
          'illust' => PtiloMediaLens.illust,
          'ugoira' => PtiloMediaLens.ugoira,
          'manga' => PtiloMediaLens.manga,
          _ => PtiloMediaLens.all,
        };
        c.searchSort = mappedSort;
        c.searchUsersThreshold = store.stringValue(
          'search.usersThreshold',
          'none',
        );
        c.searchMinBookmarks = int.tryParse(minBmRaw);
        c.searchTimeRange = store.stringValue('search.timeRange', 'all');
        c.searchRatioPattern = store.stringValue('search.aspect', 'all');
        c.searchResolutionBucket = store.stringValue(
          'search.resolution',
          'all',
        );
        c.searchHideAi = aiMode == 'EXCLUDE_AI';
        c.searchHideR18 = r18Mode == 'SAFE';
        c.searchHideBookmarked = store.boolValue(
          'search.hideBookmarked',
          false,
        );
        c.searchApplyMutes = store.boolValue('search.applyMutes', true);
        c.searchMediaType = mediaLens;
        _submitSearch(_queryController.text);
      },
    );
  }

  void _openVisibilityDialog(BuildContext context, PtiloWorkspaceController c) {
    final store = widget.settingsStore ?? PtiloSettingsStore(client: c.client);
    showSearchProviderVisibilityDialog(context, store, [
      'pixiv',
      'all_prisma',
      for (final s in c.inheritedExternalSources) s.descriptor.id,
    ]);
  }

  void _openLayoutDensityPopover(
    BuildContext context,
    Rect? Function() anchorOf,
  ) {
    final store =
        widget.settingsStore ??
        PtiloCardSettingsScope.storeOf(context) ??
        PtiloSettingsStore(client: widget.controller.client);
    showPtiloFeedDensityPopover(
      context: context,
      anchorOf: anchorOf,
      controller: widget.controller,
      store: store,
      destination: 'search',
    );
  }

  void _cycleSearchLayout(PtiloWorkspaceController c) {
    c.setLayoutModeFor('search', c.layoutModeFor('search').nextSelectable);
  }

  String _pinnedSearchWorkspaceId(PtiloWorkspaceController c) {
    final q = _queryController.text.trim().isNotEmpty
        ? _queryController.text.trim()
        : c.searchQuery.trim();
    return 'search_pin:${c.activeSearchSourceId}:$_searchMode:$q';
  }

  void _saveCurrentSearchToBubble(
    BuildContext context,
    PtiloWorkspaceController c,
    int activeResultCount,
  ) {
    final q = _queryController.text.trim().isNotEmpty
        ? _queryController.text.trim()
        : c.searchQuery.trim();
    final label = q.isNotEmpty ? q : c.activeSearchSourceId;
    final workspaceId = _pinnedSearchWorkspaceId(c);
    final alreadyPinned = c.bubbles.workspaces.any(
      (w) => w.workspaceId == workspaceId,
    );
    final thumb = _searchMode == 2
        ? c.searchResultNovels.firstOrNull?.previewUrl
        : c.searchResultArtworks.firstOrNull?.cardThumbnailUrl;
    c.bubbles.openCustomWorkspace(
      workspaceId: workspaceId,
      displayTitle: label,
      kind: WorkspaceBubbleKind.custom,
      customKind: 'search_query',
      avatarUrl: thumb,
      itemCount: activeResultCount,
      pinnedAsBubble: true,
      focus: false,
      preferredWindowMode: WorkspaceWindowMode.floating,
      metadata: {
        'query': q,
        'sourceId': c.activeSearchSourceId,
        'mode': '$_searchMode',
      },
    );
    VenireToast.show(
      context,
      alreadyPinned ? '已更新气泡：$label' : '已保存到气泡栏：$label',
      tone: VenireTone.success,
    );
  }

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
    final results = c.searchResultArtworks;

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

    final activeResultCount = switch (_searchMode) {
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
          icon: VenireAutoGlyphIcon.fromIconData(isSavedInBubble
                ? Icons.check_circle_outline_rounded
                : Icons.bubble_chart_outlined, size: 18),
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
      if (!_isLocalTab)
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
                    ] else if (!isCompact && !widget.isFloatingWindow) ...[
                      Align(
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
                      ),
                      const SizedBox(height: 8),
                    ],
                    PtiloSearchTopTabsRow(
                      isLocalTab: _isLocalTab,
                      isCompact: isCompact,
                      showResultsMode: showResultsMode,
                      isExternalSource: isExternalSource,
                      loadingSearch: c.loadingSearch,
                      headerConfig: headerConfig,
                      actionSpecs: headerConfig != null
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
                          final targetId =
                              c.activeSearchPresetId ??
                              c.searchPresets.first.id;
                          c.loadLocalRankingForPreset(targetId);
                        }
                      },
                      isSavedInBubble: isSavedInBubble,
                      onSaveToBubble: () => _saveCurrentSearchToBubble(
                        context,
                        c,
                        activeResultCount,
                      ),
                      bubbleActions:
                          headerConfig != null && !hasFloatingWindowControls
                          ? null
                          : PtiloSpecialPanelBubbleActions(
                              onPopOutToBubble: effectivePopOut,
                              onMinimizeBubble: widget.onMinimizeBubble,
                              onCloseBubble: widget.onCloseBubble,
                              onToggleFloating: widget.onToggleFloating,
                              isFloating: widget.isFloatingWindow,
                            ),
                    ),
                    if (!_isLocalTab && !(isCompact && showResultsMode)) ...[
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
                      if (isCompact) ...[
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
                          onBackToBoard: !isExternalSource
                              ? () => setState(() => _showSearchResults = false)
                              : null,
                          onSavePreset: savePresetCallback(),
                          showArtistScope:
                              !isExternalSource && _searchMode == 0,
                        ),
                        if (!isExternalSource &&
                            _searchMode == 0 &&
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
                            if (!isExternalSource) ...[
                              PtiloSearchModeTabs(
                                selectedMode: _searchMode,
                                onSelectMode: _selectSearchMode,
                              ),
                              const SizedBox(width: 10),
                            ],
                            Expanded(
                              child: buildSearchBarWidget(showChipTray: false),
                            ),
                            if (_searchMode == 0 && !isExternalSource) ...[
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
                                  icon: const GlyphIcon(AppGlyphs.sliders, size: 16),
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
                        if (!isExternalSource &&
                            _searchMode == 0 &&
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
                          resultTitle: isExternalSource
                              ? ''
                              : t.ptilo.search_results_results_length(
                                  ph1: activeResultCount,
                                ),
                          leadingChips: [
                            if (!isExternalSource &&
                                _searchMode == 0 &&
                                activeFilters > 0)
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
                            if (!isExternalSource &&
                                c.searchQuery.trim().isNotEmpty)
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
                              !isExternalSource &&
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
                              !isExternalSource &&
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
                    poolSeedController: _poolSeedController,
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
            else if (!isExternalSource) ...[
              SliverPadding(
                padding: EdgeInsets.fromLTRB(
                  horizontalPad,
                  0,
                  horizontalPad,
                  10,
                ),
                sliver: SliverToBoxAdapter(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      if (c.lastSearchError != null) ...[
                        VenireStatusBanner(
                          key: const ValueKey('ptilo_pixiv_search_error_card'),
                          tone: VenireTone.error,
                          icon: Icons.error_outline_rounded,
                          title: c.lastSearchError!,
                          action: FilledButton.tonal(
                            key: const ValueKey('ptilo_pixiv_search_retry_btn'),
                            onPressed: c.loadingSearch
                                ? null
                                : () => c.executeRemoteSearch(
                                    refresh: true,
                                    mode: _searchMode,
                                  ),
                            child: Text(t.ptilo.retry),
                          ),
                        ),
                        const SizedBox(height: 8),
                      ],
                      if (isCompact)
                        PtiloSearchResultsTitleRow(
                          title: t.ptilo.search_results_results_length(
                            ph1: activeResultCount,
                          ),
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
                  ),
                ),
              ),
              if (_searchMode == 1)
                SliverPadding(
                  padding: EdgeInsets.fromLTRB(
                    horizontalPad,
                    0,
                    horizontalPad,
                    activeNextCursor != null ? 10 : 96,
                  ),
                  sliver: c.loadingSearch && c.remoteSearchUsers.isEmpty
                      ? const SliverToBoxAdapter(
                          child: Padding(
                            padding: EdgeInsets.all(36),
                            child: Center(
                              child: M3EProgressIndicator.circular(),
                            ),
                          ),
                        )
                      : PtiloSearchUserResultsSliver(
                          users: c.remoteSearchUsers,
                          fallbackArtworks: results,
                          controller: c,
                          onOpenArtist: handleOpenArtist,
                          onFilterByArtist: (artistId, artistName) {
                            c.addSearchArtistFilter(artistId, artistName);
                            _selectSearchMode(0);
                          },
                        ),
                )
              else if (_searchMode == 2)
                SliverPadding(
                  padding: EdgeInsets.fromLTRB(
                    horizontalPad,
                    0,
                    horizontalPad,
                    activeNextCursor != null ? 10 : 96,
                  ),
                  sliver: c.loadingSearch && c.searchResultNovels.isEmpty
                      ? const SliverToBoxAdapter(
                          child: Padding(
                            padding: EdgeInsets.all(36),
                            child: Center(
                              child: M3EProgressIndicator.circular(),
                            ),
                          ),
                        )
                      : PtiloSearchNovelResultsSliver(
                          novels: c.searchResultNovels,
                          controller: c,
                          onOpenNovel: (novel) {
                            c.loadNovelContent(novel.id);
                            widget.onOpenDetail(novel);
                          },
                          onSearchTag: _searchWithTerm,
                        ),
                )
              else if (c.loadingSearch && results.isEmpty)
                const SliverToBoxAdapter(
                  child: Padding(
                    padding: EdgeInsets.all(40),
                    child: Center(child: M3EProgressIndicator.circular()),
                  ),
                )
              else if (results.isEmpty && c.lastSearchError == null)
                SliverPadding(
                  padding: EdgeInsets.fromLTRB(
                    horizontalPad,
                    8,
                    horizontalPad,
                    96,
                  ),
                  sliver: SliverToBoxAdapter(
                    child: PtiloSearchEmptyStateCard(
                      onBackToBoard: () =>
                          setState(() => _showSearchResults = false),
                    ),
                  ),
                )
              else ...[
                SliverPadding(
                  padding: EdgeInsets.fromLTRB(
                    horizontalPad,
                    0,
                    horizontalPad,
                    results.isEmpty && activeNextCursor == null ? 96 : 12,
                  ),
                  sliver: SliverLayoutBuilder(
                    builder: (context, constraints) {
                      final layout = c.layoutModeFor('search');
                      final spacing = resolvePtiloGridSpacing(context);
                      Widget buildCard(PtiloArtworkItem art) =>
                          PtiloOverlayArtworkCard(
                            artwork: art,
                            onOpenInBubble: () => c.pinArtworkToBubble(art),
                            client: c.client,
                            sourcePrefix: 'search',
                            bookmarkCue: c.bookmarkCue,
                            bookmarked: c.bookmarkedIds.contains(art.id),
                            isKept: c.keptIds.contains(art.numericId),
                            infoStyle: c.cardInfoStyle,
                            enableMultiCarousel: c.masonryMultiImageCarousel,
                            enableDragFollow: c.cardDragFollow,
                            aspectRatio: computePtiloAspectRatio(
                              width: art.width,
                              height: art.height,
                              mode: layout == PtiloFeedLayoutMode.grid
                                  ? PtiloCardAspectMode.portrait
                                  : c.cardAspectMode,
                            ),
                            favoriteTags: c.favoriteTags,
                            blockedTags: c.mutedTags.toSet(),
                            onOpenDetail: () => widget.onOpenDetail(art),
                            onToggleBookmark: () => c.toggleBookmark(art),
                            onOpenArtist: () =>
                                handleOpenArtist(art.artistId, art.artistName),
                            onQuickDownload: () => c.enqueueDownload(art),
                          );
                      if (layout == PtiloFeedLayoutMode.stream) {
                        return buildPtiloStandardSocialFeedSliver(
                          context,
                          items: results,
                          width: constraints.crossAxisExtent,
                          spacing: spacing,
                          client: c.client,
                          sourcePrefix: 'search',
                          bookmarkCue: c.bookmarkCue,
                          isBookmarked: (art) =>
                              c.bookmarkedIds.contains(art.id),
                          isKept: (art) => c.keptIds.contains(art.numericId),
                          favoriteTags: c.favoriteTags,
                          blockedTags: c.mutedTags.toSet(),
                          onOpenDetail: widget.onOpenDetail,
                          onToggleBookmark: c.toggleBookmark,
                          onOpenArtist: handleOpenArtist,
                          onQuickDownload: c.enqueueDownload,
                          onOpenInBubble: c.pinArtworkToBubble,
                        );
                      }
                      final cols = resolvePtiloWaterfallColumns(
                        context,
                        width: constraints.crossAxisExtent,
                        layoutMode: layout,
                        densityOffset: c.densityOffset,
                      );
                      return PtiloSliverMasonryGrid<PtiloArtworkItem>(
                        items: results,
                        columnCount: cols,
                        mainAxisSpacing: spacing,
                        crossAxisSpacing: spacing,
                        itemBuilder: (context, art, _) => buildCard(art),
                      );
                    },
                  ),
                ),
                if (results.isNotEmpty)
                  SliverPadding(
                    padding: EdgeInsets.fromLTRB(
                      horizontalPad,
                      4,
                      horizontalPad,
                      activeNextCursor != null ? 10 : 96,
                    ),
                    sliver: SliverToBoxAdapter(
                      child: PtiloSearchMatchedArtistsStrip(
                        artworks: results,
                        onOpenArtist: handleOpenArtist,
                      ),
                    ),
                  ),
              ],
            ] else
              ...buildPtiloSearchExternalSlivers(
                context: context,
                controller: c,
                horizontalPad: horizontalPad,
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
