import 'package:flutter/material.dart';

import '../../shell/ptilo_site_strings.dart';
import 'ptilo_site_collect_action.dart';

import 'package:venire_design_system/venire_design_system.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

import 'package:ptilo_flutter/workspace/ptilo_bulk_download_manager.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/discover/ptilo_social_feed_layout.dart';
import 'package:ptilo_flutter/features/search/ptilo_collection_filter_bar.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_external_controls_bar.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_syntax_guide.dart';
import 'package:ptilo_flutter/features/search/ptilo_visual_search_builder.dart';
import 'package:ptilo_flutter/features/search/ptilo_visual_search_builder_sheet.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_web_challenge_dialog.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 跨图源 / Booru（Danbooru / Gelbooru / Wallhaven / Prisma）搜索结果 Sliver 组。
List<Widget> buildPtiloSearchExternalSlivers({
  required BuildContext context,
  required PtiloWorkspaceController controller,
  required double horizontalPad,
  required int booruFeedMode,
  required ValueChanged<int> onSelectBooruFeedMode,
  required ValueChanged<PtiloArtworkItem> onOpenDetail,
  PtiloSettingsStore? settingsStore,
  ValueChanged<String>? onApplyExampleQuery,
  VoidCallback? onOpenSourceTools,
  VoidCallback? onSavePreset,
  VoidCallback? onHandoffResults,
  VoidCallback? onQuickReview,
  void Function(Rect? Function() anchorOf)? onOpenLayoutPopover,
  void Function(String artistId, String artistName)? onOpenArtist,
}) {
  final scheme = Theme.of(context).colorScheme;
  final c = controller;
  final layout = c.workspace.layoutModeFor('search');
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
  final strings = siteStrings(context);
  final allSources = c.activeSearchSourceId == 'all_prisma';
  void openWebCheck() => showPtiloWebChallengeSheet(
    context,
    controller: c,
    sourceId: c.activeSearchSourceId,
    sourceDisplayName: activeSrc?.descriptor.displayName,
    onSessionSynced: () => c.executeRemoteSearch(refresh: true),
  );
  void applyGeneratedQuery(String q) {
    if (onApplyExampleQuery != null) {
      onApplyExampleQuery(q);
    } else {
      c.setSearchDraft(q);
      c.executeRemoteSearch(refresh: true);
    }
  }
  final hasVisualBuilder =
      !allSources && ptiloVisualSearchSchemaFor(c.activeSearchSourceId) != null;
  void openVisualBuilder() {
    final creds = c.sourceRegistry.credentialsFor(c.activeSearchSourceId);
    final isAuth = creds.cookie.trim().isNotEmpty ||
        (creds.username.trim().isNotEmpty && creds.apiKey.trim().isNotEmpty) ||
        (creds.userId.trim().isNotEmpty && creds.apiKey.trim().isNotEmpty);
    showPtiloVisualSearchBuilderSheet(
      context,
      sourceId: c.activeSearchSourceId,
      initialQuery: c.searchQuery,
      isAuthenticated: isAuth,
      onApplyQuery: applyGeneratedQuery,
    );
  }
  return [
    SliverPadding(
      padding: EdgeInsets.fromLTRB(horizontalPad, 0, horizontalPad, 10),
      sliver: SliverToBoxAdapter(
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            PtiloExternalCapabilityControlBar(
              controller: c,
              settingsStore: settingsStore,
              visibleCount: externalItems.length,
              onOpenSourceTools: onOpenSourceTools,
              onSavePreset: onSavePreset,
              onOpenWebCheck: openWebCheck,
              onOpenVisualBuilder: hasVisualBuilder ? openVisualBuilder : null,
              onOpenSyntaxGuide:
                  ptiloSearchSyntaxSpecFor(c.activeSearchSourceId) == null
                      ? null
                      : () => showPtiloSearchSyntaxSheet(
                          context,
                          sourceId: c.activeSearchSourceId,
                          onApplyQuery: applyGeneratedQuery,
                          onOpenVisualBuilder:
                              hasVisualBuilder ? openVisualBuilder : null,
                        ),
              resultActions: [
                VenireActionIconButton(
                  key: const ValueKey('ptilo_external_bulk_download_btn'),
                  tooltip: rawExternalItems.isEmpty
                      ? strings.queue
                      : strings.bulk(count: rawExternalItems.length),
                  icon: const Icon(Icons.downloading_rounded),
                  onPressed: () => showPtiloBulkDownloadManager(
                    context,
                    controller: c,
                    initialSourceId: allSources ? null : c.activeSearchSourceId,
                    seedArtworks: rawExternalArtworks,
                  ),
                ),
                if (onQuickReview != null)
                  VenireActionIconButton(
                    key: const ValueKey(
                      'ptilo_external_search_quick_review_btn',
                    ),
                    tooltip: t.ptilo.quick_review,
                    onPressed: onQuickReview,
                    glyph: AppGlyphs.paintbrush,
                  ),
                if (onHandoffResults != null)
                  VenireActionIconButton(
                    key: const ValueKey('ptilo_external_search_handoff_rossi'),
                    tooltip: t.ptilo.reader_handoff_search,
                    onPressed: onHandoffResults,
                    glyph: AppGlyphs.book,
                  ),
              ],
              collect: allSources
                  ? null
                  : ptiloSiteCollectAction(
                      context,
                      c,
                      c.activeSearchSourceId,
                      c.searchQuery.trim(),
                      filteredExternalArtworks,
                    ),
              onCycleLayout: () {
                c.workspace.setLayoutModeFor('search', layout.nextSelectable);
              },
              onOpenLayoutPopover: onOpenLayoutPopover,
              onRefresh: () => c.executeRemoteSearch(refresh: true),
            ),
            if (!allSources)
              PtiloExternalSearchSyntaxStrip(
                sourceId: c.activeSearchSourceId,
                onApplyQuery: applyGeneratedQuery,
                onOpenVisualBuilder:
                    hasVisualBuilder ? openVisualBuilder : null,
              ),
            if (allSources)
              Align(
                alignment: AlignmentDirectional.centerStart,
                child: VenireSelectablePill(
                  key: const ValueKey('ptilo_search_md5_dedupe_chip'),
                  label: t.ptilo.md5_dedupe,
                  selected: c.prismaDeduplicateByMd5,
                  onTap: () =>
                      c.togglePrismaMd5Deduplication(!c.prismaDeduplicateByMd5),
                ),
              ),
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
                ],
              ),
              const SizedBox(height: 8),
            ],
            if (c.activeExternalError != null) ...[
              VenireStatusBanner(
                tone: VenireTone.error,
                icon: Icons.error_outline_rounded,
                title: c.activeExternalError == 'tag_limit'
                    ? siteStrings(context).tagLimit
                    : c.activeExternalError!,
                action: Wrap(
                  spacing: 6,
                  children: [
                    if (c.activeSearchSourceId != 'all_prisma')
                      OutlinedButton(
                        key: const ValueKey(
                          'ptilo_external_error_challenge_btn',
                        ),
                        onPressed: openWebCheck,
                        child: Text(strings.webCheck),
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
                        strings.hiddenItems(
                          count: c.activeExternalBlacklistHiddenCount,
                        ),
                      ),
                    ),
                  for (final stat in c.activeFanoutStats.take(6))
                    Chip(
                      key: ValueKey('ptilo_fanout_stat_${stat.sourceId}'),
                      visualDensity: VisualDensity.compact,
                      label: Text(
                        stat.error != null
                            ? '${stat.sourceId}: ${strings.error}'
                            : '${stat.sourceId}: ${stat.resultCount} (${stat.elapsedMs}ms${stat.retried ? '·${strings.retryLabel}' : ''})',
                      ),
                    ),
                ],
              ),
            ],
            if (c
                .collectionFilterFor(extScopeKey)
                .summaryChips
                .any((chip) => chip.$1 != 'sort')) ...[
              const SizedBox(height: 6),
              PtiloCollectionActiveFilterChips(
                controller: c,
                scopeKey: extScopeKey,
                separateSort: true,
              ),
            ],
            if (externalItems.isEmpty &&
                !c.loadingSearch &&
                c.activeExternalError == null)
              Padding(
                padding: const EdgeInsets.symmetric(vertical: 32),
                child: Text(
                  rawExternalItems.isEmpty
                      ? strings.empty
                      : strings.emptyResults,
                  textAlign: TextAlign.center,
                  style: Theme.of(context).textTheme.bodyMedium,
                ),
              ),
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
          final c = controller.workspace;
          final spacing = resolvePtiloGridSpacing(context);
          Widget buildExternalCard(
            ({MediaWork work, PtiloArtworkItem art}) entry,
          ) {
            final work = entry.work;
            final art = entry.art;
            final badgeParts = <String>[
              work.sourceDisplayName,
              if (work.attachments.isNotEmpty)
                strings.attachments(count: work.attachments.length),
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
              aspectRatio: computePtiloAspectRatioOrNull(
                width: art.width,
                height: art.height,
                mode: layout == PtiloFeedLayoutMode.grid
                    ? PtiloCardAspectMode.portrait
                    : c.cardAspectMode,
              ),
              favoriteTags: c.effectiveTagsForSite(art.sourceId),
              blockedTags: c.effectiveTagsForSite(art.sourceId, muted: true),
              onToggleFavoriteTag: (tag) =>
                  c.toggleSiteTag(tagWriteSourceKey(art.sourceId), tag),
              onToggleMuteTag: (tag) => c.toggleSiteTag(
                tagWriteSourceKey(art.sourceId),
                tag,
                muted: true,
              ),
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
                    strings.attachments(count: e.work.attachments.length),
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
              sourcePrefix: 'ext_${controller.activeSearchSourceId}',
              bookmarkCue: c.bookmarkCue,
              isBookmarked: (art) => c.bookmarkedIds.contains(art.id),
              isKept: (art) => c.keptIds.contains(art.numericId),
              favoriteTags: c.effectiveTagsForSite(c.activeSearchSourceId),
              blockedTags: c.effectiveTagsForSite(
                c.activeSearchSourceId,
                muted: true,
              ),
              favoriteTagsOf: (art) => c.effectiveTagsForSite(art.sourceId),
              blockedTagsOf: (art) =>
                  c.effectiveTagsForSite(art.sourceId, muted: true),
              onToggleFavoriteTagFor: (art, tag) =>
                  c.toggleSiteTag(tagWriteSourceKey(art.sourceId), tag),
              onToggleMuteTagFor: (art, tag) => c.toggleSiteTag(
                tagWriteSourceKey(art.sourceId),
                tag,
                muted: true,
              ),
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
