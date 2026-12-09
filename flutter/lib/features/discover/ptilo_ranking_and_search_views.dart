import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher.dart';

import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/discover/ptilo_social_feed_layout.dart';
import 'package:ptilo_flutter/features/search/ptilo_collection_filter_bar.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_customizer.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

export 'package:ptilo_flutter/features/search/ptilo_search_view.dart';

/// 12 维 Pixiv 榜单 + 本地热度榜无损二次筛选视图（真实瀑布流作品卡片 + 排名徽章）。
class PtiloRankingView extends StatelessWidget {
  const PtiloRankingView({
    super.key,
    required this.controller,
    required this.onOpenDetail,
    required this.onOpenArtist,
    this.settingsStore,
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
  final VoidCallback? onSync;
  final VoidCallback? onOpenSettings;
  final VoidCallback? onOpenSearch;
  final ValueChanged<String>? onSubmitSearch;
  final VoidCallback? onOpenQuickReview;
  final Widget? topBarBubble;

  @override
  Widget build(BuildContext context) {
    final store = settingsStore;
    if (store == null) return _buildContent(context);
    return ListenableBuilder(
      listenable: store,
      builder: (context, _) => _buildContent(context),
    );
  }

  Widget _buildContent(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final items = controller.filteredRankingArtworks;
    final isCompact = MediaQuery.sizeOf(context).width < 600;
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

    final dateControls = Wrap(
      spacing: 8,
      runSpacing: 6,
      crossAxisAlignment: WrapCrossAlignment.center,
      children: [
        if (controller.rankingDate != null)
          M3EButton.tonal(
            key: const ValueKey('ptilo_ranking_date_clear_btn'),
            size: ptiloConnectedTabSize,
            decoration: ptiloConnectedTabDecoration(context),
            onPressed: () => controller.setRankingDate(null),
            label: const Text('重置为今日'),
          ),
        Material(
          key: const ValueKey('ptilo_ranking_date_picker_btn'),
          color: controller.rankingDate != null
              ? scheme.primaryContainer
              : scheme.surfaceContainerHigh,
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(14),
          ),
          clipBehavior: Clip.antiAlias,
          child: InkWell(
            onTap: pickRankingDate,
            child: ConstrainedBox(
              constraints: const BoxConstraints(
                minHeight: kPtiloConnectedTabHeight,
              ),
              child: Padding(
                padding: const EdgeInsets.symmetric(
                  horizontal: 14,
                  vertical: 8,
                ),
                child: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Icon(
                      Icons.calendar_today_rounded,
                      size: 16,
                      color: controller.rankingDate != null
                          ? scheme.onPrimaryContainer
                          : scheme.onSurfaceVariant,
                    ),
                    const SizedBox(width: 6),
                    Text(
                      controller.rankingDate ?? '今日榜单',
                      style: textTheme.labelLarge?.copyWith(
                        color: controller.rankingDate != null
                            ? scheme.onPrimaryContainer
                            : scheme.onSurface,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                  ],
                ),
              ),
            ),
          ),
        ),
      ],
    );

    final store = settingsStore;
    final hasBrandHost =
        onSync != null || onOpenSettings != null || topBarBubble != null;
    final headerConfig = store != null
        ? loadPtiloTopBarCustomization(
            store,
          ).resolveForPage(PtiloTopBarPageIds.ranking)
        : null;
    final topBarSpecs = buildPtiloDefaultTopBarSpecs(
      onSync: onSync,
      onOpenSettings: onOpenSettings,
      onOpenSearch: onOpenSearch,
      onOpenQuickReview: onOpenQuickReview,
      onRefresh: () => controller.loadRankingFeed(
        controller.activeRanking,
        refresh: true,
      ),
    );
    final rankingActionSpecs = <PtiloHeaderActionSpec>[
      if (controller.rankingDate != null)
        PtiloHeaderActionSpec(
          id: 'clearDate',
          key: const ValueKey('ptilo_ranking_date_clear_btn'),
          label: '重置为今日',
          icon: const Icon(Icons.today_rounded, size: 18),
          onPressed: () => controller.setRankingDate(null),
        ),
      PtiloHeaderActionSpec(
        id: 'pickDate',
        key: const ValueKey('ptilo_ranking_date_picker_btn'),
        label: controller.rankingDate ?? '今日榜单',
        buttonLabel: isCompact
            ? null
            : Text(controller.rankingDate ?? '今日榜单'),
        icon: const Icon(Icons.calendar_today_rounded, size: 17),
        selected: controller.rankingDate != null,
        onPressed: pickRankingDate,
      ),
      PtiloHeaderActionSpec(
        id: 'layout',
        label: controller.layoutMode.label,
        icon: Icon(
          controller.layoutMode == PtiloFeedLayoutMode.stream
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
        icon: const Icon(Icons.refresh_rounded, size: 18),
        onPressed: () => controller.loadRankingFeed(
          controller.activeRanking,
          refresh: true,
        ),
      ),
    ];
    final openRankingCustomizer = store == null
        ? null
        : () => showPtiloTopBarCustomizer(
            context,
            settingsStore: store,
            pageId: PtiloTopBarPageIds.ranking,
            pageTitle: t.ptilo.ranking,
            topBarSpecs: topBarSpecs,
            pageActionSpecs: rankingActionSpecs,
            showBrandBarPreview: isCompact && hasBrandHost,
            supportsMergeRows: false,
            brandTitle: t.ptilo.ranking,
            sectionHeaderTitle: t.ptilo.ranking,
          );

    final headerRow = Row(
      crossAxisAlignment: CrossAxisAlignment.center,
      children: [
        Expanded(
          child: Align(
            alignment: AlignmentDirectional.centerStart,
            child: PtiloWorkspaceTitleAnchor(
              child: Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  M3EShapeContainer(
                    kind: M3EShapeKind.clover4Leaf,
                    width: 10,
                    height: 10,
                    color: scheme.primary,
                    child: const SizedBox.shrink(),
                  ),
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
                              : t.ptilo.s_12_dimension_rankings_local_popularity_ranking,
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
        ),
        if (controller.loadingRanking) ...[
          const SizedBox(
            width: 18,
            height: 18,
            child: FittedBox(child: M3EProgressIndicator.circular()),
          ),
          const SizedBox(width: 8),
        ],
        if (headerConfig != null)
          PtiloCustomizableActionGroup(
            specs: rankingActionSpecs,
            rules: headerConfig.pageActions,
            onOpenCustomize: openRankingCustomizer,
            size: isCompact ? ConnectedButtonSize.xs : ConnectedButtonSize.s,
            height: isCompact
                ? kPtiloCompactConnectedTabHeight
                : kPtiloConnectedTabHeight,
            autoOverflow: headerConfig.pageActions.isEmpty,
          )
        else ...[
          if (!isCompact) ...[
            dateControls,
            const SizedBox(width: 8),
          ],
          M3EIconButton(
            icon: const Icon(
              Icons.refresh_rounded,
              size: kPtiloActionIconSize,
            ),
            semanticLabel: t.ptilo.refresh,
            variant: M3EIconButtonVariant.tonal,
            shape: M3EIconButtonShapeVariant.square,
            size: M3EIconButtonSize.sm,
            visualSize: const Size.square(kPtiloActionButtonSize),
            inflateHitTarget: false,
            onPressed: () => controller.loadRankingFeed(
              controller.activeRanking,
              refresh: true,
            ),
          ),
        ],
      ],
    );

    return VenireTopEdgeRefresh(
      onRefresh: () => controller.loadRankingFeed(
        controller.activeRanking,
        refresh: true,
      ),
      child: CustomScrollView(
        key: const ValueKey('ptilo_ranking_page'),
        restorationId: 'ranking_scroll',
      slivers: [
        SliverPadding(
          padding: EdgeInsets.fromLTRB(
            horizontalPad,
            isCompact ? 12 : 18,
            horizontalPad,
            12,
          ),
          sliver: SliverToBoxAdapter(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                if (isCompact && hasBrandHost && headerConfig != null) ...[
                  PtiloMobileBrandTopBar(
                    config: headerConfig,
                    actionSpecs: topBarSpecs,
                    workspaceBubble: topBarBubble,
                    onOpenSearch: onOpenSearch,
                    onSubmitSearch: onSubmitSearch,
                    onOpenCustomize: openRankingCustomizer,
                    leading: Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        const PtiloBrandLogo(size: 30),
                        const SizedBox(width: 8),
                        Flexible(
                          child: Text(
                            t.ptilo.ranking,
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: textTheme.titleMedium?.copyWith(
                              fontWeight: FontWeight.w800,
                            ),
                          ),
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(height: 8),
                ],
                if (openRankingCustomizer != null)
                  GestureDetector(
                    behavior: HitTestBehavior.translucent,
                    onLongPress: openRankingCustomizer,
                    onSecondaryTap: openRankingCustomizer,
                    child: headerRow,
                  )
                else
                  headerRow,
                if (isCompact && headerConfig == null) ...[
                  const SizedBox(height: 8),
                  dateControls,
                ],
                const SizedBox(height: 10),
                Row(
                  children: [
                    Expanded(
                      child: SingleChildScrollView(
                        scrollDirection: Axis.horizontal,
                        child: Row(
                          children: [
                            for (final dim in PtiloRankingDimension.forCategory(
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
                        icon: Icon(
                          controller.layoutMode == PtiloFeedLayoutMode.stream
                              ? Icons.view_agenda_rounded
                              : Icons.dashboard_rounded,
                          size: kPtiloActionIconSize,
                        ),
                        semanticLabel: controller.layoutMode.label,
                        variant: M3EIconButtonVariant.tonal,
                        shape: M3EIconButtonShapeVariant.square,
                        size: M3EIconButtonSize.sm,
                        visualSize: const Size.square(kPtiloActionButtonSize),
                        inflateHitTarget: false,
                        onPressed: controller.cycleLayoutMode,
                      )
                    else
                      PtiloStandaloneActionPill(
                        icon: controller.layoutMode == PtiloFeedLayoutMode.stream
                            ? Icons.view_agenda_rounded
                            : Icons.view_stream_rounded,
                        label: controller.layoutMode.label,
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
                        Icon(
                          Icons.filter_list_rounded,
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
                                controller.collectionFilterFor('ranking').workType ==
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
                              controller.collectionFilterFor('ranking').aiMode ==
                              'hide_ai',
                          onTap: () => controller.updateSecondaryFilter(
                            hideAi:
                                controller.collectionFilterFor('ranking').aiMode !=
                                'hide_ai',
                          ),
                        ),
                        const SizedBox(width: 6),
                        _RankingFilterPill(
                          label: t.ptilo.hide_bookmarked,
                          selected:
                              controller.collectionFilterFor('ranking').hideBookmarked,
                          onTap: () => controller.updateSecondaryFilter(
                            hideBookmarked:
                                !controller.collectionFilterFor('ranking').hideBookmarked,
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
            sliver: SliverLayoutBuilder(
              builder: (context, constraints) {
                final spacing = resolvePtiloGridSpacing(context, fallback: 10);
                final rankById = <String, int>{
                  for (var i = 0; i < items.length; i++) items[i].id: i + 1,
                };
                Widget buildCard(PtiloArtworkItem art) =>
                    PtiloOverlayArtworkCard(
                      artwork: art,
                      onOpenInBubble: () => controller.pinArtworkToBubble(art),
                      client: controller.client,
                      sourcePrefix: 'rank',
                      rankBadge: rankById[art.id],
                      bookmarkCue: controller.bookmarkCue,
                      bookmarked: controller.bookmarkedIds.contains(art.id),
                      isKept: controller.keptIds.contains(art.numericId),
                      infoStyle: controller.cardInfoStyle,
                      enableMultiCarousel: controller.masonryMultiImageCarousel,
                      enableDragFollow: controller.cardDragFollow,
                      aspectRatio: computePtiloAspectRatio(
                        width: art.width,
                        height: art.height,
                        mode: controller.cardAspectMode,
                      ),
                      favoriteTags: controller.favoriteTags,
                      blockedTags: controller.mutedTags.toSet(),
                      onOpenDetail: () => onOpenDetail(art),
                      onToggleBookmark: () => controller.toggleBookmark(art),
                      onOpenArtist: () =>
                          onOpenArtist(art.artistId, art.artistName),
                      onQuickDownload: () => controller.enqueueDownload(art),
                    );
                if (controller.layoutMode == PtiloFeedLayoutMode.stream) {
                  return buildPtiloStandardSocialFeedSliver(
                    context,
                    items: items,
                    width: constraints.crossAxisExtent,
                    spacing: spacing,
                    client: controller.client,
                    sourcePrefix: 'rank',
                    bookmarkCue: controller.bookmarkCue,
                    isBookmarked: (art) =>
                        controller.bookmarkedIds.contains(art.id),
                    isKept: (art) => controller.keptIds.contains(art.numericId),
                    favoriteTags: controller.favoriteTags,
                    blockedTags: controller.mutedTags.toSet(),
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
                  layoutMode: controller.layoutMode,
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
            ),
          ),
        if (controller.rankingNextCursor != null)
          SliverPadding(
            padding: EdgeInsets.fromLTRB(horizontalPad, 16, horizontalPad, 96),
            sliver: SliverToBoxAdapter(
              child: Center(
                child: FilledButton.tonal(
                  onPressed: controller.loadingRanking
                      ? null
                      : () =>
                            controller.loadRankingFeed(controller.activeRanking),
                  child: Text(t.ptilo.load_more_ranking_artworks),
                ),
              ),
            ),
          ),
        ],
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


