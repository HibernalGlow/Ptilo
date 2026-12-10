part of 'ptilo_workspace_controller.dart';

extension PtiloWorkspaceReaderSources on PtiloWorkspaceController {
  Future<PtiloPagedResult<PtiloIllustSummary>> Function(String?)
  _captureIllustrationSearch(String baseKw) {
    final effectiveQuery = _buildEffectiveIllustQuery(baseKw);
    final dateRange = _resolveSearchDateRange(searchTimeRange);
    final contentType = searchMediaType.apiValue;
    final target = searchTarget;
    final sort = searchSort;
    final aiMode = searchHideAi ? 'hide_ai' : 'all';
    final r18Mode = searchHideR18 ? 'safe' : 'all';
    final minBookmarks = searchMinBookmarks;
    final ratioPattern = searchRatioPattern;
    final resolutionBucket = searchResolutionBucket;
    final hideBookmarked = searchHideBookmarked;
    return (cursor) => client.searchIllustrations(
      query: effectiveQuery,
      contentType: contentType,
      searchTarget: target,
      sort: sort,
      aiMode: aiMode,
      r18Mode: r18Mode,
      minBookmarks: minBookmarks,
      startDate: dateRange.$1,
      endDate: dateRange.$2,
      ratioPattern: ratioPattern,
      resolutionBucket: resolutionBucket,
      hideBookmarked: hideBookmarked,
      limit: 30,
      cursor: cursor,
    );
  }

  bool Function(PtiloArtworkItem) _captureArtSearchFilter() {
    final artistIds = {for (final a in searchArtistFilters) a.id};
    final applyMutes = searchApplyMutes;
    final hideBookmarked = searchHideBookmarked;
    final minBookmarks = searchMinBookmarks;
    final resolution = searchResolutionBucket;
    return (PtiloArtworkItem art) {
      if (applyMutes && isArtworkMuted(art)) return false;
      if (hideBookmarked && bookmarkedIds.contains(art.id)) return false;
      if (minBookmarks != null && art.bookmarkCount < minBookmarks) {
        return false;
      }
      if (artistIds.isNotEmpty && !artistIds.contains(art.artistId)) {
        return false;
      }
      if (resolution != 'all') {
        final maxEdge = art.width > art.height ? art.width : art.height;
        if (resolution == 'gt3000' && maxEdge <= 3000) return false;
        if (resolution == '1k_3k' && (maxEdge < 1000 || maxEdge > 3000)) {
          return false;
        }
        if (resolution == 'le999' && maxEdge > 999) return false;
      }
      return true;
    };
  }

  Future<PtiloPagedResult<PtiloArtworkItem>> Function(String)?
  captureReaderSearchPages() {
    final query = searchQuery.trim().replaceFirst(RegExp(r'^#+'), '').trim();
    if (!isLiveBackend ||
        query.isEmpty ||
        !sourceCapabilities.isPixivBacked(activeSearchSourceId)) {
      return null;
    }
    final fetch = _captureIllustrationSearch(query);
    final filter = _captureArtSearchFilter();
    final account = activeAccountId;
    return (cursor) async {
      _checkReaderAccount(account);
      final page = await fetch(cursor);
      _checkReaderAccount(account);
      return PtiloPagedResult(
        items: _mapSummaries(page.items).where(filter).toList(growable: false),
        nextCursor: page.nextCursor,
      );
    };
  }

  Future<PtiloPagedResult<PtiloArtworkItem>> Function(String)
  captureExternalReaderSearchPages() {
    final account = activeAccountId;
    final sourceId = activeSearchSourceId;
    final query = searchQuery;
    final sort = searchSort;
    final r18 = searchHideR18;
    final ai = searchHideAi;
    final feed = activeExternalFeedMode;
    final service = activeCreatorService;
    final dedup = prismaDeduplicateByMd5;
    bool sameSearch() =>
        sourceId == activeSearchSourceId &&
        query == searchQuery &&
        sort == searchSort &&
        r18 == searchHideR18 &&
        ai == searchHideAi &&
        feed == activeExternalFeedMode &&
        service == activeCreatorService &&
        dedup == prismaDeduplicateByMd5;
    return (cursor) async {
      _checkReaderAccount(account);
      if (!sameSearch() || loadingSearch) throw StateError('Search changed');
      final previousPage = int.parse(cursor);
      if (activeExternalPage <= previousPage && activeExternalHasNextPage) {
        await executeRemoteSearch(refresh: false);
      }
      _checkReaderAccount(account);
      if (!sameSearch() || activeExternalError != null) {
        throw StateError('External search page unavailable');
      }
      return PtiloPagedResult(
        items: activeExternalWorks
            .map(externalWorkToArtworkItem)
            .toList(growable: false),
        nextCursor:
            activeExternalHasNextPage && activeExternalPage > previousPage
            ? '${activeExternalPage}'
            : null,
      );
    };
  }

  Future<PtiloPagedResult<PtiloArtworkItem>> Function(String)?
  captureReaderRelatedPages(PtiloArtworkItem artwork) {
    if (!isLiveBackend ||
        !sourceCapabilities.isPixivBacked(artwork.sourceId) ||
        artwork.numericId <= 0) {
      return null;
    }
    final account = activeAccountId;
    return (cursor) async {
      _checkReaderAccount(account);
      final page = await client.getRelatedIllustrations(
        artwork.numericId,
        limit: 12,
        cursor: cursor,
      );
      _checkReaderAccount(account);
      return PtiloPagedResult(
        items: _mapSummaries(page.items),
        nextCursor: page.nextCursor,
      );
    };
  }

  // Page through the two existing artist feeds, preserving each work.
  Future<PtiloPagedResult<PtiloArtworkItem>> Function(String)?
  captureReaderArtistPages(String artistId) {
    final uid = int.tryParse(artistId.replaceFirst(RegExp(r'^artist:'), ''));
    if (!isLiveBackend || uid == null || uid <= 0) return null;
    final account = activeAccountId;
    return (cursor) async {
      _checkReaderAccount(account);
      final manga = cursor.startsWith('manga:');
      final rawCursor = cursor.substring(cursor.indexOf(':') + 1);
      final page =
          await (manga ? client.getUserManga : client.getUserIllustrations)(
            uid,
            cursor: rawCursor.isEmpty ? null : rawCursor,
          );
      _checkReaderAccount(account);
      return PtiloPagedResult(
        items: _mapSummaries(page.items),
        nextCursor: switch (page.nextCursor) {
          final next? when next.isNotEmpty =>
            '${manga ? 'manga' : 'illust'}:$next',
          _ => manga ? null : 'manga:',
        },
      );
    };
  }

  void _checkReaderAccount(int account) {
    if (_disposed || activeAccountId != account) {
      throw StateError('Reader source account changed');
    }
  }
}
