part of 'ptilo_workspace_controller.dart';

/// Per-workspace mixed multi-source state (ADR-0026 M2).
class PtiloArtistMixState {
  /// All resolved handle workspace IDs (from `artist.resolve`).
  List<String> handles = const [];
  Map<String, String> handleLabels = const {};

  /// Currently selected handles.
  Set<String> selected = {};

  /// Selection saved before focusing a single source (long-press).
  Set<String>? savedSelection;
  String sort = 'date_desc';
  String query = '';
  bool favoritesOnly = false;
  int page = 1;
  String? cursor;
  bool loading = false;
  List<PtiloArtworkItem> items = const [];
  Map<String, List<String>> alsoOn = const {};

  /// handle key -> state (`ok|timeout|rate_limited|error`).
  Map<String, String> sourceStates = const {};

  String? get focused =>
      savedSelection != null && selected.length == 1 ? selected.first : null;
}

extension PtiloWorkspaceArtistMixLoads on PtiloWorkspaceController {
  PtiloArtistMixState artistMix(String artistId) =>
      externalArtistCaches.mix.putIfAbsent(artistId, PtiloArtistMixState.new);

  Future<void> resolveArtistIdentity(
    String artistId, {
    String name = '',
  }) async {
    if (!isLiveBackend) return;
    final links = externalArtistSection(
      artistId,
      PtiloExternalArtistSection.links,
    ).map((m) => m['url']).whereType<String>().toList();
    final resp = await _safeCall(
      () => client.transport.invoke('artist.resolve', {
        'workspaceId': artistId,
        'displayName': name,
        'links': links,
      }),
    );
    if (_disposed) return;
    final raw = resp?.result is Map
        ? ((resp!.result as Map)['data'] ?? resp.result)
        : null;
    final list = raw is Map ? raw['handles'] : null;
    if (list is! List) return;
    final mix = artistMix(artistId);
    final ids = <String>[];
    final labels = <String, String>{};
    for (final h in list.whereType<Map>()) {
      final id = '${h['workspaceId'] ?? ''}';
      final conf = (h['confidence'] as num?)?.toDouble() ?? 0;
      if (id.isEmpty || conf < 0.5) continue; // suggestions need manual merge
      ids.add(id);
      labels[id] = '${h['engine'] ?? id}';
    }
    mix.handles = ids;
    mix.handleLabels = labels;
    if (mix.selected.isEmpty) mix.selected = ids.toSet();
    _notifyWorkspaceListeners();
    if (ids.length > 1 && mix.items.isEmpty) loadArtistMix(artistId);
  }

  void setArtistMixSelection(String artistId, Set<String> next) {
    final mix = artistMix(artistId);
    mix.savedSelection = null;
    mix.selected = next;
    _reloadMix(artistId);
  }

  /// Long-press: focus one source; again restores previous selection.
  void toggleArtistMixFocus(String artistId, String handle) {
    final mix = artistMix(artistId);
    if (mix.focused == handle) {
      mix.selected = mix.savedSelection ?? mix.handles.toSet();
      mix.savedSelection = null;
    } else {
      mix.savedSelection ??= Set.of(mix.selected);
      mix.selected = {handle};
    }
    _reloadMix(artistId);
  }

  void setArtistMixOptions(
    String artistId, {
    String? sort,
    String? query,
    bool? favoritesOnly,
    int? page,
  }) {
    final mix = artistMix(artistId);
    if (sort != null) mix.sort = sort;
    if (query != null) mix.query = query;
    if (favoritesOnly != null) mix.favoritesOnly = favoritesOnly;
    if (page != null) {
      mix.page = page < 1 ? 1 : page;
      _notifyWorkspaceListeners();
      return;
    }
    _reloadMix(artistId);
  }

  /// Items after the local favorites filter, for the current page.
  List<PtiloArtworkItem> artistMixVisible(String artistId, {int perPage = 30}) {
    final mix = artistMix(artistId);
    final all = mix.favoritesOnly
        ? mix.items.where((a) => bookmarkedIds.contains(a.id)).toList()
        : mix.items;
    if (mix.focused == null) return all; // mixed view: load-more only
    final start = (mix.page - 1) * perPage;
    if (start >= all.length) return const [];
    return all.sublist(start, (start + perPage).clamp(0, all.length));
  }

  int artistMixPageCount(String artistId, {int perPage = 30}) {
    final mix = artistMix(artistId);
    final n = mix.favoritesOnly
        ? mix.items.where((a) => bookmarkedIds.contains(a.id)).length
        : mix.items.length;
    return n == 0 ? 1 : (n / perPage).ceil();
  }

  void _reloadMix(String artistId) {
    final mix = artistMix(artistId);
    mix.cursor = null;
    mix.page = 1;
    mix.items = const [];
    loadArtistMix(artistId);
  }

  Future<void> loadArtistMix(String artistId, {bool more = false}) async {
    if (!isLiveBackend) return;
    final mix = artistMix(artistId);
    if (mix.loading || mix.selected.isEmpty) return;
    if (more && mix.cursor == null && mix.items.isNotEmpty) return;
    mix.loading = true;
    _notifyWorkspaceListeners();
    try {
      final resp = await _safeCall(
        () => client.transport.invoke('artist.works', {
          'handles': mix.selected.toList(),
          'sort': mix.sort,
          if (mix.query.trim().isNotEmpty) 'query': mix.query.trim(),
          if (more && mix.cursor != null) 'cursor': mix.cursor,
          'limit': 30,
        }),
      );
      if (_disposed) return;
      final raw = resp?.result is Map
          ? ((resp!.result as Map)['data'] ?? resp.result)
          : null;
      if (raw is! Map) return;
      final rows = (raw['items'] as List? ?? const [])
          .whereType<Map>()
          .map((m) => Map<String, Object?>.from(m))
          .toList();
      final mapped = _mapSummaries(
        rows.map(PtiloIllustSummary.fromJson).toList(),
      );
      final also = Map<String, List<String>>.of(more ? mix.alsoOn : const {});
      for (var i = 0; i < rows.length && i < mapped.length; i++) {
        final a = rows[i]['alsoOn'];
        if (a is List && a.isNotEmpty) {
          also[mapped[i].id] = a.map((e) => '$e').toList();
        }
      }
      // Pixiv handles are served client-side from the existing caches.
      final pixiv = <PtiloArtworkItem>[
        if (!more)
          for (final h in mix.selected)
            if (!h.startsWith('booru:')) ...?artistIllustsCache[h],
      ];
      mix.items = [...(more ? mix.items : const []), ...pixiv, ...mapped];
      mix.alsoOn = also;
      mix.cursor = raw['cursor'] as String?;
      mix.sourceStates = {
        for (final s in (raw['sources'] as List? ?? const []).whereType<Map>())
          '${s['handle']}': '${s['state']}',
      };
    } finally {
      mix.loading = false;
      if (!_disposed) _notifyWorkspaceListeners();
    }
  }
}
