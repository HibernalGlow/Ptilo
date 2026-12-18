part of 'ptilo_workspace_controller.dart';

extension PtiloWorkspaceSyncActions on PtiloWorkspaceController {
  static const tokenKey = 'ptilo.sync.github.token';
  Future<String?> cloudToken([Map<String, Object?>? config]) async {
    final status = config ?? await client.getSyncStatus();
    if (status['provider'] != 'GITHUB' || status['githubUseVault'] != true)
      return null;
    return await syncVault.read(tokenKey) ?? '';
  }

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

  /// 同步或导入完成后，从真实 Rust 后端刷新搜索历史、搜索预设、本地热榜、浏览历史、稍后再看、屏蔽规则与快速回顾状态。
  Future<void> refreshLocalStateAfterSync() async {
    if (!isLiveBackend) return;
    await hydrateSearchAndPresetsFromBackend();
    final results = await Future.wait([
      _safeCall(() => client.listBrowseHistory(limit: 200)),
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
    await syncQuickReviewForActiveAccount();
    await restoreQuickReviewWorks();
    await hydrateExternalFollowsAndBookmarks();
    await onCloudSyncApplied?.call();
    await reloadBookmarkStatesFromStore();
    _notifyWorkspaceListeners();
  }

  /// 读取云同步配置并刷新自动后台定时同步计划与待上传记录数。
  Future<void> refreshCloudSyncSchedule() async {
    if (!isLiveBackend || _disposed) return;
    final status = await _safeCall(() => client.getSyncStatus());
    if (_disposed || status == null) return;
    final provider = (status['provider'] as String? ?? 'NONE').toUpperCase();
    final configured = provider == 'WEBDAV' || provider == 'GITHUB';
    final autoEnabled = status['autoEnabled'] as bool? ?? false;
    final intervalMinutes = ((status['intervalMinutes'] as num?)?.toInt() ?? 60)
        .clamp(15, 360);
    final pending = ((status['pendingChanges'] as num?)?.toInt() ?? 0)
        .clamp(0, 1 << 31)
        .toInt();
    final pendingChanged = pending != pendingSyncCount;
    pendingSyncCount = pending;
    _cloudSyncConfigured = configured;
    _autoSyncEnabled = autoEnabled;
    _autoSyncIntervalMinutes = intervalMinutes;
    _periodicCloudSyncTimer?.cancel();
    _periodicCloudSyncTimer = null;
    if (configured && _autoSyncEnabled) {
      _periodicCloudSyncTimer = Timer.periodic(
        Duration(minutes: _autoSyncIntervalMinutes),
        (_) => unawaited(syncQuickReviewCloudSilently(force: true)),
      );
    }
    if (pendingChanged) _notifyWorkspaceListeners();
  }

  /// 拉取「待上传记录数」；只在真正变化时通知页面重建。
  Future<void> refreshPendingSyncCount() async {
    if (_disposed || !isLiveBackend) return;
    final status = await _safeCall(() => client.getSyncStatus());
    if (_disposed || status == null) return;
    final next = ((status['pendingChanges'] as num?)?.toInt() ?? 0)
        .clamp(0, 1 << 31)
        .toInt();
    if (next == pendingSyncCount) return;
    pendingSyncCount = next;
    _notifyWorkspaceListeners();
  }

  /// 本地写入后延迟刷新待上传数，避免每次按键都跑一次状态查询。
  void _schedulePendingSyncRefresh() {
    if (_disposed || !isLiveBackend) return;
    _pendingSyncRefreshDebounce?.cancel();
    _pendingSyncRefreshDebounce = Timer(const Duration(milliseconds: 1500), () {
      if (!_disposed) unawaited(refreshPendingSyncCount());
    });
  }

  /// 设置云同步图标相位；成功 / 失败会在短暂停留后回到常态。
  void _setSyncPhase(PtiloSyncPhase phase) {
    if (_disposed) return;
    _syncPhaseResetTimer?.cancel();
    if (syncPhase != phase) {
      syncPhase = phase;
      _notifyWorkspaceListeners();
    }
    if (phase == PtiloSyncPhase.success || phase == PtiloSyncPhase.failure) {
      _syncPhaseResetTimer = Timer(const Duration(milliseconds: 2600), () {
        if (_disposed || _cloudSyncing || syncPhase != phase) return;
        syncPhase = PtiloSyncPhase.idle;
        _notifyWorkspaceListeners();
      });
    }
  }

  /// 快速回顾状态变更后防抖自动推送到云端（3 秒防抖，静默执行）。
  void scheduleQuickReviewAutoSync() {
    if (_disposed || !isLiveBackend) return;
    _quickReviewAutoSyncDebounce?.cancel();
    _quickReviewAutoSyncDebounce = Timer(const Duration(seconds: 3), () {
      if (_disposed) return;
      unawaited(syncQuickReviewCloudSilently(force: true, push: true));
    });
  }

  /// 设置、搜索预设、稍后再看、屏蔽规则与收藏标签变更后，按 5 秒防抖自动推送（仅在已开启自动云同步时生效）。
  void scheduleDebouncedCloudAutoSync() {
    if (_disposed || !isLiveBackend) return;
    _schedulePendingSyncRefresh();
    if (!_cloudSyncConfigured || !_autoSyncEnabled) {
      return;
    }
    _cloudAutoSyncDebounce?.cancel();
    _cloudAutoSyncDebounce = Timer(const Duration(seconds: 5), () {
      if (_disposed) return;
      unawaited(syncQuickReviewCloudSilently(force: true, push: true));
    });
  }

  /// 静默执行一次云端双向同步（用于启动、切回前台、进入回顾页与回顾变更防抖自动推送）。
  /// 不会覆盖 `lastSyncStatus` 弹出全局提示条；若远端有更新则自动刷新回顾与本地状态。
  Future<void> syncQuickReviewCloudSilently({
    bool force = false,
    bool push = false,
    bool requireAutoEnabled = false,
  }) async {
    if (_disposed || !isLiveBackend || _cloudSyncing) return;
    if (!_cloudSyncConfigured) {
      await refreshCloudSyncSchedule();
      if (_disposed || !_cloudSyncConfigured) return;
    }
    if (requireAutoEnabled && !_autoSyncEnabled) return;
    final now = DateTime.now();
    if (!force &&
        !push &&
        _lastSilentCloudSyncAt != null &&
        now.difference(_lastSilentCloudSyncAt!) < const Duration(seconds: 20)) {
      return;
    }
    _cloudSyncing = true;
    _setSyncPhase(PtiloSyncPhase.syncing);
    _lastSilentCloudSyncAt = now;
    try {
      await quickReview.pendingPersistence;
      await beforeCloudSyncFlush?.call();
      if (_disposed) return;
      final res = await client.runCloudSyncNow(githubToken: await cloudToken());
      if (_disposed || !res.ok) return;
      _notifyRemoteOverwrite(res.overwrittenSettings);
      final dir = res.direction.toUpperCase();
      if (dir == 'PULL' || dir == 'MERGE') {
        await refreshLocalStateAfterSync();
      }
      await refreshPendingSyncCount();
      if (res.localDirtyDuringSync) {
        scheduleQuickReviewAutoSync();
      }
    } catch (error, stack) {
      developer.log(
        'silent cloud sync failed',
        name: 'PtiloWorkspaceController',
        error: error,
        stackTrace: stack,
      );
    } finally {
      _cloudSyncing = false;
      if (syncPhase == PtiloSyncPhase.syncing) {
        _setSyncPhase(PtiloSyncPhase.idle);
      }
    }
  }

  static const remoteOverwriteTopic = VenireNotifyTopic(
    id: 'sync.remoteOverwrite',
    throttle: Duration(minutes: 10),
  );

  /// 后台同步用云端值替换了本地设置时提示用户（破坏性变更不再静默发生）。
  void _notifyRemoteOverwrite(
    List<({String key, String previous, String applied})> overwritten,
  ) {
    final keys = [
      for (final e in overwritten)
        if (!e.key.startsWith('cloudSync.') && !e.key.endsWith('UpdatedAt'))
          e.key,
    ];
    if (keys.isEmpty) return;
    String label(String key) {
      for (final spec in kAllPtiloSettingFieldSpecs) {
        if (spec.key == key) return spec.label;
      }
      return key;
    }

    final names = keys.take(3).map(label).join('、');
    VenireNotifyGateway.instance.submit(
      VenireNotifyEvent(
        topic: remoteOverwriteTopic,
        tone: VenireTone.warning,
        title: t.ptilo.cloud_sync_overwrote_local_title,
        message: t.ptilo.cloud_sync_overwrote_local_detail(
          ph1: names,
          ph2: keys.length,
        ),
        duration: const Duration(seconds: 8),
      ),
    );
  }

  static const manualSyncResultTopic = VenireNotifyTopic(
    id: 'sync.manualResult',
    throttle: Duration.zero,
  );

  /// 触发真实云端同步（直连 Rust `sync.now`），
  /// 同步完成后自动刷新后端状态与账号/收藏/历史/回顾数据。
  Future<void> triggerCloudSync() async {
    if (_cloudSyncing) return;
    _cloudSyncing = true;
    _setSyncPhase(PtiloSyncPhase.syncing);
    lastSyncStatus = t.ptilo.running_cloud_two_way_sync;
    _notifyWorkspaceListeners();
    try {
      await quickReview.pendingPersistence;
      await beforeCloudSyncFlush?.call();
      if (_disposed) return;
      final res = await client.runCloudSyncNow(githubToken: await cloudToken());
      lastSyncStatus = res.lastSummary.isNotEmpty
          ? res.lastSummary
          : res.message;
      if (res.ok) {
        _notifyRemoteOverwrite(res.overwrittenSettings);
        final dir = res.direction.toUpperCase();
        if (dir == 'PULL' || dir == 'MERGE') {
          await hydrateFromBackend();
          await onCloudSyncApplied?.call();
          await reloadBookmarkStatesFromStore();
        }
        if (res.localDirtyDuringSync) {
          scheduleQuickReviewAutoSync();
        }
        await refreshPendingSyncCount();
        _setSyncPhase(PtiloSyncPhase.success);
        VenireNotifyGateway.instance.submit(
          VenireNotifyEvent(
            topic: manualSyncResultTopic,
            tone: VenireTone.success,
            title: lastSyncStatus ?? res.message,
            duration: const Duration(seconds: 4),
          ),
        );
      } else {
        _setSyncPhase(PtiloSyncPhase.failure);
        VenireNotifyGateway.instance.submit(
          VenireNotifyEvent(
            topic: manualSyncResultTopic,
            tone: VenireTone.error,
            title: t.ptilo.cloud_sync_failed_e(
              ph1: lastSyncStatus ?? res.message,
            ),
            duration: const Duration(seconds: 7),
          ),
        );
      }
    } catch (e) {
      final errText = t.ptilo.cloud_sync_failed_e(ph1: e);
      lastSyncStatus = errText;
      _setSyncPhase(PtiloSyncPhase.failure);
      VenireNotifyGateway.instance.submit(
        VenireNotifyEvent(
          topic: manualSyncResultTopic,
          tone: VenireTone.error,
          title: errText,
          duration: const Duration(seconds: 7),
        ),
      );
    } finally {
      _cloudSyncing = false;
      if (syncPhase == PtiloSyncPhase.syncing) {
        _setSyncPhase(PtiloSyncPhase.idle);
      }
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

  /// 打开特殊面板气泡，并把当前内容的第一张图设为气泡头像，
  /// 让搜索 / 快速回顾等不再只有类型图标，多个实例也能靠内容区分。
  WorkspaceBubbleItem openSpecialPanelBubble(
    SpecialPanelKind kind, {
    bool singleInstance = true,
    bool focus = true,
    WorkspaceWindowMode? initialWindowMode,
  }) {
    final item = bubbles.openSpecialPanel(
      kind,
      singleInstance: singleInstance,
      focus: focus,
      initialWindowMode: initialWindowMode,
    );
    syncSpecialPanelAvatar(kind);
    return item;
  }

  /// 把特殊面板气泡的头像同步成当前内容的第一张图；没有内容或面板未打开时不动。
  void syncSpecialPanelAvatar(SpecialPanelKind kind) {
    final url = _firstPanelThumbnail(kind);
    if (url.isEmpty) return;
    WorkspaceBubbleItem? target;
    for (final ws in bubbles.workspaces) {
      if (ws.specialPanelKind == kind) {
        target = ws;
        break;
      }
    }
    if (target == null || target.avatarUrl == url) return;
    bubbles.updateWorkspaceMeta(target.workspaceId, avatarUrl: url);
  }

  String _firstPanelThumbnail(SpecialPanelKind kind) {
    final PtiloArtworkItem? first;
    switch (kind) {
      case SpecialPanelKind.search:
        first = searchResultArtworks.firstOrNull;
      case SpecialPanelKind.quickReview:
        first = quickReviewWorks.firstOrNull;
      case SpecialPanelKind.localRanking:
        first = localRankingItems.firstOrNull ?? rankingItems.firstOrNull;
      case SpecialPanelKind.recommendedArtists:
        final items = recommendHistory
            .feed(PtiloRecommendationType.artist)
            .items;
        first = items.isEmpty
            ? null
            : recommendationSnapshotArtwork(
                items.first,
                PtiloRecommendationType.artist,
              );
      case SpecialPanelKind.settings:
        first = null;
    }
    if (first == null) return '';
    final thumbnail = first.cardThumbnailUrl;
    return thumbnail.isNotEmpty ? thumbnail : first.previewUrl;
  }

  void openArtistBubble(
    String artistId,
    String artistName, {
    WorkspaceWindowMode? initialWindowMode,
  }) {
    if (artistId.trim().isEmpty) return;
    bookmarkCue.dismiss();
    final activeWorkspace = bubbles.activeWorkspace;
    final activeArtistId = activeWorkspace == null
        ? null
        : activeWorkspace.artistId.isNotEmpty
        ? activeWorkspace.artistId
        : activeWorkspace.workspaceId;
    final openFromSameArtistDetail =
        bubbles.isWorkspaceFocused &&
        activeWorkspace?.kind == WorkspaceBubbleKind.artist &&
        activeArtistId == artistId &&
        activeWorkspace!.localDetailStack.isNotEmpty;
    var resolvedMode = initialWindowMode;
    if (resolvedMode == null) {
      if (bubbles.windowMode == WorkspaceWindowMode.floating) {
        resolvedMode = WorkspaceWindowMode.floating;
      } else if (bubbles.windowMode == WorkspaceWindowMode.collapsed) {
        WorkspaceBubbleItem? existing;
        WorkspaceBubbleItem? mostRecent;
        for (final ws in bubbles.workspaces) {
          if (ws.workspaceId == artistId) existing = ws;
          if (mostRecent == null || ws.lastUsedAt > mostRecent.lastUsedAt) {
            mostRecent = ws;
          }
        }
        if (existing?.preferredWindowMode == WorkspaceWindowMode.floating ||
            mostRecent?.preferredWindowMode == WorkspaceWindowMode.floating) {
          resolvedMode = WorkspaceWindowMode.floating;
        }
      }
    }
    if (openFromSameArtistDetail) {
      // A work detail can already occupy the same artist bubble. Reusing that
      // bubble would leave its detail surface above the artist page. Open a
      // second route instance so Back returns to the original work detail.
      bubbles.openArtist(
        artistId: artistId,
        artistName: artistName,
        avatarUrl: activeWorkspace.avatarUrl ?? '',
        forceNew: true,
        initialWindowMode: resolvedMode ?? WorkspaceWindowMode.fullscreen,
      );
    } else {
      bubbles.openOrFocus(
        WorkspaceBubbleItem(
          workspaceId: artistId,
          displayTitle: artistName,
          kind: WorkspaceBubbleKind.artist,
          itemCount: knownArtworksPool
              .where((a) => a.artistId == artistId)
              .length,
          preferredWindowMode: resolvedMode ?? WorkspaceWindowMode.fullscreen,
        ),
      );
    }
    if (initialWindowMode != null) {
      bubbles.setWindowMode(initialWindowMode);
    }
    if (!artistId.startsWith('x:')) {
      loadArtistWorkspace(artistId);
    }
  }

  /// 将小说挂入阅读气泡栏并加载正文（1:1 对齐原版 `pinNovelBubble`）。
  void openNovelBubble(
    PtiloArtworkItem novel, {
    WorkspaceWindowMode initialWindowMode = WorkspaceWindowMode.floating,
  }) {
    unawaited(recordBrowseHistory(novel));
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
