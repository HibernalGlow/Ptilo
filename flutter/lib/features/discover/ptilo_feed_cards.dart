import 'dart:async';

import 'package:flutter/material.dart';
import 'package:ptilo_flutter/features/detail/translation/ptilo_detail_translation_scope.dart';
import 'package:ptilo_flutter/core/ptilo_native_drag.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:flutter/rendering.dart' show OverflowBoxFit;
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_artwork_transition.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/detail/ptilo_context_menu_and_ugoira.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_card_adapter.dart';
import 'package:ptilo_flutter/features/discover/ptilo_artwork_magnifier_lens.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_tag_action_menu.dart';
import 'package:ptilo_flutter/features/reader/ptilo_reader_handoff.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_card_reaction_controls.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_picker_sheet.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

export 'package:ptilo_flutter/features/detail/ptilo_action_controls.dart';
export 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_stage.dart';

part 'ptilo_feed_tag_and_article_cards.dart';
part 'ptilo_feed_card_metadata.dart';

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
    this.enableHoverMagnifier = true,
    this.aspectRatio,
    this.rankBadge,
    this.rankAction,
    this.adapter,
    this.metaBadge,
    this.onOpenPage,
    this.onToggleKeep,
    this.onQuickDownload,
    this.showQuickDownload = false,
    this.onToggleFavoriteTag,
    this.onToggleMuteTag,
    this.onSearchTagFromMenu,
    this.onOpenInBubble,
    this.onOpenInRossi,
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

  /// 桌面端悬停磁力放大镜波浪；需同时开启 `cards.masonryHoverMagnifier`。
  final bool enableHoverMagnifier;
  final double? aspectRatio;
  final int? rankBadge;
  final Widget? rankAction;
  final PtiloFeedCardAdapter? adapter;
  final String? metaBadge;
  final ValueChanged<int>? onOpenPage;
  final VoidCallback? onToggleKeep;
  final VoidCallback? onQuickDownload;
  final bool showQuickDownload;
  final ValueChanged<String>? onToggleFavoriteTag;
  final ValueChanged<String>? onToggleMuteTag;
  final ValueChanged<String>? onSearchTagFromMenu;
  final VoidCallback? onOpenInBubble;
  final VoidCallback? onOpenInRossi;

  /// Isolates a fragment of this same card for the settings layer canvas.

  @override
  State<PtiloOverlayArtworkCard> createState() =>
      _PtiloOverlayArtworkCardState();
}

class _PtiloOverlayArtworkCardState extends State<PtiloOverlayArtworkCard> {
  PageStorageBucket? _carouselStorage;
  final PtiloCardReactionWheelSession _reactionWheel =
      PtiloCardReactionWheelSession();
  final ValueNotifier<bool> _reactionActiveNotifier = ValueNotifier<bool>(false);
  CarouselController? _carouselController;
  int _activePage = 0;
  double? _resolvedAspectRatio;
  bool _reactionHovered = false;
  bool _reactionFocused = false;
  List<ClassifiedCardTag>? _cachedClassifiedTags;
  List<String>? _cachedSourceTags;
  Set<String>? _cachedFavoriteTags;
  Set<String>? _cachedBlockedTags;
  bool? _cachedFavoritesOnly;

  CarouselController _ensureCarouselController() {
    final existing = _carouselController;
    if (existing != null) return existing;
    final created = CarouselController()..addListener(_syncActivePage);
    _carouselController = created;
    return created;
  }

  PageStorageBucket _ensureCarouselStorage() =>
      _carouselStorage ??= PageStorageBucket();

  void _updateReactionActive({bool? hovered, bool? focused}) {
    if (hovered != null) _reactionHovered = hovered;
    if (focused != null) _reactionFocused = focused;
    final active = _reactionHovered || _reactionFocused;
    if (_reactionActiveNotifier.value != active) {
      _reactionActiveNotifier.value = active;
    }
  }

  List<ClassifiedCardTag> _resolveClassifiedTags(PtiloCardInformation cardInfo) {
    if (!cardInfo.showTags) return const <ClassifiedCardTag>[];
    final tags = widget.artwork.tags;
    final favs = widget.favoriteTags;
    final blocked = widget.blockedTags;
    final favOnly = cardInfo.showFavoriteTagsOnly;
    if (_cachedClassifiedTags != null &&
        identical(_cachedSourceTags, tags) &&
        identical(_cachedFavoriteTags, favs) &&
        identical(_cachedBlockedTags, blocked) &&
        _cachedFavoritesOnly == favOnly) {
      return _cachedClassifiedTags!;
    }
    _cachedSourceTags = tags;
    _cachedFavoriteTags = favs;
    _cachedBlockedTags = blocked;
    _cachedFavoritesOnly = favOnly;
    return _cachedClassifiedTags = classifyAndSortCardTags(
      tags: tags,
      favoriteTags: favs,
      blockedTags: blocked,
      favoritesOnly: favOnly,
    );
  }

  bool get _needsIntrinsicAspect =>
      widget.aspectRatio == null && !widget.artwork.hasKnownDimensions;

  double get _effectiveAspectRatio {
    final explicit = widget.aspectRatio;
    if (explicit != null && explicit > 0) return explicit;
    final known = widget.artwork.intrinsicAspectRatio;
    if (known != null) {
      return computePtiloAspectRatio(
        width: widget.artwork.width,
        height: widget.artwork.height,
        mode: PtiloCardAspectMode.masonry,
      );
    }
    return _resolvedAspectRatio ?? 0.82;
  }

  void _handleImageSize(Size size) {
    if (widget.aspectRatio != null ||
        widget.artwork.hasKnownDimensions ||
        _resolvedAspectRatio != null ||
        size.width <= 0 ||
        size.height <= 0) {
      return;
    }
    final ratio = computePtiloAspectRatio(
      width: size.width.round(),
      height: size.height.round(),
      mode: PtiloCardAspectMode.masonry,
    );
    Future.microtask(() {
      if (!mounted || _resolvedAspectRatio != null) return;
      setState(() => _resolvedAspectRatio = ratio);
    });
  }

  @override
  void didUpdateWidget(covariant PtiloOverlayArtworkCard oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.isKept != widget.isKept) {
      PtiloReactionScope.readMaybeOf(context)?.reconcileExternalArtworkKeep(
        widget.artwork,
        isKept: widget.isKept,
      );
    }
    if (oldWidget.artwork.id != widget.artwork.id ||
        oldWidget.artwork.sourceId != widget.artwork.sourceId) {
      _activePage = 0;
      _resolvedAspectRatio = null;
      _cachedClassifiedTags = null;
      final controller = _carouselController;
      if (controller != null && controller.hasClients) {
        controller.jumpTo(0);
      }
    }
  }

  @override
  void dispose() {
    _reactionActiveNotifier.dispose();
    _reactionWheel.dispose();
    _carouselController
      ?..removeListener(_syncActivePage)
      ..dispose();
    super.dispose();
  }

  void _syncActivePage() {
    final controller = _carouselController;
    if (controller == null || !controller.hasClients) return;
    final pos = controller.position;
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
    final reactionStore = PtiloReactionScope.readMaybeOf(context);
    final reactionKey = PtiloReactionStore.artworkSubjectKey(widget.artwork);
    if (reactionStore == null) {
      return _buildCard(context, null, reactionKey);
    }
    return ListenableBuilder(
      listenable: reactionStore.listenableFor(
        PtiloReactionSubject.artwork,
        reactionKey,
      ),
      builder: (context, _) => _buildCard(context, reactionStore, reactionKey),
    );
  }

  Widget _buildCard(
    BuildContext context,
    PtiloReactionStore? reactionStore,
    String reactionKey,
  ) {
    final tokens = context.venireTokens;
    final scheme = Theme.of(context).colorScheme;
    final art = widget.artwork;
    final cardInfo = PtiloCardSettingsScope.of(context);
    final isPreviewing = VenireSettingAnchor.isPreviewing(context);
    final reactionState = reactionStore?.stateFor(
      PtiloReactionSubject.artwork,
      reactionKey,
    );
    final effectiveKept =
        reactionStore?.isArtworkKeptEffective(
          art,
          fallbackKept: widget.isKept,
        ) ??
        widget.isKept;
    final hasReactions = reactionState?.emojiIds.isNotEmpty ?? false;
    final classifiedTags = _resolveClassifiedTags(cardInfo);
    final cardRadius = cardInfo.cardCornerRadiusDp != null
        ? BorderRadius.circular(cardInfo.cardCornerRadiusDp!)
        : tokens.cardRadius;
    final mediaUrls = art.resolvedMediaUrls;
    final cardUrls = art.cardCarouselUrlsFor(
      preferSample: cardInfo.preferSampleThumbnail,
    );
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
          final effectiveRatio = _effectiveAspectRatio;
          final isLandscape = effectiveRatio > 1.02;
          final isConstrainedHeight = containerHeight < 168.0;
          final isTightCard = isLandscape || isConstrainedHeight;
          final hasTopBadges =
              widget.rankAction != null ||
              cardInfo.showBadges &&
                  (widget.rankBadge != null ||
                      art.isAnimatedGif ||
                      art.pageCount > 1 ||
                      mediaUrls.length > 1 ||
                      art.seriesId != null ||
                      art.isAi ||
                      art.isR18 ||
                      effectiveKept ||
                      hasReactions);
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
              if (widget.adapter case final adapter?)
                adapter.preview(
                  BoxFit.cover,
                  _needsIntrinsicAspect ? _handleImageSize : null,
                )
              else if (useCarousel)
                PageStorage(
                  bucket: _ensureCarouselStorage(),
                  child: CarouselView.weighted(
                    controller: _ensureCarouselController(),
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
                                onImageSize: i == 0 && _needsIntrinsicAspect
                                    ? _handleImageSize
                                    : null,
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
                  ),
                )
              else
                PtiloAsyncImage(
                  isThumbnail: true,
                  decodeLogicalWidth: constraints.maxWidth,
                  url: art.cardThumbnailUrlFor(
                    preferSample: cardInfo.preferSampleThumbnail,
                  ),
                  client: widget.client,
                  fit: BoxFit.cover,
                  onImageSize: _needsIntrinsicAspect ? _handleImageSize : null,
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
              if (cardInfo.showBadges ||
                  isPreviewing ||
                  widget.rankAction != null)
                Positioned(
                  top: badgeInset,
                  left: badgeInset,
                  right: widget.rankAction == null
                      ? null
                      : badgeInset +
                            ((effectiveKept || hasReactions) ? 29 : 0),
                  child: IgnorePointer(
                    ignoring: !isPreviewing && widget.rankAction == null,
                    child: VenireSettingAnchor(
                      id: 'badges',
                      child: cardInfo.showBadges
                          ? _buildCardBadges(
                              context,
                              cardInfo,
                              compact: isTightCard,
                              useCarousel: useCarousel,
                            )
                          : widget.rankAction != null
                          ? Align(
                              alignment: Alignment.topLeft,
                              child: widget.rankAction,
                            )
                          : const _PreviewHiddenAnchorSlot(
                              label: '3P',
                              onDark: true,
                            ),
                    ),
                  ),
                ),
              // 右上角 Emoji Reaction 胶囊（接管 Keep 徽标位）与桌面悬停 [＋] 入口
              if (effectiveKept ||
                  hasReactions ||
                  (reactionStore != null && !isPreviewing))
                Positioned(
                  top: badgeInset,
                  right: badgeInset,
                  child: PtiloCardReactionOverlaySlot(
                    artwork: art,
                    isKept: widget.isKept,
                    cardWidth: constraints.maxWidth,
                    hoveredOrFocusedListenable: _reactionActiveNotifier,
                    wheelSession: _reactionWheel,
                    isPreviewing: isPreviewing,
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
                        cardInfo,
                        classifiedTags,
                        onDarkOverlay: true,
                        compact: isTightCard,
                        narrowCard: constraints.maxWidth < 210,
                        budget: PtiloOverlayBudget.resolve(
                          info: cardInfo,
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
                    reactionHoldTimeout:
                        reactionStore?.wheelConfig.longPressDelay,
                    onReactionHoldStart:
                        reactionStore == null || isPreviewing
                        ? null
                        : (anchorCtx, globalPos) => _reactionWheel.startHoldDrag(
                            anchorCtx,
                            globalPosition: globalPos,
                            store: reactionStore,
                            subject: PtiloReactionSubject.artwork,
                            subjectKey: reactionKey,
                            artwork: art,
                          ),
                    onReactionDragUpdate:
                        reactionStore == null || isPreviewing
                        ? null
                        : (globalPos) => _reactionWheel.updateDrag(
                            globalPos,
                            config: reactionStore.wheelConfig,
                          ),
                    onReactionDragEnd:
                        reactionStore == null || isPreviewing
                        ? null
                        : _reactionWheel.endDrag,
                    onReactionDragCancel:
                        reactionStore == null || isPreviewing
                        ? null
                        : _reactionWheel.cancelDrag,
                  ),
                ),
            ],
          );
        },
      );
    }

    // 强制瀑布流图片容器最小高度 144dp，确保宽图卡片在窄列中仍能保住画面中央净空。
    final rawMediaBox =
        widget.aspectRatio != null ||
            _needsIntrinsicAspect ||
            _resolvedAspectRatio != null
        ? LayoutBuilder(
            builder: (context, constraints) {
              final ratioBox = AspectRatio(
                aspectRatio: _effectiveAspectRatio,
                child: buildImageArea(),
              );
              // 瀑布流父级高度无界时保留原版 144dp 最小画面净空；
              // 等高网格已给出匹配的紧约束，再加最小高度会溢出格子。
              return constraints.hasBoundedHeight
                  ? ratioBox
                  : ConstrainedBox(
                      constraints: const BoxConstraints(minHeight: 144),
                      child: ratioBox,
                    );
            },
          )
        : buildImageArea();
    final mediaBox = VenireSharedOriginAnchor(
      tag: ptiloArtworkOriginTag(art),
      borderRadius: cardRadius,
      child: rawMediaBox,
    );

    final card = VenireSettingAnchor(
      id: 'surface',
      child: M3ECard(
        variant: M3ECardVariant.filled,
        color: scheme.surfaceContainerLow,
        borderRadius: cardRadius,
        elevation: cardInfo.elevation,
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
                      cardInfo,
                      classifiedTags,
                      onDarkOverlay: false,
                    ),
                  ),
                ],
              )
            : mediaBox,
      ),
    );
    final rossiHandoff = PtiloRossiHandoffScope.maybeOf(context);
    final effectiveOpenInRossi =
        widget.onOpenInRossi ??
        (art.mediaType != PtiloMediaLens.novel && rossiHandoff != null
            ? () => unawaited(rossiHandoff(art, page: _activePage))
            : null);
    final wrappedCard = RepaintBoundary(
      child: MouseRegion(
        onEnter: (_) => _updateReactionActive(hovered: true),
        onExit: (_) => _updateReactionActive(hovered: false),
        child: Focus(
          canRequestFocus: false,
          onFocusChange: (focused) => _updateReactionActive(focused: focused),
          child: PtiloSceneContextMenuRegion(
            onShowMenu: widget.adapter?.showMenu,
            title: art.title,
            artworkId: art.id,
            bookmarked: widget.bookmarked,
            isKept: effectiveKept,
            onOpenDetail: widget.onOpenDetail,
            onOpenInRossi: effectiveOpenInRossi,
            onToggleBookmark: widget.onToggleBookmark,
            onToggleKeep: widget.onToggleKeep,
            onTouchEmojiReaction: reactionStore == null
                ? null
                : (position) {
                    if (!mounted) return;
                    _reactionWheel.openSticky(
                      context,
                      globalPosition: position,
                      store: reactionStore,
                      subject: PtiloReactionSubject.artwork,
                      subjectKey: reactionKey,
                      artwork: art,
                    );
                  },
            onOpenEmojiReaction: reactionStore == null
                ? null
                : () => unawaited(
                    showPtiloReactionPickerSheet(
                      context,
                      store: reactionStore,
                      subject: PtiloReactionSubject.artwork,
                      subjectKey: reactionKey,
                      artwork: art,
                    ),
                  ),
            onOpenArtist: widget.onOpenArtist,
            onQuickDownload: widget.onQuickDownload,
            onOpenInBubble: widget.onOpenInBubble,
            child: VenireElasticPress(
              enabled: widget.enableDragFollow,
              child: cardInfo.borderWidth <= 0
                  ? card
                  : DecoratedBox(
                      position: DecorationPosition.foreground,
                      decoration: BoxDecoration(
                        borderRadius: cardRadius,
                        border: Border.all(
                          color: scheme.outlineVariant,
                          width: cardInfo.borderWidth,
                        ),
                      ),
                      child: card,
                    ),
            ),
          ),
        ),
      ),
    );
    final draggable = isPreviewing
        ? wrappedCard
        : widget.adapter?.wrapDrag(wrappedCard) ??
              wrapArtworkDrag(art, widget.client, wrappedCard);
    if (!widget.enableHoverMagnifier || !cardInfo.masonryHoverMagnifier) {
      return draggable;
    }
    return VenireMagneticLensItem(
      itemKey: '${widget.sourcePrefix}:${art.id}',
      lensBuilder: (lensContext, lensWidth) => PtiloArtworkMagnifierLensCard(
        artwork: art,
        lensWidth: lensWidth,
        cardInfo: cardInfo,
        client: widget.client,
        bookmarked: widget.bookmarked,
        isKept: widget.isKept,
        aspectRatio: widget.aspectRatio,
        rankBadge: widget.rankBadge,
        metaBadge: widget.metaBadge,
        favoriteTags: widget.favoriteTags,
        blockedTags: widget.blockedTags,
        onOpenDetail: widget.onOpenDetail,
        onToggleBookmark: widget.onToggleBookmark,
        onOpenArtist: widget.onOpenArtist,
        onToggleKeep: widget.onToggleKeep,
        onQuickDownload: widget.onQuickDownload,
        onToggleFavoriteTag: widget.onToggleFavoriteTag,
        onToggleMuteTag: widget.onToggleMuteTag,
        onSearchTagFromMenu: widget.onSearchTagFromMenu,
      ),
      child: draggable,
    );
  }
}

/// 仅在设置实时预览中且对应元素关闭时渲染的虚线占位，确保引线与点击交互仍有目标。
class _PreviewHiddenAnchorSlot extends StatelessWidget {
  const _PreviewHiddenAnchorSlot({
    this.label,
    this.showDownloadIcon = false,
    required this.onDark,
  });

  final String? label;
  final bool showDownloadIcon;
  final bool onDark;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final fg = onDark
        ? Colors.white.withValues(alpha: 0.64)
        : scheme.onSurfaceVariant.withValues(alpha: 0.72);
    final borderColor = onDark
        ? Colors.white.withValues(alpha: 0.42)
        : scheme.outlineVariant;
    return Container(
      padding: EdgeInsets.symmetric(
        horizontal: showDownloadIcon && label == null ? 5 : 6,
        vertical: 2,
      ),
      decoration: BoxDecoration(
        color: (onDark ? Colors.black : scheme.surfaceContainerHighest)
            .withValues(alpha: 0.24),
        borderRadius: BorderRadius.circular(6),
        border: Border.all(color: borderColor, width: 1),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          if (showDownloadIcon)
            GlyphIcon(AppGlyphs.download, size: 12, color: fg),
          if (label != null) ...[
            if (showDownloadIcon) const SizedBox(width: 3),
            Flexible(
              child: Text(
                label!,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: TextStyle(
                  color: fg,
                  fontSize: 9.5,
                  fontWeight: FontWeight.w600,
                  decoration: TextDecoration.lineThrough,
                  decorationColor: fg,
                ),
              ),
            ),
          ],
        ],
      ),
    );
  }
}

class _CornerBadge extends StatelessWidget {
  const _CornerBadge({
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
      padding: const EdgeInsets.symmetric(horizontal: 7, vertical: 2.5),
      decoration: BoxDecoration(
        color: background,
        borderRadius: BorderRadius.circular(8),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          if (icon != null) ...[icon!, const SizedBox(width: 3)],
          Text(
            label,
            style: TextStyle(
              color: foreground,
              fontSize: 10.5,
              fontWeight: FontWeight.w700,
            ),
          ),
        ],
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
    return VenireSurfaceCard(
      variant: VenireSurfaceVariant.tonal,
      margin: EdgeInsets.zero,
      padding: EdgeInsets.zero,
      borderRadius: BorderRadius.circular(24),
      side: energy != null
          ? BorderSide(color: energy.outlineVariant, width: 1)
          : BorderSide.none,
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
                        child: VenireAutoGlyphIcon.fromIconData(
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
                      child: GlyphIcon(
                        AppGlyphs.chevronForward,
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
