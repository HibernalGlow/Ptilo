part of 'ptilo_workspace_controller.dart';

extension PtiloWorkspaceCollectionLoads on PtiloWorkspaceController {
  Future<void> loadBookmarksAndHistory({bool refresh = true}) async {
    if (!isLiveBackend || _disposed) return;
    final accountId = activeAccountId;
    if (!refresh && _loadedBookmarkHistoryAccount == accountId) return;
    final pending = _bookmarkHistoryRequest;
    if (pending != null && pending.accountId == accountId) {
      await pending.future;
      return;
    }
    final token = Object();
    final future = _fetchBookmarksAndHistory(accountId, token);
    _bookmarkHistoryRequest = (
      accountId: accountId,
      token: token,
      future: future,
    );
    try {
      await future;
    } finally {
      if (_bookmarkHistoryRequest?.token == token)
        _bookmarkHistoryRequest = null;
    }
  }

  Future<void> _fetchBookmarksAndHistory(int accountId, Object token) async {
    bool current() =>
        !_disposed &&
        activeAccountId == accountId &&
        _bookmarkHistoryRequest?.token == token;
    final results = await Future.wait([
      _safeCall(() => client.listBookmarks(limit: 40)),
      _safeCall(() => client.listBrowseHistory(limit: 200)),
      _safeCall(() => client.listWatchLater(accountId: accountId)),
    ]);
    if (!current()) return;
    final bm = results[0] as PtiloPagedResult<PtiloIllustSummary>?;
    final hist = results[1] as List<PtiloBrowseHistoryItem>?;
    final wl = results[2] as List<PtiloWatchLaterItem>?;
    if (bm != null) remoteBookmarkItems = _mapSummaries(bm.items);
    if (hist != null) browseHistory = hist;
    if (wl != null) watchLaterItems = wl;
    if (bm != null && hist != null) _loadedBookmarkHistoryAccount = accountId;
    _notifyWorkspaceListeners();
  }

  /// 进入「我的」页面或下拉刷新时自动同步账号资料（头像/昵称）、收藏、稍后再看、浏览历史、下载队列及云端同步。
  Future<void> refreshMeOverview() async {
    if (!isLiveBackend || _disposed) return;
    final authFuture = _safeCall(() => client.getAuthStatus());
    final accountsFuture = _safeCall(() => client.listAccounts());
    final tasksFuture = _safeCall(() => client.listDownloadTasks());
    final bmFuture = loadBookmarksAndHistory(refresh: true);
    final extFuture = hydrateExternalFollowsAndBookmarks();
    final syncFuture = syncQuickReviewCloudSilently();

    final auth = await authFuture;
    final loadedAccounts = await accountsFuture;
    final loadedTasks = await tasksFuture;
    if (_disposed) return;
    if (auth != null) authStatus = auth;
    if (loadedAccounts != null) accounts = loadedAccounts;
    if (loadedTasks != null) downloadTasks = loadedTasks;
    _notifyWorkspaceListeners();

    await Future.wait([bmFuture, extFuture, syncFuture]);
  }

  void _invalidateBookmarkHistory() {
    _loadedBookmarkHistoryAccount = null;
    _bookmarkHistoryRequest = null;
  }

  /// 记录作品浏览历史：先即时置顶更新内存列表并刷新 UI，再异步持久化至 Rust SQLite。
  Future<void> recordBrowseHistory(PtiloArtworkItem art) async {
    if (_disposed) return;
    final workId = art.numericId;
    if (workId <= 0) return;
    final nowMs = DateTime.now().millisecondsSinceEpoch;
    final item = PtiloBrowseHistoryItem(
      workId: workId,
      title: art.title,
      authorId: art.numericArtistId,
      authorName: art.artistName,
      coverUrl: art.previewUrl,
      workType: art.mediaType.apiValue,
      visitedAt: nowMs,
      pageCount: art.pageCount < 1 ? 1 : art.pageCount,
      width: art.width,
      height: art.height,
      tags: List<String>.from(art.tags),
      sourceId: art.sourceId.isEmpty ? 'pixiv' : art.sourceId,
    );
    final updated = <PtiloBrowseHistoryItem>[
      item,
      for (final h in browseHistory)
        if (!(h.workId == workId && h.sourceId == item.sourceId)) h,
    ];
    browseHistory = updated.length > 200 ? updated.sublist(0, 200) : updated;
    _notifyWorkspaceListeners();
    if (!isLiveBackend) return;
    await _safeCall(
      () => client.addBrowseHistory(
        workId: workId,
        workType: item.workType,
        title: item.title,
        authorId: item.authorId,
        authorName: item.authorName,
        coverUrl: item.coverUrl,
        pageCount: item.pageCount,
        width: item.width,
        height: item.height,
        tags: item.tags,
        sourceId: item.sourceId,
      ),
    );
    if (!_disposed) scheduleDebouncedCloudAutoSync();
  }

  /// 清空浏览历史并同步清理 Rust SQLite 记录。
  Future<void> clearBrowseHistory() async {
    if (_disposed) return;
    browseHistory = const [];
    _notifyWorkspaceListeners();
    if (!isLiveBackend) return;
    await _safeCall(() => client.clearBrowseHistory());
    if (!_disposed) scheduleDebouncedCloudAutoSync();
  }
}
