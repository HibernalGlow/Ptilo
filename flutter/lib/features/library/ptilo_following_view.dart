import 'package:flutter/material.dart' hide WidgetSpan;
import 'package:ptilo_bridge/ptilo_bridge.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher.dart';

import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';
import 'package:venire_widget_board/venire_widget_board.dart';
import 'package:venire_widget_grid/venire_widget_grid.dart';

import 'package:ptilo_flutter/core/ptilo_glyph_icons.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/library/ptilo_following_filter_sheet.dart';
import 'package:ptilo_flutter/features/library/ptilo_following_user_rail.dart';
import 'package:ptilo_flutter/features/library/ptilo_recommended_artists_widget.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/discover/ptilo_social_feed_layout.dart';
import 'package:ptilo_flutter/features/discover/ptilo_timeline_feed.dart';
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/features/reader/ptilo_feed_navigation_controls.dart';
import 'package:ptilo_flutter/features/search/ptilo_collection_filter_bar.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_page_badge.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_host.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 1:1 复刻原版 `PtiloFollowingPage.kt`（严格对齐 `07_following.png` 横竖屏双基线）：
/// - 顶栏：四叶草异形点 + `关注动态` 标题 + Connected 媒体透镜组（全部/插画·漫画/小说）+ 快速回顾 `▶` + 刷新 `↻`；
///   窄屏（`< 600dp`）自动将媒体透镜组换至第二行全宽铺排；
/// - 筛选与布局切换栏：左侧合并筛选按钮（`PtiloFollowingFilterButton`，抽屉内含关注范围 / 按画师分组 / 可搜索画师列表），右侧一键切换 `信息流` / `瀑布流`；
/// - 按画师分组社交信息流（`PtiloGroupedArtistSocialCard`）；
/// - 双模式作品流（瀑布流 4 列/2 列 + 社交信息流双列/单列帖子卡）与底部居中 `加载更多插画` 胶囊按钮。
class PtiloFollowingView extends StatefulWidget {
  const PtiloFollowingView({
    super.key,
    required this.controller,
    required this.onOpenDetail,
    required this.onOpenArtist,
    this.settingsStore,
    this.onOpenQuickReview,
    this.onOpenSearch,
    this.onSubmitSearch,
    this.onOpenSettings,
    this.showBackButton = false,
    this.onBack,
    this.onSync,
    this.topBarBubble,
    this.onOpenRecommendedArtists,
    this.onOpenLayoutPopover,
  });

  final PtiloWorkspaceController controller;
  final PtiloSettingsStore? settingsStore;
  final ValueChanged<PtiloArtworkItem> onOpenDetail;
  final void Function(String artistId, String artistName) onOpenArtist;
  final VoidCallback? onOpenQuickReview;
  final VoidCallback? onOpenSearch;
  final ValueChanged<String>? onSubmitSearch;
  final VoidCallback? onOpenSettings;
  final bool showBackButton;
  final VoidCallback? onBack;
  final VoidCallback? onSync;
  final Widget? topBarBubble;
  final VoidCallback? onOpenRecommendedArtists;

  /// 长按 / 右键布局切换按钮时唤出锚定密度面板（与推荐页、发现页同一入口）。
  final void Function([Rect? Function()? anchorOf])? onOpenLayoutPopover;

  @override
  State<PtiloFollowingView> createState() => _PtiloFollowingViewState();
}

class _PtiloFollowingViewState extends State<PtiloFollowingView> {
  String _restrict = 'all'; // all | public | private
  String? _selectedArtistId;
  bool _groupByArtist = false;
  bool _hideBookmarked = false;
  bool _hideAi = false;
  bool _isReordering = false;
  int _shapeShuffleSeed = 0;
  List<PtiloMeWidgetPlacement> _fallbackPlacements = List.of(
    kDefaultFollowingWidgetPlacements,
  );
  PtiloFollowingQuickBarMode _quickBarMode =
      PtiloFollowingQuickBarMode.groupAndArtists;
  late final PtiloFeedNavigationCoordinator _feedNav;
  List<PtiloArtworkItem> _latestItems = const [];

  String _followingMediaKey(PtiloMediaLens lens) => switch (lens) {
    PtiloMediaLens.all => 'all',
    PtiloMediaLens.novel => 'novel',
    _ => 'illust',
  };

  String _followingStreamKey(PtiloMediaLens lens) =>
      'following:$_restrict:${_followingMediaKey(lens)}';

  static const List<WidgetSpan> _followingCycleSpans = [
    WidgetSpan.full4x1,
    WidgetSpan.expanded4x2,
  ];

  List<PtiloMeWidgetPlacement> get _activePlacements {
    final raw = widget.settingsStore?.followingPlacements ?? _fallbackPlacements;
    final visibleCount = raw.where((p) => p.visible).length;
    if (visibleCount != 1) return raw;
    return [
      for (final p in raw)
        if (p.visible &&
            p.id == PtiloFollowingWidgetIds.recommendedArtists &&
            p.span.cols < 4)
          p.copyWith(span: WidgetSpan(cols: 4, rows: p.span.rows))
        else
          p,
    ];
  }

  void _updatePlacements(List<PtiloMeWidgetPlacement> next) {
    final store = widget.settingsStore;
    if (store != null) {
      store.updateFollowingPlacements(next);
    } else {
      setState(() => _fallbackPlacements = List.of(next));
    }
  }

  void _resetPlacements() {
    final store = widget.settingsStore;
    if (store != null) {
      store.resetFollowingPlacements();
    } else {
      setState(
        () => _fallbackPlacements = List.of(kDefaultFollowingWidgetPlacements),
      );
    }
  }

  void _shuffleShapes() {
    final nextSeed = _shapeShuffleSeed + 1;
    setState(() => _shapeShuffleSeed = nextSeed);
    _updatePlacements(
      VenireWidgetBoard.assignUniqueRandomShapes(
        _activePlacements,
        seed: nextSeed,
      ),
    );
  }

  void _setCardVisible(String id, bool visible) {
    final next = _activePlacements
        .map((p) => p.id == id ? p.copyWith(visible: visible) : p)
        .toList(growable: false);
    _updatePlacements(next);
  }

  @override
  void initState() {
    super.initState();
    _feedNav = PtiloFeedNavigationCoordinator(
      workspaceController: widget.controller,
      streamKey: _followingStreamKey(widget.controller.mediaLens),
      fallbackStreamKeys: ['following:$_restrict'],
      settingsStore: widget.settingsStore,
      itemsProvider: () => _latestItems,
      onRequestMore: () async {
        final before = widget.controller.activeFollowingList.length;
        await widget.controller.loadFollowingFeed(refresh: false);
        return widget.controller.activeFollowingList.length > before;
      },
    );
    loadFollowingQuickBarMode(settingsStore: widget.settingsStore)
        .then((saved) {
          if (mounted && saved != _quickBarMode) {
            setState(() => _quickBarMode = saved);
          }
        });
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    _feedNav.syncTickerActive(context);
  }

  @override
  void dispose() {
    _feedNav.dispose();
    super.dispose();
  }

  void _selectRestrict(String next) {
    if (_restrict == next) return;
    setState(() => _restrict = next);
    widget.controller.loadFollowingFeed(refresh: true, restrict: next);
  }

  void _selectQuickBarMode(PtiloFollowingQuickBarMode next) {
    if (_quickBarMode == next &&
        resolveFollowingQuickBarMode(widget.settingsStore, fallback: next) ==
            next) {
      return;
    }
    setState(() => _quickBarMode = next);
    saveFollowingQuickBarMode(next, settingsStore: widget.settingsStore);
  }

  @override
  Widget build(BuildContext context) {
    final store = widget.settingsStore;
    if (store == null) return _buildBody(context);
    return ListenableBuilder(
      listenable: store,
      builder: (context, _) => _buildBody(context),
    );
  }

  Widget _buildBody(BuildContext context) {
    final c = widget.controller;
    final activeQuickBarMode = resolveFollowingQuickBarMode(
      widget.settingsStore,
      fallback: _quickBarMode,
    );
    final scheme = Theme.of(context).colorScheme;
    final allItems = c.activeFollowingList;
    final illustItems = allItems
        .where((a) => a.mediaType != PtiloMediaLens.novel)
        .toList(growable: false);
    final novelItems = allItems
        .where((a) => a.mediaType == PtiloMediaLens.novel)
        .toList(growable: false);
    final lensItems = switch (c.mediaLens) {
      PtiloMediaLens.all => allItems,
      PtiloMediaLens.novel => novelItems,
      _ => illustItems,
    };
    final baseItems = lensItems
        .where((a) {
          if (_selectedArtistId != null && a.artistId != _selectedArtistId) {
            return false;
          }
          if (_hideBookmarked && c.bookmarkedIds.contains(a.id)) return false;
          if (_hideAi && a.isAi) return false;
          return true;
        })
        .toList(growable: false);
    final items = c.filterCollectionWithUnified(
      scope: 'following',
      scopeKey: 'following',
      items: baseItems,
    );
    _latestItems = items;
    _feedNav.sync(
      streamKey: _followingStreamKey(c.mediaLens),
      fallbackStreamKeys: ['following:$_restrict'],
      itemsProvider: () => _latestItems,
      onRequestMore: () async {
        final before = c.activeFollowingList.length;
        await c.loadFollowingFeed(refresh: false);
        return c.activeFollowingList.length > before;
      },
    );

    return LayoutBuilder(
      builder: (context, constraints) {
        final isCompact = VenireViewportScope.isManualOverrideOf(context)
            ? VenireViewportScope.isCompactOf(context)
            : constraints.maxWidth < 600;
        final hPad = isCompact ? 12.0 : 24.0;
        final spacing = isCompact ? 8.0 : 12.0;

        final contentWidth = constraints.maxWidth - hPad * 2;

        final followingActionSpecs = [
          PtiloHeaderActionSpec(
            id: 'quickReview',
            key: const ValueKey('following_open_recall_btn'),
            label: t.ptilo.quick_review,
            tooltip: t.ptilo.review_the_current_following_feed,
            icon: PtiloVectorIcon(PtiloVectorIconData.play, size: 18),
            onPressed: widget.onOpenQuickReview ?? () {},
          ),
          if (widget.onOpenRecommendedArtists != null)
            PtiloHeaderActionSpec(
              id: 'reorder',
              key: const ValueKey('ptilo_following_reorder_btn'),
              label: '定制小组件布局',
              tooltip: '定制小组件布局',
              icon: VenireAutoGlyphIcon.fromIconData(
                _isReordering ? Icons.check_rounded : Icons.edit_outlined,
                size: 18,
              ),
              selected: _isReordering,
              onPressed: () => setState(() => _isReordering = !_isReordering),
            ),
          PtiloHeaderActionSpec(
            id: 'refresh',
            key: const ValueKey('following_refresh_btn'),
            label: t.ptilo.refresh,
            tooltip: t.ptilo.refresh_following_feed,
            enabled: !c.loadingFollowing,
            icon: c.loadingFollowing
                ? const SizedBox(
                    width: 16,
                    height: 16,
                    child: FittedBox(child: M3EProgressIndicator.circular()),
                  )
                : PtiloVectorIcon(PtiloVectorIconData.refresh, size: 18),
            onPressed: c.loadingFollowing
                ? null
                : () => c.loadFollowingFeed(refresh: true),
          ),
          ..._feedNav.buildHeaderActions(
            context,
            itemCount: items.length,
            onLoadMore: () => c.loadFollowingFeed(refresh: false),
            defaultResumePlacement: PtiloHeaderItemPlacement.overflow,
            defaultJumpPlacement: PtiloHeaderItemPlacement.overflow,
          ),
        ];
        final followingTabs = [
          PtiloHeaderTabOption<PtiloMediaLens>(
            key: const ValueKey('following_lens_0'),
            value: PtiloMediaLens.all,
            label: allItems.isNotEmpty
                ? t.ptilo.all_allcount(ph1: allItems.length)
                : t.ptilo.all,
            iconBuilder: (selected) => PtiloGlyphIcon.fromIconData(
              Icons.grid_view_rounded,
              filled: selected,
              animated: true,
              size: 16,
            ),
          ),
          PtiloHeaderTabOption<PtiloMediaLens>(
            key: const ValueKey('following_lens_1'),
            value: PtiloMediaLens.illust,
            label: illustItems.isNotEmpty
                ? t.ptilo.illustrations_manga_illustcount(
                    ph1: illustItems.length,
                  )
                : t.ptilo.illustrations_manga,
            iconBuilder: (selected) => PtiloGlyphIcon.fromIconData(
              Icons.palette_rounded,
              filled: selected,
              animated: true,
              size: 16,
            ),
          ),
          PtiloHeaderTabOption<PtiloMediaLens>(
            key: const ValueKey('following_lens_2'),
            value: PtiloMediaLens.novel,
            label: novelItems.isNotEmpty
                ? t.ptilo.novels_novelcount(ph1: novelItems.length)
                : t.ptilo.novel,
            iconBuilder: (selected) => PtiloGlyphIcon.fromIconData(
              Icons.menu_book_rounded,
              filled: selected,
              animated: true,
              size: 16,
            ),
          ),
        ];
        final effectiveLens = c.mediaLens == PtiloMediaLens.manga
            ? PtiloMediaLens.illust
            : c.mediaLens;
        final followingTitleRow = Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            const PtiloPageBadge(PtiloTopBarPageIds.following),
            const SizedBox(width: 8),
            Flexible(
              child: Text(
                t.ptilo.following_feed,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: Theme.of(context).textTheme.headlineSmall
                    ?.copyWith(fontWeight: FontWeight.w800),
              ),
            ),
          ],
        );

        return VenireTopEdgeRefresh(
          onRefresh: () => c.loadFollowingFeed(refresh: true),
          child: _feedNav.wrapWithPagerScope(
            CustomScrollView(
              controller: _feedNav.scrollController,
              key: const ValueKey('ptilo_following_page'),
              restorationId: 'following_scroll',
            slivers: [
              SliverPadding(
                padding: EdgeInsets.fromLTRB(
                  hPad,
                  isCompact ? 12 : kPtiloDesktopHeaderInset,
                  hPad,
                  items.isEmpty && c.loadingFollowing ? 108 : spacing + 2,
                ),
                sliver: SliverToBoxAdapter(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      PtiloTopBarPageHost<PtiloMediaLens>(
                        pageId: PtiloTopBarPageIds.following,
                        settingsStore: widget.settingsStore,
                        brandTitle: t.ptilo.following_feed,
                        showBrandBar: isCompact,
                        showBackButton: widget.showBackButton,
                        onBack: widget.onBack,
                        brandLeading: followingTitleRow,
                        desktopLeading: isCompact
                            ? null
                            : Padding(
                                padding: const EdgeInsetsDirectional.only(
                                  end: 12,
                                ),
                                child: PtiloWorkspaceTitleAnchor(
                                  child: followingTitleRow,
                                ),
                              ),
                        topBarBubble: widget.topBarBubble,
                        onSync: widget.onSync ?? c.triggerCloudSync,
                        onOpenSettings: widget.onOpenSettings,
                        onOpenSearch: widget.onOpenSearch,
                        onSubmitSearch: widget.onSubmitSearch,
                        onOpenQuickReview: widget.onOpenQuickReview,
                        onRefresh: () => c.loadFollowingFeed(refresh: true),
                        tabs: followingTabs,
                        selectedTab: effectiveLens,
                        onTabChanged: c.setMediaLens,
                        pageActionSpecs: followingActionSpecs,
                        brandRowSpacing: 10,
                      ),
                      const SizedBox(height: 10),
                      // 筛选与布局模式切换行：左侧合并筛选按钮 + 中间可自定义快捷条 + 右侧布局切换
                      Row(
                        children: [
                          ConstrainedBox(
                            constraints: BoxConstraints(
                              maxWidth: isCompact ? 136 : 220,
                            ),
                            child: PtiloFollowingFilterButton(
                              controller: c,
                              items: lensItems,
                              restrict: _restrict,
                              selectedArtistId: _selectedArtistId,
                              groupByArtist: _groupByArtist,
                              hideBookmarked: _hideBookmarked,
                              hideAi: _hideAi,
                              quickBarMode: activeQuickBarMode,
                              onSelectRestrict: _selectRestrict,
                              onSelectArtistFilter: (artistId) =>
                                  setState(() => _selectedArtistId = artistId),
                              onToggleGroupByArtist: () => setState(
                                () => _groupByArtist = !_groupByArtist,
                              ),
                              onToggleHideBookmarked: () => setState(
                                () => _hideBookmarked = !_hideBookmarked,
                              ),
                              onToggleHideAi: () =>
                                  setState(() => _hideAi = !_hideAi),
                              onSelectQuickBarMode: _selectQuickBarMode,
                              onOpenArtistBubble: widget.onOpenArtist,
                            ),
                          ),
                          const SizedBox(width: 8),
                          Expanded(
                            child: PtiloFollowingQuickFilterStrip(
                              controller: c,
                              items: lensItems,
                              mode: activeQuickBarMode,
                              restrict: _restrict,
                              selectedArtistId: _selectedArtistId,
                              groupByArtist: _groupByArtist,
                              hideBookmarked: _hideBookmarked,
                              hideAi: _hideAi,
                              onSelectRestrict: _selectRestrict,
                              onSelectArtistFilter: (artistId) =>
                                  setState(() => _selectedArtistId = artistId),
                              onToggleGroupByArtist: () => setState(
                                () => _groupByArtist = !_groupByArtist,
                              ),
                              onToggleHideBookmarked: () => setState(
                                () => _hideBookmarked = !_hideBookmarked,
                              ),
                              onToggleHideAi: () =>
                                  setState(() => _hideAi = !_hideAi),
                              onOpenArtistBubble: widget.onOpenArtist,
                              onSelectMode: _selectQuickBarMode,
                            ),
                          ),
                          const SizedBox(width: 8),
                          PtiloCollectionFilterButton(
                            controller: c,
                            scopeKey: 'following',
                            title: t.ptilo.following_feed,
                            totalCount: baseItems.length,
                            compact: isCompact,
                          ),
                          const SizedBox(width: 8),
                          _LayoutModeSwitchButton(
                            layoutMode: c.layoutModeFor('following'),
                            compact: isCompact,
                            onOpenPopover: widget.onOpenLayoutPopover,
                            onToggle: () {
                              final current = c.layoutModeFor('following');
                              final next =
                                  current == PtiloFeedLayoutMode.masonry
                                  ? PtiloFeedLayoutMode.stream
                                  : PtiloFeedLayoutMode.masonry;
                              c.setLayoutModeFor('following', next);
                            },
                          ),
                        ],
                      ),
                      if (c.collectionFilterFor('following').isActive) ...[
                        const SizedBox(height: 8),
                        PtiloCollectionActiveFilterChips(
                          controller: c,
                          scopeKey: 'following',
                          totalCount: baseItems.length,
                          filteredCount: items.length,
                        ),
                      ],
                      _feedNav.buildTopPromptBanner(),
                      if (widget.onOpenRecommendedArtists != null &&
                          _isReordering) ...[
                        const SizedBox(height: 10),
                        VenireAdaptiveActionBanner(
                          leading: GlyphIcon(
                            AppGlyphs.customize,
                            fill: 1.0,
                            size: 16,
                            color: scheme.onSecondaryContainer,
                          ),
                          message: '编辑模式：点击小组件或「外观」可自定义无边框、透明与异形容器（常态右键也可直达）',
                          actions: [
                            FilledButton.tonalIcon(
                              onPressed: _shuffleShapes,
                              style: FilledButton.styleFrom(
                                visualDensity: VisualDensity.compact,
                                shape: const StadiumBorder(),
                              ),
                              icon: const GlyphIcon(
                                AppGlyphs.shuffle,
                                size: 14,
                              ),
                              label: const Text('随机换形'),
                            ),
                            TextButton(
                              key: const ValueKey(
                                'ptilo_following_reorder_reset',
                              ),
                              onPressed: _resetPlacements,
                              child: const Text('重置默认'),
                            ),
                            FilledButton.tonal(
                              key: const ValueKey(
                                'ptilo_following_reorder_done',
                              ),
                              onPressed: () =>
                                  setState(() => _isReordering = false),
                              child: const Text('完成'),
                            ),
                          ],
                        ),
                      ],
                    ],
                  ),
                ),
              ),
              if (widget.onOpenRecommendedArtists != null &&
                  (_isReordering || _activePlacements.any((p) => p.visible)))
                SliverPadding(
                  padding: EdgeInsets.fromLTRB(hPad, 0, hPad, spacing + 2),
                  sliver: SliverToBoxAdapter(
                    child: VenireWidgetBoard(
                      gridKey: const ValueKey('ptilo_following_super_grid'),
                      slotKeyPrefix: 'following_slot_',
                      placements: _activePlacements,
                      isEditing: _isReordering,
                      columns: isCompact ? 2 : 4,
                      cellHeight: isCompact ? 210.0 : 216.0,
                      spacing: spacing,
                      shapeShuffleSeed: _shapeShuffleSeed,
                      moveUpTooltip: t.ptilo.move_forward,
                      moveDownTooltip: t.ptilo.move_back,
                      titleResolver: (id) => switch (id) {
                        PtiloFollowingWidgetIds.recommendedArtists =>
                          t.ptilo.recommend_artists,
                        _ => id,
                      },
                      cycleSpans: _followingCycleSpans,
                      hiddenCards: [
                        for (final p in _activePlacements)
                          if (!p.visible)
                            (
                              id: p.id,
                              title:
                                  p.id ==
                                      PtiloFollowingWidgetIds.recommendedArtists
                                  ? t.ptilo.recommend_artists
                                  : p.id,
                              icon: AppGlyphs.account,
                            ),
                      ],
                      canRemoveCard: (_) => true,
                      onRemoveCard: (id) => _setCardVisible(id, false),
                      onRestoreCard: (id) => _setCardVisible(id, true),
                      asyncPacker: (items, cols) async {
                        final res = await c.client.packWidgetSlotsRust(
                          items: [for (final p in items) p.toJson()],
                          columns: cols,
                        );
                        final rawRects =
                            res['rects'] as List<Object?>? ?? const [];
                        final rects = <WidgetSlotRect>[
                          for (final item
                              in rawRects.whereType<Map<String, Object?>>())
                            WidgetSlotRect(
                              id: (item['id'] as String?) ?? '',
                              index: (item['index'] as num?)?.toInt() ?? 0,
                              col: (item['col'] as num?)?.toInt() ?? 0,
                              row: (item['row'] as num?)?.toInt() ?? 0,
                              colSpan: (item['colSpan'] as num?)?.toInt() ?? 1,
                              rowSpan: (item['rowSpan'] as num?)?.toInt() ?? 1,
                            ),
                        ];
                        if (rects.isEmpty) return null;
                        return WidgetPackResult(
                          rects: rects,
                          totalRows: (res['totalRows'] as num?)?.toInt() ?? 0,
                          columns: (res['columns'] as num?)?.toInt() ?? cols,
                        );
                      },
                      onUpdatePlacements: (next) {
                        final updatedById = {for (final p in next) p.id: p};
                        final merged = <VenireWidgetPlacement>[
                          for (final p in next) p,
                          for (final p in _activePlacements)
                            if (!updatedById.containsKey(p.id)) p,
                        ];
                        _updatePlacements(merged);
                      },
                      onToggleEditing: () =>
                          setState(() => _isReordering = !_isReordering),
                      itemBuilder: (context, scope, editControls) =>
                          switch (scope.id) {
                            PtiloFollowingWidgetIds.recommendedArtists =>
                              PtiloRecommendedArtistsWidget(
                                controller: c,
                                settingsStore: widget.settingsStore,
                                onOpenDetail: widget.onOpenDetail,
                                onOpenArtist: widget.onOpenArtist,
                                onOpenFullView: widget.onOpenRecommendedArtists,
                                scope: scope,
                                editControls: editControls,
                              ),
                            _ => const SizedBox.shrink(),
                          },
                    ),
                  ),
                ),
              if (items.isEmpty && !c.loadingFollowing)
                SliverPadding(
                  padding: EdgeInsets.fromLTRB(hPad, 0, hPad, 108),
                  sliver: SliverToBoxAdapter(
                    child: M3ECard(
                      variant: M3ECardVariant.filled,
                      color: scheme.surfaceContainerHigh,
                      borderRadius: BorderRadius.circular(24),
                      elevation: 0,
                      padding: const EdgeInsets.all(28),
                      child: Column(
                        children: [
                          M3EShapeContainer(
                            kind: M3EShapeKind.clover4Leaf,
                            width: 48,
                            height: 48,
                            color: scheme.primaryContainer,
                            child: GlyphIcon(
                              AppGlyphs.account,
                              color: scheme.onPrimaryContainer,
                            ),
                          ),
                          const SizedBox(height: 12),
                          Text(
                            c.authStatus?.authenticated == false
                                ? t.ptilo.sign_in_to_view_the_following_feed
                                : t.ptilo.no_following_feed_yet,
                            style: Theme.of(context).textTheme.titleMedium
                                ?.copyWith(fontWeight: FontWeight.w800),
                          ),
                          const SizedBox(height: 4),
                          Text(
                            c.authStatus?.authenticated == false
                                ? t
                                      .ptilo
                                      .sign_in_to_pixiv_to_see_followed_artists_illustration_and_novel_updates_in_one_timeline
                                : t
                                      .ptilo
                                      .follow_more_creators_to_receive_their_latest_illustration_and_novel_updates_here,
                            textAlign: TextAlign.center,
                            style: Theme.of(context).textTheme.bodySmall
                                ?.copyWith(color: scheme.onSurfaceVariant),
                          ),
                        ],
                      ),
                    ),
                  ),
                )
              else if (_groupByArtist)
                SliverPadding(
                  padding: EdgeInsets.symmetric(horizontal: hPad),
                  sliver: _buildGroupedArtistSliver(
                    context,
                    items: items,
                    spacing: spacing,
                  ),
                )
              else if (c.timelineConfigFor('following').enabled)
                PtiloTimelineFeedSliver(
                  controller: c,
                  destination: 'following',
                  items: items,
                  config: c.timelineConfigFor('following'),
                  horizontalPadding: hPad,
                  sectionGridBuilder: (ctx, slice, _, _) =>
                      c.layoutModeFor('following') == PtiloFeedLayoutMode.stream
                      ? _buildSocialSliverFeed(
                          ctx,
                          items: slice,
                          width: contentWidth,
                          spacing: spacing,
                        )
                      : _buildMasonrySliver(
                          ctx,
                          items: slice,
                          width: contentWidth,
                          allowHorizontalMode: false,
                        ),
                  swimlaneItemBuilder: (ctx, art, _) =>
                      _buildFollowingArtworkCard(ctx, art),
                  onTapSubGroupHeader: (group) {
                    if (c.timelineConfigFor('following').subGroup ==
                            VenireTimelineSubGroup.artist &&
                        group.subKey != '_unknown') {
                      widget.onOpenArtist(group.subKey, group.title);
                    }
                  },
                  fallbackFlatBuilder: (ctx, flatItems) => SliverPadding(
                    padding: EdgeInsets.symmetric(horizontal: hPad),
                    sliver:
                        c.layoutModeFor('following') ==
                            PtiloFeedLayoutMode.stream
                        ? _buildSocialSliverFeed(
                            ctx,
                            items: flatItems,
                            width: contentWidth,
                            spacing: spacing,
                          )
                        : _buildMasonrySliver(
                            ctx,
                            items: flatItems,
                            width: contentWidth,
                          ),
                  ),
                )
              else if (c.layoutModeFor('following') ==
                  PtiloFeedLayoutMode.stream)
                SliverPadding(
                  padding: EdgeInsets.symmetric(horizontal: hPad),
                  sliver: _buildSocialSliverFeed(
                    context,
                    items: items,
                    width: contentWidth,
                    spacing: spacing,
                  ),
                )
              else
                SliverPadding(
                  padding: EdgeInsets.symmetric(horizontal: hPad),
                  sliver: _buildMasonrySliver(
                    context,
                    items: items,
                    width: contentWidth,
                  ),
                ),
              if (items.isNotEmpty)
                SliverPadding(
                  padding: EdgeInsets.fromLTRB(hPad, 18, hPad, 108),
                  sliver: SliverToBoxAdapter(
                    child: Center(
                      child: FilledButton.tonal(
                        key: const ValueKey('following_load_more_btn'),
                        style: FilledButton.styleFrom(
                          shape: const StadiumBorder(),
                          padding: const EdgeInsets.symmetric(
                            horizontal: 22,
                            vertical: 12,
                          ),
                        ),
                        onPressed: c.loadingFollowing
                            ? null
                            : () => c.loadFollowingFeed(refresh: false),
                        child: Text(
                          c.loadingFollowing
                              ? t.ptilo.loading
                              : t.ptilo.load_more_illustrations,
                          style: const TextStyle(fontWeight: FontWeight.w700),
                        ),
                      ),
                    ),
                  ),
                ),
            ],
          ),
        ),
        );
      },
    );
  }

  Widget _buildGroupedArtistSliver(
    BuildContext context, {
    required List<PtiloArtworkItem> items,
    required double spacing,
  }) {
    final grouped = <String, List<PtiloArtworkItem>>{};
    for (final art in items) {
      grouped.putIfAbsent(art.artistId, () => []).add(art);
    }
    final entries = grouped.entries.toList(growable: false);
    return SliverList.builder(
      itemCount: entries.length,
      itemBuilder: (context, idx) {
        final works = entries[idx].value;
        final first = works.first;
        return Padding(
          padding: EdgeInsets.only(
            bottom: idx < entries.length - 1 ? spacing : 0,
          ),
          child: PtiloGroupedArtistSocialCard(
            controller: widget.controller,
            artistId: first.artistId,
            artistName: first.artistName,
            artistAvatarUrl: resolveFollowingArtistAvatarUrl(
              widget.controller,
              first.artistId,
              fallback: first.authorAvatarUrl,
            ),
            works: works,
            onOpenDetail: widget.onOpenDetail,
            onOpenArtist: widget.onOpenArtist,
          ),
        );
      },
    );
  }

  Widget _buildFollowingArtworkCard(
    BuildContext context,
    PtiloArtworkItem art,
  ) {
    final c = widget.controller;
    return PtiloOverlayArtworkCard(
      artwork: art,
      onOpenInBubble: () => c.pinArtworkToBubble(art),
      client: c.client,
      sourcePrefix: 'following',
      bookmarkCue: c.bookmarkCue,
      bookmarked: c.bookmarkedIds.contains(art.id),
      isKept: c.isArtworkKept(art),
      infoStyle: c.cardInfoStyle,
      enableMultiCarousel: c.masonryMultiImageCarousel,
      enableDragFollow: c.cardDragFollow,
      aspectRatio: computePtiloAspectRatio(
        width: art.width,
        height: art.height,
        mode: c.cardAspectMode,
      ),
      favoriteTags: c.favoriteTags,
      blockedTags: c.mutedTags.toSet(),
      onOpenDetail: () => widget.onOpenDetail(art),
      onToggleBookmark: () => c.toggleBookmark(art),
      onToggleKeep: () => c.toggleKeep(art),
      onOpenArtist: () => widget.onOpenArtist(art.artistId, art.artistName),
      onQuickDownload: () => c.enqueueDownload(art),
      onToggleFavoriteTag: c.toggleFavoriteTag,
      onToggleMuteTag: (tag) =>
          c.mutedTags.contains(tag) ? c.removeMuteTag(tag) : c.addMuteTag(tag),
    );
  }

  Widget _buildMasonrySliver(
    BuildContext context, {
    required List<PtiloArtworkItem> items,
    required double width,
    bool allowHorizontalMode = true,
  }) {
    final c = widget.controller;
    final cols = resolvePtiloWaterfallColumns(
      context,
      width: width,
      layoutMode: c.layoutModeFor('following'),
      densityOffset: c.densityOffset,
    );
    final spacing = resolvePtiloGridSpacing(context);
    return PtiloSliverMasonryGrid<PtiloArtworkItem>(
      items: items,
      columnCount: cols,
      mainAxisSpacing: spacing,
      crossAxisSpacing: spacing,
      allowHorizontalMode: allowHorizontalMode,
      itemBuilder: (context, art, _) =>
          _buildFollowingArtworkCard(context, art),
    );
  }

  Widget _buildSocialSliverFeed(
    BuildContext context, {
    required List<PtiloArtworkItem> items,
    required double width,
    required double spacing,
  }) {
    final c = widget.controller;
    return buildPtiloStandardSocialFeedSliver(
      context,
      items: items,
      width: width,
      spacing: spacing,
      client: c.client,
      sourcePrefix: 'following',
      bookmarkCue: c.bookmarkCue,
      isBookmarked: (art) => c.bookmarkedIds.contains(art.id),
      isKept: c.isArtworkKept,
      favoriteTags: c.favoriteTags,
      blockedTags: c.mutedTags.toSet(),
      postKeyOf: (art) => ValueKey('following_social_post_${art.id}'),
      onOpenDetail: widget.onOpenDetail,
      onToggleBookmark: c.toggleBookmark,
      onToggleKeep: c.toggleKeep,
      onOpenArtist: widget.onOpenArtist,
      onQuickDownload: c.enqueueDownload,
      onToggleFavoriteTag: c.toggleFavoriteTag,
      onToggleMuteTag: (tag) =>
          c.mutedTags.contains(tag) ? c.removeMuteTag(tag) : c.addMuteTag(tag),
      onOpenInBubble: c.pinArtworkToBubble,
    );
  }
}

class _LayoutModeSwitchButton extends StatelessWidget {
  const _LayoutModeSwitchButton({
    required this.layoutMode,
    required this.compact,
    required this.onToggle,
    this.onOpenPopover,
  });

  final PtiloFeedLayoutMode layoutMode;
  final bool compact;
  final VoidCallback onToggle;
  final void Function([Rect? Function()? anchorOf])? onOpenPopover;

  @override
  Widget build(BuildContext context) {
    final open = onOpenPopover;
    if (open == null) return _buildButton(context, null);
    Rect? anchorOf() {
      if (!context.mounted) return null;
      final box = context.findRenderObject() as RenderBox?;
      if (box == null || !box.hasSize || !box.attached) return null;
      return box.localToGlobal(Offset.zero) & box.size;
    }

    void show() => open(anchorOf);
    return GestureDetector(
      behavior: HitTestBehavior.deferToChild,
      onSecondaryTap: show,
      child: _buildButton(context, show),
    );
  }

  Widget _buildButton(BuildContext context, VoidCallback? onLongPress) {
    final scheme = Theme.of(context).colorScheme;
    final isMasonry = layoutMode == PtiloFeedLayoutMode.masonry;
    final icon = isMasonry
        ? Icons.view_agenda_rounded
        : Icons.dashboard_rounded;
    final label = isMasonry ? t.ptilo.feed : t.ptilo.waterfall;
    final hint = t.ptilo.switch_to_label(ph1: label);

    return M3EButton.tonal(
      key: const ValueKey('following_layout_mode_toggle'),
      shape: M3EButtonShape.square,
      size: compact
          ? M3EButtonSize.sm.copyWith(
              height: kPtiloActionButtonSize,
              width: kPtiloActionButtonSize,
              hPadding: 0,
            )
          : M3EButtonSize.sm.copyWith(
              height: kPtiloActionButtonSize,
              hPadding: 14,
              iconGap: 6,
            ),
      tooltip: hint,
      semanticLabel: hint,
      onPressed: onToggle,
      onLongPress: onLongPress,
      decoration: M3EButtonDecoration(
        backgroundColor: WidgetStatePropertyAll(
          scheme.secondaryContainer.withValues(alpha: 0.72),
        ),
        foregroundColor: WidgetStatePropertyAll(scheme.onSecondaryContainer),
        textStyle: Theme.of(context).textTheme.labelLarge
            ?.copyWith(fontWeight: FontWeight.w700),
        padding: compact
            ? EdgeInsets.zero
            : const EdgeInsets.symmetric(horizontal: 14),
        minimumSize: compact
            ? const Size.square(kPtiloActionButtonSize)
            : const Size(0, kPtiloActionButtonSize),
        fixedSize: compact ? const Size.square(kPtiloActionButtonSize) : null,
        borderRadius: 13,
        tapTargetSize: venireCompactM3ETapTarget,
      ),
      icon: compact ? null : PtiloGlyphIcon.fromIconData(icon, size: 18),
      label: compact ? null : Text(label, maxLines: 1),
      child: compact
          ? PtiloGlyphIcon.fromIconData(icon, size: kPtiloActionIconSize)
          : null,
    );
  }
}
