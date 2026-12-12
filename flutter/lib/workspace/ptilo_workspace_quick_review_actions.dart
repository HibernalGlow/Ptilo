part of 'ptilo_workspace_controller.dart';

extension PtiloWorkspaceQuickReviewActions on PtiloWorkspaceController {
  int get _activeReviewAccountId =>
      accounts.where((a) => a.isActive).firstOrNull?.userId ?? 0;

  bool get quickReviewReady =>
      _quickReviewLoadedAccountId == _activeReviewAccountId;

  Future<void> syncQuickReviewForActiveAccount() async {
    final accountId = _activeReviewAccountId;
    final generation = ++_quickReviewLoadGeneration;
    unawaited(syncBubblesForActiveAccount());
    _quickReviewLoadedAccountId = null;
    if (quickReview.accountId != accountId) quickReviewWorks = const [];
    // Never write a fresh in-memory snapshot over storage we couldn't read.
    quickReview.onPersistState = null;
    bool isCurrent() =>
        !_disposed &&
        generation == _quickReviewLoadGeneration &&
        accountId == _activeReviewAccountId;
    try {
      await quickReview.pendingPersistence;
      if (!isCurrent()) return;
      final loaded = await client.loadQuickReviewStateRust(
        accountId: accountId,
      );
      if (!isCurrent()) return;
      quickReview.restoreFromJson(
        _reviewState(loaded, accountId),
        accountId: accountId,
      );
      if (!isCurrent()) return;
      quickReview.onPersistState = (accountId, state) async {
        await client.saveQuickReviewStateRust(
          accountId: accountId,
          state: state,
        );
        scheduleQuickReviewAutoSync();
      };
      _quickReviewLoadedAccountId = accountId;
      if (loaded['recoveredFromBackup'] == true) {
        lastBackendError = 'Quick Review snapshot recovered from backup';
      }
    } catch (error) {
      if (isCurrent()) {
        lastBackendError = '$error';
        quickReview.setExternalError('$error');
      }
    } finally {
      if (isCurrent()) _notifyWorkspaceListeners();
    }
  }

  Map<String, Object?>? _reviewState(
    Map<String, Object?> loaded,
    int accountId,
  ) {
    final state = loaded['state'];
    if (loaded['accountId'] != accountId ||
        !loaded.containsKey('state') ||
        (state != null && state is! Map<String, Object?>)) {
      throw const FormatException('Invalid Quick Review snapshot response');
    }
    return state as Map<String, Object?>?;
  }

  Future<void> _runRustReviewAction(
    Future<void> Function(int accountId, bool Function() isCurrent) action,
  ) async {
    if (_disposed || !quickReviewReady || quickReview.busy) return;
    final accountId = _activeReviewAccountId;
    final generation = _quickReviewLoadGeneration;
    bool isCurrent() =>
        !_disposed &&
        accountId == _activeReviewAccountId &&
        generation == _quickReviewLoadGeneration;
    quickReview.setBusy(true);
    quickReview.setExternalError(null);
    try {
      // UI snapshots already queued must not overwrite a newer Rust batch.
      await quickReview.pendingPersistence;
      if (isCurrent()) await action(accountId, isCurrent);
    } catch (error) {
      if (isCurrent()) quickReview.setExternalError('$error');
    } finally {
      if (!_disposed) {
        quickReview.setBusy(false);
        if (isCurrent()) _notifyWorkspaceListeners();
      }
    }
  }

  Future<void> _applyReviewResponse(
    Map<String, Object?> data,
    int accountId,
    bool Function() isCurrent,
  ) async {
    if (!isCurrent()) return;
    final loaded = await client.loadQuickReviewStateRust(accountId: accountId);
    if (!isCurrent()) return;
    final state = _reviewState(loaded, accountId);
    final rawWorks = data['works'];
    final summaries = [
      if (rawWorks is List)
        for (final raw in rawWorks.whereType<Map<String, Object?>>())
          _reviewSummary(raw),
    ];
    final batch = data['currentBatch'];
    final ids = (batch is Map ? batch['workIds'] : null) as List?;
    final byId = {
      for (final work in knownArtworksPool) work.id: work,
      for (final work in quickReviewWorks) work.id: work,
    };
    final fetched = summaries.map((s) => '${s.id}').toSet();
    // The engine returns only IDs for a restored/saved batch. Resolve those
    // without starting a new batch or replacing its progress.
    if (ids != null) {
      final missing = ids
          .map((id) => '$id')
          .where((id) => !byId.containsKey(id) && !fetched.contains(id))
          .map(int.tryParse)
          .whereType<int>()
          .toList();
      for (var i = 0; i < missing.length; i += 6) {
        final group = missing.skip(i).take(6);
        final details = await Future.wait(
          group.map((id) async {
            try {
              return (await client.getIllustrationDetail(id)).summary;
            } catch (_) {
              return null;
            }
          }),
        );
        if (!isCurrent()) return;
        summaries.addAll(details.whereType<PtiloIllustSummary>());
      }
    }
    for (final work in _mapSummaries(
      summaries.where((s) => s.id != 0).toList(),
    )) {
      byId[work.id] = work;
    }
    quickReviewWorks = [
      for (final id in ids ?? const [])
        if (byId['$id'] case final work?) work,
    ];
    syncSpecialPanelAvatar(SpecialPanelKind.quickReview);
    quickReview.restoreFromJson(state, accountId: accountId);
    quickReview.setExternalError(data['error'] as String?);
  }

  PtiloIllustSummary _reviewSummary(Map<String, Object?> raw) {
    final id = raw['id'] ?? raw['workId'];
    return PtiloIllustSummary.fromJson({
      ...raw,
      'id': id is num ? id : int.tryParse('$id'),
      if (raw['previewUrl'] == null || raw['previewUrl'] == '')
        'previewUrl': raw['coverUrl'],
      'type': raw['type'] ?? raw['workType'],
    });
  }

  Future<void> restoreQuickReviewWorks() async {
    final batch = quickReview.currentBatch;
    if (batch == null) {
      if (quickReviewWorks.isNotEmpty) {
        quickReviewWorks = const [];
        _notifyWorkspaceListeners();
      }
      return;
    }
    final matchesCurrent =
        quickReviewWorks.length == batch.workIds.length &&
        Iterable<int>.generate(batch.workIds.length)
            .every((i) => quickReviewWorks[i].id == batch.workIds[i]);
    if (matchesCurrent) return;
    await startQuickReviewFromRust();
  }

  Future<void> startQuickReviewFromRust({bool refresh = false}) =>
      _runRustReviewAction((accountId, isCurrent) async {
        final data = await client.quickReviewStartRust(
          accountId: accountId,
          refresh: refresh,
        );
        await _applyReviewResponse(data, accountId, isCurrent);
        if (refresh || data['changed'] == true) {
          scheduleQuickReviewAutoSync();
        }
      });

  Future<bool> saveQuickReviewPreferences(QuickReviewPreferences preferences) =>
      saveQuickReviewPreferencePatch(preferences.toJson(), refill: true);

  Future<bool> saveQuickReviewBatchSize(int size) =>
      saveQuickReviewPreferencePatch({'batchSize': size});

  Future<bool> saveQuickReviewPreferencePatch(
    Map<String, Object?> preferences, {
    bool refill = false,
  }) async {
    var acknowledged = false;
    await _runRustReviewAction((accountId, isCurrent) async {
      final saved = await client.quickReviewSavePreferencesRust(
        accountId: accountId,
        preferences: preferences,
      );
      acknowledged = true;
      scheduleQuickReviewAutoSync();
      if (!isCurrent()) return;
      var data = saved;
      if (refill && saved['currentBatch'] == null) {
        try {
          data = await client.quickReviewStartRust(
            accountId: accountId,
            refresh: true,
          );
        } catch (error) {
          // A failed refill must not roll back already saved preferences.
          data = {...saved, 'error': '$error'};
        }
      }
      await _applyReviewResponse(data, accountId, isCurrent);
    });
    return acknowledged;
  }

  Future<void> previousQuickReviewFromRust() =>
      _runRustReviewAction((accountId, isCurrent) async {
        final data = await client.quickReviewPreviousBatchRust(
          accountId: accountId,
        );
        await _applyReviewResponse(data, accountId, isCurrent);
        scheduleQuickReviewAutoSync();
      });

  Future<void> advanceQuickReviewFromRust() =>
      _runRustReviewAction((accountId, isCurrent) async {
        final data = await client.quickReviewAdvanceRust(accountId: accountId);
        await _applyReviewResponse(data, accountId, isCurrent);
        scheduleQuickReviewAutoSync();
      });

  Future<void> completeQuickReviewFromRust({required bool autoAdvance}) =>
      _runRustReviewAction((accountId, isCurrent) async {
        final completed = await client.quickReviewMarkBatchReadRust(
          accountId: accountId,
        );
        if (!isCurrent()) return;
        Map<String, Object?> data = completed;
        if (autoAdvance) {
          try {
            data = await client.quickReviewAdvanceRust(accountId: accountId);
          } catch (error) {
            // Keep the read marks even when the next source request fails.
            data = {...completed, 'error': '$error'};
          }
        }
        await _applyReviewResponse(data, accountId, isCurrent);
        scheduleQuickReviewAutoSync();
      });
}
