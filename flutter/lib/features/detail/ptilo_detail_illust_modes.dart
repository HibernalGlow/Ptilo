import 'dart:math' as math;

import 'package:flutter/gestures.dart';
import 'package:flutter/material.dart';
import 'package:flutter/physics.dart';
import 'package:flutter/services.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_side_detail/venire_side_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/detail/ptilo_danmaku_overlay.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_artwork_transition.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_bento_cards.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_more_menu.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_presentation.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_ugoira_player.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_toolbar_config.dart';
import 'package:ptilo_flutter/features/detail/ptilo_external_detail_widgets.dart';

import 'package:ptilo_flutter/features/detail/ptilo_side_detail_settings.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_extra_dialogs.dart';
import 'package:ptilo_flutter/features/search/ptilo_collection_filter_bar.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

import 'translation/ptilo_detail_translation_scope.dart';
import 'ptilo_site_detail.dart';

part 'ptilo_detail_illust_layout.dart';
part 'ptilo_detail_illust_gestures.dart';
part 'ptilo_detail_illust_danmaku.dart';
part 'ptilo_detail_related_focus_layout.dart';

/// Ptilo 侧栏详情多图：宽于此值用内嵌标签页，否则缩略条（复用既有紧凑断点 640）。
const double ptiloSideDetailTabsMinWidth = 640;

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
    this.belowImageTabs,
    this.moduleTabs,
    required this.controller,
    this.settingsStore,
    this.detailContextId = PtiloDetailContextIds.other,
    required this.presentationStyle,
    required this.sidebarSide,
    required this.sidebarPinned,
    this.danmakuEnabled = false,
    required this.isPhone,
    required this.onChangeStyle,
    required this.onTogglePinned,
    this.onPinToBubble,
    this.onToggleDanmaku,
    this.onCustomizeToolbar,
    required this.onClose,
    required this.onOpenArtwork,
    required this.onOpenArtist,
    this.onOpenSeries,
    required this.onOpenTagSearch,
    required this.onOpenReader,
    this.onSearchTagFromMenu,
    this.initialPage = 0,
    this.onPageChanged,
    this.onOpenFullComments,
    this.onOpenCommentUser,
    this.moreMenuBuilder,
    this.moreMenuItemsBuilder,
    this.moreContextMenuBuilder,
    this.onSelectMoreAction,
    this.commentsOverride,
    this.relatedOverride,
    this.captionOverride,
    this.booruMetaOverride,
    this.mediaPageBuilder,
    this.transitionDirection = 1,
    this.onSwitchPreviousArtwork,
    this.onSwitchNextArtwork,
  });

  final PtiloArtworkItem artwork;
  final Widget? belowImageTabs;
  final Widget? moduleTabs;
  final PtiloWorkspaceController controller;
  final PtiloSettingsStore? settingsStore;
  final String detailContextId;
  final PtiloDetailPresentationStyle presentationStyle;
  final PtiloDetailSidebarSide sidebarSide;
  final bool sidebarPinned;
  final bool danmakuEnabled;
  final bool isPhone;
  final void Function(PtiloDetailPresentationStyle, PtiloDetailSidebarSide)
  onChangeStyle;
  final VoidCallback onTogglePinned;
  final VoidCallback? onPinToBubble;
  final VoidCallback? onToggleDanmaku;
  final VoidCallback? onCustomizeToolbar;
  final VoidCallback onClose;
  final ValueChanged<PtiloArtworkItem> onOpenArtwork;
  final VoidCallback onOpenArtist;
  final VoidCallback? onOpenSeries;
  final ValueChanged<String> onOpenTagSearch;
  final ValueChanged<String>? onSearchTagFromMenu;
  final void Function(int page) onOpenReader;
  final int initialPage;
  final ValueChanged<int>? onPageChanged;
  final VoidCallback? onOpenFullComments;
  final void Function(int userId, String userName)? onOpenCommentUser;
  final PopupMenuItemBuilder<String>? moreMenuBuilder;
  final List<VenireMoreMenuItem> Function(BuildContext context)?
  moreMenuItemsBuilder;
  final PtiloDetailMoreMenuSpec Function(BuildContext context)?
  moreContextMenuBuilder;
  final ValueChanged<String>? onSelectMoreAction;
  final List<PtiloIllustComment>? commentsOverride;
  final List<PtiloArtworkItem>? relatedOverride;
  final String? captionOverride;
  final PtiloBooruExtensionMeta? booruMetaOverride;
  final Widget? Function(BuildContext context, int pageIndex)? mediaPageBuilder;
  final int transitionDirection;
  final VoidCallback? onSwitchPreviousArtwork;
  final VoidCallback? onSwitchNextArtwork;

  @override
  State<PtiloIllustInspectorPane> createState() =>
      _PtiloIllustInspectorPaneState();
}

class _PtiloIllustInspectorPaneState extends State<PtiloIllustInspectorPane>
    with TickerProviderStateMixin {
  late int _activePage;
  late final AnimationController _settle;
  late final AnimationController _boostController;
  AnimationController? _aspectRatioController;
  late double _displayAspectRatio;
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

  void _animateAspectRatioTo(double targetRaw) {
    final target = targetRaw.clamp(0.35, 3.0);
    if ((_displayAspectRatio - target).abs() < 0.01) {
      _displayAspectRatio = target;
      return;
    }
    final spec = context.venireMotionRole(VenireMotionRole.mediaStage);
    if (spec.isInstant || !spec.enableSpatialTransform) {
      _aspectRatioController?.stop();
      _displayAspectRatio = target;
      _invalidateSpatialLayout();
      return;
    }
    final ctrl = _aspectRatioController ??=
        AnimationController.unbounded(vsync: this, value: _displayAspectRatio)
          ..addListener(() {
            final next = _aspectRatioController!.value.clamp(0.35, 3.0);
            if ((next - _displayAspectRatio).abs() > 0.0005) {
              _displayAspectRatio = next;
              _invalidateSpatialLayout();
            }
          });
    final velocity = ctrl.isAnimating ? ctrl.velocity : 0.0;
    ctrl.animateWith(
      SpringSimulation(
        spec.spring,
        _displayAspectRatio,
        target,
        velocity,
        tolerance: const Tolerance(distance: 0.002, velocity: 0.01),
      ),
    );
  }

  @override
  void initState() {
    super.initState();
    _displayAspectRatio = widget.artwork.aspectRatio.clamp(0.35, 3.0);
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
    if (widget.controller.isLiveBackend &&
        widget.artwork.sourceId != 'telegram' &&
        widget.artwork.sourceId != 'x' &&
        widget.artwork.artistId.isNotEmpty) {
      final artistId = widget.artwork.artistId;
      final artistName = widget.artwork.artistName;
      final seedTags = widget.artwork.tags;
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (!mounted || widget.artwork.artistId != artistId) return;
        widget.controller.loadArtistRelated(artistId, seedTags: seedTags);
        if (artistId.startsWith('booru:') ||
            !widget.controller.sourceCapabilities.isPixivBacked(
              widget.artwork.sourceId,
            )) {
          widget.controller.resolveArtistIdentity(artistId, name: artistName);
        }
      });
    }
  }

  @override
  void didUpdateWidget(covariant PtiloIllustInspectorPane oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.artwork.id != widget.artwork.id ||
        oldWidget.artwork.sourceId != widget.artwork.sourceId) {
      _boostController.value = 0;
      _dragLock = SpatialAxisLock.none;
      _bottomPullActive = false;
      _relatedBoost = false;
      _showRelatedFocusStage = false;
      _activePage = widget.initialPage.clamp(
        0,
        math.max(0, widget.artwork.pageCount - 1),
      );
      _viewerSwipeProgress = 0.0;
      // 切作品时若空间轴处于展开态，平滑回正而非瞬间清零跳变
      if (_expandX > 0.01 || _expandY > 0.01 || _flipProgress > 0.01) {
        _animateAxes(x: 0, y: 0, flip: 0);
      } else {
        _settle.stop();
        _expandX = 0.0;
        _expandY = 0.0;
        _flipProgress = 0.0;
      }
      _animateAspectRatioTo(widget.artwork.aspectRatio);
      if (widget.controller.isLiveBackend &&
          widget.artwork.sourceId != 'telegram' &&
          widget.artwork.sourceId != 'x' &&
          widget.artwork.artistId.isNotEmpty) {
        final artistId = widget.artwork.artistId;
        final artistName = widget.artwork.artistName;
        final seedTags = widget.artwork.tags;
        WidgetsBinding.instance.addPostFrameCallback((_) {
          if (!mounted || widget.artwork.artistId != artistId) return;
          widget.controller.loadArtistRelated(artistId, seedTags: seedTags);
          if (artistId.startsWith('booru:') ||
              !widget.controller.sourceCapabilities.isPixivBacked(
                widget.artwork.sourceId,
              )) {
            widget.controller.resolveArtistIdentity(artistId, name: artistName);
          }
        });
      }
    }
  }

  @override
  void dispose() {
    _settle.dispose();
    _boostController.dispose();
    _aspectRatioController?.dispose();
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
    // 轮播经 CenteredMediaCarousel.activePage 受控同步，无需手动驱动控制器。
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

  List<String> _mediaPages() {
    final art = widget.artwork;
    final external = widget.controller.externalDetailMedia(art);
    if (external != null) return external.pages;
    final detailUrls =
        widget.controller.detailCache[art.detailCacheKey]?.pageUrls;
    final pages = detailUrls != null && detailUrls.isNotEmpty
        ? detailUrls
        : art.resolvedMediaUrls;
    if (art.videoUrls.isEmpty) return pages;
    return [...pages, ...art.videoUrls.where((url) => !pages.contains(url))];
  }

  void _openMediaPage(int index) {
    // 视频页与图片页同一条阅读器泳道：不再单独 push 一个播放器页面。
    widget.onOpenReader(index);
  }

  @override
  Widget build(BuildContext context) {
    final c = widget.controller;
    final art = c.detailedArtwork(widget.artwork);
    final scheme = Theme.of(context).colorScheme;
    final detail = c.detailCache[art.detailCacheKey];
    final pageUrls = _mediaPages();
    final media = c.externalDetailMedia(art);
    final videoUrls = media?.videoUrls ?? art.videoUrls;
    final headers = {...art.mediaHeaders, ...?media?.headers};
    final totalPages = media != null || videoUrls.isNotEmpty
        ? math.max(1, pageUrls.length)
        : math.max(1, math.max(pageUrls.length, art.pageCount));
    final comments =
        widget.commentsOverride ??
        c.commentsCache[art.detailCacheKey] ??
        const <PtiloIllustComment>[];
    final related =
        widget.relatedOverride ??
        c.relatedCache[art.detailCacheKey] ??
        const <PtiloArtworkItem>[];
    final extExtras = c.externalExtrasCache[art.detailCacheKey];
    final caption = ptiloDetailPlainCaption(
      widget.captionOverride ??
          extExtras?.cleanedCaption ??
          detail?.caption ??
          art.caption,
    );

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
          // CarouselView.weighted [1, 8, 1] 主视口约占 0.8
          ? math.max(1.0, fullWidth * 0.8 - 10)
          : fullWidth;
      if (decodeWidth == lastDecodeWidth && _sideFirst == lastSideFirst) {
        return mediaStage!;
      }
      lastDecodeWidth = decodeWidth;
      lastSideFirst = _sideFirst;

      final previewUrl = detail?.summary.previewUrl;
      final cover = previewUrl != null && previewUrl.isNotEmpty
          ? previewUrl
          : art.previewUrl;
      final videoCover = videoUrls.contains(cover) ? '' : cover;
      Widget pageTile(int idx) {
        final isFocused = idx == _activePage;
        final customMedia = widget.mediaPageBuilder?.call(context, idx);
        if (customMedia != null) {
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
            child: customMedia,
          );
          if (totalPages <= 1) return card;
          return Padding(
            padding: const EdgeInsets.symmetric(horizontal: 5),
            child: card,
          );
        }
        final url = idx < pageUrls.length ? pageUrls[idx] : art.previewUrl;
        final isVideo = videoUrls.contains(url);
        final imageUrl = isVideo ? videoCover : url;
        final tileFit = totalPages > 1 ? BoxFit.cover : BoxFit.contain;
        final imageBody = imageUrl.isNotEmpty
            ? PtiloAsyncImage(
                url: imageUrl,
                thumbnailUrl:
                    (!isVideo && idx == 0 && art.cardThumbnailUrl.isNotEmpty)
                    ? art.cardThumbnailUrl
                    : null,
                priority: isFocused
                    ? PtiloImageLoadPriority.focused
                    : PtiloImageLoadPriority.high,
                client: c.client,
                headers: headers,
                fallbackIcon: Icons.broken_image_outlined,
                // Expressive 轮播：铺满轮播项并裁切，项宽变化只改变露出区域。
                fit: tileFit,
                decodeLogicalWidth: decodeWidth,
                fallbackTopColor: scheme.surfaceContainerHigh,
                fallbackBottomColor: scheme.surfaceContainer,
              )
            : ColoredBox(
                color: scheme.surfaceContainerHigh.withValues(alpha: 0.65),
              );
        // 多图时由 VenireDetailMediaView / CenteredMediaCarousel(focusBeforeOpen: true)
        // 统一处理「先聚焦再进阅读器」，避免双重 GestureDetector 冲突；单图直接点击进阅读器。
        final image = idx == 0 && !isVideo
            ? ptiloDetailPreview(
                art,
                c,
                imageBody,
                settingsStore: widget.settingsStore,
                fit: tileFit,
              )
            : imageBody;
        final imageKey = ValueKey('ptilo_detail_image_$idx');
        final rawImage = totalPages > 1
            ? KeyedSubtree(key: imageKey, child: image)
            : GestureDetector(
                key: imageKey,
                behavior: HitTestBehavior.opaque,
                onTap: () => _openMediaPage(idx),
                child: image,
              );
        final cardChild = isVideo
            ? Stack(
                fit: StackFit.expand,
                children: [
                  rawImage,
                  Center(
                    child: VenireExpressiveThemeBridge(
                      child: M3EIconButton(
                        tooltip: context.t.ptilo.start,
                        semanticLabel: context.t.ptilo.start,
                        variant: M3EIconButtonVariant.tonal,
                        icon: const Icon(Icons.play_arrow_rounded),
                        onPressed: () =>
                            isFocused ? _openMediaPage(idx) : _selectPage(idx),
                      ),
                    ),
                  ),
                ],
              )
            : (idx == 0 && extExtras != null && extExtras.notes.isNotEmpty)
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

      final store = widget.settingsStore;

      // 多图轮播的滑动配置来自设置存储；必须在 ListenableBuilder 内重新读取，
      // 否则修改「按滑动距离连续翻页」后当前详情页不会实时生效。
      Widget buildMainStage() {
        final mediaConfig = loadPtiloSideDetailConfig(
          widget.settingsStore,
          tabsMinWidth: ptiloSideDetailTabsMinWidth,
        );
        final thumbSettings = loadPtiloThumbnailBarSettings(
          widget.settingsStore,
        );
        return totalPages > 1
            ? VenireDetailMediaView(
                key: const ValueKey('ptilo_detail_media_pager'),
                mediaKey: '${art.sourceId}:${art.id}',
                config: mediaConfig,
                thumbnailSettings: thumbSettings,
                pageCount: totalPages,
                initialPage: _activePage,
                pageLabel: (i) => context.t.ptilo.detail_page_n(n: i + 1),
                indicatorSemanticsLabel: (active, total) => '$active/$total',
                customizeTooltip: '定制多图缩略图底栏',
                onOpenCustomization: store == null
                    ? null
                    : () =>
                          showPtiloThumbnailBarCustomizeDialog(context, store),
                onPageChanged: (idx) {
                  if (idx != _activePage && mounted) {
                    setState(() => _activePage = idx);
                    widget.onPageChanged?.call(idx);
                  }
                },
                onOpenPage: _openMediaPage,
                thumbnailBuilder: (context, idx) {
                  final url = idx < pageUrls.length
                      ? pageUrls[idx]
                      : art.previewUrl;
                  final cover = videoUrls.contains(url) ? videoCover : url;
                  return cover.isNotEmpty
                      ? PtiloAsyncImage(
                          url: cover,
                          client: c.client,
                          headers: headers,
                          isThumbnail: true,
                          decodeLogicalWidth: 120,
                          fit: BoxFit.cover,
                          fallbackTopColor: scheme.surfaceContainerHigh,
                          fallbackBottomColor: scheme.surfaceContainer,
                        )
                      : ColoredBox(
                          color: scheme.surfaceContainerHigh.withValues(
                            alpha: 0.65,
                          ),
                        );
                },
                pageBuilder: (context, idx, _) => pageTile(idx),
              )
            : pageTile(0);
      }

      final wrappedStage = ListenableBuilder(
        listenable: widget.settingsStore ?? _spatialFrame,
        builder: (ctx, _) =>
            _wrapDetailDanmaku(buildMainStage(), art: art, comments: comments),
      );

      final allowSwipeSwitchArtwork = loadPtiloDetailSwipeSwitchArtwork(
        widget.settingsStore,
      );
      final transitionedStage = PtiloDetailArtworkTransitionCanvas(
        key: const ValueKey('ptilo_detail_artwork_transition_canvas'),
        artwork: art,
        direction: widget.transitionDirection,
        canSwipePrevious:
            allowSwipeSwitchArtwork &&
            totalPages <= 1 &&
            widget.onSwitchPreviousArtwork != null,
        canSwipeNext:
            allowSwipeSwitchArtwork &&
            totalPages <= 1 &&
            widget.onSwitchNextArtwork != null,
        onSwipePrevious: widget.onSwitchPreviousArtwork,
        onSwipeNext: widget.onSwitchNextArtwork,
        shuttleBuilder: (ctx) {
          final thumbUrl = art.cardThumbnailUrl.isNotEmpty
              ? art.cardThumbnailUrl
              : art.previewUrl;
          return thumbUrl.isNotEmpty
              ? PtiloAsyncImage(
                  url: thumbUrl,
                  client: c.client,
                  headers: headers,
                  isThumbnail: true,
                  fit: BoxFit.cover,
                  fallbackTopColor: art.topColor,
                  fallbackBottomColor: art.bottomColor,
                )
              : ColoredBox(color: art.topColor);
        },
        child: KeyedSubtree(
          key: ValueKey('ptilo_detail_artwork_stage_${art.sourceId}_${art.id}'),
          child: wrappedStage,
        ),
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
          child: transitionedStage,
        ),
      );
    }

    Widget buildIdentityCard({bool showCompactHeader = true}) {
      final isExternalArtist =
          art.artistId.startsWith('booru:') ||
          !c.sourceCapabilities.isPixivBacked(art.sourceId);
      return PtiloDetailIdentityActionCard(
        artwork: art,
        controller: c,
        isBookmarked: isBookmarked,
        isKept: isKept,
        isFollowed: isFollowed,
        showCompactHeader: showCompactHeader,
        showDragOut: loadPtiloDetailCustomization(widget.settingsStore)
            .resolveForContext(widget.detailContextId)
            .showDragOut,
        seriesTitle: detail?.summary.seriesTitle ?? art.seriesTitle,
        onOpenSeries: widget.onOpenSeries,
        onOpenArtist: widget.onOpenArtist,
        resolvedPixivUserId: isExternalArtist
            ? c.resolvedPixivUserIdForArtist(art.artistId)
            : null,
        onOpenPixivArtist: isExternalArtist
            ? () => c.openPixivForExternalArtist(
                art.artistId,
                displayName: art.artistName,
              )
            : null,
        onToggleFollow: () => c.toggleFollowArtist(
          art.artistId,
          artistName: art.artistName,
          avatarUrl: art.authorAvatarUrl,
        ),
        onDownload: () => c.enqueueDownload(art, context: context),
        onToggleBookmark: () => c.toggleBookmark(art),
        onToggleKeep: () => c.toggleKeep(art),
        onOpenReader: () => _openMediaPage(_activePage),
        isWatchLater:
            c.sourceCapabilities.isPixivBacked(art.sourceId) &&
            art.numericId > 0 &&
            c.watchLaterItems.any((item) => item.workId == art.numericId),
        onToggleWatchLater:
            c.sourceCapabilities.isPixivBacked(art.sourceId) &&
                art.numericId > 0
            ? () => c.toggleWatchLater(art)
            : null,
      );
    }

    final tagsCard = buildSiteTags(
      context,
      art,
      c,
      widget.onOpenTagSearch,
      widget.onSearchTagFromMenu ?? widget.onOpenTagSearch,
      settingsStore: widget.settingsStore,
    );
    final statsCard = withSiteMetadata(
      context,
      art,
      PtiloDetailStatsCaptionCard(
        artwork: art,
        totalPages: totalPages,
        caption: caption,
        dtextMarkdown: extExtras?.dtextCaptionMarkdown,
        onOpenOriginalUrl: () => c.openArtworkInBrowser(art),
      ),
      c,
      onOpenSearch: widget.onSearchTagFromMenu ?? widget.onOpenTagSearch,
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
      onOpenUser: widget.onOpenCommentUser,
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
      if (art.artistId.trim().isEmpty) return const SizedBox.shrink();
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

    // 多图切页已内嵌到画布（VenireDetailMediaView），不再挂外部缩略 dock。
    const Widget? thumbDock = null;

    // 多图：顶部缩略条与「展图」按钮已移除（切页内嵌到画布）；单图保留作品胶囊。
    Widget buildTopThumbnailDockBar() => totalPages > 1
        ? const SizedBox.shrink()
        : PtiloDetailThumbnailDockBar(
            artwork: art,
            pageCount: totalPages,
            activePage: _activePage,
            pageUrls: pageUrls,
            client: c.client,
            onSelectPage: _selectPage,
            onRestoreToFull: _collapseAllAxes,
          );

    Widget buildGestureQuickStrip(PtiloDetailZoneConfig toolbarConfig) =>
        Listener(
          onPointerSignal: (event) => _onScrollSignal(event, fromCanvas: false),
          child: GestureDetector(
            key: const ValueKey('ptilo_detail_quick_strip_gesture'),
            dragStartBehavior: DragStartBehavior.down,
            behavior: HitTestBehavior.opaque,
            onVerticalDragStart: (_) => _beginDrag(fromCanvas: false),
            onVerticalDragUpdate: (d) =>
                _updateDrag(d.delta.dy, horizontal: false),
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
              onOpenReader: () => _openMediaPage(_activePage),
              onToggleExpand: () =>
                  _hasAnyExpandedAxis ? _collapseAllAxes() : _animateAxes(y: 1),
              toolbarConfig: toolbarConfig,
              presentationStyle: widget.presentationStyle,
              sidebarSide: widget.sidebarSide,
              sidebarPinned: widget.sidebarPinned,
              danmakuEnabled: widget.danmakuEnabled,
              onTogglePinned: widget.onTogglePinned,
              onPinToBubble: widget.onPinToBubble,
              onChangeStyle: widget.onChangeStyle,
              onToggleDanmaku: widget.onToggleDanmaku,
              onClose: widget.onClose,
              onCustomize: widget.onCustomizeToolbar,
              moreMenuBuilder: widget.moreMenuBuilder,
              moreMenuItemsBuilder: widget.moreMenuItemsBuilder,
              moreContextMenuBuilder: widget.moreContextMenuBuilder,
              onSelectMoreAction: widget.onSelectMoreAction,
            ),
          ),
        );

    Widget buildBody(BuildContext ctx) {
      final toolbarConfig = loadPtiloDetailCustomization(widget.settingsStore)
          .resolveForContext(widget.detailContextId);
      return Focus(
        autofocus: !widget.isPhone,
        onKeyEvent: _handleDetailKey,
        child: _buildDetailLayout(
          ctx,
          art: art,
          pageUrls: pageUrls,
          totalPages: totalPages,
          related: related,
          toolbarConfig: toolbarConfig,
          buildCanvas: buildCanvas,
          buildGestureQuickStrip: () => buildGestureQuickStrip(toolbarConfig),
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
    }

    final store = widget.settingsStore;
    if (store == null) return buildBody(context);
    return ListenableBuilder(
      listenable: store,
      builder: (ctx, _) => buildBody(ctx),
    );
  }
}
