part of 'ptilo_x_page.dart';

extension _PtiloXFeedViews on _PtiloXPageState {
  PtiloFeedLayoutMode get _layoutMode =>
      widget.workspaceController?.layoutMode.normalized ?? _fallbackLayoutMode;

  void _setLayoutMode(PtiloFeedLayoutMode mode) {
    final next = mode.normalized;
    final wc = widget.workspaceController;
    if (wc != null) {
      if (wc.layoutMode.normalized != next) wc.setLayoutMode(next);
      return;
    }
    if (_fallbackLayoutMode == next) return;
    // ignore: invalid_use_of_protected_member
    setState(() => _fallbackLayoutMode = next);
  }

  String _formatBatchTime(int ms) {
    final dt = DateTime.fromMillisecondsSinceEpoch(ms).toLocal();
    String two(int v) => v.toString().padLeft(2, '0');
    return '${two(dt.month)}-${two(dt.day)} ${two(dt.hour)}:${two(dt.minute)}';
  }

  Widget _buildViewModeBar(
    BuildContext context,
    PtiloXStrings s, {
    Key? refreshKey,
    VoidCallback? onRefresh,
    bool canRefresh = true,
    bool showLayoutButton = true,
  }) {
    final layoutButton = showLayoutButton && widget.onOpenLayoutPopover != null
        ? Builder(
            builder: (btnCtx) => IconButton.filledTonal(
              key: const ValueKey('x_layout_density_btn'),
              tooltip: s.layoutDensityTooltip,
              onPressed: () => widget.onOpenLayoutPopover!(() {
                final box = btnCtx.findRenderObject() as RenderBox?;
                if (box == null || !box.hasSize) return null;
                return box.localToGlobal(Offset.zero) & box.size;
              }),
              icon: const GlyphIcon(AppGlyphs.sliders, size: 17),
            ),
          )
        : null;

    final mode = _layoutMode;
    return Wrap(
      spacing: 6,
      runSpacing: 6,
      crossAxisAlignment: WrapCrossAlignment.center,
      children: [
        ConnectedButtonGroup.singleSelect<PtiloFeedLayoutMode>(
          key: const ValueKey('x_view_mode_switch'),
          size: ConnectedButtonSize.xs,
          height: 34,
          selected: mode,
          options: [
            ConnectedButtonOption<PtiloFeedLayoutMode>(
              value: PtiloFeedLayoutMode.stream,
              icon: GlyphIcon(
                AppGlyphs.viewAgenda,
                fill: mode == PtiloFeedLayoutMode.stream ? 1.0 : 0.0,
                size: 16,
              ),
              label: Text(s.feedModeLabel),
            ),
            ConnectedButtonOption<PtiloFeedLayoutMode>(
              value: PtiloFeedLayoutMode.masonry,
              icon: GlyphIcon(
                AppGlyphs.dashboard,
                fill: mode == PtiloFeedLayoutMode.masonry ? 1.0 : 0.0,
                size: 16,
              ),
              label: Text(s.waterfallModeLabel),
            ),
          ],
          onChanged: _setLayoutMode,
        ),
        ?layoutButton,
        if (onRefresh != null)
          IconButton.filledTonal(
            key: refreshKey,
            tooltip: s.refreshCapabilities,
            onPressed: _busy || !canRefresh ? null : onRefresh,
            icon: const PtiloVectorIcon(PtiloVectorIconData.refresh, size: 17),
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
    final batchMs = _feedBatchMs[feed];
    final canLoad = _canLoadFeed(feed);
    return CustomScrollView(
      key: ValueKey('x_feed_${feed.name}'),
      slivers: [
        SliverPadding(
          padding: EdgeInsets.fromLTRB(gap * 2, gap * 0.5, gap * 2, gap),
          sliver: SliverToBoxAdapter(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              spacing: gap,
              children: [
                Wrap(
                  spacing: 8,
                  runSpacing: 6,
                  alignment: WrapAlignment.spaceBetween,
                  crossAxisAlignment: WrapCrossAlignment.center,
                  children: [
                    Wrap(
                      spacing: 6,
                      runSpacing: 6,
                      crossAxisAlignment: WrapCrossAlignment.center,
                      children: [
                        if (_sessionAccount != null)
                          Chip(
                            key: const ValueKey('x_auth_status_chip'),
                            visualDensity: VisualDensity.compact,
                            materialTapTargetSize:
                                MaterialTapTargetSize.shrinkWrap,
                            avatar: const GlyphIcon(
                              AppGlyphs.checkCircle,
                              size: 16,
                            ),
                            label: Text('@${_sessionAccount!['handle'] ?? ''}'),
                          ),
                        if (batchMs != null)
                          ActionChip(
                            visualDensity: VisualDensity.compact,
                            materialTapTargetSize:
                                MaterialTapTargetSize.shrinkWrap,
                            avatar: const GlyphIcon(
                              AppGlyphs.history,
                              size: 15,
                            ),
                            label: Text('快照 ${_formatBatchTime(batchMs)}'),
                            onPressed: _openRecommendHistorySheet,
                          ),
                      ],
                    ),
                    _buildViewModeBar(
                      context,
                      s,
                      showLayoutButton: true,
                    ),
                  ],
                ),
                if (_capabilities != null && !_available)
                  _buildDegradedBanner(context, s, gap),
                if (_errorCode != null || _notice != null)
                  _buildFeedbackBanner(context, s),
              ],
            ),
          ),
        ),
        if (_capabilities == null && _busy)
          const SliverToBoxAdapter(child: SizedBox.shrink())
        else if (!_hasSession)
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
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  spacing: 10,
                  children: [
                    Text(
                      '打开时不自动刷新，点击下方按钮拉取最新动态或从推荐历史恢复',
                      textAlign: TextAlign.center,
                      style: tt.bodyMedium?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
                    Wrap(
                      spacing: 8,
                      runSpacing: 8,
                      alignment: WrapAlignment.center,
                      children: [
                        FilledButton.tonalIcon(
                          key: ValueKey('x_feed_refresh_${feed.name}'),
                          onPressed: _busy || !canLoad
                              ? null
                              : () => _loadFeed(feed),
                          icon: const GlyphIcon(AppGlyphs.refresh, size: 16),
                          label: const Text('拉取最新动态'),
                        ),
                        OutlinedButton.icon(
                          onPressed: _openRecommendHistorySheet,
                          icon: const GlyphIcon(AppGlyphs.history, size: 16),
                          label: const Text('推荐历史'),
                        ),
                      ],
                    ),
                  ],
                ),
              ),
            ),
          )
        else if (_layoutMode == PtiloFeedLayoutMode.stream)
          SliverPadding(
            padding: EdgeInsets.symmetric(horizontal: gap * 2),
            sliver: PtiloCardSettingsScope.storeOf(context) != null
                ? SliverLayoutBuilder(
                    builder: (ctx, constraints) {
                      final spacing = resolvePtiloGridSpacing(
                        ctx,
                        fallback: gap,
                      );
                      final postById = <String, _XPostData>{};
                      final artworks = <PtiloArtworkItem>[];
                      for (var i = 0; i < rows.length; i++) {
                        final row = rows[i];
                        final art = _xPostToArtwork(
                          row,
                          liked: _isLiked(row),
                          followed: _isFollowed(row),
                        );
                        postById[art.id] = row;
                        artworks.add(art);
                      }
                      return buildPtiloSocialFeedSliver(
                        ctx,
                        items: artworks,
                        width: constraints.crossAxisExtent,
                        spacing: spacing,
                        buildPost: (art) => _buildFlarePostCard(
                          ctx,
                          s,
                          postById[art.id]!,
                          pool: rows,
                          sourcePrefix: 'x_${feed.name}',
                        ),
                      );
                    },
                  )
                : SliverList(
                    delegate: SliverChildBuilderDelegate((context, index) {
                      final post = rows[index];
                      return Padding(
                        padding: EdgeInsets.only(
                          bottom: index == rows.length - 1 ? 0 : gap,
                        ),
                        child: _buildFlarePostCard(
                          context,
                          s,
                          post,
                          pool: rows,
                          sourcePrefix: 'x_${feed.name}',
                        ),
                      );
                    }, childCount: rows.length),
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
                  layoutMode: PtiloFeedLayoutMode.masonry,
                  densityOffset: widget.workspaceController?.densityOffset ?? 0,
                );
                return PtiloSliverMasonryGrid<_XPostData>(
                  key: ValueKey('x_waterfall_grid_${feed.name}'),
                  items: rows,
                  columnCount: columns,
                  mainAxisSpacing: spacing,
                  crossAxisSpacing: spacing,
                  itemBuilder: (itemCtx, row, _) =>
                      _buildWaterfallPostCard(itemCtx, s, row, pool: rows),
                );
              },
            ),
          ),
        SliverPadding(
          padding: EdgeInsets.fromLTRB(
            gap * 2,
            gap,
            gap * 2,
            gap * 2 + MediaQuery.paddingOf(context).bottom,
          ),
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
    if (_layoutMode == PtiloFeedLayoutMode.stream) {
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
          layoutMode: PtiloFeedLayoutMode.masonry,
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
                      _buildWaterfallPostCard(ctx, s, post, pool: posts),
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

    final retweeted = _isRetweeted(post);
    final bookmarked = _isBookmarked(post);
    final handle = post['authorHandle']?.toString();
    final isArticle = post['isArticle'] == true;
    final quoted = post['quotedPost'] is Map
        ? Map<String, Object?>.from(post['quotedPost'] as Map)
        : null;
    final birdwatch = post['birdwatchNote'] is Map
        ? Map<String, Object?>.from(post['birdwatchNote'] as Map)
        : null;
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;

    final extraWidgets = <Widget>[
      if (isArticle)
        Align(
          alignment: Alignment.centerLeft,
          child: ActionChip(
            visualDensity: VisualDensity.compact,
            materialTapTargetSize: MaterialTapTargetSize.shrinkWrap,
            avatar: const GlyphIcon(AppGlyphs.article, size: 15),
            label: const Text('阅读长文章'),
            onPressed: () => _openArticleReader(post),
          ),
        ),
      if (quoted != null)
        InkWell(
          borderRadius: BorderRadius.circular(12),
          onTap: () => _openPostDetail(
            quoted['id']?.toString() ?? '',
            initialPost: quoted,
          ),
          child: Container(
            padding: const EdgeInsets.all(10),
            decoration: BoxDecoration(
              color: scheme.surfaceContainerHigh,
              borderRadius: BorderRadius.circular(12),
              border: Border.all(
                color: scheme.outlineVariant.withValues(alpha: 0.45),
              ),
            ),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  '引用 · ${quoted['authorName'] ?? '@${quoted['authorHandle'] ?? ''}'}',
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: tt.labelSmall?.copyWith(color: scheme.primary),
                ),
                const SizedBox(height: 2),
                Text(
                  quoted['text']?.toString() ?? '',
                  maxLines: 3,
                  overflow: TextOverflow.ellipsis,
                  style: tt.bodySmall,
                ),
              ],
            ),
          ),
        ),
      if (birdwatch != null)
        Container(
          padding: const EdgeInsets.all(10),
          decoration: BoxDecoration(
            color: scheme.tertiaryContainer.withValues(alpha: 0.4),
            borderRadius: BorderRadius.circular(12),
          ),
          child: Text(
            '${birdwatch['title'] ?? '社区注释'}：${birdwatch['subtitle'] ?? ''}',
            style: tt.bodySmall?.copyWith(
              color: scheme.onTertiaryContainer,
            ),
          ),
        ),
    ];

    return PtiloSocialIllustPost(
      key: ValueKey('x_social_post_$id'),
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
      extraContent: extraWidgets.isEmpty
          ? null
          : Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              mainAxisSize: MainAxisSize.min,
              spacing: 6,
              children: extraWidgets,
            ),
      retweeted: retweeted,
      xBookmarked: bookmarked,
      actionsEnabled: _canInteract && id.isNotEmpty,
      onReply: id.isEmpty ? null : () => _openCompose(replyToPost: post),
      onRetweet: id.isEmpty
          ? null
          : () => unawaited(
              _performAction(
                retweeted ? PtiloXAction.unretweet : PtiloXAction.retweet,
                id,
              ),
            ),
      onQuote: id.isEmpty ? null : () => _openCompose(quotePost: post),
      onToggleXBookmark: id.isEmpty
          ? null
          : () => unawaited(
              _performAction(
                bookmarked ? PtiloXAction.unbookmark : PtiloXAction.bookmark,
                id,
              ),
            ),
      onOpenConversation: id.isEmpty
          ? null
          : () => _openPostDetail(id, initialPost: post),
      onOpenArticle: isArticle ? () => _openArticleReader(post) : null,
      onOpenDetail: () => _openWork(post, initialPage: 0, pool: pool),
      onOpenPage: (idx) => _openWork(post, initialPage: idx, pool: pool),
      onToggleBookmark: () => _toggleLikeOptimistic(post),
      onOpenArtist: () {
        if (authorId.isEmpty && (handle == null || handle.isEmpty)) return;
        _openUserProfile(userId: authorId, handle: handle);
      },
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
    final aspectMode =
        widget.workspaceController?.cardAspectMode ?? PtiloCardAspectMode.masonry;
    final ratio =
        computePtiloAspectRatioOrNull(
          width: artwork.width,
          height: artwork.height,
          mode: aspectMode,
        ) ??
        (artwork.hasKnownDimensions
            ? (artwork.width / artwork.height).clamp(0.62, 1.7)
            : 0.9);
    final cleanHandle = artwork.authorHandle.trim().replaceFirst(
      RegExp(r'^@+'),
      '',
    );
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
                      Expanded(
                        child: InkWell(
                          borderRadius: BorderRadius.circular(8),
                          onTap: () {
                            final authorId = post['authorId']?.toString() ?? '';
                            if (authorId.isEmpty && cleanHandle.isEmpty) return;
                            _openUserProfile(
                              userId: authorId,
                              handle: cleanHandle.isEmpty ? null : cleanHandle,
                            );
                          },
                          child: Padding(
                            padding: const EdgeInsets.symmetric(vertical: 2),
                            child: Row(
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
                              ],
                            ),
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
                            : () => _toggleLikeOptimistic(post),
                        icon: Icon(
                          liked
                              ? Icons.favorite_rounded
                              : Icons.favorite_border_rounded,
                          size: 16,
                          color: liked ? scheme.error : scheme.onSurfaceVariant,
                        ),
                      ),
                      if (id.isNotEmpty) ...[
                        const SizedBox(width: 2),
                        PtiloFlareActionWheelButton(
                          key: ValueKey('x_waterfall_wheel_$id'),
                          size: 28,
                          replyCount: artwork.replyCount,
                          repostCount: artwork.repostCount,
                          retweeted: _isRetweeted(post),
                          xBookmarked: _isBookmarked(post),
                          actionsEnabled: _canInteract,
                          includePrimaryActions: true,
                          onReply: () => _openCompose(replyToPost: post),
                          onRetweet: () => unawaited(
                            _performAction(
                              _isRetweeted(post)
                                  ? PtiloXAction.unretweet
                                  : PtiloXAction.retweet,
                              id,
                            ),
                          ),
                          onQuote: () => _openCompose(quotePost: post),
                          onToggleXBookmark: () => unawaited(
                            _performAction(
                              _isBookmarked(post)
                                  ? PtiloXAction.unbookmark
                                  : PtiloXAction.bookmark,
                              id,
                            ),
                          ),
                          onOpenConversation: () =>
                              _openPostDetail(id, initialPost: post),
                          onOpenArticle: post['isArticle'] == true
                              ? () => _openArticleReader(post)
                              : null,
                        ),
                      ],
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
