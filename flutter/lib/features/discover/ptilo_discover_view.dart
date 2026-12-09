import 'package:flutter/material.dart' hide WidgetSpan;
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_widget_board/venire_widget_board.dart';
import 'package:venire_widget_grid/venire_widget_grid.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/discover/ptilo_social_feed_layout.dart';
import 'package:ptilo_flutter/features/search/ptilo_collection_filter_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_customizer.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/core/ptilo_viewport_checkpoint.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

part 'ptilo_discover_channels.dart';
part 'ptilo_discover_shelf_list.dart';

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
  bool _isReordering = false;
  int _shelfResetGeneration = 0;
  int _shapeShuffleSeed = 0;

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
    _channelName.dispose();
    _rankingPeriodName.dispose();
    super.dispose();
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

  /// 仅保留用户或默认声明的真实布局跨度，绝不在退出编辑模式时强制篡改跨度导致回弹。
  List<PtiloMeWidgetPlacement> _resolveDesktopBentoPlacements(
    List<PtiloMeWidgetPlacement> visible,
  ) => visible;

  final _visitedChannels = <PtiloDiscoverChannel?>{};

  @override
  Widget build(BuildContext context) {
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

    // 桌面端在可选货架（最新/特辑）为空被隐藏时，自动补齐非对称 Bento 跨度避免出现空洞或退回整行拉伸。
    final effectivePlacements = (!isCompact && !_isReordering)
        ? _resolveDesktopBentoPlacements(visiblePlacements)
        : visiblePlacements;

    final headerConfig = loadPtiloTopBarCustomization(
      widget.settingsStore,
    ).resolveForPage(PtiloTopBarPageIds.discover);
    final topBarSpecs = buildPtiloDefaultTopBarSpecs(
      onSync: widget.onSync ?? c.triggerCloudSync,
      onOpenSettings: widget.onOpenSettings,
      onOpenSearch: widget.onOpenSearch,
      onOpenQuickReview: widget.onOpenQuickReview,
      onRefresh: c.hydrateFromBackend,
    );
    final discoverPageSpecs = [
      PtiloHeaderActionSpec(
        id: 'feed',
        label: t.ptilo.feed,
        tooltip: '${t.ptilo.feed}（长按调整密度）',
        icon: PtiloVectorIcon(
          PtiloVectorIconData.listView,
          size: kPtiloActionIconSize,
        ),
        buttonLabel: isCompact ? null : Text(t.ptilo.feed),
        onPressed: () =>
            setState(() => _subChannel = PtiloDiscoverChannel.recommend),
        onLongPressAnchored: widget.onOpenLayoutPopover,
      ),
      PtiloHeaderActionSpec(
        id: 'reorder',
        key: const ValueKey('ptilo_discover_reorder_btn'),
        label: '定制小组件布局',
        tooltip: '定制小组件布局',
        icon: Icon(_isReordering ? Icons.check_rounded : Icons.edit_outlined),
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
    final store = widget.settingsStore;
    void openDiscoverCustomizer() {
      if (store == null) return;
      showPtiloTopBarCustomizer(
        context,
        settingsStore: store,
        pageId: PtiloTopBarPageIds.discover,
        pageTitle: PtiloTopBarPageIds.labelOf(PtiloTopBarPageIds.discover),
        topBarSpecs: topBarSpecs,
        pageActionSpecs: discoverPageSpecs,
        showBrandBarPreview: isCompact,
        supportsMergeRows: false,
        sectionHeaderTitle: PtiloTab.discover.label,
      );
    }

    Widget buildMobileBrandBar() => Padding(
      padding: const EdgeInsets.only(bottom: 10),
      child: PtiloMobileBrandTopBar(
        config: headerConfig,
        actionSpecs: topBarSpecs,
        workspaceBubble: widget.topBarBubble,
        onOpenSearch: widget.onOpenSearch,
        onSubmitSearch: widget.onOpenTagSearch,
        onOpenCustomize: store != null ? openDiscoverCustomizer : null,
        leading: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            const PtiloBrandLogo(size: 30),
            const SizedBox(width: 8),
            Text(
              'Ptilo',
              style: Theme.of(context).textTheme.titleMedium
                  ?.copyWith(fontWeight: FontWeight.w800),
            ),
          ],
        ),
      ),
    );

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
                          child: Icon(
                            Icons.tag_rounded,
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
                                  child: Icon(
                                    Icons.article_rounded,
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
        default:
          return const SizedBox.shrink();
      }
    }

    final slivers = <Widget>[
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
              GestureDetector(
                behavior: HitTestBehavior.translucent,
                onLongPress: store != null ? openDiscoverCustomizer : null,
                onSecondaryTap: store != null ? openDiscoverCustomizer : null,
                child: Row(
                  children: [
                    PtiloWorkspaceTitleAnchor(
                      child: Row(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          if (Theme.of(context).extension<VenireEnergyTheme>() != null)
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
                        ],
                      ),
                    ),
                    const SizedBox(width: 8),
                    Expanded(
                      child: Align(
                        alignment: AlignmentDirectional.centerEnd,
                        child: () {
                          final actionGroup = PtiloCustomizableActionGroup(
                            specs: discoverPageSpecs,
                            rules: headerConfig.pageActions,
                            size: ConnectedButtonSize.s,
                            height: kPtiloActionButtonSize,
                            maxVisibleItems: isCompact ? 4 : 5,
                            onOpenCustomize:
                                store != null ? openDiscoverCustomizer : null,
                          );
                          return headerConfig.pageActions.isNotEmpty
                              ? SingleChildScrollView(
                                  scrollDirection: Axis.horizontal,
                                  child: actionGroup,
                                )
                              : actionGroup;
                        }(),
                      ),
                    ),
                    if (widget.desktopMoreMenu != null && !isCompact) ...[
                      const SizedBox(width: 8),
                      widget.desktopMoreMenu!,
                    ],
                  ],
                ),
              ),
              if (Theme.of(context).extension<VenireEnergyTheme>() != null) ...[
                const SizedBox(height: 10),
                const VenireEnergyHeaderHorizon(
                  scene: VenireEnergyScene.spectrumShiftRibbon,
                  height: 3.5,
                ),
              ],
              if (_isReordering) ...[
                const SizedBox(height: 10),
                VenireAdaptiveActionBanner(
                  leading: Icon(
                    Icons.dashboard_customize_rounded,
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
                      icon: const Icon(Icons.shuffle_rounded, size: 14),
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
              PtiloDiscoverWidgetIds.monthly => t.ptilo.most_bookmarked_this_month,
              PtiloDiscoverWidgetIds.latest => t.ptilo.latest_artworks,
              PtiloDiscoverWidgetIds.pixivision => t.ptilo.special_pixivision,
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
        child: isCompact
            ? scrollView(controller)
            : Align(
                alignment: Alignment.topCenter,
                child: ConstrainedBox(
                  constraints: const BoxConstraints(maxWidth: 1240),
                  child: scrollView(controller),
                ),
              ),
      ),
    );
  }

  Widget _buildSubChannelView(
    BuildContext context,
    PtiloDiscoverChannel channel,
  ) {
    final store = widget.settingsStore;
    if (store == null) return _buildSubChannelContent(context, channel);
    return ListenableBuilder(
      listenable: store,
      builder: (context, _) => _buildSubChannelContent(context, channel),
    );
  }

  Widget _buildSubChannelContent(
    BuildContext context,
    PtiloDiscoverChannel channel,
  ) {
    final c = widget.controller;
    final scheme = Theme.of(context).colorScheme;
    final isCompact = MediaQuery.sizeOf(context).width < 600;
    final horizontalPad = isCompact ? 14.0 : 20.0;
    final subScopeKey = 'discover_ch:${channel.name}';
    final rawItems = switch (channel) {
      PtiloDiscoverChannel.recommend => c.visibleFeedArtworks,
      PtiloDiscoverChannel.ranking =>
        c.rankingItems.isNotEmpty
            ? c.rankingItems
            : (_rankingPeriod == PtiloDiscoverRankingPeriod.month
                  ? c.activeMonthlyShelfList
                  : c.activeHotShelfList),
      PtiloDiscoverChannel.following =>
        c.activeFollowingList.isNotEmpty
            ? c.activeFollowingList
            : c.visibleFeedArtworks,
      PtiloDiscoverChannel.latest =>
        c.discoverNewItems.isNotEmpty
            ? c.discoverNewItems
            : c.visibleFeedArtworks,
    };
    final items = c.filterCollectionWithUnified(
      scope: 'discover_${channel.name}',
      scopeKey: subScopeKey,
      items: rawItems,
    );

    return CustomScrollView(
      key: const ValueKey('ptilo_discover_subchannel_page'),
      restorationId: 'channel_${channel.name}_scroll',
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
                  PtiloMobileBrandTopBar(
                    config: loadPtiloTopBarCustomization(
                      widget.settingsStore,
                    ).resolveForPage(PtiloTopBarPageIds.discover),
                    actionSpecs: buildPtiloDefaultTopBarSpecs(
                      onSync: widget.onSync ?? c.triggerCloudSync,
                      onOpenSettings: widget.onOpenSettings,
                      onOpenSearch: widget.onOpenSearch,
                      onOpenQuickReview: widget.onOpenQuickReview,
                      onRefresh: c.hydrateFromBackend,
                    ),
                    workspaceBubble: widget.topBarBubble,
                    onOpenSearch: widget.onOpenSearch,
                    onSubmitSearch: widget.onOpenTagSearch,
                    leading: Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        const PtiloBrandLogo(size: 30),
                        const SizedBox(width: 8),
                        Text(
                          'Ptilo',
                          style: Theme.of(context).textTheme.titleMedium
                              ?.copyWith(fontWeight: FontWeight.w800),
                        ),
                      ],
                    ),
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
                            onPressed: () => setState(() => _subChannel = null),
                            icon: const Icon(
                              Icons.arrow_back_rounded,
                              size: 20,
                            ),
                          ),
                          const SizedBox(width: 8),
                          ConnectedButtonGroup.singleSelect<
                            PtiloDiscoverChannel
                          >(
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
                      ConnectedButtonGroup(
                        size: ConnectedButtonSize.s,
                        height: kPtiloConnectedTabHeight,
                        items: [
                          ConnectedButtonItem(
                            icon: PtiloVectorIcon(
                              PtiloVectorIconData.play,
                              size: 18,
                            ),
                            tooltip: t.ptilo.quick_review,
                            onPressed: widget.onOpenQuickReview,
                          ),
                          ConnectedButtonItem(
                            icon: PtiloVectorIcon(
                              c.layoutMode == PtiloFeedLayoutMode.grid
                                  ? PtiloVectorIconData.gridView
                                  : PtiloVectorIconData.listView,
                              size: 18,
                            ),
                            tooltip: '切换布局（长按调整密度）',
                            onPressed: c.cycleLayoutMode,
                            onLongPressAnchored: widget.onOpenLayoutPopover,
                          ),
                          ConnectedButtonItem(
                            icon: PtiloVectorIcon(
                              PtiloVectorIconData.refresh,
                              size: 18,
                            ),
                            tooltip: t.ptilo.refresh,
                            onPressed: () => switch (channel) {
                              PtiloDiscoverChannel.ranking => c.loadRankingFeed(
                                _rankingPeriod.dimension,
                                refresh: true,
                              ),
                              PtiloDiscoverChannel.recommend =>
                                c.loadRecommendFeed(refresh: true),
                              PtiloDiscoverChannel.following =>
                                c.loadFollowingFeed(refresh: true),
                              PtiloDiscoverChannel.latest =>
                                c.hydrateFromBackend(),
                            },
                          ),
                        ],
                      ),
                    ];
                    final filterButton = PtiloCollectionFilterButton(
                      controller: c,
                      scopeKey: subScopeKey,
                      title: channel.label,
                      subtitle: '共享搜索筛选全部能力，在当前发现子频道内即时过滤',
                      totalCount: rawItems.length,
                      compact: isCompact,
                    );
                    trailingItems.addAll([const SizedBox(width: 6), filterButton]);
                    final trailing = Wrap(
                      spacing: 6,
                      runSpacing: 6,
                      crossAxisAlignment: WrapCrossAlignment.center,
                      children: [trailingItems[0], trailingItems[2], filterButton],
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
                    child:
                        ConnectedButtonGroup.singleSelect<
                          PtiloDiscoverRankingPeriod
                        >(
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
                if (c.collectionFilterFor(subScopeKey).isActive) ...[
                  const SizedBox(height: 8),
                  PtiloCollectionActiveFilterChips(
                    controller: c,
                    scopeKey: subScopeKey,
                    totalCount: rawItems.length,
                    filteredCount: items.length,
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
              final spacing = resolvePtiloGridSpacing(context, fallback: 10);
              Widget buildCard(PtiloArtworkItem art) => PtiloOverlayArtworkCard(
                artwork: art,
                onOpenInBubble: () => c.pinArtworkToBubble(art),
                client: c.client,
                sourcePrefix: 'discover_ch_${channel.name}',
                bookmarkCue: c.bookmarkCue,
                bookmarked: c.bookmarkedIds.contains(art.id),
                isKept: c.keptIds.contains(art.numericId),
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
                onOpenArtist: () =>
                    widget.onOpenArtist(art.artistId, art.artistName),
                onQuickDownload: () => c.enqueueDownload(art),
                onToggleFavoriteTag: c.toggleFavoriteTag,
                onToggleMuteTag: (tag) => c.mutedTags.contains(tag)
                    ? c.removeMuteTag(tag)
                    : c.addMuteTag(tag),
                onSearchTagFromMenu: widget.onOpenTagSearch,
              );
              if (c.layoutMode == PtiloFeedLayoutMode.stream) {
                return buildPtiloStandardSocialFeedSliver(
                  context,
                  items: items,
                  width: constraints.crossAxisExtent,
                  spacing: spacing,
                  client: c.client,
                  sourcePrefix: 'discover_ch_${channel.name}',
                  bookmarkCue: c.bookmarkCue,
                  isBookmarked: (art) => c.bookmarkedIds.contains(art.id),
                  isKept: (art) => c.keptIds.contains(art.numericId),
                  favoriteTags: c.favoriteTags,
                  blockedTags: c.mutedTags.toSet(),
                  onOpenDetail: (art) => widget.onOpenDetail(art),
                  onOpenPage: (art, idx) => widget.onOpenDetail(art, page: idx),
                  onToggleBookmark: c.toggleBookmark,
                  onToggleKeep: c.toggleKeep,
                  onOpenArtist: widget.onOpenArtist,
                  onQuickDownload: c.enqueueDownload,
                  onToggleFavoriteTag: c.toggleFavoriteTag,
                  onToggleMuteTag: (tag) => c.mutedTags.contains(tag)
                      ? c.removeMuteTag(tag)
                      : c.addMuteTag(tag),
                  onSearchTagFromMenu: widget.onOpenTagSearch,
                  onOpenInBubble: c.pinArtworkToBubble,
                );
              }
              final cols = resolvePtiloWaterfallColumns(
                context,
                width: constraints.crossAxisExtent,
                layoutMode: c.layoutMode,
                densityOffset: c.densityOffset,
              );
              return PtiloSliverMasonryGrid<PtiloArtworkItem>(
                items: items,
                columnCount: cols,
                mainAxisSpacing: spacing,
                crossAxisSpacing: spacing,
                itemBuilder: (context, art, _) => buildCard(art),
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
                  PtiloDiscoverChannel.ranking => c.loadRankingFeed(
                    _rankingPeriod.dimension,
                  ),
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
