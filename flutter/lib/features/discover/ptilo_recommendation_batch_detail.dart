part of 'ptilo_recommendation_history_page.dart';

class _PtiloRecommendationBatchDetail extends StatefulWidget {
  const _PtiloRecommendationBatchDetail({
    super.key,
    required this.batch,
    required this.controller,
    required this.account,
    required this.onOpenDetail,
    required this.onBack,
    required this.onOpenArtist,
    required this.onDelete,
    required this.onLocate,
    this.settingsStore,
  });
  final PtiloRecommendationBatch batch;
  final PtiloWorkspaceController controller;
  final int account;
  final ValueChanged<PtiloArtworkItem> onOpenDetail;
  final VoidCallback onBack;
  final void Function(String, String) onOpenArtist;
  final VoidCallback onDelete;
  final VoidCallback onLocate;
  final PtiloSettingsStore? settingsStore;

  @override
  State<_PtiloRecommendationBatchDetail> createState() => _BatchDetailState();
}

class _BatchDetailState extends State<_PtiloRecommendationBatchDetail> {
  late PtiloRecommendationBatch _batch = widget.batch;
  List<PtiloRecommendationSnapshot> _items = [];
  int? _next;
  bool _loading = false;
  static const _layoutKey = 'cards.recommendationHistoryFeedLayout';
  PtiloFeedLayoutMode _layout = PtiloFeedLayoutMode.masonry;
  bool _layoutChanged = false;
  Object? _error;
  PtiloCoreClient get _client => widget.controller.client;
  bool get _isCurrent =>
      mounted && widget.account == widget.controller.recommendHistory.accountId;

  @override
  void initState() {
    super.initState();
    if (_isPictures) _restoreLayout();
    _load();
  }

  bool get _isPictures =>
      _batch.type == PtiloRecommendationType.illust ||
      _batch.type == PtiloRecommendationType.manga;

  String get _filterScopeKey => 'recommend_batch:${_batch.id}';

  List<PtiloRecommendationSnapshot> get _visiblePictureSnapshots {
    if (!_isPictures) return _items;
    final c = widget.controller;
    if (!c.collectionFilterFor(_filterScopeKey).isActive) return _items;
    final snapshotById = <String, PtiloRecommendationSnapshot>{};
    final artworks = <PtiloArtworkItem>[];
    final placeholders = <PtiloRecommendationSnapshot>[];
    for (final item in _items) {
      if (item['type'] == _cloudPlaceholder) {
        placeholders.add(item);
      } else {
        final art = c.recommendationSnapshotArtwork(item, _batch.type);
        snapshotById[art.id] = item;
        artworks.add(art);
      }
    }
    final filtered = c.filterCollectionWithUnified(
      scope: 'recommend_batch',
      scopeKey: _filterScopeKey,
      items: artworks,
    );
    return [
      for (final art in filtered)
        if (snapshotById.containsKey(art.id)) snapshotById[art.id]!,
      ...placeholders,
    ];
  }

  Future<void> _restoreLayout() async {
    try {
      final layout = await _client.getSetting(_layoutKey);
      if (!_isCurrent || _layoutChanged || layout == null) return;
      final modes = PtiloFeedLayoutMode.selectable.where(
        (mode) => mode.name.toUpperCase() == layout.toUpperCase(),
      );
      if (modes.isNotEmpty) setState(() => _layout = modes.first);
    } catch (_) {
      // The default screen layout remains available offline.
    }
  }

  Future<void> _chooseLayout(PtiloFeedLayoutMode mode) async {
    _layoutChanged = true;
    try {
      final value = mode.name.toUpperCase();
      final store = widget.settingsStore;
      if (store == null) {
        await _client.setSetting(_layoutKey, value);
      } else if (!await store.setValues({
        _layoutKey: value,
      }, optimistic: false)) {
        throw StateError(store.lastError ?? _layoutKey);
      }
      if (_isCurrent) setState(() => _layout = mode);
    } catch (error) {
      if (_isCurrent) setState(() => _error = error);
    }
  }

  Future<void> _load({bool more = false, bool online = false}) async {
    if (_loading || !_isCurrent) return;
    final offset = online ? _items.length : (more ? _next ?? 0 : 0);
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      if (online) {
        await _client.loadRecommendationFeed(
          accountId: widget.account,
          type: _batch.type,
          batchId: _batch.id,
          offset: offset,
          continueHistory: true,
        );
      }
      final page = await _client.readRecommendationBatch(
        widget.account,
        _batch.id,
        offset: offset,
        limit: 60,
      );
      if (!_isCurrent) return;
      setState(() {
        _batch = page.batch!;
        _items = [if (more || online) ..._items, ...page.items];
        _next = page.nextOffset;
      });
      // Preserve the initially displayed SQLite snapshots; hydrate only the
      // imported placeholders in bounded chunks through the generated bridge.
      for (
        var start = 0;
        start < page.items.length && _isCurrent;
        start += 24
      ) {
        final length = (page.items.length - start).clamp(0, 24);
        if (!page.items
            .skip(start)
            .take(length)
            .any((item) => item['type'] == _cloudPlaceholder))
          continue;
        final hydrated = await _client.readRecommendationBatch(
          widget.account,
          _batch.id,
          offset: offset + start,
          limit: length,
          hydrate: true,
        );
        if (!_isCurrent) return;
        // A concurrent deletion/reordering must not splice unrelated snapshots.
        final replacements = {
          for (final item in hydrated.items) item['id']: item,
        };
        setState(
          () => _items = [
            for (final item in _items)
              if (item['type'] == _cloudPlaceholder)
                replacements[item['id']] ?? item
              else
                item,
          ],
        );
      }
    } catch (error) {
      if (_isCurrent) setState(() => _error = error);
    } finally {
      if (_isCurrent) setState(() => _loading = false);
    }
  }

  void _open(PtiloRecommendationSnapshot item) {
    if (item['type'] == _cloudPlaceholder) return;
    if (_batch.type == PtiloRecommendationType.artist) {
      widget.onOpenArtist(
        'artist:${item['authorId'] ?? item['id']}',
        _snapshotName(item),
      );
      return;
    }
    widget.onOpenDetail(
      widget.controller.recommendationSnapshotArtwork(item, _batch.type),
    );
  }

  Future<void> _review() async {
    final works = _items
        .where((item) => item['type'] != _cloudPlaceholder)
        .map(
          (item) => widget.controller.recommendationSnapshotArtwork(
            item,
            _batch.type,
          ),
        )
        .toList(growable: false);
    if (works.isEmpty) return;
    final review = QuickReviewController(useStackMode: true);
    review.startBatch(
      works.map(widget.controller.quickReviewKeyFor).toList(growable: false),
    );
    try {
      await Navigator.of(context).push<void>(
        MaterialPageRoute(
          builder: (context) => Scaffold(
            appBar: AppBar(title: Text(context.t.ptilo.quick_review)),
            body: _BatchReview(
              works: works,
              review: review,
              controller: widget.controller,
              onOpenDetail: (item) {
                Navigator.of(context).pop();
                widget.onOpenDetail(item);
              },
            ),
          ),
        ),
      );
    } finally {
      review.dispose();
    }
  }

  Widget _item(
    BuildContext context,
    PtiloRecommendationSnapshot item, {
    double? aspectRatio,
  }) {
    final c = widget.controller;
    final texts = context.t.ptilo;
    if (item['type'] == _cloudPlaceholder) {
      return VenireSurfaceCard(
        child: ListTile(
          leading: const GlyphIcon(AppGlyphs.cloudDownload),
          title: Text('#${item['id']}'),
          subtitle: Text(texts.recommend_history_cloud_item),
          trailing: IconButton(
            onPressed: _loading ? null : () => _retryItem(item),
            tooltip: texts.refresh,
            icon: const GlyphIcon(AppGlyphs.refresh),
          ),
        ),
      );
    }
    if (_isPictures) {
      final art = c.recommendationSnapshotArtwork(item, _batch.type);
      return PtiloOverlayArtworkCard(
        key: ValueKey(art.id),
        artwork: art,
        onOpenInBubble: () => c.pinArtworkToBubble(art),
        client: c.client,
        sourcePrefix: 'recommendation-history-${_batch.id}',
        bookmarkCue: c.bookmarkCue,
        bookmarked: c.bookmarkedIds.contains(art.id),
        isKept: c.keptIds.contains(art.numericId),
        infoStyle: c.cardInfoStyle,
        enableMultiCarousel: c.masonryMultiImageCarousel,
        enableDragFollow: c.cardDragFollow,
        aspectRatio:
            aspectRatio ??
            computePtiloAspectRatioOrNull(
              width: art.width,
              height: art.height,
              mode: c.cardAspectMode,
            ),
        favoriteTags: c.favoriteTags,
        blockedTags: c.mutedTags.toSet(),
        onOpenDetail: () => widget.onOpenDetail(art),
        onToggleBookmark: () => c.toggleBookmark(art),
        onToggleKeep: () => c.toggleKeep(art),
        onOpenArtist: () => widget.onOpenArtist(art.artistId, art.artistName),
        onQuickDownload: () => c.enqueueDownload(art),
        onToggleFavoriteTag: c.toggleFavoriteTag,
        onToggleMuteTag: (tag) => c.mutedTags.contains(tag)
            ? c.removeMuteTag(tag)
            : c.addMuteTag(tag),
      );
    }
    final scheme = Theme.of(context).colorScheme;
    final artist = _batch.type == PtiloRecommendationType.artist;
    final rawTitle = artist
        ? _snapshotName(item)
        : _snapshotText(item, 'title');
    final title = rawTitle.isEmpty ? '#${item['id']}' : rawTitle;
    final tags = item['tags'];
    final handle = tags is List && tags.isNotEmpty ? '@${tags.first}' : '';
    final subtitle = artist ? handle : _snapshotText(item, 'authorName');
    return VenireSurfaceCard(
      onTap: () => _open(item),
      padding: const EdgeInsets.all(4),
      child: ListTile(
        leading: SizedBox(
          width: artist ? 48 : 44,
          height: 56,
          child: ClipRRect(
            borderRadius: BorderRadius.circular(artist ? 28 : 10),
            child: _HistoryImage(client: _client, item: item),
          ),
        ),
        title: Text(title, maxLines: 2, overflow: TextOverflow.ellipsis),
        subtitle: subtitle.isEmpty
            ? null
            : Text(
                subtitle,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: TextStyle(color: scheme.onSurfaceVariant),
              ),
        trailing: const GlyphIcon(AppGlyphs.chevronForward),
      ),
    );
  }

  Future<void> _retryItem(PtiloRecommendationSnapshot item) async {
    final offset = _items.indexOf(item);
    if (offset < 0 || _loading) return;
    setState(() => _loading = true);
    try {
      final page = await _client.readRecommendationBatch(
        widget.account,
        _batch.id,
        offset: offset,
        limit: 1,
        hydrate: true,
      );
      if (!_isCurrent ||
          page.items.isEmpty ||
          page.items.first['id'] != item['id'])
        return;
      setState(() => _items[offset] = page.items.first);
    } catch (error) {
      if (_isCurrent) setState(() => _error = error);
    } finally {
      if (_isCurrent) setState(() => _loading = false);
    }
  }

  Widget _header(BuildContext context) {
    final texts = context.t.ptilo;
    final scheme = Theme.of(context).colorScheme;
    final timestamp = '${_batch.createdAt.millisecondsSinceEpoch}';
    final count = switch (_batch.type) {
      PtiloRecommendationType.artist => texts.recommend_history_artist_count(
        count: _batch.count,
      ),
      PtiloRecommendationType.novel => texts.recommend_history_novel_count(
        count: _batch.count,
      ),
      _ => texts.recommend_history_count(count: _batch.count),
    };
    return VenireSurfaceCard(
      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Expanded(
                child: Text(
                  _utcLabel(_batch.createdAt),
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: Theme.of(context).textTheme.titleSmall,
                ),
              ),
              if (_isPictures) ...[
                PtiloCollectionFilterButton(
                  controller: widget.controller,
                  scopeKey: _filterScopeKey,
                  title: texts.recommend_history_batch_detail,
                  totalCount: _items.length,
                  compact: true,
                ),
                _HistoryTool(
                  icon: Icons.play_arrow,
                  label: texts.quick_review,
                  onPressed: _items.isEmpty ? null : _review,
                ),
                VenireMoreMenuButton(
                  tooltip: texts.recommend_history_layout,
                  size: 36,
                  itemsBuilder: (_) => [
                    for (final mode in PtiloFeedLayoutMode.selectable)
                      VenireMoreMenuItem(
                        label: switch (mode) {
                          PtiloFeedLayoutMode.masonry =>
                            texts.recommend_history_layout_masonry,
                          PtiloFeedLayoutMode.grid =>
                            texts.recommend_history_layout_grid,
                          PtiloFeedLayoutMode.stream =>
                            texts.recommend_history_layout_stream,
                        },
                        checked: _layout == mode,
                        onPressed: () => _chooseLayout(mode),
                      ),
                  ],
                  child: SizedBox(
                    width: 36,
                    height: 36,
                    child: Center(
                      child: GlyphIcon(
                        AppGlyphs.columnsThree,
                        size: 18,
                        color: Theme.of(context).colorScheme.onSurfaceVariant,
                      ),
                    ),
                  ),
                ),
              ],
            ],
          ),
          Wrap(
            spacing: 6,
            crossAxisAlignment: WrapCrossAlignment.center,
            children: [
              _HistoryPill(
                label: _historyType(context, _batch.type),
                background: scheme.secondaryContainer,
                foreground: scheme.onSecondaryContainer,
              ),
              _HistoryPill(
                label: count,
                background: scheme.primaryContainer,
                foreground: scheme.onPrimaryContainer,
              ),
              _HistoryPill(
                label: _historyStatus(context, _batch),
                background: _batch.complete
                    ? scheme.tertiaryContainer
                    : scheme.surfaceContainerHigh,
                foreground: _batch.complete
                    ? scheme.onTertiaryContainer
                    : scheme.onSurfaceVariant,
              ),
              ActionChip(
                label: Text('ID: #${_batch.id.characters.take(8)}'),
                avatar: const GlyphIcon(AppGlyphs.copy, size: 14),
                tooltip: texts.recommend_history_copy_id,
                backgroundColor: scheme.surfaceContainerHigh,
                side: BorderSide.none,
                labelStyle: Theme.of(context).textTheme.labelSmall?.copyWith(
                  color: scheme.onSurfaceVariant,
                  fontFamily: 'monospace',
                ),
                onPressed: () =>
                    Clipboard.setData(ClipboardData(text: _batch.id)),
              ),
              ActionChip(
                label: Text('⏱ $timestamp'),
                avatar: const GlyphIcon(AppGlyphs.copy, size: 14),
                tooltip: texts.recommend_history_copy_time,
                backgroundColor: scheme.surfaceContainerHigh,
                side: BorderSide.none,
                labelStyle: Theme.of(context).textTheme.labelSmall?.copyWith(
                  color: scheme.onSurfaceVariant,
                  fontFamily: 'monospace',
                ),
                onPressed: () =>
                    Clipboard.setData(ClipboardData(text: timestamp)),
              ),
            ],
          ),
          if (_isPictures &&
              widget.controller
                  .collectionFilterFor(_filterScopeKey)
                  .isActive) ...[
            const SizedBox(height: 8),
            PtiloCollectionActiveFilterChips(
              controller: widget.controller,
              scopeKey: _filterScopeKey,
              totalCount: _items.length,
              filteredCount: _visiblePictureSnapshots.length,
            ),
          ],
        ],
      ),
    );
  }

  Widget _feed() {
    if (_isPictures) {
      final visibleItems = _visiblePictureSnapshots;
      return SliverLayoutBuilder(
        builder: (context, constraints) {
          final spacing = resolvePtiloGridSpacing(context);
          if (_layout == PtiloFeedLayoutMode.stream) {
            final c = widget.controller;
            final artworks = [
              for (final item in visibleItems)
                if (item['type'] != _cloudPlaceholder)
                  c.recommendationSnapshotArtwork(item, _batch.type),
            ];
            return buildPtiloStandardSocialFeedSliver(
              context,
              items: artworks,
              width: constraints.crossAxisExtent,
              spacing: spacing,
              client: c.client,
              sourcePrefix: 'recommendation-history-${_batch.id}',
              bookmarkCue: c.bookmarkCue,
              isBookmarked: (art) => c.bookmarkedIds.contains(art.id),
              isKept: (art) => c.keptIds.contains(art.numericId),
              favoriteTags: c.favoriteTags,
              blockedTags: c.mutedTags.toSet(),
              onOpenDetail: widget.onOpenDetail,
              onToggleBookmark: c.toggleBookmark,
              onToggleKeep: c.toggleKeep,
              onOpenArtist: widget.onOpenArtist,
              onQuickDownload: c.enqueueDownload,
              onToggleFavoriteTag: c.toggleFavoriteTag,
              onToggleMuteTag: (tag) => c.mutedTags.contains(tag)
                  ? c.removeMuteTag(tag)
                  : c.addMuteTag(tag),
              onOpenInBubble: c.pinArtworkToBubble,
            );
          }
          final columns = resolvePtiloWaterfallColumns(
            context,
            width: constraints.crossAxisExtent,
            layoutMode: _layout,
            densityOffset: widget.controller.densityOffset,
          );
          if (_layout == PtiloFeedLayoutMode.masonry) {
            return PtiloSliverMasonryGrid<PtiloRecommendationSnapshot>(
              items: visibleItems,
              columnCount: columns,
              mainAxisSpacing: spacing,
              crossAxisSpacing: spacing,
              itemBuilder: (context, item, _) => _item(context, item),
            );
          }
          return SliverGrid(
            gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
              crossAxisCount: columns,
              mainAxisSpacing: spacing,
              crossAxisSpacing: spacing,
              childAspectRatio: .8,
            ),
            delegate: SliverChildBuilderDelegate(
              (context, index) =>
                  _item(context, visibleItems[index], aspectRatio: .8),
              childCount: visibleItems.length,
            ),
          );
        },
      );
    }
    return SliverList.separated(
      itemCount: _items.length,
      separatorBuilder: (_, _) => const SizedBox(height: 10),
      itemBuilder: (context, index) => _item(context, _items[index]),
    );
  }

  @override
  Widget build(BuildContext context) {
    final texts = context.t.ptilo;
    return Column(
      children: [
        _HistoryToolbar(
          back: widget.onBack,
          title: texts.recommend_history_batch_detail,
          count: '${_items.length}/${_batch.count}',
          actions: [
            _HistoryTool(
              icon: Icons.search,
              label: texts.recommend_history_locate,
              onPressed: _loading ? null : widget.onLocate,
            ),
            _HistoryTool(
              icon: Icons.delete_outline,
              label: texts.recommend_history_delete,
              destructive: true,
              onPressed: _loading ? null : widget.onDelete,
            ),
          ],
        ),
        if (_loading) const M3EProgressIndicator.linear(),
        if (_error case final Object error)
          ListTile(
            title: Text(texts.recommend_history_failed(error: error)),
            trailing: IconButton(
              tooltip: texts.refresh,
              icon: const GlyphIcon(AppGlyphs.refresh),
              onPressed: _load,
            ),
          ),
        Expanded(
          child: ListenableBuilder(
            listenable: widget.controller,
            builder: (context, _) => CustomScrollView(
              slivers: [
                SliverPadding(
                  padding: const EdgeInsets.symmetric(vertical: 8),
                  sliver: SliverToBoxAdapter(child: _header(context)),
                ),
                _feed(),
                SliverPadding(
                  padding: const EdgeInsets.only(top: 8, bottom: 100),
                  sliver: SliverToBoxAdapter(
                    child: Center(
                      child: _next != null
                          ? FilledButton.tonal(
                              onPressed: _loading
                                  ? null
                                  : () => _load(more: true),
                              child: Text(switch (_batch.type) {
                                PtiloRecommendationType.artist =>
                                  texts.recommend_history_load_artists,
                                PtiloRecommendationType.novel =>
                                  texts.recommend_history_load_novels,
                                _ => texts.recommend_history_load_saved,
                              }),
                            )
                          : _batch.canContinue && _items.length == _batch.count
                          ? OutlinedButton(
                              onPressed: _loading
                                  ? null
                                  : () => _load(online: true),
                              child: Text(texts.recommend_history_continue),
                            )
                          : null,
                    ),
                  ),
                ),
              ],
            ),
          ),
        ),
      ],
    );
  }
}

class _BatchReview extends StatefulWidget {
  const _BatchReview({
    required this.works,
    required this.review,
    required this.controller,
    required this.onOpenDetail,
  });
  final List<PtiloArtworkItem> works;
  final QuickReviewController review;
  final PtiloWorkspaceController controller;
  final ValueChanged<PtiloArtworkItem> onOpenDetail;

  @override
  State<_BatchReview> createState() => _BatchReviewState();
}

class _BatchReviewState extends State<_BatchReview> {
  int _index = 0;

  @override
  Widget build(BuildContext context) => PtiloQuickReviewPage(
    onOpenInBubble: (art) => widget.controller.pinArtworkToBubble(art),
    artworks: widget.works,
    controller: widget.review,
    workspaceController: widget.controller,
    currentIndex: _index,
    onAdvanceIndex: (index) => setState(() => _index = index),
    client: widget.controller.client,
    enableDragFollow: widget.controller.cardDragFollow,
    onOpenDetail: widget.onOpenDetail,
    onClose: () => Navigator.of(context).pop(),
  );
}
