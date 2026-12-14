part of 'ptilo_library_and_following_views.dart';

extension _PtiloLibraryFilterAndGrid on _PtiloLibraryViewState {
  Widget _buildLibrarySelectToggleButton(
    BuildContext context, {
    required bool hasItems,
  }) {
    if (PtiloReactionScope.maybeOf(context) == null || !hasItems) {
      return const SizedBox.shrink();
    }
    final labels = context.t.ptilo;
    return FilterChip(
      key: const ValueKey('ptilo_library_select_mode_btn'),
      selected: _selecting,
      avatar: Icon(
        _selecting ? Icons.checklist_rtl_rounded : Icons.checklist_rounded,
        size: 16,
      ),
      label: Text(
        _selecting
            ? labels.artist_workspace_finish_selection
            : labels.artist_workspace_select,
      ),
      onSelected: (_) => _updateState(() {
        _selecting = !_selecting;
        _selectedIds.clear();
      }),
    );
  }

  Widget _buildLibrarySelectionBar(
    BuildContext context,
    List<PtiloArtworkItem> works,
  ) {
    return buildPtiloArtworkBatchSelectionBar(
      context,
      controller: widget.controller,
      works: works,
      selectedIds: _selectedIds,
      onSelectAll: () => _updateState(() {
        final allSelected = works.every((a) => _selectedIds.contains(a.id));
        _selectedIds.clear();
        if (!allSelected) {
          _selectedIds.addAll(works.map((a) => a.id));
        }
      }),
      onExitSelection: () => _updateState(() {
        _selecting = false;
        _selectedIds.clear();
      }),
    );
  }

  Future<void> _syncRustLibraryFilter(
    List<PtiloArtworkItem> sourceItems,
    String section,
    String sort,
  ) async {
    final c = widget.controller;
    final sig = Object.hash(
      section,
      sort,
      _searchQuery,
      _selectedTag,
      sourceItems.length,
      c.mutedTags.length,
    );
    if (sig == _lastFilterSig) return;
    _lastFilterSig = sig;
    try {
      final res = await c.client.filterLibraryItemsRust(
        section: section,
        query: _searchQuery,
        tag: _selectedTag,
        sort: sort,
        mutedTags: c.mutedTags,
        keptIds: c.keptIds.toList(growable: false),
        items: [
          for (final a in sourceItems)
            {
              'id': a.id,
              'numericId': a.numericId,
              'title': a.title,
              'authorId': a.artistId,
              'authorName': a.artistName,
              'workType': a.mediaType.apiValue,
              'tags': a.tags,
              'bookmarks': a.bookmarkCount,
              'isR18': a.isR18,
              'isAi': a.isAi,
              'isBookmarked': c.bookmarkedIds.contains(a.id),
            },
        ],
      );
      final ids = (res['matchedIds'] as List<Object?>? ?? const [])
          .whereType<String>()
          .toList(growable: false);
      final tags = (res['topTags'] as List<Object?>? ?? const [])
          .whereType<Map<String, Object?>>()
          .map((e) => e['tag'])
          .whereType<String>()
          .toList(growable: false);
      if (!mounted || sig != _lastFilterSig || _shelf != null) return;
      _updateState(() {
        _rustMatchedIds = ids;
        _rustTopTags = tags;
      });
    } catch (_) {
      // Loopback fallback handled synchronously in _applyFilterAndSort.
    }
  }

  List<PtiloArtworkItem> _applyFilterAndSort(
    List<PtiloArtworkItem> source,
    String sort, {
    required String scopeKey,
  }) {
    final byId = {for (final a in source) a.id: a};
    List<PtiloArtworkItem> list;
    if (_rustMatchedIds != null) {
      final out = <PtiloArtworkItem>[
        for (final id in _rustMatchedIds!)
          if (byId.containsKey(id)) byId[id]!,
      ];
      if (out.isNotEmpty || _searchQuery.isNotEmpty || _selectedTag != null) {
        list = out;
      } else {
        list = source;
      }
    } else {
      final q = _searchQuery.trim().toLowerCase();
      list = source.where((a) {
        if (_selectedTag != null &&
            !a.tags.any(
              (t) => t.toLowerCase() == _selectedTag!.toLowerCase(),
            )) {
          return false;
        }
        if (q.isEmpty) return true;
        return a.title.toLowerCase().contains(q) ||
            a.artistName.toLowerCase().contains(q) ||
            a.id.toLowerCase().contains(q) ||
            a.tags.any((t) => t.toLowerCase().contains(q));
      }).toList();
      if (sort == 'oldest') {
        list = list.reversed.toList();
      } else if (sort == 'bookmarks') {
        list.sort((a, b) => b.bookmarkCount.compareTo(a.bookmarkCount));
      } else if (sort == 'title') {
        list.sort((a, b) => a.title.compareTo(b.title));
      }
    }
    return widget.controller.filterCollectionWithUnified(
      scope: 'library',
      scopeKey: scopeKey,
      items: list,
    );
  }

  List<PtiloArtworkItem> _watchLaterAsArtworks(PtiloWorkspaceController c) {
    return [
      for (final item in c.watchLaterItems)
        c.knownArtworksPool.firstWhere(
          (a) =>
              a.numericId == item.workId &&
              c.sourceCapabilities.isPixivBacked(a.sourceId),
          orElse: () => PtiloArtworkItem(
            id: item.workId.toString(),
            title: item.title,
            translatedTitle: item.title,
            artistId: 'artist:${item.authorName}',
            artistName: item.authorName,
            translatedArtistName: item.authorName,
            width: 0,
            height: 0,
            pageCount: 1,
            bookmarkCount: 0,
            tags: const [],
            topColor: const Color(0xFFB4E3EA),
            bottomColor: const Color(0xFF6DA6B0),
            artistStatus: const ArtistStatusSnapshot(
              state: ArtistRelationshipState.neutral,
            ),
            previewUrl: item.coverUrl,
          ),
        ),
    ];
  }

  Widget _buildMasonrySliverSection(
    BuildContext context,
    List<PtiloArtworkItem> items,
    String prefix,
    String emptyTitle,
    String emptySubtitle, {
    String destination = 'library',
    void Function(PtiloArtworkItem art)? onRemoveBadgeTap,
    String? removeTooltip,
    IconData emptyIcon = Icons.refresh_rounded,
    Color? emptyIconBg,
    Color? emptyIconFg,
    bool centerEmpty = false,
  }) {
    final c = widget.controller;
    if (items.isEmpty) {
      final card = PtiloExpressiveEmptyCard(
        title: emptyTitle,
        subtitle: emptySubtitle,
        icon: emptyIcon,
        iconBackgroundColor: emptyIconBg,
        iconForegroundColor: emptyIconFg,
        actionLabel: _searchQuery.isNotEmpty || _selectedTag != null
            ? t.ptilo.reset
            : null,
        onAction: () {
          _updateState(() {
            _searchQuery = '';
            _searchController.clear();
            _selectedTag = null;
            _rustMatchedIds = null;
          });
        },
      );
      if (centerEmpty) {
        return SliverFillRemaining(hasScrollBody: false, child: card);
      }
      return SliverToBoxAdapter(child: card);
    }
    return SliverLayoutBuilder(
      builder: (context, constraints) {
        final layout = c.layoutModeFor(destination);
        final timelineConfig = c.timelineConfigFor(destination);
        final spacing = resolvePtiloGridSpacing(context);
        final width = constraints.crossAxisExtent;

        void handleOpenArtist(String artistId, String artistName) {
          if (widget.onOpenArtist != null) {
            widget.onOpenArtist!(artistId, artistName);
          } else {
            c.openArtistBubble(artistId, artistName);
          }
        }

        Widget buildCard(BuildContext context, PtiloArtworkItem art) {
          final card = PtiloOverlayArtworkCard(
            artwork: art,
            onOpenInBubble: () => c.pinArtworkToBubble(art),
            client: c.client,
            sourcePrefix: prefix,
            bookmarkCue: c.bookmarkCue,
            bookmarked: c.bookmarkedIds.contains(art.id),
            isKept: c.isArtworkKept(art),
            infoStyle: c.cardInfoStyle,
            enableMultiCarousel: c.masonryMultiImageCarousel,
            enableDragFollow: c.cardDragFollow,
            aspectRatio: computePtiloAspectRatioOrNull(
              width: art.width,
              height: art.height,
              mode: layout == PtiloFeedLayoutMode.grid
                  ? PtiloCardAspectMode.square
                  : c.cardAspectMode,
            ),
            favoriteTags: c.favoriteTags,
            blockedTags: c.mutedTags.toSet(),
            onOpenDetail: () => widget.onOpenDetail(art),
            onToggleBookmark: () => c.toggleBookmark(art),
            onOpenArtist: () => handleOpenArtist(art.artistId, art.artistName),
            onQuickDownload: () => c.enqueueDownload(art),
          );
          final Widget tile = onRemoveBadgeTap == null
              ? card
              : Stack(
                  children: [
                    card,
                    Positioned(
                      top: 8,
                      right: 8,
                      child: Material(
                        color: Colors.black.withValues(alpha: 0.56),
                        shape: const CircleBorder(),
                        child: InkWell(
                          customBorder: const CircleBorder(),
                          onTap: () => onRemoveBadgeTap(art),
                          child: Tooltip(
                            message: removeTooltip ?? t.ptilo.cancel,
                            child: const SizedBox(
                              width: 28,
                              height: 28,
                              child: GlyphIcon(
                                AppGlyphs.close,
                                size: 16,
                                color: Colors.white,
                              ),
                            ),
                          ),
                        ),
                      ),
                    ),
                  ],
                );
          if (!_selecting) return tile;
          return PtiloSelectableArtworkTile(
            artwork: art,
            selected: _selectedIds.contains(art.id),
            onToggle: () => _updateState(() {
              if (!_selectedIds.remove(art.id)) {
                _selectedIds.add(art.id);
              }
            }),
            child: tile,
          );
        }

        Widget buildFlatSliver(
          BuildContext context,
          List<PtiloArtworkItem> slice, {
          required bool allowHorizontalMode,
        }) {
          if (layout == PtiloFeedLayoutMode.stream) {
            return buildPtiloStandardSocialFeedSliver(
              context,
              items: slice,
              width: width,
              spacing: spacing,
              client: c.client,
              sourcePrefix: prefix,
              bookmarkCue: c.bookmarkCue,
              isBookmarked: (art) => c.bookmarkedIds.contains(art.id),
              isKept: (art) => c.isArtworkKept(art),
              favoriteTags: c.favoriteTags,
              blockedTags: c.mutedTags.toSet(),
              headerWidgetOf: onRemoveBadgeTap == null
                  ? null
                  : (art) => Align(
                      alignment: Alignment.centerRight,
                      child: TextButton.icon(
                        onPressed: () => onRemoveBadgeTap(art),
                        icon: const GlyphIcon(AppGlyphs.close, size: 16),
                        label: Text(removeTooltip ?? t.ptilo.cancel),
                      ),
                    ),
              onOpenDetail: widget.onOpenDetail,
              onToggleBookmark: c.toggleBookmark,
              onToggleKeep: c.toggleKeep,
              onOpenArtist: handleOpenArtist,
              onQuickDownload: c.enqueueDownload,
              onToggleFavoriteTag: c.toggleFavoriteTag,
              onToggleMuteTag: (tag) => c.mutedTags.contains(tag)
                  ? c.removeMuteTag(tag)
                  : c.addMuteTag(tag),
              onOpenInBubble: c.pinArtworkToBubble,
            );
          }

          final cols = resolvePtiloWaterfallColumns(
            context,
            width: width,
            layoutMode: layout,
            densityOffset: c.densityOffset,
          );
          return PtiloSliverMasonryGrid<PtiloArtworkItem>(
            items: slice,
            columnCount: cols,
            mainAxisSpacing: spacing,
            crossAxisSpacing: spacing,
            allowHorizontalMode: allowHorizontalMode,
            itemBuilder: (context, art, _) => buildCard(context, art),
          );
        }

        if (timelineConfig.enabled) {
          final watchLaterAddedAt = destination == 'watchLater'
              ? {
                  for (final w in c.watchLaterItems)
                    if (w.addedAt > 0) w.workId: w.addedAt,
                }
              : const <int, int>{};
          return PtiloTimelineFeedSliver(
            controller: c,
            destination: destination,
            items: items,
            config: timelineConfig,
            bookmarkedAtMsOf: watchLaterAddedAt.isEmpty
                ? null
                : (art) => watchLaterAddedAt[art.numericId],
            sectionGridBuilder: (ctx, slice, _, _) =>
                buildFlatSliver(ctx, slice, allowHorizontalMode: false),
            swimlaneItemBuilder: (ctx, art, _) => buildCard(ctx, art),
            onTapSubGroupHeader: (group) {
              if (timelineConfig.subGroup == VenireTimelineSubGroup.artist &&
                  group.subKey != '_unknown') {
                handleOpenArtist(group.subKey, group.title);
              }
            },
            fallbackFlatBuilder: (ctx, flatItems) =>
                buildFlatSliver(ctx, flatItems, allowHorizontalMode: true),
          );
        }

        return buildFlatSliver(context, items, allowHorizontalMode: true);
      },
    );
  }
}
