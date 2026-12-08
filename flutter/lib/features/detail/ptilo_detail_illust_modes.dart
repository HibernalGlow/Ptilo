import 'dart:math' as math;

import 'package:flutter/gestures.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/detail/ptilo_danmaku_overlay.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_bento_cards.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_live_settings_sheet.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_presentation.dart';
import 'package:ptilo_flutter/features/detail/ptilo_external_detail_widgets.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

part 'ptilo_detail_illust_layout.dart';
part 'ptilo_detail_related_focus_layout.dart';

class _PtiloPanelPull extends Drag {
  _PtiloPanelPull(this.onUpdate, this.onEnd, this.onCancel);

  final ValueChanged<double> onUpdate;
  final ValueChanged<double> onEnd;
  final VoidCallback onCancel;

  @override
  void update(DragUpdateDetails details) => onUpdate(details.delta.dy);

  @override
  void end(DragEndDetails details) => onEnd(details.primaryVelocity ?? 0);

  @override
  void cancel() => onCancel();
}

/// 1:1 复刻 CMP `SpatialAdaptiveInspector`（空间自适应多方向作品详情画布）：
/// - 移动端/窄屏：画布下拉 3D 翻折直达评论、画布上推/底栏上滑展开、底栏右滑拉出作者推荐侧栏、底栏左滑直进阅读器、多图居中露边轮播与 22dp 轻拨助推；
/// - 桌面宽屏：面积优先三形态无外框便当（三栏翼式 / 贴左双栏 / 贴左单栏）+ 滚动意图弹性借宽 + 滚轮/触控板/键盘多模态控制。
class PtiloIllustInspectorPane extends StatefulWidget {
  const PtiloIllustInspectorPane({
    super.key,
    required this.artwork,
    required this.controller,
    this.settingsStore,
    required this.presentationStyle,
    required this.sidebarSide,
    required this.sidebarPinned,
    required this.isPhone,
    required this.onChangeStyle,
    required this.onTogglePinned,
    this.onPinToBubble,
    required this.onClose,
    required this.onOpenArtwork,
    required this.onOpenArtist,
    required this.onOpenTagSearch,
    required this.onOpenReader,
    this.onSearchTagFromMenu,
    this.initialPage = 0,
    this.onPageChanged,
    this.onOpenFullComments,
    this.moreMenuBuilder,
    this.moreMenuItemsBuilder,
    this.onSelectMoreAction,
    this.commentsOverride,
    this.relatedOverride,
    this.captionOverride,
    this.booruMetaOverride,
  });

  final PtiloArtworkItem artwork;
  final PtiloWorkspaceController controller;
  final PtiloSettingsStore? settingsStore;
  final PtiloDetailPresentationStyle presentationStyle;
  final PtiloDetailSidebarSide sidebarSide;
  final bool sidebarPinned;
  final bool isPhone;
  final void Function(PtiloDetailPresentationStyle, PtiloDetailSidebarSide)
  onChangeStyle;
  final VoidCallback onTogglePinned;
  final VoidCallback? onPinToBubble;
  final VoidCallback onClose;
  final ValueChanged<PtiloArtworkItem> onOpenArtwork;
  final VoidCallback onOpenArtist;
  final ValueChanged<String> onOpenTagSearch;
  final ValueChanged<String>? onSearchTagFromMenu;
  final void Function(int page) onOpenReader;
  final int initialPage;
  final ValueChanged<int>? onPageChanged;
  final VoidCallback? onOpenFullComments;
  final PopupMenuItemBuilder<String>? moreMenuBuilder;
  final List<VenireMoreMenuItem> Function(BuildContext context)?
  moreMenuItemsBuilder;
  final ValueChanged<String>? onSelectMoreAction;
  final List<PtiloIllustComment>? commentsOverride;
  final List<PtiloArtworkItem>? relatedOverride;
  final String? captionOverride;
  final PtiloBooruExtensionMeta? booruMetaOverride;

  @override
  State<PtiloIllustInspectorPane> createState() =>
      _PtiloIllustInspectorPaneState();
}

class _PtiloIllustInspectorPaneState extends State<PtiloIllustInspectorPane>
    with TickerProviderStateMixin {
  static const double _kLightSwipeNudgeDp = 22.0;

  late int _activePage;
  late PageController _pageController;
  late final AnimationController _settle;
  late final AnimationController _boostController;
  late final _bottomScrollController = DetailEdgeDragScrollController(
    onPull: _beginBottomPull,
  );
  void Function(double)? _applySettle;
  // High-frequency input/settling only invalidates geometry, not detail data.
  final _spatialFrame = ValueNotifier(0);

  void _invalidateSpatialLayout() => _spatialFrame.value++;

  double _expandX = 0.0;
  double _expandY = 0.0;
  double _flipProgress = 0.0;
  double _viewerSwipeProgress = 0.0;
  double _dragStartExpandX = 0.0;
  double _dragStartExpandY = 0.0;
  double _dragStartFlip = 0.0;
  SpatialAxisLock _dragLock = SpatialAxisLock.none;
  double _dragDelta = 0;
  bool _dragFromCanvas = false;
  bool _bottomPullActive = false;
  bool _compact = true;
  bool _sideFirst = false;
  bool _relatedBoost = false;
  bool _showRelatedFocusStage = false;
  double _viewportHeight = 820;
  double _viewportWidth = 420;

  // 22dp 轻拨助推状态（多图轮播手感优化）
  int? _carouselPointer;
  Offset? _carouselDownPos;
  int _carouselDownPage = 0;

  bool get _isMultiPage => widget.artwork.pageCount > 1;

  PageController _createPageController(int page, bool multiPage) =>
      PageController(
        initialPage: page,
        viewportFraction: multiPage ? 0.86 : 1.0,
      );

  @override
  void initState() {
    super.initState();
    _settle =
        AnimationController(vsync: this, duration: VenireMotion.defaultEffects)
          ..addListener(
            () => _applySettle?.call(
              VenireMotion.standardSpatialCurve.transform(_settle.value),
            ),
          );
    _boostController = AnimationController(
      vsync: this,
      duration: VenireMotion.defaultEffects,
    )..addListener(_invalidateSpatialLayout);
    _activePage = widget.initialPage.clamp(
      0,
      math.max(0, widget.artwork.pageCount - 1),
    );
    _pageController = _createPageController(_activePage, _isMultiPage);
    if (widget.controller.isLiveBackend && widget.artwork.artistId.isNotEmpty) {
      widget.controller.loadArtistRelated(widget.artwork.artistId);
    }
  }

  @override
  void didUpdateWidget(covariant PtiloIllustInspectorPane oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.artwork.id != widget.artwork.id ||
        oldWidget.artwork.sourceId != widget.artwork.sourceId) {
      _settle.stop();
      _boostController.value = 0;
      _dragLock = SpatialAxisLock.none;
      _bottomPullActive = false;
      _relatedBoost = false;
      _showRelatedFocusStage = false;
      _activePage = widget.initialPage.clamp(
        0,
        math.max(0, widget.artwork.pageCount - 1),
      );
      _expandX = 0.0;
      _expandY = 0.0;
      _flipProgress = 0.0;
      _viewerSwipeProgress = 0.0;
      final previous = _pageController;
      _pageController = _createPageController(_activePage, _isMultiPage);
      WidgetsBinding.instance.addPostFrameCallback((_) => previous.dispose());
      if (widget.controller.isLiveBackend && widget.artwork.artistId.isNotEmpty) {
        widget.controller.loadArtistRelated(widget.artwork.artistId);
      }
    }
  }

  @override
  void dispose() {
    _settle.dispose();
    _boostController.dispose();
    _pageController.dispose();
    _spatialFrame.dispose();
    _bottomScrollController.dispose();
    super.dispose();
  }

  double get _relatedFocusBoostValue =>
      VenireMotion.standardSpatialCurve.transform(_boostController.value);

  void _setRelatedBoost(bool target) {
    if (target == _relatedBoost) return;
    _relatedBoost = target;
    if (target) {
      _boostController.forward();
    } else {
      _boostController.reverse();
    }
  }

  void _selectPage(int index) {
    if (index == _activePage) return;
    setState(() => _activePage = index);
    widget.onPageChanged?.call(index);
    if (_pageController.hasClients) {
      _pageController.animateToPage(
        index,
        duration: VenireMotion.defaultEffects,
        curve: VenireMotion.standardSpatialCurve,
      );
    }
  }

  void _animateAxes({double? x, double? y, double? flip}) {
    _settle.stop();
    final fromX = _expandX, fromY = _expandY, fromFlip = _flipProgress;
    final toX = x ?? fromX, toY = y ?? fromY, toFlip = flip ?? fromFlip;
    void apply(double t) {
      _expandX = fromX + (toX - fromX) * t;
      _expandY = fromY + (toY - fromY) * t;
      _flipProgress = fromFlip + (toFlip - fromFlip) * t;
      _viewerSwipeProgress = 0;
      _invalidateSpatialLayout();
    }

    if (MediaQuery.disableAnimationsOf(context)) {
      apply(1);
      return;
    }
    _applySettle = apply;
    _settle.forward(from: 0);
  }

  void _closeRelatedFocusStage() {
    if (_showRelatedFocusStage) {
      setState(() => _showRelatedFocusStage = false);
    }
  }

  void _collapseAllAxes() {
    _closeRelatedFocusStage();
    _setRelatedBoost(false);
    _animateAxes(x: 0, y: 0, flip: 0);
  }

  bool get _hasAnyExpandedAxis =>
      _expandX > 0.12 || _expandY > 0.12 || _flipProgress > 0.12;

  void _beginDrag({required bool fromCanvas}) {
    _bottomPullActive = false;
    _settle.stop();
    _dragStartExpandX = _expandX;
    _dragStartExpandY = _expandY;
    _dragStartFlip = _flipProgress;
    _dragLock = SpatialAxisLock.none;
    _dragDelta = 0;
    _dragFromCanvas = fromCanvas;
  }

  Drag? _beginBottomPull() {
    if (_sideFirst || (_expandY <= 0.85 && _flipProgress <= 0.85)) return null;
    _beginDrag(fromCanvas: false);
    _bottomPullActive = true;
    return _PtiloPanelPull(
      (delta) {
        if (_bottomPullActive) _updateDrag(delta, horizontal: false);
      },
      (velocity) {
        if (!_bottomPullActive) return;
        _bottomPullActive = false;
        _endDrag(velocity);
      },
      _cancelBottomPull,
    );
  }

  void _cancelBottomPull() {
    if (!_bottomPullActive) return;
    _bottomPullActive = false;
    _cancelDrag();
  }

  double get _verticalSpan =>
      _compact ? 210 : math.max(220, _viewportHeight * 0.54);
  double get _flipSpan => math.max(150, _viewportHeight * 0.30);
  double get _horizontalSpan =>
      _compact ? 165 : math.max(180, _viewportWidth * 0.42);

  void _updateDrag(double delta, {required bool horizontal}) {
    if (delta == 0) return;
    if (_dragLock == SpatialAxisLock.none) {
      _dragLock = SpatialAdaptiveEngine.resolveDirectionLock(
        startRegion: _dragFromCanvas
            ? ResidualRegion.imageCore
            : ResidualRegion.verticalResidual,
        dx: horizontal ? delta : 0,
        dy: horizontal ? 0 : delta,
        expandX: _dragStartExpandX,
        expandY: _dragStartExpandY,
        flipProgress: _dragStartFlip,
        startedAboveBottomPanel: _dragFromCanvas,
        slop: 0,
      );
    }
    _dragDelta += delta;
    switch (_dragLock) {
      case SpatialAxisLock.flipFold:
        final sign = (_dragStartFlip > 0.5 && !_dragFromCanvas) ? -1.0 : 1.0;
        final next = (_flipProgress + sign * delta / _flipSpan).clamp(0.0, 1.0);
        if (next == _flipProgress) return;
        _flipProgress = next;
      case SpatialAxisLock.verticalY:
        // Apply the delta to the clamped position like CMP's snapTo. Reversing
        // at a limit starts moving immediately, even after overshooting it.
        final next = (_expandY - delta / _verticalSpan).clamp(0.0, 1.0);
        if (next == _expandY) return;
        _expandY = next;
      case SpatialAxisLock.horizontalX:
        _expandX = (_dragStartExpandX + _dragDelta / _horizontalSpan).clamp(
          0.0,
          1.0,
        );
      case SpatialAxisLock.openViewer:
        _viewerSwipeProgress = (-_dragDelta / 135).clamp(0.0, 1.0);
      case SpatialAxisLock.none:
        return;
    }
    _invalidateSpatialLayout();
  }

  void _endDrag(double velocity) {
    final lock = _dragLock;
    _dragLock = SpatialAxisLock.none;
    final verticalVelocity = velocity / _verticalSpan;
    final horizontalVelocity = velocity / _horizontalSpan;
    switch (lock) {
      case SpatialAxisLock.flipFold:
        final sign = (_dragStartFlip > 0.5 && !_dragFromCanvas) ? -1.0 : 1.0;
        _animateAxes(
          flip: SpatialAdaptiveEngine.snapFlipProgress(
            progress: _flipProgress,
            velocityRatio: (sign * velocity) / _flipSpan,
            wasFlipped: _dragStartFlip > 0.5,
          ),
        );
      case SpatialAxisLock.verticalY:
        _animateAxes(
          y: SpatialAdaptiveEngine.snapAxisProgress(
            progress: _expandY,
            velocityRatio: -verticalVelocity,
            isCompactScreen: _compact,
            wasExpanded: _dragStartExpandY > 0.5,
          ),
        );
      case SpatialAxisLock.horizontalX:
        _animateAxes(
          x: SpatialAdaptiveEngine.snapAxisProgress(
            progress: _expandX,
            velocityRatio: horizontalVelocity,
            isCompactScreen: _compact,
            wasExpanded: _dragStartExpandX > 0.5,
          ),
        );
      case SpatialAxisLock.openViewer:
        final open = SpatialAdaptiveEngine.shouldTriggerOpenViewer(
          _viewerSwipeProgress,
          velocityRatio: -horizontalVelocity,
        );
        _viewerSwipeProgress = 0;
        _invalidateSpatialLayout();
        if (open) widget.onOpenReader(_activePage);
      case SpatialAxisLock.none:
        break;
    }
  }

  void _cancelDrag() {
    if (_dragLock == SpatialAxisLock.none) return;
    _dragLock = SpatialAxisLock.none;
    _animateAxes(
      x: _dragStartExpandX,
      y: _dragStartExpandY,
      flip: _dragStartFlip,
    );
  }

  void _onScrollSignal(PointerSignalEvent event, {required bool fromCanvas}) {
    if (event is! PointerScrollEvent || _sideFirst) return;
    final delta = event.scrollDelta;
    if (fromCanvas && delta.dx.abs() > delta.dy.abs() && _expandX <= 0.05) {
      return;
    }
    GestureBinding.instance.pointerSignalResolver.register(event, (_) {
      _settle.stop();
      if (delta.dx.abs() > delta.dy.abs()) {
        _expandX = (_expandX - delta.dx / _horizontalSpan).clamp(0.0, 1.0);
      } else if (_flipProgress > 0.05 && delta.dy < 0) {
        _flipProgress = (_flipProgress + delta.dy / _verticalSpan).clamp(
          0.0,
          1.0,
        );
      } else {
        _expandY = (_expandY + delta.dy / _verticalSpan).clamp(0.0, 1.0);
      }
      _invalidateSpatialLayout();
    });
  }

  KeyEventResult _handleDetailKey(FocusNode node, KeyEvent event) {
    if (event is! KeyDownEvent) return KeyEventResult.ignored;
    if (event.logicalKey == LogicalKeyboardKey.escape &&
        (_showRelatedFocusStage || _hasAnyExpandedAxis || _relatedBoost)) {
      if (_showRelatedFocusStage) {
        _closeRelatedFocusStage();
      } else {
        _collapseAllAxes();
      }
      return KeyEventResult.handled;
    }
    if (!_sideFirst &&
        event.logicalKey == LogicalKeyboardKey.arrowDown &&
        _expandY < .1 &&
        _flipProgress < .5) {
      _animateAxes(flip: 1);
      return KeyEventResult.handled;
    }
    if (!_sideFirst &&
        event.logicalKey == LogicalKeyboardKey.arrowUp &&
        _flipProgress > .5) {
      _animateAxes(flip: 0);
      return KeyEventResult.handled;
    }
    return KeyEventResult.ignored;
  }

  @override
  Widget build(BuildContext context) {
    final c = widget.controller;
    final art = widget.artwork;
    final scheme = Theme.of(context).colorScheme;
    final detail = c.detailCache[art.id];
    final pageUrls = (detail != null && detail.pageUrls.isNotEmpty)
        ? detail.pageUrls
        : art.resolvedMediaUrls;
    final totalPages = math.max(1, math.max(pageUrls.length, art.pageCount));
    final comments =
        widget.commentsOverride ??
        c.commentsCache[art.id] ??
        const <PtiloIllustComment>[];
    final related =
        widget.relatedOverride ??
        c.relatedCache[art.id] ??
        const <PtiloArtworkItem>[];
    final extExtras = c.externalExtrasCache[art.id];
    final caption = (widget.captionOverride ??
            extExtras?.cleanedCaption ??
            detail?.caption ??
            art.caption)
        .replaceAll(RegExp(r'<[^>]+>'), '');

    final isBookmarked = c.bookmarkedIds.contains(art.id);
    final isKept = c.keptIds.contains(art.numericId);
    final isFollowed = c.followedArtistIds.contains(art.artistId);

    // This closure is recreated for data/page changes, not spatial frames.
    // Geometry can transform the existing image/gesture subtree in place.
    Widget? mediaStage;
    double? lastDecodeWidth;
    bool? lastSideFirst;
    Widget buildCanvas(double? fullWidth) {
      final decodeWidth = fullWidth != null && totalPages > 1
          ? math.max(1.0, fullWidth * _pageController.viewportFraction - 10)
          : fullWidth;
      if (decodeWidth == lastDecodeWidth && _sideFirst == lastSideFirst) {
        return mediaStage!;
      }
      lastDecodeWidth = decodeWidth;
      lastSideFirst = _sideFirst;

      Widget pageTile(int idx) {
        final url = idx < pageUrls.length ? pageUrls[idx] : art.previewUrl;
        final isFocused = idx == _activePage;
        final rawImage = GestureDetector(
          key: ValueKey('ptilo_detail_image_$idx'),
          behavior: HitTestBehavior.opaque,
          onTap: () {
            // 点露边相邻页先聚焦，再点聚焦页才进入全屏大图阅读器（1:1 CMP）
            if (totalPages > 1 && !isFocused) {
              _selectPage(idx);
            } else {
              widget.onOpenReader(idx);
            }
          },
          child: url.isNotEmpty
              ? PtiloAsyncImage(
                  url: url,
                  client: c.client,
                  headers: art.mediaHeaders,
                  fallbackIcon: Icons.broken_image_outlined,
                  fit: BoxFit.contain,
                  decodeLogicalWidth: decodeWidth,
                  fallbackTopColor: scheme.surfaceContainerHigh,
                  fallbackBottomColor: scheme.surfaceContainer,
                )
              : ColoredBox(
                  color: scheme.surfaceContainerHigh.withValues(alpha: 0.65),
                ),
        );
        final cardChild =
            (idx == 0 && extExtras != null && extExtras.notes.isNotEmpty)
            ? PtiloNotesOverlayLayer(
                notes: extExtras.notes,
                imageWidth: art.width,
                imageHeight: art.height,
                child: rawImage,
              )
            : rawImage;
        final card = Material(
          color: totalPages > 1
              ? scheme.surfaceContainer.withValues(alpha: 0.78)
              : scheme.surfaceContainerHigh.withValues(alpha: 0.56),
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(24),
            side: BorderSide(
              color: isFocused && totalPages > 1
                  ? scheme.outlineVariant.withValues(alpha: 0.26)
                  : scheme.outlineVariant.withValues(alpha: 0.14),
            ),
          ),
          clipBehavior: Clip.antiAlias,
          child: cardChild,
        );
        if (totalPages <= 1) return card;
        return Padding(
          padding: const EdgeInsets.symmetric(horizontal: 5),
          child: card,
        );
      }

      final Widget mainStage = totalPages > 1
          ? Listener(
              behavior: HitTestBehavior.translucent,
              onPointerDown: (e) {
                if (_carouselPointer != null) return;
                _carouselPointer = e.pointer;
                _carouselDownPos = e.position;
                _carouselDownPage = _activePage;
              },
              onPointerUp: (e) {
                if (e.pointer != _carouselPointer) return;
                final start = _carouselDownPos;
                final startPage = _carouselDownPage;
                _carouselPointer = null;
                _carouselDownPos = null;
                if (start == null) return;
                final delta = e.position - start;
                if (delta.dx.abs() >= _kLightSwipeNudgeDp &&
                    delta.dx.abs() > delta.dy.abs() * 1.1 &&
                    _activePage == startPage) {
                  final next = delta.dx < 0
                      ? (startPage + 1).clamp(0, totalPages - 1)
                      : (startPage - 1).clamp(0, totalPages - 1);
                  if (next != startPage) _selectPage(next);
                }
              },
              onPointerCancel: (e) {
                if (e.pointer != _carouselPointer) return;
                _carouselPointer = null;
                _carouselDownPos = null;
              },
              child: PageView.builder(
                scrollBehavior: ScrollConfiguration.of(context).copyWith(
                  dragDevices: {
                    ...ScrollConfiguration.of(context).dragDevices,
                    PointerDeviceKind.mouse,
                    PointerDeviceKind.trackpad,
                  },
                ),
                key: const ValueKey('ptilo_detail_media_pager'),
                controller: _pageController,
                itemCount: totalPages,
                onPageChanged: (idx) {
                  if (idx != _activePage && mounted) {
                    setState(() => _activePage = idx);
                    widget.onPageChanged?.call(idx);
                  }
                },
                itemBuilder: (context, idx) => pageTile(idx),
              ),
            )
          : pageTile(0);

      final wrappedStage = ListenableBuilder(
        listenable: widget.settingsStore ?? _spatialFrame,
        builder: (ctx, _) =>
            _wrapDetailDanmaku(mainStage, art: art, comments: comments),
      );

      return mediaStage = Listener(
        onPointerSignal: (event) => _onScrollSignal(event, fromCanvas: true),
        // An accepted Flutter drag reports a pointer cancellation as onEnd.
        // Restore the starting position before the recognizer handles it.
        onPointerCancel: (_) {
          if (_dragFromCanvas) _cancelDrag();
        },
        child: GestureDetector(
          key: const ValueKey('ptilo_detail_canvas_gesture_zone'),
          dragStartBehavior: DragStartBehavior.down,
          behavior: HitTestBehavior.opaque,
          onVerticalDragStart: _sideFirst
              ? null
              : (_) => _beginDrag(fromCanvas: true),
          onVerticalDragUpdate: _sideFirst
              ? null
              : (d) => _updateDrag(d.delta.dy, horizontal: false),
          onVerticalDragEnd: _sideFirst
              ? null
              : (d) => _endDrag(d.primaryVelocity ?? 0),
          onVerticalDragCancel: _sideFirst ? null : _cancelDrag,
          child: wrappedStage,
        ),
      );
    }

    Widget buildIdentityCard({bool showCompactHeader = true}) =>
        PtiloDetailIdentityActionCard(
          artwork: art,
          controller: c,
          isBookmarked: isBookmarked,
          isKept: isKept,
          isFollowed: isFollowed,
          showCompactHeader: showCompactHeader,
          onOpenArtist: widget.onOpenArtist,
          onToggleFollow: () => c.toggleFollowArtist(art.artistId),
          onDownload: () => c.enqueueDownload(art),
          onToggleBookmark: () => c.toggleBookmark(art),
          onToggleKeep: () => c.toggleKeep(art),
          onOpenReader: () => widget.onOpenReader(_activePage),
          isWatchLater:
              art.numericId > 0 &&
              c.watchLaterItems.any((item) => item.workId == art.numericId),
          onToggleWatchLater: art.numericId > 0
              ? () => c.toggleWatchLater(art)
              : null,
        );

    final tagsCard = PtiloDetailTagsBentoCard(
      tags: art.tags,
      onTapTag: widget.onOpenTagSearch,
      favoriteTags: c.favoriteTags,
      mutedTags: c.mutedTags.toSet(),
      onToggleFavoriteTag: c.toggleFavoriteTag,
      onToggleMuteTag: (tag) =>
          c.mutedTags.contains(tag) ? c.removeMuteTag(tag) : c.addMuteTag(tag),
      onSearchTagFromMenu: widget.onSearchTagFromMenu ?? widget.onOpenTagSearch,
      client: c.client,
    );

    final statsCard = PtiloDetailStatsCaptionCard(
      artwork: art,
      totalPages: totalPages,
      caption: caption,
      dtextMarkdown: extExtras?.dtextCaptionMarkdown,
    );

    final cloudLinksCard =
        (extExtras != null && extExtras.cloudLinks.isNotEmpty)
        ? PtiloCloudLinksBentoCard(links: extExtras.cloudLinks)
        : null;

    final commentaryCard = extExtras?.commentary != null
        ? PtiloArtistCommentaryBentoCard(commentary: extExtras!.commentary!)
        : null;

    Widget buildCommentsCard({
      required bool compactTeaser,
      double maxListHeight = 220,
    }) => PtiloDetailCommentsBentoCard(
      comments: comments,
      onOpenAll: widget.onOpenFullComments ?? () {},
      client: c.client,
      compactTeaser: compactTeaser,
      maxListHeight: maxListHeight,
    );

    final artistWorksList =
        (c.artistIllustsCache[art.artistId] ??
                related.where((item) => item.artistId == art.artistId).toList())
            .where((item) => item.id != art.id)
            .toList();

    final relatedArtists =
        c.artistRelatedCache[art.artistId] ?? const <PtiloUserSearchSummary>[];

    Widget buildArtistMoreCard({bool gridMode = false}) {
      final worksCard = PtiloDetailPreviewWorksCard(
        title: context.t.ptilo.art_artistname_artworks(ph1: art.artistName),
        horizontalStrip: !gridMode,
        initialExpanded: gridMode,
        items: artistWorksList,
        client: c.client,
        onSelectArtwork: widget.onOpenArtwork,
        onOpenTrailing: widget.onOpenArtist,
      );
      if (relatedArtists.isEmpty) return worksCard;
      return Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          worksCard,
          const SizedBox(height: 8),
          PtiloDetailRelatedArtistsCarouselCard(
            artists: relatedArtists,
            client: c.client,
            followedArtistIds: c.followedArtistIds,
            onOpenArtist: c.openArtistBubble,
            onToggleFollow: c.toggleFollowArtist,
          ),
        ],
      );
    }

    Widget buildRelatedCard({
      bool initialExpanded = true,
      bool preferLargerTiles = false,
    }) => PtiloDetailPreviewWorksCard(
      title: context.t.ptilo.detail_related,
      items: related,
      client: c.client,
      onSelectArtwork: widget.onOpenArtwork,
      onOpenFocusStage: related.isNotEmpty
          ? () => setState(() => _showRelatedFocusStage = true)
          : null,
      showExpandControls: true,
      initialExpanded: initialExpanded,
      preferLargerTiles: preferLargerTiles,
    );

    final thumbDock = totalPages > 1
        ? PtiloDetailThumbnailDockPill(
            pageCount: totalPages,
            activePage: _activePage,
            pageUrls: pageUrls,
            artwork: art,
            client: c.client,
            onSelectPage: _selectPage,
          )
        : null;

    Widget buildTopThumbnailDockBar() => PtiloDetailThumbnailDockBar(
      artwork: art,
      pageCount: totalPages,
      activePage: _activePage,
      pageUrls: pageUrls,
      client: c.client,
      onSelectPage: _selectPage,
      onRestoreToFull: _collapseAllAxes,
    );

    Widget buildGestureQuickStrip() => Listener(
      onPointerSignal: (event) => _onScrollSignal(event, fromCanvas: false),
      child: GestureDetector(
        key: const ValueKey('ptilo_detail_quick_strip_gesture'),
        dragStartBehavior: DragStartBehavior.down,
        behavior: HitTestBehavior.opaque,
        onVerticalDragStart: (_) => _beginDrag(fromCanvas: false),
        onVerticalDragUpdate: (d) => _updateDrag(d.delta.dy, horizontal: false),
        onVerticalDragEnd: (d) => _endDrag(d.primaryVelocity ?? 0),
        onVerticalDragCancel: () {
          if (_dragLock == SpatialAxisLock.verticalY ||
              _dragLock == SpatialAxisLock.flipFold) {
            _cancelDrag();
          }
        },
        onHorizontalDragStart: (_) => _beginDrag(fromCanvas: false),
        onHorizontalDragUpdate: (d) =>
            _updateDrag(d.delta.dx, horizontal: true),
        onHorizontalDragEnd: (d) => _endDrag(d.primaryVelocity ?? 0),
        onHorizontalDragCancel: () {
          if (_dragLock == SpatialAxisLock.horizontalX ||
              _dragLock == SpatialAxisLock.openViewer) {
            _cancelDrag();
          }
        },
        child: PtiloDetailQuickStripRow(
          isSideDrawerOpen: _expandX >= 0.1,
          isExpanded: _hasAnyExpandedAxis,
          onOpenArtist: () => _animateAxes(
            x: _expandX > 0.1
                ? 0
                : (_compact ? 1 : SpatialAdaptiveEngine.snapDock),
          ),
          onOpenReader: () => widget.onOpenReader(_activePage),
          onToggleExpand: () =>
              _hasAnyExpandedAxis ? _collapseAllAxes() : _animateAxes(y: 1),
          extraActions: _buildQuickStripExtraActions(context),
          moreMenuBuilder: widget.moreMenuBuilder,
          moreMenuItemsBuilder: widget.moreMenuItemsBuilder,
          onSelectMoreAction: widget.onSelectMoreAction,
        ),
      ),
    );

    Widget buildBody(BuildContext ctx) => Focus(
      autofocus: !widget.isPhone,
      onKeyEvent: _handleDetailKey,
      child: _buildDetailLayout(
        ctx,
        art: art,
        pageUrls: pageUrls,
        totalPages: totalPages,
        related: related,
        buildCanvas: buildCanvas,
        buildGestureQuickStrip: buildGestureQuickStrip,
        buildTopThumbnailDockBar: buildTopThumbnailDockBar,
        thumbDock: thumbDock,
        buildIdentityCard: buildIdentityCard,
        tagsCard: tagsCard,
        statsCard: statsCard,
        cloudLinksCard: cloudLinksCard,
        commentaryCard: commentaryCard,
        externalExtras: extExtras,
        buildArtistMoreCard: buildArtistMoreCard,
        buildRelatedCard: buildRelatedCard,
        buildCommentsCard: buildCommentsCard,
      ),
    );

    final store = widget.settingsStore;
    if (store == null) return buildBody(context);
    return ListenableBuilder(
      listenable: store,
      builder: (ctx, _) => buildBody(ctx),
    );
  }

  List<Widget> _buildQuickStripExtraActions(BuildContext context) {
    final overlay = PtiloDetailOverlayConfig.fromStore(widget.settingsStore);
    if (!overlay.showInQuickStrip) return const <Widget>[];
    return _buildCustomizableOverlayActionWidgets(
      context,
      overlay: overlay,
      forceCompact: true,
    );
  }

  List<Widget> _buildCustomizableOverlayActionWidgets(
    BuildContext context, {
    required PtiloDetailOverlayConfig overlay,
    bool forceCompact = false,
  }) {
    final compact = forceCompact || overlay.compactButtons;
    final iconSize = compact ? 15.0 : 18.0;
    final constraints = compact
        ? const BoxConstraints.tightFor(width: 30, height: 30)
        : null;
    final padding = compact ? EdgeInsets.zero : null;
    final items = <Widget>[];
    if (overlay.showBubbleButton && widget.onPinToBubble != null) {
      items.add(
        IconButton.filledTonal(
          key: const ValueKey('ptilo_detail_pop_out_bubble_btn'),
          onPressed: widget.onPinToBubble,
          tooltip: '转为悬浮气泡',
          constraints: constraints,
          padding: padding,
          icon: Icon(Icons.picture_in_picture_alt_rounded, size: iconSize),
        ),
      );
    }
    if (overlay.showStyleButton) {
      if (items.isNotEmpty) items.add(const SizedBox(width: 4));
      items.add(
        PtiloDetailStyleSwitcher(
          presentationStyle: widget.presentationStyle,
          sidebarSide: widget.sidebarSide,
          onChangeStyle: widget.onChangeStyle,
        ),
      );
    }
    if (overlay.showCloseButton) {
      if (items.isNotEmpty) items.add(const SizedBox(width: 4));
      items.add(
        IconButton.filledTonal(
          key: const ValueKey('ptilo_detail_top_close_btn'),
          onPressed: widget.onClose,
          tooltip: context.t.ptilo.close,
          constraints: constraints,
          padding: padding,
          icon: Icon(Icons.close, size: iconSize),
        ),
      );
    }
    return items;
  }

  Widget _wrapDetailDanmaku(
    Widget stage, {
    required PtiloArtworkItem art,
    required List<PtiloIllustComment> comments,
  }) {
    final store = widget.settingsStore;
    if (store == null) return stage;
    final cfg = PtiloDanmakuConfig.fromStore(store);
    if (!cfg.enabled || !cfg.showInDetail) return stage;
    final items = <({String text, DanmakuSource source})>[
      for (final cm in comments) (text: cm.comment, source: DanmakuSource.comments),
      for (final tag in art.tags.take(8)) (text: '#$tag', source: DanmakuSource.tags),
    ];
    if (items.isEmpty) return stage;
    final bands = cfg.resolvedVerticalBands();
    return Stack(
      fit: StackFit.expand,
      children: [
        stage,
        Align(
          alignment: Alignment(
            0,
            bands.isEmpty ? -1.0 : (bands.first.$1 * 2 - 1.0),
          ),
          child: PtiloDanmakuOverlay(
            items: items,
            enabledSources: widget.controller.danmakuSources,
            config: cfg,
          ),
        ),
      ],
    );
  }
}
