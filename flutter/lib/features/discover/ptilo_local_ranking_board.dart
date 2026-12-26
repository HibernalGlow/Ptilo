import 'package:flutter/material.dart' hide WidgetSpan;
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/shell/ptilo_local_site_picker.dart';
import 'package:ptilo_flutter/shell/ptilo_site_strings.dart';
import 'package:ptilo_flutter/features/discover/ptilo_local_ranking_toolbar.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_local_ranking_run_controls.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/discover/ptilo_social_feed_layout.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

class PtiloLocalRankingCollectedBoard extends StatefulWidget {
  const PtiloLocalRankingCollectedBoard({
    super.key,
    required this.controller,
    required this.preset,
    this.asSliver = false,
    this.onBackToList,
    this.onOpenDetail,
    this.onOpenArtist,
  });

  final PtiloWorkspaceController controller;
  final PtiloSearchPreset preset;
  final bool asSliver;
  final VoidCallback? onBackToList;
  final ValueChanged<PtiloArtworkItem>? onOpenDetail;
  final void Function(String artistId, String artistName)? onOpenArtist;

  @override
  State<PtiloLocalRankingCollectedBoard> createState() =>
      _PtiloLocalRankingCollectedBoardState();
}

class _PtiloLocalRankingCollectedBoardState
    extends State<PtiloLocalRankingCollectedBoard> {
  PtiloWorkspaceController get controller => widget.controller;
  PtiloSearchPreset get preset => widget.preset;
  String get _scopeKey => 'local_ranking:${preset.id}';

  String _activePrimarySortField(PtiloUnifiedFilter filter) {
    final rules = filter.effectiveSortRules;
    if (rules.isNotEmpty) return rules.first.field;
    return switch (controller.localRankingSort) {
      'views' => 'views',
      'rate' => 'rate',
      'published' => 'published',
      'formula' => 'formula',
      _ => 'bookmarks',
    };
  }

  static String _fmtCompact(int value) {
    if (value >= 1000000) return '${(value / 1000000).toStringAsFixed(1)}M';
    if (value >= 10000) return '${(value / 10000).toStringAsFixed(1)}w';
    if (value >= 1000) return '${(value / 1000).toStringAsFixed(1)}k';
    return '$value';
  }

  String _metricBadgeText(PtiloArtworkItem art, String primaryField) {
    return switch (primaryField) {
      'views' => _fmtCompact(art.totalViews),
      'rate' =>
        art.totalViews > 0
            ? '${((art.bookmarkCount / art.totalViews) * 100).toStringAsFixed(1)}%'
            : '0%',
      'pages' => '${art.pageCount}P',
      _ => _fmtCompact(art.bookmarkCount),
    };
  }

  Widget _buildRankHeroBentoCard(
    BuildContext context,
    PtiloArtworkItem art,
    String primarySort, {
    bool isMixed = false,
  }) {
    final s = siteStrings(context);
    final isBookmarked = controller.bookmarkedIds.contains(art.id);
    return Center(
      child: ConstrainedBox(
        constraints: const BoxConstraints(maxWidth: 720),
        child: VenireCoverTintedBentoCard(
          key: const ValueKey('ptilo_local_ranking_hero_bento'),
          variant: VenireCoverTintedBentoVariant.rankHero,
          coverSeedColor: art.topColor,
          rankBadgeText: '#1',
          title: art.title,
          subtitle: art.artistName,
          onTap: () => widget.onOpenDetail?.call(art),
          cover: PtiloAsyncImage(
            isThumbnail: true,
            url: art.cardThumbnailUrlFor(preferSample: true),
            client: controller.client,
            fit: BoxFit.cover,
            headers: art.mediaHeaders.isEmpty ? null : art.mediaHeaders,
            fallbackTopColor: art.topColor,
            fallbackBottomColor: art.bottomColor,
          ),
          metrics: [
            if (isMixed) Text(ptiloSiteLabel(controller, art.sourceId)),
            Text('${s.byBookmarks} ${_fmtCompact(art.bookmarkCount)}'),
            Text('${s.byViews} ${_fmtCompact(art.totalViews)}'),
            if (art.pageCount > 1) Text('${art.pageCount}P'),
          ],
          actions: [
            VenireCoverTintedBentoAction(
              key: const ValueKey('ptilo_ranking_hero_bookmark'),
              icon: GlyphIcon(
                AppGlyphs.heart,
                size: 16,
              ),
              label: s.byBookmarks,
              selected: isBookmarked,
              onPressed: () => controller.toggleBookmark(art),
            ),
            VenireCoverTintedBentoAction(
              key: const ValueKey('ptilo_ranking_hero_download'),
              icon: const GlyphIcon(AppGlyphs.download, size: 16),
              tooltip: 'Download',
              onPressed: () => controller.enqueueDownload(art),
            ),
            VenireCoverTintedBentoAction(
              key: const ValueKey('ptilo_ranking_hero_bubble'),
              icon: const GlyphIcon(AppGlyphs.sparkle, size: 16),
              tooltip: 'Bubble',
              onPressed: () => controller.pinArtworkToBubble(art),
            ),
            VenireCoverTintedBentoAction(
              key: const ValueKey('ptilo_ranking_hero_metrics'),
              icon: const GlyphIcon(AppGlyphs.info, size: 16),
              label: _metricBadgeText(art, primarySort),
              onPressed: () => _showWorkMetricsDialog(context, art, 1),
            ),
          ],
        ),
      ),
    );
  }

  Future<void> _showWorkMetricsDialog(
    BuildContext context,
    PtiloArtworkItem art,
    int rank,
  ) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final s = siteStrings(context);
    final ratePct = art.totalViews > 0
        ? ((art.bookmarkCount / art.totalViews) * 100).toStringAsFixed(2)
        : '0.00';
    return showVenireOverlay<void>(
      context: context,
      builder: (ctx) => Dialog(
        backgroundColor: scheme.surfaceContainerLow,
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(24)),
        child: ConstrainedBox(
          constraints: const BoxConstraints(maxWidth: 400),
          child: Padding(
            padding: const EdgeInsets.fromLTRB(20, 18, 20, 16),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Row(
                  children: [
                    Container(
                      padding: const EdgeInsets.symmetric(
                        horizontal: 10,
                        vertical: 4,
                      ),
                      decoration: BoxDecoration(
                        color: rank <= 3
                            ? scheme.primary
                            : scheme.secondaryContainer,
                        borderRadius: BorderRadius.circular(999),
                      ),
                      child: Text(
                        '#$rank',
                        style: tt.labelMedium?.copyWith(
                          color: rank <= 3
                              ? scheme.onPrimary
                              : scheme.onSecondaryContainer,
                          fontWeight: FontWeight.w800,
                        ),
                      ),
                    ),
                    const SizedBox(width: 10),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            art.title,
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: tt.titleMedium?.copyWith(
                              fontWeight: FontWeight.w800,
                            ),
                          ),
                          Text(
                            art.artistName,
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: tt.bodySmall?.copyWith(
                              color: scheme.onSurfaceVariant,
                            ),
                          ),
                        ],
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 14),
                Container(
                  padding: const EdgeInsets.all(12),
                  decoration: BoxDecoration(
                    color: scheme.surfaceContainer,
                    borderRadius: BorderRadius.circular(18),
                  ),
                  child: Column(
                    children: [
                      _MetricStatRow(
                        label: s.byBookmarks,
                        value: '${art.bookmarkCount}',
                      ),
                      _MetricStatRow(
                        label: s.byViews,
                        value: '${art.totalViews}',
                      ),
                      _MetricStatRow(label: s.byRate, value: '$ratePct%'),
                      _MetricStatRow(
                        label: s.byPages,
                        value: '${art.pageCount}P',
                      ),
                      if (art.createDate.isNotEmpty)
                        _MetricStatRow(
                          label: s.byPublished,
                          value: art.createDate.length >= 10
                              ? art.createDate.substring(0, 10)
                              : art.createDate,
                        ),
                    ],
                  ),
                ),
                const SizedBox(height: 14),
                Row(
                  mainAxisAlignment: MainAxisAlignment.end,
                  children: [
                    TextButton(
                      onPressed: () => Navigator.of(ctx).pop(),
                      child: Text(s.rankClose),
                    ),
                    if (widget.onOpenDetail != null) ...[
                      const SizedBox(width: 8),
                      FilledButton(
                        onPressed: () {
                          Navigator.of(ctx).pop();
                          widget.onOpenDetail?.call(art);
                        },
                        child: Text(s.rankOpen),
                      ),
                    ],
                  ],
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final filter = controller.collectionFilterFor(_scopeKey);
    final s = siteStrings(context);

    final rawItems = controller.localRankingItems;
    final items = controller.isLiveBackend
        ? rawItems
        : controller.filterCollectionWithUnified(
            scope: 'local_ranking',
            scopeKey: _scopeKey,
            items: rawItems,
          );
    final total =
        controller.localRankingCollectedCount ??
        preset.collectedCount ??
        controller.localRankingTotalCount;
    final matches = controller.isLiveBackend
        ? controller.localRankingTotalCount
        : items.length;
    final primarySort = _activePrimarySortField(filter);
    final isMixed = controller.rankingSiteFor(preset.id) == ptiloCombinedSite;

    var scheduled = false;
    void prefetch(int index) {
      if (scheduled ||
          index < items.length - 8 ||
          !controller.hasMoreLocalRanking ||
          controller.localRankingPageFailed) {
        return;
      }
      scheduled = true;
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (mounted && identical(items, controller.localRankingItems)) {
          controller.loadMoreLocalRanking();
        }
      });
    }

    final slivers = <Widget>[
      SliverToBoxAdapter(
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            PtiloLocalRankingRunControls(
              controller: controller,
              preset: preset,
              onBackToList: widget.onBackToList,
              total: total,
              rawCount: total,
              filteredCount: matches,
            ),
            const SizedBox(height: 8),
            PtiloLocalRankingToolbar(
              controller: controller,
              scopeKey: _scopeKey,
              totalCount: total,
              primarySort: primarySort,
            ),
            const SizedBox(height: 10),
            if (controller.loadingLocalRanking)
              const Padding(
                padding: EdgeInsets.symmetric(vertical: 28),
                child: Center(child: M3EProgressIndicator.circular()),
              )
            else if (items.isEmpty && !controller.localRankingPageFailed)
              Padding(
                padding: const EdgeInsets.symmetric(
                  horizontal: 20,
                  vertical: 32,
                ),
                child: Text(
                  total == 0 && !filter.isActive ? s.rankEmpty : s.emptyResults,
                  textAlign: TextAlign.center,
                  style: tt.bodyMedium?.copyWith(
                    color: scheme.onSurfaceVariant,
                  ),
                ),
              )
            else if (items.isNotEmpty &&
                controller.layoutModeFor('ranking') !=
                    PtiloFeedLayoutMode.stream)
              Padding(
                padding: const EdgeInsets.only(bottom: 12),
                child: _buildRankHeroBentoCard(
                  context,
                  items.first,
                  primarySort,
                  isMixed: isMixed,
                ),
              ),
          ],
        ),
      ),
      if (items.isNotEmpty)
        SliverLayoutBuilder(
          builder: (context, constraints) {
            final layout = controller.layoutModeFor('ranking');
            final spacing = resolvePtiloGridSpacing(context);
            void handleOpenArtist(String artistId, String artistName) {
              if (widget.onOpenArtist != null) {
                widget.onOpenArtist!(artistId, artistName);
              } else {
                controller.openArtistBubble(artistId, artistName);
              }
            }

            if (layout == PtiloFeedLayoutMode.stream) {
              return SliverList.separated(
                itemCount: items.length,
                separatorBuilder: (_, _) => SizedBox(height: spacing + 2),
                itemBuilder: (context, idx) {
                  prefetch(idx);
                  final art = items[idx];
                  return Center(
                    child: ConstrainedBox(
                      constraints: const BoxConstraints(
                        maxWidth: kPtiloSocialFeedMaxWidth,
                      ),
                      child: PtiloSocialIllustPost(
                        key: ValueKey(
                          'local_ranking_stream_${art.sourceId}_${art.id}',
                        ),
                        artwork: art,
                        client: controller.client,
                        sourcePrefix: 'local_ranking',
                        bookmarkCue: controller.bookmarkCue,
                        bookmarked: controller.bookmarkedIds.contains(art.id),
                        isKept: controller.keptIds.contains(art.numericId),
                        favoriteTags: controller.favoriteTags,
                        blockedTags: controller.mutedTags.toSet(),
                        onOpenDetail: () => widget.onOpenDetail?.call(art),
                        onToggleBookmark: () => controller.toggleBookmark(art),
                        onToggleKeep: () => controller.toggleKeep(art),
                        onOpenArtist: () =>
                            handleOpenArtist(art.artistId, art.artistName),
                        onQuickDownload: () => controller.enqueueDownload(art),
                        onToggleFavoriteTag: controller.toggleFavoriteTag,
                        onToggleMuteTag: (tag) =>
                            controller.mutedTags.contains(tag)
                            ? controller.removeMuteTag(tag)
                            : controller.addMuteTag(tag),
                        onOpenInBubble: () =>
                            controller.pinArtworkToBubble(art),
                      ),
                    ),
                  );
                },
              );
            }

            final cols = resolvePtiloWaterfallColumns(
              context,
              width: constraints.crossAxisExtent,
              layoutMode: layout,
              densityOffset: controller.densityOffset,
            );
            return PtiloSliverMasonryGrid<PtiloArtworkItem>(
              items: items,
              columnCount: cols,
              mainAxisSpacing: spacing,
              crossAxisSpacing: spacing,
              itemBuilder: (context, art, idx) {
                prefetch(idx);
                final rank = idx + 1;
                final width =
                    (constraints.crossAxisExtent - (cols - 1) * spacing) / cols;
                return PtiloOverlayArtworkCard(
                  rankAction: _PresetRankBadgeOverlay(
                    rank: rank,
                    metricText: width >= 210 && rank <= 3
                        ? _metricBadgeText(art, primarySort)
                        : null,
                    onTap: () => _showWorkMetricsDialog(context, art, rank),
                  ),
                  artwork: art,
                  metaBadge: isMixed
                      ? ptiloSiteLabel(controller, art.sourceId)
                      : null,
                  onOpenInBubble: () => controller.pinArtworkToBubble(art),
                  client: controller.client,
                  sourcePrefix: 'local_ranking',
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
                  favoriteTags: controller.favoriteTags,
                  blockedTags: controller.mutedTags.toSet(),
                  onOpenDetail: () => widget.onOpenDetail?.call(art),
                  onToggleBookmark: () => controller.toggleBookmark(art),
                  onOpenArtist: () =>
                      handleOpenArtist(art.artistId, art.artistName),
                  onQuickDownload: () => controller.enqueueDownload(art),
                );
              },
            );
          },
        ),
      if (controller.localRankingPageFailed)
        SliverToBoxAdapter(
          child: Center(
            child: FilledButton.tonalIcon(
              onPressed: controller.hasMoreLocalRanking
                  ? controller.loadMoreLocalRanking
                  : () => controller.loadLocalRankingForPreset(preset.id),
              icon: const Icon(Icons.refresh),
              label: Text(s.retry),
            ),
          ),
        ),
    ];
    if (widget.asSliver) return SliverMainAxisGroup(slivers: slivers);
    return CustomScrollView(
      shrinkWrap: true,
      physics: const NeverScrollableScrollPhysics(),
      slivers: slivers,
    );
  }
}

class _PresetRankBadgeOverlay extends StatelessWidget {
  const _PresetRankBadgeOverlay({
    required this.rank,
    required this.metricText,
    required this.onTap,
  });

  final int rank;
  final String? metricText;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;

    final bg = switch (rank) {
      1 => scheme.primary,
      2 => scheme.secondary,
      3 => scheme.tertiary,
      _ => Colors.black.withValues(alpha: 0.62),
    };
    final fg = switch (rank) {
      1 => scheme.onPrimary,
      2 => scheme.onSecondary,
      3 => scheme.onTertiary,
      _ => Colors.white,
    };

    if (rank <= 3) {
      final shape = VenireEntityShape.honorScoreSelected.toShapeBorder();
      return Tooltip(
        message: siteStrings(context).rankMetrics(rank: rank),
        child: SizedBox(
          width: 40,
          height: 40,
          child: Material(
            color: Colors.transparent,
            child: InkWell(
              key: ValueKey('ptilo_local_rank_$rank'),
              customBorder: shape,
              onTap: onTap,
              child: Ink(
                decoration: ShapeDecoration(color: bg, shape: shape),
                child: Center(
                  child: Text(
                    '$rank',
                    maxLines: 1,
                    style: tt.labelLarge?.copyWith(
                      color: fg,
                      fontWeight: FontWeight.w800,
                      height: 1.0,
                    ),
                  ),
                ),
              ),
            ),
          ),
        ),
      );
    }

    return Tooltip(
      message: siteStrings(context).rankMetrics(rank: rank),
      child: FilledButton(
        key: ValueKey('ptilo_local_rank_$rank'),
        style: FilledButton.styleFrom(
          backgroundColor: bg,
          foregroundColor: fg,
          minimumSize: const Size(32, 28),
          tapTargetSize: MaterialTapTargetSize.shrinkWrap,
          padding: const EdgeInsets.symmetric(horizontal: 8),
          textStyle: tt.labelSmall?.copyWith(fontWeight: FontWeight.w800),
        ),
        onPressed: onTap,
        child: Text(
          metricText == null ? '#$rank' : '#$rank · $metricText',
          maxLines: 1,
        ),
      ),
    );
  }
}

class _MetricStatRow extends StatelessWidget {
  const _MetricStatRow({required this.label, required this.value});

  final String label;
  final String value;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 4),
      child: Row(
        children: [
          Text(
            label,
            style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
          ),
          const Spacer(),
          Text(
            value,
            style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w700),
          ),
        ],
      ),
    );
  }
}
