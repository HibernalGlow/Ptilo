import 'dart:async';

import 'package:flutter/rendering.dart' show ScrollDirection;

import 'package:flutter/widgets.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';

/// Local Flutter viewport geometry, not the cross-device feed-progress
/// contract (which saves work IDs and may paginate to locate an anchor).
/// Use only for surfaces whose content can be rebuilt without replaying pages.
class PtiloViewportCheckpoint extends StatefulWidget {
  const PtiloViewportCheckpoint({
    super.key,
    required this.client,
    required this.storageId,
    required this.visible,
    required this.resetGeneration,
    required this.builder,
  });

  final PtiloCoreClient client;
  final String? storageId;
  final bool visible;
  final int resetGeneration;
  final Widget Function(ScrollController controller) builder;

  @override
  State<PtiloViewportCheckpoint> createState() =>
      _PtiloViewportCheckpointState();
}

class _PtiloViewportCheckpointState extends State<PtiloViewportCheckpoint> {
  final _scroll = ScrollController();
  double? _userScrollStart;
  bool _superseded = false;
  bool _restoreScheduled = false;
  double? _pendingRestore;
  double? _coveredOffset;
  Future<void> _writes = Future.value();
  Object? _readRequest;

  @override
  void initState() {
    super.initState();
    _read();
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    _scheduleRestore();
  }

  @override
  void didUpdateWidget(covariant PtiloViewportCheckpoint oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.storageId != widget.storageId ||
        oldWidget.client != widget.client) {
      _pendingRestore = null;
      _coveredOffset = null;
      _userScrollStart = null;
      _superseded = false;
      _read(resetIfMissing: oldWidget.storageId != null);
    } else if (oldWidget.visible && !widget.visible) {
      _userScrollStart = null;
      if (_scroll.hasClients && _scroll.position.hasContentDimensions) {
        final position = _scroll.position;
        _coveredOffset = position.pixels.clamp(
          position.minScrollExtent,
          position.maxScrollExtent,
        );
      }
    } else if (!oldWidget.visible && widget.visible) {
      // A docked detail can reflow the covered feed to fewer rows. Use the
      // pre-overlay offset when the original viewport comes back.
      _pendingRestore ??= _coveredOffset;
      _coveredOffset = null;
    }
    if (oldWidget.resetGeneration != widget.resetGeneration) _remember(0);
    _scheduleRestore();
  }

  Future<void> _read({bool resetIfMissing = false}) async {
    final id = widget.storageId;
    final request = _readRequest = Object();
    if (id == null) return;
    try {
      await _writes;
      if (!mounted || _readRequest != request) return;
      final snapshot = await widget.client.getWorkspaceSession(id);
      if (!mounted || _readRequest != request || _superseded) return;
      final value = snapshot['pixels'];
      _pendingRestore = value is num && value.isFinite && value >= 0
          ? value.toDouble()
          : resetIfMissing
          ? 0
          : null;
      _scheduleRestore();
    } catch (_) {
      // Browsing remains available when the local store is unavailable.
    }
  }

  void _scheduleRestore() {
    if (_pendingRestore == null ||
        _restoreScheduled ||
        !widget.visible ||
        !TickerMode.valuesOf(context).enabled) {
      return;
    }
    _restoreScheduled = true;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      _restoreScheduled = false;
      final offset = _pendingRestore;
      if (!mounted ||
          !widget.visible ||
          offset == null ||
          !TickerMode.valuesOf(context).enabled ||
          !_scroll.hasClients) {
        return;
      }
      final position = _scroll.position;
      // A loading placeholder may be much shorter than the actual page.
      // Never persist a temporary layout clamp over the saved viewport.
      if (!position.hasContentDimensions || offset > position.maxScrollExtent) {
        return;
      }
      _pendingRestore = null;
      if ((position.pixels - offset).abs() > .01) position.jumpTo(offset);
    });
    WidgetsBinding.instance.ensureVisualUpdate();
  }

  void _remember(double pixels) {
    _superseded = true;
    _pendingRestore = null;
    _coveredOffset = null;
    final id = widget.storageId;
    final client = widget.client;
    if (id == null || !pixels.isFinite || pixels < 0) return;
    // Serialize writes so a slower old position cannot overwrite a reset.
    _writes = _writes.then((_) async {
      try {
        await client.saveWorkspaceSession(
          workspaceId: id,
          snapshot: {'pixels': pixels},
        );
      } catch (_) {
        // Keep live state if local storage is temporarily unavailable.
      }
    });
  }

  bool _onScroll(ScrollNotification notification) {
    if (notification.depth != 0 ||
        notification.metrics.axis != Axis.vertical ||
        !widget.visible ||
        !TickerMode.valuesOf(context).enabled) {
      return false;
    }
    if ((notification is ScrollStartNotification &&
            notification.dragDetails != null) ||
        (notification is UserScrollNotification &&
            notification.direction != ScrollDirection.idle)) {
      _userScrollStart ??= notification.metrics.pixels;
      _superseded = true;
      _pendingRestore = null;
    }
    final start = _userScrollStart;
    if (notification is ScrollEndNotification && start != null) {
      _userScrollStart = null;
      final metrics = notification.metrics;
      final offset = metrics.pixels.clamp(
        metrics.minScrollExtent,
        metrics.maxScrollExtent,
      );
      if ((start - offset).abs() > .01) _remember(offset);
    }
    return false;
  }

  @override
  void dispose() {
    _scroll.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) =>
      NotificationListener<ScrollMetricsNotification>(
        onNotification: (notification) {
          if (notification.depth == 0) _scheduleRestore();
          return false;
        },
        child: NotificationListener<ScrollNotification>(
          onNotification: _onScroll,
          child: widget.builder(_scroll),
        ),
      );
}
