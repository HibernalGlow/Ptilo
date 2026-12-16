import 'dart:async';

typedef PtiloWindowStartupTask = Future<void> Function(
  PtiloStartupCancellation cancellation,
);

/// Bounds expensive workspace startup shared by the views in one Flutter engine.
final class PtiloWindowStartupScheduler {
  PtiloWindowStartupScheduler({this.maxConcurrent = 2})
    : assert(maxConcurrent > 0);

  static final instance = PtiloWindowStartupScheduler();

  final int maxConcurrent;
  final List<_StartupJob> _pending = [];
  final Map<String, _StartupJob> _jobsByKey = {};
  int _runningCount = 0;
  int _sequence = 0;
  String? _foregroundSiteKey;

  int get runningCount => _runningCount;
  int get pendingCount => _pending.length;
  String? get foregroundSiteKey => _foregroundSiteKey;

  bool isForegroundSite(String canonicalSiteKey) =>
      _foregroundSiteKey == canonicalSiteKey.trim().toLowerCase();

  void prioritizeSite(String canonicalSiteKey) {
    _foregroundSiteKey = canonicalSiteKey.trim().toLowerCase();
    _pump();
  }

  void prioritizeHomeWindow() {
    _foregroundSiteKey = null;
    _pump();
  }

  Future<void> schedule({
    required Object owner,
    required String key,
    String? siteKey,
    int priority = 0,
    required PtiloWindowStartupTask task,
  }) {
    final existing = _jobsByKey[key];
    if (existing != null && !existing.cancellation.isCancelled) {
      existing.owners.add(owner);
      return existing.completion.future;
    }
    final job = _StartupJob(
      key: key,
      siteKey: siteKey?.trim().toLowerCase(),
      priority: priority,
      sequence: _sequence++,
      task: task,
    )..owners.add(owner);
    _jobsByKey[key] = job;
    _pending.add(job);
    _pump();
    return job.completion.future;
  }

  /// Cancels queued work with no remaining window owner and signals running work.
  void cancelOwner(Object owner) {
    for (final job in List<_StartupJob>.of(_pending)) {
      job.owners.remove(owner);
      if (job.owners.isEmpty) {
        _pending.remove(job);
        _jobsByKey.remove(job.key);
        job.cancellation.cancel();
        if (!job.completion.isCompleted) job.completion.complete();
      }
    }
    for (final job in _jobsByKey.values) {
      if (!_pending.contains(job)) {
        job.owners.remove(owner);
        if (job.owners.isEmpty) job.cancellation.cancel();
      }
    }
    _pump();
  }

  void _pump() {
    while (_runningCount < maxConcurrent && _pending.isNotEmpty) {
      _pending.sort((a, b) {
        final priorityA =
            a.priority +
            (a.siteKey != null && a.siteKey == _foregroundSiteKey ? 1000 : 0);
        final priorityB =
            b.priority +
            (b.siteKey != null && b.siteKey == _foregroundSiteKey ? 1000 : 0);
        final priorityOrder = priorityB.compareTo(priorityA);
        return priorityOrder != 0
            ? priorityOrder
            : a.sequence.compareTo(b.sequence);
      });
      final job = _pending.removeAt(0);
      _runningCount++;
      unawaited(_run(job));
    }
  }

  Future<void> _run(_StartupJob job) async {
    try {
      if (!job.cancellation.isCancelled) await job.task(job.cancellation);
      if (!job.completion.isCompleted) job.completion.complete();
    } catch (error, stackTrace) {
      if (!job.completion.isCompleted) {
        job.completion.completeError(error, stackTrace);
      }
    } finally {
      if (identical(_jobsByKey[job.key], job)) _jobsByKey.remove(job.key);
      _runningCount--;
      _pump();
    }
  }
}

final class PtiloStartupCancellation {
  bool _isCancelled = false;

  bool get isCancelled => _isCancelled;

  void cancel() => _isCancelled = true;
}

final class _StartupJob {
  _StartupJob({
    required this.key,
    required this.siteKey,
    required this.priority,
    required this.sequence,
    required this.task,
  });

  final String key;
  final String? siteKey;
  final int priority;
  final int sequence;
  final PtiloWindowStartupTask task;
  final owners = <Object>{};
  final cancellation = PtiloStartupCancellation();
  final completion = Completer<void>();
}
