part of 'ptilo_detail_illust_modes.dart';

extension _PtiloIllustGestures on _PtiloIllustInspectorPaneState {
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
        if (open) _openMediaPage(_activePage);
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
    if (event.logicalKey == LogicalKeyboardKey.arrowLeft &&
        widget.onSwitchPreviousArtwork != null) {
      widget.onSwitchPreviousArtwork!();
      return KeyEventResult.handled;
    }
    if (event.logicalKey == LogicalKeyboardKey.arrowRight &&
        widget.onSwitchNextArtwork != null) {
      widget.onSwitchNextArtwork!();
      return KeyEventResult.handled;
    }
    return KeyEventResult.ignored;
  }
}
