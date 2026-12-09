part of 'ptilo_workspace_controller.dart';

/// 集合内筛选的异步结果缓存与各场景统一筛选状态（Rust `collection.filter` 为唯一真源）。
final class _CollectionFilterState {
  final Map<String, ({int signature, List<PtiloArtworkItem> items})> results =
      {};
  final Map<String, int> pending = {};
  final Map<String, PtiloUnifiedFilter> filters = {};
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

  /// 设置指定场景的统一筛选条件。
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
    _notifyWorkspaceListeners();
    // 本地热度榜的时间窗口 / 排序链需由 Rust 在分页前作用于全量作品，变更后重新拉取。
    if (scopeKey.startsWith('local_ranking:')) {
      final presetId = scopeKey.substring('local_ranking:'.length);
      final rankingChanged = prev.timeRange != filter.timeRange ||
          prev.startDate != filter.startDate ||
          prev.endDate != filter.endDate ||
          !_sameSortRules(prev.effectiveSortRules, filter.effectiveSortRules);
      if (rankingChanged && presetId == activeSearchPresetId) {
        unawaited(loadLocalRankingForPreset(presetId));
      }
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
        sortRules.isEmpty;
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
        mutedTags.length,
        mutedUserIds.length,
        mutedWorkIds.length,
      ],
      sort,
      ...sortRules,
      formulaWeights,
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
  }) async {
    final payload = [
      for (final art in items)
        <String, Object?>{
          'id': art.id,
          'numericId': art.numericId,
          'title': art.title,
          'translatedTitle': art.translatedTitle,
          'artistId': art.artistId,
          'numericArtistId': art.numericArtistId,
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
        applyMutes: applyMutes,
        mutedTags: applyMutes ? mutedTags : const [],
        mutedUserIds: applyMutes ? mutedUserIds.toList(growable: false) : const [],
        mutedWorkIds: applyMutes ? mutedWorkIds.toList(growable: false) : const [],
        sort: sort,
        sortRules: [for (final r in sortRules) r.toJson()],
        formulaWeights: formulaWeights?.toJson(),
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

bool _sameSortRules(List<PtiloSortRule> a, List<PtiloSortRule> b) {
  if (a.length != b.length) return false;
  for (var i = 0; i < a.length; i++) {
    if (a[i] != b[i]) return false;
  }
  return true;
}
