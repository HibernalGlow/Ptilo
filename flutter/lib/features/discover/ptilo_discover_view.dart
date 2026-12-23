import 'package:flutter/material.dart' hide WidgetSpan;
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';
import 'package:venire_widget_board/venire_widget_board.dart';
import 'package:venire_widget_grid/venire_widget_grid.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/discover/ptilo_shaft_rank_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_shaft_rank_models.dart';
import 'package:ptilo_flutter/features/discover/ptilo_shaft_rank_view.dart';
import 'package:ptilo_flutter/features/discover/ptilo_social_feed_layout.dart';
import 'package:ptilo_flutter/features/search/ptilo_collection_filter_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_page_badge.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_host.dart';
import 'package:ptilo_flutter/features/settings/ptilo_composable_setting_widgets.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/core/ptilo_viewport_checkpoint.dart';
import 'package:ptilo_flutter/features/reader/ptilo_feed_navigation_controls.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

part 'ptilo_discover_channels.dart';
part 'ptilo_discover_shelf_list.dart';
part 'ptilo_discover_sub_channel.dart';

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
    this.showBackButton = false,
    this.onBack,
    this.onSync,
    this.topBarBubble,
    this.desktopMoreMenu,
    this.initialSubChannel,
    this.shelfCheckpointId,
    this.active = true,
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
  final void Function(Rect? Function() anchorOf) onOpenLayoutPopover;
  final bool showBackButton;
  final VoidCallback? onBack;
  final VoidCallback? onSync;
  final Widget? topBarBubble;
  final Widget? desktopMoreMenu;
  final PtiloDiscoverChannel? initialSubChannel;
  final String? shelfCheckpointId;
  final bool active;
  final PtiloSettingsStore? settingsStore;

  @override
  State<PtiloDiscoverView> createState() => _PtiloDiscoverViewState();
}

class _PtiloDiscoverViewState extends State<PtiloDiscoverView>
    with RestorationMixin {
  late final _channelName = RestorableStringN(widget.initialSubChannel?.name);
  final _rankingPeriodName = RestorableString(
    PtiloDiscoverRankingPeriod.day.name,
  );
  PtiloDiscoverChannel? get _subChannel =>
      PtiloDiscoverChannel.values.asNameMap()[_channelName.value];
  set _subChannel(PtiloDiscoverChannel? channel) =>
      _channelName.value = channel?.name;
  PtiloDiscoverRankingPeriod get _rankingPeriod =>
      PtiloDiscoverRankingPeriod.values.asNameMap()[_rankingPeriodName.value] ??
      PtiloDiscoverRankingPeriod.day;
  set _rankingPeriod(PtiloDiscoverRankingPeriod period) =>
      _rankingPeriodName.value = period.name;
  PtiloShaftRankChannel? _shaftRankChannel;
  bool _isReordering = false;
  int _shelfResetGeneration = 0;
  int _shapeShuffleSeed = 0;
  late final PtiloFeedNavigationCoordinator _subFeedNav;
  List<PtiloArtworkItem> _subChannelItems = const [];

  String _subChannelStreamKey(PtiloDiscoverChannel channel) => switch (channel) {
    PtiloDiscoverChannel.recommend => 'recommend:all',
    PtiloDiscoverChannel.ranking =>
      'ranking:${_rankingPeriod.dimension.apiMode}:all',
    PtiloDiscoverChannel.following => 'following:all:all',
    PtiloDiscoverChannel.latest => 'discover:latest',
  };

  @override
  void initState() {
    super.initState();
    _subFeedNav = PtiloFeedNavigationCoordinator(
      workspaceController: widget.controller,
      streamKey: _subChannelStreamKey(
        widget.initialSubChannel ?? PtiloDiscoverChannel.recommend,
      ),
      settingsStore: widget.settingsStore,
      itemsProvider: () => _subChannelItems,
    );
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    _subFeedNav.syncTickerActive(context);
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
  String get restorationId => 'discover_navigation';

  @override
  void restoreState(RestorationBucket? oldBucket, bool initialRestore) {
    registerForRestoration(_channelName, 'channel');
    registerForRestoration(_rankingPeriodName, 'ranking_period');
  }

  @override
  void dispose() {
    _subFeedNav.dispose();
    _channelName.dispose();
    _rankingPeriodName.dispose();
    super.dispose();
  }

  void _setDiscoverState(VoidCallback callback) => setState(callback);

  Widget _buildDiscoverTitleRow(BuildContext context) => Row(
    mainAxisSize: MainAxisSize.min,
    children: [
      const PtiloPageBadge(PtiloTopBarPageIds.discover),
      const SizedBox(width: 8),
      Flexible(
        child: Text(
          PtiloTab.discover.label,
          maxLines: 1,
          overflow: TextOverflow.ellipsis,
          style: Theme.of(context).textTheme.headlineSmall?.copyWith(
            fontWeight: FontWeight.w800,
          ),
        ),
      ),
    ],
  );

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

  /// 仅保留用户或默认声明的真实布局跨度，绝不在退出编辑模式时强制篡改跨度导致回弹。
  List<PtiloMeWidgetPlacement> _resolveDesktopBentoPlacements(
    List<PtiloMeWidgetPlacement> visible,
  ) => visible;

  final _visitedChannels = <PtiloDiscoverChannel?>{};

  @override
  Widget build(BuildContext context) {
    final shaftChannel = _shaftRankChannel;
    if (shaftChannel != null) {
      return PtiloShaftRankView(
        controller: widget.controller,
        initialChannel: shaftChannel,
        onBack: () => setState(() => _shaftRankChannel = null),
        onOpenDetail: widget.onOpenDetail,
        onOpenArtist: widget.onOpenArtist,
        onOpenTagSearch: widget.onOpenTagSearch,
      );
    }
    _visitedChannels.add(_subChannel);
    return VenireRetainedTabSwitcher(
      index: _visitedChannels.toList().indexOf(_subChannel),
      children: [
        for (final channel in _visitedChannels)
          ExcludeFocus(
            excluding: channel != _subChannel,
            child: channel == null
                ? _buildShelfHomeView(context)
                : _buildSubChannelView(context, channel),
          ),
      ],
    );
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
    return LayoutBuilder(
      builder: (context, constraints) {
        final availableWidth =
            constraints.hasBoundedWidth &&
                constraints.maxWidth.isFinite &&
                constraints.maxWidth > 0
            ? constraints.maxWidth
            : MediaQuery.sizeOf(context).width;
        return _buildShelfHomeContentForWidth(context, availableWidth);
      },
    );
  }

  Widget _buildShelfHomeContentForWidth(
    BuildContext context,
    double availableWidth,
  ) {
    final c = widget.controller;
    final scheme = Theme.of(context).colorScheme;
    final isManualOverride = VenireViewportScope.isManualOverrideOf(context);
    final isCompact = isManualOverride
        ? VenireViewportScope.isCompactOf(context)
        : availableWidth < 600;
    final isMedium = !isCompact && availableWidth < 1024;
    final isExpanded = !isCompact && availableWidth >= 1024;
    // 发现页小组件默认跨度为 2x2 / 2x1，中等宽度（如桌面分栏打开右侧详情面板时）
    // 保持 2/4 偶数列响应式切换，避免 3 列导致右侧 1/3 留白。
    final columns = availableWidth < 720 ? 2 : 4;
    final cellHeight = isCompact ? 156.0 : (isMedium ? 150.0 : 162.0);
    final spacing = isCompact ? 10.0 : (isMedium ? 10.0 : 12.0);
    final horizontalPad = isCompact ? 14.0 : (isMedium ? 16.0 : 20.0);
    final hotWorks = c.activeHotShelfList;
    final monthlyWorks = c.activeMonthlyShelfList;
    final newWorks = c.discoverNewItems;
    final liveTags = c.trendingTags;

    final visiblePlacements = _activePlacements
        .where((p) {
          // Keep hidden cards in the editable snapshot so restore and undo
          // can reproduce the original order. The board filters them for display.
          if (_isReordering) return true;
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

    // 桌面端在可选货架（最新/特辑）为空被隐藏时，自动补齐非对称 Bento 跨度避免出现空洞或退回整行拉伸。
    final effectivePlacements = (isExpanded && !_isReordering)
        ? _resolveDesktopBentoPlacements(visiblePlacements)
        : visiblePlacements;

    final discoverPageSpecs = [
      PtiloHeaderActionSpec(
        id: 'feed',
        label: t.ptilo.feed,
        tooltip: '${t.ptilo.feed}（长按调整密度）',
        icon: PtiloVectorIcon(
          PtiloVectorIconData.listView,
          size: kPtiloActionIconSize,
        ),
        buttonLabel: (isCompact || isMedium) ? null : Text(t.ptilo.feed),
        onPressed: () =>
            setState(() => _subChannel = PtiloDiscoverChannel.recommend),
        onLongPressAnchored: widget.onOpenLayoutPopover,
      ),
      PtiloHeaderActionSpec(
        id: 'reorder',
        key: const ValueKey('ptilo_discover_reorder_btn'),
        label: '定制小组件布局',
        tooltip: '定制小组件布局',
        icon: VenireAutoGlyphIcon.fromIconData(
          _isReordering ? Icons.check_rounded : Icons.edit_outlined,
        ),
        selected: _isReordering,
        onPressed: () => setState(() => _isReordering = !_isReordering),
      ),
      PtiloHeaderActionSpec(
        id: 'search',
        key: const ValueKey('ptilo_discover_search_button'),
        label: t.ptilo.search,
        tooltip: t.ptilo.search,
        icon: PtiloVectorIcon(
          PtiloVectorIconData.search,
          size: kPtiloActionIconSize,
        ),
        onPressed: widget.onOpenSearch,
      ),
      PtiloHeaderActionSpec(
        id: 'refresh',
        label: t.ptilo.refresh,
        tooltip: t.ptilo.refresh,
        icon: PtiloVectorIcon(
          PtiloVectorIconData.refresh,
          size: kPtiloActionIconSize,
        ),
        onPressed: c.hydrateFromBackend,
      ),
      if (!isCompact)
        PtiloHeaderActionSpec(
          id: 'settings',
          key: const ValueKey('ptilo_desktop_settings_button'),
          label: t.ptilo.settings,
          tooltip: t.ptilo.settings,
          icon: PtiloVectorIcon(
            PtiloVectorIconData.settings,
            size: kPtiloActionIconSize,
          ),
          onPressed: widget.onOpenSettings,
        ),
    ];

    Widget buildDiscoverWidget(
      BuildContext context,
      VenireWidgetScope scope,
      Widget editControls,
    ) {
      final resolvedShape = VenireExpressiveShapes.resolve(
        scope.shapeToken,
        seedKey: scope.id,
        shuffleSeed: _shapeShuffleSeed,
      );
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
          final tagCount = liveTags.isNotEmpty
              ? liveTags.length
              : _discoverFallbackHotTags.length;
          Widget buildTagCard(int index) => liveTags.isNotEmpty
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
                );
          void openTag(int index) {
            if (liveTags.isNotEmpty) {
              widget.onOpenTagSearch(liveTags[index].tag);
            } else {
              widget.onOpenTagSearch(_discoverFallbackHotTags[index].$1);
            }
          }
          return VenireWidgetCardShell(
            cardKey: ValueKey('discover_widget_${scope.id}'),
            icon: Icons.local_offer_rounded,
            accentRole: WidgetAccentRole.tertiary,
            iconShape: M3EShapeKind.gem,
            title: t.ptilo.trending_tags,
            subtitle: t.ptilo
                .livetags_isnotempty_livetags_length_fallbackhottags_length_featured_hot_tags(
                  ph1: tagCount,
                ),
            isEditing: scope.isEditing,
            surfaceStyle: scope.surfaceStyle,
            chromeMode: scope.chromeMode,
            shapeToken: scope.shapeToken,
            seedKey: scope.id,
            useCardLayoutScope: true,
            onOpenFullView: widget.onOpenSearch,
            openFullViewTooltip: t.ptilo.expand_full_page,
            editControls: editControls,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                if (scope.isAmbient) ...[
                  Row(
                    children: [
                      M3EShapeContainer(
                        kind: resolvedShape ?? M3EShapeKind.gem,
                        width: 26,
                        height: 26,
                        color: scheme.tertiary,
                        child: Center(
                          child: GlyphIcon(
                            AppGlyphs.sell,
                            size: 14,
                            color: scheme.onTertiary,
                          ),
                        ),
                      ),
                      const SizedBox(width: 7),
                      Flexible(
                        child: Text(
                          t.ptilo.trending_tags,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: Theme.of(context).textTheme.labelLarge
                              ?.copyWith(
                                fontWeight: FontWeight.w900,
                                color: scheme.onTertiaryContainer,
                              ),
                        ),
                      ),
                      const Spacer(),
                      InkWell(
                        borderRadius: BorderRadius.circular(999),
                        onTap: widget.onOpenSearch,
                        child: Container(
                          padding: const EdgeInsets.symmetric(
                            horizontal: 8,
                            vertical: 3,
                          ),
                          decoration: ShapeDecoration(
                            color: scheme.surface.withValues(alpha: 0.72),
                            shape: VenireShapes.pillShape,
                          ),
                          child: Text(
                            '探索 $tagCount →',
                            style: Theme.of(context).textTheme.labelSmall
                                ?.copyWith(
                                  fontWeight: FontWeight.w800,
                                  color: scheme.onTertiaryContainer,
                                ),
                          ),
                        ),
                      ),
                    ],
                  ),
                  const SizedBox(height: 8),
                ],
                Expanded(
                  child: (scope.isMedium && tagCount >= 4)
                      ? GridView.builder(
                          physics: const NeverScrollableScrollPhysics(),
                          gridDelegate:
                              const SliverGridDelegateWithFixedCrossAxisCount(
                                crossAxisCount: 2,
                                mainAxisSpacing: 8,
                                crossAxisSpacing: 8,
                                childAspectRatio: 1.75,
                              ),
                          itemCount: tagCount.clamp(0, 4),
                          itemBuilder: (_, index) => InkWell(
                            borderRadius: BorderRadius.circular(16),
                            onTap: () => openTag(index),
                            child: buildTagCard(index),
                          ),
                        )
                      : VenireExpressiveCarousel.uncontained(
                          itemExtent: 124,
                          shrinkExtent: 56,
                          borderRadius: BorderRadius.circular(16),
                          onTap: openTag,
                          children: [
                            for (var index = 0; index < tagCount; index++)
                              buildTagCard(index),
                          ],
                        ),
                ),
              ],
            ),
          );
        case PtiloDiscoverWidgetIds.hottest:
          void openHotRanking() {
            setState(() {
              _rankingPeriod = PtiloDiscoverRankingPeriod.day;
              _subChannel = PtiloDiscoverChannel.ranking;
            });
            c.setActiveRanking(PtiloRankingDimension.day);
          }
          return VenireWidgetCardShell(
            cardKey: ValueKey('discover_widget_${scope.id}'),
            icon: Icons.favorite_rounded,
            accentRole: WidgetAccentRole.primary,
            iconShape: M3EShapeKind.sunny,
            title: t.ptilo.hottest_now,
            subtitle: t.ptilo
                .trending_artworks_bookmarked_in_real_time_hotworks_length(
                  ph1: hotWorks.length,
                ),
            isEditing: scope.isEditing,
            surfaceStyle: scope.surfaceStyle,
            chromeMode: scope.chromeMode,
            shapeToken: scope.shapeToken,
            seedKey: scope.id,
            useCardLayoutScope: true,
            onOpenFullView: openHotRanking,
            openFullViewTooltip: t.ptilo.expand_full_page,
            editControls: editControls,
            child: _DiscoverHottestHeroBento(
              items: hotWorks,
              controller: c,
              badgeShape: resolvedShape ?? M3EShapeKind.sunny,
              onOpenDetail: (art) => widget.onOpenDetail(art),
              onOpenArtist: widget.onOpenArtist,
              onOpenFullRanking: openHotRanking,
            ),
          );
        case PtiloDiscoverWidgetIds.monthly:
          void openMonthlyRanking() {
            setState(() {
              _rankingPeriod = PtiloDiscoverRankingPeriod.month;
              _subChannel = PtiloDiscoverChannel.ranking;
            });
            c.setActiveRanking(PtiloRankingDimension.month);
          }
          return VenireWidgetCardShell(
            cardKey: ValueKey('discover_widget_${scope.id}'),
            icon: Icons.auto_awesome_rounded,
            accentRole: WidgetAccentRole.secondary,
            iconShape: M3EShapeKind.flower,
            title: t.ptilo.most_bookmarked_this_month,
            subtitle: t.ptilo
                .curator_picks_monthly_high_quality_selection_monthlyworks_length(
                  ph1: monthlyWorks.length,
                ),
            isEditing: scope.isEditing,
            surfaceStyle: scope.surfaceStyle,
            chromeMode: scope.chromeMode,
            shapeToken: scope.shapeToken,
            seedKey: scope.id,
            useCardLayoutScope: true,
            onOpenFullView: openMonthlyRanking,
            openFullViewTooltip: t.ptilo.expand_full_page,
            editControls: editControls,
            child: _DiscoverMonthlyCuratedBento(
              items: monthlyWorks,
              controller: c,
              badgeShape: resolvedShape ?? M3EShapeKind.flower,
              onOpenDetail: (art) => widget.onOpenDetail(art),
              onOpenArtist: widget.onOpenArtist,
              onOpenFullMonthly: openMonthlyRanking,
            ),
          );
        case PtiloDiscoverWidgetIds.latest:
          void openLatest() =>
              setState(() => _subChannel = PtiloDiscoverChannel.latest);
          return VenireWidgetCardShell(
            cardKey: ValueKey('discover_widget_${scope.id}'),
            icon: Icons.bolt_rounded,
            accentRole: WidgetAccentRole.tertiary,
            iconShape: M3EShapeKind.softBurst,
            title: t.ptilo.latest_artworks,
            subtitle: t.ptilo
                .site_wide_realtime_submission_feed_newworks_length(
                  ph1: newWorks.length,
                ),
            isEditing: scope.isEditing,
            surfaceStyle: scope.surfaceStyle,
            chromeMode: scope.chromeMode,
            shapeToken: scope.shapeToken,
            seedKey: scope.id,
            useCardLayoutScope: true,
            onOpenFullView: openLatest,
            openFullViewTooltip: t.ptilo.expand_full_page,
            editControls: editControls,
            child: _DiscoverLatestPulseStrip(
              items: newWorks,
              controller: c,
              badgeShape: resolvedShape ?? M3EShapeKind.softBurst,
              onOpenDetail: (art) => widget.onOpenDetail(art),
              onOpenArtist: widget.onOpenArtist,
              onOpenAllLatest: openLatest,
            ),
          );
        case PtiloDiscoverWidgetIds.pixivision:
          return VenireWidgetCardShell(
            cardKey: ValueKey('discover_widget_${scope.id}'),
            icon: Icons.article_rounded,
            accentRole: WidgetAccentRole.primary,
            iconShape: M3EShapeKind.arch,
            title: t.ptilo.special_pixivision,
            subtitle: t.ptilo
                .controller_spotlightarticles_length_featured_illustration_specials(
                  ph1: c.spotlightArticles.length,
                ),
            isEditing: scope.isEditing,
            surfaceStyle: scope.surfaceStyle,
            chromeMode: scope.chromeMode,
            shapeToken: scope.shapeToken,
            seedKey: scope.id,
            useCardLayoutScope: true,
            editControls: editControls,
            child: c.spotlightArticles.isEmpty
                ? Center(
                    child: Text(
                      '暂无特辑内容',
                      style: Theme.of(context).textTheme.bodySmall
                          ?.copyWith(color: scheme.onSurfaceVariant),
                    ),
                  )
                : Stack(
                    fit: StackFit.expand,
                    children: [
                      VenireExpressiveCarousel.multiBrowse(
                        borderRadius: BorderRadius.circular(24),
                        onTap: (index) => widget.onOpenTagSearch(
                          c.spotlightArticles[index].title,
                        ),
                        children: [
                          for (final article in c.spotlightArticles)
                            PtiloSpotlightArticleCard(
                              article: article,
                              client: c.client,
                              onTap: () =>
                                  widget.onOpenTagSearch(article.title),
                            ),
                        ],
                      ),
                      Positioned(
                        top: 10,
                        left: 10,
                        child: IgnorePointer(
                          child: Row(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              M3EShapeContainer(
                                kind: resolvedShape ?? M3EShapeKind.arch,
                                width: 28,
                                height: 28,
                                color: scheme.primary,
                                child: Center(
                                  child: GlyphIcon(
                                    AppGlyphs.article,
                                    size: 14,
                                    color: scheme.onPrimary,
                                  ),
                                ),
                              ),
                              const SizedBox(width: 6),
                              Container(
                                padding: const EdgeInsets.symmetric(
                                  horizontal: 10,
                                  vertical: 4,
                                ),
                                decoration: ShapeDecoration(
                                  color: scheme.primaryContainer.withValues(
                                    alpha: 0.92,
                                  ),
                                  shape: VenireShapes.pillShape,
                                ),
                                child: Text(
                                  'PIXIVISION 特辑',
                                  style: Theme.of(context).textTheme.labelSmall
                                      ?.copyWith(
                                        color: scheme.onPrimaryContainer,
                                        fontWeight: FontWeight.w900,
                                        letterSpacing: 0.4,
                                      ),
                                ),
                              ),
                            ],
                          ),
                        ),
                      ),
                    ],
                  ),
          );
        case PtiloDiscoverWidgetIds.shaftRanks:
          return VenireWidgetCardShell(
            cardKey: ValueKey('discover_widget_${scope.id}'),
            icon: Icons.emoji_events_rounded,
            accentRole: WidgetAccentRole.primary,
            iconShape: M3EShapeKind.clover8Leaf,
            title: 'Shaft 精选榜单',
            subtitle: '画师总榜 · 画师均赞 · 人气画师 · 系列榜 · 专题榜',
            isEditing: scope.isEditing,
            surfaceStyle: scope.surfaceStyle,
            chromeMode: scope.chromeMode,
            shapeToken: scope.shapeToken,
            seedKey: scope.id,
            useCardLayoutScope: true,
            onOpenFullView: () => setState(
              () => _shaftRankChannel = PtiloShaftRankChannel.artistTotal,
            ),
            openFullViewTooltip: t.ptilo.expand_full_page,
            editControls: editControls,
            child: PtiloDiscoverShaftRanksBento(
              badgeShape: resolvedShape ?? M3EShapeKind.clover8Leaf,
              onOpenChannel: (ch) => setState(() => _shaftRankChannel = ch),
            ),
          );
        default:
          return const SizedBox.shrink();
      }
    }

    final discoverTitleRow = _buildDiscoverTitleRow(context);

    final slivers = <Widget>[
      SliverPadding(
        padding: EdgeInsets.fromLTRB(
          horizontalPad,
          isCompact ? 10 : kPtiloDesktopHeaderInset,
          horizontalPad,
          14,
        ),
        sliver: SliverToBoxAdapter(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              PtiloTopBarPageHost<void>(
                pageId: PtiloTopBarPageIds.discover,
                settingsStore: widget.settingsStore,
                showBrandBar: isCompact,
                showBackButton: widget.showBackButton,
                onBack: widget.onBack,
                brandTitle: PtiloTab.discover.label,
                brandLeading: discoverTitleRow,
                sectionHeaderTitle: PtiloTab.discover.label,
                supportsMergeRows: false,
                brandRowSpacing: 10,
                topBarBubble: widget.topBarBubble,
                onSync: widget.onSync ?? c.triggerCloudSync,
                onOpenSettings: widget.onOpenSettings,
                onOpenSearch: widget.onOpenSearch,
                onSubmitSearch: widget.onOpenTagSearch,
                onOpenQuickReview: widget.onOpenQuickReview,
                onRefresh: c.hydrateFromBackend,
                pageActionSpecs: discoverPageSpecs,
                maxVisibleActions: isCompact && availableWidth < 390
                    ? 3
                    : (isExpanded ? 5 : 4),
                actionHeight: kPtiloActionButtonSize,
                desktopLeading: isCompact
                    ? null
                    : Padding(
                        padding: const EdgeInsetsDirectional.only(end: 8),
                        child: PtiloWorkspaceTitleAnchor(
                          child: discoverTitleRow,
                        ),
                      ),
                desktopTrailing: isExpanded ? widget.desktopMoreMenu : null,
              ),
              if (context.isVenireEnergyTheme)
                VenireEnergyHeaderHorizon(
                  active: widget.active && c.loadingDiscoverShelves,
                  height: 2.5,
                ),
              if (_isReordering) ...[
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
                      icon: const GlyphIcon(AppGlyphs.shuffle, size: 14),
                      label: const Text('随机换形'),
                    ),
                    TextButton(
                      key: const ValueKey('ptilo_discover_reorder_reset'),
                      onPressed: _resetPlacements,
                      child: const Text('重置默认'),
                    ),
                    FilledButton.tonal(
                      key: const ValueKey('ptilo_discover_reorder_done'),
                      onPressed: () => setState(() => _isReordering = false),
                      child: const Text('完成'),
                    ),
                  ],
                ),
              ],
            ],
          ),
        ),
      ),
      if (widget.settingsStore != null)
        SliverPadding(
          padding: EdgeInsets.symmetric(horizontal: horizontalPad),
          sliver: SliverToBoxAdapter(
            child: PtiloPageTopWidgetBoard(
              pageId: 'discover',
              store: widget.settingsStore!,
              controller: c,
              onOpenSettings: widget.onOpenSettings,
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
            placements: effectivePlacements,
            isEditing: _isReordering,
            columns: columns,
            cellHeight: cellHeight,
            spacing: spacing,
            shapeShuffleSeed: _shapeShuffleSeed,
            moveUpTooltip: t.ptilo.move_forward,
            moveDownTooltip: t.ptilo.move_back,
            titleResolver: (id) => switch (id) {
              PtiloDiscoverWidgetIds.hotTags => t.ptilo.trending_tags,
              PtiloDiscoverWidgetIds.hottest => t.ptilo.hottest_now,
              PtiloDiscoverWidgetIds.monthly =>
                t.ptilo.most_bookmarked_this_month,
              PtiloDiscoverWidgetIds.latest => t.ptilo.latest_artworks,
              PtiloDiscoverWidgetIds.pixivision => t.ptilo.special_pixivision,
              PtiloDiscoverWidgetIds.shaftRanks => 'Shaft 精选榜单',
              _ => id,
            },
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
    ];
    Widget scrollView(ScrollController controller) => CustomScrollView(
      controller: controller,
      key: const ValueKey('ptilo_discover_page'),
      restorationId: 'shelf_scroll',
      physics: const AlwaysScrollableScrollPhysics(),
      slivers: slivers,
    );
    return PtiloViewportCheckpoint(
      client: c.client,
      storageId: widget.shelfCheckpointId,
      visible: widget.active && _subChannel == null && !c.isBootstrapping,
      resetGeneration: _shelfResetGeneration,
      builder: (controller) => VenireTopEdgeRefresh(
        pullDistance: 160,
        onRefresh: () {
          setState(() => _shelfResetGeneration++);
          return c.refreshDiscoverShelves();
        },
        child: isExpanded
            ? Align(
                alignment: Alignment.topCenter,
                child: ConstrainedBox(
                  constraints: const BoxConstraints(maxWidth: 1240),
                  child: scrollView(controller),
                ),
              )
            : scrollView(controller),
      ),
    );
  }
}
