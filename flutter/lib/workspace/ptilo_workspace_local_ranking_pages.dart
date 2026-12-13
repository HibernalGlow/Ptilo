part of 'ptilo_workspace_controller.dart';

class _LocalRankingPages {
  int generation = 0;
  String? presetId;
  int offset = 0;
  int? collected;
  bool loading = false;
  bool failed = false;
}

extension PtiloLocalRankingPages on PtiloWorkspaceController {
  bool get loadingLocalRanking =>
      _rankingPages.loading && _rankingPages.offset == 0;
  bool get localRankingPageFailed => _rankingPages.failed;
  int? get localRankingCollectedCount => _rankingPages.collected;

  bool get hasMoreLocalRanking =>
      _rankingPages.presetId == activeSearchPresetId &&
      _rankingPages.offset > 0 &&
      _rankingPages.offset < localRankingTotalCount;

  void _resetLocalRankingPages() {
    if (_rankingPages.failed) lastLocalRankingError = null;
    _rankingPages.generation++;
    _rankingPages
      ..presetId = null
      ..offset = 0
      ..collected = null
      ..loading = false
      ..failed = false;
    localRankingItems = [];
    localRankingTotalCount = 0;
  }

  Future<void> loadMoreLocalRanking() async {
    final id = activeSearchPresetId;
    if (id == null || _rankingPages.loading || !hasMoreLocalRanking) return;
    await _requestLocalRankingPage(id, append: true);
  }

  Future<void> _requestLocalRankingPage(
    String presetId, {
    bool open = false,
    bool append = false,
  }) async {
    if (_disposed || !isLiveBackend || activeSearchPresetId != presetId) return;
    final pages = _rankingPages;
    if (!append) {
      _resetLocalRankingPages();
      pages.presetId = presetId;
    }
    final generation = ++pages.generation;
    final account = activeAccountId;
    bool current() =>
        !_disposed &&
        generation == pages.generation &&
        activeSearchPresetId == presetId &&
        activeAccountId == account;
    final offset = pages.offset;
    pages.loading = true;
    if (pages.failed) lastLocalRankingError = null;
    pages.failed = false;
    _notifyWorkspaceListeners();
    try {
      if (open) {
        await _safeCall(() => client.markSearchPresetReadRust(presetId));
        if (!current()) return;
      }
      final filter = collectionFilterFor('local_ranking:$presetId');
      final res = await client.listLocalRankingWorksRust(
        presetId: presetId,
        sort: localRankingSort,
        keyword: localRankingKeyword,
        limit: 80,
        offset: offset,
        collectionFilter: filter.isActive
            ? {
                ...filter.toJson(),
                'aiTagAssist': aiTagAssistEnabled,
                if (filter.hideBookmarked)
                  'bookmarkedIds': bookmarkedIds.toList(),
                if (filter.applyMutes) ...{
                  'mutedTags': mutedTags.toList(),
                  'mutedUserIds': mutedUserIds.toList(),
                  'mutedWorkIds': mutedWorkIds.toList(),
                },
              }
            : null,
      );
      if (!current()) return;
      final rows = res['items'] as List;
      final page = _mapLocalRankingItems(rows);
      localRankingTotalCount =
          (res['totalCount'] as num?)?.toInt() ?? offset + rows.length;
      pages.collected = (res['collectedCount'] as num?)?.toInt();
      // Advance by source rows even when a changing preset overlaps a preceding page.
      pages.offset = rows.isEmpty
          ? localRankingTotalCount
          : offset + rows.length;
      final seen = {for (final art in localRankingItems) art.id};
      localRankingItems = [
        ...localRankingItems,
        for (final art in page)
          if (seen.add(art.id)) art,
      ];
      if (open) {
        unawaited(refreshLocalRankingRun(presetId, resumePending: true));
      }
    } catch (e) {
      if (current()) {
        pages.failed = true;
        lastLocalRankingError = '$e';
      }
    } finally {
      if (!_disposed && generation == pages.generation) {
        pages.loading = false;
        _notifyWorkspaceListeners();
      }
    }
  }
}
