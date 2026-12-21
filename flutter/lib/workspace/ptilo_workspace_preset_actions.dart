part of 'ptilo_workspace_controller.dart';

extension PtiloWorkspacePresetActions on PtiloWorkspaceController {
  List<PtiloSearchPreset> get activeSourceSearchPresets =>
      presetsForSite(activeSearchSourceId);

  List<PtiloSearchPreset> presetsForSite(String sourceId) {
    final id = ptiloCanonicalSiteKey(sourceId);
    return [
      for (final preset in searchPresets)
        if (id == 'all_prisma' ||
            ptiloCanonicalSiteKey(preset.providerId) == id)
          preset,
    ];
  }

  String get _defaultPresetProviderId {
    final active = activeSearchSourceId.trim();
    if (active.isEmpty || active == 'all_prisma') return 'pixiv';
    return active;
  }

  Future<void> saveSearchPreset({
    required String name,
    required String query,
    bool autoCheck = true,
    String? updatePresetId,
    String? providerId,
  }) async {
    final trimmedQuery = query.trim();
    if (trimmedQuery.isEmpty) return;
    final finalName = name.trim().isEmpty ? trimmedQuery : name.trim();
    final nowMs = DateTime.now().millisecondsSinceEpoch;
    PtiloSearchPreset saved;
    if (updatePresetId != null) {
      final idx = searchPresets.indexWhere((p) => p.id == updatePresetId);
      if (idx >= 0) {
        saved = searchPresets[idx].copyWith(
          name: finalName,
          query: trimmedQuery,
          providerId: providerId ?? searchPresets[idx].providerId,
          autoCheckEnabled: autoCheck,
          hideAi: searchHideAi,
          hideR18: searchHideR18,
          sort: searchSort,
          updatedAt: nowMs,
        );
        activeSearchPresetId = updatePresetId;
        await updateSearchPreset(saved);
        return;
      }
    }
    final id = 'preset_${DateTime.now().microsecondsSinceEpoch}';
    saved = PtiloSearchPreset(
      id: id,
      name: finalName,
      query: trimmedQuery,
      providerId: (providerId != null && providerId.trim().isNotEmpty)
          ? providerId.trim()
          : _defaultPresetProviderId,
      autoCheckEnabled: autoCheck,
      hideAi: searchHideAi,
      hideR18: searchHideR18,
      sort: searchSort,
      updatedAt: nowMs,
    );
    searchPresets.insert(0, saved);
    activeSearchPresetId = id;
    _notifyWorkspaceListeners();
    if (isLiveBackend) {
      await _safeCall(() => client.saveSearchPresetRust(_presetToJson(saved)));
      scheduleDebouncedCloudAutoSync();
    }
  }

  void applySearchPreset(PtiloSearchPreset preset) {
    final source = ptiloCanonicalSiteKey(preset.providerId);
    if (source != activeSearchSourceId) {
      unawaited(selectSearchSource(source, refresh: false));
    }
    activeSearchPresetId = preset.id;
    searchHideAi = preset.hideAi;
    searchHideR18 = preset.hideR18;
    searchSort = preset.sort;
    final start = preset.startDate?.trim();
    final end = preset.endDate?.trim();
    if ((start != null && start.isNotEmpty) ||
        (end != null && end.isNotEmpty)) {
      searchTimeRange = 'custom';
      searchStartDate = (start == null || start.isEmpty) ? null : start;
      searchEndDate = (end == null || end.isEmpty) ? null : end;
    } else {
      searchTimeRange = 'all';
      searchStartDate = null;
      searchEndDate = null;
    }
    searchNoticeCode = null;
    _pendingSearchNoticeCode = null;
    final idx = searchPresets.indexWhere((p) => p.id == preset.id);
    if (idx >= 0 && searchPresets[idx].unreadNewCount > 0) {
      searchPresets[idx] = searchPresets[idx].copyWith(unreadNewCount: 0);
    }
    if (isLiveBackend) {
      _safeCall(() => client.markSearchPresetReadRust(preset.id));
    }
    setSearchQuery(preset.query, triggerExternal: false);
    executeRemoteSearch(refresh: true);
  }

  Future<void> toggleSearchPresetAutoCheck(String presetId) async {
    final idx = searchPresets.indexWhere((p) => p.id == presetId);
    if (idx < 0) return;
    final updated = searchPresets[idx].copyWith(
      autoCheckEnabled: !searchPresets[idx].autoCheckEnabled,
    );
    searchPresets[idx] = updated;
    _notifyWorkspaceListeners();
    if (isLiveBackend) {
      await _safeCall(
        () => client.saveSearchPresetRust(_presetToJson(updated)),
      );
      scheduleDebouncedCloudAutoSync();
    }
  }

  /// 整条写回预设（编辑对话框使用），保留筛选/日期等全部字段。
  Future<void> updateSearchPreset(PtiloSearchPreset updated) async {
    final idx = searchPresets.indexWhere((p) => p.id == updated.id);
    if (idx < 0 || updated.query.trim().isEmpty) return;
    final previous = searchPresets[idx];
    final source = ptiloCanonicalSiteKey(updated.providerId);
    final changed = source != ptiloCanonicalSiteKey(previous.providerId);
    if (changed) {
      updated = updated.copyWith(
        providerId: source,
        collectedCount: 0,
        unreadNewCount: 0,
        lastKnownCount: 0,
        lastCheckedAt: 0,
      );
      if (collectingRankingFor(updated.id)) _rankingCollection?.stop();
      if (activeSearchPresetId == updated.id) {
        _resetLocalRankingPages();
        localRankingRun = null;
        lastLocalRankingError = null;
      }
    }
    final stamped = updated.copyWith(
      updatedAt: DateTime.now().millisecondsSinceEpoch,
    );
    searchPresets[idx] = stamped;
    _notifyWorkspaceListeners();
    if (isLiveBackend) {
      final response = await _safeCall(
        () => client.saveSearchPresetRust(_presetToJson(stamped)),
      );
      final current = searchPresets.indexWhere((p) => identical(p, stamped));
      if (_disposed || current < 0) return;
      if (response == null) {
        searchPresets[current] = previous;
      } else {
        if (response['id'] == updated.id && response['query'] is String) {
          searchPresets[current] = _parseSearchPreset(response);
        }
        scheduleDebouncedCloudAutoSync();
      }
      _notifyWorkspaceListeners();
      if (changed && activeSearchPresetId == updated.id) {
        await loadLocalRankingForPreset(updated.id);
      }
    }
  }

  Future<void> deleteSearchPreset(String presetId) async {
    searchPresets.removeWhere((p) => p.id == presetId);
    if (activeSearchPresetId == presetId) {
      activeSearchPresetId = searchPresets.isNotEmpty
          ? searchPresets.first.id
          : null;
      _resetLocalRankingPages();
    }
    _notifyWorkspaceListeners();
    if (isLiveBackend) {
      await _safeCall(() => client.deleteSearchPresetRust(presetId));
      scheduleDebouncedCloudAutoSync();
    }
  }

  /// 加载指定搜索预设已采集的本地热度榜作品列表。
  Future<void> loadLocalRankingForPreset(
    String presetId, {
    String? sort,
    String? keyword,
    bool forceRefresh = false,
  }) async {
    final samePresetLoaded =
        !forceRefresh &&
        _rankingPages.presetId == presetId &&
        localRankingItems.isNotEmpty &&
        !_rankingPages.failed &&
        (sort == null || sort == localRankingSort) &&
        (keyword == null || keyword == localRankingKeyword);
    if (_rankingPages.presetId != presetId) localRankingRun = null;
    activeSearchPresetId = presetId;
    if (sort != null) localRankingSort = sort;
    if (keyword != null) localRankingKeyword = keyword;
    lastLocalRankingError = null;
    if (samePresetLoaded) {
      if (isLiveBackend) {
        unawaited(refreshLocalRankingRun(presetId, resumePending: false));
      }
      _notifyWorkspaceListeners();
      return;
    }

    if (!isLiveBackend) {
      _resetLocalRankingPages();
      final preset = searchPresets.where((p) => p.id == presetId).firstOrNull;
      final q = (preset?.query ?? '').trim().toLowerCase();
      final kw = localRankingKeyword.trim().toLowerCase();
      localRankingItems = PtiloWorkspaceController.catalog
          .where((art) {
            final hay = '${art.title} ${art.artistName} ${art.tags.join(' ')}'
                .toLowerCase();
            if (q.isNotEmpty && !hay.contains(q.split(' ').first)) return false;
            if (kw.isNotEmpty && !hay.contains(kw)) return false;
            return true;
          })
          .toList(growable: false);
      localRankingTotalCount = localRankingItems.length;
      _notifyWorkspaceListeners();
      return;
    }

    await _requestLocalRankingPage(presetId, open: true);
  }

  /// 按预设站点分页采集作品并持久化至本地热度榜库。
  /// 页预算用尽自动续采，断流 / 限流按 retryAt 退避后续采（见 `_driveLocalRankingCollect`）。
  Future<void> collectLocalRankingForPreset(String presetId) async {
    if (collectingLocalRanking) return;
    activeSearchPresetId = presetId;
    if (!isLiveBackend) {
      await loadLocalRankingForPreset(presetId);
      return;
    }
    await _driveLocalRankingCollect(presetId);
  }

  Future<void> clearLocalRankingForPreset(String presetId) async {
    if (isLiveBackend) {
      await controlLocalRankingRun(presetId, 'cancel');
      await _safeCall(() => client.clearLocalRankingPresetRust(presetId));
    }
    if (activeSearchPresetId == presetId) {
      _resetLocalRankingPages();
    }
    final idx = searchPresets.indexWhere((p) => p.id == presetId);
    if (idx >= 0) {
      searchPresets[idx] = searchPresets[idx].copyWith(collectedCount: 0);
    }
    _notifyWorkspaceListeners();
  }

  List<PtiloArtworkItem> _mapLocalRankingItems(Object? rawList) {
    if (rawList is! List) return const [];
    final first = rawList.whereType<Map>().firstOrNull;
    final source = ptiloCanonicalSiteKey(first?['sourceId'] as String?);
    // Rust lists exactly one provider per preset.
    if (source != 'pixiv') {
      return mapPtiloRustExternalItems(
        sourceRegistry,
        rawList,
        fallbackSourceId: source,
        fallbackDisplayName: sourceCapabilities.displayNameOf(source),
      ).map(externalWorkToArtworkItem).toList(growable: false);
    }
    final summaries = <PtiloIllustSummary>[];
    for (final entry in rawList) {
      if (entry is Map) {
        summaries.add(
          PtiloIllustSummary.fromJson(entry.cast<String, Object?>()),
        );
      }
    }
    return _mapSummaries(summaries);
  }

  PtiloSearchPreset _parseSearchPreset(Map<dynamic, dynamic> raw) =>
      PtiloSearchPreset.fromJson(raw);

  Map<String, Object?> _presetToJson(PtiloSearchPreset preset) =>
      preset.toJson();
}
