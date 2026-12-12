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
    } else {
      bookmarkedIds.add(art.id);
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
    }
    if (!wasBookmarked) {
      if (bookmarkAutoFollowAfterStar &&
          art.artistId.isNotEmpty &&
          !followedArtistIds.contains(art.artistId)) {
        await toggleFollowArtist(art.artistId);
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

  Future<void> toggleFollowArtist(String artistId) async {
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
    }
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
