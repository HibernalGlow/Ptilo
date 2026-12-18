part of 'ptilo_workspace_controller.dart';

extension _FeedViews on PtiloWorkspaceController {
  // ── 统一数据源 Getter（真实后端优先，离线回环回退 sample PtiloWorkspaceController.catalog）──

  List<PtiloArtworkItem> get _activeRecommendList =>
      recommendItems.isNotEmpty || isLiveBackend
      ? recommendItems
      : PtiloWorkspaceController.catalog;

  List<PtiloArtworkItem> get _activeHotShelfList =>
      discoverHotItems.isNotEmpty || isLiveBackend
      ? discoverHotItems
      : PtiloWorkspaceController.catalog;

  List<PtiloArtworkItem> get _activeMonthlyShelfList =>
      discoverMonthlyItems.isNotEmpty || isLiveBackend
      ? discoverMonthlyItems
      : PtiloWorkspaceController.catalog.reversed.toList(growable: false);

  List<PtiloArtworkItem> get _visibleFeedArtworks {
    final base = activeRecommendList
        .where((art) {
          if (isArtworkMuted(art)) return false;
          if (isBlockedByAiShield(art)) return false;
          if (hideBookmarkedInRecommend && bookmarkedIds.contains(art.id)) {
            return false;
          }
          if (mediaLens == PtiloMediaLens.all) return true;
          if (mediaLens == PtiloMediaLens.illust) {
            return art.mediaType != PtiloMediaLens.novel;
          }
          return art.mediaType == mediaLens;
        })
        .toList(growable: false);
    return filterCollectionWithUnified(
      scope: 'recommend',
      scopeKey: 'recommend',
      items: base,
    );
  }

  List<PtiloArtworkItem> get _filteredRankingArtworks {
    final base =
        (rankingItems.isNotEmpty || isLiveBackend
                ? rankingItems
                : PtiloWorkspaceController.catalog)
            .where((art) {
              if (hideBookmarkedInRankings && bookmarkedIds.contains(art.id)) {
                return false;
              }
              if (isBlockedByAiShield(art)) return false;
              return true;
            })
            .toList(growable: false);
    final unified = collectionFilterFor('ranking');
    if (unified.isActive) {
      return filterCollectionWithUnified(
        scope: 'ranking',
        scopeKey: 'ranking',
        items: base,
        filter: unified,
      );
    }
    return base;
  }

  List<PtiloArtworkItem> get _activeFollowingList {
    if (isLiveBackend) {
      if (followingNovelItems.isEmpty) return followingItems;
      if (followingItems.isEmpty) return followingNovelItems;
      final merged = <PtiloArtworkItem>[];
      final maxLen = followingItems.length > followingNovelItems.length
          ? followingItems.length
          : followingNovelItems.length;
      for (var i = 0; i < maxLen; i++) {
        if (i < followingItems.length) merged.add(followingItems[i]);
        if (i < followingNovelItems.length) merged.add(followingNovelItems[i]);
      }
      return merged;
    }
    return PtiloWorkspaceController.catalog
        .where(
          (a) =>
              followedArtistIds.contains(a.artistId) ||
              a.mediaType == PtiloMediaLens.novel,
        )
        .toList(growable: false);
  }

  List<PtiloArtworkItem> get _activeBookmarkList {
    if (isLiveBackend && remoteBookmarkItems.isNotEmpty) {
      return remoteBookmarkItems;
    }
    final all = <String, PtiloArtworkItem>{
      for (final a in PtiloWorkspaceController.catalog) a.id: a,
      for (final a in recommendItems) a.id: a,
      for (final a in discoverHotItems) a.id: a,
      for (final a in rankingItems) a.id: a,
    };
    return [
      for (final id in bookmarkedIds)
        if (all.containsKey(id)) all[id]!,
    ];
  }

  List<PtiloArtworkItem> get _knownArtworksPool {
    final countSig =
        recommendItems.length ^
        (discoverHotItems.length << 4) ^
        (discoverMonthlyItems.length << 8) ^
        (rankingItems.length << 12) ^
        (followingItems.length << 16) ^
        (remoteSearchItems.length << 20) ^
        (remoteBookmarkItems.length << 24) ^
        (externalBookmarkItems.length << 28);
    final cached = _knownPoolCache;
    if (cached != null &&
        cached.$1 == _notifyGeneration &&
        cached.$2 == countSig) {
      return cached.$3;
    }
    final map = <String, PtiloArtworkItem>{};
    for (final list in [
      recommendItems,
      discoverHotItems,
      discoverMonthlyItems,
      rankingItems,
      followingItems,
      remoteSearchItems,
      remoteBookmarkItems,
      externalBookmarkItems,
      if (!isLiveBackend) PtiloWorkspaceController.catalog,
    ]) {
      for (final item in list) {
        map.putIfAbsent('${item.sourceId}:${item.id}', () => item);
      }
    }
    final result = map.values.toList(growable: false);
    _knownPoolCache = (_notifyGeneration, countSig, result);
    return result;
  }
}
