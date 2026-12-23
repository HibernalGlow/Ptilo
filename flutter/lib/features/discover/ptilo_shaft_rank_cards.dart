import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/core/ptilo_workspace_models.dart';
import 'package:ptilo_flutter/features/discover/ptilo_shaft_rank_models.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// Discover Bento widget card surfacing Shaft Rankings (画师总榜, 画师均赞榜,
/// 人气画师, 全站收藏榜, 系列榜, 年代榜, 标签榜, 壁纸榜, AI 榜, 动图榜等).
class PtiloDiscoverShaftRanksBento extends StatelessWidget {
  const PtiloDiscoverShaftRanksBento({
    super.key,
    required this.badgeShape,
    required this.onOpenChannel,
  });

  final M3EShapeKind badgeShape;
  final ValueChanged<PtiloShaftRankChannel> onOpenChannel;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Row(
          children: [
            M3EShapeContainer(
              kind: badgeShape,
              width: 28,
              height: 28,
              color: scheme.primary,
              child: Center(
                child: Icon(
                  Icons.emoji_events_rounded,
                  size: 15,
                  color: scheme.onPrimary,
                ),
              ),
            ),
            const SizedBox(width: 8),
            Expanded(
              child: Text(
                'Shaft 精选榜单 · 画师 / 系列 / 专题',
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: textTheme.labelLarge?.copyWith(
                  fontWeight: FontWeight.w900,
                  color: scheme.onSecondaryContainer,
                ),
              ),
            ),
            InkWell(
              key: const ValueKey('discover_shaft_ranks_open_all'),
              borderRadius: BorderRadius.circular(999),
              onTap: () => onOpenChannel(PtiloShaftRankChannel.artistTotal),
              child: Container(
                padding: const EdgeInsets.symmetric(horizontal: 9, vertical: 4),
                decoration: ShapeDecoration(
                  color: scheme.surface.withValues(alpha: 0.78),
                  shape: VenireShapes.pillShape,
                ),
                child: Text(
                  '全部 ${PtiloShaftRankChannel.values.length} 榜 →',
                  style: textTheme.labelSmall?.copyWith(
                    fontWeight: FontWeight.w800,
                    color: scheme.primary,
                  ),
                ),
              ),
            ),
          ],
        ),
        const SizedBox(height: 10),
        Expanded(
          child: ListView.separated(
            scrollDirection: Axis.horizontal,
            itemCount: kFeaturedShaftRankChannels.length,
            separatorBuilder: (_, _) => const SizedBox(width: 8),
            itemBuilder: (context, index) {
              final ch = kFeaturedShaftRankChannels[index];
              final isArtistHighlight = ch.isArtistRank || ch.isTrendingArtist;
              final bg = isArtistHighlight
                  ? scheme.primaryContainer
                  : scheme.surfaceContainerHigh;
              final fg = isArtistHighlight
                  ? scheme.onPrimaryContainer
                  : scheme.onSurface;
              return Material(
                color: bg,
                borderRadius: BorderRadius.circular(18),
                clipBehavior: Clip.antiAlias,
                child: InkWell(
                  key: ValueKey('discover_shaft_chip_${ch.id}'),
                  onTap: () => onOpenChannel(ch),
                  child: Container(
                    width: 126,
                    padding: const EdgeInsets.symmetric(
                      horizontal: 12,
                      vertical: 10,
                    ),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      mainAxisAlignment: MainAxisAlignment.spaceBetween,
                      children: [
                        Row(
                          children: [
                            Icon(ch.icon, size: 18, color: fg),
                            const Spacer(),
                            if (isArtistHighlight)
                              Container(
                                padding: const EdgeInsets.symmetric(
                                  horizontal: 6,
                                  vertical: 2,
                                ),
                                decoration: ShapeDecoration(
                                  color: scheme.primary.withValues(alpha: 0.16),
                                  shape: VenireShapes.pillShape,
                                ),
                                child: Text(
                                  '画师',
                                  style: textTheme.labelSmall?.copyWith(
                                    fontSize: 10,
                                    fontWeight: FontWeight.w800,
                                    color: scheme.primary,
                                  ),
                                ),
                              ),
                          ],
                        ),
                        Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              ch.shortLabel,
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style: textTheme.titleSmall?.copyWith(
                                fontWeight: FontWeight.w800,
                                color: fg,
                              ),
                            ),
                            const SizedBox(height: 2),
                            Text(
                              ch.subtitle,
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style: textTheme.labelSmall?.copyWith(
                                color: fg.withValues(alpha: 0.72),
                              ),
                            ),
                          ],
                        ),
                      ],
                    ),
                  ),
                ),
              );
            },
          ),
        ),
      ],
    );
  }
}

/// Rank badge (#1 gold, #2 silver, #3 bronze, others tonal).
class PtiloShaftRankBadge extends StatelessWidget {
  const PtiloShaftRankBadge({super.key, required this.rank});

  final int rank;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final (Color bg, Color fg) = switch (rank) {
      1 => (const Color(0xFFFFD54F), const Color(0xFF4A3200)),
      2 => (const Color(0xFFE0E4EC), const Color(0xFF28303D)),
      3 => (const Color(0xFFE7A977), const Color(0xFF472509)),
      _ => (scheme.secondaryContainer, scheme.onSecondaryContainer),
    };
    return Container(
      constraints: const BoxConstraints(minWidth: 32, minHeight: 28),
      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
      decoration: ShapeDecoration(color: bg, shape: VenireShapes.pillShape),
      alignment: Alignment.center,
      child: Text(
        '#$rank',
        style: Theme.of(context).textTheme.labelMedium?.copyWith(
          fontWeight: FontWeight.w900,
          color: fg,
        ),
      ),
    );
  }
}

/// Artist ranking card with rank badge, avatar, metrics, and preview artworks
/// (1:1 parity with CMP `DiscoverArtistRankList`).
class PtiloShaftArtistRankCard extends StatelessWidget {
  const PtiloShaftArtistRankCard({
    super.key,
    required this.rank,
    required this.item,
    required this.sortMode,
    required this.client,
    required this.onOpenArtist,
    required this.onOpenDetail,
  });

  final int rank;
  final PtiloShaftArtistRankItem item;
  final String sortMode;
  final PtiloCoreClient client;
  final void Function(String artistId, String artistName) onOpenArtist;
  final void Function(PtiloArtworkItem art) onOpenDetail;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;

    return Card(
      key: ValueKey('shaft_artist_rank_card_${item.userId}'),
      elevation: 0,
      color: scheme.surfaceContainerLow,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(22),
        side: BorderSide(color: scheme.outlineVariant.withValues(alpha: 0.45)),
      ),
      clipBehavior: Clip.antiAlias,
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            InkWell(
              borderRadius: BorderRadius.circular(14),
              onTap: () => onOpenArtist(item.artistKey, item.name),
              child: Row(
                children: [
                  PtiloShaftRankBadge(rank: rank),
                  const SizedBox(width: 10),
                  ClipOval(
                    child: SizedBox(
                      width: 44,
                      height: 44,
                      child: item.avatarUrl.isNotEmpty
                          ? PtiloAsyncImage(
                              url: item.avatarUrl,
                              client: client,
                              fit: BoxFit.cover,
                            )
                          : ColoredBox(
                              color: scheme.primaryContainer,
                              child: Icon(
                                Icons.person_rounded,
                                color: scheme.onPrimaryContainer,
                              ),
                            ),
                    ),
                  ),
                  const SizedBox(width: 12),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          item.name.isNotEmpty ? item.name : 'ID ${item.userId}',
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: textTheme.titleMedium?.copyWith(
                            fontWeight: FontWeight.w800,
                          ),
                        ),
                        if (item.account.isNotEmpty)
                          Text(
                            '@${item.account}',
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: textTheme.bodySmall?.copyWith(
                              color: scheme.onSurfaceVariant,
                            ),
                          ),
                      ],
                    ),
                  ),
                  const SizedBox(width: 8),
                  Wrap(
                    spacing: 6,
                    runSpacing: 4,
                    alignment: WrapAlignment.end,
                    children: [
                      _MetricPill(
                        icon: Icons.favorite_rounded,
                        label: sortMode == 'avg'
                            ? '均赞 ${formatShaftCompactCount(item.averageBookmarks.round())}'
                            : '总收藏 ${formatShaftCompactCount(item.totalBookmarks)}',
                        highlighted: true,
                      ),
                      if (item.workCount > 0)
                        _MetricPill(
                          icon: Icons.photo_library_outlined,
                          label: '${item.workCount} 作',
                        ),
                    ],
                  ),
                ],
              ),
            ),
            if (item.previewWorks.isNotEmpty) ...[
              const SizedBox(height: 12),
              SizedBox(
                height: 128,
                child: ListView.separated(
                  scrollDirection: Axis.horizontal,
                  itemCount: item.previewWorks.length.clamp(0, 6),
                  separatorBuilder: (_, _) => const SizedBox(width: 8),
                  itemBuilder: (context, idx) {
                    final art = item.previewWorks[idx];
                    final thumb = art.cardThumbnailUrl;
                    return InkWell(
                      key: ValueKey('shaft_artist_preview_${art.id}'),
                      borderRadius: BorderRadius.circular(14),
                      onTap: () => onOpenDetail(art),
                      child: ClipRRect(
                        borderRadius: BorderRadius.circular(14),
                        child: AspectRatio(
                          aspectRatio: 0.85,
                          child: Stack(
                            fit: StackFit.expand,
                            children: [
                              if (thumb.isNotEmpty)
                                PtiloAsyncImage(
                                  url: thumb,
                                  client: client,
                                  fit: BoxFit.cover,
                                )
                              else
                                ColoredBox(color: art.topColor),
                              if (art.bookmarkCount > 0)
                                Positioned(
                                  right: 6,
                                  bottom: 6,
                                  child: Container(
                                    padding: const EdgeInsets.symmetric(
                                      horizontal: 6,
                                      vertical: 2,
                                    ),
                                    decoration: ShapeDecoration(
                                      color: Colors.black.withValues(alpha: 0.62),
                                      shape: VenireShapes.pillShape,
                                    ),
                                    child: Text(
                                      '♥ ${formatShaftCompactCount(art.bookmarkCount)}',
                                      style: textTheme.labelSmall?.copyWith(
                                        color: Colors.white,
                                        fontWeight: FontWeight.w700,
                                        fontSize: 10,
                                      ),
                                    ),
                                  ),
                                ),
                            ],
                          ),
                        ),
                      ),
                    );
                  },
                ),
              ),
            ],
          ],
        ),
      ),
    );
  }
}

/// Trending artist ranking card (`api/v1/trending/users`).
class PtiloShaftTrendingArtistCard extends StatelessWidget {
  const PtiloShaftTrendingArtistCard({
    super.key,
    required this.rank,
    required this.item,
    required this.client,
    required this.onOpenArtist,
  });

  final int rank;
  final PtiloShaftTrendingArtistItem item;
  final PtiloCoreClient client;
  final void Function(String artistId, String artistName) onOpenArtist;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;

    return Card(
      key: ValueKey('shaft_trending_artist_card_${item.userId}'),
      elevation: 0,
      color: scheme.surfaceContainerLow,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(20),
        side: BorderSide(color: scheme.outlineVariant.withValues(alpha: 0.45)),
      ),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: () => onOpenArtist(item.artistKey, item.name),
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
          child: Row(
            children: [
              PtiloShaftRankBadge(rank: rank),
              const SizedBox(width: 12),
              ClipOval(
                child: SizedBox(
                  width: 44,
                  height: 44,
                  child: item.avatarUrl.isNotEmpty
                      ? PtiloAsyncImage(
                          url: item.avatarUrl,
                          client: client,
                          fit: BoxFit.cover,
                        )
                      : ColoredBox(
                          color: scheme.tertiaryContainer,
                          child: Icon(
                            Icons.person_rounded,
                            color: scheme.onTertiaryContainer,
                          ),
                        ),
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      item.name.isNotEmpty ? item.name : 'ID ${item.userId}',
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: textTheme.titleMedium?.copyWith(
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                    if (item.account.isNotEmpty)
                      Text(
                        '@${item.account}',
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: textTheme.bodySmall?.copyWith(
                          color: scheme.onSurfaceVariant,
                        ),
                      ),
                  ],
                ),
              ),
              _MetricPill(
                icon: Icons.trending_up_rounded,
                label: '+${formatShaftCompactCount(item.followCount)} 关注',
                highlighted: true,
              ),
            ],
          ),
        ),
      ),
    );
  }
}

/// Series ranking card (`api/v1/discover/series`).
class PtiloShaftSeriesRankCard extends StatelessWidget {
  const PtiloShaftSeriesRankCard({
    super.key,
    required this.rank,
    required this.item,
    required this.client,
    required this.onOpenArtist,
    required this.onOpenDetail,
  });

  final int rank;
  final PtiloShaftSeriesRankItem item;
  final PtiloCoreClient client;
  final void Function(String artistId, String artistName) onOpenArtist;
  final void Function(PtiloArtworkItem art) onOpenDetail;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;

    return Card(
      key: ValueKey('shaft_series_rank_card_${item.seriesId}'),
      elevation: 0,
      color: scheme.surfaceContainerLow,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(20),
        side: BorderSide(color: scheme.outlineVariant.withValues(alpha: 0.45)),
      ),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: () {
          if (item.coverWork != null) {
            onOpenDetail(item.coverWork!);
          } else if (item.userId > 0) {
            onOpenArtist(item.artistKey, item.userName);
          }
        },
        child: Padding(
          padding: const EdgeInsets.all(12),
          child: Row(
            children: [
              PtiloShaftRankBadge(rank: rank),
              const SizedBox(width: 10),
              ClipRRect(
                borderRadius: BorderRadius.circular(14),
                child: SizedBox(
                  width: 72,
                  height: 92,
                  child: item.coverUrl.isNotEmpty
                      ? PtiloAsyncImage(
                          url: item.coverUrl,
                          client: client,
                          fit: BoxFit.cover,
                        )
                      : ColoredBox(
                          color: scheme.secondaryContainer,
                          child: Icon(
                            item.type == 'novel'
                                ? Icons.menu_book_rounded
                                : Icons.collections_bookmark_rounded,
                            color: scheme.onSecondaryContainer,
                          ),
                        ),
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      item.title.isNotEmpty
                          ? item.title
                          : '系列 #${item.seriesId}',
                      maxLines: 2,
                      overflow: TextOverflow.ellipsis,
                      style: textTheme.titleMedium?.copyWith(
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                    const SizedBox(height: 6),
                    if (item.userName.isNotEmpty)
                      InkWell(
                        borderRadius: BorderRadius.circular(8),
                        onTap: item.userId > 0
                            ? () => onOpenArtist(item.artistKey, item.userName)
                            : null,
                        child: Text(
                          item.userName,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: textTheme.bodySmall?.copyWith(
                            color: scheme.primary,
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                      ),
                    const SizedBox(height: 8),
                    Wrap(
                      spacing: 6,
                      runSpacing: 4,
                      children: [
                        _MetricPill(
                          icon: Icons.favorite_rounded,
                          label: formatShaftCompactCount(item.totalBookmarks),
                          highlighted: true,
                        ),
                        _MetricPill(
                          icon: Icons.layers_outlined,
                          label: '${item.workCount} 话',
                        ),
                        _MetricPill(
                          icon: item.type == 'novel'
                              ? Icons.menu_book_outlined
                              : Icons.auto_stories_outlined,
                          label: item.type == 'novel' ? '小说系列' : '漫画系列',
                        ),
                      ],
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

class _MetricPill extends StatelessWidget {
  const _MetricPill({
    required this.icon,
    required this.label,
    this.highlighted = false,
  });

  final IconData icon;
  final String label;
  final bool highlighted;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final bg = highlighted
        ? scheme.primaryContainer
        : scheme.surfaceContainerHighest;
    final fg = highlighted
        ? scheme.onPrimaryContainer
        : scheme.onSurfaceVariant;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
      decoration: ShapeDecoration(color: bg, shape: VenireShapes.pillShape),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Icon(icon, size: 13, color: fg),
          const SizedBox(width: 4),
          Text(
            label,
            style: Theme.of(context).textTheme.labelSmall?.copyWith(
              fontWeight: FontWeight.w800,
              color: fg,
            ),
          ),
        ],
      ),
    );
  }
}
