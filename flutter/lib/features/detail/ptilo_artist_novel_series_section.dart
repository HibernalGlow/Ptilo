import 'package:flutter/material.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/reader/ptilo_novel_download_studio.dart';
import 'package:ptilo_flutter/features/reader/ptilo_novel_series_workspace_host.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

import 'package:venire_design_system/venire_design_system.dart';
/// 画师工作区内的 Expressive 小说系列横滑书架与条目卡片（参考 CMP `PtiloArtistSeriesTabs.kt`）。
List<({String title, List<PtiloArtworkItem> chapters})>
groupPtiloArtistNovelSeries(List<PtiloArtworkItem> novels) {
  final grouped = <(int?, String), List<PtiloArtworkItem>>{};
  for (final novel in novels) {
    final title = (novel.seriesTitle ?? '').trim();
    if (title.isEmpty) continue;
    final key = (novel.seriesId, novel.seriesId == null ? title : '');
    grouped.putIfAbsent(key, () => <PtiloArtworkItem>[]).add(novel);
  }
  return [
    for (final chapters in grouped.values)
      (title: chapters.first.seriesTitle!.trim(), chapters: chapters),
  ];
}

void openPtiloArtistNovelSeriesSheet(
  BuildContext context, {
  required PtiloWorkspaceController controller,
  required String artistId,
  required String authorName,
  required String seriesTitle,
  required List<PtiloArtworkItem> chapters,
  int? seriesId,
}) {
  final coverUrl = chapters
      .map((e) => e.previewUrl)
      .firstWhere((u) => u.isNotEmpty, orElse: () => '');
  final ids = chapters.map((chapter) => chapter.seriesId).whereType<int>().toSet();
  final resolvedId = seriesId ?? (ids.length == 1 ? ids.single : null);
  showPtiloNovelSeriesWorkspaceSheet(
    context,
    controller: controller,
    seriesTitle: seriesTitle,
    seriesId: resolvedId?.toString(),
    artistId: artistId,
    authorName: authorName,
    coverUrl: coverUrl,
    initialChapters: [
      for (final ch in chapters)
        PtiloNovelSeriesChapter(
          novelId: ch.id,
          title: ch.title,
          authorName: ch.artistName.isNotEmpty ? ch.artistName : authorName,
          seriesTitle: seriesTitle,
          coverUrl: ch.previewUrl,
        ),
    ],
  );
}

List<Widget> buildPtiloArtistNovelSeriesSlivers(
  BuildContext context, {
  required PtiloWorkspaceController controller,
  required String artistId,
  required String authorName,
  required List<PtiloArtworkItem> novels,
}) {
  final groups = groupPtiloArtistNovelSeries(novels);
  if (groups.isEmpty) return const [];
  final scheme = Theme.of(context).colorScheme;
  final textTheme = Theme.of(context).textTheme;
  final allSeriesIds = {
    for (final group in groups)
      for (final ch in group.chapters)
        if (ch.seriesId != null && ch.seriesId! > 0) ch.seriesId!,
  }.toList(growable: false);
  return [
    SliverPadding(
      padding: const EdgeInsets.fromLTRB(12, 12, 12, 6),
      sliver: SliverToBoxAdapter(
        child: DetailBentoSectionHeader(
          title: '小说系列',
          trailing: [
            DetailMiniPill(label: '${groups.length} 个系列'),
            FilledButton.tonalIcon(
              key: const ValueKey('ptilo_artist_cross_series_download_btn'),
              onPressed: () => showPtiloNovelMergeStudioSheet(
                context,
                client: controller.client,
                seriesIds: allSeriesIds,
                initialMode: groups.length >= 2
                    ? PtiloNovelDownloadMode.mergePerSeries
                    : PtiloNovelDownloadMode.merge,
                onDownloadsChanged: controller.refreshDownloadTasks,
                items: [
                  for (final group in groups)
                    for (final ch in group.chapters)
                      PtiloNovelMergeItem(
                        id: ch.id,
                        title: ch.title,
                        authorName: ch.artistName.isNotEmpty
                            ? ch.artistName
                            : authorName,
                        seriesId: ch.seriesId,
                        seriesTitle: group.title,
                      ),
                ],
              ),
              style: FilledButton.styleFrom(
                visualDensity: VisualDensity.compact,
                padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
                shape: VenireShapeTokens.pill(),
              ),
              icon: const GlyphIcon(AppGlyphs.download, size: 15),
              label: Text(groups.length >= 2 ? '跨系列合并下载' : '合并下载'),
            ),
          ],
        ),
      ),
    ),
    SliverPadding(
      padding: const EdgeInsets.fromLTRB(12, 0, 12, 10),
      sliver: SliverToBoxAdapter(
        child: SizedBox(
          height: 112,
          child: ListView.separated(
            scrollDirection: Axis.horizontal,
            itemCount: groups.length,
            separatorBuilder: (_, _) => const SizedBox(width: 10),
            itemBuilder: (context, index) {
              final group = groups[index];
              return SizedBox(
                width: 248,
                child: Material(
                  color: scheme.surfaceContainer,
                  shape: VenireShapeTokens.cardShape,
                  clipBehavior: Clip.antiAlias,
                  child: InkWell(
                    key: ValueKey('ptilo_artist_novel_series_$index'),
                    onTap: () => openPtiloArtistNovelSeriesSheet(
                      context,
                      controller: controller,
                      artistId: artistId,
                      authorName: authorName,
                      seriesTitle: group.title,
                      chapters: group.chapters,
                    ),
                    child: Padding(
                      padding: const EdgeInsets.all(12),
                      child: Row(
                        children: [
                          VenireShapedBox(
                            surface: VenireShapeSurface.badge,
                            salt: index,
                            width: 42,
                            height: 42,
                            color: scheme.tertiaryContainer,
                            child: GlyphIcon(AppGlyphs.book, fill: 1.0, size: 20, color: scheme.onTertiaryContainer),
                          ),
                          const SizedBox(width: 10),
                          Expanded(
                            child: Column(
                              mainAxisAlignment: MainAxisAlignment.center,
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text(
                                  group.title,
                                  maxLines: 2,
                                  overflow: TextOverflow.ellipsis,
                                  style: textTheme.titleSmall?.copyWith(
                                    fontWeight: FontWeight.w800,
                                  ),
                                ),
                                const SizedBox(height: 6),
                                DetailMiniPill(
                                  label: '共 ${group.chapters.length} 章',
                                  highlighted: true,
                                ),
                              ],
                            ),
                          ),
                          GlyphIcon(AppGlyphs.chevronForward, size: 18, color: scheme.onSurfaceVariant),
                        ],
                      ),
                    ),
                  ),
                ),
              );
            },
          ),
        ),
      ),
    ),
  ];
}

class PtiloArtistExpressiveNovelTile extends StatelessWidget {
  const PtiloArtistExpressiveNovelTile({
    super.key,
    required this.controller,
    required this.artistId,
    required this.authorName,
    required this.novel,
    required this.allNovels,
  });

  final PtiloWorkspaceController controller;
  final String artistId;
  final String authorName;
  final PtiloArtworkItem novel;
  final List<PtiloArtworkItem> allNovels;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final seriesTitle = (novel.seriesTitle ?? '').trim();
    return Material(
      color: scheme.surfaceContainer,
      shape: VenireShapeTokens.cardShape,
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        key: ValueKey('ptilo_artist_novel_${novel.id}'),
        onTap: () => controller.openNovelBubble(
          novel,
          initialWindowMode: controller.bubbles.windowMode,
        ),
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 10),
          child: Row(
            children: [
              SizedBox(
                width: 40,
                height: 52,
                child: Material(
                  color: scheme.surfaceContainerHighest,
                  shape: VenireShapeTokens.all(12),
                  clipBehavior: Clip.antiAlias,
                  child: PtiloAsyncImage(
                    url: novel.previewUrl,
                    client: controller.client,
                    fit: BoxFit.cover,
                    isThumbnail: true,
                    decodeLogicalWidth: 64,
                    fallbackIcon: Icons.menu_book_rounded,
                  ),
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      novel.title,
                      maxLines: 2,
                      overflow: TextOverflow.ellipsis,
                      style: textTheme.titleSmall?.copyWith(
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                    if (seriesTitle.isNotEmpty) ...[
                      const SizedBox(height: 5),
                      Material(
                        color: scheme.tertiaryContainer.withValues(alpha: 0.8),
                        shape: VenireShapeTokens.pill(),
                        clipBehavior: Clip.antiAlias,
                        child: InkWell(
                          key: ValueKey(
                            'ptilo_artist_novel_series_pill_${novel.id}',
                          ),
                          onTap: () {
                            final sameSeries = allNovels
                                .where(
                                  (item) => novel.seriesId != null
                                      ? novel.seriesId == item.seriesId
                                      : (item.seriesTitle ?? '').trim() == seriesTitle,
                                )
                                .toList(growable: false);
                            openPtiloArtistNovelSeriesSheet(
                              context,
                              controller: controller,
                              artistId: artistId,
                              authorName: authorName,
                              seriesTitle: seriesTitle,
                              seriesId: novel.seriesId,
                              chapters:
                                  sameSeries.isNotEmpty ? sameSeries : [novel],
                            );
                          },
                          child: Padding(
                            padding: const EdgeInsets.symmetric(
                              horizontal: 9,
                              vertical: 3,
                            ),
                            child: Row(
                              mainAxisSize: MainAxisSize.min,
                              children: [
                                GlyphIcon(AppGlyphs.book, fill: 1.0, size: 12, color: scheme.onTertiaryContainer),
                                const SizedBox(width: 4),
                                Flexible(
                                  child: Text(
                                    '系列 · 《$seriesTitle》',
                                    maxLines: 1,
                                    overflow: TextOverflow.ellipsis,
                                    style: textTheme.labelSmall?.copyWith(
                                      color: scheme.onTertiaryContainer,
                                      fontWeight: FontWeight.w700,
                                    ),
                                  ),
                                ),
                              ],
                            ),
                          ),
                        ),
                      ),
                    ],
                    if (novel.tags.isNotEmpty) ...[
                      const SizedBox(height: 4),
                      Text(
                        novel.tags.take(4).join(' · '),
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: textTheme.labelSmall?.copyWith(
                          color: scheme.onSurfaceVariant,
                        ),
                      ),
                    ],
                  ],
                ),
              ),
              const SizedBox(width: 8),
              GlyphIcon(AppGlyphs.chevronForward, color: scheme.onSurfaceVariant),
            ],
          ),
        ),
      ),
    );
  }
}
