import 'dart:math' as math;

import 'package:flutter/gestures.dart';
import 'package:flutter/material.dart';
import 'package:flutter/physics.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// 跨栏 / 推荐卡片共享起点统一标签，供 Feed 卡片、详情推荐微缩图与主画布双向匹配。
String ptiloArtworkOriginTag(PtiloArtworkItem art) =>
    'ptilo_art:${art.sourceId}:${art.id}';

/// 详情页主画布无缝切作品容器：
/// - 负责不同作品切换时的动量连续视差过渡、柔和色彩桥接与跨栏共享元素飞入衔接；
/// - 单图且存在前后相邻作品时，支持在画布上直接水平拖拽手势连续切图（带边界阻尼与速度继承）；
/// - 严格遵循 [VenireMotionTier] 四档自动降级：
///   - `rich`：跨栏共享元素飞行（命中锚点时）+ 临界阻尼视差 + 色彩桥接；
///   - `standard`：临界阻尼视差 + 色彩桥接（跳过 Overlay 飞行层）；
///   - `reduced`：120ms 纯透明交叉淡换，零位移缩放；
///   - `off`：0ms 直切，零控制器与 Ticker 分配。
class PtiloDetailArtworkTransitionCanvas extends StatefulWidget {
  const PtiloDetailArtworkTransitionCanvas({
    super.key,
    required this.artwork,
    required this.child,
    this.direction = 1,
    this.shuttleBuilder,
    this.canSwipePrevious = false,
    this.canSwipeNext = false,
    this.onSwipePrevious,
    this.onSwipeNext,
  });

  final PtiloArtworkItem artwork;
  final Widget child;

  /// 切换方向：`+1` 向下一项/新打开，`-1` 向上一项，`0` 原位淡换。
  final int direction;

  /// 跨栏共享元素飞行时的轻量缩略图构建器（`rich` 档位命中起点锚点时调用）。
  final WidgetBuilder? shuttleBuilder;

  /// 单图画布是否允许水平滑动切换到上一/下一作品（多图作品应传 false，避免与多图轮播冲突）。
  final bool canSwipePrevious;
  final bool canSwipeNext;
  final VoidCallback? onSwipePrevious;
  final VoidCallback? onSwipeNext;

  @override
  State<PtiloDetailArtworkTransitionCanvas> createState() =>
      _PtiloDetailArtworkTransitionCanvasState();
}

class _PtiloDetailArtworkTransitionCanvasState
    extends State<PtiloDetailArtworkTransitionCanvas>
    with TickerProviderStateMixin {
  final GlobalKey _stageKey = GlobalKey();
  AnimationController? _transitionController;
  AnimationController? _dragSettleController;
  VenireSharedFlightHandle? _activeFlight;

  Widget? _exitingChild;
  PtiloArtworkItem? _exitingArtwork;
  late String _activeIdentity;
  int _activeDirection = 1;
  bool _flightCoveringIncoming = false;

  // 水平手势拖拽切作品状态
  double _dragOffsetX = 0.0;
  bool _draggingHorizontal = false;

  static String _identityOf(PtiloArtworkItem art) => '${art.sourceId}:${art.id}';

  @override
  void initState() {
    super.initState();
    _activeIdentity = _identityOf(widget.artwork);
  }

  AnimationController _ensureTransitionController() {
    return _transitionController ??=
        AnimationController.unbounded(vsync: this, value: 1.0)
          ..addStatusListener(_handleTransitionStatus);
  }

  AnimationController _ensureDragSettleController() {
    return _dragSettleController ??=
        AnimationController.unbounded(vsync: this, value: 0.0)
          ..addListener(() {
            if (!mounted) return;
            setState(() => _dragOffsetX = _dragSettleController!.value);
          });
  }

  void _handleTransitionStatus(AnimationStatus status) {
    if ((status == AnimationStatus.completed ||
            status == AnimationStatus.dismissed) &&
        mounted) {
      if (_exitingChild != null || _flightCoveringIncoming) {
        setState(() {
          _exitingChild = null;
          _exitingArtwork = null;
          _flightCoveringIncoming = false;
        });
      }
    }
  }

  Rect? _measureCanvasRect() {
    final renderObj = _stageKey.currentContext?.findRenderObject();
    if (renderObj is! RenderBox || !renderObj.attached || !renderObj.hasSize) {
      return null;
    }
    final topLeft = renderObj.localToGlobal(Offset.zero);
    if (!topLeft.dx.isFinite || !topLeft.dy.isFinite) return null;
    return topLeft & renderObj.size;
  }

  @override
  void didUpdateWidget(
    covariant PtiloDetailArtworkTransitionCanvas oldWidget,
  ) {
    super.didUpdateWidget(oldWidget);
    final nextIdentity = _identityOf(widget.artwork);
    if (nextIdentity == _activeIdentity) return;

    _activeIdentity = nextIdentity;
    _activeFlight?.cancel();
    _activeFlight = null;
    _dragSettleController?.stop();

    final spec = context.venireMotionRole(VenireMotionRole.mediaStage);
    if (spec.isInstant) {
      _transitionController?.stop();
      _exitingChild = null;
      _exitingArtwork = null;
      _flightCoveringIncoming = false;
      _dragOffsetX = 0.0;
      return;
    }

    _exitingChild = oldWidget.child;
    _exitingArtwork = oldWidget.artwork;
    _activeDirection = widget.direction == 0 ? 1 : widget.direction.clamp(-1, 1);

    // 尝试在 rich 档位捕获源卡片（左侧 Feed 或推荐微缩图）的屏幕坐标，执行跨栏弧线飞入。
    final originRegistry = VenireSharedOriginScope.maybeOf(context);
    final currentCanvasRect = _measureCanvasRect();
    final sourceOrigin =
        spec.enableSharedFlight &&
            originRegistry != null &&
            widget.shuttleBuilder != null &&
            _dragOffsetX.abs() < 2.0
        ? originRegistry.measure(
            ptiloArtworkOriginTag(widget.artwork),
            excludeRect: currentCanvasRect,
          )
        : null;

    final startVelocity = (_dragOffsetX.abs() > 2.0)
        ? (_dragOffsetX.abs() / 160.0).clamp(0.5, 4.0)
        : 0.0;
    _dragOffsetX = 0.0;

    final controller = _ensureTransitionController();
    controller.value = 0.0;

    if (sourceOrigin != null) {
      _flightCoveringIncoming = true;
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (!mounted || _identityOf(widget.artwork) != nextIdentity) return;
        final targetRect = _measureCanvasRect();
        if (targetRect == null) {
          if (mounted && _flightCoveringIncoming) {
            setState(() => _flightCoveringIncoming = false);
          }
          return;
        }
        _activeFlight = VenireSharedFlightOverlay.launch(
          context: context,
          sourceRect: sourceOrigin.globalRect,
          targetRect: targetRect,
          sourceRadius: sourceOrigin.borderRadius,
          targetRadius: BorderRadius.circular(24),
          shuttle: widget.shuttleBuilder!(context),
          onArrived: () {
            _activeFlight = null;
            if (mounted && _flightCoveringIncoming) {
              setState(() => _flightCoveringIncoming = false);
            }
          },
        );
        if (_activeFlight == null && mounted && _flightCoveringIncoming) {
          setState(() => _flightCoveringIncoming = false);
        }
      });
    } else {
      _flightCoveringIncoming = false;
    }

    if (spec.enableSpatialTransform) {
      controller.animateWith(
        SpringSimulation(
          spec.spring,
          0.0,
          1.0,
          startVelocity,
          tolerance: const Tolerance(distance: 0.002, velocity: 0.01),
        ),
      );
    } else {
      controller.animateTo(1.0, duration: spec.duration, curve: spec.curve);
    }
  }

  @override
  void dispose() {
    _activeFlight?.cancel();
    _transitionController
      ?..removeStatusListener(_handleTransitionStatus)
      ..dispose();
    _dragSettleController?.dispose();
    super.dispose();
  }

  bool get _canDragHorizontally =>
      (widget.canSwipePrevious && widget.onSwipePrevious != null) ||
      (widget.canSwipeNext && widget.onSwipeNext != null);

  void _onHorizontalDragStart(DragStartDetails details) {
    if (!_canDragHorizontally) return;
    _dragSettleController?.stop();
    _draggingHorizontal = true;
  }

  void _onHorizontalDragUpdate(DragUpdateDetails details) {
    if (!_draggingHorizontal) return;
    final dx = details.delta.dx;
    if (dx == 0) return;
    final next = _dragOffsetX + dx;
    // 无目标方向时施加橡皮筋阻尼（0.24x），避免拖拽生硬卡死
    final canGoRight = widget.canSwipePrevious && widget.onSwipePrevious != null;
    final canGoLeft = widget.canSwipeNext && widget.onSwipeNext != null;
    final resisted = (next > 0 && !canGoRight) || (next < 0 && !canGoLeft)
        ? _dragOffsetX + dx * 0.24
        : next.clamp(-180.0, 180.0);
    setState(() => _dragOffsetX = resisted);
  }

  void _onHorizontalDragEnd(DragEndDetails details) {
    if (!_draggingHorizontal) return;
    _draggingHorizontal = false;
    final velocity = details.primaryVelocity ?? 0.0;
    final width = (_measureCanvasRect()?.width ?? 360.0).clamp(180.0, 1200.0);
    final fraction = _dragOffsetX / width;

    if ((fraction > 0.18 || velocity > 420.0) &&
        widget.canSwipePrevious &&
        widget.onSwipePrevious != null) {
      widget.onSwipePrevious!();
      return;
    }
    if ((fraction < -0.18 || velocity < -420.0) &&
        widget.canSwipeNext &&
        widget.onSwipeNext != null) {
      widget.onSwipeNext!();
      return;
    }

    // 未过阈值：用临界阻尼弹簧平滑弹回原位
    final spec = context.venireMotionRole(VenireMotionRole.mediaStage);
    if (spec.isInstant || !spec.enableSpatialTransform) {
      setState(() => _dragOffsetX = 0.0);
      return;
    }
    final settle = _ensureDragSettleController();
    settle.value = _dragOffsetX;
    settle.animateWith(
      SpringSimulation(
        spec.spring,
        _dragOffsetX,
        0.0,
        (velocity / 12.0).clamp(-600.0, 600.0),
        tolerance: const Tolerance(distance: 0.4, velocity: 2.0),
      ),
    );
  }

  void _onHorizontalDragCancel() {
    if (!_draggingHorizontal) return;
    _draggingHorizontal = false;
    setState(() => _dragOffsetX = 0.0);
  }

  @override
  Widget build(BuildContext context) {
    final spec = context.venireMotionRole(VenireMotionRole.mediaStage);
    final exiting = _exitingChild;
    final controller = _transitionController;

    Widget content;
    if (exiting == null || controller == null || spec.isInstant) {
      content = widget.child;
    } else {
      content = AnimatedBuilder(
        animation: controller,
        builder: (context, child) {
          final t = controller.value.clamp(0.0, 1.0);
          final dir = _activeDirection.toDouble();
          final exitOpacity = (1.0 - (t / 0.65)).clamp(0.0, 1.0);
          // 跨栏飞行覆盖期间稍微延迟底层画布显现，落位最后阶段顺滑融接
          final enterOpacity = _flightCoveringIncoming
              ? ((t - 0.55) / 0.45).clamp(0.0, 1.0)
              : ((t - 0.05) / 0.95).clamp(0.0, 1.0);

          final enterDx = spec.enableSpatialTransform && !_flightCoveringIncoming
              ? dir * spec.slideDistance * (1.0 - t)
              : 0.0;
          final exitDx = spec.enableSpatialTransform
              ? -dir * spec.slideDistance * spec.parallaxExitFactor * t
              : 0.0;
          final enterScale =
              spec.enableSpatialTransform && !_flightCoveringIncoming
              ? spec.enterScale + (1.0 - spec.enterScale) * t
              : 1.0;
          final exitScale = spec.enableSpatialTransform
              ? 1.0 - (1.0 - spec.exitScale) * t
              : 1.0;

          final bridgeColor = _exitingArtwork != null
              ? Color.lerp(
                  _exitingArtwork!.topColor,
                  widget.artwork.topColor,
                  t,
                )
              : null;
          final bridgeAlpha = (1.0 - t) * 0.14;

          return ClipRRect(
            borderRadius: BorderRadius.circular(24),
            child: Stack(
              fit: StackFit.expand,
              children: [
                if (bridgeColor != null && bridgeAlpha > 0.005)
                  IgnorePointer(
                    child: ColoredBox(
                      color: bridgeColor.withValues(alpha: bridgeAlpha),
                    ),
                  ),
                if (exitOpacity > 0.005)
                  IgnorePointer(
                    child: Opacity(
                      opacity: exitOpacity,
                      child: Transform.translate(
                        offset: Offset(exitDx, 0),
                        child: exitScale == 1.0
                            ? exiting
                            : Transform.scale(scale: exitScale, child: exiting),
                      ),
                    ),
                  ),
                Opacity(
                  opacity: math.max(0.0, enterOpacity),
                  child: Transform.translate(
                    offset: Offset(enterDx, 0),
                    child: enterScale == 1.0
                        ? child
                        : Transform.scale(scale: enterScale, child: child),
                  ),
                ),
              ],
            ),
          );
        },
        child: widget.child,
      );
    }

    if (_dragOffsetX.abs() > 0.25) {
      final dragScale = (1.0 - (_dragOffsetX.abs() / 1200.0)).clamp(0.95, 1.0);
      content = Transform.translate(
        offset: Offset(_dragOffsetX, 0),
        child: Transform.scale(scale: dragScale, child: content),
      );
    }

    final keyedStage = KeyedSubtree(key: _stageKey, child: content);
    if (!_canDragHorizontally) return keyedStage;

    return GestureDetector(
      key: const ValueKey('ptilo_detail_artwork_swipe_zone'),
      behavior: HitTestBehavior.translucent,
      dragStartBehavior: DragStartBehavior.down,
      onHorizontalDragStart: _onHorizontalDragStart,
      onHorizontalDragUpdate: _onHorizontalDragUpdate,
      onHorizontalDragEnd: _onHorizontalDragEnd,
      onHorizontalDragCancel: _onHorizontalDragCancel,
      child: keyedStage,
    );
  }
}

/// 详情页 Bento 元数据轻量换场容器：
/// 复用阶段一 [VenireAutoMotion]（`VenireMotionRole.mediaChrome`），
/// 跟随画布切换方向做 8dp 错峰微位移与快速交叉淡换，外壳锚定不动。
class PtiloDetailBentoCardTransition extends StatelessWidget {
  const PtiloDetailBentoCardTransition({
    super.key,
    required this.artworkKey,
    required this.direction,
    required this.staggerIndex,
    required this.child,
  });

  final String artworkKey;
  final int direction;
  final int staggerIndex;
  final Widget child;

  @override
  Widget build(BuildContext context) {
    return VenireAutoMotion(
      role: VenireMotionRole.mediaChrome,
      direction: direction,
      staggerIndex: staggerIndex,
      child: KeyedSubtree(
        key: ValueKey('bento_${artworkKey}_$staggerIndex'),
        child: child,
      ),
    );
  }
}
