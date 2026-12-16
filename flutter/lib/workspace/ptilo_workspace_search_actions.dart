part of 'ptilo_workspace_controller.dart';

extension PtiloWorkspaceSearchActions on PtiloWorkspaceController {
  /// 从真实 Rust/Kotlin 后端拉取搜索历史、置顶词、搜索预设、收藏标签与上次本地榜采集数据。
  Future<void> hydrateSearchAndPresetsFromBackend() async {
    if (!isLiveBackend) return;
    final providerId = activeSearchSourceId;
    final results = await Future.wait([
      _safeCall(() => client.getProviderSearchHistory(providerId: providerId)),
      _safeCall(() => client.listSearchPresetsRust()),
      _safeCall(() => client.listFavoriteTagsRust()),
    ]);

    final histMap = results[0];
    if (histMap != null) {
      _applyProviderSearchHistoryMap(histMap);
    }

    final presetMap = results[1];
    if (presetMap != null) {
      final items = presetMap['items'];
      if (items is List) {
        searchPresets
          ..clear()
          ..addAll([
            for (final raw in items)
              if (raw is Map) _parseSearchPreset(raw),
          ]);
      }
      final lastId = presetMap['lastLocalRankingPresetId'] as String?;
      if (lastId != null &&
          lastId.isNotEmpty &&
          searchPresets.any((p) => p.id == lastId)) {
        activeSearchPresetId = lastId;
      } else if ((activeSearchPresetId == null ||
              !searchPresets.any((p) => p.id == activeSearchPresetId)) &&
          searchPresets.isNotEmpty) {
        activeSearchPresetId = searchPresets.first.id;
      } else if (searchPresets.isEmpty) {
        activeSearchPresetId = null;
        _resetLocalRankingPages();
      }
    }

    final favMap = results[2];
    if (favMap != null) {
      final tags = favMap['tags'];
      if (tags is List) {
        favoriteTags
          ..clear()
          ..addAll(tags.whereType<String>());
      }
    }

    _notifyWorkspaceListeners();
    if (activeSearchPresetId != null && activeSearchPresetId!.isNotEmpty) {
      await loadLocalRankingForPreset(activeSearchPresetId!);
      if (localRankingConfig != null) {
        await loadLocalRankingConfig(activeSearchPresetId!);
      }
    }
  }

  /// 当前激活站点隔离后的搜索预设（跨源 `all_prisma` 返回全部）。
  List<PtiloSearchPreset> get activeSourceSearchPresets {
    final active = activeSearchSourceId.trim().toLowerCase();
    if (active.isEmpty || active == 'all_prisma') return List.unmodifiable(searchPresets);
    return [
      for (final p in searchPresets)
        if ((p.providerId.trim().isEmpty ? 'pixiv' : p.providerId.trim().toLowerCase()) == active) p,
    ];
  }

  void _applyProviderSearchHistoryMap(Map<dynamic, dynamic> histMap) {
    void fill(Object? rawList, Object? rawEntries, List<String> list, Map<String, int> tsMap) {
      if (rawList is List) list..clear()..addAll(rawList.whereType<String>());
      tsMap.clear();
      if (rawEntries is! List) return;
      for (final raw in rawEntries) {
        if (raw is! Map) continue;
        final term = (raw['term'] as String?)?.trim() ?? '';
        final ts = (raw['updatedAt'] as num?)?.toInt() ?? 0;
        if (term.isNotEmpty && ts > 0) tsMap[term] = ts;
      }
    }
    fill(histMap['history'], histMap['historyEntries'], searchHistory, searchHistoryTimestamps);
    fill(histMap['pinned'], histMap['pinnedEntries'], pinnedKeywords, pinnedKeywordTimestamps);
  }

  /// 切换图源时刷新该图源隔离的搜索历史与置顶词。
  Future<void> reloadSearchHistoryForActiveSource() async {
    if (!isLiveBackend) return;
    final histMap = await _safeCall(
      () => client.getProviderSearchHistory(providerId: activeSearchSourceId),
    );
    if (histMap == null) return;
    _applyProviderSearchHistoryMap(histMap);
    _notifyWorkspaceListeners();
  }

  /// 仅更新输入草稿，不将未提交的中间前缀写入搜索历史。
  void setSearchDraft(String query) {
    searchQuery = query;
    _notifyWorkspaceListeners();
  }

  void setSearchQuery(
    String query, {
    bool recordHistory = true,
    bool triggerExternal = true,
  }) {
    final normalized = query.trim().replaceFirst(RegExp(r'^#+'), '').trim();
    searchQuery = normalized.isEmpty ? query.trim() : normalized;
    final trimmed = searchQuery.trim();
    if (recordHistory && trimmed.isNotEmpty) {
      final nowMs = DateTime.now().millisecondsSinceEpoch;
      searchHistory.remove(trimmed);
      searchHistory.insert(0, trimmed);
      searchHistoryTimestamps[trimmed] = nowMs;
      if (isLiveBackend) {
        _safeCall(
          () => client.recordProviderSearchHistory(
            term: trimmed,
            providerId: activeSearchSourceId,
          ),
        );
      }
    }
    _notifyWorkspaceListeners();
    if (triggerExternal &&
        !sourceCapabilities.isPixivBacked(activeSearchSourceId)) {
      refreshExternalSearch();
    }
  }

  void setSearchMediaType(PtiloMediaLens lens) {
    searchMediaType = lens;
    _notifyWorkspaceListeners();
    if (searchQuery.trim().isNotEmpty) executeRemoteSearch(refresh: true);
  }

  void setSearchSort(String sort) {
    searchSort = sort;
    _notifyWorkspaceListeners();
    if (searchQuery.trim().isNotEmpty) executeRemoteSearch(refresh: true);
  }

  void setSearchFilters({bool? hideAi, bool? hideR18}) {
    if (hideAi != null) searchHideAi = hideAi;
    if (hideR18 != null) searchHideR18 = hideR18;
    _notifyWorkspaceListeners();
    if (searchQuery.trim().isNotEmpty ||
        !sourceCapabilities.isPixivBacked(activeSearchSourceId)) {
      executeRemoteSearch(refresh: true);
    }
  }

  /// 计算当前激活的搜索筛选维度数量（对齐原版 `PtiloSearchFilterSheet.kt`）。
  int get activeSearchFilterCount => activeSearchFilterSummaryChips.length;

  String? get activeSearchDateRangeLabel => formatSearchDateRangeLabel(
    timeRange: searchTimeRange,
    startDate: searchStartDate,
    endDate: searchEndDate,
  );

  void setPendingSearchNotice(String? code) {
    _pendingSearchNoticeCode = (code == null || code.isEmpty) ? null : code;
  }

  void dismissSearchNotice() {
    if (searchNoticeCode == null) return;
    searchNoticeCode = null;
    _notifyWorkspaceListeners();
  }

  /// 返回已激活筛选项的 `(key, label)` 列表，供结果页与手机端紧凑条直接展示及一键清除。
  List<(String, String)> get activeSearchFilterSummaryChips {
    final chips = <(String, String)>[];
    if (searchSort != 'popular_desc') {
      final label = switch (searchSort) {
        'date_desc' => '最新排序',
        'date_asc' => '最早排序',
        'popular_male_desc' => '男性向热度',
        'popular_female_desc' => '女性向热度',
        'popular_preview' => '热门预览',
        _ => searchSort,
      };
      chips.add(('sort', label));
    }
    if (searchTarget != 'partial') {
      chips.add(('target', searchTarget == 'exact' ? '标签完全匹配' : '标题与简介'));
    }
    if (searchUsersThreshold != 'none' && searchUsersThreshold.isNotEmpty) {
      chips.add(('users', '${searchUsersThreshold}users入り'));
    }
    if (searchMinBookmarks != null && searchMinBookmarks! > 0) {
      chips.add(('bookmarks', '收藏≥$searchMinBookmarks'));
    }
    final dateLabel = activeSearchDateRangeLabel;
    if (dateLabel != null) {
      chips.add(('time', dateLabel));
    }
    if (searchRatioPattern != 'all' && searchRatioPattern.isNotEmpty) {
      final label = switch (searchRatioPattern) {
        'landscape' => '横图',
        'portrait' => '竖图',
        'square' => '方图',
        _ => searchRatioPattern,
      };
      chips.add(('ratio', label));
    }
    if (searchResolutionBucket != 'all' && searchResolutionBucket.isNotEmpty) {
      final label = switch (searchResolutionBucket) {
        'gt3000' => '> 3000px',
        '1k_3k' => '1k~3k',
        'le999' => '≤ 999px',
        _ => searchResolutionBucket,
      };
      chips.add(('resolution', label));
    }
    if (searchHideAi) chips.add(('ai', t.ptilo.hide_ai));
    if (searchHideR18) chips.add(('r18', t.ptilo.all_ages_only));
    if (searchHideBookmarked) chips.add(('bookmarked', '隐藏已收藏'));
    return chips;
  }

  /// 单项清除已激活筛选并立即刷新结果。
  void clearSearchFilterDimension(String dimKey) {
    switch (dimKey) {
      case 'sort':
        searchSort = 'popular_desc';
        searchNoticeCode = null;
      case 'target':
        searchTarget = 'partial';
      case 'users':
        searchUsersThreshold = 'none';
      case 'bookmarks':
        searchMinBookmarks = null;
      case 'time':
        searchTimeRange = 'all';
        searchStartDate = null;
        searchEndDate = null;
        searchNoticeCode = null;
      case 'ratio':
        searchRatioPattern = 'all';
      case 'resolution':
        searchResolutionBucket = 'all';
      case 'ai':
        searchHideAi = false;
      case 'r18':
        searchHideR18 = false;
      case 'bookmarked':
        searchHideBookmarked = false;
    }
    _notifyWorkspaceListeners();
    if (searchQuery.trim().isNotEmpty) {
      executeRemoteSearch(refresh: true);
    }
  }

  void addSearchArtistFilter(String artistId, String artistName) {
    if (searchArtistFilters.any((a) => a.id == artistId)) return;
    searchArtistFilters.add((id: artistId, name: artistName));
    _notifyWorkspaceListeners();
  }

  void removeSearchArtistFilter(String artistId) {
    searchArtistFilters.removeWhere((a) => a.id == artistId);
    _notifyWorkspaceListeners();
  }

  void clearSearchArtistFilters() {
    if (searchArtistFilters.isEmpty) return;
    searchArtistFilters.clear();
    _notifyWorkspaceListeners();
  }

  void setSearchProviderOverrides({
    PtiloSearchProviderOverride? entry,
    PtiloSearchProviderOverride? history,
  }) {
    if (entry != null) searchEntryOverride = entry;
    if (history != null) searchHistoryOverride = history;
    _notifyWorkspaceListeners();
  }

  Future<void> togglePinKeyword(String term) async {
    final trimmed = term.trim();
    if (trimmed.isEmpty) return;
    final nowMs = DateTime.now().millisecondsSinceEpoch;
    if (pinnedKeywords.contains(trimmed)) {
      pinnedKeywords.remove(trimmed);
      pinnedKeywordTimestamps.remove(trimmed);
    } else {
      pinnedKeywords.insert(0, trimmed);
      pinnedKeywordTimestamps[trimmed] = nowMs;
    }
    _notifyWorkspaceListeners();
    if (isLiveBackend) {
      await _safeCall(
        () => client.toggleProviderPinnedSearch(
          term: trimmed,
          providerId: activeSearchSourceId,
        ),
      );
      scheduleDebouncedCloudAutoSync();
    }
  }

  Future<void> removeSearchHistoryItem(String term) async {
    searchHistory.remove(term);
    searchHistoryTimestamps.remove(term);
    _notifyWorkspaceListeners();
    if (isLiveBackend) {
      await _safeCall(
        () => client.removeProviderSearchHistory(
          term: term,
          providerId: activeSearchSourceId,
        ),
      );
      scheduleDebouncedCloudAutoSync();
    }
  }

  Future<void> clearSearchHistory() async {
    searchHistory.clear();
    searchHistoryTimestamps.clear();
    _notifyWorkspaceListeners();
    if (isLiveBackend) {
      await _safeCall(
        () =>
            client.clearProviderSearchHistory(providerId: activeSearchSourceId),
      );
      scheduleDebouncedCloudAutoSync();
    }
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
        searchPresets[idx] = saved;
        activeSearchPresetId = updatePresetId;
        _notifyWorkspaceListeners();
        if (isLiveBackend) {
          await _safeCall(
            () => client.saveSearchPresetRust(_presetToJson(saved)),
          );
          scheduleDebouncedCloudAutoSync();
        }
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
    setSearchQuery(preset.query);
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
    final stamped = updated.copyWith(
      updatedAt: DateTime.now().millisecondsSinceEpoch,
    );
    searchPresets[idx] = stamped;
    _notifyWorkspaceListeners();
    if (isLiveBackend) {
      await _safeCall(
        () => client.saveSearchPresetRust(_presetToJson(stamped)),
      );
      scheduleDebouncedCloudAutoSync();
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
  }) async {
    activeSearchPresetId = presetId;
    if (sort != null) localRankingSort = sort;
    if (keyword != null) localRankingKeyword = keyword;
    lastLocalRankingError = null;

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

  /// 从 Pixiv 按日期窗口增量采集指定搜索预设的全部作品并持久化至本地热度榜库。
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

  void setActiveRanking(PtiloRankingDimension dim) {
    loadRankingFeed(dim, refresh: true);
  }

  void setRankingDate(String? date) {
    rankingDate = date;
    loadRankingFeed(activeRanking, refresh: true);
  }

  void updateSecondaryFilter({
    String? keyword,
    PtiloMediaLens? mediaType,
    bool? hideAi,
    bool? hideBookmarked,
    int? minBookmarks,
    bool clearMinBookmarks = false,
  }) {
    if (keyword != null) secondaryKeyword = keyword;
    if (mediaType != null) secondaryMediaType = mediaType;
    if (hideAi != null) secondaryHideAi = hideAi;
    if (hideBookmarked != null) secondaryHideBookmarked = hideBookmarked;
    if (clearMinBookmarks) {
      secondaryMinBookmarks = null;
    } else if (minBookmarks != null) {
      secondaryMinBookmarks = minBookmarks;
    }
    updateCollectionFilter('ranking', (f) {
      return f.copyWith(
        query: keyword ?? f.query,
        workType: mediaType != null ? mediaType.apiValue : f.workType,
        aiMode: hideAi != null ? (hideAi ? 'hide_ai' : 'all') : f.aiMode,
        hideBookmarked: hideBookmarked ?? f.hideBookmarked,
        minBookmarks: clearMinBookmarks ? null : minBookmarks,
        clearMinBookmarks: clearMinBookmarks,
      );
    });
  }

  Future<void> executeRemoteSearch({bool refresh = true, int? mode}) async {
    if (mode != null) searchMode = mode;
    if (!refresh && loadingSearch) return;
    final gen = ++_searchGeneration;
    if (!sourceCapabilities.isPixivBacked(activeSearchSourceId)) {
      loadingSearch = true;
      lastSearchError = null;
      _notifyWorkspaceListeners();
      try {
        await refreshExternalSearch(loadMore: !refresh);
      } finally {
        if (!_disposed && gen == _searchGeneration) {
          loadingSearch = false;
          _notifyWorkspaceListeners();
        }
      }
      return;
    }
    final baseKw = searchQuery.trim().replaceFirst(RegExp(r'^#+'), '').trim();
    if (!isLiveBackend || baseKw.isEmpty) return;

    if (searchMode == 0) {
      final dateRange = _resolveSearchDateRange(searchTimeRange);
      final dateIssue = validateSearchDateRange(dateRange.$1, dateRange.$2);
      if (dateIssue != null) {
        if (refresh) {
          remoteSearchItems = [];
          searchNextCursor = null;
        }
        _pendingSearchNoticeCode = null;
        searchNoticeCode = null;
        lastSearchError = searchDateValidationMessage(t, dateIssue);
        loadingSearch = false;
        _notifyWorkspaceListeners();
        return;
      }
      var effectiveNotice = refresh
          ? _pendingSearchNoticeCode
          : searchNoticeCode;
      if (refresh) {
        _pendingSearchNoticeCode = null;
      }
      final hasDateFilter = dateRange.$1 != null || dateRange.$2 != null;
      final isPremium = resolvedActiveAccountProfile.isPremium;
      if (hasDateFilter &&
          isSearchSortDisabledForDateFilter(
            searchSort,
            isPremium: isPremium,
            hasDateFilter: true,
          )) {
        effectiveNotice ??=
            normalizeSearchFilterUiSort(searchSort) == 'preview'
            ? kPtiloNoticePopularPreviewDisabledForDate
            : kPtiloNoticeNonPremiumPopularFallbackForDate;
        searchSort = 'date_desc';
      }
      if (refresh) {
        searchNoticeCode = effectiveNotice;
      }
    } else if (refresh) {
      _pendingSearchNoticeCode = null;
      searchNoticeCode = null;
    }

    loadingSearch = true;
    lastSearchError = null;
    if (refresh) {
      if (searchMode == 1) {
        searchUsersNextCursor = null;
      } else if (searchMode == 2) {
        searchNovelsNextCursor = null;
      } else {
        searchNextCursor = null;
      }
    }
    _notifyWorkspaceListeners();
    try {
      if (searchMode == 1) {
        final page = await client.searchUsers(
          query: baseKw,
          limit: 20,
          offset: refresh ? 0 : remoteSearchUsers.length,
          cursor: refresh ? null : searchUsersNextCursor,
        );
        if (_disposed || gen != _searchGeneration) return;
        if (refresh) {
          remoteSearchUsers = page.items;
        } else {
          final seen = {for (final u in remoteSearchUsers) u.id};
          remoteSearchUsers = [
            ...remoteSearchUsers,
            for (final u in page.items)
              if (seen.add(u.id)) u,
          ];
        }
        final prev = refresh ? null : searchUsersNextCursor;
        searchUsersNextCursor = (prev != null && page.nextCursor == prev)
            ? null
            : page.nextCursor;
      } else if (searchMode == 2) {
        final page = await client.searchNovels(
          query: baseKw,
          sort: searchSort,
          searchTarget: searchTarget,
          limit: 20,
          offset: refresh ? 0 : remoteSearchNovels.length,
          cursor: refresh ? null : searchNovelsNextCursor,
        );
        if (_disposed || gen != _searchGeneration) return;
        final mapped = _mapNovelSummaries(page.items);
        if (refresh) {
          remoteSearchNovels = mapped;
        } else {
          final seen = {for (final n in remoteSearchNovels) n.id};
          remoteSearchNovels = [
            ...remoteSearchNovels,
            for (final n in mapped)
              if (seen.add(n.id)) n,
          ];
        }
        final prev = refresh ? null : searchNovelsNextCursor;
        searchNovelsNextCursor = (prev != null && page.nextCursor == prev)
            ? null
            : page.nextCursor;
      } else {
        final page = await _captureIllustrationSearch(baseKw)(
          refresh ? null : searchNextCursor,
        );
        if (_disposed || gen != _searchGeneration) return;
        if (page.noticeCode != null && page.noticeCode!.isNotEmpty) {
          searchNoticeCode = page.noticeCode;
        }
        if (page.effectiveSort != null && page.effectiveSort!.isNotEmpty) {
          searchSort = page.effectiveSort!;
        }
        final mapped = _mapSummaries(page.items);
        if (refresh) {
          final seen = <String>{};
          remoteSearchItems = [
            for (final item in mapped)
              if (seen.add('${item.sourceId}:${item.id}')) item,
          ];
        } else {
          final existingKeys = {
            for (final e in remoteSearchItems) '${e.sourceId}:${e.id}',
          };
          remoteSearchItems = [
            ...remoteSearchItems,
            for (final item in mapped)
              if (existingKeys.add('${item.sourceId}:${item.id}')) item,
          ];
        }
        final prevCursor = refresh ? null : searchNextCursor;
        final nextCursor = page.nextCursor;
        searchNextCursor =
            (prevCursor != null &&
                prevCursor.isNotEmpty &&
                nextCursor == prevCursor)
            ? null
            : nextCursor;
      }
      lastSearchError = null;
      if (_owner == null) syncSpecialPanelAvatar(SpecialPanelKind.search);
    } catch (e) {
      if (_disposed || gen != _searchGeneration) return;
      lastSearchError = '$e';
      lastBackendError = '$e';
    } finally {
      if (!_disposed && gen == _searchGeneration) {
        loadingSearch = false;
        _notifyWorkspaceListeners();
      }
    }
  }

  String _buildEffectiveIllustQuery(String baseKw) {
    if (searchUsersThreshold == 'none' || searchUsersThreshold.isEmpty) {
      return baseKw;
    }
    final suffix = '${searchUsersThreshold}users入り';
    if (baseKw.contains('users入り')) return baseKw;
    return '$baseKw $suffix';
  }

  (String?, String?) _resolveSearchDateRange(String range) =>
      resolveSearchDateRangeBounds(
        timeRange: range,
        startDate: searchStartDate,
        endDate: searchEndDate,
      );

  void clearAutocomplete() {
    _autocompleteDebounce?.cancel();
    _autocompleteGeneration++;
    if (autocompleteSuggestions.isEmpty &&
        autocompleteTagSuggestions.isEmpty) {
      return;
    }
    autocompleteSuggestions = [];
    autocompleteTagSuggestions = [];
    _notifyWorkspaceListeners();
  }

  /// 提取当前正在输入的最后一个词（对齐 pixiv-shaft SearchHintViewModel 的 lastWord）。
  static String extractAutocompleteLastWord(String rawInput) {
    if (rawInput.isEmpty || RegExp(r'\s$').hasMatch(rawInput)) {
      return '';
    }
    final parts = rawInput.trimLeft().split(RegExp(r'\s+'));
    if (parts.isEmpty) return '';
    return parts.last.replaceFirst(RegExp(r'^#+'), '').trim();
  }

  Future<void> fetchAutocomplete(
    String word, {
    bool immediate = false,
    bool booruChipMode = false,
  }) async {
    _autocompleteDebounce?.cancel();
    final gen = ++_autocompleteGeneration;
    final isBooruSource = isBooruTagSearchSource(activeSearchSourceId);
    final booruCandidates = isBooruSource
        ? extractBooruAutocompleteCandidates(word, chipMode: booruChipMode)
        : const <PtiloBooruAutocompleteCandidate>[];
    final lastWord = isBooruSource
        ? (booruCandidates.isNotEmpty ? booruCandidates.first.query : '')
        : extractAutocompleteLastWord(word);
    final isPureDigits = RegExp(r'^\d+$').hasMatch(lastWord);
    final isUrl =
        lastWord.startsWith('http://') || lastWord.startsWith('https://');
    if (lastWord.isEmpty || isPureDigits || isUrl) {
      if (autocompleteSuggestions.isNotEmpty ||
          autocompleteTagSuggestions.isNotEmpty) {
        autocompleteSuggestions = [];
        autocompleteTagSuggestions = [];
        _notifyWorkspaceListeners();
      }
      return;
    }

    Future<void> run() async {
      if (_disposed || gen != _autocompleteGeneration) return;
      if (!sourceCapabilities.isPixivBacked(activeSearchSourceId)) {
        final List<String> ext;
        if (isBooruSource && booruCandidates.length > 1) {
          final merged = <String>[];
          final seen = <String>{};
          for (final candidate in booruCandidates) {
            final batch = await autocompleteExternalTags(candidate.query);
            if (_disposed || gen != _autocompleteGeneration) return;
            for (final t in batch) {
              if (seen.add(t)) merged.add(t);
            }
            if (merged.length >= 12) break;
          }
          ext = merged;
        } else {
          ext = await autocompleteExternalTags(lastWord);
        }
        if (_disposed || gen != _autocompleteGeneration) return;
        autocompleteSuggestions = ext;
        autocompleteTagSuggestions = [
          for (final t in ext) PtiloAutocompleteTag(name: t),
        ];
        _notifyWorkspaceListeners();
        return;
      }
      if (!isLiveBackend) {
        // 离线预览模式：从本地热门趋势与收藏标签中匹配，保证输入时同样有联想体验。
        final needle = lastWord.toLowerCase();
        final matched = <PtiloAutocompleteTag>[];
        final seen = <String>{};
        for (final t in trendingTags) {
          if (t.tag.toLowerCase().contains(needle) ||
              (t.translatedName?.toLowerCase().contains(needle) ?? false)) {
            if (seen.add(t.tag)) {
              matched.add(
                PtiloAutocompleteTag(
                  name: t.tag,
                  translatedName: t.translatedName,
                ),
              );
            }
          }
        }
        for (final fav in favoriteTags) {
          if (fav.toLowerCase().contains(needle) && seen.add(fav)) {
            matched.add(PtiloAutocompleteTag(name: fav));
          }
        }
        autocompleteTagSuggestions = matched.take(10).toList(growable: false);
        autocompleteSuggestions = [
          for (final t in autocompleteTagSuggestions) t.name,
        ];
        _notifyWorkspaceListeners();
        return;
      }
      final list = await _safeCall(
        () => client.searchAutocompleteTags(lastWord),
      );
      if (_disposed || gen != _autocompleteGeneration) return;
      final tags = list ?? const <PtiloAutocompleteTag>[];
      autocompleteTagSuggestions = tags;
      autocompleteSuggestions = [for (final t in tags) t.name];
      _notifyWorkspaceListeners();
    }

    if (immediate) {
      await run();
      return;
    }
    _autocompleteDebounce = Timer(const Duration(milliseconds: 300), () {
      unawaited(run());
    });
  }

  List<PtiloArtworkItem> get searchResultArtworks {
    final passesLocalFilters = _captureArtSearchFilter();
    bool passesGlobalPolicies(PtiloArtworkItem art) {
      if (isBlockedByAiShield(art)) return false;
      if ((searchHideBookmarked || hideBookmarkedInSearch) &&
          bookmarkedIds.contains(art.id)) {
        return false;
      }
      return true;
    }

    if (isLiveBackend && searchQuery.trim().isNotEmpty) {
      return refineSearchResults(
        remoteSearchItems
            .where(
              (art) => passesLocalFilters(art) && passesGlobalPolicies(art),
            )
            .toList(growable: false),
      );
    }
    final kw = searchQuery.trim().toLowerCase();
    final base = recommendItems.isNotEmpty
        ? recommendItems
        : PtiloWorkspaceController.catalog;
    final filtered = base.where((art) {
      if (!passesLocalFilters(art) || !passesGlobalPolicies(art)) return false;
      if (searchHideAi && art.isAi) return false;
      if (searchHideR18 && art.isR18) return false;
      if (searchMediaType != PtiloMediaLens.all &&
          art.mediaType != searchMediaType) {
        return false;
      }
      if (kw.isEmpty) return true;
      return art.title.toLowerCase().contains(kw) ||
          art.translatedTitle.toLowerCase().contains(kw) ||
          art.artistName.toLowerCase().contains(kw) ||
          art.tags.any((t) => t.toLowerCase().contains(kw));
    }).toList();
    if (searchSort == 'popular_desc') {
      filtered.sort((a, b) => b.bookmarkCount.compareTo(a.bookmarkCount));
    }
    return refineSearchResults(filtered);
  }

  List<PtiloArtworkItem> get searchResultNovels {
    bool passesNovelConstraints(PtiloArtworkItem n) {
      final textLen = n.caption.isNotEmpty ? n.caption.length : n.title.length;
      if (novelFilterMinTextLength > 0 && textLen < novelFilterMinTextLength) {
        return false;
      }
      if (novelFilterMaxTextLength > 0 && textLen > novelFilterMaxTextLength) {
        return false;
      }
      if (novelFilterMaxTagNameLength > 0 &&
          n.tags.any((t) => t.length > novelFilterMaxTagNameLength)) {
        return false;
      }
      return true;
    }

    if (isLiveBackend && searchQuery.trim().isNotEmpty) {
      return remoteSearchNovels
          .where(passesNovelConstraints)
          .toList(growable: false);
    }
    final kw = searchQuery.trim().toLowerCase();
    final base = PtiloWorkspaceController.catalog
        .where(
          (a) =>
              a.mediaType == PtiloMediaLens.novel && passesNovelConstraints(a),
        )
        .toList();
    if (kw.isEmpty) return base;
    return base
        .where(
          (a) =>
              a.title.toLowerCase().contains(kw) ||
              a.artistName.toLowerCase().contains(kw) ||
              a.tags.any((t) => t.toLowerCase().contains(kw)),
        )
        .toList(growable: false);
  }
}
