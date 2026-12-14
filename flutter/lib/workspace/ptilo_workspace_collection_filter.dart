part of 'ptilo_workspace_controller.dart';

/// 持久化各局部集合统一筛选与排序条件的设置键。
const kPtiloCollectionFiltersStorageKey = 'collection.unifiedFiltersJson';

/// 集合内筛选的异步结果缓存与各场景统一筛选状态（Rust `collection.filter` 为唯一真源）。
final class _CollectionFilterState {
  final Map<String, ({int signature, List<PtiloArtworkItem> items})> results =
      {};
  final Map<String, int> pending = {};
  final Map<String, PtiloUnifiedFilter> filters = {};
  String lastHydratedJson = '';
}

final _collectionFilterStates = Expando<_CollectionFilterState>(
  'ptiloCollectionFilter',
);

extension PtiloCollectionFilter on PtiloWorkspaceController {
  _CollectionFilterState get _cfState =>
      _collectionFilterStates[this] ??= _CollectionFilterState();

  /// 获取指定场景（如 `artist:123`、`local_ranking:preset_1`、`ranking`、`library:bookmarks`、
  /// `following`、`recommend`、`recommend_batch:xxx`、`search_refine`）当前的统一筛选条件。
  PtiloUnifiedFilter collectionFilterFor(String scopeKey) =>
      _cfState.filters[scopeKey] ?? PtiloUnifiedFilter.empty;

  /// 从持久化 JSON 恢复各局部集合的筛选与排序条件（支持云同步下拉后的新增、更新与清除）。
  void hydrateCollectionFiltersFromJson(String rawJson) {
    final trimmed = rawJson.trim();
    if (trimmed == _cfState.lastHydratedJson) return;
    final id = activeSearchPresetId;
    final previous = collectionFilterFor('local_ranking:$id');
    void refreshRanking() {
      if (id != null && previous != collectionFilterFor('local_ranking:$id')) {
        unawaited(_requestLocalRankingPage(id));
      }
    }

    if (trimmed.isEmpty) {
      _cfState.lastHydratedJson = '';
      if (_cfState.filters.isEmpty) return;
      for (final scopeKey in _cfState.filters.keys) {
        if (scopeKey.startsWith('artist:')) {
          artistActiveTagFilter.remove(scopeKey);
        }
      }
      _cfState.filters.clear();
      _cfState.results.clear();
      _cfState.pending.clear();
      refreshRanking();
      _notifyWorkspaceListeners();
      return;
    }
    try {
      final decoded = jsonDecode(trimmed);
      if (decoded is! Map) return;
      _cfState.lastHydratedJson = trimmed;
      final nextFilters = <String, PtiloUnifiedFilter>{};
      for (final entry in decoded.entries) {
        final scopeKey = entry.key.toString().trim();
        if (scopeKey.isEmpty) continue;
        final parsed = PtiloUnifiedFilter.fromJson(entry.value);
        if (!parsed.isActive) continue;
        nextFilters[scopeKey] = parsed;
      }
      var changed = nextFilters.length != _cfState.filters.length;
      if (!changed) {
        for (final entry in nextFilters.entries) {
          if (_cfState.filters[entry.key] != entry.value) {
            changed = true;
            break;
          }
        }
      }
      if (changed) {
        for (final oldKey in _cfState.filters.keys) {
          if (oldKey.startsWith('artist:') &&
              !nextFilters.containsKey(oldKey)) {
            artistActiveTagFilter.remove(oldKey);
          }
        }
        for (final entry in nextFilters.entries) {
          if (!entry.key.startsWith('artist:')) continue;
          final tag = entry.value.tag?.trim();
          if (tag == null || tag.isEmpty) {
            artistActiveTagFilter.remove(entry.key);
          } else {
            artistActiveTagFilter[entry.key] = tag;
          }
        }
        _cfState.filters
          ..clear()
          ..addAll(nextFilters);
        _cfState.results.clear();
        _cfState.pending.clear();
        refreshRanking();
        _notifyWorkspaceListeners();
      }
    } catch (_) {
      // 忽略损坏的旧数据，保持默认筛选。
    }
  }

  String _encodeCollectionFiltersJson() {
    final entries = _cfState.filters.entries
        .where((e) => e.value.isActive)
        .toList(growable: false);
    final capped = entries.length > 64
        ? entries.sublist(entries.length - 64)
        : entries;
    return jsonEncode({for (final e in capped) e.key: e.value.toJson()});
  }

  void _persistCollectionFilters() {
    final encoded = _encodeCollectionFiltersJson();
    _cfState.lastHydratedJson = encoded;
    if (!isLiveBackend) return;
    unawaited(
      _safeCall(
        () => client.setSetting(kPtiloCollectionFiltersStorageKey, encoded),
      ).then((_) {
        if (!_disposed) scheduleDebouncedCloudAutoSync();
      }),
    );
  }

  /// 设置指定场景的统一筛选条件（自动持久化至本地设置表）。
  void setCollectionFilter(String scopeKey, PtiloUnifiedFilter filter) {
    final prev = collectionFilterFor(scopeKey);
    if (prev == filter) return;
    if (!filter.isActive) {
      _cfState.filters.remove(scopeKey);
    } else {
      _cfState.filters[scopeKey] = filter;
    }
    // 同步旧的画师单标签字段，保持向后兼容。
    if (scopeKey.startsWith('artist:')) {
      final tag = filter.tag?.trim();
      if (tag == null || tag.isEmpty) {
        artistActiveTagFilter.remove(scopeKey);
      } else {
        artistActiveTagFilter[scopeKey] = tag;
      }
    }
    _persistCollectionFilters();
    _notifyWorkspaceListeners();
    final id = activeSearchPresetId;
    if (id != null && scopeKey == 'local_ranking:$id') {
      unawaited(_requestLocalRankingPage(id));
    }
  }

  /// 基于当前条件增量更新指定场景的统一筛选条件。
  void updateCollectionFilter(
    String scopeKey,
    PtiloUnifiedFilter Function(PtiloUnifiedFilter current) transform,
  ) {
    setCollectionFilter(scopeKey, transform(collectionFilterFor(scopeKey)));
  }

  /// 清除指定场景的全部筛选条件。
  void clearCollectionFilter(String scopeKey) =>
      setCollectionFilter(scopeKey, PtiloUnifiedFilter.empty);

  /// 失效所有集合筛选缓存（当 Emoji Reaction / 留存数据变更时调用以触发重算）。
  void invalidateCollectionFilterCache() {
    _cfState.results.clear();
    _cfState.pending.clear();
    _notifyWorkspaceListeners();
  }

  /// 使用统一筛选模型（与搜索筛选共享全部能力）对任意局部集合执行筛选。
  List<PtiloArtworkItem> filterCollectionWithUnified({
    required String scope,
    required String scopeKey,
    required List<PtiloArtworkItem> items,
    PtiloUnifiedFilter? filter,
    Map<String, bool>? features,
  }) {
    final f = filter ?? collectionFilterFor(scopeKey);
    return filterCollectionCached(
      scope: scope,
      key: '$scopeKey:${items.length}',
      items: items,
      features: features,
      tag: f.tag,
      query: f.query,
      usersThreshold: f.usersThreshold,
      minBookmarks: f.minBookmarks ?? 0,
      maxBookmarks: f.maxBookmarks,
      timeRange: f.timeRange,
      startDate: f.startDate,
      endDate: f.endDate,
      ratioPattern: f.ratioPattern,
      resolutionBucket: f.resolutionBucket,
      r18Mode: f.r18Mode,
      aiMode: f.aiMode,
      aiTagAssist: aiTagAssistEnabled,
      mediaType: f.workType,
      hideBookmarked: f.hideBookmarked,
      applyMutes: f.applyMutes,
      sort: f.sort,
      sortRules: f.sortRules,
      formulaWeights: f.usesFormula ? f.formulaWeights : null,
      reactionFilter: f.reactionFilter,
    );
  }

  /// 同步返回已缓存的筛选结果；条件变化时异步调用 Rust 并在完成后刷新。
  List<PtiloArtworkItem> filterCollectionCached({
    required String scope,
    required String key,
    required List<PtiloArtworkItem> items,
    Map<String, bool>? features,
    String? tag,
    String? keyword,
    String? query,
    String? usersThreshold,
    int minBookmarks = 0,
    int? maxBookmarks,
    String? timeRange,
    String? startDate,
    String? endDate,
    String? ratioPattern,
    String? resolutionBucket,
    String? r18Mode,
    String? aiMode,
    bool aiTagAssist = true,
    String? mediaType,
    bool hideBookmarked = false,
    bool applyMutes = false,
    String? sort,
    List<PtiloSortRule> sortRules = const [],
    PtiloFormulaWeights? formulaWeights,
    PtiloReactionFilter reactionFilter = PtiloReactionFilter.empty,
  }) {
    bool blank(String? s) => s == null || s.trim().isEmpty;
    final inactive =
        blank(tag) &&
        blank(keyword) &&
        blank(query) &&
        (blank(usersThreshold) || usersThreshold == 'none') &&
        minBookmarks <= 0 &&
        (maxBookmarks == null || maxBookmarks <= 0) &&
        (blank(timeRange) || timeRange == 'all') &&
        blank(startDate) &&
        blank(endDate) &&
        (blank(ratioPattern) || ratioPattern == 'all') &&
        (blank(resolutionBucket) || resolutionBucket == 'all') &&
        (r18Mode == null || r18Mode == 'all') &&
        (aiMode == null || aiMode == 'all') &&
        (mediaType == null || mediaType == 'all') &&
        !hideBookmarked &&
        !applyMutes &&
        (blank(sort) || sort == 'default') &&
        sortRules.isEmpty &&
        !reactionFilter.isActive;
    if (items.isEmpty || inactive) return items;

    final signature = Object.hashAll([
      scope,
      items.length,
      items.first.id,
      items.last.id,
      tag,
      keyword,
      query,
      usersThreshold,
      minBookmarks,
      maxBookmarks,
      timeRange,
      startDate,
      endDate,
      ratioPattern,
      resolutionBucket,
      r18Mode,
      aiMode,
      aiTagAssist,
      mediaType,
      hideBookmarked,
      if (hideBookmarked) bookmarkedIds.length,
      applyMutes,
      if (applyMutes) ...[
        Object.hashAll(workspace.mutedTags),
        workspace._tagGeneration,
        mutedUserIds.length,
        mutedWorkIds.length,
      ],
      sort,
      ...sortRules,
      formulaWeights,
      reactionFilter,
      if (features != null)
        ...features.entries.map((e) => '${e.key}=${e.value}'),
    ]);
    final state = _cfState;
    final cached = state.results[key];
    if (cached != null && cached.signature == signature) return cached.items;
    if (state.pending[key] != signature) {
      state.pending[key] = signature;
      _runCollectionFilter(
        scope: scope,
        key: key,
        signature: signature,
        items: items,
        features: features,
        tag: tag,
        keyword: keyword,
        query: query,
        usersThreshold: usersThreshold,
        minBookmarks: minBookmarks,
        maxBookmarks: maxBookmarks,
        timeRange: timeRange,
        startDate: startDate,
        endDate: endDate,
        ratioPattern: ratioPattern,
        resolutionBucket: resolutionBucket,
        r18Mode: r18Mode,
        aiMode: aiMode,
        aiTagAssist: aiTagAssist,
        mediaType: mediaType,
        hideBookmarked: hideBookmarked,
        applyMutes: applyMutes,
        sort: sort,
        sortRules: sortRules,
        formulaWeights: formulaWeights,
        reactionFilter: reactionFilter,
      );
    }
    // 结果返回前沿用上一次结果，避免列表闪回全集。
    return cached?.items ?? items;
  }

  Future<void> _runCollectionFilter({
    required String scope,
    required String key,
    required int signature,
    required List<PtiloArtworkItem> items,
    Map<String, bool>? features,
    String? tag,
    String? keyword,
    String? query,
    String? usersThreshold,
    int minBookmarks = 0,
    int? maxBookmarks,
    String? timeRange,
    String? startDate,
    String? endDate,
    String? ratioPattern,
    String? resolutionBucket,
    String? r18Mode,
    String? aiMode,
    bool aiTagAssist = true,
    String? mediaType,
    bool hideBookmarked = false,
    bool applyMutes = false,
    String? sort,
    List<PtiloSortRule> sortRules = const [],
    PtiloFormulaWeights? formulaWeights,
    PtiloReactionFilter reactionFilter = PtiloReactionFilter.empty,
  }) async {
    final scopedMutes = applyMutes &&
        items.any((art) => !sourceCapabilities.isPixivBacked(art.sourceId));
    final candidates = scopedMutes
        ? await workspace.filterArtworksWithRustMute(scope, items)
        : items;
    final payload = [
      for (final art in candidates)
        <String, Object?>{
          'id': art.id,
          'numericId': art.numericId,
          'sourceId': art.sourceId,
          'title': art.title,
          'translatedTitle': art.translatedTitle,
          'artistId': art.artistId,
          'numericArtistId': art.numericArtistId,
          if (artistIdentity(art.artistId)?.identityId.trim().isNotEmpty == true)
            'artistIdentityId': artistIdentity(art.artistId)!.identityId,
          'artistName': art.artistName,
          'width': art.width,
          'height': art.height,
          'pageCount': art.pageCount,
          'totalBookmarks': art.bookmarkCount,
          'totalViews': art.totalViews,
          'tags': art.tags,
          'isR18': art.isR18,
          'isAi': art.isAi,
          'isBookmarked': bookmarkedIds.contains(art.id),
          'type': art.mediaType.name,
          'createDate': art.createDate,
        },
    ];
    final res = await _safeCall(
      () => client.filterCollection(
        scope: scope,
        items: payload,
        features: features,
        tag: tag,
        keyword: keyword,
        query: query,
        usersThreshold: usersThreshold,
        minBookmarks: minBookmarks,
        maxBookmarks: maxBookmarks,
        timeRange: timeRange,
        startDate: startDate,
        endDate: endDate,
        ratioPattern: ratioPattern,
        resolutionBucket: resolutionBucket,
        r18Mode: r18Mode,
        aiMode: aiMode,
        aiTagAssist: aiTagAssist,
        mediaType: mediaType,
        hideBookmarked: hideBookmarked,
        applyMutes: applyMutes && !scopedMutes,
        mutedTags: applyMutes && !scopedMutes ? workspace.mutedTags : const [],
        mutedUserIds: applyMutes
            ? mutedUserIds.toList(growable: false)
            : const [],
        mutedWorkIds: applyMutes
            ? mutedWorkIds.toList(growable: false)
            : const [],
        sort: sort,
        sortRules: [for (final r in sortRules) r.toJson()],
        formulaWeights: formulaWeights?.toJson(),
        reactionFilter: reactionFilter.isActive
            ? reactionFilter.toJson()
            : null,
        accountId: activeAccountId,
      ),
    );
    final state = _cfState;
    if (_disposed || state.pending[key] != signature) return;
    state.pending.remove(key);
    final kept = res?['items'];
    if (kept is! List) return; // 后端不可用：保持未筛选，不在 Dart 再造一份规则
    final byId = {for (final a in items) a.id: a};
    state.results[key] = (
      signature: signature,
      items: [
        for (final e in kept)
          if (e is Map && byId['${e['id']}'] != null) byId['${e['id']}']!,
      ],
    );
    _notifyWorkspaceListeners();
  }
}

/// 搜索结果二次筛选（结果集内完整统一筛选，Rust `search_refine` 场景）。
extension PtiloSearchRefine on PtiloWorkspaceController {
  static const _scopeKey = 'search_refine';

  PtiloUnifiedFilter get searchRefineFilter => collectionFilterFor(_scopeKey);

  String get searchRefineQuery => searchRefineFilter.query;

  void setSearchRefineQuery(String value) {
    final next = value.trim();
    if (next == searchRefineQuery) return;
    updateCollectionFilter(_scopeKey, (f) => f.copyWith(query: next));
  }

  void setSearchRefineFilter(PtiloUnifiedFilter filter) =>
      setCollectionFilter(_scopeKey, filter);

  List<PtiloArtworkItem> refineSearchResults(List<PtiloArtworkItem> items) =>
      filterCollectionWithUnified(
        scope: 'search_refine',
        scopeKey: 'search:${searchQuery.trim()}',
        items: items,
        filter: searchRefineFilter,
      );
}
