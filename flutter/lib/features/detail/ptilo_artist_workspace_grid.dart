part of 'ptilo_detail_and_workspace_views.dart';

extension _PtiloArtistWorkspaceGridExt on _PtiloArtistWorkspaceState {
  Widget _workGrid(List<PtiloArtworkItem> works) {
    final c = _controller;
    final layout = c.layoutModeFor(_PtiloArtistWorkspaceState._destination);
    final blockedTags = c.mutedTags.toSet();

    Widget buildCard(BuildContext context, PtiloArtworkItem art) {
      final card = PtiloOverlayArtworkCard(
        key: ValueKey('ptilo_artist_work_${art.id}'),
        artwork: art,
        onOpenInBubble: () => c.pinArtworkToBubble(art),
        client: c.client,
        sourcePrefix: 'artist_ws',
        bookmarkCue: c.bookmarkCue,
        bookmarked: c.bookmarkedIds.contains(art.id),
        isKept: c.isArtworkKept(art),
        infoStyle: layout == PtiloFeedLayoutMode.grid
            ? PtiloCardInfoStyle.overlay
            : c.cardInfoStyle,
        enableMultiCarousel: !_selecting && c.masonryMultiImageCarousel,
        enableDragFollow: c.cardDragFollow,
        aspectRatio: switch (layout) {
          PtiloFeedLayoutMode.masonry => computePtiloAspectRatio(
            width: art.width,
            height: art.height,
            mode: c.cardAspectMode,
          ),
          PtiloFeedLayoutMode.grid => 1,
          PtiloFeedLayoutMode.stream => 1.35,
        },
        metaBadge: ptiloArtistMixAlsoOnBadge(context, c, _artistId, art),
        favoriteTags: c.favoriteTags,
        blockedTags: blockedTags,
        onOpenDetail: () => c.openBubbleDetail(_id, art),
        onOpenPage: (page) => c.openBubbleDetail(_id, art, page: page),
        onToggleBookmark: () => c.toggleBookmark(art),
        onToggleKeep: () => c.toggleKeep(art),
        onQuickDownload: () => c.enqueueDownload(art),
        onToggleFavoriteTag: c.toggleFavoriteTag,
        onToggleMuteTag: (tag) => c.mutedTags.contains(tag)
            ? c.removeMuteTag(tag)
            : c.addMuteTag(tag),
        onSearchTagFromMenu: (tag) => _openSearch(tag: tag),
        onOpenArtist: () {
          if (art.artistId != _id) {
            c.openArtistBubble(art.artistId, art.artistName);
          }
        },
      );
      return _selectableTile(art, card);
    }

    return SliverLayoutBuilder(
      builder: (context, constraints) {
        final width = constraints.crossAxisExtent;
        final spacing = resolvePtiloGridSpacing(context);
        if (layout == PtiloFeedLayoutMode.stream && !_selecting) {
          return buildPtiloStandardSocialFeedSliver(
            context,
            items: works,
            width: width,
            spacing: spacing,
            client: c.client,
            sourcePrefix: 'artist_ws',
            bookmarkCue: c.bookmarkCue,
            isBookmarked: (art) => c.bookmarkedIds.contains(art.id),
            isKept: c.isArtworkKept,
            postKeyOf: (art) => ValueKey('ptilo_artist_work_${art.id}'),
            metaBadgeOf: (art) =>
                ptiloArtistMixAlsoOnBadge(context, c, _artistId, art),
            favoriteTags: c.favoriteTags,
            blockedTags: blockedTags,
            onOpenDetail: (art) => c.openBubbleDetail(_id, art),
            onOpenPage: (art, page) => c.openBubbleDetail(_id, art, page: page),
            onToggleBookmark: c.toggleBookmark,
            onToggleKeep: c.toggleKeep,
            onQuickDownload: c.enqueueDownload,
            onToggleFavoriteTag: c.toggleFavoriteTag,
            onToggleMuteTag: (tag) => c.mutedTags.contains(tag)
                ? c.removeMuteTag(tag)
                : c.addMuteTag(tag),
            onSearchTagFromMenu: (tag) => _openSearch(tag: tag),
            onOpenArtist: (artistId, artistName) {
              if (artistId != _id) c.openArtistBubble(artistId, artistName);
            },
            onOpenInBubble: c.pinArtworkToBubble,
          );
        }
        final cols = resolvePtiloWaterfallColumns(
          context,
          width: width,
          layoutMode: layout == PtiloFeedLayoutMode.stream
              ? PtiloFeedLayoutMode.masonry
              : layout,
          densityOffset: c.densityOffset,
        );
        if (layout == PtiloFeedLayoutMode.grid) {
          return SliverGrid.builder(
            gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
              crossAxisCount: cols,
              mainAxisSpacing: spacing,
              crossAxisSpacing: spacing,
              childAspectRatio: 1,
            ),
            itemCount: works.length,
            itemBuilder: (context, index) => buildCard(context, works[index]),
          );
        }
        return PtiloSliverMasonryGrid<PtiloArtworkItem>(
          items: works,
          columnCount: cols,
          mainAxisSpacing: spacing,
          crossAxisSpacing: spacing,
          itemBuilder: (context, artwork, _) => buildCard(context, artwork),
        );
      },
    );
  }

  /// Pawchive creator tag / link / announcement row (ADR-0026 M1).
  Widget _sectionTile(
    _ArtistWorkspaceTab tab,
    Map<String, Object?> item,
    int index,
  ) {
    String? pick(List<String> keys) {
      for (final k in keys) {
        final v = item[k];
        if (v != null && '$v'.trim().isNotEmpty) return '$v'.trim();
      }
      return null;
    }

    final title =
        pick(const ['name', 'tag', 'title', 'content', 'url']) ?? '#$index';
    final subtitle = switch (tab) {
      _ArtistWorkspaceTab.tags => pick(const ['post_count', 'count']),
      _ArtistWorkspaceTab.links => pick(const ['url', 'service']),
      _ => pick(const ['published', 'added', 'date']),
    };
    return VenireSurfaceCard(
      padding: EdgeInsets.zero,
      margin: EdgeInsets.zero,
      child: ListTile(
        key: ValueKey('ptilo_artist_${tab.name}_$index'),
        dense: true,
        title: Text(title, maxLines: 3, overflow: TextOverflow.ellipsis),
        subtitle: subtitle == null || subtitle == title
            ? null
            : Text(subtitle, maxLines: 1, overflow: TextOverflow.ellipsis),
        onTap: tab == _ArtistWorkspaceTab.tags
            ? () {
                _controller.setArtistTagFilter(_id, title);
                _selectTab(_ArtistWorkspaceTab.illustrations);
              }
            : null,
      ),
    );
  }

  Widget _selectableTile(PtiloArtworkItem art, Widget tile) {
    if (!_selecting) return tile;
    return BentoTileSurface(
      key: ValueKey('ptilo_artist_select_${art.id}'),
      selected: _selected.contains(art.id),
      semanticLabel: art.title,
      onTap: () => _toggleWorkSelection(art.id),
      child: ExcludeSemantics(
        child: ExcludeFocus(
          child: IgnorePointer(
            child: Padding(padding: const EdgeInsets.all(3), child: tile),
          ),
        ),
      ),
    );
  }

  Widget _novelTile(PtiloArtworkItem novel, List<PtiloArtworkItem> allNovels) =>
      _selectableTile(
        novel,
        PtiloArtistExpressiveNovelTile(
          controller: _controller,
          artistId: _artistId,
          authorName: _profile?.name.isNotEmpty == true
              ? _profile!.name
              : widget.workspace.displayTitle,
          novel: novel,
          allNovels: allNovels,
        ),
      );
}
