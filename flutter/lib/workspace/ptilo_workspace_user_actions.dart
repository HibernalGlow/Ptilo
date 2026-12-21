part of 'ptilo_workspace_controller.dart';

/// 用户直接触发的业务操作：已读记录、收藏、登录、关注、收藏标签、媒体视角。
extension PtiloWorkspaceUserActions on PtiloWorkspaceController {
  /// Quick-review read key (design D2): Pixiv keeps the legacy bare id so
  /// existing history stays readable; other sources use the composite
  /// `{sourceId}:illust:{id}` key so same-numbered works never collide.
  String quickReviewKeyFor(PtiloArtworkItem art) =>
      sourceCapabilities.isPixivBacked(art.sourceId)
      ? art.id
      : QuickReviewController.compositeWorkKey(art.id, sourceId: art.sourceId);

  /// 全局记录单页已读（供详情页、多图轮播、回顾与收藏统一调用，1:1 对齐原版 `QuickReviewActivityStore.recordSeenPage`）。
  void recordArtworkPageSeen(
    PtiloArtworkItem art,
    int pageIndex, {
    int? totalPages,
  }) {
    if (isLiveBackend && !quickReviewReady) return;
    final detailPages = detailCache[art.detailCacheKey]?.pageUrls.length ?? 0;
    final resolvedTotal =
        totalPages ?? (detailPages > 0 ? detailPages : art.pageCount);
    quickReview.recordSeenPage(
      quickReviewKeyFor(art),
      pageIndex,
      pageCount: resolvedTotal < 1 ? 1 : resolvedTotal,
    );
  }

  /// GAP-ME-004: 复合键 Keep 查询（兼容 `sourceId:id` 与旧数值 `keptIds`）。
  String canonicalKeepKey(PtiloArtworkItem art) => '${art.sourceId}:${art.id}';

  bool isArtworkKept(PtiloArtworkItem art) {
    final key = canonicalKeepKey(art);
    if (stateStore.revision > 0 &&
        stateStore.current.libraryGuard.accountId != null) {
      return stateStore.current.libraryGuard.keptKeys.contains(key);
    }
    return keptKeys.contains(key) ||
        (art.mediaType != PtiloMediaLens.novel &&
            sourceCapabilities.isPixivBacked(art.sourceId) &&
            art.numericId > 0 &&
            keptIds.contains(art.numericId));
  }

  Future<void> toggleKeep(PtiloArtworkItem art) async {
    final key = canonicalKeepKey(art);
    final status = await client.toggleKeep(
      art.numericId,
      accountId: activeAccountId,
      sourceId: art.sourceId,
      nativeId: art.id,
    );
    if (status.kept) {
      keptKeys.add(key);
      if (art.mediaType != PtiloMediaLens.novel &&
          sourceCapabilities.isPixivBacked(art.sourceId) &&
          art.numericId > 0) {
        keptIds.add(art.numericId);
      }
    } else {
      keptKeys.remove(key);
      if (art.mediaType != PtiloMediaLens.novel &&
          sourceCapabilities.isPixivBacked(art.sourceId) &&
          art.numericId > 0) {
        keptIds.remove(art.numericId);
      }
    }
    if (stateStore.revision > 0) {
      unawaited(_safeCall(() => stateStore.setKept(key, status.kept)));
    }
    _notifyWorkspaceListeners();
  }

  /// Syncs in-memory Keep flags after Rust Reaction mutations without
  /// re-invoking legacy `keep.toggle` (prevents ping-pong with unified Keep).
  void syncArtworkKeptFromReaction(
    PtiloArtworkItem art, {
    required bool kept,
  }) {
    final key = canonicalKeepKey(art);
    if (kept) {
      keptKeys.add(key);
      if (art.mediaType != PtiloMediaLens.novel &&
          sourceCapabilities.isPixivBacked(art.sourceId) &&
          art.numericId > 0) {
        keptIds.add(art.numericId);
      }
    } else {
      keptKeys.remove(key);
      if (art.mediaType != PtiloMediaLens.novel &&
          sourceCapabilities.isPixivBacked(art.sourceId) &&
          art.numericId > 0) {
        keptIds.remove(art.numericId);
      }
    }
    if (stateStore.revision > 0) {
      unawaited(_safeCall(() => stateStore.setKept(key, kept)));
    }
    _notifyWorkspaceListeners();
  }

  Future<void> toggleBookmark(
    PtiloArtworkItem art, {
    bool allowAutoDownload = true,
  }) async {
    final scope = similarity.scope;
    final wasBookmarked = bookmarkedIds.contains(art.id);
    if (wasBookmarked && !bookmarkAllowUnbookmark) {
      return;
    }
    final artSourceKey = PtiloActiveSiteContext.normalizeSourceKey(art.sourceId);
    if (wasBookmarked) {
      bookmarkedIds.remove(art.id);
      if (!sourceCapabilities.isPixivBacked(art.sourceId)) {
        externalBookmarkItems.removeWhere(
          (item) =>
              item.id == art.id &&
              PtiloActiveSiteContext.normalizeSourceKey(item.sourceId) ==
                  artSourceKey,
        );
      }
    } else {
      bookmarkedIds.add(art.id);
      if (!sourceCapabilities.isPixivBacked(art.sourceId)) {
        externalBookmarkItems.removeWhere(
          (item) =>
              item.id == art.id &&
              PtiloActiveSiteContext.normalizeSourceKey(item.sourceId) ==
                  artSourceKey,
        );
        externalBookmarkItems.insert(0, art);
      }
      if (!isLiveBackend || quickReviewReady) {
        final detailPages =
            detailCache[art.detailCacheKey]?.pageUrls.length ?? 0;
        final resolvedTotal = detailPages > 0 ? detailPages : art.pageCount;
        quickReview.recordBookmarked(
          quickReviewKeyFor(art),
          pageCount: resolvedTotal < 1 ? 1 : resolvedTotal,
        );
      }
    }
    _notifyWorkspaceListeners();
    if (stateStore.revision > 0) {
      unawaited(
        _safeCall(() => stateStore.setBookmarked(art.id, !wasBookmarked)),
      );
    }
    var persisted = false;
    if (art.numericId > 0 && sourceCapabilities.isPixivBacked(art.sourceId)) {
      await _safeCall(() async {
        final restrict = bookmarkPrivateByDefault ? 'private' : 'public';
        if (art.mediaType == PtiloMediaLens.novel) {
          return wasBookmarked
              ? client.removeNovelBookmark(art.numericId)
              : client.addNovelBookmark(art.numericId, restrict: restrict);
        }
        await (wasBookmarked
            ? client.removeBookmark(art.numericId)
            : client.addBookmark(
                art.numericId,
                restrict: restrict,
                summary: {
                  'title': art.title,
                  'authorId': art.numericArtistId,
                  'authorName': art.artistName,
                  'previewUrl': art.previewUrl,
                  'width': art.width,
                  'height': art.height,
                  'pageCount': art.pageCount,
                  'tags': art.tags,
                  'isAi': art.isAi,
                  'isR18': art.isR18,
                  'type': art.mediaType.apiValue,
                  'totalBookmarks': art.bookmarkCount,
                },
              ));
        persisted = true;
        if (!_disposed && scope == similarity.scope) bookmarkChanges.value++;
      });
    } else if (isLiveBackend && art.id.trim().isNotEmpty) {
      final engine =
          PtiloExternalSourcesMixin.resolveRustEngineForSource(art.sourceId) ??
          art.sourceId;
      final creds = sourceRegistry.credentialsFor(art.sourceId);
      final source = sourceRegistry.byId(art.sourceId);
      final baseUrl = creds.customBaseUrl.trim().isNotEmpty
          ? creds.customBaseUrl.trim()
          : source?.descriptor.baseUrl;
      if (PtiloQjsSiteBridge.supports(art.sourceId, 'toggleFavorite') &&
          creds.cookie.trim().isNotEmpty &&
          PtiloQjsSiteBridge.canHandle(art.sourceId)) {
        final key = '${art.sourceId}:${art.id}';
        final local = await _safeCall(
          () => wasBookmarked
              ? client.removeLocalSourceBookmark(canonicalKey: key)
              : client.addLocalSourceBookmark({
                  'canonicalKey': key,
                  'sourceId': art.sourceId,
                  'nativeId': art.id,
                  'sourceDisplayName':
                      source?.descriptor.displayName ?? art.sourceId,
                  'title': art.title,
                  'authorName': art.artistName,
                  'authorTag': art.artistId,
                  'width': art.width,
                  'height': art.height,
                  'pageCount': art.pageCount,
                  'previewUrl': art.previewUrl.isNotEmpty ? art.previewUrl : art.cardThumbnailUrl,
                  'pageUrls': art.resolvedMediaUrls,
                  'tags': art.tags,
                  'rating': art.isR18 ? 'e' : 's',
                  'score': art.bookmarkCount,
                  'favoriteCount': art.bookmarkCount,
                  'sourceUrl':
                      externalExtrasCache[art.detailCacheKey]?.sourceUrl,
                  'mediaType': art.mediaType.apiValue,
                  'mediaHeaders': art.mediaHeaders,
                }),
        );
        persisted = local != null;
        await _safeCall(
          () => PtiloQjsSiteBridge.invokeCapability(
            sourceId: art.sourceId,
            credentials: creds,
            baseUrl: baseUrl,
            method: 'toggleFavorite',
            arguments: {'postId': art.id, 'favorite': !wasBookmarked},
          ),
        );
      } else {
        final local = await _safeCall(
          () => client.syncToggleSourceBookmarkRust(
            canonicalKey: '${art.sourceId}:${art.id}',
            bookmarked: !wasBookmarked,
            sourceId: art.sourceId,
            nativeId: art.id,
            engine: engine,
            baseUrl: baseUrl,
            sourceDisplayName: source?.descriptor.displayName ?? art.sourceId,
            title: art.title,
            authorName: art.artistName,
            authorTag: art.artistId,
            width: art.width,
            height: art.height,
            pageCount: art.pageCount,
            previewUrl: art.previewUrl.isNotEmpty ? art.previewUrl : art.cardThumbnailUrl,
            pageUrls: art.resolvedMediaUrls,
            tags: art.tags,
            rating: art.isR18 ? 'e' : 's',
            score: art.bookmarkCount,
            favoriteCount: art.bookmarkCount,
            sourceUrl: externalExtrasCache[art.detailCacheKey]?.sourceUrl,
            mediaType: art.mediaType.apiValue,
            mediaHeaders: art.mediaHeaders,
            cookie: creds.cookie,
            apiKey: creds.apiKey,
            login: creds.username,
          ),
        );
        persisted = local != null;
      }
    }
    if (!_disposed &&
        persisted &&
        isLiveBackend &&
        scope == similarity.scope &&
        bookmarkedIds.contains(art.id) != wasBookmarked) {
      similarity.change(art, remove: wasBookmarked);
    }
    _schedulePendingSyncRefresh();
    if (!wasBookmarked) {
      if (bookmarkAutoFollowAfterStar &&
          art.artistId.isNotEmpty &&
          !followedArtistIds.contains(art.artistId)) {
        await toggleFollowArtist(
          art.artistId,
          artistName: art.artistName,
          avatarUrl: art.authorAvatarUrl,
        );
      }
      if (allowAutoDownload && bookmarkAutoDownloadAfterStar) {
        await enqueueDownload(art);
      }
    }
  }

  Future<String?> loginWithRefreshToken(String refreshToken) async {
    try {
      await client.loginWithRefreshToken(refreshToken.trim());
      await hydrateFromBackend();
      return null;
    } catch (e) {
      return '$e';
    }
  }

  Future<PtiloPkceLoginStart?> startPkceLogin() =>
      _safeCall(() => client.startPkceLogin());

  Future<String?> completePkceLogin({
    required String codeOrCallbackUrl,
    required String codeVerifier,
  }) async {
    try {
      await client.completePkceLogin(
        codeOrCallbackUrl: codeOrCallbackUrl.trim(),
        codeVerifier: codeVerifier,
      );
      await hydrateFromBackend();
      return null;
    } catch (e) {
      return '$e';
    }
  }

  void bindCreatorFavorites(PtiloPawchiveAccountController account) {
    pawchiveAccount = account;
    account.bindWorkspace();
    account.settingsStore.addListener(_applyCreatorFavorites);
    _applyCreatorFavorites();
  }

  void _applyCreatorFavorites() {
    final account = pawchiveAccount;
    if (_disposed ||
        account == null ||
        !account.settingsStore.hasKey(ptiloPawchiveCreatorsKey)) {
      return;
    }
    final next = account.creatorHandles.toSet();
    final old = followedArtistIds
        .where((id) => id.startsWith('booru:pawchive:'))
        .toSet();
    if (old.length == next.length && old.containsAll(next)) return;
    followedArtistIds
      ..removeAll(old)
      ..addAll(next);
    _notifyWorkspaceListeners();
  }

  void _rememberFeedFollow(int authorId, bool? followed) {
    if (authorId <= 0 || followed != true) return;
    final id = 'artist:$authorId';
    if (!_unfollowedArtists.contains((workspace.activeAccountId, id))) {
      followedArtistIds.add(id);
    }
  }

  ArtistStatusSnapshot feedAuthorStatus(PtiloArtworkItem art) {
    final snapshot = art.artistStatus;
    if (snapshot.state == ArtistRelationshipState.blockedOrHasBlockedWorks ||
        snapshot.isArtistMuted) {
      return snapshot;
    }
    final id = art.artistId;
    final account = workspace.activeAccountId;
    final currentSnapshot = art.artistStatusAccountId == null ||
        art.artistStatusAccountId == account;
    final followed = followedArtistIds.contains(id) ||
        (currentSnapshot && !_unfollowedArtists.contains((account, id)) &&
            (snapshot.isFollowed || snapshot.state == ArtistRelationshipState.followed));
    if (followed) {
      return const ArtistStatusSnapshot(
        state: ArtistRelationshipState.followed, isFollowed: true,
      );
    }
    if (snapshot.state != ArtistRelationshipState.followed) return snapshot;
    if (snapshot.hasBookmarkedWorks || bookmarkedIds.contains(art.id) ||
        art.initialBookmarked) {
      return const ArtistStatusSnapshot(
        state: ArtistRelationshipState.hasBookmarkedWorks, hasBookmarkedWorks: true,
      );
    }
    return const ArtistStatusSnapshot(state: ArtistRelationshipState.neutral);
  }

  void _updateArtistFollow(String id, bool followed) {
    final key = (workspace.activeAccountId, id);
    if (followed) {
      _unfollowedArtists.remove(key);
      followedArtistIds.add(id);
    } else {
      _unfollowedArtists.add(key);
      followedArtistIds.remove(id);
    }
  }

  Future<void> toggleFollowArtist(
    String artistId, {
    String? artistName,
    String? avatarUrl,
  }) async {
    if (artistId.trim().isEmpty) return;
    final account = pawchiveAccount;
    final creator = externalCreatorHandle(artistId);
    if (account != null && creator?.engine == 'pawchive') {
      final success = await account.toggleCreatorFavorite(
        service: creator!.service,
        id: creator.creatorId,
        name: artistName ?? '',
      );
      if (!_disposed && !success) onFollowFailure?.call();
      return;
    }
    final wasFollowed = followedArtistIds.contains(artistId);
    _updateArtistFollow(artistId, !wasFollowed);
    _notifyWorkspaceListeners();
    _owner?._notifyWorkspaceListeners();
    if (stateStore.revision > 0) {
      final sourceId = artistId.startsWith('booru:')
          ? (artistId.split(':').elementAtOrNull(1)?.trim().isNotEmpty == true
                ? artistId.split(':')[1].trim()
                : 'booru')
          : 'pixiv';
      unawaited(
        _safeCall(
          () => stateStore.setArtistFollow(
            sourceId: sourceId,
            artistId: artistId,
            following: !wasFollowed,
          ),
        ),
      );
    }
    final raw = artistId.startsWith('artist:')
        ? artistId.substring('artist:'.length)
        : artistId;
    final uid = int.tryParse(raw);
    if (uid != null && uid > 0) {
      final targetFollowed = !wasFollowed;
      try {
        if (wasFollowed) {
          await client.unfollowUser(uid);
        } else {
          await client.followUser(uid);
        }
        if (!_disposed) {
          final cachedProfile = artistProfileCache[artistId];
          if (cachedProfile != null &&
              cachedProfile.isFollowed != targetFollowed) {
            artistProfileCache[artistId] = PtiloUserDetail(
              id: cachedProfile.id,
              name: cachedProfile.name,
              account: cachedProfile.account,
              avatarUrl: cachedProfile.avatarUrl,
              comment: cachedProfile.comment,
              isFollowed: targetFollowed,
              totalIllusts: cachedProfile.totalIllusts,
              totalManga: cachedProfile.totalManga,
              totalNovels: cachedProfile.totalNovels,
              totalFollowUsers: cachedProfile.totalFollowUsers,
              totalIllustBookmarksPublic:
                  cachedProfile.totalIllustBookmarksPublic,
              backgroundImageUrl: cachedProfile.backgroundImageUrl,
              region: cachedProfile.region,
              webpage: cachedProfile.webpage,
              twitterAccount: cachedProfile.twitterAccount,
              isPremium: cachedProfile.isPremium,
            );
            _notifyWorkspaceListeners();
            _owner?._notifyWorkspaceListeners();
          }
        }
      } catch (e) {
        if (!_disposed) {
          lastBackendError = '$e';
          _updateArtistFollow(artistId, wasFollowed);
          if (stateStore.revision > 0) {
            unawaited(
              _safeCall(
                () => stateStore.setArtistFollow(
                  sourceId: 'pixiv',
                  artistId: artistId,
                  following: wasFollowed,
                ),
              ),
            );
          }
          _notifyWorkspaceListeners();
          _owner?._notifyWorkspaceListeners();
          onFollowFailure?.call();
        }
      }
      return;
    }
    if (isLiveBackend && artistId.startsWith('booru:')) {
      final stripped = artistId.substring('booru:'.length);
      final parts = stripped.split(':');
      final sourceId = parts.isNotEmpty && parts.first.trim().isNotEmpty
          ? parts.first.trim()
          : 'booru';
      final service = parts.length >= 3 ? parts[1].trim() : '';
      final rawArtistId = parts.length >= 3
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
      if (PtiloQjsSiteBridge.supports(sourceId, 'toggleFollow') &&
          service.isNotEmpty &&
          creds.cookie.trim().isNotEmpty &&
          PtiloQjsSiteBridge.canHandle(sourceId)) {
        await _safeCall(
          () => client.transport.invoke(
            wasFollowed ? 'source_follow.remove' : 'source_follow.add',
            {
              'canonicalKey': artistId,
              'sourceId': sourceId,
              'service': service,
              'artistId': rawArtistId,
              'artistName': artistName,
              'avatarUrl': avatarUrl,
            },
          ),
        );
        await _safeCall(
          () => PtiloQjsSiteBridge.invokeCapability(
            sourceId: sourceId,
            credentials: creds,
            baseUrl: baseUrl,
            method: 'toggleFollow',
            arguments: {
              'service': service,
              'creatorId': rawArtistId,
              'following': !wasFollowed,
            },
          ),
        );
      } else {
        await _safeCall(
          () => client.toggleSourceFollowRemoteRust(
            canonicalKey: artistId,
            following: !wasFollowed,
            sourceId: sourceId,
            engine: engine,
            baseUrl: baseUrl,
            service: service.isNotEmpty ? service : null,
            artistId: rawArtistId,
            artistName: artistName,
            avatarUrl: avatarUrl,
            cookie: creds.cookie,
            apiKey: creds.apiKey,
            login: creds.username,
          ),
        );
      }
    }
  }

  String? uploaderSite(String sourceId) {
    final site = VenireQjsSitePluginRegistry.instance
        .bySourceId(sourceId)
        ?.sourceId;
    return site == 'gelbooru' || site == 'danbooru' ? site : null;
  }

  Future<bool> toggleUploaderFollow(String sourceId, String name) async {
    final site = uploaderSite(sourceId);
    name = name.trim();
    if (site == null || name.isEmpty || _disposed) return false;
    final key = (site, name.toLowerCase());
    if (!pendingUploaderFollows.add(key)) return false;
    final following = !followedUploaders.containsKey(key);
    _notifyWorkspaceListeners();
    try {
      await client.setLocalUploaderFollow(
        sourceId: site,
        name: name,
        following: following,
      );
      if (_disposed) return false;
      uploaderFollowRevision++;
      if (following) {
        followedUploaders[key] = name;
      } else {
        followedUploaders.remove(key);
      }
      return true;
    } catch (_) {
      return false;
    } finally {
      pendingUploaderFollows.remove(key);
      if (!_disposed) _notifyWorkspaceListeners();
    }
  }

  Future<void> searchUploader(
    String sourceId,
    String name, {
    ValueChanged<String>? openSearch,
  }) async {
    if (uploaderSite(sourceId) == null || name.trim().isEmpty) return;
    if (activeSearchSourceId != sourceId ||
        activeExternalPopularRange != null) {
      await selectSearchSource(sourceId, refresh: false);
    }
    if (_disposed || activeSearchSourceId != sourceId) return;
    final query = 'user:${name.trim().replaceAll(RegExp(r'\s+'), '_')}';
    if (openSearch != null) {
      openSearch(query);
    } else {
      setSearchQuery(query, triggerExternal: false);
      await executeRemoteSearch(refresh: true);
    }
  }

  /// 从 Rust SQLite 持久化层回填外站已关注画师与外站已收藏作品，并在有 Cookie Session
  /// 时触发 Pawchive/Kemono/Coomer 远端关注拉取同步。
  Future<void> hydrateExternalFollowsAndBookmarks({String? sourceId}) async {
    if (!isLiveBackend) return;
    final cleanSource =
        (sourceId != null &&
            sourceId.trim().isNotEmpty &&
            sourceId != 'pixiv' &&
            sourceId != 'all_prisma')
        ? sourceId.trim()
        : null;
    if (cleanSource != null) {
      final engine = PtiloExternalSourcesMixin.resolveRustEngineForSource(
        cleanSource,
      );
      final creds = sourceRegistry.credentialsFor(cleanSource);
      if (engine == 'pawchive' && pawchiveAccount != null) {
        await pawchiveAccount!.restore();
      } else if ((engine == 'pawchive' || engine == 'creator_archive') &&
          creds.cookie.trim().isNotEmpty) {
        final source = sourceRegistry.byId(cleanSource);
        final baseUrl = creds.customBaseUrl.trim().isNotEmpty
            ? creds.customBaseUrl.trim()
            : source?.descriptor.baseUrl;
        await _safeCall(
          () => client.syncSourceFollowsRemoteRust(
            sourceId: cleanSource,
            engine: engine,
            baseUrl: baseUrl,
            cookie: creds.cookie,
          ),
        );
      }
    }
    final revision = uploaderFollowRevision;
    final followSource = uploaderSite(cleanSource ?? '') ?? cleanSource;
    final results = await Future.wait([
      _safeCall(() => client.listSourceFollowsRust(sourceId: followSource)),
      _safeCall(() => client.listSourceBookmarksRust(sourceId: cleanSource)),
    ]);
    if (_disposed) return;
    var changed = false;
    final followsMap = results[0];
    final followItems = followsMap?['items'];
    if (followItems is List) {
      final restored = <(String, String), String>{};
      for (final raw in followItems) {
        if (raw is Map) {
          final key = (raw['canonicalKey'] as String?)?.trim() ?? '';
          if (key.startsWith('uploader:')) {
            final site = uploaderSite(raw['sourceId'] as String? ?? '');
            final name = (raw['artistName'] as String? ?? '').trim();
            if (site != null &&
                name.isNotEmpty &&
                raw['service'] == 'uploader') {
              restored[(site, name.toLowerCase())] = name;
            }
            continue;
          }
          if (key.startsWith('booru:pawchive:') &&
              pawchiveAccount?.settingsStore.hasKey(ptiloPawchiveCreatorsKey) ==
                  true) {
            continue;
          }
          if (key.isNotEmpty &&
              !_unfollowedArtists.contains((workspace.activeAccountId, key)) &&
              followedArtistIds.add(key)) {
            changed = true;
          }
        }
      }
      if (revision == uploaderFollowRevision) {
        final old = followedUploaders.length;
        followedUploaders.removeWhere(
          (k, _) => followSource == null || k.$1 == followSource,
        );
        followedUploaders.addAll(restored);
        changed |= old != followedUploaders.length || restored.isNotEmpty;
      }
    }
    final bookmarksMap = results[1];
    final bookmarkItems = bookmarksMap?['items'];
    if (bookmarkItems is List) {
      final hydrated = <PtiloArtworkItem>[];
      for (final raw in bookmarkItems) {
        if (raw is Map) {
          final map = Map<String, Object?>.from(raw);
          final nativeId = (map['nativeId'] as String?)?.trim() ?? '';
          if (nativeId.isEmpty) continue;
          if (bookmarkedIds.add(nativeId)) {
            changed = true;
          }
          hydrated.add(_externalBookmarkFromRustRow(map));
        }
      }
      if (cleanSource == null) {
        if (hydrated.length != externalBookmarkItems.length ||
            hydrated.isNotEmpty) {
          externalBookmarkItems = hydrated;
          changed = true;
        }
      } else {
        final cleanSourceKey = PtiloActiveSiteContext.normalizeSourceKey(
          cleanSource,
        );
        final merged = <PtiloArtworkItem>[
          ...hydrated,
          for (final existing in externalBookmarkItems)
            if (PtiloActiveSiteContext.normalizeSourceKey(existing.sourceId) !=
                cleanSourceKey)
              existing,
        ];
        if (merged.length != externalBookmarkItems.length ||
            hydrated.isNotEmpty) {
          externalBookmarkItems = merged;
          changed = true;
        }
      }
    }
    if (changed && !_disposed) {
      _notifyWorkspaceListeners();
    }
  }

  PtiloArtworkItem _externalBookmarkFromRustRow(Map<String, Object?> row) {
    final sourceId = (row['sourceId'] as String?)?.trim() ?? 'external';
    final nativeId = (row['nativeId'] as String?)?.trim() ?? '';
    final title = (row['title'] as String?)?.trim() ?? '';
    final authorName = (row['authorName'] as String?)?.trim() ?? '';
    final authorTag = (row['authorTag'] as String?)?.trim() ?? '';
    final width = (row['width'] as num?)?.toInt() ?? 0;
    final height = (row['height'] as num?)?.toInt() ?? 0;
    final pageCount = (row['pageCount'] as num?)?.toInt() ?? 1;
    final previewUrl = (row['previewUrl'] as String?)?.trim() ?? '';
    final sampleUrl = (row['sampleUrl'] as String?)?.trim() ?? '';
    final pageUrls = (row['pageUrls'] as List<Object?>? ?? const [])
        .whereType<String>()
        .where((u) => u.trim().isNotEmpty)
        .toList(growable: false);
    final tags = (row['tags'] as List<Object?>? ?? const [])
        .whereType<String>()
        .where((t) => t.trim().isNotEmpty)
        .toList(growable: false);
    final rating = ((row['rating'] as String?) ?? '').trim().toLowerCase();
    final isR18 = rating == 'e' || rating == 'explicit' || rating == 'r18';
    final favCount =
        (row['favoriteCount'] as num?)?.toInt() ??
        (row['score'] as num?)?.toInt() ??
        0;
    final mediaTypeRaw = ((row['mediaType'] as String?) ?? 'illust')
        .trim()
        .toLowerCase();
    final mediaType = switch (mediaTypeRaw) {
      'manga' => PtiloMediaLens.manga,
      'novel' => PtiloMediaLens.novel,
      _ => PtiloMediaLens.illust,
    };
    final rawHeaders = row['mediaHeaders'];
    final mediaHeaders = <String, String>{
      if (rawHeaders is Map)
        for (final entry in rawHeaders.entries)
          if (entry.value != null) '${entry.key}': '${entry.value}',
    };
    final resolvedArtistId = authorTag.isNotEmpty
        ? authorTag
        : (authorName.isNotEmpty ? 'booru:$sourceId:$authorName' : '');
    return PtiloArtworkItem(
      id: nativeId,
      title: title.isNotEmpty ? title : '#$nativeId',
      translatedTitle: title.isNotEmpty ? title : '#$nativeId',
      artistId: resolvedArtistId,
      artistName: authorName.isNotEmpty ? authorName : sourceId,
      translatedArtistName: authorName.isNotEmpty ? authorName : sourceId,
      width: width,
      height: height,
      pageCount: pageCount > 0 ? pageCount : 1,
      bookmarkCount: favCount,
      tags: tags,
      topColor: const Color(0xFFD5E3F0),
      bottomColor: const Color(0xFF7B9BB8),
      artistStatus: ArtistStatusSnapshot(
        state: followedArtistIds.contains(resolvedArtistId)
            ? ArtistRelationshipState.followed
            : ArtistRelationshipState.neutral,
      ),
      initialBookmarked: true,
      isR18: isR18,
      mediaType: mediaType,
      previewUrl: previewUrl,
      sampleUrl: sampleUrl,
      pageUrls: pageUrls,
      sourceId: sourceId,
      mediaHeaders: mediaHeaders,
    );
  }

  Future<void> toggleFavoriteTag(String tag) async {
    final clean = tag.trim();
    if (clean.isEmpty) return;
    if (favoriteTags.contains(clean)) {
      favoriteTags.remove(clean);
    } else {
      favoriteTags.add(clean);
    }
    _notifyWorkspaceListeners();
    if (isLiveBackend) {
      await _safeCall(() => client.toggleFavoriteTagRust(clean));
      scheduleDebouncedCloudAutoSync();
    }
  }

  void setMediaLens(PtiloMediaLens lens) {
    mediaLens = lens;
    _notifyWorkspaceListeners();
  }
}
