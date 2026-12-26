part of 'ptilo_workspace_controller.dart';

class _RankingCollection {
  _RankingCollection(this.presetId, this.source);
  final String source;
  final String presetId;
  bool stopped = false;
  Timer? _timer;
  Completer<void>? _wake;

  Future<void> waitUntil(int deadline) async {
    final wait = deadline - DateTime.now().millisecondsSinceEpoch;
    if (wait <= 0 || stopped) return;
    final wake = _wake = Completer<void>();
    _timer = Timer(Duration(milliseconds: wait), wake.complete);
    await wake.future;
    _wake = null;
  }

  void stop() {
    stopped = true;
    _timer?.cancel();
    if (_wake?.isCompleted == false) _wake!.complete();
  }
}

/// 本地热度榜采集任务控制（对齐 CMP `PresetRankingHost` 的暂停 / 取消 / 续采 / 补采 / 历史版本）。
/// 全部经 Rust `local_ranking.run.*` / `local_ranking.revisions.list` 真后端执行。
extension PtiloWorkspaceLocalRankingRunActions on PtiloWorkspaceController {
  static const _activeStatuses = {
    'QUEUED',
    'DISCOVERING',
    'UPDATING',
    'PAUSED',
    'PARTIAL',
  };

  /// 最近一次任务状态；null 表示从未采集。
  String? get localRankingRunStatus => localRankingRun?['status'] as String?;

  /// 任务处于可续采 / 可控制状态。
  bool get localRankingRunControllable =>
      _activeStatuses.contains(localRankingRunStatus) &&
      !(localRankingRunStatus == 'PARTIAL' &&
          localRankingRun?['autoResume'] == false);

  bool get collectingLocalRanking => _rankingCollection != null;

  /// 主按钮文案：对齐 CMP `primaryLabel`。
  String localRankingPrimaryLabel(PtiloSearchPreset preset) {
    if (localRankingRunControllable) return '继续采集';
    if ((preset.collectedCount ?? localRankingTotalCount) == 0) return '首次补采';
    return '立即更新';
  }

  bool collectingRankingFor(String presetId) =>
      _rankingCollection?.presetId == presetId;

  bool collectingVisibleRanking(String presetId) =>
      collectingRankingFor(presetId) &&
      _rankingCollection?.source == rankingSiteFor(presetId);

  Future<void> refreshLocalRankingRun(
    String presetId, {
    bool resumePending = false,
  }) async {
    if (!isLiveBackend) return;
    final account = activeAccountId;
    final generation = _rankingPages.generation;
    final site = rankingSiteFor(presetId);
    if (site == 'all_prisma') return;
    final res = await _safeCall(
      () => client.localRankingRunStatusRust(presetId, sourceId: site),
    );
    if (_disposed ||
        activeAccountId != account ||
        _rankingPages.generation != generation ||
        activeSearchPresetId != presetId ||
        res == null) {
      return;
    }
    final run = res['run'];
    localRankingRun = run is Map ? run.cast<String, Object?>() : null;
    _notifyWorkspaceListeners();
    if (resumePending &&
        localRankingRun?['autoResume'] == true &&
        localRankingRun?['id'] is String) {
      await _driveLocalRankingCollect(presetId, pending: localRankingRun);
    }
  }

  /// action: `pause` / `resume` / `cancel`。
  Future<void> controlLocalRankingRun(String presetId, String action) async {
    if (!isLiveBackend) return;
    final site = rankingSiteFor(presetId);
    if (site == 'all_prisma') return;
    final res = await _safeCall(
      () => client.controlLocalRankingRunRust(presetId, action, sourceId: site),
    );
    if (_disposed) return;
    if (res?['changed'] == true &&
        action != 'resume' &&
        _rankingCollection?.source == site &&
        collectingRankingFor(presetId)) {
      _rankingCollection?.stop();
    }
    if (activeSearchPresetId != presetId || site != rankingSiteFor(presetId)) {
      return;
    }
    final run = res?['run'];
    if (run is Map) localRankingRun = run.cast<String, Object?>();
    _notifyWorkspaceListeners();
  }

  /// 自定义范围补采（from/to 为 `yyyy-MM-dd`；unrestricted 表示不限时间）。
  /// 页预算由 Rust 读取预设配置，Dart 只驱动续采循环。
  Future<void> backfillLocalRankingForPreset(
    String presetId, {
    String? fromDate,
    String? toDate,
    bool unrestricted = false,
  }) => _driveLocalRankingCollect(
    presetId,
    mode: 'BACKFILL',
    fromDate: unrestricted ? null : fromDate,
    toDate: unrestricted ? null : toDate,
    unrestricted: unrestricted,
    resumeFirst: false,
  );

  /// Rust decides which checkpoint is safe to continue. Waits are interruptible.
  Future<void> _driveLocalRankingCollect(
    String presetId, {
    String mode = 'INCREMENTAL',
    String? fromDate,
    String? toDate,
    bool unrestricted = false,
    bool resumeFirst = true,
    Map<String, Object?>? pending,
  }) async {
    if (_disposed || collectingLocalRanking || !isLiveBackend) return;
    final source = rankingSiteFor(presetId);
    if (source == 'all_prisma') return;
    final driver = _rankingCollection = _RankingCollection(presetId, source);
    var collected = false;
    final account = activeAccountId;
    bool running() =>
        !_disposed && !driver.stopped && activeAccountId == account;
    bool visible() =>
        activeSearchPresetId == presetId && rankingSiteFor(presetId) == source;
    lastLocalRankingError = null;
    _notifyWorkspaceListeners();
    try {
      final preset = searchPresets.where((p) => p.id == presetId).firstOrNull;

      var next = pending;
      while (running()) {
        final retryAt = (next?['retryAt'] as num?)?.toInt();
        if (retryAt != null) {
          await driver.waitUntil(retryAt);
          if (!running()) break;
        }
        final credentials = sourceRegistry.credentialsFor(source);
        final res = await client.collectLocalRankingPresetRust(
          sourceId: preset == null ? null : source,
          credentials: source == 'pixiv'
              ? null
              : {
                  'username': credentials.username,
                  'userId': credentials.userId,
                  'apiKey': credentials.apiKey,
                  'cookie': credentials.cookie,
                  'customBaseUrl': credentials.customBaseUrl.trim().isNotEmpty
                      ? credentials.customBaseUrl
                      : sourceRegistry.byId(source)?.descriptor.baseUrl,
                  'allowNsfw': credentials.allowNsfw,
                },
          presetId: presetId,
          query: preset?.query,
          mode: mode,
          fromDate: fromDate,
          toDate: toDate,
          unrestricted: unrestricted,
          resume: next != null || resumeFirst,
          autoResumeRunId: next?['id'] as String?,
        );
        if (!running()) break;
        final raw = res['run'];
        final run = raw is Map ? raw.cast<String, Object?>() : null;
        if (res['skipped'] == true) {
          if (visible() && run != null) localRankingRun = run;
          break;
        }
        if (visible()) localRankingRun = run;
        final count = (res['totalCount'] as num?)?.toInt() ?? 0;
        collected = true;
        if (visible()) {
          _rankingPages.collected = count;
        }
        final idx = searchPresets.indexWhere((p) => p.id == presetId);
        if (idx >= 0) {
          searchPresets[idx] = searchPresets[idx].copyWith(
            collectedCount: (res['presetTotal'] as num?)?.toInt() ?? count,
            unreadNewCount: 0,
          );
        }
        _notifyWorkspaceListeners();
        if (run?['autoResume'] != true || run?['id'] is! String) break;
        next = run;
      }
    } catch (e) {
      if (running() && visible()) lastLocalRankingError = '$e';
    } finally {
      // The collection response is only a preview in default order.
      // Refresh in place so the existing waterfall & scroll position are never destroyed.
      if (collected &&
          !_disposed &&
          activeAccountId == account &&
          activeSearchPresetId == presetId &&
          (visible() || rankingSiteFor(presetId) == 'all_prisma')) {
        await _requestLocalRankingPage(
          presetId,
          refreshInPlace: localRankingItems.isNotEmpty,
        );
        if (!_disposed && visible()) {
          syncSpecialPanelAvatar(SpecialPanelKind.localRanking);
        }
      }
      _rankingCollection = null;
      if (!_disposed) _notifyWorkspaceListeners();
    }
  }

  Future<List<Map<String, Object?>>> listLocalRankingRevisions(
    String presetId,
  ) async {
    if (!isLiveBackend) return const [];
    final res = await _safeCall(
      () => client.listLocalRankingRevisionsRust(presetId),
    );
    final items = res?['items'];
    if (items is! List) return const [];
    return [
      for (final i in items)
        if (i is Map) i.cast<String, Object?>(),
    ];
  }

  Future<void> loadLocalRankingConfig(String presetId) async {
    if (!isLiveBackend) return;
    final res = await _safeCall(() => client.localRankingConfigRust(presetId));
    final cfg = res?['config'];
    localRankingConfig = cfg is Map ? cfg.cast<String, Object?>() : null;
    _notifyWorkspaceListeners();
  }

  /// 只提交变更字段；以 Rust 钳制后的返回值为准。
  Future<void> saveLocalRankingConfig(
    String presetId,
    Map<String, Object?> patch,
  ) async {
    if (!isLiveBackend) return;
    final res = await _safeCall(
      () => client.saveLocalRankingConfigRust(presetId, patch),
    );
    final cfg = res?['config'];
    if (cfg is Map) localRankingConfig = cfg.cast<String, Object?>();
    _notifyWorkspaceListeners();
    if (res != null) scheduleDebouncedCloudAutoSync();
  }

  /// 导出当前已加载榜单（对齐 CMP `exportPresetRankingCsv/Json`）。
  String exportLocalRankingCsv() {
    String esc(String v) => '"${v.replaceAll('"', '""')}"';
    final rows = <String>['rank,id,title,author,bookmarks,views'];
    for (var i = 0; i < localRankingItems.length; i++) {
      final a = localRankingItems[i];
      rows.add(
        '${i + 1},${a.id},${esc(a.title)},${esc(a.artistName)},${a.bookmarkCount},${a.totalViews}',
      );
    }
    return rows.join('\n');
  }

  String exportLocalRankingJson() =>
      const JsonEncoder.withIndent('  ').convert([
        for (var i = 0; i < localRankingItems.length; i++)
          {
            'rank': i + 1,
            'id': localRankingItems[i].id,
            'title': localRankingItems[i].title,
            'author': localRankingItems[i].artistName,
            'bookmarks': localRankingItems[i].bookmarkCount,
            'views': localRankingItems[i].totalViews,
          },
      ]);
}
