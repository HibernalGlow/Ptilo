import 'dart:async';

import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/shell/ptilo_window_startup_scheduler.dart';

void main() {
  test(
    'bounds active startup work and cancels an unowned queued job',
    () async {
      final scheduler = PtiloWindowStartupScheduler(maxConcurrent: 2);
      final gate = Completer<void>();
      final activeOwners = [Object(), Object()];
      final queuedOwner = Object();
      var active = 0;
      var maximumActive = 0;

      Future<void> gatedTask(PtiloStartupCancellation cancellation) async {
        active++;
        if (active > maximumActive) maximumActive = active;
        try {
          await gate.future;
          if (cancellation.isCancelled) return;
        } finally {
          active--;
        }
      }

      final first = scheduler.schedule(
        owner: activeOwners[0],
        key: 'first',
        task: gatedTask,
      );
      final second = scheduler.schedule(
        owner: activeOwners[1],
        key: 'second',
        task: gatedTask,
      );
      final queued = scheduler.schedule(
        owner: queuedOwner,
        key: 'queued',
        task: (_) async => fail('cancelled job must not run'),
      );

      expect(scheduler.runningCount, 2);
      expect(scheduler.pendingCount, 1);
      scheduler.cancelOwner(queuedOwner);
      expect(scheduler.pendingCount, 0);

      gate.complete();
      await Future.wait([first, second, queued]);
      expect(maximumActive, 2);
      expect(scheduler.runningCount, 0);
    },
  );

  test(
    'merges duplicate work and starts the focused site before older work',
    () async {
      final scheduler = PtiloWindowStartupScheduler(maxConcurrent: 1);
      final gate = Completer<void>();
      final order = <String>[];
      final blocker = scheduler.schedule(
        owner: Object(),
        key: 'blocker',
        task: (_) => gate.future,
      );
      final lowOwner = Object();
      final highOwner = Object();
      final low = scheduler.schedule(
        owner: lowOwner,
        key: 'low',
        siteKey: 'danbooru',
        task: (_) async => order.add('danbooru'),
      );
      final high = scheduler.schedule(
        owner: highOwner,
        key: 'high',
        siteKey: 'telegram',
        task: (_) async => order.add('telegram'),
      );
      scheduler.prioritizeSite('telegram');

      final duplicateOwner = Object();
      var duplicateRuns = 0;
      final mergedOne = scheduler.schedule(
        owner: duplicateOwner,
        key: 'merged',
        task: (_) async {
          duplicateRuns++;
          await gate.future;
        },
      );
      final mergedTwo = scheduler.schedule(
        owner: Object(),
        key: 'merged',
        task: (_) async => duplicateRuns += 100,
      );
      expect(identical(mergedOne, mergedTwo), isTrue);
      scheduler.cancelOwner(duplicateOwner);

      gate.complete();
      await Future.wait([blocker, low, high, mergedOne]);
      expect(order, ['telegram', 'danbooru']);
      expect(duplicateRuns, 1);
    },
  );
}
