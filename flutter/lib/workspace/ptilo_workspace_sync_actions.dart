part of 'ptilo_workspace_controller.dart';

extension PtiloWorkspaceSyncActions on PtiloWorkspaceController {
  Future<void> addComment(String workId, String text) async {
    final trimmed = text.trim();
    if (trimmed.isEmpty) return;
    customCommentsByWorkId.putIfAbsent(workId, () => []).insert(0, trimmed);
    _notifyWorkspaceListeners();
    final iid = int.tryParse(workId);
    if (isLiveBackend && iid != null && iid > 0) {
      await _safeCall(() => client.postIllustComment(iid, trimmed));
      final latest = await _safeCall(() => client.getIllustComments(iid));
      if (latest != null) {
        commentsCache[workId] = latest;
        _notifyWorkspaceListeners();
      }
    }
  }

  void setSilentAutoRestore(bool enabled) {
    silentAutoRestoreProgress = enabled;
    _notifyWorkspaceListeners();
  }

  /// 同步或导入完成后，从真实 Rust 后端刷新搜索历史、搜索预设、本地热榜、浏览历史、稍后再看与屏蔽规则。
  Future<void> refreshLocalStateAfterSync() async {
    if (!isLiveBackend) return;
    await hydrateSearchAndPresetsFromBackend();
    final results = await Future.wait([
      _safeCall(() => client.listBrowseHistory()),
      _safeCall(() => client.listWatchLater(accountId: activeAccountId)),
      _safeCall(() => client.getMutes()),
      _safeCall(() => client.listLocalPools()),
    ]);
    final hist = results[0] as List<PtiloBrowseHistoryItem>?;
    if (hist != null) browseHistory = hist;
    final wl = results[1] as List<PtiloWatchLaterItem>?;
    if (wl != null) watchLaterItems = wl;
    final mutes = results[2] as PtiloMuteSnapshot?;
    if (mutes != null) {
      mutedTags = mutes.tags;
      mutedUserIds
        ..clear()
        ..addAll(mutes.userIds);
      mutedWorkIds
        ..clear()
        ..addAll(mutes.workIds);
    }
    final pools = results[3] as List<PtiloLocalPoolSummary>?;
    if (pools != null) localPools = pools;
    _notifyWorkspaceListeners();
  }

  /// 触发真实云端同步（直连 Rust `sync.now`），
  /// 同步完成后自动刷新后端状态与账号/收藏/历史数据。
  Future<void> triggerCloudSync() async {
    if (_cloudSyncing) return;
    _cloudSyncing = true;
    lastSyncStatus = t.ptilo.running_cloud_two_way_sync;
    _notifyWorkspaceListeners();
    try {
      final res = await client.runCloudSyncNow();
      lastSyncStatus = res.lastSummary.isNotEmpty
          ? res.lastSummary
          : res.message;
      if (res.ok) {
        await hydrateFromBackend();
      }
    } catch (e) {
      lastSyncStatus = t.ptilo.cloud_sync_failed_e(ph1: e);
    } finally {
      _cloudSyncing = false;
      _notifyWorkspaceListeners();
    }
  }

  Future<void> testSampleCircleGesture() async {
    lastGestureResult = await client.recognizeGesture(const [
      (x: 60, y: 0),
      (x: 120, y: 60),
      (x: 60, y: 120),
      (x: 0, y: 60),
      (x: 60, y: 0),
    ]);
    _notifyWorkspaceListeners();
  }

  void openArtistBubble(
    String artistId,
    String artistName, {
    WorkspaceWindowMode? initialWindowMode,
  }) {
    bookmarkCue.dismiss();
    bubbles.openOrFocus(
      WorkspaceBubbleItem(
        workspaceId: artistId,
        displayTitle: artistName,
        kind: WorkspaceBubbleKind.artist,
        itemCount: knownArtworksPool
            .where((a) => a.artistId == artistId)
            .length,
        preferredWindowMode:
            initialWindowMode ?? WorkspaceWindowMode.fullscreen,
      ),
    );
    if (initialWindowMode != null) {
      bubbles.setWindowMode(initialWindowMode);
    }
    loadArtistWorkspace(artistId);
  }

  /// 将小说挂入阅读气泡栏并加载正文（1:1 对齐原版 `pinNovelBubble`）。
  void openNovelBubble(
    PtiloArtworkItem novel, {
    WorkspaceWindowMode initialWindowMode = WorkspaceWindowMode.floating,
  }) {
    final workspaceId = novel.id.startsWith('novel:')
        ? novel.id
        : 'novel:${novel.id}';
    bookmarkCue.dismiss();
    bubbles.openOrFocus(
      WorkspaceBubbleItem(
        workspaceId: workspaceId,
        displayTitle: novel.title.trim().isNotEmpty ? novel.title : workspaceId,
        kind: WorkspaceBubbleKind.novel,
        artistId: novel.artistId,
        avatarUrl: novel.previewUrl.isNotEmpty ? novel.previewUrl : null,
        pinnedAsBubble: true,
        preferredWindowMode: initialWindowMode,
      ),
    );
    bubbles.setWindowMode(initialWindowMode);
    loadNovelContent(workspaceId);
  }

  /// 将作品详情主动转为悬浮气泡：小说挂入小说阅读气泡，插画/漫画挂入对应画师悬浮气泡并保留当前作品页码。
  void pinArtworkToBubble(PtiloArtworkItem art, {int page = 0}) {
    if (art.mediaType == PtiloMediaLens.novel) {
      openNovelBubble(art, initialWindowMode: WorkspaceWindowMode.floating);
      return;
    }
    final artistKey = art.artistId.trim().isNotEmpty
        ? art.artistId
        : 'artist:${art.numericArtistId > 0 ? art.numericArtistId : art.id}';
    final artistName = art.artistName.trim().isNotEmpty
        ? art.artistName
        : art.title;
    openArtistBubble(
      artistKey,
      artistName,
      initialWindowMode: WorkspaceWindowMode.floating,
    );
    openBubbleDetail(artistKey, art, page: page);
  }
}
