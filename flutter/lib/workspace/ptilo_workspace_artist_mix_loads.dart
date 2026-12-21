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

  /// Monotonic generation counter to drop stale in-flight `artist.works` replies.
  int requestSeq = 0;

  String? get focused =>
      savedSelection != null && selected.length == 1 ? selected.first : null;
}

extension PtiloWorkspaceArtistMixLoads on PtiloWorkspaceController {
  PtiloArtistMixState artistMix(String artistId) =>
      externalArtistCaches.mix.putIfAbsent(artistId, PtiloArtistMixState.new);

  static final RegExp _numericPixivIdRe = RegExp(r'^\d+$');

  String _normalizePixivArtistNumericId(String id) {
    final trimmed = id.trim();
    final raw = trimmed.startsWith('artist:')
        ? trimmed.substring('artist:'.length).trim()
        : trimmed;
    return _numericPixivIdRe.hasMatch(raw) ? raw : '';
  }

  bool _isPixivArtistWorkspace(String artistId) =>
      !artistId.startsWith('booru:') &&
      !artistId.startsWith('x:') &&
      _normalizePixivArtistNumericId(artistId).isNotEmpty;

  bool _isPixivMixHandle(
    String handle, [
    Map<String, String> labels = const {},
  ]) {
    if ((labels[handle] ?? '').trim().toLowerCase() == 'pixiv') return true;
    return _isPixivArtistWorkspace(handle);
  }

  String? _primaryMixHandle(
    String artistId,
    List<String> handles,
    Map<String, String> labels,
  ) {
    if (handles.contains(artistId)) return artistId;
    if (_isPixivArtistWorkspace(artistId)) {
      final targetUid = _normalizePixivArtistNumericId(artistId);
      for (final h in handles) {
        if (_isPixivMixHandle(h, labels) &&
            _normalizePixivArtistNumericId(h) == targetUid) {
          return h;
        }
      }
      for (final h in handles) {
        if (_isPixivMixHandle(h, labels)) return h;
      }
    }
    return null;
  }

  List<PtiloArtworkItem> _pixivIllustsForMixHandle(
    String artistId,
    String handle,
  ) {
    final direct = artistIllustsCache[handle];
    if (direct != null) return direct;
    if (!handle.startsWith('artist:')) {
      final prefixed = artistIllustsCache['artist:$handle'];
      if (prefixed != null) return prefixed;
    } else {
      final bare = artistIllustsCache[handle.substring('artist:'.length)];
      if (bare != null) return bare;
    }
    final uid = _normalizePixivArtistNumericId(handle);
    if (uid.isNotEmpty && uid == _normalizePixivArtistNumericId(artistId)) {
      return artistIllustsCache[artistId] ?? const [];
    }
    return const [];
  }

  /// Whether multi-site mixing is actively overriding the workspace's native
  /// single-site feed. Staying on only the current page's own source keeps the
  /// native feed active while leaving the source bar visible for opt-in.
  bool isArtistMixActive(String artistId) {
    final mix = artistMix(artistId);
    if (mix.handles.length < 2) return false;
    if (mix.focused != null) return true;
    if (mix.selected.isEmpty) return false;
    if (mix.selected.length > 1) return true;
    final primary = _primaryMixHandle(artistId, mix.handles, mix.handleLabels);
    if (primary != null && mix.selected.single == primary) return false;
    return true;
  }

  void _resetArtistMixToPrimaryOnly(String artistId) {
    final mix = artistMix(artistId);
    mix.requestSeq++;
    mix.savedSelection = null;
    mix.query = '';
    mix.favoritesOnly = false;
    mix.page = 1;
    mix.cursor = null;
    mix.items = const [];
    mix.alsoOn = const {};
    mix.sourceStates = const {};
    mix.loading = false;
    final primary = _primaryMixHandle(artistId, mix.handles, mix.handleLabels);
    mix.selected = primary != null ? {primary} : {};
  }

  void syncPixivIllustsIntoActiveMix(String artistId) {
    if (!isArtistMixActive(artistId)) return;
    final mix = artistMix(artistId);
    final selectedPixiv = mix.selected
        .where((h) => _isPixivMixHandle(h, mix.handleLabels))
        .toList(growable: false);
    if (selectedPixiv.isEmpty) return;
    final pixivItems = <PtiloArtworkItem>[
      for (final h in selectedPixiv) ..._pixivIllustsForMixHandle(artistId, h),
    ];
    if (pixivItems.isEmpty) return;
    final existingIds = {for (final item in mix.items) item.id};
    final missing = [
      for (final item in pixivItems)
        if (existingIds.add(item.id)) item,
    ];
    if (missing.isEmpty) return;
    mix.items = [...missing, ...mix.items];
  }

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
        final seenNormalized = <String>{};
        final labels = <String, String>{};
        for (final h in list.whereType<Map>()) {
          final id = '${h['workspaceId'] ?? ''}'.trim();
          final conf = (h['confidence'] as num?)?.toDouble() ?? 0;
          if (id.isEmpty || conf < 0.5) continue; // suggestions need manual merge
          final engine = '${h['engine'] ?? id}'.trim();
          final normKey = engine.toLowerCase() == 'pixiv'
              ? 'pixiv:${_normalizePixivArtistNumericId(id)}'
              : id.toLowerCase();
          if (!seenNormalized.add(normKey)) continue;
          ids.add(id);
          labels[id] = engine;
        }
        mix.handles = ids;
        mix.handleLabels = labels;
        final primary = _primaryMixHandle(artistId, ids, labels);
        if (mix.selected.isEmpty) {
          mix.selected = primary != null ? {primary} : ids.toSet();
        } else {
          mix.selected = mix.selected.where(ids.contains).toSet();
          if (mix.selected.isEmpty) {
            mix.selected = primary != null ? {primary} : ids.toSet();
          }
        }
        _notifyWorkspaceListeners();
        if (isArtistMixActive(artistId) && mix.items.isEmpty) {
          unawaited(loadArtistMix(artistId));
        }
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
      final targetId = 'artist:$uid';
      _resetArtistMixToPrimaryOnly(targetId);
      final title = displayName.trim().isNotEmpty
          ? displayName.trim()
          : 'Pixiv #$uid';
      openArtistBubble(targetId, title);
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
      final targetId = 'artist:$cleanId';
      _resetArtistMixToPrimaryOnly(targetId);
      openArtistBubble(
        targetId,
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
    mix.requestSeq++;
    mix.cursor = null;
    mix.page = 1;
    mix.items = const [];
    mix.alsoOn = const {};
    mix.sourceStates = const {};
    mix.loading = false;
    if (!isArtistMixActive(artistId)) {
      mix.query = '';
      mix.favoritesOnly = false;
      _notifyWorkspaceListeners();
      if (_isPixivArtistWorkspace(artistId) &&
          !artistIllustsCache.containsKey(artistId) &&
          !isArtistLoading(artistId)) {
        unawaited(loadArtistWorkspace(artistId));
      }
      return;
    }
    _notifyWorkspaceListeners();
    unawaited(loadArtistMix(artistId));
  }

  Future<void> loadArtistMix(String artistId, {bool more = false}) async {
    if (!isLiveBackend) return;
    final mix = artistMix(artistId);
    if (mix.selected.isEmpty) return;
    if (more && mix.loading) return;
    if (more && mix.cursor == null && mix.items.isNotEmpty) return;
    final seq = ++mix.requestSeq;
    final selectedSnapshot = Set<String>.of(mix.selected);
    mix.loading = true;
    _notifyWorkspaceListeners();
    try {
      final hasSelectedPixiv = selectedSnapshot.any(
        (h) => _isPixivMixHandle(h, mix.handleLabels),
      );
      if (!more &&
          hasSelectedPixiv &&
          _isPixivArtistWorkspace(artistId) &&
          !artistIllustsCache.containsKey(artistId) &&
          !isArtistLoading(artistId)) {
        await loadArtistWorkspace(artistId);
        if (_disposed || mix.requestSeq != seq) return;
      }
      final resp = await _safeCall(
        () => client.transport.invoke('artist.works', {
          'handles': selectedSnapshot.toList(),
          'sort': mix.sort,
          if (mix.query.trim().isNotEmpty) 'query': mix.query.trim(),
          if (more && mix.cursor != null) 'cursor': mix.cursor,
          'limit': 30,
        }),
      );
      if (_disposed || mix.requestSeq != seq) return;
      final raw = resp?.result is Map
          ? ((resp!.result as Map)['data'] ?? resp.result)
          : null;
      if (raw is! Map) return;
      final rows = (raw['items'] as List? ?? const [])
          .whereType<Map>()
          .map((m) => Map<String, Object?>.from(m))
          .toList();
      final mapped = <PtiloArtworkItem>[];
      final also = Map<String, List<String>>.of(more ? mix.alsoOn : const {});
      for (final row in rows) {
        final source = ptiloCanonicalSiteKey(row['sourceId'] as String?);
        final PtiloArtworkItem? item;
        if (source == 'pixiv') {
          item = _mapSummaries([PtiloIllustSummary.fromJson(row)]).firstOrNull;
        } else {
          item = mapPtiloRustExternalItems(
            sourceRegistry,
            [row],
            fallbackSourceId: source,
            fallbackDisplayName: sourceCapabilities.displayNameOf(source),
          ).map(externalWorkToArtworkItem).firstOrNull;
        }
        if (item == null) continue;
        mapped.add(item);
        final a = row['alsoOn'];
        if (a is List && a.isNotEmpty) {
          also[item.id] = a.map((e) => '$e').toList();
        }
      }
      // Pixiv handles are served client-side from the existing caches.
      final pixiv = <PtiloArtworkItem>[
        if (!more)
          for (final h in selectedSnapshot)
            if (_isPixivMixHandle(h, mix.handleLabels))
              ..._pixivIllustsForMixHandle(artistId, h),
      ];
      final merged = <PtiloArtworkItem>[];
      final seenIds = <String>{};
      for (final item in [
        ...(more ? mix.items : const <PtiloArtworkItem>[]),
        ...pixiv,
        ...mapped,
      ]) {
        if (seenIds.add('${item.sourceId}:${item.id}')) merged.add(item);
      }
      mix.items = merged;
      mix.alsoOn = also;
      mix.cursor = raw['cursor'] as String?;
      mix.sourceStates = {
        for (final s in (raw['sources'] as List? ?? const []).whereType<Map>())
          '${s['handle']}': '${s['state']}',
      };
    } finally {
      if (mix.requestSeq == seq) {
        mix.loading = false;
        if (!_disposed) _notifyWorkspaceListeners();
      }
    }
  }
}
