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

  PtiloArtistIdentitySnapshot? artistIdentity(String artistId) =>
      externalArtistCaches.identities[artistId];

  bool isArtistIdentityLoading(String artistId) =>
      externalArtistCaches.identityLoading.contains(artistId);

  String? resolvedPixivUserIdForArtist(String artistId) {
    final snapPid = artistIdentity(artistId)?.pixivUserId?.trim();
    if (snapPid != null && RegExp(r'^\d+$').hasMatch(snapPid)) return snapPid;
    for (final handle in artistMix(artistId).handles) {
      if (handle.startsWith('artist:')) {
        final raw = handle.substring('artist:'.length).trim();
        if (RegExp(r'^\d+$').hasMatch(raw)) return raw;
      }
    }
    final creator = externalCreatorHandle(artistId);
    if (creator != null &&
        creator.service.toLowerCase() == 'fanbox' &&
        RegExp(r'^\d+$').hasMatch(creator.creatorId.trim())) {
      return creator.creatorId.trim();
    }
    return null;
  }

  Future<void> resolveArtistIdentity(
    String artistId, {
    String name = '',
    String bio = '',
    List<String> extraLinks = const [],
    List<String> postSources = const [],
    List<String> aliases = const [],
    bool fetchRemote = true,
    bool forceRefresh = false,
  }) async {
    if (!isLiveBackend) return;
    final rawSectionLinks = externalArtistSection(
      artistId,
      PtiloExternalArtistSection.links,
    );
    final linksPayload = <Object?>[
      for (final m in rawSectionLinks)
        if ('${m['url'] ?? m['id'] ?? ''}'.trim().isNotEmpty) m,
    ];
    final seenUrls = <String>{
      for (final m in rawSectionLinks)
        if ('${m['url'] ?? ''}'.trim().isNotEmpty) '${m['url']}'.trim(),
    };
    for (final url in extraLinks) {
      final clean = url.trim();
      if (clean.isNotEmpty && seenUrls.add(clean)) {
        linksPayload.add(clean);
      }
    }
    String? sourceId;
    String? engine;
    String? baseUrl;
    String? apiKey;
    String? userId;
    String? login;
    String? cookie;
    if (artistId.startsWith('booru:')) {
      final parts = artistId.split(':');
      sourceId = parts.length >= 2 && parts[1].isNotEmpty
          ? parts[1]
          : 'danbooru';
      engine =
          PtiloExternalSourcesMixin.resolveRustEngineForSource(sourceId) ??
          sourceId;
      final creds = sourceRegistry.credentialsFor(sourceId);
      final source = sourceRegistry.byId(sourceId);
      final rawBase = creds.customBaseUrl.trim().isNotEmpty
          ? creds.customBaseUrl.trim()
          : (source?.descriptor.baseUrl ?? '');
      if (rawBase.isNotEmpty) baseUrl = rawBase;
      if (creds.apiKey.isNotEmpty) apiKey = creds.apiKey;
      if (creds.userId.isNotEmpty) userId = creds.userId;
      if (creds.username.isNotEmpty) login = creds.username;
      if (creds.cookie.isNotEmpty) cookie = creds.cookie;
    }

    externalArtistCaches.identityLoading.add(artistId);
    try {
      final resp = await _safeCall(
        () => client.transport.invoke('artist.resolve', {
          'workspaceId': artistId,
          'displayName': name,
          'links': linksPayload,
          'fetchRemote': fetchRemote,
          if (forceRefresh) 'forceRefresh': true,
          if (bio.trim().isNotEmpty) 'bio': bio.trim(),
          if (postSources.isNotEmpty) 'postSources': postSources,
          if (aliases.isNotEmpty) 'aliases': aliases,
          if (sourceId != null && sourceId.isNotEmpty) 'sourceId': sourceId,
          if (engine != null && engine.isNotEmpty) 'engine': engine,
          if (baseUrl != null && baseUrl.isNotEmpty) 'baseUrl': baseUrl,
          if (apiKey != null && apiKey.isNotEmpty) 'apiKey': apiKey,
          if (userId != null && userId.isNotEmpty) 'userId': userId,
          if (login != null && login.isNotEmpty) 'login': login,
          if (cookie != null && cookie.isNotEmpty) 'cookie': cookie,
        }),
      );
      if (_disposed) return;
      final raw = resp?.result is Map
          ? ((resp!.result as Map)['data'] ?? resp.result)
          : null;
      if (raw is! Map) return;
      final map = Map<String, Object?>.from(raw);
      final parsed = PtiloArtistIdentitySnapshot.fromJson(map);
      final prev = externalArtistCaches.identities[artistId];
      externalArtistCaches.identities[artistId] = _mergeIdentitySnapshots(
        prev,
        parsed,
      );
      final list = map['handles'];
      if (list is List) {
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
      } else {
        _notifyWorkspaceListeners();
      }
    } finally {
      externalArtistCaches.identityLoading.remove(artistId);
      if (!_disposed) _notifyWorkspaceListeners();
    }
  }

  Future<void> reportExternalCreatorMetadata(
    String artistId, {
    String displayName = '',
    String bio = '',
    List<String> urls = const [],
    List<String> aliases = const [],
  }) {
    return resolveArtistIdentity(
      artistId,
      name: displayName,
      bio: bio,
      extraLinks: urls,
      aliases: aliases,
      fetchRemote: false,
    );
  }

  void openPixivForExternalArtist(
    String artistId, {
    String displayName = '',
    String? explicitPixivUserId,
  }) {
    final explicitClean = explicitPixivUserId?.trim() ?? '';
    final uid = RegExp(r'^\d+$').hasMatch(explicitClean)
        ? explicitClean
        : resolvedPixivUserIdForArtist(artistId);
    if (uid != null && uid.isNotEmpty) {
      final title = displayName.trim().isNotEmpty
          ? displayName.trim()
          : 'Pixiv #$uid';
      openArtistBubble('artist:$uid', title);
      return;
    }
    final cachedName = artistIdentity(artistId)?.displayName.trim() ?? '';
    var searchTerm = displayName.trim().isNotEmpty
        ? displayName.trim()
        : cachedName;
    if (searchTerm.isEmpty || searchTerm == artistId) {
      final parts = artistId.split(':');
      searchTerm = (parts.isNotEmpty ? parts.last : artistId)
          .replaceAll('_', ' ')
          .trim();
    }
    if (searchTerm.isNotEmpty) {
      openPixivArtistSearch(searchTerm);
    }
  }

  Future<void> openArtistPlatformIdentity(PtiloArtistPlatformId item) async {
    final cleanId = item.nativeId.trim();
    if (item.platform == 'pixiv' && RegExp(r'^\d+$').hasMatch(cleanId)) {
      openArtistBubble(
        'artist:$cleanId',
        item.displayLabel.isNotEmpty ? item.displayLabel : 'Pixiv #$cleanId',
      );
      return;
    }
    if (item.workspaceId.isNotEmpty) {
      openArtistBubble(
        item.workspaceId,
        item.displayLabel.isNotEmpty ? item.displayLabel : cleanId,
      );
      return;
    }
    if (item.profileUrl.trim().isNotEmpty) {
      await openExternalUrl(item.profileUrl.trim());
    }
  }

  PtiloArtistIdentitySnapshot _mergeIdentitySnapshots(
    PtiloArtistIdentitySnapshot? prev,
    PtiloArtistIdentitySnapshot next,
  ) {
    if (prev == null) return next;
    final seenPid = <String>{
      for (final p in next.platformIds)
        '${p.platform}:${p.service}:${p.nativeId}',
    };
    final mergedPids = <PtiloArtistPlatformId>[
      ...next.platformIds,
      for (final p in prev.platformIds)
        if (seenPid.add('${p.platform}:${p.service}:${p.nativeId}')) p,
    ];
    final seenAliases = <String>{...next.aliases};
    final mergedAliases = <String>[
      ...next.aliases,
      for (final a in prev.aliases)
        if (seenAliases.add(a)) a,
    ];
    return PtiloArtistIdentitySnapshot(
      identityId: next.identityId.isNotEmpty ? next.identityId : prev.identityId,
      displayName: next.displayName.isNotEmpty
          ? next.displayName
          : prev.displayName,
      primary: next.primary.isNotEmpty ? next.primary : prev.primary,
      pixivUserId: (next.pixivUserId ?? '').isNotEmpty
          ? next.pixivUserId
          : prev.pixivUserId,
      bio: next.bio.trim().isNotEmpty ? next.bio : prev.bio,
      bioMarkdown: next.bioMarkdown.trim().isNotEmpty
          ? next.bioMarkdown
          : prev.bioMarkdown,
      avatarUrl: next.avatarUrl.isNotEmpty ? next.avatarUrl : prev.avatarUrl,
      bannerUrl: next.bannerUrl.isNotEmpty ? next.bannerUrl : prev.bannerUrl,
      aliases: mergedAliases,
      rawUrls: next.rawUrls.isNotEmpty ? next.rawUrls : prev.rawUrls,
      sourceMeta: next.sourceMeta.isNotEmpty ? next.sourceMeta : prev.sourceMeta,
      platformIds: mergedPids,
      handles: next.handles.isNotEmpty ? next.handles : prev.handles,
      fetchedFromRemote: next.fetchedFromRemote || prev.fetchedFromRemote,
      updatedAt: next.updatedAt > 0 ? next.updatedAt : prev.updatedAt,
    );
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
