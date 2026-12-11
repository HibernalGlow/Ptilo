part of 'ptilo_workspace_controller.dart';

extension PtiloWorkspaceDownloadAndUiActions on PtiloWorkspaceController {
  static const _downloadNotifyTopic = VenireNotifyTopic(
    id: 'ptilo.download',
    throttle: Duration.zero,
  );

  void _notifyDownloadStatus(
    String title,
    String message, {
    VenireTone tone = VenireTone.info,
  }) {
    VenireNotifyGateway.instance.submit(
      VenireNotifyEvent(
        topic: _downloadNotifyTopic,
        tone: tone,
        title: title,
        message: message,
        duration: const Duration(seconds: 4),
      ),
    );
    _pushSystemDownload(title, message, tone);
  }

  /// 解析当前作品相对 `.freya/projects/ptilo/downloads` 的子目录路径（保留 R18/AI/日期分组/子文件夹设置）。
  String _resolveRelativeDownloadDir(PtiloArtworkItem art) {
    final fullRel = resolveDownloadOutputPath(art, pageIndex: 0);
    final idx = fullRel.lastIndexOf('/');
    if (idx > 0) {
      return fullRel.substring(0, idx);
    }
    return '${art.sourceId}/${art.id}';
  }

  Future<String> resolveDownloadDirectory() async {
    final resolved = await _safeCall(() => client.getDefaultDownloadDir());
    if (resolved != null && resolved.trim().isNotEmpty) {
      defaultDownloadDir = resolved.trim();
    } else if (defaultDownloadDir.isEmpty) {
      final home = Platform.environment['HOME'] ?? '';
      if (home.isNotEmpty) {
        defaultDownloadDir = '$home/.freya/projects/ptilo/downloads';
      }
    }
    if (defaultDownloadDir.isNotEmpty) {
      try {
        await Directory(defaultDownloadDir).create(recursive: true);
      } catch (_) {}
    }
    return defaultDownloadDir;
  }

  /// 在系统文件管理器中打开下载目录或定位到具体已下载文件。
  Future<bool> openDownloadDirectory({String? specificPath}) async {
    final trimmed = specificPath?.trim() ?? '';
    String targetPath = trimmed;
    bool revealFile = false;
    if (targetPath.isNotEmpty) {
      final f = File(targetPath);
      final d = Directory(targetPath);
      if (await f.exists()) {
        revealFile = true;
      } else if (!await d.exists()) {
        final parent = f.parent;
        if (await parent.exists()) {
          targetPath = parent.path;
        } else {
          targetPath = await resolveDownloadDirectory();
        }
      }
    } else {
      targetPath = await resolveDownloadDirectory();
    }
    if (targetPath.isEmpty) return false;
    try {
      if (Platform.isAndroid) {
        final outcome = revealFile
            ? await PtiloDownloadOpener.openFile(targetPath)
            : await PtiloDownloadOpener.openDirectory(targetPath);
        if (!outcome.ok) {
          _notifyDownloadStatus(
            "无法打开",
            outcome.reason ?? "",
            tone: VenireTone.error,
          );
        }
        return outcome.ok;
      }
      if (Platform.isMacOS) {
        await Process.start(
          'open',
          revealFile ? ['-R', targetPath] : [targetPath],
          mode: ProcessStartMode.detached,
        );
        return true;
      }
      if (Platform.isLinux) {
        final openTarget = revealFile
            ? File(targetPath).parent.path
            : targetPath;
        await Process.start('xdg-open', [
          openTarget,
        ], mode: ProcessStartMode.detached);
        return true;
      }
      if (Platform.isWindows) {
        await Process.start(
          'explorer',
          revealFile ? ['/select,$targetPath'] : [targetPath],
          mode: ProcessStartMode.detached,
        );
        return true;
      }
    } catch (e) {
      lastBackendError = '打开目录失败：$e';
      _notifyDownloadStatus('无法打开下载目录', '$e', tone: VenireTone.error);
    }
    return false;
  }

  Future<void> refreshDownloadTasks() async {
    final latest = await _safeCall(() => client.listDownloadTasks());
    if (latest != null && !_disposed) {
      downloadTasks = latest;
      _notifyWorkspaceListeners();
    }
  }

  void _upsertOptimisticTask(PtiloDownloadTaskSummary task) {
    final idx = downloadTasks.indexWhere((t) => t.taskId == task.taskId);
    if (idx >= 0) {
      downloadTasks = [
        for (var i = 0; i < downloadTasks.length; i++)
          if (i == idx) task else downloadTasks[i],
      ];
    } else {
      downloadTasks = [task, ...downloadTasks];
    }
    _notifyWorkspaceListeners();
  }

  Future<void> enqueueDownload(PtiloArtworkItem art) async {
    final canonicalKey = '${art.sourceId}:${art.id}';
    final existingActive = downloadTasks.any(
      (t) =>
          t.taskId == canonicalKey &&
          (t.status == 'downloading' || t.status == 'queued'),
    );
    if (existingActive) {
      _notifyDownloadStatus('已在下载队列中', art.title);
      return;
    }

    final baseDir = await resolveDownloadDirectory();
    final relDir = _resolveRelativeDownloadDir(art);
    final displayTitle = art.title.trim().isNotEmpty
        ? art.title.trim()
        : '作品 #${art.id}';
    final plannedPath = baseDir.isNotEmpty
        ? '$baseDir/$relDir'
        : resolveDownloadOutputPath(art, pageIndex: 0);
    final nowMs = DateTime.now().millisecondsSinceEpoch;
    final mediaUrl = art.resolvedMediaUrls.isNotEmpty
        ? art.resolvedMediaUrls.first
        : art.previewUrl;

    _upsertOptimisticTask(
      PtiloDownloadTaskSummary(
        taskId: canonicalKey,
        title: displayTitle,
        workId: art.numericId,
        status: 'downloading',
        outputPath: plannedPath,
        progress: 0.08,
        sourceId: art.sourceId,
        sourceDisplayName: sourceCapabilities.isPixivBacked(art.sourceId)
            ? 'Pixiv'
            : art.sourceId,
        nativeId: art.id,
        mediaUrl: mediaUrl,
        createdAt: nowMs,
        updatedAt: nowMs,
      ),
    );
    _notifyDownloadStatus('开始下载', displayTitle);

    if (stateStore.revision > 0) {
      unawaited(
        _safeCall(
          () => stateStore.enqueueDownload(
            taskId: canonicalKey,
            source: mediaUrl.isNotEmpty ? mediaUrl : art.sourceId,
            title: displayTitle,
            targetPath: plannedPath,
          ),
        ),
      );
    }

    try {
      if (sourceCapabilities.isPixivBacked(art.sourceId) && art.numericId > 0) {
        final result = art.mediaType == PtiloMediaLens.novel
            ? await client.downloadNovel(
                art.numericId,
                relativePath: relDir,
                title: displayTitle,
                authorName: art.artistName,
                tags: art.tags,
              )
            : await client.downloadIllustration(
                art.numericId,
                relativePath: relDir,
                title: displayTitle,
              );
        if (_disposed) return;
        await refreshDownloadTasks();
        final files = (result['files'] as List<Object?>?) ?? const [];
        final countLabel = files.length > 1 ? '（共 ${files.length} 页）' : '';
        _notifyDownloadStatus(
          '下载完成',
          '$displayTitle$countLabel · 已保存至 .freya 下载目录',
          tone: VenireTone.success,
        );
        return;
      }

      if (mediaUrl.trim().isEmpty) {
        throw const PtiloBridgeError(
          code: 'NO_MEDIA_URL',
          message: '未找到可下载的原图地址',
        );
      }
      await client.enqueueAndExecuteExternalDownload(
        sourceId: art.sourceId,
        nativeId: art.id,
        title: displayTitle,
        mediaUrl: mediaUrl,
        rootDir: baseDir.isNotEmpty ? baseDir : null,
      );
      if (_disposed) return;
      await refreshDownloadTasks();
      _notifyDownloadStatus(
        '下载完成',
        '$displayTitle · 已保存至 .freya 下载目录',
        tone: VenireTone.success,
      );
    } catch (e) {
      if (_disposed) return;
      lastBackendError = '$e';
      final latest = await _safeCall(() => client.listDownloadTasks());
      if (latest != null && latest.any((t) => t.taskId == canonicalKey)) {
        downloadTasks = latest;
        _notifyWorkspaceListeners();
      } else {
        _upsertOptimisticTask(
          PtiloDownloadTaskSummary(
            taskId: canonicalKey,
            title: displayTitle,
            workId: art.numericId,
            status: 'failed',
            outputPath: plannedPath,
            progress: 0.0,
            sourceId: art.sourceId,
            nativeId: art.id,
            mediaUrl: mediaUrl,
            errorMessage: '$e',
            createdAt: nowMs,
            updatedAt: DateTime.now().millisecondsSinceEpoch,
          ),
        );
      }
      _notifyDownloadStatus('下载失败', '$displayTitle：$e', tone: VenireTone.error);
    }
  }

  Future<void> togglePauseDownload(String taskId) async {
    final idx = downloadTasks.indexWhere((t) => t.taskId == taskId);
    if (idx < 0) return;
    final curr = downloadTasks[idx];
    final willResume = curr.status == 'paused';
    downloadTasks = [
      for (var i = 0; i < downloadTasks.length; i++)
        if (i == idx)
          curr.copyWith(status: willResume ? 'queued' : 'paused')
        else
          downloadTasks[i],
    ];
    _notifyWorkspaceListeners();
    if (willResume) {
      await _safeCall(() => client.resumeDownloadTask(taskId));
    } else {
      await _safeCall(() => client.pauseDownloadTask(taskId));
    }
    if (stateStore.revision > 0) {
      unawaited(
        _safeCall(
          () => willResume
              ? stateStore.resumeDownload(taskId)
              : stateStore.pauseDownload(taskId),
        ),
      );
    }
    if (willResume) {
      await retryDownloadTask(taskId);
    } else {
      await refreshDownloadTasks();
    }
  }

  Future<void> cancelDownload(String taskId) async {
    await _safeCall(() => client.cancelDownloadTask(taskId));
    if (stateStore.revision > 0) {
      unawaited(_safeCall(() => stateStore.cancelDownload(taskId)));
    }
    await refreshDownloadTasks();
    if (downloadTasks.any(
      (t) => t.taskId == taskId && t.status != 'cancelled',
    )) {
      downloadTasks = downloadTasks
          .where((t) => t.taskId != taskId)
          .toList(growable: false);
      _notifyWorkspaceListeners();
    }
  }

  Future<void> retryDownloadTask(String taskId) async {
    final task = downloadTasks.where((t) => t.taskId == taskId).firstOrNull;
    if (task == null) {
      await refreshDownloadTasks();
      return;
    }
    await _safeCall(() => client.retryDownloadTask(taskId));
    _upsertOptimisticTask(
      task.copyWith(status: 'downloading', progress: 0.1, clearError: true),
    );
    _notifyDownloadStatus('重新下载', task.title);
    try {
      final isNovel = task.nativeId.startsWith('novel:');
      if (!task.isExternal && (isNovel || task.workId > 0)) {
        if (isNovel) {
          await client.downloadNovel(
            int.parse(task.nativeId.substring('novel:'.length)),
            title: task.title,
            destPath: task.outputPath.isEmpty ? null : task.outputPath,
          );
        } else {
          await client.downloadIllustration(task.workId, title: task.title);
        }
      } else if (task.mediaUrl.isNotEmpty) {
        final baseDir = await resolveDownloadDirectory();
        await client.enqueueAndExecuteExternalDownload(
          sourceId: task.sourceId,
          nativeId: task.nativeId.isNotEmpty ? task.nativeId : '${task.workId}',
          title: task.title,
          mediaUrl: task.mediaUrl,
          rootDir: baseDir.isNotEmpty ? baseDir : null,
          destFilePath: task.outputPath.isNotEmpty ? task.outputPath : null,
        );
      }
      await refreshDownloadTasks();
      _notifyDownloadStatus('下载完成', task.title, tone: VenireTone.success);
    } catch (e) {
      await refreshDownloadTasks();
      _notifyDownloadStatus('重试失败', '${task.title}：$e', tone: VenireTone.error);
    }
  }

  Future<void> retryAllFailedDownloads() async {
    final failed = downloadTasks
        .where((t) => t.status == 'failed' || t.status == 'cancelled')
        .toList(growable: false);
    if (failed.isEmpty) return;
    await _safeCall(() => client.retryAllFailedDownloadTasks());
    _notifyDownloadStatus('正在重试失败任务', '共 ${failed.length} 项');
    for (final task in failed) {
      if (_disposed) return;
      await retryDownloadTask(task.taskId);
    }
  }

  Future<void> deleteDownloadTask(String taskId) async {
    await _safeCall(() => client.deleteDownloadTask(taskId));
    downloadTasks = downloadTasks
        .where((t) => t.taskId != taskId)
        .toList(growable: false);
    _notifyWorkspaceListeners();
  }

  Future<int> clearCompletedDownloads() async {
    final removed =
        await _safeCall(() => client.clearCompletedDownloadTasks()) ?? 0;
    if (stateStore.revision > 0) {
      unawaited(_safeCall(() => stateStore.clearFinishedDownloads()));
    }
    await refreshDownloadTasks();
    if (removed > 0) {
      _notifyDownloadStatus('已清理已完成记录', '共移除 $removed 项（本地文件已保留）');
    }
    return removed;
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

  bool isArtworkKept(PtiloArtworkItem art) {
    final key = canonicalKeepKey(art);
    if (stateStore.revision > 0 &&
        stateStore.current.libraryGuard.accountId != null) {
      return stateStore.current.libraryGuard.keptKeys.contains(key);
    }
    return keptKeys.contains(key) ||
        (art.mediaType != PtiloMediaLens.novel &&
            sourceCapabilities.isPixivBacked(art.sourceId) &&
            art.numericId > 0 &&
            keptIds.contains(art.numericId));
  }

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
      if (art.mediaType != PtiloMediaLens.novel &&
          sourceCapabilities.isPixivBacked(art.sourceId) &&
          art.numericId > 0) {
        keptIds.add(art.numericId);
      }
    } else {
      keptKeys.remove(key);
      if (art.mediaType != PtiloMediaLens.novel &&
          sourceCapabilities.isPixivBacked(art.sourceId) &&
          art.numericId > 0) {
        keptIds.remove(art.numericId);
      }
    }
    if (stateStore.revision > 0) {
      unawaited(_safeCall(() => stateStore.setKept(key, status.kept)));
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
      await _safeCall(syncCruxStateShadow);
      _notifyWorkspaceListeners();
    }
  }

  Future<void> addMuteTag(String tag) async {
    final trimmed = tag.trim();
    if (trimmed.isEmpty) return;
    await client.addMuteTag(trimmed);
    mutedTags = (await client.getMutes()).tags;
    if (stateStore.revision > 0) {
      unawaited(_safeCall(() => stateStore.addMutedTag(trimmed)));
    }
    _notifyWorkspaceListeners();
    scheduleDebouncedCloudAutoSync();
  }

  Future<void> removeMuteTag(String tag) async {
    await client.removeMuteTag(tag);
    mutedTags = (await client.getMutes()).tags;
    if (stateStore.revision > 0) {
      unawaited(_safeCall(() => stateStore.removeMutedTag(tag)));
    }
    _notifyWorkspaceListeners();
    scheduleDebouncedCloudAutoSync();
  }

  /// GAP-TAG-009: 用户/作品屏蔽读写并同步 Rust 引擎。
  Future<void> addMuteUser(int userId, {String userName = ''}) async {
    if (userId <= 0) return;
    mutedUserIds.add(userId);
    if (stateStore.revision > 0) {
      unawaited(_safeCall(() => stateStore.addMutedPixivUser('$userId')));
    }
    _notifyWorkspaceListeners();
    await _safeCall(() => client.addMuteUser(userId, userName: userName));
    scheduleDebouncedCloudAutoSync();
  }

  Future<void> removeMuteUser(int userId) async {
    mutedUserIds.remove(userId);
    if (stateStore.revision > 0) {
      unawaited(_safeCall(() => stateStore.removeMutedPixivUser('$userId')));
    }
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
    if (stateStore.revision > 0) {
      unawaited(_safeCall(() => stateStore.addMutedPixivWork('$workId')));
    }
    _notifyWorkspaceListeners();
    await _safeCall(
      () => client.addMuteWork(workId, title: title, workType: workType),
    );
    scheduleDebouncedCloudAutoSync();
  }

  Future<void> removeMuteWork(int workId, {String workType = 'illust'}) async {
    mutedWorkIds.remove(workId);
    if (stateStore.revision > 0) {
      unawaited(_safeCall(() => stateStore.removeMutedPixivWork('$workId')));
    }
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
