part of 'ptilo_social_post_card.dart';

class _SocialPostMedia extends StatefulWidget {
  const _SocialPostMedia({
    required this.artwork,
    this.adapter,
    required this.client,
    required this.sourcePrefix,
    required this.bookmarkCue,
    required this.bookmarked,
    required this.style,
    required this.info,
    required this.favoriteTags,
    required this.blockedTags,
    required this.showQuickDownload,
    required this.onOpenDetail,
    required this.onToggleBookmark,
    required this.onOpenArtist,
    this.onOpenPage,
    this.onQuickDownload,
  });

  final PtiloArtworkItem artwork;
  final PtiloFeedCardAdapter? adapter;
  final PtiloCoreClient? client;
  final String sourcePrefix;
  final BookmarkArtistCueStore bookmarkCue;
  final bool bookmarked;
  final PtiloCardInfoStyle style;
  final PtiloCardInformation info;
  final Set<String> favoriteTags;
  final Set<String> blockedTags;
  final bool showQuickDownload;
  final VoidCallback onOpenDetail;
  final ValueChanged<int>? onOpenPage;
  final VoidCallback onToggleBookmark;
  final VoidCallback onOpenArtist;
  final VoidCallback? onQuickDownload;

  @override
  State<_SocialPostMedia> createState() => _SocialPostMediaState();
}

class _SocialPostMediaState extends State<_SocialPostMedia> {
  bool _expanded = false;

  @override
  void didUpdateWidget(covariant _SocialPostMedia oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.artwork.id != widget.artwork.id && _expanded) {
      _expanded = false;
    }
  }

  void _openIndex(int index) {
    if (widget.onOpenPage != null) {
      widget.onOpenPage!(index);
    } else {
      widget.onOpenDetail();
    }
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final art = widget.artwork;
    final urls = art.cardCarouselUrls;
    final mediaRadius = _resolveCardCornerRadiusDp(context).clamp(8.0, 18.0);
    final socialDensityDp = _resolveSocialDensityDp(context);
    final singleImageMaxHeight = socialDensityDp * 0.92;
    final tiledImageHeight = (socialDensityDp * 0.42).clamp(136.0, 280.0);
    final ratio = _socialAspect(art);
    final multiMode = _resolveMultiImageLayoutMode(context).toUpperCase();

    Widget buildImageTile(String url, {required int index}) => Material(
      color: scheme.surfaceContainer,
      borderRadius: BorderRadius.circular(mediaRadius),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: () => _openIndex(index),
        child:
            widget.adapter?.preview(BoxFit.contain, null) ??
            PtiloAsyncImage(
              isThumbnail: true,
              url: url,
              client: widget.client,
              fit: BoxFit.contain,
              headers: art.mediaHeaders.isEmpty ? null : art.mediaHeaders,
              fallbackTopColor: art.topColor,
              fallbackBottomColor: art.bottomColor,
            ),
      ),
    );

    Widget mediaBody;
    if (urls.isEmpty && widget.adapter == null) {
      mediaBody = Container(
        height: 96,
        decoration: BoxDecoration(
          color: scheme.surfaceContainer,
          borderRadius: BorderRadius.circular(mediaRadius),
        ),
        alignment: Alignment.center,
        child: Text(
          '暂无预览',
          style: Theme.of(
            context,
          ).textTheme.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
        ),
      );
    } else if (urls.length <= 1) {
      mediaBody = LayoutBuilder(
        builder: (context, constraints) {
          final maxWidth = constraints.maxWidth.isFinite
              ? constraints.maxWidth
              : kPtiloSocialFeedMaxWidth;
          final imageWidth = math.min(maxWidth, singleImageMaxHeight * ratio);
          return Center(
            child: SizedBox(
              width: imageWidth,
              child: AspectRatio(
                aspectRatio: ratio,
                child: buildImageTile(urls.firstOrNull ?? '', index: 0),
              ),
            ),
          );
        },
      );
    } else if (multiMode == 'GRID') {
      final hasMore = urls.length > kPtiloSocialInitialGridImages;
      final visibleCount = _expanded
          ? urls.length
          : math.min(urls.length, kPtiloSocialInitialGridImages);
      final gridRatio = ratio.clamp(0.75, 1.55);
      final rows = <Widget>[];
      for (var i = 0; i < visibleCount; i += 2) {
        if (i > 0) rows.add(const SizedBox(height: 4));
        rows.add(
          Row(
            children: [
              Expanded(
                child: AspectRatio(
                  aspectRatio: gridRatio,
                  child: buildImageTile(urls[i], index: i),
                ),
              ),
              const SizedBox(width: 4),
              Expanded(
                child: i + 1 < visibleCount
                    ? AspectRatio(
                        aspectRatio: gridRatio,
                        child: buildImageTile(urls[i + 1], index: i + 1),
                      )
                    : const SizedBox.shrink(),
              ),
            ],
          ),
        );
      }
      mediaBody = Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        mainAxisSize: MainAxisSize.min,
        children: [
          ...rows,
          if (hasMore) ...[
            const SizedBox(height: 8),
            Center(
              child: FilledButton.tonal(
                key: ValueKey('social_grid_expand_${art.id}'),
                style: FilledButton.styleFrom(
                  minimumSize: const Size(0, 48),
                  shape: const StadiumBorder(),
                ),
                onPressed: () => setState(() => _expanded = !_expanded),
                child: Text(
                  _expanded
                      ? '收起图片'
                      : '展开其余 ${urls.length - kPtiloSocialInitialGridImages} 张',
                ),
              ),
            ),
          ],
        ],
      );
    } else {
      final tileWidth = (tiledImageHeight * ratio).clamp(112.0, 320.0);
      mediaBody = SizedBox(
        height: tiledImageHeight,
        child: ListView.separated(
          scrollDirection: Axis.horizontal,
          padding: const EdgeInsets.symmetric(horizontal: 2),
          itemCount: urls.length,
          separatorBuilder: (_, _) => const SizedBox(width: 6),
          itemBuilder: (context, index) => SizedBox(
            width: tileWidth,
            height: tiledImageHeight,
            child: buildImageTile(urls[index], index: index),
          ),
        ),
      );
    }

    final cornerFollow = widget.info.showBadges && widget.info.followCheck &&
        (widget.style == PtiloCardInfoStyle.minimal ||
          (!widget.info.showAuthor && !widget.info.showAuthorAvatar)) &&
        PtiloFeedArtistScope.statusOf(context, art).state == ArtistRelationshipState.followed;
    const mark = Positioned(top: 8, right: 8, child: PtiloFollowMark());
    if (widget.style == PtiloCardInfoStyle.below) {
      if (cornerFollow || (widget.info.showBadges && art.isAnimatedGif)) {
        return Stack(
          children: [
            mediaBody,
            if (cornerFollow) mark,
            if (art.isAnimatedGif) Positioned(
              top: 8,
              left: 8,
              child: IgnorePointer(
                child: _SocialMiniBadge(
                  key: ValueKey('ptilo_social_media_gif_badge_${art.id}'),
                  icon: const GlyphIcon(
                    AppGlyphs.play,
                    size: 11,
                    color: Colors.white,
                  ),
                  label: 'GIF',
                  background: Colors.black.withValues(alpha: 0.72),
                  foreground: Colors.white,
                ),
              ),
            ),
          ],
        );
      }
      return mediaBody;
    }

    // OVERLAY / MINIMAL 样式下在图片上方叠加简洁徽标与底部操作
    return Stack(
      children: [
        mediaBody,
        if (cornerFollow) mark,
        if (widget.info.showBadges)
          Positioned(
            top: 8,
            left: 8,
            child: IgnorePointer(
              child: _SocialPostBadges(artwork: art, info: widget.info),
            ),
          ),
        if (widget.style == PtiloCardInfoStyle.overlay)
          Positioned(
            left: 0,
            right: 0,
            bottom: 0,
            child: Container(
              padding: const EdgeInsets.fromLTRB(10, 20, 10, 8),
              decoration: BoxDecoration(
                borderRadius: BorderRadius.vertical(
                  bottom: Radius.circular(mediaRadius),
                ),
                gradient: const LinearGradient(
                  begin: Alignment.topCenter,
                  end: Alignment.bottomCenter,
                  colors: [Colors.transparent, Color(0xCC0A0D09)],
                ),
              ),
              child: Row(
                crossAxisAlignment: CrossAxisAlignment.end,
                children: [
                  Expanded(
                    child: Builder(
                      builder: (context) {
                        final overlayTags = widget.info.showTags
                            ? classifyAndSortCardTags(
                                tags: art.tags,
                                favoriteTags: widget.favoriteTags,
                                blockedTags: widget.blockedTags,
                                favoritesOnly:
                                    widget.info.showFavoriteTagsOnly,
                              )
                            : const <ClassifiedCardTag>[];
                        return Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            if (widget.info.shouldShowTitleForArtwork(art))
                              PtiloTranslatedText(
                                art.title,
                                kind: PtiloTranslationContext.title, siteId: art.sourceId,
                                knownTranslation: art.translatedTitle,
                                maxLines: 2,
                                overflow: TextOverflow.ellipsis,
                                style: const TextStyle(
                                  color: Colors.white,
                                  fontWeight: FontWeight.w700,
                                  fontSize: 13,
                                ),
                              ),
                            if (overlayTags.isNotEmpty) ...[
                              const SizedBox(height: 4),
                              Wrap(
                                spacing: 4,
                                runSpacing: 3,
                                children: [
                                  for (final tag in overlayTags.take(
                                    widget.info.maxVisibleTags,
                                  ))
                                    Container(
                                      padding: const EdgeInsets.symmetric(
                                        horizontal: 5,
                                        vertical: 1.5,
                                      ),
                                      decoration: BoxDecoration(
                                        color:
                                            tag.kind ==
                                                TagHighlightKind.favorite
                                            ? scheme.primaryContainer
                                                  .withValues(alpha: 0.85)
                                            : tag.kind ==
                                                  TagHighlightKind.blocked
                                            ? scheme.errorContainer.withValues(
                                                alpha: 0.85,
                                              )
                                            : Colors.black.withValues(
                                                alpha: 0.45,
                                              ),
                                        borderRadius: BorderRadius.circular(5),
                                      ),
                                      child: PtiloTranslatedText(
                                        tag.name,
                                        prefix: '#', separator: ' / ',
                                        kind: PtiloTranslationContext.tag, siteId: art.sourceId,
                                        knownTranslation: art.tagTranslations[tag.name],
                                        maxLines: 1, overflow: TextOverflow.ellipsis,
                                        style: TextStyle(
                                          color:
                                              tag.kind ==
                                                  TagHighlightKind.favorite
                                              ? scheme.onPrimaryContainer
                                              : tag.kind ==
                                                    TagHighlightKind.blocked
                                              ? scheme.onErrorContainer
                                              : Colors.white70,
                                          fontSize: 9.5,
                                          fontWeight:
                                              tag.kind ==
                                                  TagHighlightKind.normal
                                              ? FontWeight.w500
                                              : FontWeight.w700,
                                        ),
                                      ),
                                    ),
                                ],
                              ),
                            ],
                            const SizedBox(height: 2),
                            Text(
                              '收藏 ${formatPtiloCompactCount(art.bookmarkCount)} · ${art.pageCount} 张',
                              style: const TextStyle(
                                color: Colors.white70,
                                fontSize: 11,
                              ),
                            ),
                          ],
                        );
                      },
                    ),
                  ),
                  BookmarkArtistAnchor(
                    store: widget.bookmarkCue,
                    sourceKey: '${widget.sourcePrefix}:${art.id}',
                    workId: art.id,
                    artistName: art.artistName,
                    bookmarked: widget.bookmarked,
                    onToggleBookmark: widget.onToggleBookmark,
                    onOpenArtist: widget.onOpenArtist,
                    compact: true,
                  ),
                ],
              ),
            ),
          )
        else
          Positioned(
            right: 8,
            bottom: 8,
            child: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                if (widget.showQuickDownload && widget.onQuickDownload != null)
                  Padding(
                    padding: const EdgeInsets.only(right: 6),
                    child: IconButton(
                      style: IconButton.styleFrom(
                        backgroundColor: Colors.black.withValues(alpha: 0.56),
                        foregroundColor: Colors.white,
                        fixedSize: const Size.square(30),
                        padding: EdgeInsets.zero,
                      ),
                      onPressed: widget.onQuickDownload,
                      icon: const GlyphIcon(AppGlyphs.download, size: 16),
                    ),
                  ),
                BookmarkArtistAnchor(
                  store: widget.bookmarkCue,
                  sourceKey: '${widget.sourcePrefix}:${art.id}',
                  workId: art.id,
                  artistName: art.artistName,
                  bookmarked: widget.bookmarked,
                  onToggleBookmark: widget.onToggleBookmark,
                  onOpenArtist: widget.onOpenArtist,
                  compact: true,
                ),
              ],
            ),
          ),
      ],
    );
  }
}

class _SocialPostCaptionBelow extends StatelessWidget {
  const _SocialPostCaptionBelow({
    required this.artwork,
    required this.info,
    required this.favoriteTags,
    required this.blockedTags,
    required this.compact,
    this.onToggleFavoriteTag,
    this.onToggleMuteTag,
    this.onSearchTagFromMenu,
  });

  final PtiloArtworkItem artwork;
  final PtiloCardInformation info;
  final Set<String> favoriteTags;
  final Set<String> blockedTags;
  final bool compact;
  final ValueChanged<String>? onToggleFavoriteTag;
  final ValueChanged<String>? onToggleMuteTag;
  final ValueChanged<String>? onSearchTagFromMenu;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final classifiedTags = info.showTags
        ? classifyAndSortCardTags(
            tags: artwork.tags,
            favoriteTags: favoriteTags,
            blockedTags: blockedTags,
            favoritesOnly: info.showFavoriteTagsOnly,
          )
        : const <ClassifiedCardTag>[];

    final showCardTitle = info.shouldShowTitleForArtwork(artwork);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      mainAxisSize: MainAxisSize.min,
      children: [
        if (showCardTitle)
          PtiloTranslatedText(
            artwork.title,
            kind: PtiloTranslationContext.title, siteId: artwork.sourceId,
            knownTranslation: artwork.translatedTitle,
            maxLines: compact ? 2 : 3,
            overflow: TextOverflow.ellipsis,
            style:
                (compact
                        ? theme.textTheme.titleSmall
                        : theme.textTheme.titleMedium)
                    ?.copyWith(fontWeight: FontWeight.w700),
          ),
        if (classifiedTags.isNotEmpty) ...[
          if (showCardTitle) const SizedBox(height: 6),
          Wrap(
            spacing: 4,
            runSpacing: 4,
            children: [
              for (final tag in classifiedTags.take(
                compact ? math.min(info.maxVisibleTags, 4) : info.maxVisibleTags,
              ))
                PtiloTagMenuRegion(
                  tag: tag.name,
                  isFavorite: tag.kind == TagHighlightKind.favorite,
                  isMuted: tag.kind == TagHighlightKind.blocked,
                  openMenuOnTap: true,
                  onToggleFavorite: onToggleFavoriteTag == null
                      ? null
                      : () => onToggleFavoriteTag!(tag.name),
                  onToggleMute: onToggleMuteTag == null
                      ? null
                      : () => onToggleMuteTag!(tag.name),
                  onSearchTagFromMenu: onSearchTagFromMenu,
                  child: PtiloTagPill(tag: tag, sourceId: artwork.sourceId, knownTranslation: artwork.tagTranslations[tag.name]),
                ),
            ],
          ),
        ],
      ],
    );
  }
}

class _SocialPostFooter extends StatelessWidget {
  const _SocialPostFooter({
    required this.artwork,
    required this.sourcePrefix,
    required this.bookmarkCue,
    required this.bookmarked,
    required this.info,
    required this.compact,
    required this.showQuickDownload,
    required this.onToggleBookmark,
    required this.onOpenArtist,
    this.onQuickDownload,
  });

  final PtiloArtworkItem artwork;
  final String sourcePrefix;
  final BookmarkArtistCueStore bookmarkCue;
  final bool bookmarked;
  final PtiloCardInformation info;
  final bool compact;
  final bool showQuickDownload;
  final VoidCallback onToggleBookmark;
  final VoidCallback onOpenArtist;
  final VoidCallback? onQuickDownload;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;
    final statsParts = <String>[
      if (info.showBookmarks)
        '收藏 ${formatPtiloCompactCount(artwork.bookmarkCount)}',
      if (!compact && artwork.totalViews > 0)
        '浏览 ${formatPtiloCompactCount(artwork.totalViews)}',
      if (info.showPageBadge)
        '${math.max(artwork.pageCount, artwork.resolvedMediaUrls.length)} 张',
    ];

    final metadata = Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      mainAxisSize: MainAxisSize.min,
      children: [
        if (info.showBadges) _SocialPostBadges(artwork: artwork, info: info),
        if (statsParts.isNotEmpty)
          Text(
            statsParts.join(' · '),
            maxLines: compact ? 2 : 1,
            overflow: TextOverflow.ellipsis,
            style: theme.textTheme.bodySmall?.copyWith(
              color: scheme.onSurfaceVariant,
            ),
          ),
      ],
    );

    final actions = Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        if (showQuickDownload && onQuickDownload != null) ...[
          IconButton.filledTonal(
            style: IconButton.styleFrom(
              fixedSize: const Size.square(48),
              backgroundColor: scheme.surfaceContainerHigh,
              foregroundColor: scheme.onSurfaceVariant,
            ),
            tooltip: '快捷下载',
            onPressed: onQuickDownload,
            icon: const GlyphIcon(AppGlyphs.download, size: 20),
          ),
          const SizedBox(width: 6),
        ],
        IconButton.filledTonal(
          style: IconButton.styleFrom(
            fixedSize: const Size.square(48),
            backgroundColor: bookmarked
                ? scheme.tertiaryContainer
                : scheme.surfaceContainerHighest,
            foregroundColor: bookmarked
                ? scheme.onTertiaryContainer
                : scheme.onSurfaceVariant,
          ),
          tooltip: bookmarked ? '取消收藏' : '收藏',
          onPressed: onToggleBookmark,
          icon: VenireAutoGlyphIcon.fromIconData(bookmarked
                ? Icons.favorite_rounded
                : Icons.favorite_border_rounded, size: 20),
        ),
      ],
    );

    return LayoutBuilder(
      builder: (context, constraints) {
        final narrowThreshold = showQuickDownload ? 182.0 : 130.0;
        if (constraints.maxWidth < narrowThreshold) {
          return Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            mainAxisSize: MainAxisSize.min,
            children: [
              metadata,
              const SizedBox(height: 6),
              Align(alignment: Alignment.centerRight, child: actions),
            ],
          );
        }
        return Row(
          crossAxisAlignment: CrossAxisAlignment.center,
          children: [
            Expanded(child: metadata),
            const SizedBox(width: 8),
            actions,
          ],
        );
      },
    );
  }
}

class _SocialPostBadges extends StatelessWidget {
  const _SocialPostBadges({required this.artwork, required this.info});

  final PtiloArtworkItem artwork;
  final PtiloCardInformation info;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final badges = <Widget>[
      if (artwork.isR18 && info.showR18Badge)
        _SocialMiniBadge(
          label: 'R-18',
          background: scheme.errorContainer,
          foreground: scheme.onErrorContainer,
        ),
      if (artwork.isAi && info.showAiBadge)
        _SocialMiniBadge(
          label: 'AI',
          background: scheme.tertiaryContainer,
          foreground: scheme.onTertiaryContainer,
        ),
      if (artwork.isAnimatedGif)
        _SocialMiniBadge(
          key: ValueKey('ptilo_social_gif_badge_${artwork.id}'),
          icon: GlyphIcon(
            AppGlyphs.play,
            size: 11,
            color: scheme.onSecondaryContainer,
          ),
          label: 'GIF',
          background: scheme.secondaryContainer,
          foreground: scheme.onSecondaryContainer,
        ),
    ];
    if (badges.isEmpty) return const SizedBox.shrink();
    return Padding(
      padding: const EdgeInsets.only(bottom: 3),
      child: Wrap(spacing: 4, runSpacing: 4, children: badges),
    );
  }
}

class _SocialMiniBadge extends StatelessWidget {
  const _SocialMiniBadge({
    super.key,
    required this.label,
    required this.background,
    required this.foreground,
    this.icon,
  });

  final String label;
  final Color background;
  final Color foreground;
  final Widget? icon;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 7, vertical: 2),
      decoration: ShapeDecoration(
        color: background,
        shape: const StadiumBorder(),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          if (icon != null) ...[icon!, const SizedBox(width: 3)],
          Text(
            label,
            style: Theme.of(context).textTheme.labelSmall?.copyWith(
              color: foreground,
              fontWeight: FontWeight.w700,
            ),
          ),
        ],
      ),
    );
  }
}
