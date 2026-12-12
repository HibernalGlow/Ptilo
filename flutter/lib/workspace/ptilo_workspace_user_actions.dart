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
    final detailPages = detailCache[art.id]?.pageUrls.length ?? 0;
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

  Future<void> toggleBookmark(PtiloArtworkItem art) async {
    final wasBookmarked = bookmarkedIds.contains(art.id);
    if (wasBookmarked && !bookmarkAllowUnbookmark) {
      return;
    }
    if (wasBookmarked) {
      bookmarkedIds.remove(art.id);
      if (!sourceCapabilities.isPixivBacked(art.sourceId)) {
        externalBookmarkItems.removeWhere(
          (item) => item.id == art.id && item.sourceId == art.sourceId,
        );
      }
    } else {
      bookmarkedIds.add(art.id);
      if (!sourceCapabilities.isPixivBacked(art.sourceId)) {
        externalBookmarkItems.removeWhere(
          (item) => item.id == art.id && item.sourceId == art.sourceId,
        );
        externalBookmarkItems.insert(0, art);
      }
      if (!isLiveBackend || quickReviewReady) {
        final detailPages = detailCache[art.id]?.pageUrls.length ?? 0;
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
    if (art.numericId > 0 && sourceCapabilities.isPixivBacked(art.sourceId)) {
      await _safeCall(() {
        final restrict = bookmarkPrivateByDefault ? 'private' : 'public';
        if (art.mediaType == PtiloMediaLens.novel) {
          return wasBookmarked
              ? client.removeNovelBookmark(art.numericId)
              : client.addNovelBookmark(art.numericId, restrict: restrict);
        }
        return wasBookmarked
            ? client.removeBookmark(art.numericId)
            : client.addBookmark(art.numericId, restrict: restrict);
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
      await _safeCall(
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
          previewUrl: art.previewUrl,
          pageUrls: art.resolvedMediaUrls,
          tags: art.tags,
          rating: art.isR18 ? 'e' : 's',
          score: art.bookmarkCount,
          favoriteCount: art.bookmarkCount,
          sourceUrl: externalExtrasCache[art.id]?.sourceUrl,
          mediaType: art.mediaType.apiValue,
          mediaHeaders: art.mediaHeaders,
          cookie: creds.cookie,
          apiKey: creds.apiKey,
          login: creds.username,
        ),
      );
    }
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
      if (bookmarkAutoDownloadAfterStar) {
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

  Future<void> toggleFollowArtist(
    String artistId, {
    String? artistName,
    String? avatarUrl,
  }) async {
    final wasFollowed = followedArtistIds.contains(artistId);
    if (wasFollowed) {
      followedArtistIds.remove(artistId);
    } else {
      followedArtistIds.add(artistId);
    }
    _notifyWorkspaceListeners();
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
      await _safeCall(
        () => wasFollowed ? client.unfollowUser(uid) : client.followUser(uid),
      );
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
      if ((engine == 'pawchive' || engine == 'creator_archive') &&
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
    final results = await Future.wait([
      _safeCall(() => client.listSourceFollowsRust(sourceId: cleanSource)),
      _safeCall(() => client.listSourceBookmarksRust(sourceId: cleanSource)),
    ]);
    var changed = false;
    final followsMap = results[0];
    final followItems = followsMap?['items'];
    if (followItems is List) {
      for (final raw in followItems) {
        if (raw is Map) {
          final key = (raw['canonicalKey'] as String?)?.trim() ?? '';
          if (key.isNotEmpty && followedArtistIds.add(key)) {
            changed = true;
          }
        }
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
        final merged = <PtiloArtworkItem>[
          ...hydrated,
          for (final existing in externalBookmarkItems)
            if (existing.sourceId != cleanSource) existing,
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
    final width = (row['width'] as num?)?.toInt() ?? 1000;
    final height = (row['height'] as num?)?.toInt() ?? 1000;
    final pageCount = (row['pageCount'] as num?)?.toInt() ?? 1;
    final previewUrl = (row['previewUrl'] as String?)?.trim() ?? '';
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
      width: width > 0 ? width : 1000,
      height: height > 0 ? height : 1000,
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
