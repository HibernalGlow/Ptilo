import 'package:flutter/material.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_extra_pages_and_panes.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_unified_collection_filter_sheet.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/discover/ptilo_social_feed_layout.dart';
import 'package:ptilo_flutter/features/discover/ptilo_recommendation_paging.dart';
import 'package:ptilo_flutter/features/discover/ptilo_recommendation_history_page.dart';
import 'package:ptilo_flutter/features/reader/ptilo_feed_navigation_controls.dart';
import 'package:ptilo_flutter/features/search/ptilo_collection_filter_bar.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_page_badge.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_host.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher.dart';
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

final List<(String, String, Color)> _recommendFallbackHotTags = [
  (t.ptilo.original, '#オリジナル', const Color(0xFF47573D)),
  (t.ptilo.landscape_2, t.ptilo.landscape, const Color(0xFF1E5E63)),
  (t.ptilo.girls_2, t.ptilo.girls, const Color(0xFF3E631D)),
  (t.ptilo.arknights, '#アークナイツ', const Color(0xFF4F5D75)),
];

/// 1:1 复刻原版 `PtiloRecommendPage.kt`（`05_recommend_works.png`）：
/// - 顶栏：连通胶囊分段（推荐内容 / 热门标签 / 可选 R-18）+ 右侧操作簇（布局/透镜/▶回顾/18+/刷新）
/// - 今日排行榜横栏：无边框 `surfaceContainerLow` 24dp 容器 + 异形排名徽章（#1 cookie7Sided / #2 flower / #3 softBurst）
/// - 自适应真瀑布流 + 热门标签视觉网格 + 小说透镜内联视图
class PtiloRecommendView extends StatefulWidget {
  const PtiloRecommendView({
    super.key,
    required this.controller,
    this.settingsStore,
    required this.onOpenDetail,
    required this.onOpenArtist,
    required this.onOpenTagSearch,
    required this.onOpenRanking,
    required this.onOpenQuickReview,
    required this.onOpenSearch,
    required this.onOpenSettings,
    required this.onOpenLayoutPopover,
    this.desktopMoreMenu,
    required this.onOpenR18,
    this.showBackButton = false,
    this.onBack,
  });

  final PtiloWorkspaceController controller;
  final PtiloSettingsStore? settingsStore;
  final bool showBackButton;
  final VoidCallback? onBack;
  final void Function(PtiloArtworkItem art, {int page}) onOpenDetail;
  final void Function(String artistId, String artistName) onOpenArtist;
  final ValueChanged<String> onOpenTagSearch;
  final VoidCallback onOpenRanking;
  final VoidCallback onOpenQuickReview;
  final VoidCallback onOpenSearch;
  final VoidCallback onOpenSettings;
  final void Function(Rect? Function() anchorOf) onOpenLayoutPopover;
  final Widget? desktopMoreMenu;
  final VoidCallback onOpenR18;

  @override
  State<PtiloRecommendView> createState() => _PtiloRecommendViewState();
}

class _PtiloRecommendViewState extends State<PtiloRecommendView> {
  int _pageIndex = 0;
  late final PtiloFeedNavigationCoordinator _feedNav;
  List<PtiloArtworkItem> _latestWorks = const [];

  String _recommendStreamKey(PtiloMediaLens lens) => switch (lens) {
    PtiloMediaLens.all => 'recommend:all',
    PtiloMediaLens.novel => 'recommend:novel',
    _ => 'recommend:illust',
  };

  @override
  void initState() {
    super.initState();
    _feedNav = PtiloFeedNavigationCoordinator(
      workspaceController: widget.controller,
      streamKey: _recommendStreamKey(widget.controller.mediaLens),
      fallbackStreamKeys: const ['recommend:all'],
      settingsStore: widget.settingsStore,
      itemsProvider: () => _latestWorks,
      onRequestMore: () async {
        final before = widget.controller.visibleFeedArtworks.length;
        await widget.controller.loadRecommendFeed();
        return widget.controller.visibleFeedArtworks.length > before;
      },
    );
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
    final store = widget.settingsStore;
    final works = c.visibleFeedArtworks;
    _latestWorks = works;
    _feedNav.sync(
      streamKey: _recommendStreamKey(c.mediaLens),
      fallbackStreamKeys: const ['recommend:all'],
      itemsProvider: () => _latestWorks,
      onRequestMore: () async {
        final before = c.visibleFeedArtworks.length;
        await c.loadRecommendFeed();
        return c.visibleFeedArtworks.length > before;
      },
    );
    final rankStripItems =
        (c.rankingItems.isNotEmpty ? c.rankingItems : c.activeHotShelfList)
            .take(12)
            .toList(growable: false);
    final isNovelLens = c.mediaLens == PtiloMediaLens.novel;

    final tabs = <PtiloHeaderTabOption<int>>[
      PtiloHeaderTabOption<int>(
        value: 0,
        label: '推荐内容',
        iconBuilder: (selected) => PtiloVectorIcon(
          PtiloVectorIconData.recommend,
          size: 18,
          filled: selected,
          animated: true,
        ),
      ),
      PtiloHeaderTabOption<int>(
        value: 1,
        label: t.ptilo.hot_tags,
        iconBuilder: (selected) => PtiloVectorIcon(
          PtiloVectorIconData.label,
          size: 18,
          filled: selected,
          animated: true,
        ),
      ),
    ];

    final effectivePage = _pageIndex.clamp(0, tabs.length - 1);

    return PtiloRecommendationPaging(
      enabled: c.autoLoadMoreRecommendations && effectivePage == 0,
      onMore: () {
        if (isNovelLens) {
          c.loadAuxiliaryRecommendations(
            PtiloRecommendationType.novel,
            more: true,
          );
        } else if (c.recommendNextCursor != null) {
          c.loadRecommendFeed();
        }
      },
      child: VenireTopEdgeRefresh(
        onRefresh: () => isNovelLens
            ? c.loadAuxiliaryRecommendations(
                PtiloRecommendationType.novel,
                refresh: true,
              )
            : c.loadRecommendFeed(refresh: true),
        child: _feedNav.wrapWithPagerScope(
          CustomScrollView(
            controller: _feedNav.scrollController,
            key: const ValueKey('ptilo_recommend_page'),
            restorationId: 'desktop_scroll',
          slivers: [
            SliverPadding(
              padding: const EdgeInsets.fromLTRB(
                20,
                kPtiloDesktopHeaderInset,
                20,
                12,
              ),
              sliver: SliverToBoxAdapter(
                child: LayoutBuilder(
                  builder: (context, constraints) {
                    final maxPrimaryActions = constraints.maxWidth >= 920
                        ? 5
                        : constraints.maxWidth >= 600
                        ? 4
                        : 3;

                    void onRefreshTap() {
                      if (isNovelLens) {
                        c.loadAuxiliaryRecommendations(
                          PtiloRecommendationType.novel,
                          refresh: true,
                        );
                      } else {
                        c.loadRecommendFeed(refresh: true);
                      }
                    }

                    final pageActionSpecs = <PtiloHeaderActionSpec>[
                      if (effectivePage == 0 && !isNovelLens)
                        PtiloHeaderActionSpec(
                          id: 'collectionFilter',
                          key: const ValueKey('ptilo_recommend_filter_btn'),
                          label: '筛选',
                          tooltip: '筛选推荐流',
                          selected: c.collectionFilterFor('recommend').isActive,
                          icon: const GlyphIcon(AppGlyphs.filter, size: 18),
                          onPressed: () => showPtiloCollectionFilterSheet(
                            context,
                            initialFilter: c.collectionFilterFor('recommend'),
                            title: '推荐内容',
                            totalCount: c.activeRecommendList.length,
                            onApply: (next) =>
                                c.setCollectionFilter('recommend', next),
                          ),
                        ),
                      if (effectivePage == 0 && !isNovelLens)
                        PtiloHeaderActionSpec(
                          id: 'layout',
                          label: '切换布局',
                          tooltip: '切换布局（长按调整密度）',
                          icon: PtiloVectorIcon(
                            c.layoutMode.normalized == PtiloFeedLayoutMode.grid
                                ? PtiloVectorIconData.gridView
                                : PtiloVectorIconData.listView,
                            size: 18,
                          ),
                          onPressed: c.cycleLayoutMode,
                          onLongPressAnchored: widget.onOpenLayoutPopover,
                        ),
                      PtiloHeaderActionSpec(
                        id: 'search',
                        key: const ValueKey('ptilo_recommend_search_button'),
                        label: t.ptilo.search,
                        tooltip: t.ptilo.search,
                        icon: PtiloVectorIcon(
                          PtiloVectorIconData.search,
                          size: 18,
                        ),
                        onPressed: widget.onOpenSearch,
                      ),
                      PtiloHeaderActionSpec(
                        id: 'quickReview',
                        label: t.ptilo.quick_review,
                        tooltip: t.ptilo.quick_review,
                        icon: PtiloVectorIcon(
                          PtiloVectorIconData.play,
                          size: 18,
                        ),
                        onPressed: widget.onOpenQuickReview,
                      ),
                      PtiloHeaderActionSpec(
                        id: 'r18',
                        key: const ValueKey('ptilo_recommend_r18_toggle'),
                        label: t.ptilo.r18_channel,
                        tooltip: t.ptilo.r18_channel,
                        icon: PtiloVectorIcon(
                          PtiloVectorIconData.r18Badge,
                          size: 18,
                        ),
                        onPressed: widget.onOpenR18,
                      ),
                      PtiloHeaderActionSpec(
                        id: 'refresh',
                        label: t.ptilo.refresh,
                        tooltip: t.ptilo.refresh,
                        icon: PtiloVectorIcon(
                          PtiloVectorIconData.refresh,
                          size: 18,
                        ),
                        onPressed: onRefreshTap,
                      ),
                      PtiloHeaderActionSpec(
                        id: 'density',
                        label: '布局与密度',
                        icon: const GlyphIcon(AppGlyphs.sliders, size: 18),
                        onPressed: () => widget.onOpenLayoutPopover(() => null),
                        defaultPlacement: PtiloHeaderItemPlacement.overflow,
                      ),
                      PtiloHeaderActionSpec(
                        id: 'history',
                        label: t.ptilo.recommend_history,
                        icon: const GlyphIcon(AppGlyphs.history, size: 18),
                        onPressed: () => openPtiloRecommendationHistory(
                          context,
                          c,
                          (art) => widget.onOpenDetail(art),
                        ),
                        defaultPlacement: PtiloHeaderItemPlacement.overflow,
                      ),
                      if (effectivePage == 0 && !isNovelLens)
                        ..._feedNav.buildHeaderActions(
                          context,
                          itemCount: works.length,
                          onLoadMore: c.recommendNextCursor != null
                              ? () => c.loadRecommendFeed()
                              : null,
                          defaultResumePlacement:
                              PtiloHeaderItemPlacement.overflow,
                          defaultJumpPlacement:
                              PtiloHeaderItemPlacement.overflow,
                        ),
                    ];

                    final extraOverflow = <VenireMoreMenuItem>[
                      if (effectivePage == 0)
                        for (final (lens, label, icon) in const [
                          (PtiloMediaLens.all, '媒体透镜：全部', Icons.apps_rounded),
                          (
                            PtiloMediaLens.illust,
                            '媒体透镜：插画·漫画',
                            Icons.image_rounded,
                          ),
                          (
                            PtiloMediaLens.novel,
                            '媒体透镜：小说',
                            Icons.menu_book_rounded,
                          ),
                        ])
                          VenireMoreMenuItem(
                            icon: icon,
                            label: label,
                            checked: c.mediaLens == lens,
                            onPressed: () => c.setMediaLens(lens),
                          ),
                      VenireMoreMenuItem(
                        icon: Icons.settings_rounded,
                        label: t.ptilo.settings,
                        dividerBefore: effectivePage == 0,
                        onPressed: widget.onOpenSettings,
                      ),
                    ];

                    return PtiloTopBarPageHost<int>(
                      pageId: PtiloTopBarPageIds.recommend,
                      settingsStore: store,
                      showBrandBar: false,
                      showBackButton: widget.showBackButton,
                      onBack: widget.onBack,
                      onOpenSettings: widget.onOpenSettings,
                      onOpenSearch: widget.onOpenSearch,
                      onOpenQuickReview: widget.onOpenQuickReview,
                      onRefresh: onRefreshTap,
                      tabs: tabs,
                      selectedTab: effectivePage,
                      onTabChanged: (idx) => setState(() => _pageIndex = idx),
                      pageActionSpecs: pageActionSpecs,
                      extraOverflowItems: extraOverflow,
                      maxVisibleActions: maxPrimaryActions,
                      desktopLeading: PtiloWorkspaceTitleAnchor(
                        child: Padding(
                          padding: const EdgeInsetsDirectional.only(end: 12),
                          child: Row(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              const PtiloPageBadge(
                                PtiloTopBarPageIds.recommend,
                              ),
                              const SizedBox(width: 6),
                              Flexible(
                                child: Text(
                                  PtiloTab.recommend.label,
                                  maxLines: 1,
                                  overflow: TextOverflow.ellipsis,
                                  style: Theme.of(context).textTheme.titleMedium
                                      ?.copyWith(fontWeight: FontWeight.w800),
                                ),
                              ),
                            ],
                          ),
                        ),
                      ),
                      desktopTrailing: widget.desktopMoreMenu,
                    );
                  },
                ),
              ),
            ),
            if (effectivePage == 1)
              ..._buildTrendingTagsSlivers(context, c)
            else if (isNovelLens)
              SliverPadding(
                padding: const EdgeInsets.fromLTRB(20, 0, 20, 32),
                sliver: SliverToBoxAdapter(
                  child: PtiloNovelRecommendationCardStream(
                    controller: c,
                    onOpenDetail: (item) => widget.onOpenDetail(item),
                    onOpenTagSearch: widget.onOpenTagSearch,
                    onOpenRanking: widget.onOpenRanking,
                  ),
                ),
              )
            else ...[
              if (c.collectionFilterFor('recommend').isActive)
                SliverPadding(
                  padding: const EdgeInsets.fromLTRB(20, 0, 20, 10),
                  sliver: SliverToBoxAdapter(
                    child: PtiloCollectionActiveFilterChips(
                      controller: c,
                      scopeKey: 'recommend',
                      totalCount: c.activeRecommendList.length,
                      filteredCount: works.length,
                    ),
                  ),
                ),
              SliverPadding(
                padding: const EdgeInsets.symmetric(horizontal: 20),
                sliver: SliverToBoxAdapter(
                  child: _feedNav.buildTopPromptBanner(
                    padding: const EdgeInsets.only(bottom: 10),
                  ),
                ),
              ),
              if (rankStripItems.isNotEmpty)
                SliverPadding(
                  padding: const EdgeInsets.fromLTRB(20, 0, 20, 12),
                  sliver: SliverToBoxAdapter(
                    child: _RecommendRankingStrip(
                      items: rankStripItems,
                      client: c.client,
                      onOpenFullRanking: widget.onOpenRanking,
                      onSelectArtwork: (art) => widget.onOpenDetail(art),
                    ),
                  ),
                ),
              if ((c.loadingRecommend ||
                      c.recommendHistory
                          .feed(PtiloRecommendationType.illust)
                          .hydrating) &&
                  works.isEmpty)
                SliverFillRemaining(
                  hasScrollBody: false,
                  child: Center(child: M3LoadingIndicator(size: 40)),
                )
              else ...[
                SliverPadding(
                  padding: EdgeInsets.fromLTRB(
                    20,
                    4,
                    20,
                    c.recommendNextCursor != null ? 0 : 24,
                  ),
                  sliver: buildPtiloRecommendationFeed(
                    c: c,
                    works: works,
                    onOpenDetail: widget.onOpenDetail,
                    onOpenArtist: widget.onOpenArtist,
                    onOpenTagSearch: widget.onOpenTagSearch,
                  ),
                ),
                if (c.recommendNextCursor != null)
                  SliverPadding(
                    padding: const EdgeInsets.fromLTRB(20, 18, 20, 24),
                    sliver: SliverToBoxAdapter(
                      child: Center(
                        child: FilledButton.tonal(
                          onPressed: c.loadingRecommend
                              ? null
                              : () => c.loadRecommendFeed(),
                          child: Text(
                            c.loadingRecommend
                                ? t.ptilo.loading_more
                                : t.ptilo.load_more_recommended_artworks,
                          ),
                        ),
                      ),
                    ),
                  ),
              ],
            ],
          ],
        ),
        ),
      ),
    );
  }

  List<Widget> _buildTrendingTagsSlivers(
    BuildContext context,
    PtiloWorkspaceController c,
  ) {
    final scheme = Theme.of(context).colorScheme;
    final tags = c.trendingTags;
    final fallback = _recommendFallbackHotTags;
    final count = tags.isNotEmpty ? tags.length : fallback.length;

    return [
      SliverPadding(
        padding: const EdgeInsets.fromLTRB(20, 4, 20, 28),
        sliver: SliverGrid(
          gridDelegate: const SliverGridDelegateWithMaxCrossAxisExtent(
            maxCrossAxisExtent: 220,
            mainAxisSpacing: 12,
            crossAxisSpacing: 12,
            childAspectRatio: 1.1,
          ),
          delegate: SliverChildBuilderDelegate((context, idx) {
            final String tagName;
            final String? translated;
            final String previewUrl;
            final Color color;
            if (tags.isNotEmpty) {
              final item = tags[idx];
              tagName = item.tag;
              translated = item.translatedName;
              previewUrl = item.previewUrl;
              color = fallback[idx % fallback.length].$3;
            } else {
              final f = fallback[idx];
              tagName = f.$2.replaceFirst('#', '');
              translated = f.$1;
              previewUrl = '';
              color = f.$3;
            }
            return Material(
              color: scheme.surfaceContainerHigh,
              borderRadius: BorderRadius.circular(20),
              clipBehavior: Clip.antiAlias,
              child: InkWell(
                onTap: () => widget.onOpenTagSearch(tagName),
                child: Stack(
                  fit: StackFit.expand,
                  children: [
                    PtiloAsyncImage(
                      isThumbnail: true,
                      url: previewUrl,
                      client: c.client,
                      fit: BoxFit.cover,
                      fallbackTopColor: color,
                      fallbackBottomColor: color.withValues(alpha: 0.72),
                    ),
                    const DecoratedBox(
                      decoration: BoxDecoration(
                        gradient: LinearGradient(
                          begin: Alignment.topCenter,
                          end: Alignment.bottomCenter,
                          colors: [Colors.transparent, Color(0xB8000000)],
                        ),
                      ),
                    ),
                    Positioned(
                      left: 12,
                      right: 12,
                      bottom: 12,
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          Text(
                            '#$tagName',
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: Theme.of(context).textTheme.titleSmall
                                ?.copyWith(
                                  color: Colors.white,
                                  fontWeight: FontWeight.w700,
                                ),
                          ),
                          if (translated != null &&
                              translated.trim().isNotEmpty)
                            Text(
                              translated,
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style: Theme.of(context).textTheme.labelSmall
                                  ?.copyWith(
                                    color: Colors.white.withValues(alpha: 0.86),
                                  ),
                            ),
                        ],
                      ),
                    ),
                  ],
                ),
              ),
            );
          }, childCount: count),
        ),
      ),
    ];
  }
}

class _RecommendRankingStrip extends StatelessWidget {
  const _RecommendRankingStrip({
    required this.items,
    required this.client,
    required this.onOpenFullRanking,
    required this.onSelectArtwork,
  });

  final List<PtiloArtworkItem> items;
  final PtiloCoreClient client;
  final VoidCallback onOpenFullRanking;
  final ValueChanged<PtiloArtworkItem> onSelectArtwork;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    return Material(
      color: scheme.surfaceContainerLow,
      borderRadius: BorderRadius.circular(24),
      clipBehavior: Clip.antiAlias,
      child: Padding(
        padding: const EdgeInsets.symmetric(vertical: 12),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Padding(
              padding: const EdgeInsets.symmetric(horizontal: 16),
              child: Row(
                children: [
                  M3EShapeContainer(
                    kind: M3EShapeKind.clover4Leaf,
                    width: 10,
                    height: 10,
                    color: scheme.primary,
                    child: const SizedBox.shrink(),
                  ),
                  const SizedBox(width: 8),
                  Expanded(
                    child: Text(
                      t.ptilo.today_s_ranking,
                      style: textTheme.titleMedium?.copyWith(
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                  ),
                  TextButton(
                    onPressed: onOpenFullRanking,
                    child: Text(
                      '查看更多 >',
                      style: textTheme.labelLarge?.copyWith(
                        color: scheme.primary,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                  ),
                ],
              ),
            ),
            const SizedBox(height: 8),
            Padding(
              padding: const EdgeInsets.symmetric(horizontal: 12),
              child: SizedBox(
                height: 176,
                child: VenireExpressiveCarousel.uncontained(
                  itemExtent: 146,
                  shrinkExtent: 60,
                  borderRadius: BorderRadius.circular(20),
                  children: [
                    for (var idx = 0; idx < items.length; idx++)
                      _RecommendRankPreviewCard(
                        rank: idx + 1,
                        artwork: items[idx],
                        client: client,
                        onTap: () => onSelectArtwork(items[idx]),
                      ),
                  ],
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _RecommendRankPreviewCard extends StatelessWidget {
  const _RecommendRankPreviewCard({
    required this.rank,
    required this.artwork,
    required this.client,
    required this.onTap,
  });

  final int rank;
  final PtiloArtworkItem artwork;
  final PtiloCoreClient client;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      width: 138,
      height: 176,
      child: Material(
        borderRadius: BorderRadius.circular(20),
        clipBehavior: Clip.antiAlias,
        child: InkWell(
          onTap: onTap,
          child: Stack(
            fit: StackFit.expand,
            children: [
              PtiloAsyncImage(
                isThumbnail: true,
                url: artwork.cardThumbnailUrl,
                client: client,
                fit: BoxFit.cover,
                headers: artwork.mediaHeaders.isEmpty
                    ? null
                    : artwork.mediaHeaders,
                fallbackTopColor: artwork.topColor.withValues(alpha: 0.72),
                fallbackBottomColor: artwork.bottomColor,
              ),
              const DecoratedBox(
                decoration: BoxDecoration(
                  gradient: LinearGradient(
                    begin: Alignment.topCenter,
                    end: Alignment.bottomCenter,
                    stops: [0.42, 1.0],
                    colors: [Colors.transparent, Color(0xCC0A0D09)],
                  ),
                ),
              ),
              Positioned(
                top: 8,
                left: 8,
                child: _ExpressiveRankBadge(rank: rank),
              ),
              Positioned(
                left: 10,
                right: 10,
                bottom: 10,
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Text(
                      artwork.title,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: const TextStyle(
                        color: Colors.white,
                        fontSize: 12,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                    Text(
                      artwork.artistName,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: TextStyle(
                        color: Colors.white.withValues(alpha: 0.8),
                        fontSize: 11,
                      ),
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _ExpressiveRankBadge extends StatelessWidget {
  const _ExpressiveRankBadge({required this.rank});

  final int rank;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final (M3EShapeKind? kind, Color bg, Color fg) = switch (rank) {
      1 => (M3EShapeKind.cookie7Sided, scheme.primary, scheme.onPrimary),
      2 => (M3EShapeKind.flower, scheme.secondary, scheme.onSecondary),
      3 => (M3EShapeKind.softBurst, scheme.tertiary, scheme.onTertiary),
      _ => (null, scheme.surfaceContainerHighest, scheme.onSurface),
    };
    if (kind == null) {
      return Container(
        padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
        decoration: BoxDecoration(
          color: bg.withValues(alpha: 0.92),
          borderRadius: BorderRadius.circular(10),
        ),
        child: Text(
          '#$rank',
          style: TextStyle(
            color: fg,
            fontSize: 11,
            fontWeight: FontWeight.w800,
          ),
        ),
      );
    }
    return M3EShapeContainer(
      kind: kind,
      width: 28,
      height: 28,
      color: bg,
      child: Center(
        child: Text(
          '#$rank',
          style: TextStyle(
            color: fg,
            fontSize: 11,
            fontWeight: FontWeight.w800,
          ),
        ),
      ),
    );
  }
}

Widget buildPtiloRecommendationFeed({
  required PtiloWorkspaceController c,
  required List<PtiloArtworkItem> works,
  required void Function(PtiloArtworkItem art, {int page}) onOpenDetail,
  required void Function(String, String) onOpenArtist,
  ValueChanged<String>? onOpenTagSearch,
  String sourcePrefix = 'recommend',
  bool pixiv = true,
}) => SliverLayoutBuilder(
  builder: (context, constraints) {
    final spacing = resolvePtiloGridSpacing(context, fallback: 10);
    Widget buildCard(PtiloArtworkItem art) => Column(
      key: ValueKey(art.id),
      children: [
        if (pixiv) PtiloRecommendationSource(controller: c, work: art),
        PtiloOverlayArtworkCard(
          artwork: art,
          onOpenInBubble: () => c.pinArtworkToBubble(art),
          client: c.client,
          sourcePrefix: sourcePrefix,
          bookmarkCue: c.bookmarkCue,
          bookmarked: c.bookmarkedIds.contains(art.id),
          isKept: c.keptIds.contains(art.numericId),
          infoStyle: c.cardInfoStyle,
          enableMultiCarousel: c.masonryMultiImageCarousel,
          enableDragFollow: c.cardDragFollow,
          aspectRatio: computePtiloAspectRatioOrNull(
            width: art.width,
            height: art.height,
            mode: c.layoutMode.normalized == PtiloFeedLayoutMode.grid
                ? PtiloCardAspectMode.portrait
                : c.cardAspectMode,
          ),
          favoriteTags: pixiv
              ? c.favoriteTags
              : c.effectiveTagsForSite(art.sourceId),
          blockedTags: pixiv
              ? c.mutedTags.toSet()
              : c.effectiveTagsForSite(art.sourceId, muted: true),
          onOpenDetail: () => onOpenDetail(art),
          onOpenPage: (idx) => onOpenDetail(art, page: idx),
          onToggleBookmark: () => pixiv
              ? bookmarkPtiloRecommendation(context, c, art)
              : c.toggleBookmark(art),
          onToggleKeep: () => c.toggleKeep(art),
          onOpenArtist: () => onOpenArtist(art.artistId, art.artistName),
          onQuickDownload: () => c.enqueueDownload(art),
          onToggleFavoriteTag: pixiv
              ? c.toggleFavoriteTag
              : (tag) => c.toggleSiteTag(tagWriteSourceKey(art.sourceId), tag),
          onToggleMuteTag: pixiv
              ? (tag) => c.mutedTags.contains(tag)
                    ? c.removeMuteTag(tag)
                    : c.addMuteTag(tag)
              : (tag) => c.toggleSiteTag(
                    tagWriteSourceKey(art.sourceId),
                    tag,
                    muted: true,
                  ),
          onSearchTagFromMenu: onOpenTagSearch,
        ),
      ],
    );
    if (c.layoutMode.normalized == PtiloFeedLayoutMode.stream) {
      return buildPtiloStandardSocialFeedSliver(
        context,
        items: works,
        width: constraints.crossAxisExtent,
        spacing: spacing,
        client: c.client,
        sourcePrefix: sourcePrefix,
        bookmarkCue: c.bookmarkCue,
        isBookmarked: (art) => c.bookmarkedIds.contains(art.id),
        isKept: (art) => c.keptIds.contains(art.numericId),
        favoriteTags: c.favoriteTags,
        blockedTags: c.mutedTags.toSet(),
        favoriteTagsOf: pixiv
            ? null
            : (art) => c.effectiveTagsForSite(art.sourceId),
        blockedTagsOf: pixiv
            ? null
            : (art) => c.effectiveTagsForSite(art.sourceId, muted: true),
        postKeyOf: (art) => ValueKey(art.id),
        headerWidgetOf: !pixiv
            ? null
            : (art) => PtiloRecommendationSource(controller: c, work: art),
        onOpenDetail: (art) => onOpenDetail(art),
        onOpenPage: (art, idx) => onOpenDetail(art, page: idx),
        onToggleBookmark: (art) => pixiv
            ? bookmarkPtiloRecommendation(context, c, art)
            : c.toggleBookmark(art),
        onToggleKeep: c.toggleKeep,
        onOpenArtist: onOpenArtist,
        onQuickDownload: c.enqueueDownload,
        onToggleFavoriteTag: pixiv ? c.toggleFavoriteTag : null,
        onToggleMuteTag: pixiv
            ? (tag) => c.mutedTags.contains(tag)
                  ? c.removeMuteTag(tag)
                  : c.addMuteTag(tag)
            : null,
        onToggleFavoriteTagFor: pixiv
            ? null
            : (art, tag) =>
                  c.toggleSiteTag(tagWriteSourceKey(art.sourceId), tag),
        onToggleMuteTagFor: pixiv
            ? null
            : (art, tag) => c.toggleSiteTag(
                  tagWriteSourceKey(art.sourceId),
                  tag,
                  muted: true,
                ),
        onSearchTagFromMenu: onOpenTagSearch,
        onOpenInBubble: c.pinArtworkToBubble,
      );
    }
    final cols = resolvePtiloWaterfallColumns(
      context,
      width: constraints.crossAxisExtent,
      layoutMode: c.layoutMode.normalized,
      densityOffset: c.densityOffset,
    );
    return PtiloSliverMasonryGrid<PtiloArtworkItem>(
      items: works,
      columnCount: cols,
      mainAxisSpacing: spacing,
      crossAxisSpacing: spacing,
      itemBuilder: (context, art, _) => buildCard(art),
    );
  },
);
