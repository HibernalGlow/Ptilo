part of 'ptilo_workspace_controller.dart';

extension PtiloWorkspaceRecommendations on PtiloWorkspaceController {
  bool get routesRecommendationHistory =>
      client.transport is PtiloRustFrbTransport ||
      client.transport.transportName.startsWith('rust-frb') ||
      (client.transport is PtiloBackendRouter &&
          (client.transport as PtiloBackendRouter).config.isRustOnly(
            'recommendation_history.feed',
          ));

  void resetRecommendationAccount(int account) {
    if (recommendHistory.accountId == account) return;
    recommendHistory.setAccount(account);
    recommendItems = [];
    recommendNextCursor = null;
    loadingRecommend = false;
    _notifyWorkspaceListeners();
  }

  Future<void> restoreRecommendations() async {
    resetRecommendationAccount(activeAccountId);
    if (!routesRecommendationHistory)
      return _loadLegacyRecommendFeed(refresh: true);
    await loadRecommendFeed(restore: true);
  }

  Future<void> loadRecommendFeed({
    bool refresh = false,
    bool restore = false,
  }) async {
    if (!routesRecommendationHistory)
      return _loadLegacyRecommendFeed(refresh: refresh);
    if (loadingRecommend ||
        activeAccountId == 0 ||
        recommendHistory.accountId != activeAccountId)
      return;
    final generation = recommendHistory.feed(PtiloRecommendationType.illust);
    if (!refresh &&
        !restore &&
        generation.batchId != null &&
        generation.nextOffset == null)
      return;
    loadingRecommend = true;
    _notifyWorkspaceListeners();
    try {
      await recommendHistory.load(
        PtiloRecommendationType.illust,
        refresh: refresh,
        more: !refresh && !restore && generation.batchId != null,
      );
      if (!_isCurrentRecommendationFeed(generation)) return;
      _projectRecommendations(generation);
      lastBackendError = null;
      if (generation.hasCloudPlaceholders) {
        unawaited(_hydrateRecommendationPlaceholders(generation));
      }
    } catch (error) {
      if (_isCurrentRecommendationFeed(generation)) lastBackendError = '$error';
    } finally {
      if (_isCurrentRecommendationFeed(generation)) {
        loadingRecommend = false;
        _notifyWorkspaceListeners();
      }
    }
  }

  Future<void> _hydrateRecommendationPlaceholders(
    PtiloRecommendationFeed generation,
  ) async {
    try {
      await recommendHistory.hydratePlaceholders(
        PtiloRecommendationType.illust,
        onChunkHydrated: (feed) {
          if (!_isCurrentRecommendationFeed(feed)) return;
          _projectRecommendations(feed);
          _notifyWorkspaceListeners();
        },
      );
    } catch (_) {
      // Offline / transient failures leave existing snapshots intact.
    }
  }

  bool _isCurrentRecommendationFeed(PtiloRecommendationFeed feed) =>
      !_disposed &&
      identical(feed, recommendHistory.feed(PtiloRecommendationType.illust));

  void _projectRecommendations(PtiloRecommendationFeed feed) {
    recommendItems = _mapSummaries(
      feed.items
          .where((item) => !isPtiloCloudRecommendationPlaceholder(item))
          .map(PtiloIllustSummary.fromJson)
          .toList(growable: false),
    );
    // Retains the existing view's has-more API without exposing a Pixiv cursor.
    recommendNextCursor = switch (feed.nextOffset) {
      final int offset => 'ptilo:local-history:$offset',
      _ => null,
    };
  }

  Future<int> bookmarkFromRecommendation(PtiloArtworkItem art) async {
    if (!routesRecommendationHistory ||
        !sourceCapabilities.isPixivBacked(art.sourceId) ||
        art.numericId <= 0 ||
        bookmarkedIds.contains(art.id)) {
      await toggleBookmark(art);
      return 0;
    }
    final current = recommendHistory.feed(PtiloRecommendationType.illust);
    final batch = current.batchId;
    final account = recommendHistory.accountId;
    if (account == 0) return 0;
    await client.recommendationHistory(account, 'bookmark_from_feed', {
      'anchorArtworkId': art.numericId,
    });
    if (!_isCurrentRecommendationFeed(current)) return 0;
    bookmarkedIds.add(art.id);
    _notifyWorkspaceListeners();
    if (current.batchId != batch) return 0;
    final inserted =
        await _safeCall(() => recommendHistory.insertRelated(art.numericId)) ??
        0;
    if (!_isCurrentRecommendationFeed(current) || inserted == 0) return 0;
    _projectRecommendations(current);
    _notifyWorkspaceListeners();
    return inserted;
  }

  Future<void> loadAuxiliaryRecommendations(
    PtiloRecommendationType type, {
    bool refresh = false,
    bool more = false,
    bool onEnter = false,
  }) async {
    if (!routesRecommendationHistory ||
        activeAccountId == 0 ||
        recommendHistory.accountId != activeAccountId)
      return;
    final feed = recommendHistory.feed(type);
    final request = recommendHistory.load(
      type,
      refresh: refresh,
      more: more,
      onEnter: onEnter && !noRefreshRecommendedArtists,
    );
    _notifyWorkspaceListeners();
    try {
      await request;
    } catch (error) {
      if (!_disposed && identical(feed, recommendHistory.feed(type)))
        lastBackendError = '$error';
    } finally {
      if (!_disposed && identical(feed, recommendHistory.feed(type)))
        _notifyWorkspaceListeners();
      if (type == PtiloRecommendationType.artist) {
        syncSpecialPanelAvatar(SpecialPanelKind.recommendedArtists);
      }
    }
  }

  List<PtiloArtworkItem> get recommendedNovels => recommendHistory
      .feed(PtiloRecommendationType.novel)
      .items
      .map(
        (json) => PtiloArtworkItem.fromNovelSummary(
          PtiloNovelSummary.fromJson({
            ...json,
            'coverUrl': json['coverUrl'] ?? json['previewUrl'],
            'textLength': json['textLength'] ?? json['width'],
          }),
          artistStatusAccountId: workspace.activeAccountId,
          followedArtistIds: followedArtistIds,
          bookmarkedIds: bookmarkedIds,
          mutedTags: mutedTags.toSet(),
        ),
      )
      .toList(growable: false);

  PtiloArtworkItem recommendationSnapshotArtwork(
    PtiloRecommendationSnapshot json,
    PtiloRecommendationType type,
  ) => type == PtiloRecommendationType.novel
      ? PtiloArtworkItem.fromNovelSummary(
          PtiloNovelSummary.fromJson({
            ...json,
            'coverUrl': json['coverUrl'] ?? json['previewUrl'],
            'textLength': json['textLength'] ?? json['width'],
          }),
          artistStatusAccountId: workspace.activeAccountId,
          followedArtistIds: followedArtistIds,
          bookmarkedIds: bookmarkedIds,
          mutedTags: mutedTags.toSet(),
        )
      : PtiloArtworkItem.fromSummary(
          PtiloIllustSummary.fromJson(json),
          artistStatusAccountId: workspace.activeAccountId,
          followedArtistIds: followedArtistIds,
          bookmarkedIds: bookmarkedIds,
          mutedTags: mutedTags.toSet(),
        );

  Future<void> _loadLegacyRecommendFeed({bool refresh = false}) async {
    if (loadingRecommend) return;
    loadingRecommend = true;
    _notifyWorkspaceListeners();
    try {
      final page = await client.getHomeFeed(
        mode: 'recommended',
        limit: 30,
        cursor: refresh ? null : recommendNextCursor,
      );
      final mapped = _mapSummaries(page.items);
      if (refresh) {
        recommendItems = mapped;
      } else {
        final existingIds = recommendItems.map((e) => e.id).toSet();
        recommendItems = [
          ...recommendItems,
          ...mapped.where((e) => !existingIds.contains(e.id)),
        ];
      }
      recommendNextCursor = page.nextCursor;
      lastBackendError = null;
    } catch (e) {
      lastBackendError = '$e';
    } finally {
      loadingRecommend = false;
      _notifyWorkspaceListeners();
    }
  }
}
