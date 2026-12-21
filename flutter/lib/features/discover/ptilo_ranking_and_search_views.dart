import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher.dart';

import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/discover/ptilo_social_feed_layout.dart';
import 'package:ptilo_flutter/features/reader/ptilo_feed_navigation_controls.dart';
import 'package:ptilo_flutter/features/search/ptilo_collection_filter_bar.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_page_badge.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_host.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

export 'package:ptilo_flutter/features/search/ptilo_search_view.dart';

/// 12 维 Pixiv 榜单 + 本地热度榜无损二次筛选视图（真实瀑布流作品卡片 + 排名徽章）。
class PtiloRankingView extends StatefulWidget {
  const PtiloRankingView({
    super.key,
    required this.controller,
    required this.onOpenDetail,
    required this.onOpenArtist,
    this.settingsStore,
    this.showBackButton = false,
    this.onBack,
    this.onSync,
    this.onOpenSettings,
    this.onOpenSearch,
    this.onSubmitSearch,
    this.onOpenQuickReview,
    this.topBarBubble,
  });

  final PtiloWorkspaceController controller;
  final ValueChanged<PtiloArtworkItem> onOpenDetail;
  final void Function(String artistId, String artistName) onOpenArtist;
  final PtiloSettingsStore? settingsStore;
  final bool showBackButton;
  final VoidCallback? onBack;
  final VoidCallback? onSync;
  final VoidCallback? onOpenSettings;
  final VoidCallback? onOpenSearch;
  final ValueChanged<String>? onSubmitSearch;
  final VoidCallback? onOpenQuickReview;
  final Widget? topBarBubble;

  @override
  State<PtiloRankingView> createState() => _PtiloRankingViewState();
}

class _PtiloRankingViewState extends State<PtiloRankingView> {
  late final PtiloFeedNavigationCoordinator _feedNav;
  List<PtiloArtworkItem> _latestItems = const [];

  String _rankingStreamKey() {
    final c = widget.controller;
    final datePart = c.rankingDate ?? 'latest';
    final modePart = c.collectionFilterFor('ranking').workType;
    return 'ranking:${c.activeRanking.apiMode}:$datePart:$modePart';
  }

  @override
  void initState() {
    super.initState();
    _feedNav = PtiloFeedNavigationCoordinator(
      workspaceController: widget.controller,
      streamKey: _rankingStreamKey(),
      fallbackStreamKeys: [
        'ranking:${widget.controller.activeRanking.apiMode}:all',
      ],
      settingsStore: widget.settingsStore,
      itemsProvider: () => _latestItems,
      onRequestMore: () async {
        final before = widget.controller.filteredRankingArtworks.length;
        await widget.controller.loadRankingFeed(
          widget.controller.activeRanking,
        );
        return widget.controller.filteredRankingArtworks.length > before;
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
    if (store == null) return _buildContent(context);
    return ListenableBuilder(
      listenable: store,
      builder: (context, _) => _buildContent(context),
    );
  }

  Widget _buildContent(BuildContext context) {
    final controller = widget.controller;
    final settingsStore = widget.settingsStore;
    final showBackButton = widget.showBackButton;
    final onBack = widget.onBack;
    final onSync = widget.onSync;
    final onOpenSettings = widget.onOpenSettings;
    final onOpenSearch = widget.onOpenSearch;
    final onSubmitSearch = widget.onSubmitSearch;
    final onOpenQuickReview = widget.onOpenQuickReview;
    final topBarBubble = widget.topBarBubble;
    final onOpenDetail = widget.onOpenDetail;
    final onOpenArtist = widget.onOpenArtist;
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final items = controller.filteredRankingArtworks;
    _latestItems = items;
    _feedNav.sync(
      streamKey: _rankingStreamKey(),
      fallbackStreamKeys: ['ranking:${controller.activeRanking.apiMode}:all'],
      itemsProvider: () => _latestItems,
      onRequestMore: () async {
        final before = controller.filteredRankingArtworks.length;
        await controller.loadRankingFeed(controller.activeRanking);
        return controller.filteredRankingArtworks.length > before;
      },
    );
    final isCompact = VenireViewportScope.isCompactOf(context);
    final horizontalPad = isCompact ? 12.0 : 20.0;

    Future<void> pickRankingDate() async {
      final now = DateTime.now();
      final initial = DateTime.tryParse(controller.rankingDate ?? '') ?? now;
      final picked = await showDatePicker(
        context: context,
        initialDate: initial,
        firstDate: DateTime(2007, 9, 10),
        lastDate: now,
      );
      if (picked != null) {
        final iso =
            '${picked.year.toString().padLeft(4, '0')}-${picked.month.toString().padLeft(2, '0')}-${picked.day.toString().padLeft(2, '0')}';
        controller.setRankingDate(iso);
      }
    }

    final hasBrandHost =
        onSync != null || onOpenSettings != null || topBarBubble != null;
    final rankingActionSpecs = <PtiloHeaderActionSpec>[
      if (controller.rankingDate != null)
        PtiloHeaderActionSpec(
          id: 'clearDate',
          key: const ValueKey('ptilo_ranking_date_clear_btn'),
          label: '重置为今日',
          icon: const GlyphIcon(AppGlyphs.reset, size: 18),
          onPressed: () => controller.setRankingDate(null),
        ),
      PtiloHeaderActionSpec(
        id: 'pickDate',
        key: const ValueKey('ptilo_ranking_date_picker_btn'),
        label: controller.rankingDate ?? '今日榜单',
        buttonLabel: isCompact ? null : Text(controller.rankingDate ?? '今日榜单'),
        icon: const GlyphIcon(AppGlyphs.calendar, size: 17),
        selected: controller.rankingDate != null,
        onPressed: pickRankingDate,
      ),
      PtiloHeaderActionSpec(
        id: 'layout',
        label: controller.layoutMode.normalized.label,
        icon: VenireAutoGlyphIcon.fromIconData(
          controller.layoutMode.normalized == PtiloFeedLayoutMode.stream
              ? Icons.view_agenda_rounded
              : Icons.dashboard_rounded,
          size: 18,
        ),
        defaultPlacement: PtiloHeaderItemPlacement.overflow,
        onPressed: controller.cycleLayoutMode,
      ),
      PtiloHeaderActionSpec(
        id: 'refresh',
        label: t.ptilo.refresh,
        icon: const GlyphIcon(AppGlyphs.refresh, size: 18),
        onPressed: () =>
            controller.loadRankingFeed(controller.activeRanking, refresh: true),
      ),
      ..._feedNav.buildHeaderActions(
        context,
        itemCount: items.length,
        onLoadMore: controller.rankingNextCursor != null
            ? () => controller.loadRankingFeed(controller.activeRanking)
            : null,
        defaultResumePlacement: PtiloHeaderItemPlacement.overflow,
        defaultJumpPlacement: PtiloHeaderItemPlacement.overflow,
      ),
    ];

    final showBrandBack = isCompact && hasBrandHost;
    final rankingTitleLeading = Padding(
      padding: const EdgeInsetsDirectional.only(end: 8),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Flexible(
            child: PtiloWorkspaceTitleAnchor(
              child: Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  const PtiloPageBadge(PtiloTopBarPageIds.ranking),
                  const SizedBox(width: 8),
                  Flexible(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          t.ptilo.ranking,
                          style: textTheme.headlineSmall?.copyWith(
                            fontWeight: FontWeight.w800,
                          ),
                        ),
                        Text(
                          controller.rankingDate != null
                              ? '回溯日期: ${controller.rankingDate} · ${t.ptilo.s_12_dimension_rankings_local_popularity_ranking}'
                              : t
                                    .ptilo
                                    .s_12_dimension_rankings_local_popularity_ranking,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: textTheme.labelSmall?.copyWith(
                            color: scheme.onSurfaceVariant,
                          ),
                        ),
                      ],
                    ),
                  ),
                ],
              ),
            ),
          ),
          if (controller.loadingRanking) ...[
            const SizedBox(width: 8),
            const SizedBox(
              width: 18,
              height: 18,
              child: FittedBox(child: M3EProgressIndicator.circular()),
            ),
          ],
        ],
      ),
    );

    return VenireTopEdgeRefresh(
      onRefresh: () =>
          controller.loadRankingFeed(controller.activeRanking, refresh: true),
      child: _feedNav.wrapWithPagerScope(
        CustomScrollView(
          controller: _feedNav.scrollController,
          key: const ValueKey('ptilo_ranking_page'),
          restorationId: 'ranking_scroll',
        slivers: [
          SliverPadding(
            padding: EdgeInsets.fromLTRB(
              horizontalPad,
              isCompact ? 12 : kPtiloDesktopHeaderInset,
              horizontalPad,
              12,
            ),
            sliver: SliverToBoxAdapter(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  PtiloTopBarPageHost<void>(
                    pageId: PtiloTopBarPageIds.ranking,
                    settingsStore: settingsStore,
                    pageTitle: t.ptilo.ranking,
                    brandTitle: t.ptilo.ranking,
                    sectionHeaderTitle: t.ptilo.ranking,
                    showBrandBar: showBrandBack,
                    showBackButton: showBackButton,
                    onBack: onBack,
                    supportsMergeRows: false,
                    topBarBubble: topBarBubble,
                    onSync: onSync,
                    onOpenSettings: onOpenSettings,
                    onOpenSearch: onOpenSearch,
                    onSubmitSearch: onSubmitSearch,
                    onOpenQuickReview: onOpenQuickReview,
                    onRefresh: () => controller.loadRankingFeed(
                      controller.activeRanking,
                      refresh: true,
                    ),
                    desktopLeading: rankingTitleLeading,
                    pageActionSpecs: rankingActionSpecs,
                    actionSize: isCompact
                        ? ConnectedButtonSize.xs
                        : ConnectedButtonSize.s,
                    actionHeight: isCompact
                        ? kPtiloCompactConnectedTabHeight
                        : kPtiloConnectedTabHeight,
                  ),
                  const SizedBox(height: 10),
                  Row(
                    children: [
                      Expanded(
                        child: SingleChildScrollView(
                          scrollDirection: Axis.horizontal,
                          child: Row(
                            children: [
                              for (final dim
                                  in PtiloRankingDimension.forCategory(
                                    includeR18: !controller.searchHideR18,
                                  )) ...[
                                _RankingDimensionPill(
                                  label: dim.label,
                                  selected: controller.activeRanking == dim,
                                  onTap: () => controller.setActiveRanking(dim),
                                ),
                                const SizedBox(width: 6),
                              ],
                            ],
                          ),
                        ),
                      ),
                      const SizedBox(width: 8),
                      if (isCompact)
                        M3EIconButton(
                          icon: VenireAutoGlyphIcon.fromIconData(
                            controller.layoutMode.normalized ==
                                    PtiloFeedLayoutMode.stream
                                ? Icons.view_agenda_rounded
                                : Icons.dashboard_rounded,
                            size: kPtiloActionIconSize,
                          ),
                          semanticLabel: controller.layoutMode.normalized.label,
                          variant: M3EIconButtonVariant.tonal,
                          shape: M3EIconButtonShapeVariant.square,
                          size: M3EIconButtonSize.sm,
                          visualSize: const Size.square(kPtiloActionButtonSize),
                          inflateHitTarget: false,
                          onPressed: controller.cycleLayoutMode,
                        )
                      else
                        PtiloStandaloneActionPill(
                          icon:
                              controller.layoutMode.normalized ==
                                  PtiloFeedLayoutMode.stream
                              ? Icons.view_agenda_rounded
                              : Icons.view_stream_rounded,
                          label: controller.layoutMode.normalized.label,
                          onTap: controller.cycleLayoutMode,
                        ),
                    ],
                  ),
                  const SizedBox(height: 10),
                  Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 12,
                      vertical: 8,
                    ),
                    decoration: BoxDecoration(
                      color: scheme.surfaceContainerLow,
                      borderRadius: BorderRadius.circular(18),
                    ),
                    child: SingleChildScrollView(
                      scrollDirection: Axis.horizontal,
                      child: Row(
                        children: [
                          GlyphIcon(
                            AppGlyphs.sliders,
                            size: 15,
                            color: scheme.primary,
                          ),
                          const SizedBox(width: 6),
                          Text(
                            t
                                .ptilo
                                .lossless_secondary_filter_only_filters_current_results_collection_presets_unchanged,
                            style: textTheme.labelSmall?.copyWith(
                              color: scheme.onSurfaceVariant,
                              fontWeight: FontWeight.w600,
                            ),
                          ),
                          const SizedBox(width: 10),
                          PtiloCollectionFilterButton(
                            controller: controller,
                            scopeKey: 'ranking',
                            title: '榜单筛选 · ${controller.activeRanking.label}',
                            subtitle: '复用搜索筛选全部能力，不改变榜单源数据',
                            totalCount: controller.rankingItems.isNotEmpty
                                ? controller.rankingItems.length
                                : PtiloWorkspaceController.catalog.length,
                            label: '全部筛选',
                          ),
                          const SizedBox(width: 6),
                          for (final lens in PtiloMediaLens.values) ...[
                            _RankingFilterPill(
                              label: lens.label,
                              selected:
                                  controller
                                      .collectionFilterFor('ranking')
                                      .workType ==
                                  lens.apiValue,
                              onTap: () => controller.updateSecondaryFilter(
                                mediaType: lens,
                              ),
                            ),
                            const SizedBox(width: 6),
                          ],
                          _RankingFilterPill(
                            label: t.ptilo.hide_ai,
                            selected:
                                controller
                                    .collectionFilterFor('ranking')
                                    .aiMode ==
                                'hide_ai',
                            onTap: () => controller.updateSecondaryFilter(
                              hideAi:
                                  controller
                                      .collectionFilterFor('ranking')
                                      .aiMode !=
                                  'hide_ai',
                            ),
                          ),
                          const SizedBox(width: 6),
                          _RankingFilterPill(
                            label: t.ptilo.hide_bookmarked,
                            selected: controller
                                .collectionFilterFor('ranking')
                                .hideBookmarked,
                            onTap: () => controller.updateSecondaryFilter(
                              hideBookmarked: !controller
                                  .collectionFilterFor('ranking')
                                  .hideBookmarked,
                            ),
                          ),
                          const SizedBox(width: 8),
                          Container(
                            padding: const EdgeInsets.symmetric(
                              horizontal: 8,
                              vertical: 3,
                            ),
                            decoration: BoxDecoration(
                              color: scheme.secondaryContainer,
                              borderRadius: BorderRadius.circular(999),
                            ),
                            child: Text(
                              t.ptilo.items_length_matches(ph1: items.length),
                              style: textTheme.labelSmall?.copyWith(
                                color: scheme.onSecondaryContainer,
                                fontWeight: FontWeight.w700,
                              ),
                            ),
                          ),
                        ],
                      ),
                    ),
                  ),
                  if (controller.collectionFilterFor('ranking').isActive) ...[
                    const SizedBox(height: 8),
                    PtiloCollectionActiveFilterChips(
                      controller: controller,
                      scopeKey: 'ranking',
                      totalCount: controller.rankingItems.isNotEmpty
                          ? controller.rankingItems.length
                          : PtiloWorkspaceController.catalog.length,
                      filteredCount: items.length,
                    ),
                  ],
                  _feedNav.buildTopPromptBanner(),
                ],
              ),
            ),
          ),
          if (items.isEmpty && !controller.loadingRanking)
            SliverPadding(
              padding: EdgeInsets.fromLTRB(
                horizontalPad,
                0,
                horizontalPad,
                controller.rankingNextCursor != null ? 0 : 96,
              ),
              sliver: SliverToBoxAdapter(
                child: Center(
                  child: Padding(
                    padding: const EdgeInsets.all(36),
                    child: Column(
                      children: [
                        Text(
                          t.ptilo.no_matching_artworks_in_this_ranking,
                          style: TextStyle(color: scheme.onSurfaceVariant),
                        ),
                        const SizedBox(height: 10),
                        FilledButton.tonal(
                          onPressed: () => controller.loadRankingFeed(
                            controller.activeRanking,
                            refresh: true,
                          ),
                          child: Text(t.ptilo.re_fetch_ranking),
                        ),
                      ],
                    ),
                  ),
                ),
              ),
            )
          else
            SliverPadding(
              padding: EdgeInsets.fromLTRB(
                horizontalPad,
                0,
                horizontalPad,
                controller.rankingNextCursor != null ? 0 : 96,
              ),
              sliver: buildPtiloRankingFeed(
                controller: controller,
                items: items,
                onOpenArtist: onOpenArtist,
                onOpenDetail: onOpenDetail,
              ),
            ),
          if (controller.rankingNextCursor != null)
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
                    onPressed: controller.loadingRanking
                        ? null
                        : () => controller.loadRankingFeed(
                            controller.activeRanking,
                          ),
                    child: Text(t.ptilo.load_more_ranking_artworks),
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

class _RankingDimensionPill extends StatelessWidget {
  const _RankingDimensionPill({
    required this.label,
    required this.selected,
    required this.onTap,
  });

  final String label;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return VenireSelectablePill(
      selected: selected,
      label: label,
      onTap: onTap,
      minHeight: kPtiloConnectedTabHeight,
      selectedRadius: kPtiloConnectedTabHeight / 2,
      unselectedRadius: VenireShapes.medium,
      selectedColor: scheme.primaryContainer,
      selectedForegroundColor: scheme.onPrimaryContainer,
    );
  }
}

class _RankingFilterPill extends StatelessWidget {
  const _RankingFilterPill({
    required this.label,
    required this.selected,
    required this.onTap,
  });

  final String label;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return VenireSelectablePill(
      selected: selected,
      label: label,
      onTap: onTap,
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
      selectedColor: scheme.primaryContainer,
      selectedForegroundColor: scheme.onPrimaryContainer,
    );
  }
}

Widget buildPtiloRankingFeed({
  required PtiloWorkspaceController controller,
  required List<PtiloArtworkItem> items,
  required ValueChanged<PtiloArtworkItem> onOpenDetail,
  required void Function(String, String) onOpenArtist,
  String sourcePrefix = 'rank',
}) => SliverLayoutBuilder(
  builder: (context, constraints) {
    final spacing = resolvePtiloGridSpacing(context, fallback: 10);
    final rankById = <String, int>{
      for (var i = 0; i < items.length; i++) items[i].id: i + 1,
    };
    Widget buildCard(PtiloArtworkItem art) => PtiloOverlayArtworkCard(
      artwork: art,
      onOpenInBubble: () => controller.pinArtworkToBubble(art),
      client: controller.client,
      sourcePrefix: sourcePrefix,
      rankBadge: rankById[art.id],
      bookmarkCue: controller.bookmarkCue,
      bookmarked: controller.bookmarkedIds.contains(art.id),
      isKept: controller.keptIds.contains(art.numericId),
      infoStyle: controller.cardInfoStyle,
      enableMultiCarousel: controller.masonryMultiImageCarousel,
      enableDragFollow: controller.cardDragFollow,
      aspectRatio: computePtiloAspectRatioOrNull(
        width: art.width,
        height: art.height,
        mode: controller.cardAspectMode,
      ),
      favoriteTags: controller.effectiveTagsForSite(art.sourceId),
      blockedTags: controller.effectiveTagsForSite(art.sourceId, muted: true),
      onToggleFavoriteTag: (tag) => tagSourceKey(art.sourceId) == 'pixiv'
          ? controller.toggleFavoriteTag(tag)
          : controller.toggleSiteTag(tagWriteSourceKey(art.sourceId), tag),
      onToggleMuteTag: (tag) => tagSourceKey(art.sourceId) == 'pixiv'
          ? (controller.mutedTags.contains(tag)
                ? controller.removeMuteTag(tag)
                : controller.addMuteTag(tag))
          : controller.toggleSiteTag(
                tagWriteSourceKey(art.sourceId),
                tag,
                muted: true,
              ),
      onOpenDetail: () => onOpenDetail(art),
      onToggleBookmark: () => controller.toggleBookmark(art),
      onOpenArtist: () => onOpenArtist(art.artistId, art.artistName),
      onQuickDownload: () => controller.enqueueDownload(art),
    );
    if (controller.layoutMode.normalized == PtiloFeedLayoutMode.stream) {
      return buildPtiloStandardSocialFeedSliver(
        context,
        items: items,
        width: constraints.crossAxisExtent,
        spacing: spacing,
        client: controller.client,
        sourcePrefix: sourcePrefix,
        bookmarkCue: controller.bookmarkCue,
        isBookmarked: (art) => controller.bookmarkedIds.contains(art.id),
        isKept: (art) => controller.keptIds.contains(art.numericId),
        favoriteTags: controller.favoriteTags,
        blockedTags: controller.mutedTags.toSet(),
        favoriteTagsOf: (art) => controller.effectiveTagsForSite(art.sourceId),
        blockedTagsOf: (art) =>
            controller.effectiveTagsForSite(art.sourceId, muted: true),
        onToggleFavoriteTagFor: (art, tag) =>
            tagSourceKey(art.sourceId) == 'pixiv'
                ? controller.toggleFavoriteTag(tag)
                : controller.toggleSiteTag(
                      tagWriteSourceKey(art.sourceId),
                      tag,
                    ),
        onToggleMuteTagFor: (art, tag) => tagSourceKey(art.sourceId) == 'pixiv'
            ? (controller.mutedTags.contains(tag)
                  ? controller.removeMuteTag(tag)
                  : controller.addMuteTag(tag))
            : controller.toggleSiteTag(
                  tagWriteSourceKey(art.sourceId),
                  tag,
                  muted: true,
                ),
        rankBadgeOf: (art) => rankById[art.id],
        onOpenDetail: onOpenDetail,
        onToggleBookmark: controller.toggleBookmark,
        onOpenArtist: onOpenArtist,
        onQuickDownload: controller.enqueueDownload,
        onOpenInBubble: controller.pinArtworkToBubble,
      );
    }
    final cols = resolvePtiloWaterfallColumns(
      context,
      width: constraints.crossAxisExtent,
      layoutMode: controller.layoutMode.normalized,
      densityOffset: controller.densityOffset,
    );
    return PtiloSliverMasonryGrid<PtiloArtworkItem>(
      items: items,
      columnCount: cols,
      mainAxisSpacing: spacing,
      crossAxisSpacing: spacing,
      itemBuilder: (context, art, _) => buildCard(art),
    );
  },
);
