import 'package:flutter/scheduler.dart';
import 'package:flutter/widgets.dart';

/// Tracks active full-screen detail overlays (e.g. [PtiloDetailOverlayHost]) so
/// mobile bottom Dock scaffolds automatically hide while a detail view is open,
/// regardless of whether the host is Gallery, X, Telegram, or a future site.
final class PtiloBottomDockSuppressionController extends ChangeNotifier {
  final Set<Object> _tokens = <Object>{};
  bool _notifyScheduled = false;
  bool _disposed = false;
  bool _lastNotifiedSuppressed = false;

  bool get isSuppressed => _tokens.isNotEmpty;

  void acquire(Object token) {
    final wasSuppressed = isSuppressed;
    _tokens.add(token);
    if (!wasSuppressed && isSuppressed) {
      _notifySafely();
    }
  }

  void release(Object token) {
    final wasSuppressed = isSuppressed;
    if (_tokens.remove(token) && wasSuppressed && !isSuppressed) {
      _notifySafely();
    }
  }

  void _notifySafely() {
    if (_disposed) return;
    if (SchedulerBinding.instance.schedulerPhase ==
        SchedulerPhase.persistentCallbacks) {
      if (_notifyScheduled) return;
      _notifyScheduled = true;
      WidgetsBinding.instance.addPostFrameCallback((_) {
        _notifyScheduled = false;
        if (_disposed || _lastNotifiedSuppressed == isSuppressed) return;
        _lastNotifiedSuppressed = isSuppressed;
        notifyListeners();
      });
      SchedulerBinding.instance.ensureVisualUpdate();
    } else {
      _lastNotifiedSuppressed = isSuppressed;
      notifyListeners();
    }
  }

  @override
  void dispose() {
    _disposed = true;
    _tokens.clear();
    super.dispose();
  }
}

/// Exposes [PtiloBottomDockSuppressionController] to descendant detail hosts so
/// opening a non-docked detail overlay suppresses the mobile bottom Dock bar
/// automatically.
class PtiloBottomDockSuppressionScope extends InheritedWidget {
  const PtiloBottomDockSuppressionScope({
    super.key,
    required this.controller,
    required super.child,
  });

  final PtiloBottomDockSuppressionController controller;

  static PtiloBottomDockSuppressionController? maybeOf(BuildContext context) =>
      context
          .dependOnInheritedWidgetOfExactType<PtiloBottomDockSuppressionScope>()
          ?.controller;

  @override
  bool updateShouldNotify(PtiloBottomDockSuppressionScope oldWidget) =>
      oldWidget.controller != controller;
}
