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
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

export 'package:ptilo_flutter/features/detail/ptilo_action_controls.dart';
export 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_stage.dart';

part 'ptilo_feed_tag_and_article_cards.dart';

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
    this.onOpenInBubble,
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
  final VoidCallback? onOpenInBubble;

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
              PtiloCardSettingsScope.of(context).showBadges &&
              (widget.rankBadge != null ||
                  art.pageCount > 1 ||
                  mediaUrls.length > 1 ||
                  art.seriesId != null ||
                  art.isAi ||
                  art.isR18 ||
                  widget.isKept);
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
                    // CarouselView 离屏缓存为 0，离屏页立即销毁；保活当前页前后 N 页，
                    // 避免滑回时图片重建闪烁，窗口外仍正常回收控制内存。
                    for (var i = 0; i < cardUrls.length; i++)
                      VenireCarouselKeepAlive(
                        // 固定保活：动态切换 keepAlive 会在 CarouselView 布局期改写 KeepAlive parentData，
                        // 触发 semantics.parentDataDirty 断言刷屏并导致搜索结果页黑屏。
                        child: RepaintBoundary(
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
                              url: cardUrls[i],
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
              if (PtiloCardSettingsScope.of(context).showBadges)
                Positioned(
                  top: badgeInset,
                  left: badgeInset,
                  child: IgnorePointer(
                    child: Wrap(
                      spacing: isTightCard ? 3 : 4,
                      children: [
                        if (widget.rankBadge != null &&
                            PtiloCardSettingsScope.of(context).showRankBadge)
                          _CornerBadge(
                            label: '#${widget.rankBadge}',
                            background: scheme.primary,
                            foreground: scheme.onPrimary,
                          ),
                        if ((art.pageCount > 1 || mediaUrls.length > 1) &&
                            PtiloCardSettingsScope.of(context).showPageBadge)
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
                        if (art.isAi &&
                            PtiloCardSettingsScope.of(context).showAiBadge)
                          _CornerBadge(
                            label: 'AI',
                            background: scheme.tertiaryContainer,
                            foreground: scheme.onTertiaryContainer,
                          ),
                        if (art.isR18 &&
                            PtiloCardSettingsScope.of(context).showR18Badge)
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
                        budget: PtiloOverlayBudget.resolve(
                          info: PtiloCardSettingsScope.of(context),
                          containerHeight: containerHeight,
                          isTightCard: isTightCard,
                        ),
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
      elevation: PtiloCardSettingsScope.of(context).elevation,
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
      onOpenInBubble: widget.onOpenInBubble,
      child: VenireElasticPress(
        enabled: widget.enableDragFollow,
        child: PtiloCardSettingsScope.of(context).borderWidth <= 0
            ? card
            : DecoratedBox(
                position: DecorationPosition.foreground,
                decoration: BoxDecoration(
                  borderRadius: tokens.cardRadius,
                  border: Border.all(
                    color: scheme.outlineVariant,
                    width: PtiloCardSettingsScope.of(context).borderWidth,
                  ),
                ),
                child: card,
              ),
      ),
    );
  }

  Widget _buildMetaContent(
    BuildContext context,
    List<ClassifiedCardTag> classifiedTags, {
    required bool onDarkOverlay,
    bool compact = false,
    bool narrowCard = false,
    PtiloOverlayBudget? budget,
  }) {
    final info = PtiloCardSettingsScope.of(context);
    final showTags =
        (budget?.showTags ?? info.showTags) && classifiedTags.isNotEmpty;
    final scheme = Theme.of(context).colorScheme;
    final art = widget.artwork;
    final titleColor = onDarkOverlay ? Colors.white : scheme.onSurface;
    final tagBg = onDarkOverlay
        ? Colors.black.withValues(alpha: 0.45)
        : scheme.surfaceContainerHighest;
    final tagFg = onDarkOverlay ? Colors.white70 : scheme.onSurfaceVariant;
    // 紧致横卡下将可见标签收敛为 1 个、标题限制 1 行，避免浮层撑高侵入画面中央净空。
    final maxVisibleTags = compact ? 1 : info.maxVisibleTags;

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
        if (info.showTitle)
          Text(
            art.title,
            maxLines: budget?.titleMaxLines ?? info.titleMaxLines,
            overflow: TextOverflow.ellipsis,
            style: TextStyle(
              color: titleColor,
              fontSize: 12.5,
              fontWeight: FontWeight.w700,
              height: 1.25,
            ),
          ),
        if (showTags) ...[
          if (info.showTitle) SizedBox(height: compact ? 3 : 5),
          tags,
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
            if (info.showAuthor || info.showAuthorAvatar)
              Flexible(
                child: PtiloArtistIdentityRow(
                  showName: info.showAuthor,
                  showAvatar: info.showAuthorAvatar,
                  authorName: art.artistName,
                  status: art.artistStatus,
                  avatarSize: 18,
                  compact: true,
                  onDarkOverlay: onDarkOverlay,
                  onTap: widget.onOpenArtist,
                ),
              ),
            if (showBookmarkCount) ...[
              const SizedBox(width: 4),
              const Icon(Icons.favorite, size: 10, color: Color(0xFFFF8A80)),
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
          ],
        );
      },
    );

    // 浮层模式下快捷操作按 CMP `PtiloCardQuickActions` 收敛到 32dp，
    // 对齐 `PtiloExpressiveBookmarkButton(size = 32.dp, iconSize = 16.dp)`。
    final actionSize = onDarkOverlay ? 32.0 : 26.0;
    final actions = Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        if ((widget.showQuickDownload || info.showQuickDownload) &&
            widget.onQuickDownload != null &&
            !narrowCard)
          IconButton(
            padding: EdgeInsets.zero,
            constraints: BoxConstraints.tightFor(
              width: actionSize,
              height: actionSize,
            ),
            iconSize: onDarkOverlay ? 15 : 14,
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
          compact: onDarkOverlay,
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
                    if (info.showIdentityRow) ...[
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
