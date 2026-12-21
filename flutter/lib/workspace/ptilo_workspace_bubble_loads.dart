part of 'ptilo_workspace_controller.dart';

enum PtiloArtistContent { manga, novels, bookmarks }

extension PtiloWorkspaceBubbleLoads on PtiloWorkspaceController {
  ({Object token, int accountId}) _beginBubbleLoad(
    String workspaceId, [
    PtiloArtistContent? content,
  ]) {
    final token = Object();
    _bubbleRequests[(workspaceId, content)] = (
      token: token,
      inBubble: bubbles.workspaces.any(
        (item) => item.workspaceId == workspaceId,
      ),
    );
    return (token: token, accountId: _activeReviewAccountId);
  }

  bool _isCurrentBubbleLoad(
    String workspaceId,
    ({Object token, int accountId}) request, [
    PtiloArtistContent? content,
  ]) =>
      !_disposed &&
      identical(
        _bubbleRequests[(workspaceId, content)]?.token,
        request.token,
      ) &&
      request.accountId == _activeReviewAccountId;

  void _finishBubbleLoad(
    String workspaceId,
    Object token, [
    PtiloArtistContent? content,
  ]) {
    if (identical(_bubbleRequests[(workspaceId, content)]?.token, token)) {
      _bubbleRequests.remove((workspaceId, content));
    }
  }

  void _reportBubbleUsage(String workspaceId, {bool isLoading = false}) {
    final idx = bubbles.workspaces.indexWhere(
      (w) => w.workspaceId == workspaceId,
    );
    if (idx < 0) return;
    final ws = bubbles.workspaces[idx];
    if (ws.dormant) return;
    final int estimatedBytes;
    final int itemCount;
    switch (ws.kind) {
      case WorkspaceBubbleKind.artist:
        final artistId = ws.artistId.isEmpty ? ws.workspaceId : ws.artistId;
        final worksCount =
            (artistIllustsCache[artistId]?.length ?? 0) +
            (artistMangaCache[artistId]?.length ?? 0) +
            (artistNovelsCache[artistId]?.length ?? 0);
        final bookmarksCount = artistBookmarksCache[artistId]?.length ?? 0;
        itemCount = worksCount + bookmarksCount;
        estimatedBytes = estimateArtistWorkspaceBytes(
          worksCount: worksCount,
          bookmarksCount: bookmarksCount,
          artworkTabsCount: ws.localDetailStack.length,
        );
      case WorkspaceBubbleKind.novel:
        final read = novelReadCache[ws.workspaceId];
        final textChars = read?.text.length ?? 0;
        final imageCount = read?.embeddedImageUrls.length ?? 0;
        itemCount = imageCount;
        estimatedBytes = estimateNovelWorkspaceBytes(
          textChars: textChars,
          imageCount: imageCount,
        );
      case WorkspaceBubbleKind.specialPanel:
      case WorkspaceBubbleKind.novelSeries:
      case WorkspaceBubbleKind.manga:
      case WorkspaceBubbleKind.custom:
        itemCount = ws.itemCount;
        estimatedBytes = estimateSpecialPanelBytes(
          itemCount: itemCount,
          hasDetailOpen: ws.localDetailStack.isNotEmpty,
        );
    }
    bubbles.reportWorkspaceUsage(
      workspaceId,
      estimatedBytes: estimatedBytes,
      itemCount: itemCount,
      isLoading: isLoading,
    );
  }

  void _discardClosedBubbleLoads() {
    final openIds = {
      for (final workspace in bubbles.workspaces) workspace.workspaceId,
    };
    final liveArtistIds = {
      for (final workspace in bubbles.workspaces)
        if (!workspace.dormant) ...[
          workspace.workspaceId,
          if (workspace.artistId.isNotEmpty) workspace.artistId,
        ],
    };
    _bubbleRequests.removeWhere(
      (key, req) => req.inBubble && !openIds.contains(key.$1),
    );
    final detailKeys = {
      for (final workspace in bubbles.workspaces)
        for (final workId in workspace.localDetailStack)
          (workspace.workspaceId, workId),
    };
    _bubbleDetails.removeWhere((key, _) => !detailKeys.contains(key));
    // 关闭或休眠气泡后，顺带把超出常规容量的离屏画师缓存收缩回保护集合内。
    artistIllustsCache.trimTo(20, isProtected: liveArtistIds.contains);
    artistIllustsNextCursorCache.trimTo(
      20,
      isProtected: liveArtistIds.contains,
    );
    artistMangaCache.trimTo(20, isProtected: liveArtistIds.contains);
    artistBookmarksCache.trimTo(16, isProtected: liveArtistIds.contains);
    artistNovelsCache.trimTo(16, isProtected: liveArtistIds.contains);
  }

  void openBubbleDetail(
    String workspaceId,
    PtiloArtworkItem artwork, {
    int page = 0,
  }) {
    if (!bubbles.workspaces.any((item) => item.workspaceId == workspaceId)) {
      return;
    }
    if (artwork.sourceId != 'webpage') {
      unawaited(recordBrowseHistory(artwork));
    }
    _bubbleDetails[(workspaceId, artwork.id)] = (artwork: artwork, page: page);
    bubbles.openLocalDetail(workspaceId, artwork.id);
    _reportBubbleUsage(workspaceId);
  }

  ({PtiloArtworkItem artwork, int page})? bubbleDetail(
    String workspaceId,
    String workId,
  ) => _bubbleDetails[(workspaceId, workId)];

  /// Pawchive-family engines whose artist handle is `service:creatorId`.
  static const _pawchiveEngines = {
    'pawchive',
    'pawarchive',
    'kemono',
    'coomer',
    'creator_archive',
  };

  ({String service, String creatorId})? _pawchiveCreatorHandle(
    String engine,
    List<String> parts,
  ) {
    if (!_pawchiveEngines.contains(engine.toLowerCase()) || parts.length < 4) {
      return null;
    }
    final service = parts[2].trim();
    final creatorId = parts.sublist(3).join(':').trim();
    if (service.isEmpty || creatorId.isEmpty) return null;
    return (service: service, creatorId: creatorId);
  }

  bool isArtistLoading(String artistId, [PtiloArtistContent? content]) =>
      _bubbleRequests.containsKey((artistId, content));

  Future<void> loadArtistWorkspace(
    String artistId, {
    bool forceRefresh = false,
  }) async {
    if (!isLiveBackend) return;
    // External Booru / CreatorArchive artist workspace (`booru:<site>:<artistTag>`)
    if (artistId.startsWith('booru:')) {
      final parts = artistId.split(':');
      final rawSourceId = parts.length >= 2 && parts[1].isNotEmpty
          ? parts[1]
          : 'danbooru';
      final sourceId = ptiloCanonicalSiteKey(rawSourceId);
      final engine =
          PtiloExternalSourcesMixin.resolveRustEngineForSource(sourceId) ??
          sourceId;
      final creds = sourceRegistry.credentialsFor(sourceId);
      final source = sourceRegistry.byId(sourceId);
      final baseUrl = creds.customBaseUrl.trim().isNotEmpty
          ? creds.customBaseUrl.trim()
          : source?.descriptor.baseUrl;
      final artistTag = parts.length >= 3
          ? parts.sublist(2).join(':')
          : artistId.replaceFirst('booru:', '');
      if (artistTag.trim().isEmpty) return;
      // Pawchive-family creators (`booru:<site>:<service>:<creatorId>`) go
      // through the creator feed, preserving service and native IDs.
      final creator = _pawchiveCreatorHandle(engine, parts);
      final request = _beginBubbleLoad(artistId);
      try {
        if (creator != null) {
          final result = await PtiloQjsSiteBridge.creator(
            sourceRegistry,
            sourceId,
            service: creator.service,
            creatorId: creator.creatorId,
            method: 'creatorPosts',
          );
          if (result?['items'] is List) {
            final items = result!['items'] as List;
            if (_isCurrentBubbleLoad(artistId, request)) {
              artistIllustsCache[artistId] = PtiloQjsSiteBridge.creatorWorks(
                sourceRegistry,
                items,
                sourceId,
              ).map(externalWorkToArtworkItem).toList();
              _notifyWorkspaceListeners();
              final postSources = <String>[
                for (final m in items.whereType<Map>())
                  if ('${m['source'] ?? m['sourceUrl'] ?? ''}'
                      .trim()
                      .isNotEmpty)
                    '${m['source'] ?? m['sourceUrl']}',
              ];
              if (postSources.isNotEmpty) {
                unawaited(
                  resolveArtistIdentity(
                    artistId,
                    postSources: postSources,
                    fetchRemote: false,
                  ),
                );
              }
            }
            return;
          }
        } else {
          // Unified external Booru path: route through QJS site plugins first,
          // falling back to Rust external_sites inside readExternalPage so all
          // sites (Gelbooru, Safebooru, Rule34, Yande.re, Konachan, Danbooru…)
          // preserve sourceId, mediaHeaders, sampleUrl, tagGroups & artistId.
          try {
            final pageResult = await readExternalPage(
              sourceId: sourceId,
              page: 1,
              isCurrent: () => _isCurrentBubbleLoad(artistId, request),
              ratings: searchHideR18 ? const ['safe'] : const <String>[],
              query: artistTag.trim(),
            );
            if (pageResult != null &&
                _isCurrentBubbleLoad(artistId, request)) {
              artistIllustsCache[artistId] = pageResult.items
                  .map(externalWorkToArtworkItem)
                  .toList(growable: false);
              artistIllustsNextCursorCache[artistId] = pageResult.hasNextPage
                  ? '2'
                  : null;
              _notifyWorkspaceListeners();
              final postSources = <String>[
                for (final w in pageResult.items)
                  if (w.originUrl.trim().isNotEmpty)
                    w.originUrl.trim()
                  else if (w.sourceUrl.trim().isNotEmpty)
                    w.sourceUrl.trim(),
              ];
              if (postSources.isNotEmpty) {
                unawaited(
                  resolveArtistIdentity(
                    artistId,
                    postSources: postSources,
                    fetchRemote: false,
                  ),
                );
              }
              return;
            }
          } catch (_) {
            // Fall through to direct Rust RPC fallback below.
          }
        }
        final resp = await _safeCall(
          () => creator != null
              ? client.transport.invoke('pawchive.creator_posts', {
                  'engine': engine,
                  'sourceId': sourceId,
                  'service': creator.service,
                  'artistId': creator.creatorId,
                  if (baseUrl != null && baseUrl.isNotEmpty) 'baseUrl': baseUrl,
                  if (creds.apiKey.isNotEmpty) 'apiKey': creds.apiKey,
                  if (creds.userId.isNotEmpty) 'userId': creds.userId,
                  if (creds.username.isNotEmpty) 'login': creds.username,
                  if (creds.cookie.isNotEmpty) 'cookie': creds.cookie,
                  'page': 0,
                  'limit': 50,
                })
              : client.transport.invoke('booru.search', {
                  'engine': engine,
                  'sourceId': sourceId,
                  if (baseUrl != null && baseUrl.isNotEmpty) 'baseUrl': baseUrl,
                  if (creds.apiKey.isNotEmpty) 'apiKey': creds.apiKey,
                  if (creds.userId.isNotEmpty) 'userId': creds.userId,
                  if (creds.username.isNotEmpty) 'login': creds.username,
                  if (creds.cookie.isNotEmpty) 'cookie': creds.cookie,
                  'tags': [artistTag.trim()],
                  'page': 1,
                  'limit': 30,
                }),
        );
        final rawData = resp?.result is Map
            ? ((resp!.result as Map)['data'] ?? resp.result)
            : null;
        final rawItems = rawData is Map ? rawData['items'] : null;
        if (rawItems is List && _isCurrentBubbleLoad(artistId, request)) {
          final works = mapPtiloRustExternalItems(
            sourceRegistry,
            rawItems,
            fallbackSourceId: sourceId,
            fallbackDisplayName: source?.descriptor.displayName ?? sourceId,
          );
          artistIllustsCache[artistId] = works
              .map(externalWorkToArtworkItem)
              .toList(growable: false);
          artistIllustsNextCursorCache[artistId] =
              (rawData is Map && rawData['hasNextPage'] == true) ? '2' : null;
          _notifyWorkspaceListeners();
          final postSources = <String>[
            for (final m in rawItems.whereType<Map>())
              if ('${m['originUrl'] ?? m['source'] ?? m['sourceUrl'] ?? ''}'
                  .trim()
                  .isNotEmpty)
                '${m['originUrl'] ?? m['source'] ?? m['sourceUrl']}',
          ];
          if (postSources.isNotEmpty) {
            unawaited(
              resolveArtistIdentity(
                artistId,
                postSources: postSources,
                fetchRemote: false,
              ),
            );
          }
        }
      } finally {
        _finishBubbleLoad(artistId, request.token);
        if (!_disposed) {
          _reportBubbleUsage(artistId);
          _notifyWorkspaceListeners();
        }
      }
      return;
    }
    final raw = artistId.startsWith('artist:')
        ? artistId.substring('artist:'.length)
        : artistId;
    final uid = int.tryParse(raw);
    if (uid == null || uid <= 0) return;

    final request = _beginBubbleLoad(artistId);

    try {
      // Fast path: single Rust roundtrip fetches profile + illusts in parallel
      // over HTTP/2 with TTL/singleflight cache and auto-prefetches thumbnails.
      final bundle = await _safeCall(
        () =>
            client.getUserWorkspaceBundleRust(uid, forceRefresh: forceRefresh),
      );
      if (!_isCurrentBubbleLoad(artistId, request)) return;
      if (bundle != null && bundle['profile'] is Map<String, Object?>) {
        final profileMap = bundle['profile'] as Map<String, Object?>;
        _publishArtistProfile(artistId, PtiloUserDetail.fromJson(profileMap));
        final illustsMap = bundle['illusts'];
        if (illustsMap is Map<String, Object?>) {
          final rawItems = illustsMap['items'];
          if (rawItems is List) {
            final summaries = rawItems
                .whereType<Map<String, Object?>>()
                .map(PtiloIllustSummary.fromJson)
                .toList(growable: false);
            artistIllustsCache[artistId] = _mapSummaries(summaries);
            artistIllustsNextCursorCache[artistId] = _nonEmptyCursor(
              illustsMap['nextCursor'],
            );
            syncPixivIllustsIntoActiveMix(artistId);
          }
        }
        final rawArtistTags = bundle['artistTags'];
        if (rawArtistTags is List) {
          artistTagsCache[artistId] = [
            for (final entry in rawArtistTags.whereType<Map>())
              if ((entry['name']?.toString().trim() ?? '').isNotEmpty)
                (
                  name: entry['name'].toString().trim(),
                  translatedName: entry['translatedName']?.toString().trim(),
                  count: (entry['count'] as num?)?.toInt() ?? 1,
                ),
          ];
        }
        if (illustsMap is Map<String, Object?> && illustsMap['items'] is List) {
          return;
        }
      }

      // Compatibility fallback for legacy Kotlin daemon: fetch only visible
      // Tab 0 (profile + illusts) immediately instead of contending with
      // hidden Manga/Bookmarks tabs.
      Future<void> publish<T>(
        Future<T> Function() fetch,
        void Function(T) apply,
      ) async {
        final data = await _safeCall(fetch);
        if (data == null || !_isCurrentBubbleLoad(artistId, request)) return;
        apply(data);
        _notifyWorkspaceListeners();
      }

      await Future.wait([
        publish(
          () => client.getUserProfile(uid, forceRefresh: forceRefresh),
          (profile) => _publishArtistProfile(artistId, profile),
        ),
        publish(
          () => client.getUserIllustrations(
            uid,
            limit: 30,
            forceRefresh: forceRefresh,
          ),
          (illusts) {
            artistIllustsCache[artistId] = _mapSummaries(illusts.items);
            artistIllustsNextCursorCache[artistId] = _nonEmptyCursor(
              illusts.nextCursor,
            );
            syncPixivIllustsIntoActiveMix(artistId);
          },
        ),
      ]);
    } finally {
      _finishBubbleLoad(artistId, request.token);
      if (!_disposed) {
        _reportBubbleUsage(artistId);
        _notifyWorkspaceListeners();
      }
    }
  }

  String? _nonEmptyCursor(Object? raw) {
    final cursor = raw?.toString().trim();
    return cursor == null || cursor.isEmpty ? null : cursor;
  }

  Future<void> loadMoreArtistIllustrations(String artistId) async {
    if (!isLiveBackend || isArtistLoading(artistId)) return;
    final cursor = artistIllustsNextCursorCache[artistId];
    if (cursor == null || cursor.isEmpty) return;

    if (artistId.startsWith('booru:')) {
      final nextPage = int.tryParse(cursor);
      if (nextPage == null || nextPage < 2) return;
      final parts = artistId.split(':');
      final rawSourceId = parts.length >= 2 && parts[1].isNotEmpty
          ? parts[1]
          : 'danbooru';
      final sourceId = ptiloCanonicalSiteKey(rawSourceId);
      final engine =
          PtiloExternalSourcesMixin.resolveRustEngineForSource(sourceId) ??
          sourceId;
      if (_pawchiveCreatorHandle(engine, parts) != null) return;
      final artistTag = parts.length >= 3
          ? parts.sublist(2).join(':').trim()
          : artistId.replaceFirst('booru:', '').trim();
      if (artistTag.isEmpty) return;

      final request = _beginBubbleLoad(artistId);
      _notifyWorkspaceListeners();
      try {
        final pageResult = await readExternalPage(
          sourceId: sourceId,
          page: nextPage,
          isCurrent: () => _isCurrentBubbleLoad(artistId, request),
          ratings: searchHideR18 ? const ['safe'] : const <String>[],
          query: artistTag,
        );
        if (pageResult == null || !_isCurrentBubbleLoad(artistId, request)) {
          return;
        }
        final existing = artistIllustsCache[artistId] ?? const [];
        final ids = existing.map((item) => '${item.sourceId}:${item.id}').toSet();
        final nextItems = pageResult.items.map(externalWorkToArtworkItem);
        artistIllustsCache[artistId] = [
          ...existing,
          for (final item in nextItems)
            if (ids.add('${item.sourceId}:${item.id}')) item,
        ];
        artistIllustsNextCursorCache[artistId] = pageResult.hasNextPage
            ? '${nextPage + 1}'
            : null;
      } catch (_) {
        artistIllustsNextCursorCache[artistId] = null;
      } finally {
        _finishBubbleLoad(artistId, request.token);
        if (!_disposed) {
          _reportBubbleUsage(artistId);
          _notifyWorkspaceListeners();
        }
      }
      return;
    }

    final raw = artistId.replaceFirst(RegExp(r'^artist:'), '');
    final uid = int.tryParse(raw);
    if (uid == null || uid <= 0) return;

    final request = _beginBubbleLoad(artistId);
    _notifyWorkspaceListeners();
    try {
      final page = await _safeCall(
        () => client.getUserIllustrations(uid, limit: 30, cursor: cursor),
      );
      if (page == null || !_isCurrentBubbleLoad(artistId, request)) return;

      final existing = artistIllustsCache[artistId] ?? const [];
      final ids = existing.map((item) => item.id).toSet();
      final nextItems = _mapSummaries(page.items);
      artistIllustsCache[artistId] = [
        ...existing,
        for (final item in nextItems)
          if (ids.add(item.id)) item,
      ];
      final nextCursor = _nonEmptyCursor(page.nextCursor);
      artistIllustsNextCursorCache[artistId] = nextCursor == cursor
          ? null
          : nextCursor;
    } finally {
      _finishBubbleLoad(artistId, request.token);
      if (!_disposed) {
        _reportBubbleUsage(artistId);
        _notifyWorkspaceListeners();
      }
    }
  }

  void _publishArtistProfile(String artistId, PtiloUserDetail profile) {
    artistProfileCache[artistId] = profile;
    _updateArtistFollow(artistId, profile.isFollowed);
    bubbles.updateWorkspaceMeta(
      artistId,
      displayTitle: profile.name.isEmpty ? null : profile.name,
      avatarUrl: profile.avatarUrl.isEmpty ? null : profile.avatarUrl,
      itemCount:
          profile.totalIllusts + profile.totalManga + profile.totalNovels,
    );
  }

  /// Load a supplemental section only when the active workspace needs it.
  Future<void> loadArtistContent(
    String artistId,
    PtiloArtistContent content, {
    bool forceRefresh = false,
  }) async {
    if (!isLiveBackend) return;
    final uid = int.tryParse(artistId.replaceFirst(RegExp(r'^artist:'), ''));
    if (uid == null || uid <= 0) return;
    final cache = switch (content) {
      PtiloArtistContent.manga => artistMangaCache,
      PtiloArtistContent.novels => artistNovelsCache,
      PtiloArtistContent.bookmarks => artistBookmarksCache,
    };
    if (isArtistLoading(artistId, content) ||
        (!forceRefresh && cache.containsKey(artistId))) {
      return;
    }

    final request = _beginBubbleLoad(artistId, content);
    _notifyWorkspaceListeners();
    Future<void> publish<T>(
      Future<PtiloPagedResult<T>> Function() fetch,
      List<PtiloArtworkItem> Function(List<T>) map,
    ) async {
      final page = await _safeCall(fetch);
      if (page != null && _isCurrentBubbleLoad(artistId, request, content)) {
        cache[artistId] = map(page.items);
      }
    }

    try {
      switch (content) {
        case PtiloArtistContent.manga:
          await publish(
            () => client.getUserManga(uid, forceRefresh: forceRefresh),
            _mapSummaries,
          );
        case PtiloArtistContent.novels:
          await publish(
            () => client.getUserNovels(uid, forceRefresh: forceRefresh),
            _mapNovelSummaries,
          );
        case PtiloArtistContent.bookmarks:
          await publish(
            () => client.getUserBookmarks(uid, forceRefresh: forceRefresh),
            _mapSummaries,
          );
      }
    } finally {
      _finishBubbleLoad(artistId, request.token, content);
      if (!_disposed) {
        _reportBubbleUsage(artistId);
        _notifyWorkspaceListeners();
      }
    }
  }

  Future<void> loadArtistRelated(
    String artistId, {
    bool forceRefresh = false,
    List<String> seedTags = const [],
  }) async {
    if (!isLiveBackend) return;
    if (!forceRefresh && (artistRelatedCache[artistId]?.isNotEmpty ?? false)) {
      return;
    }
    if (loadingArtistRelatedIds.contains(artistId)) return;

    if (artistId.startsWith('booru:')) {
      final stripped = artistId.substring('booru:'.length);
      final parts = stripped.split(':');
      final sourceId = parts.isNotEmpty && parts.first.trim().isNotEmpty
          ? parts.first.trim()
          : 'danbooru';
      final service = parts.length >= 3 ? parts[1].trim() : null;
      final rawArtist = parts.length >= 3
          ? parts.sublist(2).join(':').trim()
          : (parts.length == 2 ? parts[1].trim() : stripped.trim());
      final engine =
          PtiloExternalSourcesMixin.resolveRustEngineForSource(sourceId) ??
          sourceId;
      final creds = sourceRegistry.credentialsFor(sourceId);
      final source = sourceRegistry.byId(sourceId);
      final baseUrl = creds.customBaseUrl.trim().isNotEmpty
          ? creds.customBaseUrl.trim()
          : source?.descriptor.baseUrl;
      final effectiveTags = <String>[
        ...seedTags,
        if (seedTags.isEmpty)
          for (final w in (artistIllustsCache[artistId] ?? const []).take(12))
            ...w.tags.take(6),
      ];
      loadingArtistRelatedIds.add(artistId);
      _notifyWorkspaceListeners();
      try {
        final res = await _safeCall(
          () => client.fetchExternalRelatedArtistsRust(
            engine: engine,
            sourceId: sourceId,
            baseUrl: baseUrl,
            artistId: rawArtist,
            service: service,
            tags: effectiveTags.take(24).toList(growable: false),
            limit: 12,
            apiKey: creds.apiKey,
            userId: creds.userId,
            login: creds.username,
            cookie: creds.cookie,
          ),
        );
        final rawItems = res?['items'];
        if (rawItems is List && !_disposed) {
          artistRelatedCache[artistId] = [
            for (final entry in rawItems.whereType<Map>())
              PtiloUserSearchSummary.fromJson(entry.cast<String, Object?>()),
          ];
        }
      } finally {
        loadingArtistRelatedIds.remove(artistId);
        if (!_disposed) _notifyWorkspaceListeners();
      }
      return;
    }

    final raw = artistId.startsWith('artist:')
        ? artistId.substring('artist:'.length)
        : artistId;
    final uid = int.tryParse(raw);
    if (uid == null || uid <= 0) return;
    loadingArtistRelatedIds.add(artistId);
    _notifyWorkspaceListeners();
    try {
      final res = await _safeCall(
        () => client.getUserRelatedRust(uid, forceRefresh: forceRefresh),
      );
      final rawItems = res?['items'];
      if (rawItems is List && !_disposed) {
        artistRelatedCache[artistId] = [
          for (final entry in rawItems.whereType<Map<String, Object?>>())
            PtiloUserSearchSummary.fromJson(entry),
        ];
      }
    } finally {
      loadingArtistRelatedIds.remove(artistId);
      if (!_disposed) _notifyWorkspaceListeners();
    }
  }

  void setArtistTagFilter(String artistId, String? tag) {
    final normalized = tag?.trim();
    final scopeKey = 'artist:$artistId';
    if (normalized == null || normalized.isEmpty) {
      artistActiveTagFilter.remove(artistId);
      updateCollectionFilter(scopeKey, (f) => f.copyWith(clearTag: true));
      if (stateStore.revision > 0) {
        unawaited(_safeCall(() => stateStore.setArtistTagFilter(null)));
      }
    } else {
      artistActiveTagFilter[artistId] = normalized;
      updateCollectionFilter(scopeKey, (f) => f.copyWith(tag: normalized));
      if (stateStore.revision > 0) {
        unawaited(_safeCall(() => stateStore.setArtistTagFilter(normalized)));
      }
    }
  }

  List<({String name, String? translatedName, int count})> artistTagFacetsFor(
    String artistId,
    List<PtiloArtworkItem> works, {
    bool preferCached = true,
  }) {
    final cached = preferCached ? artistTagsCache[artistId] : null;
    if (cached != null && cached.isNotEmpty) return cached;
    final counts = <String, int>{};
    for (final w in works) {
      for (final tag in w.tags) {
        final clean = tag.trim();
        if (clean.isNotEmpty) {
          counts[clean] = (counts[clean] ?? 0) + 1;
        }
      }
    }
    final sorted = counts.entries.toList()
      ..sort((a, b) => b.value.compareTo(a.value));
    return [
      for (final e in sorted.take(24))
        (name: e.key, translatedName: null, count: e.value),
    ];
  }

  List<PtiloArtworkItem> filterArtistWorksLocally(
    String artistId,
    List<PtiloArtworkItem> works,
  ) {
    final scopeKey = 'artist:$artistId';
    final base = collectionFilterFor(scopeKey);
    final legacyTag = artistActiveTagFilter[artistId];
    final effective = (base.tag == null && legacyTag != null)
        ? base.copyWith(tag: legacyTag)
        : base;
    return filterCollectionWithUnified(
      scope: 'artist',
      scopeKey: scopeKey,
      items: works,
      filter: effective,
    );
  }

  Future<void> loadNovelContent(String workspaceId) async {
    final raw = workspaceId.startsWith('novel:')
        ? workspaceId.substring('novel:'.length)
        : workspaceId;
    final nid = int.tryParse(raw);
    if (nid == null || nid <= 0) return;
    final request = _beginBubbleLoad(workspaceId);
    final read = await _safeCall(() => client.readNovel(nid));
    final isCurrent = _isCurrentBubbleLoad(workspaceId, request);
    _finishBubbleLoad(workspaceId, request.token);
    if (isCurrent && read != null) {
      novelReadCache[workspaceId] = read;
      _reportBubbleUsage(workspaceId);
      _notifyWorkspaceListeners();
    }
  }
}
