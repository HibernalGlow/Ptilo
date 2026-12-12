part of 'ptilo_workspace_controller.dart';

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
      _activeStatuses.contains(localRankingRunStatus);

  /// 主按钮文案：对齐 CMP `primaryLabel`。
  String localRankingPrimaryLabel(PtiloSearchPreset preset) {
    if (localRankingRunControllable) return '继续采集';
    if ((preset.collectedCount ?? localRankingTotalCount) == 0) return '首次补采';
    return '立即更新';
  }

  Future<void> refreshLocalRankingRun(String presetId) async {
    if (!isLiveBackend) return;
    final res = await _safeCall(
      () => client.localRankingRunStatusRust(presetId),
    );
    final run = res?['run'];
    localRankingRun = run is Map ? run.cast<String, Object?>() : null;
    _notifyWorkspaceListeners();
  }

  /// action: `pause` / `resume` / `cancel`。
  Future<void> controlLocalRankingRun(String presetId, String action) async {
    if (!isLiveBackend) return;
    final res = await _safeCall(
      () => client.controlLocalRankingRunRust(presetId, action),
    );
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

  /// 自动续采驱动（对齐 CMP 调度）：PARTIAL/page_budget 立即续采；
  /// PAUSED + retryAt 等到点后续采；其余终态或用户手动暂停/取消即停止。
  Future<void> _driveLocalRankingCollect(
    String presetId, {
    String mode = 'INCREMENTAL',
    String? fromDate,
    String? toDate,
    bool unrestricted = false,
    bool resumeFirst = true,
    int maxRounds = 50,
  }) async {
    if (collectingLocalRanking || !isLiveBackend) return;
    collectingLocalRanking = true;
    lastLocalRankingError = null;
    _notifyWorkspaceListeners();
    try {
      final preset = searchPresets.where((p) => p.id == presetId).firstOrNull;
      var resume = resumeFirst;
      for (var round = 0; round < maxRounds; round++) {
        final res = await client.collectLocalRankingPresetRust(
          presetId: presetId,
          query: preset?.query,
          mode: mode,
          fromDate: fromDate,
          toDate: toDate,
          unrestricted: unrestricted,
          resume: resume,
        );
        resume = true;
        localRankingTotalCount = (res['totalCount'] as num?)?.toInt() ?? 0;
        localRankingItems = _mapLocalRankingItems(res['items']);
        syncSpecialPanelAvatar(SpecialPanelKind.localRanking);
        final run = res['run'];
        if (run is Map) localRankingRun = run.cast<String, Object?>();
        _notifyWorkspaceListeners();
        final status = localRankingRun?['status'] as String?;
        final reason = localRankingRun?['reason'] as String?;
        if (status == 'PARTIAL' && reason == 'page_budget') continue;
        final retryAt = (localRankingRun?['retryAt'] as num?)?.toInt();
        if (status == 'PAUSED' && retryAt != null) {
          final wait = retryAt - DateTime.now().millisecondsSinceEpoch;
          if (wait > 0) await Future<void>.delayed(Duration(milliseconds: wait));
          // 等待期间用户可能手动暂停/取消：以最新状态为准。
          await refreshLocalRankingRun(presetId);
          final latest = localRankingRun;
          if (latest?['status'] != 'PAUSED' ||
              (latest?['retryAt'] as num?)?.toInt() != retryAt) {
            break;
          }
          continue;
        }
        break;
      }
      final idx = searchPresets.indexWhere((p) => p.id == presetId);
      if (idx >= 0) {
        searchPresets[idx] = searchPresets[idx].copyWith(
          collectedCount: localRankingTotalCount,
          unreadNewCount: 0,
        );
      }
    } catch (e) {
      lastLocalRankingError = '$e';
    } finally {
      collectingLocalRanking = false;
      _notifyWorkspaceListeners();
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
