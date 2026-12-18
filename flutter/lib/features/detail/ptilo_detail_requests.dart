import 'package:flutter/widgets.dart';
import 'package:venire_request_scheduler/venire_request_scheduler.dart';

/// One scope per artwork. Retained tabs may still fill their caches, while
/// only a visible detail is entitled to foreground capacity.
mixin PtiloDetailRequests<T extends StatefulWidget> on State<T> {
  VenireRequestScope? _requests;
  bool _visible = false;

  void loadDetailRequests(VenireRequestScope scope);

  VenireRequestPriority get _ceiling => _visible
      ? VenireRequestPriority.focused
      : VenireRequestPriority.background;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    _visible = TickerMode.valuesOf(context).enabled;
    if (_requests == null) {
      restartDetailRequests();
    } else {
      _requests!.ceiling = _ceiling;
    }
  }

  void restartDetailRequests() {
    _requests?.dispose();
    final scope = _requests = VenireRequestScope(ceiling: _ceiling);
    loadDetailRequests(scope);
  }

  /// Artist lookups may synchronously notify ancestors. A change of focus can
  /// admit them during build, so start their work after the current frame.
  Future<void> prefetchForDetail(
    VenireRequestScope scope,
    Future<void> Function() load,
  ) async {
    try {
      await VenireRequestScheduler.shared.run(
        () => Future<void>.microtask(() async {
          if (mounted && !scope.isDisposed) await load();
        }),
        priority: VenireRequestPriority.background,
        scope: scope,
      );
    } on VenireRequestCancelled {
      // The artwork changed or its detail was closed while waiting.
    }
  }

  @override
  void dispose() {
    _requests?.dispose();
    super.dispose();
  }
}
