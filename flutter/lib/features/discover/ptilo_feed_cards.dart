import 'package:flutter/material.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:flutter/rendering.dart' show OverflowBoxFit;
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/detail/ptilo_context_menu_and_ugoira.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_tag_action_menu.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

export 'package:ptilo_flutter/features/detail/ptilo_action_controls.dart';
export 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_stage.dart';

/// 1:1 复刻原版 Ptilo `PtiloIllustMasonryCard`：
/// - 真实图片渲染（纯血 Kotlin ECH 磁盘缓存 + Referer 回退）；
/// - 多图作品支持卡片内横向滑动轮播（`1/4P` 动态页码徽章，点击任意页直达详情对应页）；
/// - 完整支持 `overlay` / `below` / `minimal` 三种信息栏样式、Keep 留存徽标、AI/R-18/系列角标、
///   4 态画师徽章与原位收藏画师快跳联体胶囊。
class PtiloOverlayArtworkCard extends StatefulWidget {
  const PtiloOverlayArtworkCard({
    super.key,
    required this.artwork,
    required this.sourcePrefix,
    required this.bookmarkCue,
    required this.bookmarked,
    required this.favoriteTags,
    required this.blockedTags,
    required this.onOpenDetail,
    required this.onToggleBookmark,
    required this.onOpenArtist,
    this.client,
    this.isKept = false,
    this.infoStyle = PtiloCardInfoStyle.overlay,
    this.enableMultiCarousel = false,
    this.enableDragFollow = true,
    this.aspectRatio,
    this.rankBadge,
    this.metaBadge,
    this.onOpenPage,
    this.onToggleKeep,
    this.onQuickDownload,
    this.showQuickDownload = false,
    this.onToggleFavoriteTag,
    this.onToggleMuteTag,
    this.onSearchTagFromMenu,
  });

  final PtiloArtworkItem artwork;
  final String sourcePrefix;
  final BookmarkArtistCueStore bookmarkCue;
  final bool bookmarked;
  final Set<String> favoriteTags;
  final Set<String> blockedTags;
  final VoidCallback onOpenDetail;
  final VoidCallback onToggleBookmark;
  final VoidCallback onOpenArtist;
  final PtiloCoreClient? client;
  final bool isKept;
  final PtiloCardInfoStyle infoStyle;
  final bool enableMultiCarousel;

  /// 按压时的弹性放大与拖动跟随动效；关闭后卡片不再跟随指针位移。
  final bool enableDragFollow;
  final double? aspectRatio;
  final int? rankBadge;
  final String? metaBadge;
  final ValueChanged<int>? onOpenPage;
  final VoidCallback? onToggleKeep;
  final VoidCallback? onQuickDownload;
  final bool showQuickDownload;
  final ValueChanged<String>? onToggleFavoriteTag;
  final ValueChanged<String>? onToggleMuteTag;
  final ValueChanged<String>? onSearchTagFromMenu;

  @override
  State<PtiloOverlayArtworkCard> createState() =>
      _PtiloOverlayArtworkCardState();
}

class _PtiloOverlayArtworkCardState extends State<PtiloOverlayArtworkCard> {
  late final CarouselController _carouselController;
  int _activePage = 0;

  @override
  void initState() {
    super.initState();
    _carouselController = CarouselController();
    _carouselController.addListener(_syncActivePage);
  }

  @override
  void dispose() {
    _carouselController
      ..removeListener(_syncActivePage)
      ..dispose();
    super.dispose();
  }

  void _syncActivePage() {
    if (!_carouselController.hasClients) return;
    final pos = _carouselController.position;
    if (!pos.hasViewportDimension || pos.viewportDimension <= 0) return;
    final total = widget.artwork.cardCarouselUrls.length;
    if (total <= 1) return;
    final pageExtent = pos.viewportDimension >= 112
        ? pos.viewportDimension * 0.8
        : pos.viewportDimension;
    final next = (pos.pixels / pageExtent).round().clamp(0, total - 1);
    if (next != _activePage && mounted) {
      setState(() => _activePage = next);
    }
  }

  @override
  Widget build(BuildContext context) {
    final tokens = context.venireTokens;
    final scheme = Theme.of(context).colorScheme;
    final art = widget.artwork;
    final classifiedTags = classifyAndSortCardTags(
      tags: art.tags,
      favoriteTags: widget.favoriteTags,
      blockedTags: widget.blockedTags,
    );
    final mediaUrls = art.resolvedMediaUrls;
    final cardUrls = art.cardCarouselUrls;
    final useCarousel = widget.enableMultiCarousel && cardUrls.length > 1;

    Widget buildImageArea() {
      // 1:1 对齐 Ptilo `PtiloIllustMasonryCard.kt`（`fd5db35b5`）：
      // 根据容器实际高度与宽高比，为图片中央预留最小安全净空（至少 44dp 或高度 35%），
      // 防止紧致横卡下顶部角标与底部遮罩在画面中央汇合并完全遮挡作品主体。
      return LayoutBuilder(
        builder: (context, constraints) {
          final containerHeight = constraints.hasBoundedHeight
              ? constraints.maxHeight
              : 200.0;
          final effectiveRatio = widget.aspectRatio ?? art.aspectRatio;
          final isLandscape = effectiveRatio > 1.02;
          final isConstrainedHeight = containerHeight < 168.0;
          final isTightCard = isLandscape || isConstrainedHeight;
          final hasTopBadges =
              widget.rankBadge != null ||
              art.pageCount > 1 ||
              mediaUrls.length > 1 ||
              art.seriesId != null ||
              art.isAi ||
              art.isR18 ||
              widget.isKept;
          final topReservedHeight = hasTopBadges ? 30.0 : 0.0;
          final minSafeClearance = (containerHeight * 0.35).clamp(
            44.0,
            double.infinity,
          );
          final maxOverlayHeight =
              (containerHeight - topReservedHeight - minSafeClearance).clamp(
                36.0,
                (containerHeight * 0.50).clamp(36.0, double.infinity),
              );
          // 紧致横卡下渐变起点从 0.34 下移到 0.48，留出更多画面上方净空。
          final overlayTopStop = isTightCard ? 0.48 : 0.34;
          final badgeInset = isTightCard ? 6.0 : 8.0;

          return Stack(
            fit: StackFit.expand,
            children: [
              if (useCarousel)
                CarouselView.weighted(
                  controller: _carouselController,
                  flexWeights: constraints.maxWidth >= 112
                      ? const [8, 2]
                      : const [1],
                  consumeMaxWeight: true,
                  itemSnapping: true,
                  padding: constraints.maxWidth >= 112
                      ? const EdgeInsets.only(right: 4)
                      : EdgeInsets.zero,
                  shape: RoundedRectangleBorder(
                    borderRadius: constraints.maxWidth >= 112
                        ? BorderRadius.circular(14)
                        : BorderRadius.zero,
                  ),
                  onTap: (idx) {
                    if (idx != _activePage) {
                      setState(() => _activePage = idx);
                      return;
                    }
                    if (widget.onOpenPage != null) {
                      widget.onOpenPage!(idx);
                    } else {
                      widget.onOpenDetail();
                    }
                  },
                  children: [
                    for (final url in cardUrls)
                      RepaintBoundary(
                        child: OverflowBox(
                          minWidth: constraints.maxWidth >= 112
                              ? constraints.maxWidth * 0.8
                              : constraints.maxWidth,
                          maxWidth: constraints.maxWidth >= 112
                              ? constraints.maxWidth * 0.8
                              : constraints.maxWidth,
                          alignment: Alignment.center,
                          child: PtiloAsyncImage(
                            isThumbnail: true,
                            decodeLogicalWidth: constraints.maxWidth,
                            url: url,
                            client: widget.client,
                            fit: BoxFit.cover,
                            headers: art.mediaHeaders.isEmpty
                                ? null
                                : art.mediaHeaders,
                            fallbackTopColor: art.topColor,
                            fallbackBottomColor: art.bottomColor,
                          ),
                        ),
                      ),
                  ],
                )
              else
                PtiloAsyncImage(
                  isThumbnail: true,
                  url: art.cardThumbnailUrl,
                  client: widget.client,
                  fit: BoxFit.cover,
                  headers: art.mediaHeaders.isEmpty ? null : art.mediaHeaders,
                  fallbackTopColor: art.topColor,
                  fallbackBottomColor: art.bottomColor,
                ),
              if (widget.infoStyle == PtiloCardInfoStyle.overlay)
                IgnorePointer(
                  child: DecoratedBox(
                    decoration: BoxDecoration(
                      gradient: LinearGradient(
                        begin: Alignment.topCenter,
                        end: Alignment.bottomCenter,
                        stops: [overlayTopStop, 0.74, 1.0],
                        colors: const [
                          Colors.transparent,
                          Color(0x990C0F0B),
                          Color(0xE80A0D09),
                        ],
                      ),
                    ),
                  ),
                ),
              // 顶部角标组（排名 / 页数 / 系列 / AI / R-18）
              Positioned(
                top: badgeInset,
                left: badgeInset,
                child: IgnorePointer(
                  child: Wrap(
                    spacing: isTightCard ? 3 : 4,
                    children: [
                      if (widget.rankBadge != null)
                        _CornerBadge(
                          label: '#${widget.rankBadge}',
                          background: scheme.primary,
                          foreground: scheme.onPrimary,
                        ),
                      if (art.pageCount > 1 || mediaUrls.length > 1)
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
                      if (art.isAi)
                        _CornerBadge(
                          label: 'AI',
                          background: scheme.tertiaryContainer,
                          foreground: scheme.onTertiaryContainer,
                        ),
                      if (art.isR18)
                        _CornerBadge(
                          label: 'R-18',
                          background: scheme.errorContainer,
                          foreground: scheme.onErrorContainer,
                        ),
                      if (widget.metaBadge != null &&
                          widget.metaBadge!.isNotEmpty)
                        _CornerBadge(
                          label: widget.metaBadge!,
                          background: scheme.secondaryContainer.withValues(
                            alpha: 0.94,
                          ),
                          foreground: scheme.onSecondaryContainer,
                        ),
                    ],
                  ),
                ),
              ),
              // 右上角本地留存 Keep 徽标
              if (widget.isKept)
                Positioned(
                  top: badgeInset,
                  right: badgeInset,
                  child: IgnorePointer(
                    child: Container(
                      padding: const EdgeInsets.symmetric(
                        horizontal: 6,
                        vertical: 3,
                      ),
                      decoration: BoxDecoration(
                        color: scheme.secondaryContainer.withValues(
                          alpha: 0.92,
                        ),
                        borderRadius: BorderRadius.circular(8),
                      ),
                      child: Icon(
                        Icons.inventory_2_rounded,
                        size: 13,
                        color: scheme.onSecondaryContainer,
                      ),
                    ),
                  ),
                ),
              // 多图轮播指示点（仅非 OVERLAY 模式显示，避免与底部文字碰撞）
              if (useCarousel && widget.infoStyle != PtiloCardInfoStyle.overlay)
                Positioned(
                  bottom: 8,
                  left: 0,
                  right: 0,
                  child: IgnorePointer(
                    child: Center(
                      child: Container(
                        padding: const EdgeInsets.symmetric(
                          horizontal: 6,
                          vertical: 3,
                        ),
                        decoration: BoxDecoration(
                          color: Colors.black.withValues(alpha: 0.48),
                          borderRadius: BorderRadius.circular(999),
                        ),
                        child: Row(
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            for (
                              var i = 0;
                              i < mediaUrls.length.clamp(0, 5);
                              i++
                            )
                              AnimatedContainer(
                                duration: context.venireMotionDuration(
                                  VenireMotion.fastEffects,
                                ),
                                curve: VenireMotion.standardSpatialCurve,
                                margin: const EdgeInsets.symmetric(
                                  horizontal: 2,
                                ),
                                height: 4,
                                width: i == _activePage.clamp(0, 4) ? 12 : 4,
                                decoration: BoxDecoration(
                                  color: i == _activePage.clamp(0, 4)
                                      ? Colors.white
                                      : Colors.white54,
                                  borderRadius: BorderRadius.circular(999),
                                ),
                              ),
                          ],
                        ),
                      ),
                    ),
                  ),
                ),
              // OVERLAY 模式底部浮层信息（受 maxOverlayHeight 预算严格裁剪，不侵入中央安全净空）
              if (widget.infoStyle == PtiloCardInfoStyle.overlay)
                Positioned(
                  left: isTightCard ? 7 : 10,
                  right: isTightCard ? 6 : 8,
                  bottom: isTightCard ? 5 : 8,
                  child: ConstrainedBox(
                    constraints: BoxConstraints(maxHeight: maxOverlayHeight),
                    child: ClipRect(
                      child: _buildMetaContent(
                        context,
                        classifiedTags,
                        onDarkOverlay: true,
                        compact: isTightCard,
                        narrowCard: constraints.maxWidth < 210,
                      ),
                    ),
                  ),
                ),
              // MINIMAL 模式右下角快捷收藏
              if (widget.infoStyle == PtiloCardInfoStyle.minimal)
                Positioned(
                  right: 8,
                  bottom: 8,
                  child: BookmarkArtistAnchor(
                    store: widget.bookmarkCue,
                    sourceKey: '${widget.sourcePrefix}:${art.id}',
                    workId: art.id,
                    artistName: art.artistName,
                    bookmarked: widget.bookmarked,
                    onToggleBookmark: widget.onToggleBookmark,
                    onOpenArtist: widget.onOpenArtist,
                  ),
                ),
            ],
          );
        },
      );
    }

    // 强制瀑布流图片容器最小高度 144dp，确保宽图卡片在窄列中仍能保住画面中央净空。
    final mediaBox = widget.aspectRatio != null
        ? ConstrainedBox(
            constraints: const BoxConstraints(minHeight: 144),
            child: AspectRatio(
              aspectRatio: widget.aspectRatio!,
              child: buildImageArea(),
            ),
          )
        : buildImageArea();

    final card = M3ECard(
      variant: M3ECardVariant.filled,
      color: scheme.surfaceContainerLow,
      borderRadius: tokens.cardRadius,
      elevation: 0,
      padding: EdgeInsets.zero,
      onPressed: widget.onOpenDetail,
      child: widget.infoStyle == PtiloCardInfoStyle.below
          ? Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              mainAxisSize: MainAxisSize.min,
              children: [
                mediaBox,
                Padding(
                  padding: const EdgeInsets.fromLTRB(10, 8, 8, 9),
                  child: _buildMetaContent(
                    context,
                    classifiedTags,
                    onDarkOverlay: false,
                  ),
                ),
              ],
            )
          : mediaBox,
    );
    return PtiloSceneContextMenuRegion(
      title: art.title,
      artworkId: art.id,
      bookmarked: widget.bookmarked,
      isKept: widget.isKept,
      onOpenDetail: widget.onOpenDetail,
      onToggleBookmark: widget.onToggleBookmark,
      onToggleKeep: widget.onToggleKeep,
      onOpenArtist: widget.onOpenArtist,
      onQuickDownload: widget.onQuickDownload,
      child: VenireElasticPress(enabled: widget.enableDragFollow, child: card),
    );
  }

  Widget _buildMetaContent(
    BuildContext context,
    List<ClassifiedCardTag> classifiedTags, {
    required bool onDarkOverlay,
    bool compact = false,
    bool narrowCard = false,
  }) {
    final scheme = Theme.of(context).colorScheme;
    final art = widget.artwork;
    final titleColor = onDarkOverlay ? Colors.white : scheme.onSurface;
    final tagBg = onDarkOverlay
        ? Colors.black.withValues(alpha: 0.45)
        : scheme.surfaceContainerHighest;
    final tagFg = onDarkOverlay ? Colors.white70 : scheme.onSurfaceVariant;
    // 紧致横卡下将可见标签收敛为 1 个、标题限制 1 行，避免浮层撑高侵入画面中央净空。
    final maxVisibleTags = compact ? 1 : 3;

    final tags = Wrap(
      clipBehavior: onDarkOverlay ? Clip.hardEdge : Clip.none,
      spacing: 4,
      runSpacing: 3,
      children: [
        for (final tag in classifiedTags.take(maxVisibleTags))
          PtiloTagMenuRegion(
            tag: tag.name,
            isFavorite: widget.favoriteTags.contains(tag.name),
            isMuted: widget.blockedTags.contains(tag.name),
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
              child: Text(
                '#${tag.name}',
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

    final labels = Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      mainAxisSize: MainAxisSize.min,
      children: [
        Text(
          art.title,
          maxLines: compact ? 1 : 2,
          overflow: TextOverflow.ellipsis,
          style: TextStyle(
            color: titleColor,
            fontSize: 12.5,
            fontWeight: FontWeight.w700,
            height: 1.25,
          ),
        ),
        if (classifiedTags.isNotEmpty) ...[
          SizedBox(height: compact ? 3 : 5),
          tags,
        ],
      ],
    );
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      mainAxisSize: MainAxisSize.min,
      children: [
        if (onDarkOverlay)
          // Metadata yields to the action row on short cards so the title or
          // tags cannot push the controls outside the image's overlay budget.
          Flexible(
            child: ClipRect(
              child: OverflowBox(
                alignment: Alignment.topLeft,
                maxHeight: double.infinity,
                fit: OverflowBoxFit.deferToChild,
                child: labels,
              ),
            ),
          )
        else
          labels,
        const SizedBox(height: 6),
        Row(
          children: [
            Expanded(
              child: Row(
                children: [
                  Flexible(
                    child: PtiloArtistIdentityRow(
                      authorName: art.artistName,
                      status: art.artistStatus,
                      avatarSize: 18,
                      compact: true,
                      onDarkOverlay: onDarkOverlay,
                      onTap: widget.onOpenArtist,
                    ),
                  ),
                  const SizedBox(width: 4),
                  const Icon(
                    Icons.favorite,
                    size: 10,
                    color: Color(0xFFFF8A80),
                  ),
                  const SizedBox(width: 2),
                  Text(
                    '${art.bookmarkCount}',
                    style: const TextStyle(
                      color: Color(0xFFFF8A80),
                      fontSize: 10,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                ],
              ),
            ),
            if (widget.showQuickDownload && widget.onQuickDownload != null && !narrowCard)
              IconButton(
                padding: EdgeInsets.zero,
                constraints: const BoxConstraints.tightFor(
                  width: 26,
                  height: 26,
                ),
                iconSize: 14,
                tooltip: t.ptilo.quick_download,
                color: onDarkOverlay ? Colors.white70 : scheme.onSurfaceVariant,
                onPressed: widget.onQuickDownload,
                icon: const Icon(Icons.download_rounded),
              ),
            BookmarkArtistAnchor(
              store: widget.bookmarkCue,
              sourceKey: '${widget.sourcePrefix}:${art.id}',
              workId: art.id,
              artistName: art.artistName,
              bookmarked: widget.bookmarked,
              onToggleBookmark: widget.onToggleBookmark,
              onOpenArtist: widget.onOpenArtist,
            ),
          ],
        ),
      ],
    );
  }
}

class _CornerBadge extends StatelessWidget {
  const _CornerBadge({
    required this.label,
    required this.background,
    required this.foreground,
  });

  final String label;
  final Color background;
  final Color foreground;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 7, vertical: 2.5),
      decoration: BoxDecoration(
        color: background,
        borderRadius: BorderRadius.circular(8),
      ),
      child: Text(
        label,
        style: TextStyle(
          color: foreground,
          fontSize: 10.5,
          fontWeight: FontWeight.w700,
        ),
      ),
    );
  }
}

class PtiloDiscoverSectionCard extends StatelessWidget {
  const PtiloDiscoverSectionCard({
    super.key,
    required this.icon,
    required this.title,
    required this.subtitle,
    required this.child,
    this.onActionTap,
    this.energyAccent,
  });

  final IconData icon;
  final String title;
  final String subtitle;
  final Widget child;
  final VoidCallback? onActionTap;
  final VenireEnergyAccentFamily? energyAccent;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final scheme = theme.colorScheme;
    final energy = theme.extension<VenireEnergyTheme>();
    final accent = energyAccent ?? VenireEnergyAccentFamily.blue;
    return Card(
      margin: EdgeInsets.zero,
      elevation: 0,
      color: energy != null ? energy.surfaceLow : scheme.surfaceContainerLow,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(24),
        side: energy != null
            ? BorderSide(color: energy.outlineVariant, width: 1)
            : BorderSide.none,
      ),
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            ListTile(
              onTap: onActionTap,
              dense: true,
              minTileHeight: 34,
              minVerticalPadding: 0,
              minLeadingWidth: 32,
              horizontalTitleGap: 10,
              contentPadding: EdgeInsets.zero,
              shape: RoundedRectangleBorder(
                borderRadius: BorderRadius.circular(14),
              ),
              leading: energy != null
                  ? VenireEnergyOverlapBadge(
                      icon: icon,
                      family: accent,
                      size: 32,
                    )
                  : SizedBox.square(
                      dimension: 30,
                      child: DecoratedBox(
                        decoration: BoxDecoration(
                          color: scheme.secondaryContainer,
                          borderRadius: BorderRadius.circular(11),
                        ),
                        child: Icon(
                          icon,
                          size: 16,
                          color: scheme.onSecondaryContainer,
                        ),
                      ),
                    ),
              title: Text(title),
              titleTextStyle: theme.textTheme.titleSmall?.copyWith(
                fontWeight: FontWeight.w700,
              ),
              subtitle: Text(subtitle),
              subtitleTextStyle: theme.textTheme.labelSmall?.copyWith(
                color: scheme.onSurfaceVariant,
              ),
              trailing: onActionTap == null
                  ? null
                  : Container(
                      width: 28,
                      height: 28,
                      decoration: BoxDecoration(
                        color: scheme.surfaceContainerHigh,
                        shape: BoxShape.circle,
                      ),
                      alignment: Alignment.center,
                      child: Icon(
                        Icons.chevron_right_rounded,
                        size: 17,
                        color: scheme.onSurfaceVariant,
                      ),
                    ),
            ),
            const SizedBox(height: 12),
            child,
          ],
        ),
      ),
    );
  }
}

/// 原版 `PrimeTagCard`：优先显示趋势标签封面，缺失时回退色块。
class PtiloHotTagClusterCard extends StatelessWidget {
  const PtiloHotTagClusterCard({
    super.key,
    required this.zh,
    required this.jp,
    required this.color,
    this.previewUrl = '',
    this.client,
  });

  final String zh;
  final String jp;
  final Color color;
  final String previewUrl;
  final PtiloCoreClient? client;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final energy = Theme.of(context).extension<VenireEnergyTheme>();
    final isEnergy = energy != null;
    final Color hiColor = isEnergy
        ? (color == VenireEnergyTokens.blueBase
            ? VenireEnergyTokens.blueHighlight
            : color == VenireEnergyTokens.redBase
            ? VenireEnergyTokens.redHighlight
            : color == VenireEnergyTokens.yellowBase
            ? VenireEnergyTokens.yellowHighlight
            : VenireEnergyTokens.greenHighlight)
        : scheme.primaryContainer;
    return SizedBox(
      width: 164,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Expanded(
            child: Row(
              children: [
                Expanded(
                  flex: 2,
                  child: ClipRRect(
                    borderRadius: BorderRadius.circular(14),
                    child: PtiloAsyncImage(
                      isThumbnail: true,
                      url: previewUrl,
                      client: client,
                      fit: BoxFit.cover,
                      fallbackTopColor: isEnergy
                          ? color
                          : Color.lerp(color, scheme.primaryContainer, 0.45)!,
                      fallbackBottomColor: isEnergy
                          ? hiColor
                          : Color.lerp(color, scheme.surfaceContainerHighest, 0.35)!,
                    ),
                  ),
                ),
                const SizedBox(width: 4),
                Expanded(
                  child: DecoratedBox(
                    decoration: BoxDecoration(
                      gradient: LinearGradient(
                        begin: Alignment.topCenter,
                        end: Alignment.bottomCenter,
                        colors: isEnergy
                            ? [color.withValues(alpha: 0.78), hiColor]
                            : [
                                Color.lerp(color, scheme.secondaryContainer, 0.58)!,
                                Color.lerp(color, scheme.surfaceContainerHigh, 0.45)!,
                              ],
                      ),
                      borderRadius: BorderRadius.circular(12),
                    ),
                    child: const SizedBox.expand(),
                  ),
                ),
                const SizedBox(width: 4),
                Expanded(
                  child: DecoratedBox(
                    decoration: BoxDecoration(
                      gradient: LinearGradient(
                        begin: Alignment.topCenter,
                        end: Alignment.bottomCenter,
                        colors: isEnergy
                            ? [hiColor, color.withValues(alpha: 0.45)]
                            : [
                                Color.lerp(color, scheme.tertiaryContainer, 0.65)!,
                                Color.lerp(color, scheme.surfaceContainerHighest, 0.55)!,
                              ],
                      ),
                      borderRadius: BorderRadius.circular(12),
                    ),
                    child: const SizedBox.expand(),
                  ),
                ),
              ],
            ),
          ),
          const SizedBox(height: 6),
          Text(
            zh,
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: Theme.of(context).textTheme.labelMedium
                ?.copyWith(fontWeight: FontWeight.w700),
          ),
          Text(
            jp,
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: Theme.of(context).textTheme.labelSmall
                ?.copyWith(color: scheme.onSurfaceVariant, fontSize: 10),
          ),
        ],
      ),
    );
  }
}

/// 1:1 复刻原版 `PixivisionCard`（16:9 封面 + 分类角标 + 发布日期）。
class PtiloSpotlightArticleCard extends StatelessWidget {
  const PtiloSpotlightArticleCard({
    super.key,
    required this.article,
    required this.client,
    required this.onTap,
  });

  final PtiloSpotlightArticle article;
  final PtiloCoreClient? client;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final categoryText = article.subcategoryLabel.isNotEmpty
        ? article.subcategoryLabel
        : article.category;
    return M3ECard(
      variant: M3ECardVariant.filled,
      color: scheme.surfaceContainerHigh,
      borderRadius: BorderRadius.circular(20),
      padding: EdgeInsets.zero,
      elevation: 0,
      width: 248,
      onPressed: onTap,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          AspectRatio(
            aspectRatio: 16 / 9,
            child: Stack(
              fit: StackFit.expand,
              children: [
                PtiloAsyncImage(
                  isThumbnail: true,
                  url: article.thumbnailUrl,
                  client: client,
                  fit: BoxFit.cover,
                ),
                if (categoryText.isNotEmpty)
                  Positioned(
                    top: 8,
                    left: 8,
                    child: _CornerBadge(
                      label: categoryText,
                      background: scheme.tertiaryContainer.withValues(
                        alpha: 0.94,
                      ),
                      foreground: scheme.onTertiaryContainer,
                    ),
                  ),
              ],
            ),
          ),
          Padding(
            padding: const EdgeInsets.fromLTRB(12, 10, 12, 10),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  article.title,
                  maxLines: 2,
                  overflow: TextOverflow.ellipsis,
                  style: Theme.of(context).textTheme.labelLarge
                      ?.copyWith(fontWeight: FontWeight.w700),
                ),
                if (article.publishDate.isNotEmpty) ...[
                  const SizedBox(height: 4),
                  Text(
                    article.publishDate.split('T').first,
                    style: Theme.of(context).textTheme.labelSmall
                        ?.copyWith(color: scheme.onSurfaceVariant),
                  ),
                ],
              ],
            ),
          ),
        ],
      ),
    );
  }
}
