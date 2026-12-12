import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

import 'package:ptilo_flutter/workspace/ptilo_bulk_download_manager.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/discover/ptilo_social_feed_layout.dart';
import 'package:ptilo_flutter/features/search/ptilo_collection_filter_bar.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_external_controls_bar.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_web_challenge_dialog.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 跨图源 / Booru（Danbooru / Gelbooru / Wallhaven / Prisma）搜索结果 Sliver 组。
List<Widget> buildPtiloSearchExternalSlivers({
  required BuildContext context,
  required PtiloWorkspaceController controller,
  required double horizontalPad,
  required int booruFeedMode,
  required ValueChanged<int> onSelectBooruFeedMode,
  required ValueChanged<PtiloArtworkItem> onOpenDetail,
  VoidCallback? onHandoffResults,
  VoidCallback? onQuickReview,
  void Function(Rect? Function() anchorOf)? onOpenLayoutPopover,
  void Function(String artistId, String artistName)? onOpenArtist,
}) {
  final scheme = Theme.of(context).colorScheme;
  final c = controller;
  final layout = c.layoutModeFor('search');
  final activeSrc = c.sourceRegistry.byId(c.activeSearchSourceId);
  final extScopeKey = 'ext_search:${c.activeSearchSourceId}';
  final rawExternalItems = [
    for (final work in c.activeExternalWorks)
      (work: work, art: c.externalWorkToArtworkItem(work)),
  ];
  final rawExternalArtworks = [for (final e in rawExternalItems) e.art];
  final filteredExternalArtworks = c.filterCollectionWithUnified(
    scope: 'external_search',
    scopeKey: extScopeKey,
    items: rawExternalArtworks,
  );
  final extEntryById = {
    for (final e in rawExternalItems) (e.art.sourceId, e.art.id): e,
  };
  final externalItems = [
    for (final art in filteredExternalArtworks)
      ?extEntryById[(art.sourceId, art.id)],
  ];
  return [
    SliverPadding(
      padding: EdgeInsets.fromLTRB(horizontalPad, 0, horizontalPad, 10),
      sliver: SliverToBoxAdapter(
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            PtiloExternalCapabilityControlBar(
              controller: c,
              onCycleLayout: () {
                c.setLayoutModeFor('search', layout.nextSelectable);
              },
              onOpenLayoutPopover: onOpenLayoutPopover,
              onRefresh: () => c.executeRemoteSearch(refresh: true),
            ),
            const SizedBox(height: 8),
            if (c.activeSearchSourceId != 'all_prisma')
              Builder(
                builder: (context) {
                  final activeSrc = c.sourceRegistry.byId(
                    c.activeSearchSourceId,
                  );
                  final services =
                      activeSrc?.descriptor.supportedServices ?? const [];
                  if (services.isEmpty) return const SizedBox.shrink();
                  return Padding(
                    padding: const EdgeInsets.only(bottom: 8),
                    child: Wrap(
                      spacing: 6,
                      runSpacing: 6,
                      children: [
                        for (final svc in services)
                          VenireSelectablePill(
                            label: svc.label,
                            selected: c.activeCreatorService == svc,
                            onTap: () => c.selectCreatorService(svc),
                          ),
                      ],
                    ),
                  );
                },
              ),
            if (c.activeTranslatedQuery != null) ...[
              Row(
                children: [
                  Expanded(
                    child: Tooltip(
                      message: [
                        c.activeTranslatedQuery!.requestPreview,
                        for (final note in c.activeTranslatedQuery!.notes)
                          '• $note',
                      ].join('\n'),
                      child: Container(
                        height: 36,
                        padding: const EdgeInsets.symmetric(horizontal: 14),
                        alignment: Alignment.centerLeft,
                        decoration: ShapeDecoration(
                          color: scheme.surfaceContainerHigh,
                          shape: const StadiumBorder(),
                        ),
                        child: Text(
                          t.ptilo
                              .dialect_translation_c_activetranslatedquery_requestpreview(
                                ph1: c.activeTranslatedQuery!.requestPreview,
                              ),
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: Theme.of(context).textTheme.bodySmall
                              ?.copyWith(color: scheme.primary),
                        ),
                      ),
                    ),
                  ),
                  const SizedBox(width: 6),
                  IconButton.filledTonal(
                    key: const ValueKey('ptilo_prisma_to_pool_btn'),
                    tooltip:
                        t.ptilo.one_click_save_as_a_pure_kotlin_local_tag_pool,
                    onPressed: c.createLocalPoolFromActiveSource,
                    icon: const GlyphIcon(AppGlyphs.storage, size: 18),
                  ),
                ],
              ),
              const SizedBox(height: 8),
            ],
            _PtiloCrossSiteReSearchStrip(controller: c),
            if (c.activeExternalError != null) ...[
              VenireStatusBanner(
                tone: VenireTone.error,
                icon: Icons.error_outline_rounded,
                title: c.activeExternalError!,
                action: Wrap(
                  spacing: 6,
                  children: [
                    if (c.activeSearchSourceId != 'all_prisma')
                      OutlinedButton(
                        key: const ValueKey(
                          'ptilo_external_error_challenge_btn',
                        ),
                        onPressed: () => showPtiloWebChallengeSheet(
                          context,
                          controller: c,
                          sourceId: c.activeSearchSourceId,
                          sourceDisplayName: activeSrc?.descriptor.displayName,
                          onSessionSynced: () =>
                              c.executeRemoteSearch(refresh: true),
                        ),
                        child: const Text('网页过盾'),
                      ),
                    FilledButton.tonal(
                      key: const ValueKey('ptilo_external_retry_btn'),
                      onPressed: c.loadingSearch
                          ? null
                          : () => c.executeRemoteSearch(refresh: true),
                      child: Text(t.ptilo.retry),
                    ),
                  ],
                ),
              ),
              const SizedBox(height: 10),
            ],
            Wrap(
              spacing: 8,
              runSpacing: 6,
              crossAxisAlignment: WrapCrossAlignment.center,
              alignment: WrapAlignment.spaceBetween,
              children: [
                Text(
                  t.ptilo
                      .prisma_inherited_site_results_c_activeexternalworks_length(
                        ph1: c.activeExternalWorks.length,
                      ),
                  style: Theme.of(context).textTheme.titleSmall
                      ?.copyWith(fontWeight: FontWeight.w700),
                ),
                Wrap(
                  spacing: 6,
                  runSpacing: 6,
                  children: [
                    PtiloCollectionFilterButton(
                      controller: c,
                      scopeKey: extScopeKey,
                      title: '跨源结果筛选',
                      subtitle: '共享搜索筛选全部能力，在当前跨源结果集内即时过滤',
                      totalCount: rawExternalItems.length,
                    ),
                    if (c.activeSearchSourceId != 'all_prisma')
                      VenireSelectablePill(
                        key: const ValueKey('ptilo_external_web_challenge_btn'),
                        selected: false,
                        icon: Icons.verified_user_outlined,
                        label: '网页过盾',
                        onTap: () => showPtiloWebChallengeSheet(
                          context,
                          controller: c,
                          sourceId: c.activeSearchSourceId,
                          sourceDisplayName: activeSrc?.descriptor.displayName,
                          onSessionSynced: () =>
                              c.executeRemoteSearch(refresh: true),
                        ),
                      ),
                    VenireSelectablePill(
                      key: const ValueKey('ptilo_external_bulk_download_btn'),
                      selected: false,
                      icon: Icons.downloading_rounded,
                      label: c.activeExternalWorks.isEmpty
                          ? '下载队列'
                          : '批量下载 (${c.activeExternalWorks.length})',
                      onTap: () => showPtiloBulkDownloadManager(
                        context,
                        controller: c,
                        initialSourceId: c.activeSearchSourceId == 'all_prisma'
                            ? null
                            : c.activeSearchSourceId,
                        seedArtworks: [
                          for (final w in c.activeExternalWorks)
                            c.externalWorkToArtworkItem(w),
                        ],
                      ),
                    ),
                    if (onQuickReview != null)
                      IconButton.filledTonal(
                        key: const ValueKey(
                          'ptilo_external_search_quick_review_btn',
                        ),
                        tooltip: t.ptilo.quick_review,
                        onPressed: onQuickReview,
                        icon: const GlyphIcon(AppGlyphs.paintbrush, size: 18),
                      ),
                    if (onHandoffResults != null)
                      IconButton.filledTonal(
                        key: const ValueKey(
                          'ptilo_external_search_handoff_rossi',
                        ),
                        tooltip: t.ptilo.reader_handoff_search,
                        onPressed: onHandoffResults,
                        icon: const GlyphIcon(AppGlyphs.book, size: 18),
                      ),
                  ],
                ),
              ],
            ),
            if (c.activeExternalBlacklistHiddenCount > 0 ||
                c.activeFanoutStats.isNotEmpty) ...[
              const SizedBox(height: 6),
              Wrap(
                spacing: 6,
                runSpacing: 6,
                children: [
                  if (c.activeExternalBlacklistHiddenCount > 0)
                    Chip(
                      key: const ValueKey('ptilo_external_blacklist_chip'),
                      visualDensity: VisualDensity.compact,
                      avatar: const GlyphIcon(AppGlyphs.shield, size: 14),
                      label: Text(
                        '黑名单已过滤 ${c.activeExternalBlacklistHiddenCount} 项',
                      ),
                    ),
                  for (final stat in c.activeFanoutStats.take(6))
                    Chip(
                      key: ValueKey('ptilo_fanout_stat_${stat.sourceId}'),
                      visualDensity: VisualDensity.compact,
                      label: Text(
                        stat.error != null
                            ? '${stat.sourceId}: 失败'
                            : '${stat.sourceId}: ${stat.resultCount} (${stat.elapsedMs}ms${stat.retried ? '·重试' : ''})',
                      ),
                    ),
                ],
              ),
            ],
            if (c.collectionFilterFor(extScopeKey).isActive) ...[
              const SizedBox(height: 6),
              PtiloCollectionActiveFilterChips(
                controller: c,
                scopeKey: extScopeKey,
                totalCount: rawExternalItems.length,
                filteredCount: externalItems.length,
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
        (c.activeExternalHasNextPage || c.searchNextCursor != null) ? 0 : 96,
      ),
      sliver: SliverLayoutBuilder(
        builder: (context, constraints) {
          final spacing = resolvePtiloGridSpacing(context);
          Widget buildExternalCard(
            ({MediaWork work, PtiloArtworkItem art}) entry,
          ) {
            final work = entry.work;
            final art = entry.art;
            final badgeParts = <String>[
              work.sourceDisplayName,
              if (work.attachments.isNotEmpty) '${work.attachments.length} 附件',
              if (work.chapters.isNotEmpty)
                t.ptilo.work_chapters_length_chapters(
                  ph1: work.chapters.length,
                ),
            ];
            return PtiloOverlayArtworkCard(
              artwork: art,
              onOpenInBubble: () => c.pinArtworkToBubble(art),
              client: c.client,
              sourcePrefix: 'ext_${work.sourceId}',
              metaBadge: badgeParts.join(' · '),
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
              onOpenDetail: () => onOpenDetail(art),
              onToggleBookmark: () => c.toggleBookmark(art),
              onOpenArtist: () {
                if (onOpenArtist != null) {
                  onOpenArtist(art.artistId, art.artistName);
                } else {
                  c.openArtistBubble(art.artistId, art.artistName);
                }
              },
              onQuickDownload: () => c.enqueueDownload(art),
            );
          }

          if (layout == PtiloFeedLayoutMode.stream) {
            final metaById = <String, String>{
              for (final e in externalItems)
                e.art.id: [
                  e.work.sourceDisplayName,
                  if (e.work.attachments.isNotEmpty)
                    '${e.work.attachments.length} 附件',
                  if (e.work.chapters.isNotEmpty)
                    t.ptilo.work_chapters_length_chapters(
                      ph1: e.work.chapters.length,
                    ),
                ].join(' · '),
            };
            return buildPtiloStandardSocialFeedSliver(
              context,
              items: [for (final e in externalItems) e.art],
              width: constraints.crossAxisExtent,
              spacing: spacing,
              client: c.client,
              sourcePrefix: 'ext_${c.activeSearchSourceId}',
              bookmarkCue: c.bookmarkCue,
              isBookmarked: (art) => c.bookmarkedIds.contains(art.id),
              isKept: (art) => c.keptIds.contains(art.numericId),
              favoriteTags: c.favoriteTags,
              blockedTags: c.mutedTags.toSet(),
              metaBadgeOf: (art) => metaById[art.id],
              onOpenDetail: onOpenDetail,
              onToggleBookmark: c.toggleBookmark,
              onOpenArtist: (artistId, artistName) {
                if (onOpenArtist != null) {
                  onOpenArtist(artistId, artistName);
                } else {
                  c.openArtistBubble(artistId, artistName);
                }
              },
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
          return PtiloSliverMasonryGrid(
            items: externalItems,
            columnCount: cols,
            mainAxisSpacing: spacing,
            crossAxisSpacing: spacing,
            itemBuilder: (context, entry, _) => buildExternalCard(entry),
          );
        },
      ),
    ),
    if (c.activeExternalHasNextPage)
      SliverPadding(
        padding: EdgeInsets.fromLTRB(
          horizontalPad,
          12,
          horizontalPad,
          c.searchNextCursor != null ? 0 : 96,
        ),
        sliver: SliverToBoxAdapter(
          child: Center(
            child: FilledButton.tonal(
              key: const ValueKey('ptilo_external_load_more_btn'),
              onPressed: c.loadingSearch
                  ? null
                  : () => c.executeRemoteSearch(refresh: false),
              child: Text(t.ptilo.load_more_illustrations),
            ),
          ),
        ),
      ),
  ];
}

/// 轻量「换站重搜」条：保持单站纯净导航的同时，一键带着当前关键词切到其他站点重新搜索。
class _PtiloCrossSiteReSearchStrip extends StatelessWidget {
  const _PtiloCrossSiteReSearchStrip({required this.controller});

  final PtiloWorkspaceController controller;

  @override
  Widget build(BuildContext context) {
    final scope = PtiloWorkspaceSwitcherScope.maybeOf(context);
    final query = controller.searchQuery.trim();
    if (scope == null || query.isEmpty) return const SizedBox.shrink();

    final ordered = scope.registry.orderedWorkspaces.isNotEmpty
        ? scope.registry.orderedWorkspaces
        : scope.registry.workspaces;
    final others = ordered
        .where((w) => w.id != scope.registry.activeWorkspaceId)
        .take(6)
        .toList(growable: false);
    if (others.isEmpty) return const SizedBox.shrink();

    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    return Padding(
      padding: const EdgeInsets.only(bottom: 8),
      child: Wrap(
        spacing: 6,
        runSpacing: 6,
        crossAxisAlignment: WrapCrossAlignment.center,
        children: [
          Text(
            '换站重搜「$query」',
            style: tt.labelSmall?.copyWith(
              color: scheme.onSurfaceVariant,
              fontWeight: FontWeight.w600,
            ),
          ),
          for (final ws in others)
            VenireSelectablePill(
              key: ValueKey('ptilo_cross_site_research_${ws.id}'),
              selected: false,
              icon: Icons.travel_explore_rounded,
              label: ws.name,
              onTap: () async {
                if (scope.onCrossSiteReSearch != null) {
                  await scope.onCrossSiteReSearch!(ws.id, query);
                  return;
                }
                await scope.onSwitchWorkspace(ws.id);
                controller.setSearchDraft(query);
                await controller.executeRemoteSearch(refresh: true);
              },
            ),
        ],
      ),
    );
  }
}
