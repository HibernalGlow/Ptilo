part of 'ptilo_workspace_controller.dart';

/// 集合内筛选的异步结果缓存（Rust `collection.filter` 为唯一真源）。
final class _CollectionFilterState {
  final Map<String, ({int signature, List<PtiloArtworkItem> items})> results =
      {};
  final Map<String, int> pending = {};
}

final _collectionFilterStates = Expando<_CollectionFilterState>(
  'ptiloCollectionFilter',
);

extension PtiloCollectionFilter on PtiloWorkspaceController {
  _CollectionFilterState get _cfState =>
      _collectionFilterStates[this] ??= _CollectionFilterState();

  /// 同步返回已缓存的筛选结果；条件变化时异步调用 Rust 并在完成后刷新。
  /// [scope]：`artist` / `search_refine`；[features] 可按场景覆盖能力开关。
  List<PtiloArtworkItem> filterCollectionCached({
    required String scope,
    required String key,
    required List<PtiloArtworkItem> items,
    Map<String, bool>? features,
    String? tag,
    String? keyword,
    String? query,
    int minBookmarks = 0,
    String? r18Mode,
    String? aiMode,
    String? mediaType,
    String? sort,
  }) {
    bool blank(String? s) => s == null || s.trim().isEmpty;
    final inactive =
        blank(tag) &&
        blank(keyword) &&
        blank(query) &&
        minBookmarks <= 0 &&
        (r18Mode == null || r18Mode == 'all') &&
        (aiMode == null || aiMode == 'all') &&
        (mediaType == null || mediaType == 'all') &&
        blank(sort);
    if (items.isEmpty || inactive) return items;

    final signature = Object.hashAll([
      scope,
      items.length,
      items.first.id,
      items.last.id,
      tag,
      keyword,
      query,
      minBookmarks,
      r18Mode,
      aiMode,
      mediaType,
      sort,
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
        minBookmarks: minBookmarks,
        r18Mode: r18Mode,
        aiMode: aiMode,
        mediaType: mediaType,
        sort: sort,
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
    int minBookmarks = 0,
    String? r18Mode,
    String? aiMode,
    String? mediaType,
    String? sort,
  }) async {
    final payload = [
      for (final art in items)
        <String, Object?>{
          'id': art.id,
          'title': art.title,
          'translatedTitle': art.translatedTitle,
          'artistName': art.artistName,
          'totalBookmarks': art.bookmarkCount,
          'tags': art.tags,
          'isR18': art.isR18,
          'isAi': art.isAi,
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
        minBookmarks: minBookmarks,
        r18Mode: r18Mode,
        aiMode: aiMode,
        mediaType: mediaType,
        sort: sort,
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

final _searchRefineQueries = Expando<String>('ptiloSearchRefineQuery');

/// 搜索结果二次筛选（结果集内查询，Rust `search_refine` 场景）。
extension PtiloSearchRefine on PtiloWorkspaceController {
  String get searchRefineQuery => _searchRefineQueries[this] ?? '';

  void setSearchRefineQuery(String value) {
    final next = value.trim();
    if (next == searchRefineQuery) return;
    _searchRefineQueries[this] = next;
    _notifyWorkspaceListeners();
  }

  List<PtiloArtworkItem> refineSearchResults(List<PtiloArtworkItem> items) =>
      filterCollectionCached(
        scope: 'search_refine',
        key: 'search:${searchQuery.trim()}:${items.length}',
        items: items,
        query: searchRefineQuery,
      );
}
