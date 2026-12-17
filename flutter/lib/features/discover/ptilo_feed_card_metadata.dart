part of 'ptilo_feed_cards.dart';

extension _PtiloArtworkCardMetadata on _PtiloOverlayArtworkCardState {
  Widget _buildMetaContent(
    BuildContext context,
    PtiloCardInformation info,
    List<ClassifiedCardTag> classifiedTags, {
    required bool onDarkOverlay,
    bool compact = false,
    bool narrowCard = false,
    PtiloOverlayBudget? budget,
  }) {
    final art = widget.artwork;
    final isPreviewing = VenireSettingAnchor.isPreviewing(context);
    final showTags =
        (budget?.showTags ?? info.showTags) && classifiedTags.isNotEmpty;
    final tags = _buildCardTags(
      context,
      info,
      classifiedTags,
      onDarkOverlay: onDarkOverlay,
      compact: compact,
    );

    final labels = Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      mainAxisSize: MainAxisSize.min,
      children: [
        if (info.showTitle || isPreviewing)
          VenireSettingAnchor(
            id: 'title',
            child: info.showTitle
                ? _buildCardTitle(
                    context,
                    info,
                    onDarkOverlay: onDarkOverlay,
                    maxLines: budget?.titleMaxLines,
                  )
                : _PreviewHiddenAnchorSlot(
                    label: t.ptilo.show_artwork_title,
                    onDark: onDarkOverlay,
                  ),
          ),
        if (showTags || isPreviewing) ...[
          if (info.showTitle || isPreviewing) SizedBox(height: compact ? 3 : 5),
          VenireSettingAnchor(
            id: 'tags',
            child: showTags
                ? tags
                : _PreviewHiddenAnchorSlot(
                    label: '#Tags',
                    onDark: onDarkOverlay,
                  ),
          ),
        ],
      ],
    );
    // 画师身份行在窄卡上会被右侧快捷操作挤到 50dp 左右，收藏数必须按可用宽度
    // 自适应隐藏，否则 Row 会直接溢出（旧版纵向堆叠时被 48dp 按钮高度掩盖）。
    final identityRow = LayoutBuilder(
      builder: (context, constraints) {
        final showBookmarkCount =
            info.showBookmarks && constraints.maxWidth >= 96;
        return Row(
          children: [
            if (info.showAuthor || info.showAuthorAvatar || isPreviewing)
              Flexible(
                child: VenireSettingAnchor(
                  id: 'author',
                  child: (info.showAuthor || info.showAuthorAvatar)
                      ? _buildCardAuthor(info, onDarkOverlay: onDarkOverlay)
                      : _PreviewHiddenAnchorSlot(
                          label: t.ptilo.show_artist_name,
                          onDark: onDarkOverlay,
                        ),
                ),
              ),
            if (showBookmarkCount) ...[
              const SizedBox(width: 4),
              Flexible(child: _buildCardBookmarkCount(info)),
            ],
          ],
        );
      },
    );

    // 浮层模式下快捷操作按 CMP `PtiloCardQuickActions` 收敛到 32dp，
    // 对齐 `PtiloExpressiveBookmarkButton(size = 32.dp, iconSize = 16.dp)`。
    final showQuickDlButton =
        (widget.showQuickDownload || info.showQuickDownload) &&
        widget.onQuickDownload != null &&
        !narrowCard;
    final reactionStore = PtiloReactionScope.maybeOf(context);
    final reactionKey = PtiloReactionStore.artworkSubjectKey(art);
    final actions = Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        if (showQuickDlButton || isPreviewing)
          VenireSettingAnchor(
            id: 'quick_dl',
            child: showQuickDlButton
                ? _buildCardQuickDownload(context, onDarkOverlay: onDarkOverlay)
                : _PreviewHiddenAnchorSlot(
                    showDownloadIcon: true,
                    onDark: onDarkOverlay,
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
          compact: onDarkOverlay,
          reactionHoldTimeout: reactionStore?.wheelConfig.longPressDelay,
          onReactionHoldStart: reactionStore == null || isPreviewing
              ? null
              : (anchorCtx, globalPos) => _reactionWheel.startHoldDrag(
                  anchorCtx,
                  globalPosition: globalPos,
                  store: reactionStore,
                  subject: PtiloReactionSubject.artwork,
                  subjectKey: reactionKey,
                  artwork: art,
                ),
          onReactionDragUpdate: reactionStore == null || isPreviewing
              ? null
              : (globalPos) => _reactionWheel.updateDrag(
                  globalPos,
                  config: reactionStore.wheelConfig,
                ),
          onReactionDragEnd: reactionStore == null || isPreviewing
              ? null
              : () => _reactionWheel.endDrag(
                  context: context,
                  store: reactionStore,
                  subject: PtiloReactionSubject.artwork,
                  subjectKey: reactionKey,
                  artwork: art,
                ),
          onReactionDragCancel: reactionStore == null || isPreviewing
              ? null
              : _reactionWheel.cancelDrag,
        ),
      ],
    );

    if (onDarkOverlay) {
      // 1:1 对齐 CMP `PtiloIllustMasonryCard` 的 OVERLAY 布局：标题 / 标签 /
      // 画师行在左列，快捷操作作为右列底部对齐的兄弟节点，不再纵向堆叠。
      // 短卡浮层预算（36–44dp）容不下默认 48dp 的 IconButton 高度，
      // 纵向堆叠必然触发 RenderFlex 溢出；横向并排后高度由 32dp 操作行封顶。
      return Row(
        crossAxisAlignment: CrossAxisAlignment.end,
        children: [
          Expanded(
            child: ClipRect(
              child: OverflowBox(
                alignment: Alignment.topLeft,
                maxHeight: double.infinity,
                fit: OverflowBoxFit.deferToChild,
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    labels,
                    if (info.showIdentityRow || isPreviewing) ...[
                      SizedBox(height: compact ? 2 : 3),
                      identityRow,
                    ],
                  ],
                ),
              ),
            ),
          ),
          const SizedBox(width: 4),
          actions,
        ],
      );
    }

    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      mainAxisSize: MainAxisSize.min,
      children: [
        labels,
        const SizedBox(height: 6),
        Row(
          children: [
            Expanded(child: identityRow),
            actions,
          ],
        ),
      ],
    );
  }

  Widget _buildCardTitle(
    BuildContext context,
    PtiloCardInformation info, {
    required bool onDarkOverlay,
    int? maxLines,
  }) {
    final titleColor = onDarkOverlay
        ? Colors.white
        : Theme.of(context).colorScheme.onSurface;
    final art = widget.artwork;
    return PtiloTranslatedText(
      art.title,
      kind: PtiloTranslationContext.title, siteId: art.sourceId,
      knownTranslation: art.translatedTitle,
      maxLines: widget.sourcePrefix == 'settings_preview' && art.title.contains('\n')
          ? 2
          : maxLines ?? info.titleMaxLines,
      overflow: TextOverflow.ellipsis,
      style: TextStyle(
        color: titleColor,
        fontSize: 12.5,
        fontWeight: FontWeight.w700,
        height: 1.25,
      ),
    );
  }

  Widget _buildCardAuthor(
    PtiloCardInformation info, {
    required bool onDarkOverlay,
  }) {
    final art = widget.artwork;
    return PtiloArtistIdentityRow(
      showName: info.showAuthor,
      showAvatar: info.showAuthorAvatar,
      authorName: art.artistName,
      status: PtiloFeedArtistScope.statusOf(context, art),
      translateName: true, authorSiteId: art.sourceId, translatedAuthor: art.translatedArtistName,
      followCheck: info.followCheck,
      followTint: info.followTint,
      avatarSize: 18,
      compact: true,
      onDarkOverlay: onDarkOverlay,
      onTap: widget.onOpenArtist,
    );
  }

  Widget _buildCardBookmarkCount(PtiloCardInformation info) {
    final art = widget.artwork;
    return Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        const GlyphIcon(
          AppGlyphs.heart,
          fill: 1.0,
          size: 10,
          color: Color(0xFFFF8A80),
        ),
        const SizedBox(width: 2),
        Flexible(
          child: Text(
            info.formatCount(art.bookmarkCount),
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: const TextStyle(
              color: Color(0xFFFF8A80),
              fontSize: 10,
              fontWeight: FontWeight.w600,
            ),
          ),
        ),
      ],
    );
  }

  Widget _buildCardQuickDownload(
    BuildContext context, {
    required bool onDarkOverlay,
  }) {
    final scheme = Theme.of(context).colorScheme;
    final actionSize = onDarkOverlay ? 32.0 : 26.0;
    return IconButton(
      padding: EdgeInsets.zero,
      constraints: BoxConstraints.tightFor(
        width: actionSize,
        height: actionSize,
      ),
      iconSize: onDarkOverlay ? 15 : 14,
      tooltip: t.ptilo.quick_download,
      color: onDarkOverlay ? Colors.white70 : scheme.onSurfaceVariant,
      onPressed: widget.onQuickDownload,
      icon: const GlyphIcon(AppGlyphs.download),
    );
  }

  Widget _buildCardTags(
    BuildContext context,
    PtiloCardInformation info,
    List<ClassifiedCardTag> classifiedTags, {
    required bool onDarkOverlay,
    bool compact = false,
  }) {
    final scheme = Theme.of(context).colorScheme;
    final tagBg = onDarkOverlay
        ? Colors.black.withValues(alpha: 0.45)
        : scheme.surfaceContainerHighest;
    final tagFg = onDarkOverlay ? Colors.white70 : scheme.onSurfaceVariant;
    final maxVisibleTags = compact ? 1 : info.maxVisibleTags;
    return Wrap(
      clipBehavior: onDarkOverlay ? Clip.hardEdge : Clip.none,
      spacing: 4,
      runSpacing: 3,
      children: [
        for (final tag in classifiedTags.take(maxVisibleTags))
          PtiloTagMenuRegion(
            tag: tag.name,
            isFavorite: tag.kind == TagHighlightKind.favorite,
            isMuted: tag.kind == TagHighlightKind.blocked,
            openMenuOnTap: true,
            onToggleFavorite: widget.onToggleFavoriteTag == null
                ? null
                : () => widget.onToggleFavoriteTag!(tag.name),
            onToggleMute: widget.onToggleMuteTag == null
                ? null
                : () => widget.onToggleMuteTag!(tag.name),
            onSearchTagFromMenu: widget.onSearchTagFromMenu,
            child: Container(
              padding: const EdgeInsets.symmetric(horizontal: 5, vertical: 1.5),
              decoration: BoxDecoration(
                color: tag.kind == TagHighlightKind.favorite
                    ? scheme.primaryContainer.withValues(alpha: 0.85)
                    : tag.kind == TagHighlightKind.blocked
                    ? scheme.errorContainer.withValues(alpha: 0.85)
                    : tagBg,
                borderRadius: BorderRadius.circular(5),
              ),
              child: PtiloTranslatedText(
                tag.name,
                prefix: '#', separator: ' / ',
                maxLines: 1, overflow: TextOverflow.ellipsis,
                kind: PtiloTranslationContext.tag, siteId: widget.artwork.sourceId,
                knownTranslation: widget.artwork.tagTranslations[tag.name],
                style: TextStyle(
                  color: tag.kind == TagHighlightKind.favorite
                      ? scheme.onPrimaryContainer
                      : tag.kind == TagHighlightKind.blocked
                      ? scheme.onErrorContainer
                      : tagFg,
                  fontSize: 9.5,
                  fontWeight: tag.kind == TagHighlightKind.normal
                      ? FontWeight.w500
                      : FontWeight.w700,
                ),
              ),
            ),
          ),
        if (classifiedTags.length > maxVisibleTags)
          Container(
            padding: const EdgeInsets.symmetric(horizontal: 5, vertical: 1.5),
            decoration: BoxDecoration(
              color: onDarkOverlay
                  ? Colors.white.withValues(alpha: 0.14)
                  : scheme.surfaceContainerHigh,
              borderRadius: BorderRadius.circular(999),
            ),
            child: Text(
              '+${classifiedTags.length - maxVisibleTags}',
              style: TextStyle(color: tagFg, fontSize: 9.5),
            ),
          ),
      ],
    );
  }

  Widget _buildCardBadges(
    BuildContext context,
    PtiloCardInformation cardInfo, {
    bool compact = false,
    bool useCarousel = false,
  }) {
    final scheme = Theme.of(context).colorScheme;
    final art = widget.artwork;
    final mediaUrls = art.resolvedMediaUrls;
    return Wrap(
      spacing: compact ? 3 : 4,
      runSpacing: 3,
      crossAxisAlignment: WrapCrossAlignment.center,
      children: [
        if (cardInfo.followCheck && (widget.infoStyle == PtiloCardInfoStyle.minimal ||
                (!cardInfo.showAuthor && !cardInfo.showAuthorAvatar)) &&
            PtiloFeedArtistScope.statusOf(context, art).state == ArtistRelationshipState.followed)
          const PtiloFollowMark(),
        if (widget.rankAction != null)
          widget.rankAction!
        else if (widget.rankBadge != null && cardInfo.showRankBadge)
          _CornerBadge(
            label: '#${widget.rankBadge}',
            background: scheme.primary,
            foreground: scheme.onPrimary,
          ),
        if (art.isAnimatedGif)
          _CornerBadge(
            key: ValueKey('ptilo_waterfall_gif_badge_${art.id}'),
            icon: const GlyphIcon(
              AppGlyphs.play,
              size: 11,
              color: Colors.white,
            ),
            label: 'GIF',
            background: Colors.black.withValues(alpha: 0.72),
            foreground: Colors.white,
          ),
        if ((art.pageCount > 1 || mediaUrls.length > 1) &&
            cardInfo.showPageBadge)
          _CornerBadge(
            label: useCarousel
                ? '${(_activePage + 1).clamp(1, mediaUrls.length)}/${mediaUrls.length}P'
                : '${art.pageCount > mediaUrls.length ? art.pageCount : mediaUrls.length}P',
            background: Colors.black.withValues(alpha: 0.62),
            foreground: Colors.white,
          ),
        if (art.seriesId != null)
          _CornerBadge(
            label: t.ptilo.series,
            background: scheme.secondaryContainer,
            foreground: scheme.onSecondaryContainer,
          ),
        if (art.isAi && cardInfo.showAiBadge)
          _CornerBadge(
            label: 'AI',
            background: scheme.tertiaryContainer,
            foreground: scheme.onTertiaryContainer,
          ),
        if (art.isR18 && cardInfo.showR18Badge)
          _CornerBadge(
            label: 'R-18',
            background: scheme.errorContainer,
            foreground: scheme.onErrorContainer,
          ),
        if (widget.metaBadge != null && widget.metaBadge!.isNotEmpty)
          _CornerBadge(
            label: widget.metaBadge!,
            background: scheme.secondaryContainer.withValues(alpha: 0.94),
            foreground: scheme.onSecondaryContainer,
          ),
      ],
    );
  }
}
