part of 'ptilo_workspace_controller.dart';

extension PtiloWorkspaceDownloadAndUiActions on PtiloWorkspaceController {
  Future<void> enqueueDownload(PtiloArtworkItem art) async {
    final dispatcher = this.dispatcher;
    if (dispatcher != null) {
      final account = activeAccountId;
      final detail =
          detailCache[art.id] ??
          (isLiveBackend &&
                  sourceCapabilities.isPixivBacked(art.sourceId) &&
                  art.numericId > 0
              ? await _safeCall(
                  () => client.getIllustrationDetail(art.numericId),
                )
              : null);
      if (_disposed || activeAccountId != account) return;
      final media = buildPtiloMediaRequest(
        art: art,
        detail: detail,
        client: client,
        sourceCapabilities: sourceCapabilities,
      );
      if (media != null) {
        final result = await dispatcher.dispatch(DownloadMediaRequest(media));
        if (result.success) return;
        if (result.handledByModuleId != null) {
          lastBackendError = result.errorMessage;
          _notifyWorkspaceListeners();
          return;
        }
      }
    }
    if (isLiveBackend &&
        art.numericId > 0 &&
        sourceCapabilities.isPixivBacked(art.sourceId)) {
      await _safeCall(() => client.downloadIllustration(art.numericId));
      downloadTasks =
          await _safeCall(() => client.listDownloadTasks()) ?? downloadTasks;
      _notifyWorkspaceListeners();
      return;
    }
    final localTaskPrefix = 'dl_${art.sourceId}_${art.id}_';
    if (downloadTasks.any((t) => t.taskId.startsWith(localTaskPrefix))) return;
    downloadTasks = [
      PtiloDownloadTaskSummary(
        taskId: '$localTaskPrefix${downloadTasks.length}',
        title: '${art.title} (${art.pageCount}P)',
        workId: art.numericId,
        status: 'downloading',
        outputPath: resolveDownloadOutputPath(art, pageIndex: 0),
        progress: 0.25,
        totalBytes: art.pageCount * 1600000,
      ),
      ...downloadTasks,
    ];
    _notifyWorkspaceListeners();
  }

  void togglePauseDownload(String taskId) {
    final idx = downloadTasks.indexWhere((t) => t.taskId == taskId);
    if (idx < 0) return;
    final curr = downloadTasks[idx];
    downloadTasks = [
      for (var i = 0; i < downloadTasks.length; i++)
        if (i == idx)
          curr.copyWith(
            status: curr.status == 'paused' ? 'downloading' : 'paused',
          )
        else
          downloadTasks[i],
    ];
    _notifyWorkspaceListeners();
  }

  Future<void> cancelDownload(String taskId) async {
    if (isLiveBackend) {
      await _safeCall(() => client.cancelDownloadTask(taskId));
    }
    downloadTasks = downloadTasks
        .where((t) => t.taskId != taskId)
        .toList(growable: false);
    _notifyWorkspaceListeners();
  }

  void updateDownloadPathTemplate(String template) {
    if (template.trim().isEmpty || template == downloadPathTemplate) return;
    previousPathTemplate = downloadPathTemplate;
    downloadPathTemplate = template.trim();
    _notifyWorkspaceListeners();
  }

  void rollbackDownloadPathTemplate() {
    if (previousPathTemplate == null) return;
    downloadPathTemplate = previousPathTemplate!;
    previousPathTemplate = null;
    _notifyWorkspaceListeners();
  }

  void setDirectNetworkConfig(DirectTransportConfig config) {
    directNetworkConfig = config;
    _notifyWorkspaceListeners();
  }

  void setTranslationStyle(PtiloTranslationDisplayStyle style) {
    translationStyle = style;
    _notifyWorkspaceListeners();
  }

  void toggleTranslationEnabled(bool enabled) {
    translationEnabled = enabled;
    _notifyWorkspaceListeners();
  }

  void toggleDanmakuSpamFilter(bool enabled) {
    danmakuSpamFilterEnabled = enabled;
    _notifyWorkspaceListeners();
  }

  void toggleDanmakuSource(DanmakuSource src, bool selected) {
    if (selected) {
      danmakuSources.add(src);
    } else {
      danmakuSources.remove(src);
    }
    _notifyWorkspaceListeners();
  }

  /// GAP-ME-005: 当前激活账号 ID（未登录为 0）。
  int get activeAccountId =>
      accounts.where((a) => a.isActive).firstOrNull?.userId ?? 0;

  /// GAP-DISC-003: 按目的地键读取/持久化布局模式。
  PtiloFeedLayoutMode layoutModeFor(String destination) =>
      layoutModesByDestination[destination] ??
      (destination == 'following' || destination == 'artist'
          ? PtiloFeedLayoutMode.masonry
          : layoutMode);

  Future<void> setLayoutModeFor(
    String destination,
    PtiloFeedLayoutMode mode,
  ) async {
    layoutModesByDestination[destination] = mode;
    if (destination == 'discover' || destination == 'recommend') {
      layoutMode = mode;
    }
    _notifyWorkspaceListeners();
    await _safeCall(() => client.setFeedLayoutModeRust(destination, mode.name));
  }

  /// GAP-ME-004: 复合键 Keep 查询（兼容 `sourceId:id` 与旧数值 `keptIds`）。
  String canonicalKeepKey(PtiloArtworkItem art) => '${art.sourceId}:${art.id}';

  bool isArtworkKept(PtiloArtworkItem art) =>
      keptKeys.contains(canonicalKeepKey(art)) ||
      (sourceCapabilities.isPixivBacked(art.sourceId) &&
          art.numericId > 0 &&
          keptIds.contains(art.numericId));

  Future<void> toggleKeep(PtiloArtworkItem art) async {
    final key = canonicalKeepKey(art);
    final status = await client.toggleKeep(
      art.numericId,
      accountId: activeAccountId,
      sourceId: art.sourceId,
      nativeId: art.id,
    );
    if (status.kept) {
      keptKeys.add(key);
      if (sourceCapabilities.isPixivBacked(art.sourceId) && art.numericId > 0) {
        keptIds.add(art.numericId);
      }
    } else {
      keptKeys.remove(key);
      if (sourceCapabilities.isPixivBacked(art.sourceId) && art.numericId > 0) {
        keptIds.remove(art.numericId);
      }
    }
    _notifyWorkspaceListeners();
  }

  Future<void> toggleWatchLater(PtiloArtworkItem art) async {
    final aid = activeAccountId;
    final exists = watchLaterItems.any((e) => e.workId == art.numericId);
    if (exists) {
      await client.removeWatchLater(art.numericId, accountId: aid);
    } else {
      await client.addWatchLater(
        workId: art.numericId,
        title: art.title,
        authorName: art.artistName,
        workType: art.mediaType.apiValue,
        coverUrl: art.previewUrl,
        accountId: aid,
      );
    }
    watchLaterItems = await client.listWatchLater(accountId: aid);
    _notifyWorkspaceListeners();
    scheduleDebouncedCloudAutoSync();
  }

  /// GAP-ME-005: 切号前清空个人库三项本地缓存，防止跨号串数据。
  void clearAccountLibraryCache() {
    bookmarkedIds.clear();
    keptIds.clear();
    keptKeys.clear();
    watchLaterItems = const [];
    remoteBookmarkItems = const [];
    _invalidateBookmarkHistory();
    _notifyWorkspaceListeners();
  }

  Future<void> reloadActiveAccountPersonalLibrary() async {
    final nextAid = activeAccountId;
    final nextKeepKeys = await _safeCall(
      () => client.listKeptKeys(accountId: nextAid),
    );
    keptKeys.clear();
    keptIds.clear();
    if (nextKeepKeys != null) {
      keptKeys.addAll(nextKeepKeys);
      for (final key in nextKeepKeys) {
        if (key.startsWith('pixiv:')) {
          final parsed = int.tryParse(key.substring('pixiv:'.length));
          if (parsed != null) keptIds.add(parsed);
        }
      }
    }
    watchLaterItems =
        await _safeCall(() => client.listWatchLater(accountId: nextAid)) ??
        const [];
  }

  Future<void> clearAccountLibrary(int accountId) async {
    await Future.wait([
      _safeCall(() => client.clearAccountKeeps(accountId)),
      _safeCall(() => client.clearAccountWatchLater(accountId)),
      _safeCall(() => client.clearAccountBookmarkStates(accountId)),
    ]);
    if (accountId == activeAccountId) {
      clearAccountLibraryCache();
    }
  }

  Future<void> switchAccount(int userId) async {
    resetRecommendationAccount(0);
    // 切号前立即清空三个个人库本地缓存，防止串号（GAP-ME-005）
    bookmarkedIds.clear();
    remoteBookmarkItems = [];
    _invalidateBookmarkHistory();
    keptIds.clear();
    keptKeys.clear();
    watchLaterItems = [];
    await client.switchAccount(userId);
    accounts = await client.listAccounts();
    authStatus = await _safeCall(() => client.getAuthStatus());
    await reloadActiveAccountPersonalLibrary();
    if (isLiveBackend) {
      await hydrateFromBackend();
    } else {
      await syncQuickReviewForActiveAccount();
      _notifyWorkspaceListeners();
    }
  }

  Future<void> addMuteTag(String tag) async {
    final trimmed = tag.trim();
    if (trimmed.isEmpty) return;
    await client.addMuteTag(trimmed);
    mutedTags = (await client.getMutes()).tags;
    _notifyWorkspaceListeners();
    scheduleDebouncedCloudAutoSync();
  }

  Future<void> removeMuteTag(String tag) async {
    await client.removeMuteTag(tag);
    mutedTags = (await client.getMutes()).tags;
    _notifyWorkspaceListeners();
    scheduleDebouncedCloudAutoSync();
  }

  /// GAP-TAG-009: 用户/作品屏蔽读写并同步 Rust 引擎。
  Future<void> addMuteUser(int userId, {String userName = ''}) async {
    if (userId <= 0) return;
    mutedUserIds.add(userId);
    _notifyWorkspaceListeners();
    await _safeCall(() => client.addMuteUser(userId, userName: userName));
    scheduleDebouncedCloudAutoSync();
  }

  Future<void> removeMuteUser(int userId) async {
    mutedUserIds.remove(userId);
    _notifyWorkspaceListeners();
    await _safeCall(() => client.removeMuteUser(userId));
    scheduleDebouncedCloudAutoSync();
  }

  Future<void> muteUser(int userId, {String userName = ''}) =>
      addMuteUser(userId, userName: userName);

  Future<void> unmuteUser(int userId) => removeMuteUser(userId);

  Future<void> addMuteWork(
    int workId, {
    String title = '',
    String workType = 'illust',
  }) async {
    if (workId <= 0) return;
    mutedWorkIds.add(workId);
    _notifyWorkspaceListeners();
    await _safeCall(
      () => client.addMuteWork(workId, title: title, workType: workType),
    );
    scheduleDebouncedCloudAutoSync();
  }

  Future<void> removeMuteWork(int workId, {String workType = 'illust'}) async {
    mutedWorkIds.remove(workId);
    _notifyWorkspaceListeners();
    await _safeCall(() => client.removeMuteWork(workId, workType: workType));
    scheduleDebouncedCloudAutoSync();
  }

  Future<void> muteWork(
    int workId, {
    String title = '',
    String workType = 'illust',
  }) => addMuteWork(workId, title: title, workType: workType);

  Future<void> unmuteWork(int workId, {String workType = 'illust'}) =>
      removeMuteWork(workId, workType: workType);

  Future<void> deleteLocalPool(String poolId) async {
    await client.deleteLocalPool(poolId);
    localPools = await client.listLocalPools();
    _notifyWorkspaceListeners();
    scheduleDebouncedCloudAutoSync();
  }
}
