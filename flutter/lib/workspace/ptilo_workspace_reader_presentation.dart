part of 'ptilo_interactive_workspace.dart';

extension _PtiloWorkspaceReaderPresentation on _PtiloInteractiveWorkspaceState {
  Future<void> _handoffWorks(PtiloReaderWorks works) async {
    final labels = t.ptilo;
    final account = _controller.activeAccountId;
    bool isCurrent() => mounted && _controller.activeAccountId == account;
    Future<PtiloIllustDetail?> resolveDetail(PtiloArtworkItem work) async {
      if (!isCurrent()) throw StateError('Reader source account changed');
      final cached = _controller.detailCache[work.detailCacheKey];
      if (cached != null ||
          !_controller.sourceCapabilities.isPixivBacked(work.sourceId) ||
          !_controller.isLiveBackend ||
          work.numericId <= 0) {
        return cached;
      }
      try {
        return await _controller.client.getIllustrationDetail(work.numericId);
      } catch (_) {
        return null; // Fall back to the URLs supplied by the listing.
      }
    }

    try {
      final first = await works.at(0);
      if (!isCurrent() || first == null) {
        await works.playbackHandoff?.release();
        return;
      }
      final collection = works.toReaderCollection(
        loadFailedLabel: labels.reader_handoff_failed,
        resolve: (work) async {
          final detail = await resolveDetail(work);
          if (!isCurrent()) throw StateError('Reader source account changed');
          final request = buildPtiloMediaRequest(
            art: work,
            detail: detail,
            client: _controller.client,
            sourceCapabilities: _controller.sourceCapabilities,
            videoUrls:
                _controller
                    .externalDetailMedia(work)
                    ?.videoUrls
                    .toList(growable: false) ??
                const <String>[],
            sessionDelegate: buildPtiloReaderSessionDelegate(
              _controller,
              work,
              onOpenTag: _openTagSearch,
            ),
            playbackHandoff: works.playbackHandoff,
            playbackSurface:
                works.playbackSurfaceWorkId == first.id
                ? works.playbackSurface
                : null,
          );
          if (request == null) throw StateError('No readable pages');
          return request;
        },
      );
      final detail = await resolveDetail(first);
      if (!isCurrent()) {
        await works.playbackHandoff?.release();
        return;
      }
      final requestOverride = works.resolveMedia == null
          ? null
          : await works.resolveMedia!(first, collection: collection);
      if (!isCurrent()) {
        await works.playbackHandoff?.release();
        return;
      }
      await _openRossiWork(
        first,
        detail: detail,
        collection: collection,
        requestOverride: requestOverride,
      );
    } catch (_) {
      await works.playbackHandoff?.release();
      if (mounted && _controller.activeAccountId == account) {
        VenireToast.show(
          context,
          labels.reader_handoff_failed,
          tone: VenireTone.error,
        );
      }
    }
  }
}
