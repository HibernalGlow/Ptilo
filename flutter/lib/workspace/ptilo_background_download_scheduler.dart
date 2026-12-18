import 'dart:async';
import 'dart:collection';

import 'package:flutter/foundation.dart';

class _ScheduledDownloadJob {
  _ScheduledDownloadJob({
    required this.key,
    required this.task,
    required this.completer,
    this.onStart,
    this.shouldRetry,
    this.onRetry,
  });

  final String key;
  final Future<void> Function() task;
  final Completer<void> completer;
  final VoidCallback? onStart;
  final bool Function(Object error)? shouldRetry;
  final void Function(int attempt, Object error)? onRetry;
}

/// 后台下载有界并发调度器：
/// - 统一控制单图/多图/外站/续传下载的并发槽位（避免无界并发打满网络或触发 429）；
/// - 同 key 自动去重，等待槽位期间保持 queued，获得槽位时回调 `onStart`；
/// - 支持可配置指数退避重试与排队中任务即时取消。
class PtiloBackgroundDownloadScheduler {
  PtiloBackgroundDownloadScheduler({
    int maxConcurrent = 3,
    int maxRetries = 2,
    this.baseRetryDelay = const Duration(milliseconds: 650),
    this.onStateChanged,
  }) : _maxConcurrent = maxConcurrent.clamp(1, 8),
       _maxRetries = maxRetries.clamp(0, 5);

  int _maxConcurrent;
  int _maxRetries;
  Duration baseRetryDelay;
  final VoidCallback? onStateChanged;

  bool _disposed = false;
  final Queue<_ScheduledDownloadJob> _queue = Queue<_ScheduledDownloadJob>();
  final Map<String, Future<void>> _inFlightByKey = <String, Future<void>>{};
  final Set<String> _activeKeys = <String>{};
  final Set<String> _cancelledKeys = <String>{};

  int get maxConcurrent => _maxConcurrent;
  set maxConcurrent(int value) {
    final clamped = value.clamp(1, 8);
    if (_maxConcurrent == clamped) return;
    _maxConcurrent = clamped;
    _pump();
  }

  int get maxRetries => _maxRetries;
  set maxRetries(int value) {
    _maxRetries = value.clamp(0, 5);
  }

  int get activeCount => _activeKeys.length;
  int get queuedCount => _queue.length;
  bool get hasPendingWork => _activeKeys.isNotEmpty || _queue.isNotEmpty;

  bool isTracked(String key) => _inFlightByKey.containsKey(key);
  bool isQueued(String key) => _queue.any((job) => job.key == key);
  bool isActive(String key) => _activeKeys.contains(key);

  /// 将任务提交至后台调度队列；若同 [key] 已在排队或执行中则复用现有 Future。
  Future<void> schedule(
    String key,
    Future<void> Function() task, {
    VoidCallback? onStart,
    bool Function(Object error)? shouldRetry,
    void Function(int attempt, Object error)? onRetry,
  }) {
    if (_disposed) return Future<void>.value();
    final existing = _inFlightByKey[key];
    if (existing != null) return existing;

    _cancelledKeys.remove(key);
    final completer = Completer<void>();
    final job = _ScheduledDownloadJob(
      key: key,
      task: task,
      completer: completer,
      onStart: onStart,
      shouldRetry: shouldRetry,
      onRetry: onRetry,
    );
    _inFlightByKey[key] = completer.future;
    _queue.addLast(job);
    onStateChanged?.call();
    _pump();
    return completer.future;
  }

  /// 取消指定任务：若仍在队列中立即移除并完成；若正在执行则禁止后续自动重试。
  bool cancel(String key) {
    if (!_inFlightByKey.containsKey(key)) return false;
    _cancelledKeys.add(key);
    _ScheduledDownloadJob? removed;
    for (final job in _queue) {
      if (job.key == key) {
        removed = job;
        break;
      }
    }
    if (removed != null) {
      _queue.remove(removed);
      _inFlightByKey.remove(key);
      _cancelledKeys.remove(key);
      if (!removed.completer.isCompleted) {
        removed.completer.complete();
      }
      onStateChanged?.call();
    }
    return true;
  }

  void _pump() {
    if (_disposed) return;
    var startedAny = false;
    while (_activeKeys.length < _maxConcurrent && _queue.isNotEmpty) {
      final job = _queue.removeFirst();
      if (_cancelledKeys.remove(job.key)) {
        _inFlightByKey.remove(job.key);
        if (!job.completer.isCompleted) job.completer.complete();
        startedAny = true;
        continue;
      }
      _activeKeys.add(job.key);
      startedAny = true;
      unawaited(_runJob(job));
    }
    if (startedAny) onStateChanged?.call();
  }

  Future<void> _runJob(_ScheduledDownloadJob job) async {
    try {
      job.onStart?.call();
      var attempt = 0;
      while (true) {
        try {
          await job.task();
          break;
        } catch (error) {
          final canRetry =
              !_disposed &&
              !_cancelledKeys.contains(job.key) &&
              attempt < _maxRetries &&
              (job.shouldRetry?.call(error) ?? true);
          if (!canRetry) rethrow;
          attempt++;
          job.onRetry?.call(attempt, error);
          if (baseRetryDelay > Duration.zero) {
            final factor = 1 << (attempt - 1);
            final delayMs = (baseRetryDelay.inMilliseconds * factor).clamp(
              0,
              10000,
            );
            await Future<void>.delayed(Duration(milliseconds: delayMs));
          }
          if (_disposed || _cancelledKeys.contains(job.key)) break;
        }
      }
      if (!job.completer.isCompleted) job.completer.complete();
    } catch (error, stackTrace) {
      if (!job.completer.isCompleted) {
        job.completer.completeError(error, stackTrace);
      }
    } finally {
      _activeKeys.remove(job.key);
      _cancelledKeys.remove(job.key);
      _inFlightByKey.remove(job.key);
      onStateChanged?.call();
      _pump();
    }
  }

  void dispose() {
    _disposed = true;
    while (_queue.isNotEmpty) {
      final job = _queue.removeFirst();
      _inFlightByKey.remove(job.key);
      if (!job.completer.isCompleted) job.completer.complete();
    }
    _cancelledKeys.addAll(_activeKeys);
  }
}
