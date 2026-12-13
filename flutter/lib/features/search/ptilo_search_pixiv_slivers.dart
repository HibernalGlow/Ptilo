part of 'ptilo_search_view.dart';

List<Widget> _pixivResultSlivers({
  required BuildContext context,
  required PtiloSearchView view,
  required double horizontalPad,
  required int searchMode,
  required bool isCompact,
  required int activeResultCount,
  required String? activeNextCursor,
  required List<PtiloArtworkItem> results,
  required ValueChanged<int> selectSearchMode,
  required ValueChanged<String> searchWithTerm,
  required VoidCallback backToBoard,
  required void Function(String, String) handleOpenArtist,
}) {
  final c = view.controller;
  return [
    SliverPadding(
      padding: EdgeInsets.fromLTRB(horizontalPad, 0, horizontalPad, 10),
      sliver: SliverToBoxAdapter(
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            if (c.lastSearchError != null) ...[
              VenireStatusBanner(
                key: const ValueKey('ptilo_pixiv_search_error_card'),
                tone: VenireTone.error,
                icon: Icons.error_outline_rounded,
                title: c.lastSearchError!,
                action: FilledButton.tonal(
                  key: const ValueKey('ptilo_pixiv_search_retry_btn'),
                  onPressed: c.loadingSearch
                      ? null
                      : () => c.executeRemoteSearch(
                          refresh: true,
                          mode: searchMode,
                        ),
                  child: Text(t.ptilo.retry),
                ),
              ),
              const SizedBox(height: 8),
            ],
            if (isCompact)
              PtiloSearchResultsTitleRow(
                title: t.ptilo.search_results_results_length(
                  ph1: activeResultCount,
                ),
                quickReviewLabel: t.ptilo.quick_review,
                onQuickReview:
                    searchMode == 0 && results.isNotEmpty && !c.loadingSearch
                    ? () => openPtiloScopedQuickReview(
                        context,
                        controller: c,
                        works: results,
                        title: c.searchQuery.isEmpty
                            ? t.ptilo.quick_review
                            : c.searchQuery,
                        onOpenDetail: view.onOpenDetail,
                      )
                    : null,
                handoffLabel: t.ptilo.reader_handoff_search,
                onHandoff:
                    searchMode == 0 &&
                        results.isNotEmpty &&
                        !c.loadingSearch &&
                        view.onHandoffWorks != null
                    ? () => view.onHandoffWorks!(
                        PtiloReaderWorks(
                          title: c.searchQuery,
                          items: results,
                          cursor: c.searchNextCursor,
                          loadPage: c.captureReaderSearchPages(),
                        ),
                      )
                    : null,
              ),
          ],
        ),
      ),
    ),
    if (searchMode == 1)
      SliverPadding(
        padding: EdgeInsets.fromLTRB(
          horizontalPad,
          0,
          horizontalPad,
          activeNextCursor != null ? 10 : 96,
        ),
        sliver: c.loadingSearch && c.remoteSearchUsers.isEmpty
            ? const SliverToBoxAdapter(
                child: Padding(
                  padding: EdgeInsets.all(36),
                  child: Center(child: M3EProgressIndicator.circular()),
                ),
              )
            : PtiloSearchUserResultsSliver(
                users: c.remoteSearchUsers,
                fallbackArtworks: results,
                controller: c,
                onOpenArtist: handleOpenArtist,
                onFilterByArtist: (artistId, artistName) {
                  c.addSearchArtistFilter(artistId, artistName);
                  selectSearchMode(0);
                },
              ),
      )
    else if (searchMode == 2)
      SliverPadding(
        padding: EdgeInsets.fromLTRB(
          horizontalPad,
          0,
          horizontalPad,
          activeNextCursor != null ? 10 : 96,
        ),
        sliver: c.loadingSearch && c.searchResultNovels.isEmpty
            ? const SliverToBoxAdapter(
                child: Padding(
                  padding: EdgeInsets.all(36),
                  child: Center(child: M3EProgressIndicator.circular()),
                ),
              )
            : PtiloSearchNovelResultsSliver(
                novels: c.searchResultNovels,
                controller: c,
                onOpenNovel: (novel) {
                  c.loadNovelContent(novel.id);
                  view.onOpenDetail(novel);
                },
                onSearchTag: searchWithTerm,
              ),
      )
    else if (c.loadingSearch && results.isEmpty)
      const SliverToBoxAdapter(
        child: Padding(
          padding: EdgeInsets.all(40),
          child: Center(child: M3EProgressIndicator.circular()),
        ),
      )
    else if (results.isEmpty && c.lastSearchError == null)
      SliverPadding(
        padding: EdgeInsets.fromLTRB(horizontalPad, 8, horizontalPad, 96),
        sliver: SliverToBoxAdapter(
          child: PtiloSearchEmptyStateCard(onBackToBoard: backToBoard),
        ),
      )
    else ...[
      SliverPadding(
        padding: EdgeInsets.fromLTRB(
          horizontalPad,
          0,
          horizontalPad,
          results.isEmpty && activeNextCursor == null ? 96 : 12,
        ),
        sliver: SliverLayoutBuilder(
          builder: (context, constraints) {
            final layout = c.layoutModeFor('search');
            final spacing = resolvePtiloGridSpacing(context);
            Widget buildCard(PtiloArtworkItem art) => PtiloOverlayArtworkCard(
              artwork: art,
              onOpenInBubble: () => c.pinArtworkToBubble(art),
              client: c.client,
              sourcePrefix: 'search',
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
              onOpenDetail: () => view.onOpenDetail(art),
              onToggleBookmark: () => c.toggleBookmark(art),
              onOpenArtist: () =>
                  handleOpenArtist(art.artistId, art.artistName),
              onQuickDownload: () => c.enqueueDownload(art),
            );
            if (layout == PtiloFeedLayoutMode.stream) {
              return buildPtiloStandardSocialFeedSliver(
                context,
                items: results,
                width: constraints.crossAxisExtent,
                spacing: spacing,
                client: c.client,
                sourcePrefix: 'search',
                bookmarkCue: c.bookmarkCue,
                isBookmarked: (art) => c.bookmarkedIds.contains(art.id),
                isKept: (art) => c.keptIds.contains(art.numericId),
                favoriteTags: c.favoriteTags,
                blockedTags: c.mutedTags.toSet(),
                onOpenDetail: view.onOpenDetail,
                onToggleBookmark: c.toggleBookmark,
                onOpenArtist: handleOpenArtist,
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
            return PtiloSliverMasonryGrid<PtiloArtworkItem>(
              items: results,
              columnCount: cols,
              mainAxisSpacing: spacing,
              crossAxisSpacing: spacing,
              itemBuilder: (context, art, _) => buildCard(art),
            );
          },
        ),
      ),
      if (results.isNotEmpty)
        SliverPadding(
          padding: EdgeInsets.fromLTRB(
            horizontalPad,
            4,
            horizontalPad,
            activeNextCursor != null ? 10 : 96,
          ),
          sliver: SliverToBoxAdapter(
            child: PtiloSearchMatchedArtistsStrip(
              artworks: results,
              onOpenArtist: handleOpenArtist,
            ),
          ),
        ),
    ],
  ];
}
