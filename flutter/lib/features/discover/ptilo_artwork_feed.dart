import 'package:flutter/widgets.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_card_adapter.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/discover/ptilo_social_feed_layout.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 留存和下载直接共用作品瀑布流及标准信息流。页面只提供数据与操作。
Widget buildPtiloArtworkFeedSliver({
  required PtiloWorkspaceController controller,
  required String destination,
  required String sourcePrefix,
  required List<PtiloArtworkItem> items,
  required ValueChanged<PtiloArtworkItem> onOpenDetail,
  required void Function(String artistId, String artistName) onOpenArtist,
  ValueChanged<PtiloArtworkItem>? onQuickDownload,
  ValueKey<String> Function(PtiloArtworkItem)? keyOf,
  PtiloFeedCardAdapter Function(PtiloArtworkItem)? adapterOf,
  Widget Function(PtiloArtworkItem)? headerWidgetOf,
  Widget Function(PtiloArtworkItem)? rankActionOf,
  Widget Function(PtiloArtworkItem, Widget)? wrapMasonryCard,
}) {
  final c = controller;
  final mode = c.layoutModeFor(destination);
  final blockedTags = c.mutedTags.toSet();
  void openAuthor(PtiloArtworkItem art) {
    if (art.artistId.isEmpty || art.artistId == 'artist:0') {
      onOpenDetail(art);
      return;
    }
    onOpenArtist(art.artistId, art.artistName);
  }

  return SliverLayoutBuilder(
    builder: (context, constraints) {
      final spacing = resolvePtiloGridSpacing(context);
      final width = constraints.crossAxisExtent;
      if (mode == PtiloFeedLayoutMode.stream) {
        return buildPtiloStandardSocialFeedSliver(
          context,
          items: items,
          width: width,
          spacing: spacing,
          client: c.client,
          sourcePrefix: sourcePrefix,
          bookmarkCue: c.bookmarkCue,
          isBookmarked: (art) => c.bookmarkedIds.contains(art.id),
          isKept: (art) => c.isArtworkKept(art),
          favoriteTags: c.favoriteTags,
          blockedTags: blockedTags,
          postKeyOf: keyOf,
          adapterOf: adapterOf,
          headerWidgetOf: headerWidgetOf,
          onOpenDetail: onOpenDetail,
          onToggleBookmark: c.toggleBookmark,
          onToggleKeep: c.toggleKeep,
          onOpenArtist: onOpenArtist,
          onOpenArtistFor: openAuthor,
          onQuickDownload: onQuickDownload,
          onToggleFavoriteTag: c.toggleFavoriteTag,
          onToggleMuteTag: (tag) => c.mutedTags.contains(tag)
              ? c.removeMuteTag(tag)
              : c.addMuteTag(tag),
          onOpenInBubble: c.pinArtworkToBubble,
        );
      }
      return PtiloSliverMasonryGrid<PtiloArtworkItem>(
        items: items,
        columnCount: resolvePtiloWaterfallColumns(
          context,
          width: width,
          layoutMode: mode,
          densityOffset: c.densityOffset,
        ),
        mainAxisSpacing: spacing,
        crossAxisSpacing: spacing,
        allowHorizontalMode: true,
        itemBuilder: (context, art, _) {
          final card = PtiloOverlayArtworkCard(
            key: keyOf?.call(art),
            artwork: art,
            adapter: adapterOf?.call(art),
            rankAction: rankActionOf?.call(art),
            onOpenInBubble: () => c.pinArtworkToBubble(art),
            client: c.client,
            sourcePrefix: sourcePrefix,
            bookmarkCue: c.bookmarkCue,
            bookmarked: c.bookmarkedIds.contains(art.id),
            isKept: c.isArtworkKept(art),
            infoStyle: c.cardInfoStyle,
            enableMultiCarousel: c.masonryMultiImageCarousel,
            enableDragFollow: c.cardDragFollow,
            aspectRatio: computePtiloAspectRatioOrNull(
              width: art.width,
              height: art.height,
              mode: mode == PtiloFeedLayoutMode.grid
                  ? PtiloCardAspectMode.square
                  : c.cardAspectMode,
            ),
            favoriteTags: c.favoriteTags,
            blockedTags: blockedTags,
            onOpenDetail: () => onOpenDetail(art),
            onToggleBookmark: () => c.toggleBookmark(art),
            onToggleKeep: () => c.toggleKeep(art),
            onOpenArtist: () => openAuthor(art),
            onQuickDownload: onQuickDownload == null
                ? null
                : () => onQuickDownload(art),
          );
          return wrapMasonryCard?.call(art, card) ?? card;
        },
      );
    },
  );
}
