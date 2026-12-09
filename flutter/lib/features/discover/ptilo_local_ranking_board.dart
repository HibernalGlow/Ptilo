import 'package:flutter/material.dart' hide WidgetSpan;
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_widget_board/venire_widget_board.dart';

import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/discover/ptilo_social_feed_layout.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_board_widgets.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 本地热度榜已采集作品看板：支持离线排序、榜内关键词二次筛选、采集更新与清空。
class PtiloLocalRankingCollectedBoard extends StatelessWidget {
  const PtiloLocalRankingCollectedBoard({
    super.key,
    required this.controller,
    required this.preset,
    this.onOpenDetail,
    this.onOpenArtist,
  });

  final PtiloWorkspaceController controller;
  final PtiloSearchPreset preset;
  final ValueChanged<PtiloArtworkItem>? onOpenDetail;
  final void Function(String artistId, String artistName)? onOpenArtist;

  static const _sorts = [
    ('bookmarks', '收藏数'),
    ('views', '浏览量'),
    ('rate', '收藏率'),
    ('published', '最新'),
  ];

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final items = controller.localRankingItems;
    final total = controller.localRankingTotalCount > 0
        ? controller.localRankingTotalCount
        : (preset.collectedCount ?? items.length);
    return PtiloSearchWidgetCardShell(
      widgetId: 'local_ranking_collected_board',
      icon: Icons.local_fire_department_rounded,
      title: '本地热度榜 · ${preset.name}',
      subtitle: '已采集 $total 项 · 可离线排序与二次筛选，并随云同步保存',
      badgeText: '${items.length} 项',
      accentRole: WidgetAccentRole.tertiary,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Row(
            children: [
              FilledButton.tonalIcon(
                key: const ValueKey('ptilo_local_ranking_collect_btn'),
                onPressed: controller.collectingLocalRanking
                    ? null
                    : () => controller.collectLocalRankingForPreset(preset.id),
                icon: controller.collectingLocalRanking
                    ? const SizedBox(
                        width: 14,
                        height: 14,
                        child: CircularProgressIndicator(strokeWidth: 2),
                      )
                    : const Icon(Icons.download_for_offline_rounded, size: 16),
                label: Text(controller.collectingLocalRanking ? '采集中' : '立即采集'),
              ),
              if (total > 0) ...[
                const SizedBox(width: 6),
                IconButton(
                  tooltip: '清空本预设本地榜',
                  visualDensity: VisualDensity.compact,
                  onPressed: () =>
                      controller.clearLocalRankingForPreset(preset.id),
                  icon: const Icon(Icons.delete_sweep_outlined, size: 18),
                ),
              ],
            ],
          ),
          const SizedBox(height: 8),
          Wrap(
            spacing: 6,
            runSpacing: 6,
            crossAxisAlignment: WrapCrossAlignment.center,
            children: [
              ConnectedButtonGroup.singleSelect<String>(
                size: ConnectedButtonSize.xs,
                selected: controller.localRankingSort,
                onChanged: (key) => controller.loadLocalRankingForPreset(
                  preset.id,
                  sort: key,
                ),
                options: [
                  for (final (key, label) in _sorts)
                    ConnectedButtonOption<String>(
                      value: key,
                      label: Text(label),
                    ),
                ],
              ),
              SizedBox(
                width: 180,
                child: TextField(
                  key: const ValueKey('ptilo_local_ranking_keyword_input'),
                  decoration: InputDecoration(
                    isDense: true,
                    hintText: '榜内关键词筛选',
                    contentPadding: const EdgeInsets.symmetric(
                      horizontal: 10,
                      vertical: 8,
                    ),
                    border: OutlineInputBorder(
                      borderRadius: BorderRadius.circular(12),
                    ),
                  ),
                  onSubmitted: (kw) => controller.loadLocalRankingForPreset(
                    preset.id,
                    keyword: kw,
                  ),
                ),
              ),
            ],
          ),
          if (controller.lastLocalRankingError != null) ...[
            const SizedBox(height: 8),
            Text(
              '采集/加载失败：${controller.lastLocalRankingError}',
              style: Theme.of(context).textTheme.bodySmall?.copyWith(
                color: scheme.error,
              ),
            ),
          ],
          const SizedBox(height: 10),
          if (controller.loadingLocalRanking)
            const Padding(
              padding: EdgeInsets.symmetric(vertical: 20),
              child: Center(child: M3EProgressIndicator.circular()),
            )
          else if (items.isEmpty)
            Padding(
              padding: const EdgeInsets.symmetric(vertical: 16),
              child: Text(
                '当前预设还没有本地采集作品。点击上方「立即采集」即可从 Pixiv 抓取并纳入云同步。',
                style: Theme.of(context).textTheme.bodySmall?.copyWith(
                  color: scheme.onSurfaceVariant,
                ),
              ),
            )
          else
            LayoutBuilder(
              builder: (context, constraints) {
                final layout = controller.layoutModeFor('ranking');
                final spacing = resolvePtiloGridSpacing(context);
                void handleOpenArtist(String artistId, String artistName) {
                  if (onOpenArtist != null) {
                    onOpenArtist!(artistId, artistName);
                  } else {
                    controller.openArtistBubble(artistId, artistName);
                  }
                }

                if (layout == PtiloFeedLayoutMode.stream) {
                  return ListView.separated(
                    shrinkWrap: true,
                    physics: const NeverScrollableScrollPhysics(),
                    itemCount: items.length,
                    separatorBuilder: (_, _) => SizedBox(height: spacing + 2),
                    itemBuilder: (context, idx) {
                      final art = items[idx];
                      return Center(
                        child: ConstrainedBox(
                          constraints: const BoxConstraints(
                            maxWidth: kPtiloSocialFeedMaxWidth,
                          ),
                          child: PtiloSocialIllustPost(
                            key: ValueKey('local_ranking_stream_${art.id}'),
                            artwork: art,
                            client: controller.client,
                            sourcePrefix: 'local_ranking',
                            bookmarkCue: controller.bookmarkCue,
                            bookmarked: controller.bookmarkedIds.contains(
                              art.id,
                            ),
                            isKept: controller.keptIds.contains(art.numericId),
                            favoriteTags: controller.favoriteTags,
                            blockedTags: controller.mutedTags.toSet(),
                            onOpenDetail: () => onOpenDetail?.call(art),
                            onToggleBookmark: () =>
                                controller.toggleBookmark(art),
                            onToggleKeep: () => controller.toggleKeep(art),
                            onOpenArtist: () =>
                                handleOpenArtist(art.artistId, art.artistName),
                            onQuickDownload: () =>
                                controller.enqueueDownload(art),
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
                  width: constraints.maxWidth,
                  layoutMode: layout,
                  densityOffset: controller.densityOffset,
                );
                return GridView.builder(
                  shrinkWrap: true,
                  physics: const NeverScrollableScrollPhysics(),
                  gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
                    crossAxisCount: cols,
                    mainAxisSpacing: spacing,
                    crossAxisSpacing: spacing,
                    childAspectRatio: 0.78,
                  ),
                  itemCount: items.length,
                  itemBuilder: (context, idx) {
                    final art = items[idx];
                    return PtiloOverlayArtworkCard(
                      artwork: art,
                      onOpenInBubble: () => controller.pinArtworkToBubble(art),
                      client: controller.client,
                      sourcePrefix: 'local_ranking',
                      bookmarkCue: controller.bookmarkCue,
                      bookmarked: controller.bookmarkedIds.contains(art.id),
                      isKept: controller.keptIds.contains(art.numericId),
                      infoStyle: controller.cardInfoStyle,
                      enableMultiCarousel:
                          controller.masonryMultiImageCarousel,
                      enableDragFollow: controller.cardDragFollow,
                      aspectRatio: computePtiloAspectRatio(
                        width: art.width,
                        height: art.height,
                        mode: layout == PtiloFeedLayoutMode.grid
                            ? PtiloCardAspectMode.square
                            : controller.cardAspectMode,
                      ),
                      favoriteTags: controller.favoriteTags,
                      blockedTags: controller.mutedTags.toSet(),
                      onOpenDetail: () => onOpenDetail?.call(art),
                      onToggleBookmark: () => controller.toggleBookmark(art),
                      onOpenArtist: () =>
                          handleOpenArtist(art.artistId, art.artistName),
                      onQuickDownload: () => controller.enqueueDownload(art),
                    );
                  },
                );
              },
            ),
        ],
      ),
    );
  }
}
