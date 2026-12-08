import 'package:flutter/material.dart' hide WidgetSpan;
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_widget_board/venire_widget_board.dart';
import 'package:venire_widget_grid/venire_widget_grid.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 发现页子频道枚举（1:1 对齐原版 `DiscoverChannel`：`04_discover_channel.png`）。
enum PtiloDiscoverChannel {
  recommend('为你推荐'),
  ranking('排行榜'),
  following('关注动态'),
  latest('最新作品');

  const PtiloDiscoverChannel(this.label);
  final String label;
}

/// 发现页榜单子维度（1:1 对齐原版 `04_discover_channel.png`）。
enum PtiloDiscoverRankingPeriod {
  day('今日榜', PtiloRankingDimension.day),
  week('本周榜', PtiloRankingDimension.week),
  month('本月榜', PtiloRankingDimension.month),
  original('原创榜', PtiloRankingDimension.weekOriginal),
  rookie('新人榜', PtiloRankingDimension.weekRookie);

  const PtiloDiscoverRankingPeriod(this.label, this.dimension);
  final String label;
  final PtiloRankingDimension dimension;
}

final List<(String, String, Color)> _discoverFallbackHotTags = [
  (t.ptilo.original, '#オリジナル', const Color(0xFF47573D)),
  (t.ptilo.landscape_2, t.ptilo.landscape, const Color(0xFF1E5E63)),
  (t.ptilo.girls_2, t.ptilo.girls, const Color(0xFF3E631D)),
  (t.ptilo.arknights, '#アークナイツ', const Color(0xFF4F5D75)),
];

/// 1:1 复刻原版 `PtiloDiscoverShelfPage.kt`（`01_shell_discover`）+
/// `DiscoverPage` 子频道视图（`04_discover_channel.png`）。
class PtiloDiscoverView extends StatefulWidget {
  const PtiloDiscoverView({
    super.key,
    required this.controller,
    required this.onOpenDetail,
    required this.onOpenArtist,
    required this.onOpenTagSearch,
    required this.onOpenRecommend,
    required this.onOpenRanking,
    required this.onOpenSearch,
    required this.onOpenQuickReview,
    required this.onOpenSettings,
    required this.onOpenLayoutPopover,
    this.onSync,
    this.desktopMoreMenu,
    this.initialSubChannel,
    this.settingsStore,
  });

  final PtiloWorkspaceController controller;
  final void Function(PtiloArtworkItem art, {int page}) onOpenDetail;
  final void Function(String artistId, String artistName) onOpenArtist;
  final ValueChanged<String> onOpenTagSearch;
  final VoidCallback onOpenRecommend;
  final VoidCallback onOpenRanking;
  final VoidCallback onOpenSearch;
  final VoidCallback onOpenQuickReview;
  final VoidCallback onOpenSettings;
  final VoidCallback onOpenLayoutPopover;
  final VoidCallback? onSync;
  final Widget? desktopMoreMenu;
  final PtiloDiscoverChannel? initialSubChannel;
  final PtiloSettingsStore? settingsStore;

  @override
  State<PtiloDiscoverView> createState() => _PtiloDiscoverViewState();
}

class _PtiloDiscoverViewState extends State<PtiloDiscoverView> {
  PtiloDiscoverChannel? _subChannel;
  PtiloDiscoverRankingPeriod _rankingPeriod = PtiloDiscoverRankingPeriod.day;
  bool _isReordering = false;
  List<PtiloMeWidgetPlacement> _fallbackPlacements = List.of(
    kDefaultDiscoverWidgetPlacements,
  );

  static const List<WidgetSpan> _discoverCycleSpans = [
    WidgetSpan.wide2x1,
    WidgetSpan.medium2x2,
    WidgetSpan.full4x1,
    WidgetSpan.expanded4x2,
  ];

  @override
  void initState() {
    super.initState();
    _subChannel = widget.initialSubChannel;
  }

  List<PtiloMeWidgetPlacement> get _activePlacements =>
      widget.settingsStore?.discoverPlacements ?? _fallbackPlacements;

  void _updatePlacements(List<PtiloMeWidgetPlacement> next) {
    final store = widget.settingsStore;
    if (store != null) {
      store.updateDiscoverPlacements(next);
    } else {
      setState(() => _fallbackPlacements = List.of(next));
    }
  }

  void _resetPlacements() {
    final store = widget.settingsStore;
    if (store != null) {
      store.resetDiscoverPlacements();
    } else {
      setState(
        () => _fallbackPlacements = List.of(kDefaultDiscoverWidgetPlacements),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    final Widget page = _subChannel != null
        ? KeyedSubtree(
            key: ValueKey('discover_sub_${_subChannel!.name}'),
            child: _buildSubChannelView(context),
          )
        : KeyedSubtree(
            key: const ValueKey('discover_shelf_home'),
            child: _buildShelfHomeView(context),
          );
    return VenireStateSwitcher(expand: true, child: page);
  }

  Widget _buildShelfHomeView(BuildContext context) {
    final store = widget.settingsStore;
    final listenable = store != null
        ? Listenable.merge([widget.controller, store])
        : widget.controller;
    return ListenableBuilder(
      listenable: listenable,
      builder: (context, _) => _buildShelfHomeContent(context),
    );
  }

  Widget _buildShelfHomeContent(BuildContext context) {
    final c = widget.controller;
    final scheme = Theme.of(context).colorScheme;
    final isCompact = MediaQuery.sizeOf(context).width < 600;
    final columns = isCompact ? 2 : 4;
    final cellHeight = isCompact ? 156.0 : 162.0;
    final spacing = isCompact ? 10.0 : 12.0;
    final horizontalPad = isCompact ? 14.0 : 20.0;
    final hotWorks = c.activeHotShelfList;
    final monthlyWorks = c.activeMonthlyShelfList;
    final newWorks = c.discoverNewItems;
    final liveTags = c.trendingTags;

    final visiblePlacements = _activePlacements
        .where((p) {
          if (_isReordering) return p.visible;
          if (p.id == PtiloDiscoverWidgetIds.latest && newWorks.isEmpty) {
            return false;
          }
          if (p.id == PtiloDiscoverWidgetIds.pixivision &&
              c.spotlightArticles.isEmpty) {
            return false;
          }
          return p.visible;
        })
        .toList(growable: false);

    Widget buildMobileBrandBar() => Padding(
      padding: const EdgeInsets.only(bottom: 10),
      child: Row(
        children: [
          const PtiloBrandLogo(size: 30),
          const SizedBox(width: 8),
          Text(
            'Ptilo',
            style: Theme.of(
              context,
            ).textTheme.titleMedium?.copyWith(fontWeight: FontWeight.w800),
          ),
          const Spacer(),
          PtiloStandaloneIconSquare(
            vectorIcon: PtiloVectorIconData.backup,
            size: kPtiloTopBarActionSize,
            onTap: widget.onSync ?? c.triggerCloudSync,
          ),
          const SizedBox(width: 6),
          PtiloStandaloneIconSquare(
            key: const ValueKey('ptilo_mobile_settings_button'),
            vectorIcon: PtiloVectorIconData.settings,
            size: kPtiloTopBarActionSize,
            onTap: widget.onOpenSettings,
          ),
        ],
      ),
    );

    Widget buildDiscoverWidget(
      BuildContext context,
      VenireWidgetScope scope,
      Widget editControls,
    ) {
      switch (scope.id) {
        case PtiloDiscoverWidgetIds.hotTags:
          final isEnergy =
              Theme.of(context).extension<VenireEnergyTheme>() != null;
          const energyTagColors = [
            VenireEnergyTokens.blueBase,
            VenireEnergyTokens.greenBase,
            VenireEnergyTokens.redBase,
            VenireEnergyTokens.yellowBase,
          ];
          return VenireWidgetCardShell(
            cardKey: ValueKey('discover_widget_${scope.id}'),
            icon: Icons.local_offer_rounded,
            accentRole: WidgetAccentRole.tertiary,
            title: t.ptilo.trending_tags,
            subtitle: t.ptilo
                .livetags_isnotempty_livetags_length_fallbackhottags_length_featured_hot_tags(
                  ph1: liveTags.isNotEmpty
                      ? liveTags.length
                      : _discoverFallbackHotTags.length,
                ),
            isEditing: scope.isEditing,
            useCardLayoutScope: true,
            onOpenFullView: widget.onOpenSearch,
            openFullViewTooltip: t.ptilo.expand_full_page,
            editControls: editControls,
            child: VenireExpressiveCarousel.uncontained(
              itemExtent: 174,
              shrinkExtent: 68,
              borderRadius: BorderRadius.circular(16),
              onTap: (index) {
                if (liveTags.isNotEmpty) {
                  widget.onOpenTagSearch(liveTags[index].tag);
                } else {
                  widget.onOpenTagSearch(_discoverFallbackHotTags[index].$1);
                }
              },
              children: [
                for (var index = 0;
                    index <
                        (liveTags.isNotEmpty
                            ? liveTags.length
                            : _discoverFallbackHotTags.length);
                    index++)
                  liveTags.isNotEmpty
                      ? PtiloHotTagClusterCard(
                          zh: liveTags[index].displayName,
                          jp: '#${liveTags[index].tag}',
                          color: isEnergy
                              ? energyTagColors[index % 4]
                              : _discoverFallbackHotTags[index % 4].$3,
                          previewUrl: liveTags[index].previewUrl,
                          client: c.client,
                        )
                      : PtiloHotTagClusterCard(
                          zh: _discoverFallbackHotTags[index].$1,
                          jp: _discoverFallbackHotTags[index].$2,
                          color: isEnergy
                              ? energyTagColors[index % 4]
                              : _discoverFallbackHotTags[index % 4].$3,
                        ),
              ],
            ),
          );
        case PtiloDiscoverWidgetIds.hottest:
          return VenireWidgetCardShell(
            cardKey: ValueKey('discover_widget_${scope.id}'),
            icon: Icons.favorite_rounded,
            accentRole: WidgetAccentRole.primary,
            title: t.ptilo.hottest_now,
            subtitle: t.ptilo
                .trending_artworks_bookmarked_in_real_time_hotworks_length(
                  ph1: hotWorks.length,
                ),
            isEditing: scope.isEditing,
            useCardLayoutScope: true,
            onOpenFullView: () {
              setState(() {
                _rankingPeriod = PtiloDiscoverRankingPeriod.day;
                _subChannel = PtiloDiscoverChannel.ranking;
              });
              c.setActiveRanking(PtiloRankingDimension.day);
            },
            openFullViewTooltip: t.ptilo.expand_full_page,
            editControls: editControls,
            child: _DiscoverHorizontalShelfList(
              items: hotWorks,
              sourcePrefix: 'hot',
              controller: c,
              onOpenDetail: (art) => widget.onOpenDetail(art),
              onOpenArtist: widget.onOpenArtist,
            ),
          );
        case PtiloDiscoverWidgetIds.monthly:
          return VenireWidgetCardShell(
            cardKey: ValueKey('discover_widget_${scope.id}'),
            icon: Icons.auto_awesome_rounded,
            accentRole: WidgetAccentRole.secondary,
            title: t.ptilo.most_bookmarked_this_month,
            subtitle: t.ptilo
                .curator_picks_monthly_high_quality_selection_monthlyworks_length(
                  ph1: monthlyWorks.length,
                ),
            isEditing: scope.isEditing,
            useCardLayoutScope: true,
            onOpenFullView: () {
              setState(() {
                _rankingPeriod = PtiloDiscoverRankingPeriod.month;
                _subChannel = PtiloDiscoverChannel.ranking;
              });
              c.setActiveRanking(PtiloRankingDimension.month);
            },
            openFullViewTooltip: t.ptilo.expand_full_page,
            editControls: editControls,
            child: _DiscoverHorizontalShelfList(
              items: monthlyWorks,
              sourcePrefix: 'monthly',
              controller: c,
              onOpenDetail: (art) => widget.onOpenDetail(art),
              onOpenArtist: widget.onOpenArtist,
            ),
          );
        case PtiloDiscoverWidgetIds.latest:
          return VenireWidgetCardShell(
            cardKey: ValueKey('discover_widget_${scope.id}'),
            icon: Icons.bolt_rounded,
            accentRole: WidgetAccentRole.tertiary,
            title: t.ptilo.latest_artworks,
            subtitle: t.ptilo
                .site_wide_realtime_submission_feed_newworks_length(
                  ph1: newWorks.length,
                ),
            isEditing: scope.isEditing,
            useCardLayoutScope: true,
            onOpenFullView: () =>
                setState(() => _subChannel = PtiloDiscoverChannel.latest),
            openFullViewTooltip: t.ptilo.expand_full_page,
            editControls: editControls,
            child: newWorks.isEmpty
                ? Center(
                    child: Text(
                      '暂无最新作品',
                      style: Theme.of(context).textTheme.bodySmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
                  )
                : _DiscoverHorizontalShelfList(
                    items: newWorks,
                    sourcePrefix: 'newest',
                    controller: c,
                    onOpenDetail: (art) => widget.onOpenDetail(art),
                    onOpenArtist: widget.onOpenArtist,
                  ),
          );
        case PtiloDiscoverWidgetIds.pixivision:
          return VenireWidgetCardShell(
            cardKey: ValueKey('discover_widget_${scope.id}'),
            icon: Icons.article_rounded,
            accentRole: WidgetAccentRole.neutral,
            title: t.ptilo.special_pixivision,
            subtitle: t.ptilo
                .controller_spotlightarticles_length_featured_illustration_specials(
                  ph1: c.spotlightArticles.length,
                ),
            isEditing: scope.isEditing,
            useCardLayoutScope: true,
            editControls: editControls,
            child: c.spotlightArticles.isEmpty
                ? Center(
                    child: Text(
                      '暂无特辑内容',
                      style: Theme.of(context).textTheme.bodySmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
                  )
                : VenireExpressiveCarousel.multiBrowse(
                    borderRadius: BorderRadius.circular(20),
                    onTap: (index) => widget.onOpenTagSearch(
                      c.spotlightArticles[index].title,
                    ),
                    children: [
                      for (final article in c.spotlightArticles)
                        PtiloSpotlightArticleCard(
                          article: article,
                          client: c.client,
                          onTap: () => widget.onOpenTagSearch(article.title),
                        ),
                    ],
                  ),
          );
        default:
          return const SizedBox.shrink();
      }
    }

    return VenireTopEdgeRefresh(
      onRefresh: c.hydrateFromBackend,
      child: CustomScrollView(
        key: const ValueKey('ptilo_discover_page'),
        physics: const AlwaysScrollableScrollPhysics(),
        slivers: [
          SliverPadding(
            padding: EdgeInsets.fromLTRB(
              horizontalPad,
              isCompact ? 10 : 20,
              horizontalPad,
              14,
            ),
            sliver: SliverToBoxAdapter(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  if (isCompact) buildMobileBrandBar(),
                  Row(
                    children: [
                      if (Theme.of(context).extension<VenireEnergyTheme>() !=
                          null)
                        const VenireEnergyOverlapBadge(
                          icon: Icons.auto_awesome_rounded,
                          family: VenireEnergyAccentFamily.blue,
                          size: 26,
                        )
                      else
                        M3EShapeContainer(
                          kind: M3EShapeKind.clover4Leaf,
                          width: 10,
                          height: 10,
                          color: scheme.primary,
                          child: const SizedBox.shrink(),
                        ),
                      const SizedBox(width: 8),
                      Text(
                        PtiloTab.discover.label,
                        style: Theme.of(context).textTheme.headlineSmall
                            ?.copyWith(fontWeight: FontWeight.w800),
                      ),
                      const Spacer(),
                      if (isCompact)
                        PtiloStandaloneIconSquare(
                          vectorIcon: PtiloVectorIconData.listView,
                          onTap: () => setState(
                            () => _subChannel = PtiloDiscoverChannel.recommend,
                          ),
                          onLongPress: widget.onOpenLayoutPopover,
                        )
                      else
                        PtiloStandaloneActionPill(
                          vectorIcon: PtiloVectorIconData.listView,
                          label: t.ptilo.feed,
                          onTap: () => setState(
                            () => _subChannel = PtiloDiscoverChannel.recommend,
                          ),
                          onLongPress: widget.onOpenLayoutPopover,
                        ),
                      SizedBox(width: isCompact ? 6 : 8),
                      Tooltip(
                        message: '定制小组件布局',
                        child: Material(
                          key: const ValueKey('ptilo_discover_reorder_btn'),
                          color: _isReordering
                              ? scheme.primaryContainer
                              : scheme.surfaceContainerHigh,
                          borderRadius: BorderRadius.circular(14),
                          clipBehavior: Clip.antiAlias,
                          child: InkWell(
                            onTap: () =>
                                setState(() => _isReordering = !_isReordering),
                            child: SizedBox(
                              width: kPtiloActionButtonSize,
                              height: kPtiloActionButtonSize,
                              child: Icon(
                                _isReordering
                                    ? Icons.check_rounded
                                    : Icons.edit_outlined,
                                size: kPtiloActionIconSize,
                                color: _isReordering
                                    ? scheme.onPrimaryContainer
                                    : scheme.onSurfaceVariant,
                              ),
                            ),
                          ),
                        ),
                      ),
                      SizedBox(width: isCompact ? 6 : 8),
                      PtiloStandaloneIconSquare(
                        key: const ValueKey('ptilo_discover_search_button'),
                        vectorIcon: PtiloVectorIconData.search,
                        onTap: widget.onOpenSearch,
                      ),
                      SizedBox(width: isCompact ? 6 : 8),
                      PtiloStandaloneIconSquare(
                        vectorIcon: PtiloVectorIconData.refresh,
                        onTap: c.hydrateFromBackend,
                      ),
                      if (!isCompact) ...[
                        const SizedBox(width: 8),
                        PtiloStandaloneIconSquare(
                          key: const ValueKey('ptilo_desktop_settings_button'),
                          vectorIcon: PtiloVectorIconData.settings,
                          onTap: widget.onOpenSettings,
                        ),
                      ],
                      if (widget.desktopMoreMenu != null && !isCompact) ...[
                        const SizedBox(width: 8),
                        widget.desktopMoreMenu!,
                      ],
                    ],
                  ),
                  if (Theme.of(context).extension<VenireEnergyTheme>() !=
                      null) ...[
                    const SizedBox(height: 10),
                    const VenireEnergyHeaderHorizon(
                      scene: VenireEnergyScene.spectrumShiftRibbon,
                      height: 3.5,
                    ),
                  ],
                  if (_isReordering) ...[
                    const SizedBox(height: 10),
                    Container(
                      padding: const EdgeInsets.symmetric(
                        horizontal: 14,
                        vertical: 8,
                      ),
                      decoration: BoxDecoration(
                        color: scheme.secondaryContainer.withValues(
                          alpha: 0.65,
                        ),
                        borderRadius: BorderRadius.circular(16),
                      ),
                      child: Row(
                        children: [
                          Icon(
                            Icons.dashboard_customize_rounded,
                            size: 16,
                            color: scheme.onSecondaryContainer,
                          ),
                          const SizedBox(width: 8),
                          Expanded(
                            child: Text(
                              '小组件编辑模式（支持拖拽排序、右下角缩放与尺寸切换）',
                              style: Theme.of(context).textTheme.labelMedium
                                  ?.copyWith(
                                    color: scheme.onSecondaryContainer,
                                  ),
                            ),
                          ),
                          TextButton(
                            key: const ValueKey('ptilo_discover_reorder_reset'),
                            onPressed: _resetPlacements,
                            child: const Text('重置默认'),
                          ),
                          FilledButton.tonal(
                            key: const ValueKey('ptilo_discover_reorder_done'),
                            onPressed: () =>
                                setState(() => _isReordering = false),
                            child: const Text('完成'),
                          ),
                        ],
                      ),
                    ),
                  ],
                ],
              ),
            ),
          ),
          SliverPadding(
            padding: EdgeInsets.fromLTRB(
              horizontalPad,
              0,
              horizontalPad,
              isCompact ? 96 : 24,
            ),
            sliver: SliverToBoxAdapter(
              child: VenireWidgetBoard(
                gridKey: const ValueKey('ptilo_discover_super_grid'),
                slotKeyPrefix: 'discover_slot_',
                placements: visiblePlacements,
                isEditing: _isReordering,
                columns: columns,
                cellHeight: cellHeight,
                spacing: spacing,
                moveUpTooltip: t.ptilo.move_forward,
                moveDownTooltip: t.ptilo.move_back,
                cycleSpans: _discoverCycleSpans,
                asyncPacker: (items, cols) async {
                  final res = await c.client.packWidgetSlotsRust(
                    items: [for (final p in items) p.toJson()],
                    columns: cols,
                  );
                  final rawRects = res['rects'] as List<Object?>? ?? const [];
                  final rects = <WidgetSlotRect>[
                    for (final item in rawRects.whereType<Map<String, Object?>>())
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
                itemBuilder: buildDiscoverWidget,
              ),
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildSubChannelView(BuildContext context) {
    final c = widget.controller;
    final scheme = Theme.of(context).colorScheme;
    final isCompact = MediaQuery.sizeOf(context).width < 600;
    final horizontalPad = isCompact ? 14.0 : 20.0;
    final channel = _subChannel!;
    final items = switch (channel) {
      PtiloDiscoverChannel.recommend => c.visibleFeedArtworks,
      PtiloDiscoverChannel.ranking => c.rankingItems.isNotEmpty
          ? c.rankingItems
          : (_rankingPeriod == PtiloDiscoverRankingPeriod.month
              ? c.activeMonthlyShelfList
              : c.activeHotShelfList),
      PtiloDiscoverChannel.following => c.activeFollowingList.isNotEmpty
          ? c.activeFollowingList
          : c.visibleFeedArtworks,
      PtiloDiscoverChannel.latest => c.discoverNewItems.isNotEmpty
          ? c.discoverNewItems
          : c.visibleFeedArtworks,
    };

    return CustomScrollView(
      key: const ValueKey('ptilo_discover_subchannel_page'),
      slivers: [
        SliverPadding(
          padding: EdgeInsets.fromLTRB(
            horizontalPad,
            isCompact ? 10 : 16,
            horizontalPad,
            12,
          ),
          sliver: SliverToBoxAdapter(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                if (isCompact) ...[
                  Row(
                    children: [
                      const PtiloBrandLogo(size: 30),
                      const SizedBox(width: 8),
                      Text(
                        'Ptilo',
                        style: Theme.of(context).textTheme.titleMedium?.copyWith(
                          fontWeight: FontWeight.w800,
                        ),
                      ),
                      const Spacer(),
                      PtiloStandaloneIconSquare(
                        vectorIcon: PtiloVectorIconData.backup,
                        size: kPtiloTopBarActionSize,
                        onTap: widget.onSync ?? c.triggerCloudSync,
                      ),
                      const SizedBox(width: 6),
                      PtiloStandaloneIconSquare(
                        vectorIcon: PtiloVectorIconData.settings,
                        size: kPtiloTopBarActionSize,
                        onTap: widget.onOpenSettings,
                      ),
                    ],
                  ),
                  const SizedBox(height: 10),
                ],
                LayoutBuilder(
                  builder: (context, constraints) {
                    final channelTabs = SingleChildScrollView(
                      scrollDirection: Axis.horizontal,
                      child: Row(
                        children: [
                          IconButton.filledTonal(
                            key: const ValueKey(
                              'ptilo_discover_subchannel_back',
                            ),
                            style: IconButton.styleFrom(
                              fixedSize: const Size.square(
                                kPtiloConnectedTabHeight,
                              ),
                              padding: EdgeInsets.zero,
                            ),
                            onPressed: () =>
                                setState(() => _subChannel = null),
                            icon: const Icon(
                              Icons.arrow_back_rounded,
                              size: 20,
                            ),
                          ),
                          const SizedBox(width: 8),
                          ConnectedButtonGroup.singleSelect<PtiloDiscoverChannel>(
                            key: const ValueKey('ptilo_discover_channel_tabs'),
                            size: ConnectedButtonSize.s,
                            height: kPtiloConnectedTabHeight,
                            selected: channel,
                            options: [
                              for (final ch in PtiloDiscoverChannel.values)
                                ConnectedButtonOption(
                                  value: ch,
                                  label: Text(ch.label),
                                ),
                            ],
                            onChanged: (next) {
                              setState(() => _subChannel = next);
                              if (next == PtiloDiscoverChannel.ranking) {
                                c.setActiveRanking(_rankingPeriod.dimension);
                              }
                            },
                          ),
                        ],
                      ),
                    );

                    final trailingItems = [
                      ConnectedButtonGroup.singleSelect<PtiloMediaLens>(
                        key: const ValueKey('ptilo_discover_media_lens_group'),
                        size: ConnectedButtonSize.s,
                        height: kPtiloConnectedTabHeight,
                        selected: switch (c.mediaLens) {
                          PtiloMediaLens.all => PtiloMediaLens.all,
                          PtiloMediaLens.novel => PtiloMediaLens.novel,
                          _ => PtiloMediaLens.illust,
                        },
                        options: [
                          ConnectedButtonOption(
                            value: PtiloMediaLens.all,
                            icon: const Icon(Icons.apps_rounded, size: 16),
                            label: Text(t.ptilo.all),
                          ),
                          ConnectedButtonOption(
                            value: PtiloMediaLens.illust,
                            icon: const Icon(Icons.image_rounded, size: 16),
                            label: Text(t.ptilo.illustrations_manga),
                          ),
                          ConnectedButtonOption(
                            value: PtiloMediaLens.novel,
                            icon: const Icon(Icons.menu_book_rounded, size: 16),
                            label: Text(t.ptilo.novel),
                          ),
                        ],
                        onChanged: c.setMediaLens,
                      ),
                      const SizedBox(width: 6),
                      PtiloStandaloneIconSquare(
                        vectorIcon: PtiloVectorIconData.play,
                        size: kPtiloConnectedTabHeight,
                        onTap: widget.onOpenQuickReview,
                      ),
                      const SizedBox(width: 6),
                      PtiloStandaloneIconSquare(
                        vectorIcon: c.layoutMode == PtiloFeedLayoutMode.grid
                            ? PtiloVectorIconData.gridView
                            : PtiloVectorIconData.listView,
                        onTap: c.cycleLayoutMode,
                      ),
                      const SizedBox(width: 6),
                      PtiloStandaloneIconSquare(
                        vectorIcon: PtiloVectorIconData.refresh,
                        size: kPtiloConnectedTabHeight,
                        onTap: () => switch (channel) {
                          PtiloDiscoverChannel.ranking => c.loadRankingFeed(
                            _rankingPeriod.dimension,
                            refresh: true,
                          ),
                          PtiloDiscoverChannel.recommend =>
                            c.loadRecommendFeed(refresh: true),
                          PtiloDiscoverChannel.following =>
                            c.loadFollowingFeed(refresh: true),
                          PtiloDiscoverChannel.latest => c.hydrateFromBackend(),
                        },
                      ),
                    ];
                    final trailing = Wrap(
                      spacing: 6,
                      runSpacing: 6,
                      crossAxisAlignment: WrapCrossAlignment.center,
                      children: [
                        trailingItems[0],
                        trailingItems[2],
                        trailingItems[4],
                        trailingItems[6],
                      ],
                    );

                    if (constraints.maxWidth < 600) {
                      return Column(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          channelTabs,
                          const SizedBox(height: 8),
                          SingleChildScrollView(
                            scrollDirection: Axis.horizontal,
                            child: Row(children: trailingItems),
                          ),
                        ],
                      );
                    }
                    if (constraints.maxWidth < 960) {
                      return Column(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          channelTabs,
                          const SizedBox(height: 8),
                          Align(
                            alignment: Alignment.centerRight,
                            child: trailing,
                          ),
                        ],
                      );
                    }
                    return Row(
                      children: [
                        Expanded(child: channelTabs),
                        const SizedBox(width: 10),
                        trailing,
                      ],
                    );
                  },
                ),
                if (channel == PtiloDiscoverChannel.ranking) ...[
                  const SizedBox(height: 10),
                  SingleChildScrollView(
                    scrollDirection: Axis.horizontal,
                    child: ConnectedButtonGroup.singleSelect<PtiloDiscoverRankingPeriod>(
                      key: const ValueKey('ptilo_discover_ranking_periods'),
                      size: ConnectedButtonSize.s,
                      height: kPtiloConnectedTabHeight,
                      selected: _rankingPeriod,
                      options: [
                        for (final p in PtiloDiscoverRankingPeriod.values)
                          ConnectedButtonOption(
                            value: p,
                            label: Text(p.label),
                          ),
                      ],
                      onChanged: (period) {
                        setState(() => _rankingPeriod = period);
                        c.setActiveRanking(period.dimension);
                      },
                    ),
                  ),
                ],
              ],
            ),
          ),
        ),
        SliverPadding(
          padding: EdgeInsets.fromLTRB(horizontalPad, 0, horizontalPad, 12),
          sliver: SliverLayoutBuilder(
            builder: (context, constraints) {
              final cols = computeAdaptiveColumnCount(
                viewportWidth: constraints.crossAxisExtent,
                layoutMode: c.layoutMode,
                densityOffset: c.densityOffset,
              );
              return PtiloSliverMasonryGrid<PtiloArtworkItem>(
                items: items,
                columnCount: cols,
                itemBuilder: (context, art, _) => PtiloOverlayArtworkCard(
                  artwork: art,
                  client: c.client,
                  sourcePrefix: 'discover_ch_${channel.name}',
                  bookmarkCue: c.bookmarkCue,
                  bookmarked: c.bookmarkedIds.contains(art.id),
                  isKept: c.keptIds.contains(art.numericId),
                  infoStyle: c.cardInfoStyle,
                  enableMultiCarousel: c.masonryMultiImageCarousel,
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
                  onOpenArtist: () =>
                      widget.onOpenArtist(art.artistId, art.artistName),
                  onQuickDownload: () => c.enqueueDownload(art),
                  onToggleFavoriteTag: c.toggleFavoriteTag,
                  onToggleMuteTag: (tag) => c.mutedTags.contains(tag)
                      ? c.removeMuteTag(tag)
                      : c.addMuteTag(tag),
                  onSearchTagFromMenu: widget.onOpenTagSearch,
                ),
              );
            },
          ),
        ),
        SliverPadding(
          padding: EdgeInsets.fromLTRB(
            horizontalPad,
            8,
            horizontalPad,
            isCompact ? 96 : 28,
          ),
          sliver: SliverToBoxAdapter(
            child: Center(
              child: FilledButton.tonal(
                key: const ValueKey('ptilo_discover_subchannel_load_more'),
                style: FilledButton.styleFrom(
                  backgroundColor: scheme.surfaceContainerHigh,
                ),
                onPressed: () => switch (channel) {
                  PtiloDiscoverChannel.ranking =>
                    c.loadRankingFeed(_rankingPeriod.dimension),
                  PtiloDiscoverChannel.recommend => c.loadRecommendFeed(),
                  PtiloDiscoverChannel.following => c.loadFollowingFeed(),
                  PtiloDiscoverChannel.latest => c.hydrateFromBackend(),
                },
                child: const Text('加载更多作品'),
              ),
            ),
          ),
        ),
      ],
    );
  }
}

class _DiscoverHorizontalShelfList extends StatelessWidget {
  const _DiscoverHorizontalShelfList({
    required this.items,
    required this.sourcePrefix,
    required this.controller,
    required this.onOpenDetail,
    required this.onOpenArtist,
  });

  final List<PtiloArtworkItem> items;
  final String sourcePrefix;
  final PtiloWorkspaceController controller;
  final ValueChanged<PtiloArtworkItem> onOpenDetail;
  final void Function(String artistId, String artistName) onOpenArtist;

  @override
  Widget build(BuildContext context) {
    Widget buildCard(PtiloArtworkItem art) => PtiloOverlayArtworkCard(
      artwork: art,
      client: controller.client,
      sourcePrefix: sourcePrefix,
      bookmarkCue: controller.bookmarkCue,
      bookmarked: controller.bookmarkedIds.contains(art.id),
      isKept: controller.keptIds.contains(art.numericId),
      favoriteTags: controller.favoriteTags,
      blockedTags: controller.mutedTags.toSet(),
      onOpenDetail: () => onOpenDetail(art),
      onToggleBookmark: () => controller.toggleBookmark(art),
      onToggleKeep: () => controller.toggleKeep(art),
      onQuickDownload: () => controller.enqueueDownload(art),
      onToggleFavoriteTag: controller.toggleFavoriteTag,
      onToggleMuteTag: (tag) => controller.mutedTags.contains(tag)
          ? controller.removeMuteTag(tag)
          : controller.addMuteTag(tag),
      onOpenArtist: () => onOpenArtist(art.artistId, art.artistName),
    );

    return LayoutBuilder(
      builder: (context, constraints) {
        final boundedH = constraints.hasBoundedHeight
            ? constraints.maxHeight
            : 230.0;
        final cardWidth = (boundedH * 0.78).clamp(116.0, 192.0);
        return VenireExpressiveCarousel.uncontained(
          itemExtent: cardWidth + 8,
          shrinkExtent: 64,
          borderRadius: context.venireTokens.cardRadius,
          children: [for (final art in items) buildCard(art)],
        );
      },
    );
  }
}
