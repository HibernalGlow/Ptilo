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
    if (items.isEmpty) return const SizedBox.shrink();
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

/// M3 Expressive 发现页专属组件 1：「当前最热」非对称 Hero Bento（#1 大主视觉 + 右侧 #2/#3 叠层 + 融合入口胶囊）。
class _DiscoverHottestHeroBento extends StatelessWidget {
  const _DiscoverHottestHeroBento({
    required this.items,
    required this.controller,
    required this.onOpenDetail,
    required this.onOpenArtist,
    required this.onOpenFullRanking,
    this.badgeShape = M3EShapeKind.sunny,
  });

  final List<PtiloArtworkItem> items;
  final PtiloWorkspaceController controller;
  final ValueChanged<PtiloArtworkItem> onOpenDetail;
  final void Function(String artistId, String artistName) onOpenArtist;
  final VoidCallback onOpenFullRanking;
  final M3EShapeKind badgeShape;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final isLoading =
        controller.isBootstrapping || controller.loadingDiscoverShelves;
    if (items.isEmpty) {
      if (isLoading) {
        return _DiscoverHottestSkeleton(badgeShape: badgeShape);
      }
      return _DiscoverShelfPlaceholderCard(
        badgeShape: badgeShape,
        badgeColor: scheme.primary,
        onBadgeColor: scheme.onPrimary,
        badgeIcon: AppGlyphs.fire,
        title: t.ptilo.hottest_now,
        emptyMessage: '暂无当前最热作品',
        emptyHint: '请检查网络连接或账号状态后重试',
        containerColor: scheme.surfaceContainerLow,
        foregroundColor: scheme.onSurface,
        borderColor: scheme.outlineVariant.withValues(alpha: 0.45),
        onRetry: controller.refreshDiscoverShelves,
      );
    }
    if (items.length < 3) {
      return _DiscoverHorizontalShelfList(
        items: items,
        sourcePrefix: 'hot',
        controller: controller,
        onOpenDetail: onOpenDetail,
        onOpenArtist: onOpenArtist,
      );
    }

    return LayoutBuilder(
      builder: (context, constraints) {
        if (constraints.maxWidth < 280 || constraints.maxHeight < 180) {
          return _DiscoverHorizontalShelfList(
            items: items,
            sourcePrefix: 'hot',
            controller: controller,
            onOpenDetail: onOpenDetail,
            onOpenArtist: onOpenArtist,
          );
        }
        final hero = items[0];
        final second = items[1];
        final third = items[2];
        return Row(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Expanded(
              flex: 6,
              child: _DiscoverArtworkHeroTile(
                artwork: hero,
                controller: controller,
                radius: 26,
                onTap: () => onOpenDetail(hero),
                topLeftOverlay: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    M3EShapeContainer(
                      kind: badgeShape,
                      width: 34,
                      height: 34,
                      color: scheme.primary,
                      child: Center(
                        child: Text(
                          '#1',
                          style: textTheme.labelMedium?.copyWith(
                            color: scheme.onPrimary,
                            fontWeight: FontWeight.w900,
                          ),
                        ),
                      ),
                    ),
                    const SizedBox(width: 6),
                    Container(
                      padding: const EdgeInsets.symmetric(
                        horizontal: 10,
                        vertical: 5,
                      ),
                      decoration: ShapeDecoration(
                        color: Colors.black.withValues(alpha: 0.56),
                        shape: VenireShapes.pillShape,
                      ),
                      child: Text(
                        t.ptilo.hottest_now,
                        style: textTheme.labelSmall?.copyWith(
                          color: Colors.white,
                          fontWeight: FontWeight.w800,
                        ),
                      ),
                    ),
                  ],
                ),
                bottomTitle: hero.title,
                bottomSubtitle: hero.artistName,
              ),
            ),
            const SizedBox(width: 8),
            Expanded(
              flex: 4,
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  Expanded(
                    child: _DiscoverArtworkHeroTile(
                      artwork: second,
                      controller: controller,
                      radius: 20,
                      onTap: () => onOpenDetail(second),
                      topLeftOverlay: _RankPill(
                        label: '#2',
                        bg: scheme.secondaryContainer,
                        fg: scheme.onSecondaryContainer,
                      ),
                      bottomTitle: second.title,
                    ),
                  ),
                  const SizedBox(height: 8),
                  Expanded(
                    child: _DiscoverArtworkHeroTile(
                      artwork: third,
                      controller: controller,
                      radius: 20,
                      onTap: () => onOpenDetail(third),
                      topLeftOverlay: _RankPill(
                        label: '#3',
                        bg: scheme.tertiaryContainer,
                        fg: scheme.onTertiaryContainer,
                      ),
                      bottomTitle: third.title,
                    ),
                  ),
                  const SizedBox(height: 8),
                  Material(
                    color: scheme.primaryContainer,
                    shape: const StadiumBorder(),
                    clipBehavior: Clip.antiAlias,
                    child: InkWell(
                      onTap: onOpenFullRanking,
                      child: Padding(
                        padding: const EdgeInsets.symmetric(
                          horizontal: 12,
                          vertical: 8,
                        ),
                        child: Row(
                          mainAxisAlignment: MainAxisAlignment.center,
                          children: [
                            Text(
                              '热榜 ${items.length}+',
                              style: textTheme.labelMedium?.copyWith(
                                color: scheme.onPrimaryContainer,
                                fontWeight: FontWeight.w800,
                              ),
                            ),
                            const SizedBox(width: 4),
                            GlyphIcon(AppGlyphs.arrowForward, size: 15, color: scheme.onPrimaryContainer),
                          ],
                        ),
                      ),
                    ),
                  ),
                ],
              ),
            ),
          ],
        );
      },
    );
  }
}

/// M3 Expressive 发现页专属组件 2：「最新作品」左侧脉冲锚点 + 右侧流动作品条（零顶栏）。
class _DiscoverLatestPulseStrip extends StatelessWidget {
  const _DiscoverLatestPulseStrip({
    required this.items,
    required this.controller,
    required this.onOpenDetail,
    required this.onOpenArtist,
    required this.onOpenAllLatest,
    this.badgeShape = M3EShapeKind.softBurst,
  });

  final List<PtiloArtworkItem> items;
  final PtiloWorkspaceController controller;
  final ValueChanged<PtiloArtworkItem> onOpenDetail;
  final void Function(String artistId, String artistName) onOpenArtist;
  final VoidCallback onOpenAllLatest;
  final M3EShapeKind badgeShape;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    return Row(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        SizedBox(
          width: 86,
          child: InkWell(
            borderRadius: BorderRadius.circular(18),
            onTap: onOpenAllLatest,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              mainAxisAlignment: MainAxisAlignment.spaceBetween,
              children: [
                M3EShapeContainer(
                  kind: badgeShape,
                  width: 34,
                  height: 34,
                  color: scheme.tertiary,
                  child: Center(
                    child: GlyphIcon(AppGlyphs.bolt, size: 18, color: scheme.onTertiary),
                  ),
                ),
                Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      '${items.length}',
                      style: textTheme.headlineMedium?.copyWith(
                        fontWeight: FontWeight.w900,
                        letterSpacing: -1.2,
                        height: 0.96,
                        color: scheme.onTertiaryContainer,
                      ),
                    ),
                    const SizedBox(height: 2),
                    Text(
                      '最新投稿 →',
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: textTheme.labelSmall?.copyWith(
                        color: scheme.onTertiaryContainer.withValues(
                          alpha: 0.84,
                        ),
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                  ],
                ),
              ],
            ),
          ),
        ),
        const SizedBox(width: 10),
        Expanded(
          child: items.isEmpty
              ? Center(
                  child: Text(
                    '暂无最新作品',
                    style: textTheme.bodySmall?.copyWith(
                      color: scheme.onTertiaryContainer.withValues(alpha: 0.72),
                    ),
                  ),
                )
              : _DiscoverHorizontalShelfList(
                  items: items,
                  sourcePrefix: 'newest',
                  controller: controller,
                  onOpenDetail: onOpenDetail,
                  onOpenArtist: onOpenArtist,
                ),
        ),
      ],
    );
  }
}

/// M3 Expressive 发现页专属组件 3：「本月精选」杂志画廊岛（内嵌 M3E 花瓣徽标 + 非对称精选陈列）。
class _DiscoverMonthlyCuratedBento extends StatelessWidget {
  const _DiscoverMonthlyCuratedBento({
    required this.items,
    required this.controller,
    required this.onOpenDetail,
    required this.onOpenArtist,
    required this.onOpenFullMonthly,
    this.badgeShape = M3EShapeKind.flower,
  });

  final List<PtiloArtworkItem> items;
  final PtiloWorkspaceController controller;
  final ValueChanged<PtiloArtworkItem> onOpenDetail;
  final void Function(String artistId, String artistName) onOpenArtist;
  final VoidCallback onOpenFullMonthly;
  final M3EShapeKind badgeShape;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final isLoading =
        controller.isBootstrapping || controller.loadingDiscoverShelves;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Row(
          children: [
            M3EShapeContainer(
              kind: badgeShape,
              width: 30,
              height: 30,
              color: scheme.secondary,
              child: Center(
                child: GlyphIcon(AppGlyphs.sparkle, fill: 1.0, size: 16, color: scheme.onSecondary),
              ),
            ),
            const SizedBox(width: 8),
            Expanded(
              child: Text(
                t.ptilo.most_bookmarked_this_month,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: textTheme.titleMedium?.copyWith(
                  fontWeight: FontWeight.w900,
                  letterSpacing: -0.3,
                  color: scheme.onSecondaryContainer,
                ),
              ),
            ),
            Material(
              color: scheme.surface.withValues(alpha: 0.78),
              shape: const StadiumBorder(),
              clipBehavior: Clip.antiAlias,
              child: InkWell(
                onTap: items.isEmpty && !isLoading
                    ? controller.refreshDiscoverShelves
                    : onOpenFullMonthly,
                child: Padding(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 10,
                    vertical: 4,
                  ),
                  child: Row(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      Text(
                        items.isEmpty && isLoading
                            ? '加载中…'
                            : '${items.length} 佳作',
                        style: textTheme.labelSmall?.copyWith(
                          color: scheme.onSecondaryContainer,
                          fontWeight: FontWeight.w800,
                        ),
                      ),
                      const SizedBox(width: 2),
                      GlyphIcon(
                        items.isEmpty && !isLoading
                            ? AppGlyphs.refresh
                            : AppGlyphs.chevronForward,
                        size: 15,
                        color: scheme.onSecondaryContainer,
                      ),
                    ],
                  ),
                ),
              ),
            ),
          ],
        ),
        const SizedBox(height: 10),
        Expanded(
          child: items.isEmpty
              ? (isLoading
                    ? const _DiscoverMonthlySkeleton()
                    : _DiscoverInlineEmptyBody(
                        icon: AppGlyphs.sparkle,
                        message: '暂无本月收藏精选',
                        hint: '刷新后将同步 Pixiv 月榜佳作',
                        foregroundColor: scheme.onSecondaryContainer,
                        onRetry: controller.refreshDiscoverShelves,
                      ))
              : items.length >= 3
              ? Row(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    Expanded(
                      flex: 5,
                      child: _DiscoverArtworkHeroTile(
                        artwork: items[0],
                        controller: controller,
                        radius: 22,
                        onTap: () => onOpenDetail(items[0]),
                        topLeftOverlay: _RankPill(
                          label: '♥ ${items[0].bookmarkCount}',
                          bg: scheme.secondary,
                          fg: scheme.onSecondary,
                        ),
                        bottomTitle: items[0].title,
                        bottomSubtitle: items[0].artistName,
                      ),
                    ),
                    const SizedBox(width: 8),
                    Expanded(
                      flex: 5,
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          Expanded(
                            child: _DiscoverArtworkHeroTile(
                              artwork: items[1],
                              controller: controller,
                              radius: 18,
                              onTap: () => onOpenDetail(items[1]),
                              topLeftOverlay: _RankPill(
                                label: '♥ ${items[1].bookmarkCount}',
                                bg: Colors.black.withValues(alpha: 0.56),
                                fg: Colors.white,
                              ),
                              bottomTitle: items[1].title,
                            ),
                          ),
                          const SizedBox(height: 8),
                          Expanded(
                            child: _DiscoverArtworkHeroTile(
                              artwork: items[2],
                              controller: controller,
                              radius: 18,
                              onTap: () => onOpenDetail(items[2]),
                              topLeftOverlay: _RankPill(
                                label: '♥ ${items[2].bookmarkCount}',
                                bg: Colors.black.withValues(alpha: 0.56),
                                fg: Colors.white,
                              ),
                              bottomTitle: items[2].title,
                            ),
                          ),
                        ],
                      ),
                    ),
                  ],
                )
              : _DiscoverHorizontalShelfList(
                  items: items,
                  sourcePrefix: 'monthly',
                  controller: controller,
                  onOpenDetail: onOpenDetail,
                  onOpenArtist: onOpenArtist,
                ),
        ),
      ],
    );
  }
}

class _RankPill extends StatelessWidget {
  const _RankPill({required this.label, required this.bg, required this.fg});

  final String label;
  final Color bg;
  final Color fg;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
      decoration: ShapeDecoration(color: bg, shape: VenireShapes.pillShape),
      child: Text(
        label,
        style: Theme.of(context).textTheme.labelSmall?.copyWith(
          color: fg,
          fontWeight: FontWeight.w800,
          fontSize: 10,
        ),
      ),
    );
  }
}

class _DiscoverArtworkHeroTile extends StatelessWidget {
  const _DiscoverArtworkHeroTile({
    required this.artwork,
    required this.controller,
    required this.radius,
    required this.onTap,
    this.topLeftOverlay,
    this.bottomTitle,
    this.bottomSubtitle,
  });

  final PtiloArtworkItem artwork;
  final PtiloWorkspaceController controller;
  final double radius;
  final VoidCallback onTap;
  final Widget? topLeftOverlay;
  final String? bottomTitle;
  final String? bottomSubtitle;

  @override
  Widget build(BuildContext context) {
    return ClipRRect(
      borderRadius: BorderRadius.circular(radius),
      child: Material(
        type: MaterialType.transparency,
        child: InkWell(
          onTap: onTap,
          child: Stack(
            fit: StackFit.expand,
            children: [
              PtiloAsyncImage(
                url: artwork.cardThumbnailUrl,
                client: controller.client,
                fit: BoxFit.cover,
                isThumbnail: true,
                headers: artwork.mediaHeaders.isEmpty
                    ? null
                    : artwork.mediaHeaders,
                fallbackTopColor: artwork.topColor,
                fallbackBottomColor: artwork.bottomColor,
              ),
              if (topLeftOverlay != null)
                Positioned(top: 8, left: 8, child: topLeftOverlay!),
              if (bottomTitle != null)
                Align(
                  alignment: Alignment.bottomCenter,
                  child: Container(
                    width: double.infinity,
                    padding: const EdgeInsets.fromLTRB(10, 18, 10, 8),
                    decoration: BoxDecoration(
                      gradient: LinearGradient(
                        begin: Alignment.topCenter,
                        end: Alignment.bottomCenter,
                        colors: [
                          Colors.transparent,
                          Colors.black.withValues(alpha: 0.76),
                        ],
                      ),
                    ),
                    child: Column(
                      mainAxisSize: MainAxisSize.min,
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          bottomTitle!,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: const TextStyle(
                            color: Colors.white,
                            fontSize: 12,
                            fontWeight: FontWeight.w800,
                          ),
                        ),
                        if (bottomSubtitle != null)
                          Text(
                            bottomSubtitle!,
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: TextStyle(
                              color: Colors.white.withValues(alpha: 0.8),
                              fontSize: 10,
                              fontWeight: FontWeight.w600,
                            ),
                          ),
                      ],
                    ),
                  ),
                ),
            ],
          ),
        ),
      ),
    );
  }
}

class _DiscoverHottestSkeleton extends StatelessWidget {
  const _DiscoverHottestSkeleton({required this.badgeShape});

  final M3EShapeKind badgeShape;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    return Row(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Expanded(
          flex: 6,
          child: Stack(
            fit: StackFit.expand,
            children: [
              const VenireSkeletonBox(
                height: double.infinity,
                borderRadius: BorderRadius.all(Radius.circular(26)),
              ),
              Positioned(
                top: 10,
                left: 10,
                child: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    M3EShapeContainer(
                      kind: badgeShape,
                      width: 34,
                      height: 34,
                      color: scheme.primary,
                      child: Center(
                        child: Text(
                          '#1',
                          style: textTheme.labelMedium?.copyWith(
                            color: scheme.onPrimary,
                            fontWeight: FontWeight.w900,
                          ),
                        ),
                      ),
                    ),
                    const SizedBox(width: 6),
                    Container(
                      padding: const EdgeInsets.symmetric(
                        horizontal: 10,
                        vertical: 5,
                      ),
                      decoration: ShapeDecoration(
                        color: scheme.surface.withValues(alpha: 0.72),
                        shape: VenireShapes.pillShape,
                      ),
                      child: Text(
                        t.ptilo.hottest_now,
                        style: textTheme.labelSmall?.copyWith(
                          color: scheme.onSurface,
                          fontWeight: FontWeight.w800,
                        ),
                      ),
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),
        const SizedBox(width: 8),
        Expanded(
          flex: 4,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: const [
              Expanded(
                child: VenireSkeletonBox(
                  height: double.infinity,
                  borderRadius: BorderRadius.all(Radius.circular(20)),
                ),
              ),
              SizedBox(height: 8),
              Expanded(
                child: VenireSkeletonBox(
                  height: double.infinity,
                  borderRadius: BorderRadius.all(Radius.circular(20)),
                ),
              ),
              SizedBox(height: 8),
              VenireSkeletonBox(
                height: 34,
                borderRadius: BorderRadius.all(Radius.circular(999)),
              ),
            ],
          ),
        ),
      ],
    );
  }
}

class _DiscoverMonthlySkeleton extends StatelessWidget {
  const _DiscoverMonthlySkeleton();

  @override
  Widget build(BuildContext context) {
    return Row(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        const Expanded(
          flex: 5,
          child: VenireSkeletonBox(
            height: double.infinity,
            borderRadius: BorderRadius.all(Radius.circular(22)),
          ),
        ),
        const SizedBox(width: 8),
        Expanded(
          flex: 5,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: const [
              Expanded(
                child: VenireSkeletonBox(
                  height: double.infinity,
                  borderRadius: BorderRadius.all(Radius.circular(18)),
                ),
              ),
              SizedBox(height: 8),
              Expanded(
                child: VenireSkeletonBox(
                  height: double.infinity,
                  borderRadius: BorderRadius.all(Radius.circular(18)),
                ),
              ),
            ],
          ),
        ),
      ],
    );
  }
}

class _DiscoverShelfPlaceholderCard extends StatelessWidget {
  const _DiscoverShelfPlaceholderCard({
    required this.badgeShape,
    required this.badgeColor,
    required this.onBadgeColor,
    required this.badgeIcon,
    required this.title,
    required this.emptyMessage,
    required this.emptyHint,
    required this.containerColor,
    required this.foregroundColor,
    required this.borderColor,
    required this.onRetry,
  });

  final M3EShapeKind badgeShape;
  final Color badgeColor;
  final Color onBadgeColor;
  final Glyph badgeIcon;
  final String title;
  final String emptyMessage;
  final String emptyHint;
  final Color containerColor;
  final Color foregroundColor;
  final Color borderColor;
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;
    return Container(
      padding: const EdgeInsets.all(14),
      decoration: ShapeDecoration(
        color: containerColor,
        shape: RoundedSuperellipseBorder(
          borderRadius: BorderRadius.circular(26),
          side: BorderSide(color: borderColor),
        ),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Row(
            children: [
              M3EShapeContainer(
                kind: badgeShape,
                width: 30,
                height: 30,
                color: badgeColor,
                child: Center(
                  child: GlyphIcon(badgeIcon, size: 16, color: onBadgeColor),
                ),
              ),
              const SizedBox(width: 8),
              Expanded(
                child: Text(
                  title,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: textTheme.titleMedium?.copyWith(
                    fontWeight: FontWeight.w900,
                    letterSpacing: -0.3,
                    color: foregroundColor,
                  ),
                ),
              ),
            ],
          ),
          const SizedBox(height: 10),
          Expanded(
            child: _DiscoverInlineEmptyBody(
              icon: badgeIcon,
              message: emptyMessage,
              hint: emptyHint,
              foregroundColor: foregroundColor,
              onRetry: onRetry,
            ),
          ),
        ],
      ),
    );
  }
}

class _DiscoverInlineEmptyBody extends StatelessWidget {
  const _DiscoverInlineEmptyBody({
    required this.icon,
    required this.message,
    required this.hint,
    required this.foregroundColor,
    required this.onRetry,
  });

  final Glyph icon;
  final String message;
  final String hint;
  final Color foregroundColor;
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) {
    final textTheme = Theme.of(context).textTheme;
    return Center(
      child: SingleChildScrollView(
        physics: const NeverScrollableScrollPhysics(),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Container(
              width: 44,
              height: 44,
              decoration: BoxDecoration(
                color: foregroundColor.withValues(alpha: 0.10),
                borderRadius: BorderRadius.circular(14),
              ),
              alignment: Alignment.center,
              child: GlyphIcon(
                icon,
                size: 22,
                color: foregroundColor.withValues(alpha: 0.78),
              ),
            ),
            const SizedBox(height: 10),
            Text(
              message,
              textAlign: TextAlign.center,
              style: textTheme.titleSmall?.copyWith(
                fontWeight: FontWeight.w800,
                color: foregroundColor,
              ),
            ),
            const SizedBox(height: 4),
            Text(
              hint,
              textAlign: TextAlign.center,
              style: textTheme.bodySmall?.copyWith(
                color: foregroundColor.withValues(alpha: 0.72),
              ),
            ),
            const SizedBox(height: 12),
            FilledButton.tonalIcon(
              onPressed: onRetry,
              style: FilledButton.styleFrom(
                visualDensity: VisualDensity.compact,
                shape: const StadiumBorder(),
              ),
              icon: const GlyphIcon(AppGlyphs.refresh, size: 15),
              label: const Text('刷新重试'),
            ),
          ],
        ),
      ),
    );
  }
}
