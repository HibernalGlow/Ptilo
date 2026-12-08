import 'dart:ui';

import 'package:flutter/foundation.dart';
import 'package:flutter/scheduler.dart';

/// Diagnostic only: no callback registration in normal builds. Samples Flutter
/// work, not panel refresh rate or the presentation time of a physical frame.
class PtiloFrameSampler {
  static const enabled =
      bool.fromEnvironment('PTILO_FRAME_TRACE') && !kDebugMode;
  static const _windowSize = 120;

  int _targetHz = 0;
  final _window = <FrameTiming>[];

  void setTarget(int hz) {
    if (!enabled || _targetHz == hz) return;
    final binding = SchedulerBinding.instance;
    if (_targetHz != 0) binding.removeTimingsCallback(_collect);
    _window.clear();
    _targetHz = hz;
    if (hz != 0) binding.addTimingsCallback(_collect);
  }

  void _collect(List<FrameTiming> batch) {
    for (final frame in batch) {
      _window.add(frame);
      if (_window.length < _windowSize) continue;
      final budgetUs = 1000000 / _targetHz;
      final over = _window
          .where(
            (f) =>
                f.buildDuration.inMicroseconds > budgetUs ||
                f.rasterDuration.inMicroseconds > budgetUs,
          )
          .length;
      double p95(Duration Function(FrameTiming) phase) {
        final times = _window.map((f) => phase(f).inMicroseconds).toList()
          ..sort();
        return times[(0.95 * times.length).ceil() - 1] / 1000;
      }

      debugPrint(
        'PtiloFrame targetHz=$_targetHz samples=$_windowSize '
        'buildP95ms=${p95((f) => f.buildDuration).toStringAsFixed(2)} '
        'rasterP95ms=${p95((f) => f.rasterDuration).toStringAsFixed(2)} '
        'totalP95ms=${p95((f) => f.totalSpan).toStringAsFixed(2)} '
        'overStageBudget=$over',
      );
      _window.clear();
    }
  }
}
