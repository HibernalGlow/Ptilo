part of 'ptilo_library_and_following_views.dart';

/// 浏览历史接入通用集合筛选（scopeKey `library:history`，Rust `collection.filter` 为唯一真源）。
extension _PtiloLibraryHistoryFilter on _PtiloLibraryViewState {
  /// 历史条目转为作品卡片：优先复用已知作品池（带完整元数据），否则用历史自身字段合成（含标签）。
  List<PtiloArtworkItem> _historyAsArtworks(
    PtiloWorkspaceController c,
    List<PtiloBrowseHistoryItem> source,
  ) {
    final known = {for (final a in c.knownArtworksPool) a.id: a};
    return [
      for (final h in source)
        known[h.workId.toString()] ??
            PtiloArtworkItem(
              id: h.workId.toString(),
              title: h.title,
              translatedTitle: h.title,
              artistId: 'artist:${h.authorName}',
              artistName: h.authorName,
              translatedArtistName: h.authorName,
              width: 900,
              height: 1200,
              pageCount: h.pageCount < 1 ? 1 : h.pageCount,
              bookmarkCount: 0,
              tags: List<String>.from(h.tags),
              topColor: const Color(0xFFCFE6AA),
              bottomColor: const Color(0xFF7FA35C),
              artistStatus: const ArtistStatusSnapshot(
                state: ArtistRelationshipState.neutral,
              ),
              previewUrl: h.coverUrl,
              sourceId: h.sourceId,
            ),
    ];
  }

  /// 经过搜索与统一筛选/排序后的历史条目（保留统一筛选返回的排序顺序，不再用 Set 冲掉排序）。
  List<PtiloBrowseHistoryItem> _filteredHistory(
    PtiloWorkspaceController c, {
    String query = '',
  }) {
    final site = PtiloActiveSiteScope.of(context);
    var scoped = c.historyForSite(site, lockedToSite: _lockToActiveSite);
    if (scoped.isEmpty) return const [];
    final q = query.trim().toLowerCase();
    if (q.isNotEmpty) {
      scoped = [
        for (final h in scoped)
          if (h.title.toLowerCase().contains(q) ||
              h.authorName.toLowerCase().contains(q) ||
              h.workId.toString().contains(q) ||
              h.tags.any((t) => t.toLowerCase().contains(q)))
            h,
      ];
      if (scoped.isEmpty) return const [];
    }
    final filteredArtworks = widget.controller.filterCollectionWithUnified(
      scope: 'library',
      scopeKey: 'library:history',
      items: _historyAsArtworks(c, scoped),
    );
    final byId = {for (final h in scoped) h.workId.toString(): h};
    return [
      for (final a in filteredArtworks) ?byId[a.id],
    ];
  }
}
