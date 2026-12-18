part of 'ptilo_workspace_controller.dart';

extension _PtiloWorkspaceDetailLoads on PtiloWorkspaceController {
  Future<void> _loadArtworkExtras(
    PtiloArtworkItem art,
    VenireRequestScope? scope,
  ) async {
    if (!sourceCapabilities.isPixivBacked(art.sourceId)) {
      await loadExternalArtworkDetailExtras(art, scope: scope);
      return;
    }
    if (!isLiveBackend || art.numericId <= 0) return;
    final id = art.numericId;
    final accountId = activeAccountId;
    bool current() => !_disposed && activeAccountId == accountId;
    Future<T?> read<T>(
      Future<T> Function() load, {
      bool focused = false,
    }) async {
      try {
        return await VenireRequestScheduler.shared.run(
          () async => current() ? _safeCall(load) : null,
          priority: focused
              ? VenireRequestPriority.focused
              : VenireRequestPriority.high,
          scope: scope,
        );
      } on VenireRequestCancelled {
        return null;
      }
    }

    await Future.wait([
      read(() => client.getIllustrationDetail(id), focused: true).then((
        detail,
      ) {
        if (detail != null && current()) {
          detailCache[art.detailCacheKey] = detail;
          _scheduleCoalescedNotify();
        }
      }),
      read(() => client.getIllustComments(id)).then((comments) {
        if (comments != null && current()) {
          commentsCache[art.detailCacheKey] = comments;
          _scheduleCoalescedNotify();
        }
      }),
      read(() => client.getRelatedIllustrations(id, limit: 12)).then((related) {
        if (related != null && current()) {
          relatedCache[art.detailCacheKey] = _mapSummaries(related.items);
          relatedNextCursorCache[art.detailCacheKey] = related.nextCursor;
          _scheduleCoalescedNotify();
        }
      }),
    ]);
  }
}
