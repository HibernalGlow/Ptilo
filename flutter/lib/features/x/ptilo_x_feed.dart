part of 'ptilo_x_page.dart';

enum _XViewMode { feed, waterfall }

extension _PtiloXFeedViews on _PtiloXPageState {
  Widget _buildViewModeBar(
    BuildContext context,
    PtiloXStrings s, {
    Key? refreshKey,
    VoidCallback? onRefresh,
    bool canRefresh = true,
  }) {
    final layoutButton = widget.onOpenLayoutPopover != null
        ? Builder(
            builder: (btnCtx) => IconButton(
              key: const ValueKey('x_layout_density_btn'),
              tooltip: s.layoutDensityTooltip,
              onPressed: () => widget.onOpenLayoutPopover!(() {
                final box = btnCtx.findRenderObject() as RenderBox?;
                if (box == null || !box.hasSize) return null;
                return box.localToGlobal(Offset.zero) & box.size;
              }),
              icon: const Icon(Icons.tune_rounded),
            ),
          )
        : null;

    return Wrap(
      spacing: 6,
      runSpacing: 6,
      crossAxisAlignment: WrapCrossAlignment.center,
      children: [
        SegmentedButton<_XViewMode>(
          key: const ValueKey('x_view_mode_switch'),
          style: ButtonStyle(
            visualDensity: VisualDensity.compact,
            tapTargetSize: MaterialTapTargetSize.shrinkWrap,
          ),
          showSelectedIcon: false,
          segments: [
            ButtonSegment<_XViewMode>(
              value: _XViewMode.feed,
              icon: const Icon(Icons.view_agenda_outlined, size: 17),
              label: Text(s.feedModeLabel),
            ),
            ButtonSegment<_XViewMode>(
              value: _XViewMode.waterfall,
              icon: const Icon(Icons.dashboard_outlined, size: 17),
              label: Text(s.waterfallModeLabel),
            ),
          ],
          selected: {_viewMode},
          onSelectionChanged: (selection) => _setViewMode(selection.first),
        ),
        if (layoutButton != null) layoutButton,
        if (onRefresh != null)
          IconButton(
            key: refreshKey,
            tooltip: s.refreshCapabilities,
            onPressed: _busy || !canRefresh ? null : onRefresh,
            icon: const Icon(Icons.refresh_rounded),
          ),
      ],
    );
  }

  Widget _buildTimelineTab(
    BuildContext context,
    PtiloXStrings s,
    double gap,
    PtiloXSection feed,
  ) {
    final tt = Theme.of(context).textTheme;
    final scheme = Theme.of(context).colorScheme;
    final rows = _feedItems[feed] ?? const <_XPostData>[];
    final cursor = _feedCursors[feed];
    final canLoad = _canLoadFeed(feed);
    final byId = <String, _XPostData>{
      for (final row in rows) _xPostId(row): row,
    };
    final artworks = [
      for (final row in rows)
        _xPostToArtwork(
          row,
          liked: _isLiked(row),
          followed: _isFollowed(row),
        ),
    ];

    return CustomScrollView(
      key: ValueKey('x_feed_${feed.name}'),
      slivers: [
        SliverPadding(
          padding: EdgeInsets.fromLTRB(gap * 2, gap * 1.5, gap * 2, gap),
          sliver: SliverToBoxAdapter(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              spacing: gap,
              children: [
                Wrap(
                  spacing: gap,
                  runSpacing: gap,
                  alignment: WrapAlignment.spaceBetween,
                  crossAxisAlignment: WrapCrossAlignment.center,
                  children: [
                    Text(
                      feed == PtiloXSection.home ? s.homeTab : s.followingTab,
                      style: tt.headlineSmall,
                    ),
                    _buildViewModeBar(
                      context,
                      s,
                      refreshKey: ValueKey('x_feed_refresh_${feed.name}'),
                      canRefresh: canLoad,
                      onRefresh: () => _loadFeed(feed),
                    ),
                  ],
                ),
                if (_sessionAccount != null)
                  Align(
                    alignment: Alignment.centerLeft,
                    child: Chip(
                      key: const ValueKey('x_auth_status_chip'),
                      avatar: const Icon(
                        Icons.check_circle_outline_rounded,
                        size: 18,
                      ),
                      label: Text('@${_sessionAccount!['handle'] ?? ''}'),
                    ),
                  ),
                if (_capabilities != null && !_available)
                  _buildDegradedBanner(context, s, gap),
                if (_errorCode != null || _notice != null)
                  _buildFeedbackBanner(context, s),
              ],
            ),
          ),
        ),
        if (!_authenticated)
          SliverPadding(
            padding: EdgeInsets.symmetric(horizontal: gap * 2),
            sliver: SliverToBoxAdapter(
              child: _buildSurfaceCard(
                context,
                child: Text(s.signInRequiredFeedHint, style: tt.bodyMedium),
              ),
            ),
          )
        else if (!canLoad)
          SliverPadding(
            padding: EdgeInsets.symmetric(horizontal: gap * 2),
            sliver: SliverToBoxAdapter(
              child: _buildSurfaceCard(
                context,
                child: Text(s.degradedSearchHint, style: tt.bodyMedium),
              ),
            ),
          )
        else if (rows.isEmpty && !_busy)
          SliverPadding(
            padding: EdgeInsets.symmetric(horizontal: gap * 2),
            sliver: SliverToBoxAdapter(
              child: _buildSurfaceCard(
                context,
                child: Center(
                  child: Text(
                    s.noResults,
                    style: tt.bodyMedium?.copyWith(
                      color: scheme.onSurfaceVariant,
                    ),
                  ),
                ),
              ),
            ),
          )
        else if (_viewMode == _XViewMode.feed)
          SliverPadding(
            padding: EdgeInsets.symmetric(horizontal: gap * 2),
            sliver: SliverLayoutBuilder(
              builder: (ctx, constraints) {
                final spacing = resolvePtiloGridSpacing(ctx, fallback: gap);
                return buildPtiloStandardSocialFeedSliver(
                  ctx,
                  items: artworks,
                  width: constraints.crossAxisExtent,
                  spacing: spacing,
                  sourcePrefix: 'x_${feed.name}',
                  bookmarkCue: _bookmarkCue,
                  client: widget.client,
                  isBookmarked: (art) {
                    final row = byId[art.id];
                    return row != null && _isLiked(row);
                  },
                  favoriteTags: const <String>{},
                  blockedTags: const <String>{},
                  flareStyle: true,
                  isFollowedOf: (art) {
                    final row = byId[art.id];
                    return row != null && _isFollowed(row);
                  },
                  onToggleFollow: (art) {
                    final row = byId[art.id];
                    final authorId = row?['authorId']?.toString() ?? '';
                    if (row == null || authorId.isEmpty) return;
                    final followed = _isFollowed(row);
                    unawaited(
                      _performAction(
                        followed
                            ? PtiloXAction.unfollow
                            : PtiloXAction.follow,
                        authorId,
                      ),
                    );
                  },
                  followEnabledOf: (art) {
                    final row = byId[art.id];
                    final authorId = row?['authorId']?.toString() ?? '';
                    return _canInteract &&
                        _cap('follow') &&
                        authorId.isNotEmpty;
                  },
                  likeEnabledOf: (art) =>
                      _canInteract && art.id.isNotEmpty && _cap('like'),
                  followButtonKeyOf: (art) {
                    final row = byId[art.id];
                    final authorId = row?['authorId']?.toString() ?? '';
                    return authorId.isEmpty
                        ? null
                        : ValueKey('x_feed_follow_$authorId');
                  },
                  likeButtonKeyOf: (art) => ValueKey('x_like_btn_${art.id}'),
                  videoPlayKeyOf: (art, idx) =>
                      ValueKey('x_video_play_${art.id}_$idx'),
                  mediaTileKeyOf: (art, idx) =>
                      ValueKey('x_media_tile_${art.id}_$idx'),
                  followLabel: s.followAction,
                  unfollowLabel: s.unfollowAction,
                  likeLabel: s.likeAction,
                  unlikeLabel: s.unlikeAction,
                  replyLabel: s.replyLabel,
                  repostLabel: s.repostLabel,
                  expandTextLabel: s.expandTextLabel,
                  collapseTextLabel: s.collapseTextLabel,
                  onOpenDetail: (art) {
                    final row = byId[art.id];
                    if (row != null) _openWork(row, initialPage: 0, pool: rows);
                  },
                  onOpenPage: (art, page) {
                    final row = byId[art.id];
                    if (row != null) {
                      _openWork(row, initialPage: page, pool: rows);
                    }
                  },
                  onToggleBookmark: (art) {
                    final row = byId[art.id];
                    if (row == null || art.id.isEmpty) return;
                    final liked = _isLiked(row);
                    unawaited(
                      _performAction(
                        liked ? PtiloXAction.unlike : PtiloXAction.like,
                        art.id,
                      ),
                    );
                  },
                  onOpenArtist: (_, _) {},
                );
              },
            ),
          )
        else
          SliverPadding(
            padding: EdgeInsets.symmetric(horizontal: gap * 2),
            sliver: SliverLayoutBuilder(
              builder: (ctx, constraints) {
                final spacing = resolvePtiloGridSpacing(ctx, fallback: gap);
                final columns = resolvePtiloWaterfallColumns(
                  ctx,
                  width: constraints.crossAxisExtent,
                  layoutMode: PtiloFeedLayoutMode.waterfall,
                );
                return PtiloSliverMasonryGrid<_XPostData>(
                  key: ValueKey('x_waterfall_grid_${feed.name}'),
                  items: rows,
                  columnCount: columns,
                  mainAxisSpacing: spacing,
                  crossAxisSpacing: spacing,
                  itemBuilder: (itemCtx, row, _) => _buildWaterfallPostCard(
                    itemCtx,
                    s,
                    row,
                    pool: rows,
                  ),
                );
              },
            ),
          ),
        SliverPadding(
          padding: EdgeInsets.fromLTRB(gap * 2, gap, gap * 2, gap * 2),
          sliver: SliverToBoxAdapter(
            child: cursor != null && cursor.isNotEmpty
                ? OutlinedButton(
                    key: ValueKey('x_feed_more_${feed.name}'),
                    onPressed: _busy
                        ? null
                        : () => _loadFeed(feed, append: true),
                    child: Text(s.loadMoreButton),
                  )
                : const SizedBox.shrink(),
          ),
        ),
      ],
    );
  }

  /// 在非 Sliver 列表（如「我的主页」或「检索结果」）中同时支持信息流与瀑布流。
  Widget _buildEmbeddedPostsCollection(
    BuildContext context,
    PtiloXStrings s,
    List<_XPostData> posts,
    double gap, {
    required String sourcePrefix,
  }) {
    if (_viewMode == _XViewMode.feed) {
      return Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        spacing: gap,
        children: [
          for (final post in posts)
            _buildFlarePostCard(
              context,
              s,
              post,
              pool: posts,
              sourcePrefix: sourcePrefix,
            ),
        ],
      );
    }

    return LayoutBuilder(
      builder: (ctx, constraints) {
        final spacing = resolvePtiloGridSpacing(ctx, fallback: gap);
        final columns = resolvePtiloWaterfallColumns(
          ctx,
          width: constraints.maxWidth,
          layoutMode: PtiloFeedLayoutMode.waterfall,
        );
        final buckets = List<List<_XPostData>>.generate(
          columns,
          (_) => <_XPostData>[],
        );
        for (var i = 0; i < posts.length; i++) {
          buckets[i % columns].add(posts[i]);
        }
        return Row(
          key: ValueKey('x_embedded_waterfall_$sourcePrefix'),
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            for (var col = 0; col < columns; col++) ...[
              if (col > 0) SizedBox(width: spacing),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  spacing: spacing,
                  children: [
                    for (final post in buckets[col])
                      _buildWaterfallPostCard(
                        ctx,
                        s,
                        post,
                        pool: posts,
                      ),
                  ],
                ),
              ),
            ],
          ],
        );
      },
    );
  }

  Widget _buildFlarePostCard(
    BuildContext context,
    PtiloXStrings s,
    _XPostData post, {
    required List<_XPostData> pool,
    required String sourcePrefix,
  }) {
    final id = _xPostId(post);
    final authorId = post['authorId']?.toString() ?? '';
    final liked = _isLiked(post);
    final followed = _isFollowed(post);
    final artwork = _xPostToArtwork(post, liked: liked, followed: followed);

    return PtiloSocialIllustPost(
      artwork: artwork,
      client: widget.client,
      sourcePrefix: sourcePrefix,
      bookmarkCue: _bookmarkCue,
      bookmarked: liked,
      favoriteTags: const <String>{},
      blockedTags: const <String>{},
      flareStyle: true,
      isFollowed: followed,
      onToggleFollow: authorId.isEmpty
          ? null
          : () => unawaited(
              _performAction(
                followed ? PtiloXAction.unfollow : PtiloXAction.follow,
                authorId,
              ),
            ),
      followEnabled: _canInteract && _cap('follow') && authorId.isNotEmpty,
      likeEnabled: _canInteract && id.isNotEmpty && _cap('like'),
      followButtonKey: authorId.isEmpty
          ? null
          : ValueKey('x_feed_follow_$authorId'),
      likeButtonKey: ValueKey('x_like_btn_$id'),
      videoPlayKeyBuilder: (idx) => ValueKey('x_video_play_${id}_$idx'),
      mediaTileKeyBuilder: (idx) => ValueKey('x_media_tile_${id}_$idx'),
      followLabel: s.followAction,
      unfollowLabel: s.unfollowAction,
      likeLabel: s.likeAction,
      unlikeLabel: s.unlikeAction,
      replyLabel: s.replyLabel,
      repostLabel: s.repostLabel,
      expandTextLabel: s.expandTextLabel,
      collapseTextLabel: s.collapseTextLabel,
      onOpenDetail: () => _openWork(post, initialPage: 0, pool: pool),
      onOpenPage: (idx) => _openWork(post, initialPage: idx, pool: pool),
      onToggleBookmark: () {
        if (id.isEmpty) return;
        unawaited(
          _performAction(
            liked ? PtiloXAction.unlike : PtiloXAction.like,
            id,
          ),
        );
      },
      onOpenArtist: () {},
    );
  }

  Widget _buildWaterfallPostCard(
    BuildContext context,
    PtiloXStrings s,
    _XPostData post, {
    required List<_XPostData> pool,
  }) {
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;
    final id = _xPostId(post);
    final liked = _isLiked(post);
    final followed = _isFollowed(post);
    final artwork = _xPostToArtwork(post, liked: liked, followed: followed);
    final slots = artwork.resolvedMediaSlots;
    final firstSlot = slots.isNotEmpty ? slots.first : null;
    final ratio = artwork.hasKnownDimensions
        ? (artwork.width / artwork.height).clamp(0.62, 1.7)
        : 0.9;
    final cleanHandle = artwork.authorHandle
        .trim()
        .replaceFirst(RegExp(r'^@+'), '');
    final text = artwork.caption.trim();

    return Material(
      key: ValueKey('x_waterfall_card_$id'),
      color: scheme.surfaceContainerLow,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(16),
        side: BorderSide(
          color: scheme.outlineVariant.withValues(alpha: 0.35),
          width: 0.75,
        ),
      ),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: () => _openWork(post, initialPage: 0, pool: pool),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          mainAxisSize: MainAxisSize.min,
          children: [
            if (firstSlot != null)
              AspectRatio(
                aspectRatio: ratio,
                child: InkWell(
                  key: ValueKey('x_media_tile_${id}_0'),
                  onTap: () => _openWork(post, initialPage: 0, pool: pool),
                  child: Stack(
                    fit: StackFit.expand,
                    children: [
                      if (firstSlot.previewUrl.isNotEmpty)
                        PtiloAsyncImage(
                          url: firstSlot.previewUrl,
                          client: widget.client,
                          isThumbnail: true,
                          fit: BoxFit.cover,
                          fallbackTopColor: artwork.topColor,
                          fallbackBottomColor: artwork.bottomColor,
                          fallbackIcon: Icons.image_not_supported_outlined,
                        )
                      else
                        ColoredBox(
                          color: scheme.surfaceContainerHighest,
                          child: Icon(
                            firstSlot.isVideo
                                ? Icons.videocam_outlined
                                : Icons.image_outlined,
                            color: scheme.onSurfaceVariant,
                          ),
                        ),
                      if (firstSlot.isVideo || firstSlot.isAnimatedGif) ...[
                        Center(
                          child: DecoratedBox(
                            decoration: BoxDecoration(
                              color: Colors.black.withValues(alpha: 0.48),
                              shape: BoxShape.circle,
                            ),
                            child: IconButton(
                              key: ValueKey('x_video_play_${id}_0'),
                              onPressed: () =>
                                  _openWork(post, initialPage: 0, pool: pool),
                              icon: const Icon(
                                Icons.play_arrow_rounded,
                                size: 30,
                                color: Colors.white,
                              ),
                            ),
                          ),
                        ),
                        Positioned(
                          left: 8,
                          bottom: 8,
                          child: IgnorePointer(
                            child: Container(
                              padding: const EdgeInsets.symmetric(
                                horizontal: 7,
                                vertical: 2,
                              ),
                              decoration: ShapeDecoration(
                                color: Colors.black.withValues(alpha: 0.72),
                                shape: const StadiumBorder(),
                              ),
                              child: Text(
                                firstSlot.isAnimatedGif
                                    ? 'GIF'
                                    : (firstSlot.durationMs != null &&
                                              firstSlot.durationMs! > 0
                                          ? formatPtiloMediaDuration(
                                              firstSlot.durationMs!,
                                            )
                                          : 'VIDEO'),
                                style: theme.textTheme.labelSmall?.copyWith(
                                  color: Colors.white,
                                  fontWeight: FontWeight.w700,
                                ),
                              ),
                            ),
                          ),
                        ),
                      ],
                      if (slots.length > 1)
                        Positioned(
                          top: 8,
                          right: 8,
                          child: IgnorePointer(
                            child: Container(
                              padding: const EdgeInsets.symmetric(
                                horizontal: 7,
                                vertical: 2,
                              ),
                              decoration: ShapeDecoration(
                                color: Colors.black.withValues(alpha: 0.68),
                                shape: const StadiumBorder(),
                              ),
                              child: Text(
                                '${slots.length}P',
                                style: theme.textTheme.labelSmall?.copyWith(
                                  color: Colors.white,
                                  fontWeight: FontWeight.w700,
                                ),
                              ),
                            ),
                          ),
                        ),
                    ],
                  ),
                ),
              ),
            Padding(
              padding: const EdgeInsets.fromLTRB(10, 8, 10, 8),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                mainAxisSize: MainAxisSize.min,
                spacing: 6,
                children: [
                  if (text.isNotEmpty)
                    Text(
                      text,
                      maxLines: firstSlot == null ? 6 : 2,
                      overflow: TextOverflow.ellipsis,
                      style: theme.textTheme.bodySmall?.copyWith(
                        height: 1.35,
                        color: scheme.onSurface,
                      ),
                    ),
                  Row(
                    children: [
                      PtiloAvatarImage(
                        url: artwork.authorAvatarUrl,
                        name: artwork.artistName,
                        client: widget.client,
                        size: 20,
                      ),
                      const SizedBox(width: 6),
                      Expanded(
                        child: Text(
                          cleanHandle.isNotEmpty
                              ? '@$cleanHandle'
                              : artwork.artistName,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: theme.textTheme.labelSmall?.copyWith(
                            color: scheme.onSurfaceVariant,
                          ),
                        ),
                      ),
                      IconButton(
                        key: ValueKey('x_like_btn_$id'),
                        visualDensity: VisualDensity.compact,
                        constraints: const BoxConstraints.tightFor(
                          width: 30,
                          height: 30,
                        ),
                        padding: EdgeInsets.zero,
                        tooltip: liked ? s.unlikeAction : s.likeAction,
                        onPressed: !_canInteract || id.isEmpty || !_cap('like')
                            ? null
                            : () => unawaited(
                                _performAction(
                                  liked
                                      ? PtiloXAction.unlike
                                      : PtiloXAction.like,
                                  id,
                                ),
                              ),
                        icon: Icon(
                          liked
                              ? Icons.favorite_rounded
                              : Icons.favorite_border_rounded,
                          size: 16,
                          color: liked
                              ? scheme.error
                              : scheme.onSurfaceVariant,
                        ),
                      ),
                    ],
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}
