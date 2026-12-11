import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 1:1 复刻 CMP `PtiloFollowingUserRail.kt` + `PtiloAdaptiveSocialFeed.kt` 分组切换：
/// - 关注页顶部横向画师头像轨道：自动聚合当前关注流中的活跃画师，点击即可过滤单个画师作品，长按直达画师气泡；
/// - 内置「按画师分组」切换芯片，在社交信息流模式下按画师聚合展示最新投稿。
class PtiloFollowingUserRail extends StatelessWidget {
  const PtiloFollowingUserRail({
    super.key,
    required this.controller,
    required this.items,
    required this.selectedArtistId,
    required this.groupByArtist,
    required this.onSelectArtistFilter,
    required this.onToggleGroupByArtist,
    required this.onOpenArtistBubble,
  });

  final PtiloWorkspaceController controller;
  final List<PtiloArtworkItem> items;
  final String? selectedArtistId;
  final bool groupByArtist;
  final ValueChanged<String?> onSelectArtistFilter;
  final VoidCallback onToggleGroupByArtist;
  final void Function(String artistId, String artistName) onOpenArtistBubble;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final artists = <({String id, String name, String avatarUrl, int count})>[];
    final counts = <String, int>{};
    final meta = <String, ({String name, String avatarUrl})>{};
    for (final art in items) {
      if (art.artistId.isEmpty) continue;
      counts[art.artistId] = (counts[art.artistId] ?? 0) + 1;
      meta.putIfAbsent(
        art.artistId,
        () => (
          name: art.artistName,
          avatarUrl:
              controller.artistProfileCache[art.artistId]?.avatarUrl ?? '',
        ),
      );
    }
    for (final entry in counts.entries) {
      final info = meta[entry.key]!;
      artists.add((
        id: entry.key,
        name: info.name,
        avatarUrl: info.avatarUrl,
        count: entry.value,
      ));
    }
    if (artists.isEmpty) return const SizedBox.shrink();

    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        SizedBox(
          height: 52,
          child: ListView.separated(
            key: const ValueKey('ptilo_following_user_rail'),
            scrollDirection: Axis.horizontal,
            itemCount: artists.length + 2,
            separatorBuilder: (_, _) => const SizedBox(width: 8),
            itemBuilder: (context, index) {
              if (index == 0) {
                return Center(
                  child: VenireAnimatedPill(
                    key: const ValueKey('following_group_by_artist_chip'),
                    icon: groupByArtist
                        ? Icons.workspaces_rounded
                        : Icons.view_stream_outlined,
                    label: groupByArtist ? '已按画师分组' : '按画师分组',
                    selected: groupByArtist,
                    onTap: onToggleGroupByArtist,
                  ),
                );
              }
              if (index == 1) {
                final isAll = selectedArtistId == null;
                return Center(
                  child: VenireAnimatedPill(
                    key: const ValueKey('following_rail_all_artists'),
                    label: '全部 (${artists.length})',
                    selected: isAll,
                    onTap: () => onSelectArtistFilter(null),
                  ),
                );
              }
              final artist = artists[index - 2];
              final selected = selectedArtistId == artist.id;
              return GestureDetector(
                onLongPress: () => onOpenArtistBubble(artist.id, artist.name),
                child: InputChip(
                  key: ValueKey('following_rail_artist_${artist.id}'),
                  selected: selected,
                  avatar: PtiloAvatarImage(
                    url: artist.avatarUrl,
                    name: artist.name,
                    client: controller.client,
                    size: 22,
                  ),
                  label: Text(
                    '${artist.name} (${artist.count})',
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                  ),
                  selectedColor: scheme.primaryContainer,
                  onPressed: () =>
                      onSelectArtistFilter(selected ? null : artist.id),
                ),
              );
            },
          ),
        ),
      ],
    );
  }
}

/// 1:1 复刻 CMP `PtiloAdaptiveSocialFeed.kt` 按画师分组信息流卡片：
/// 将同一画师的近期投稿折叠为横向作品预览组，点击画师头部直达画师气泡，点击作品直达详情。
class PtiloGroupedArtistSocialCard extends StatelessWidget {
  const PtiloGroupedArtistSocialCard({
    super.key,
    required this.controller,
    required this.artistId,
    required this.artistName,
    required this.artistAvatarUrl,
    required this.works,
    required this.onOpenDetail,
    required this.onOpenArtist,
  });

  final PtiloWorkspaceController controller;
  final String artistId;
  final String artistName;
  final String artistAvatarUrl;
  final List<PtiloArtworkItem> works;
  final ValueChanged<PtiloArtworkItem> onOpenDetail;
  final void Function(String artistId, String artistName) onOpenArtist;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return M3ECard(
      key: ValueKey('following_grouped_artist_$artistId'),
      variant: M3ECardVariant.filled,
      color: scheme.surfaceContainerHigh,
      borderRadius: BorderRadius.circular(24),
      elevation: 0,
      padding: const EdgeInsets.all(14),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          InkWell(
            borderRadius: BorderRadius.circular(14),
            onTap: () => onOpenArtist(artistId, artistName),
            child: Row(
              children: [
                PtiloAvatarImage(
                  url: artistAvatarUrl,
                  name: artistName,
                  client: controller.client,
                  size: 36,
                ),
                const SizedBox(width: 10),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        artistName,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: Theme.of(context).textTheme.titleSmall
                            ?.copyWith(fontWeight: FontWeight.w800),
                      ),
                      Text(
                        '${works.length} 件最新投稿 · 点击进入画师工作空间',
                        style: Theme.of(context).textTheme.labelSmall
                            ?.copyWith(color: scheme.onSurfaceVariant),
                      ),
                    ],
                  ),
                ),
                const GlyphIcon(AppGlyphs.chevronForward),
              ],
            ),
          ),
          const SizedBox(height: 12),
          SizedBox(
            height: 184,
            child: ListView.separated(
              scrollDirection: Axis.horizontal,
              itemCount: works.length,
              separatorBuilder: (_, _) => const SizedBox(width: 10),
              itemBuilder: (context, idx) {
                final art = works[idx];
                return SizedBox(
                  width: 146,
                  child: InkWell(
                    borderRadius: BorderRadius.circular(16),
                    onTap: () => onOpenDetail(art),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Expanded(
                          child: ClipRRect(
                            borderRadius: BorderRadius.circular(16),
                            child: PtiloAsyncImage(
                              url: art.cardThumbnailUrl,
                              client: controller.client,
                              fit: BoxFit.cover,
                              isThumbnail: true,
                              decodeLogicalWidth: 160,
                              headers: art.mediaHeaders.isEmpty
                                  ? null
                                  : art.mediaHeaders,
                              fallbackTopColor: art.topColor,
                              fallbackBottomColor: art.bottomColor,
                            ),
                          ),
                        ),
                        const SizedBox(height: 6),
                        Text(
                          art.title,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: Theme.of(context).textTheme.labelMedium
                              ?.copyWith(fontWeight: FontWeight.w700),
                        ),
                      ],
                    ),
                  ),
                );
              },
            ),
          ),
        ],
      ),
    );
  }
}
