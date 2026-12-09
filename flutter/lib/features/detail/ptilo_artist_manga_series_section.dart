import 'package:flutter/material.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/detail/ptilo_manga_series_workspace_host.dart';
import 'package:ptilo_flutter/features/reader/ptilo_reader_collection.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 画师工作区内的 Expressive 漫画/插画系列横滑书架（参考 CMP `PtiloArtistSeriesTabs.kt`）。
List<({String title, List<PtiloArtworkItem> works})>
groupPtiloArtistMangaSeries(List<PtiloArtworkItem> works) {
  final grouped = <String, List<PtiloArtworkItem>>{};
  for (final work in works) {
    if (work.mediaType == PtiloMediaLens.novel) continue;
    final title = (work.seriesTitle ?? '').trim();
    if (title.isEmpty) continue;
    grouped.putIfAbsent(title, () => <PtiloArtworkItem>[]).add(work);
  }
  return [
    for (final entry in grouped.entries) (title: entry.key, works: entry.value),
  ];
}

List<Widget> buildPtiloArtistMangaSeriesSlivers(
  BuildContext context, {
  required PtiloWorkspaceController controller,
  required String workspaceId,
  required String artistId,
  required String authorName,
  required List<PtiloArtworkItem> works,
  ValueChanged<PtiloReaderWorks>? onHandoffWorks,
}) {
  final groups = groupPtiloArtistMangaSeries(works);
  if (groups.isEmpty) return const [];
  final scheme = Theme.of(context).colorScheme;
  final textTheme = Theme.of(context).textTheme;
  return [
    SliverPadding(
      padding: const EdgeInsets.fromLTRB(12, 10, 12, 6),
      sliver: SliverToBoxAdapter(
        child: DetailBentoSectionHeader(
          title: '漫画系列',
          trailing: [DetailMiniPill(label: '${groups.length} 个系列')],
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
              final coverUrl = group.works
                  .map((w) => w.previewUrl)
                  .firstWhere((u) => u.isNotEmpty, orElse: () => '');
              final totalPages = group.works.fold<int>(
                0,
                (sum, w) => sum + w.pageCount,
              );
              return SizedBox(
                width: 262,
                child: Material(
                  color: scheme.surfaceContainer,
                  shape: VenireShapeTokens.cardShape,
                  clipBehavior: Clip.antiAlias,
                  child: InkWell(
                    key: ValueKey('ptilo_artist_manga_series_$index'),
                    onTap: () => showPtiloMangaSeriesWorkspaceSheet(
                      context,
                      controller: controller,
                      seriesTitle: group.title,
                      artistId: artistId,
                      authorName: authorName,
                      coverUrl: coverUrl,
                      initialWorks: group.works,
                      onOpenArtwork: (art) =>
                          controller.openBubbleDetail(workspaceId, art),
                      onOpenReader: (art, {int page = 0}) => controller
                          .openBubbleDetail(workspaceId, art, page: page),
                      onHandoffWorks: onHandoffWorks,
                    ),
                    child: Padding(
                      padding: const EdgeInsets.all(10),
                      child: Row(
                        children: [
                          if (coverUrl.isNotEmpty)
                            SizedBox(
                              width: 58,
                              height: 82,
                              child: Material(
                                color: scheme.surfaceContainerHighest,
                                shape: VenireShapeTokens.all(12),
                                clipBehavior: Clip.antiAlias,
                                child: PtiloAsyncImage(
                                  url: coverUrl,
                                  client: controller.client,
                                  fit: BoxFit.cover,
                                  fallbackIcon: Icons.auto_stories_rounded,
                                ),
                              ),
                            )
                          else
                            VenireShapedBox(
                              surface: VenireShapeSurface.badge,
                              salt: index + 3,
                              width: 44,
                              height: 44,
                              color: scheme.secondaryContainer,
                              child: Icon(
                                Icons.auto_stories_rounded,
                                size: 20,
                                color: scheme.onSecondaryContainer,
                              ),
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
                                Wrap(
                                  spacing: 5,
                                  runSpacing: 4,
                                  children: [
                                    DetailMiniPill(
                                      label: '共 ${group.works.length} 话',
                                      highlighted: true,
                                    ),
                                    if (totalPages > 0)
                                      DetailMiniPill(label: '${totalPages}P'),
                                  ],
                                ),
                              ],
                            ),
                          ),
                          Icon(
                            Icons.chevron_right_rounded,
                            size: 18,
                            color: scheme.onSurfaceVariant,
                          ),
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
