part of 'ptilo_discover_view.dart';

/// 发现页横向作品货架：固定高度下的自适应卡片宽度 + Expressive 轮播。
///
/// 从 `ptilo_discover_view.dart` 拆出以守住单文件 1000 行上限。
class _DiscoverHorizontalShelfList extends StatelessWidget {
  const _DiscoverHorizontalShelfList({
    required this.items,
    required this.sourcePrefix,
    required this.controller,
    required this.onOpenDetail,
    required this.onOpenArtist,
  });

  final List<PtiloArtworkItem> items;
  final String sourcePrefix;
  final PtiloWorkspaceController controller;
  final ValueChanged<PtiloArtworkItem> onOpenDetail;
  final void Function(String artistId, String artistName) onOpenArtist;

  @override
  Widget build(BuildContext context) {
    Widget buildCard(PtiloArtworkItem art) => PtiloOverlayArtworkCard(
      artwork: art,
      onOpenInBubble: () => controller.pinArtworkToBubble(art),
      client: controller.client,
      sourcePrefix: sourcePrefix,
      bookmarkCue: controller.bookmarkCue,
      bookmarked: controller.bookmarkedIds.contains(art.id),
      isKept: controller.keptIds.contains(art.numericId),
      enableDragFollow: controller.cardDragFollow,
      favoriteTags: controller.favoriteTags,
      blockedTags: controller.mutedTags.toSet(),
      onOpenDetail: () => onOpenDetail(art),
      onToggleBookmark: () => controller.toggleBookmark(art),
      onToggleKeep: () => controller.toggleKeep(art),
      onQuickDownload: () => controller.enqueueDownload(art),
      onToggleFavoriteTag: controller.toggleFavoriteTag,
      onToggleMuteTag: (tag) => controller.mutedTags.contains(tag)
          ? controller.removeMuteTag(tag)
          : controller.addMuteTag(tag),
      onOpenArtist: () => onOpenArtist(art.artistId, art.artistName),
    );

    return LayoutBuilder(
      builder: (context, constraints) {
        final boundedH = constraints.hasBoundedHeight
            ? constraints.maxHeight
            : 230.0;
        final cardWidth = (boundedH * 0.78).clamp(116.0, 192.0);
        return VenireExpressiveCarousel.uncontained(
          itemExtent: cardWidth + 8,
          shrinkExtent: 64,
          borderRadius: context.venireTokens.cardRadius,
          children: [for (final art in items) buildCard(art)],
        );
      },
    );
  }
}
