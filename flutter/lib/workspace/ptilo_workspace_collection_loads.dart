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
    final bm = await _safeCall(() => client.listBookmarks(limit: 40));
    if (!current()) return;
    final hist = await _safeCall(() => client.listBrowseHistory(limit: 60));
    if (!current()) return;
    if (bm != null) remoteBookmarkItems = _mapSummaries(bm.items);
    if (hist != null) browseHistory = hist;
    if (bm != null && hist != null) _loadedBookmarkHistoryAccount = accountId;
    _notifyWorkspaceListeners();
  }

  void _invalidateBookmarkHistory() {
    _loadedBookmarkHistoryAccount = null;
    _bookmarkHistoryRequest = null;
  }
}
