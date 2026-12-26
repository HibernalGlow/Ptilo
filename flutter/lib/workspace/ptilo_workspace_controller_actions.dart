part of 'ptilo_workspace_controller.dart';

extension PtiloWorkspaceDownloadAndUiActions on PtiloWorkspaceController {
  static const _downloadNotifyTopic = VenireNotifyTopic(
    id: 'ptilo.download',
    policy: VenireNotifyPolicy.actionFeedback,
    throttle: Duration.zero,
  );

  void _notifyDownloadStatus(
    String title,
    String message, {
    VenireTone tone = VenireTone.info,
    BuildContext? context,
    bool userInitiated = true,
    String? taskId,
    String? outputPath,
    PtiloDownloadNotifyPhase? systemPhase,
    bool emitSystemNotification = true,
  }) {
    VenireNotifyGateway.instance.submit(
      VenireNotifyEvent(
        topic: _downloadNotifyTopic,
        tone: tone,
        title: title,
        message: message,
        userInitiated: userInitiated,
        context: context,
        duration: const Duration(seconds: 4),
      ),
    );
    if (emitSystemNotification) {
      _pushSystemDownload(
        title,
        message,
        tone,
        taskId: taskId,
        path: outputPath,
        phase: systemPhase,
      );
    }
  }

  /// 将作品元数据序列化为 `.freya` 共享索引兼容格式（支持 Pixiv 与外部图站）。
  Map<String, Object?> _artworkToSharedMetadataJson(PtiloArtworkItem art) {
    return {
      'workId': art.id,
      'source': art.sourceId,
      'title': art.title,
      'caption': art.caption,
      'authorId': art.numericArtistId > 0
          ? '${art.numericArtistId}'
          : art.artistId,
      'authorName': art.artistName,
      'authorAccount': '',
      'authorAvatarUrl': art.authorAvatarUrl,
      'tags': [
        for (final tag in art.tags) {'name': tag},
      ],
      'workType': art.mediaType.apiValue,
      'pageCount': art.pageCount,
      'width': art.width,
      'height': art.height,
      'totalBookmarks': art.bookmarkCount,
      'totalViews': art.totalViews,
      'createDate': art.createDate,
      'isR18': art.isR18,
      'isAi': art.isAi,
      'sourceUrl':
          sourceCapabilities.isPixivBacked(art.sourceId) && art.numericId > 0
          ? 'https://www.pixiv.net/artworks/${art.numericId}'
          : '',
      'previewUrl': art.previewUrl,
      'pageUrls': art.resolvedMediaUrls,
      if (art.seriesId != null) 'seriesId': '${art.seriesId}',
      if (art.seriesTitle != null) 'seriesTitle': art.seriesTitle,
      'updatedAtMs': DateTime.now().millisecondsSinceEpoch,
    };
  }

  /// 优先从内存池 / 详情缓存 / `.freya` 共享元数据索引恢复下载条目对应的作品对象，
  /// 供下载中心点击条目直接进入图片详情页（即使离线也能完整展示）。
  Future<PtiloArtworkItem> resolveArtworkForDownloadTask(
    PtiloDownloadTaskSummary task,
  ) async {
    final (source, idStr) = _downloadWorkKey(task);

    for (final item in knownArtworksPool) {
      if (item.sourceId == source &&
          (item.id == idStr ||
              (task.workId > 0 && item.numericId == task.workId))) {
        return item;
      }
    }

    final cachedDetail =
        detailCache[idStr] ??
        (task.workId > 0 ? detailCache['${task.workId}'] : null);
    if (cachedDetail != null) {
      return PtiloArtworkItem.fromSummary(
        cachedDetail.summary,
        artistStatusAccountId: workspace.activeAccountId,
        followedArtistIds: followedArtistIds,
        bookmarkedIds: bookmarkedIds,
        mutedTags: mutedTags.toSet(),
      );
    }

    if (idStr.isNotEmpty) {
      final shared = await client.getSharedWorkMetadata(
        source: source,
        workId: idStr,
      );
      final meta = shared?['metadata'];
      if (meta is Map<String, Object?>) {
        final rawTags = (meta['tags'] as List<Object?>? ?? const []);
        final tags = <String>[
          for (final entry in rawTags)
            if (entry is Map &&
                (entry['name'] as String?)?.trim().isNotEmpty == true)
              (entry['name'] as String).trim()
            else if (entry is String && entry.trim().isNotEmpty)
              entry.trim(),
        ];
        final rawPageUrls = (meta['pageUrls'] as List<Object?>? ?? const [])
            .whereType<String>()
            .where((u) => u.trim().isNotEmpty)
            .toList(growable: false);
        final previewUrl =
            ((meta['previewUrl'] as String?) ?? '').trim().isNotEmpty
            ? (meta['previewUrl'] as String).trim()
            : (rawPageUrls.isNotEmpty ? rawPageUrls.first : task.mediaUrl);
        final authorIdRaw = ((meta['authorId'] as String?) ?? '').trim();
        final artistKey = authorIdRaw.startsWith('artist:')
            ? authorIdRaw
            : (authorIdRaw.isNotEmpty ? 'artist:$authorIdRaw' : 'artist:0');
        final workTypeRaw = ((meta['workType'] as String?) ?? 'illust')
            .toLowerCase();
        final lens = switch (workTypeRaw) {
          'manga' => PtiloMediaLens.manga,
          'ugoira' => PtiloMediaLens.ugoira,
          'novel' => PtiloMediaLens.novel,
          _ => PtiloMediaLens.illust,
        };
        final authorName = ((meta['authorName'] as String?) ?? '').trim();
        final title = ((meta['title'] as String?) ?? '').trim();
        final isFollowed = followedArtistIds.contains(artistKey);
        final isBookmarked = bookmarkedIds.contains(idStr);
        final artistStatus = isFollowed
            ? const ArtistStatusSnapshot(
                state: ArtistRelationshipState.followed,
                isFollowed: true,
              )
            : isBookmarked
            ? const ArtistStatusSnapshot(
                state: ArtistRelationshipState.hasBookmarkedWorks,
                hasBookmarkedWorks: true,
              )
            : const ArtistStatusSnapshot(
                state: ArtistRelationshipState.neutral,
              );
        return PtiloArtworkItem(
          id: idStr,
          title: title.isNotEmpty
              ? title
              : (task.title.isNotEmpty ? task.title : '#$idStr'),
          translatedTitle: title.isNotEmpty
              ? title
              : (task.title.isNotEmpty ? task.title : '#$idStr'),
          artistId: artistKey,
          artistName: authorName.isNotEmpty ? authorName : '未知作者',
          translatedArtistName: authorName.isNotEmpty ? authorName : '未知作者',
          width: (meta['width'] as num?)?.toInt() ?? 0,
          height: (meta['height'] as num?)?.toInt() ?? 0,
          pageCount: ((meta['pageCount'] as num?)?.toInt() ?? 1).clamp(1, 999),
          bookmarkCount: (meta['totalBookmarks'] as num?)?.toInt() ?? 0,
          tags: tags,
          topColor: const Color(0xFF4A6648),
          bottomColor: const Color(0xFF222E21),
          artistStatus: artistStatus,
          previewUrl: previewUrl,
          pageUrls: rawPageUrls.isNotEmpty
              ? rawPageUrls
              : (previewUrl.isNotEmpty ? [previewUrl] : const []),
          authorAvatarUrl: ((meta['authorAvatarUrl'] as String?) ?? '').trim(),
          totalViews: (meta['totalViews'] as num?)?.toInt() ?? 0,
          createDate: ((meta['createDate'] as String?) ?? '').trim(),
          caption: ((meta['caption'] as String?) ?? '').trim(),
          seriesId: int.tryParse(((meta['seriesId'] as String?) ?? '').trim()),
          seriesTitle: (meta['seriesTitle'] as String?)?.trim(),
          mediaType: lens,
          isAi: meta['isAi'] == true,
          isR18: meta['isR18'] == true,
          initialBookmarked: isBookmarked,
          sourceId: source,
        );
      }
    }

    return downloadFeedArtwork(task);
  }

  (String, String) _downloadWorkKey(PtiloDownloadTaskSummary task) {
    final source = task.sourceId.trim().isNotEmpty
        ? task.sourceId.trim()
        : 'pixiv';
    final idStr = task.nativeId.trim().isNotEmpty
        ? task.nativeId.trim()
        : (task.workId > 0 ? '${task.workId}' : task.taskId);
    return (source, idStr);
  }

  /// 同一作品可以有多个下载任务。每项使用独立对象，同时保留真实作品 ID。
  PtiloArtworkItem downloadFeedArtwork(PtiloDownloadTaskSummary task) {
    final (source, idStr) = _downloadWorkKey(task);
    final summary = source == 'pixiv' ? detailCache[idStr]?.summary : null;
    final sourceLabel = task.sourceDisplayName.isNotEmpty
        ? task.sourceDisplayName
        : (source == 'pixiv' ? 'Pixiv' : source);
    final fallbackTitle = task.title.trim().isNotEmpty
        ? task.title.trim()
        : '#$idStr';
    final fallbackMedia = task.mediaUrl.trim();
    return PtiloArtworkItem(
      id: idStr,
      title: fallbackTitle,
      translatedTitle: fallbackTitle,
      artistId: 'artist:${summary?.authorId ?? 0}',
      artistName: summary?.authorName ?? sourceLabel,
      translatedArtistName: summary?.authorName ?? sourceLabel,
      authorAvatarUrl: summary?.authorAvatarUrl ?? '',
      width: summary?.width ?? 0,
      height: summary?.height ?? 0,
      pageCount: summary?.pageCount ?? 1,
      bookmarkCount: summary?.totalBookmarks ?? 0,
      tags: summary?.tags ?? task.tags,
      isAi: summary?.isAi ?? false,
      isR18: summary?.isR18 ?? false,
      mediaType: idStr.startsWith('novel:')
          ? PtiloMediaLens.novel
          : PtiloMediaLens.illust,
      topColor: const Color(0xFF4A6648),
      bottomColor: const Color(0xFF222E21),
      artistStatus: const ArtistStatusSnapshot(
        state: ArtistRelationshipState.neutral,
      ),
      previewUrl: fallbackMedia,
      pageUrls: fallbackMedia.isNotEmpty ? [fallbackMedia] : const [],
      initialBookmarked: bookmarkedIds.contains(idStr),
      sourceId: source,
    );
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
            '无法打开',
            outcome.reason ?? '',
            tone: VenireTone.error,
            emitSystemNotification: false,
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
      _notifyDownloadStatus(
        '无法打开下载目录',
        '$e',
        tone: VenireTone.error,
        emitSystemNotification: false,
      );
    }
    return false;
  }

  Future<void> refreshDownloadTasks() async {
    final latest = await _safeCall(() => client.listDownloadTasks());
    if (latest != null && !_disposed) {
      downloadTasks = latest;
      SharedDownloadSiteRegistry.instance.notifySiteUpdated(
        PtiloSharedDownloadSiteBridge.kSiteId,
      );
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
    SharedDownloadSiteRegistry.instance.notifySiteUpdated(
      PtiloSharedDownloadSiteBridge.kSiteId,
    );
    _notifyWorkspaceListeners();
  }

  Future<void> togglePauseDownload(String taskId) async {
    if (await SharedDownloadSiteRegistry.instance.togglePauseTask(taskId)) {
      _notifyWorkspaceListeners();
      return;
    }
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
      backgroundDownloads.cancel(taskId);
      _cancelDownloadProgressNotify(taskId);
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
    if (await SharedDownloadSiteRegistry.instance.cancelTask(taskId)) {
      _notifyWorkspaceListeners();
      return;
    }
    backgroundDownloads.cancel(taskId);
    _cancelDownloadProgressNotify(taskId);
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

  Future<void> retryDownloadTask(
    String taskId, {
    BuildContext? context,
    bool silent = false,
  }) async {
    if (await SharedDownloadSiteRegistry.instance.retryTask(taskId)) {
      _notifyWorkspaceListeners();
      return;
    }
    final task = downloadTasks.where((t) => t.taskId == taskId).firstOrNull;
    if (task == null) {
      await refreshDownloadTasks();
      return;
    }
    await _safeCall(() => client.retryDownloadTask(taskId));
    _upsertOptimisticTask(
      task.copyWith(status: 'downloading', progress: 0.1, clearError: true),
    );
    if (!silent) {
      _notifyDownloadStatus(
        '重新下载',
        task.title,
        context: context != null && context.mounted ? context : null,
        taskId: task.taskId,
        outputPath: task.outputPath,
        systemPhase: PtiloDownloadNotifyPhase.progress,
      );
    }
    try {
      String resolvedOut = task.outputPath;
      final isNovel = task.nativeId.startsWith('novel:');
      if (task.sourceId == 'telegram') {
        final target = _parseTelegramWorkTarget(task.nativeId);
        if (target == null) {
          throw const PtiloBridgeError(
            code: 'INVALID_TELEGRAM_TARGET',
            message: '无效的 Telegram 下载目标',
          );
        }
        final baseDir = await resolveDownloadDirectory();
        final res = await client.telegramDownloadMedia(
          target.chatId,
          target.messageId,
          title: task.title,
          rootDir: baseDir.isNotEmpty ? baseDir : null,
        );
        final out = ((res['destFilePath'] as String?) ?? '').trim();
        if (out.isNotEmpty) resolvedOut = out;
      } else if (!task.isExternal && (isNovel || task.workId > 0)) {
        final res = isNovel
            ? await client.downloadNovel(
                int.parse(task.nativeId.substring('novel:'.length)),
                title: task.title,
                destPath: task.outputPath.isEmpty ? null : task.outputPath,
              )
            : await client.downloadIllustration(task.workId, title: task.title);
        final out = ((res['outputPath'] as String?) ?? '').trim();
        if (out.isNotEmpty) resolvedOut = out;
      } else if (task.mediaUrl.isNotEmpty) {
        final baseDir = await resolveDownloadDirectory();
        final pageSlotMatch = RegExp(r':(p\d+)$').firstMatch(task.taskId);
        final matchedArt = knownArtworksPool
            .where(
              (a) =>
                  a.sourceId == task.sourceId &&
                  (a.id == task.nativeId ||
                      (task.workId > 0 && a.numericId == task.workId)),
            )
            .firstOrNull;
        final Map<String, String> headers =
            matchedArt != null && matchedArt.mediaHeaders.isNotEmpty
                ? matchedArt.mediaHeaders
                : (matchedArt?.externalWork != null
                      ? publicMediaHeaders(matchedArt!.externalWork!)
                      : const <String, String>{});
        final res = await client.enqueueAndExecuteExternalDownload(
          sourceId: task.sourceId,
          nativeId: task.nativeId.isNotEmpty ? task.nativeId : '${task.workId}',
          canonicalKeyOverride: task.taskId,
          slot: pageSlotMatch?.group(1),
          sourceDisplayName: task.sourceDisplayName.isNotEmpty
              ? task.sourceDisplayName
              : null,
          title: task.title,
          mediaUrl: task.mediaUrl,
          mediaHeaders: headers,
          rootDir: baseDir.isNotEmpty ? baseDir : null,
          destFilePath: task.outputPath.isNotEmpty ? task.outputPath : null,
          videoAttachment: task.taskId.startsWith(
            '${task.sourceId}:${task.nativeId}:video-',
          ),
        );
        final out = ((res['destFilePath'] as String?) ?? '').trim();
        if (out.isNotEmpty) resolvedOut = out;
      }
      await refreshDownloadTasks();
      if (!silent) {
        _notifyDownloadStatus(
          '下载完成',
          task.title,
          tone: VenireTone.success,
          context: context != null && context.mounted ? context : null,
          taskId: task.taskId,
          outputPath: resolvedOut,
          systemPhase: PtiloDownloadNotifyPhase.completed,
        );
      }
    } catch (e) {
      await refreshDownloadTasks();
      if (!silent) {
        _notifyDownloadStatus(
          '重试失败',
          '${task.title}：$e',
          tone: VenireTone.error,
          context: context != null && context.mounted ? context : null,
          taskId: task.taskId,
          outputPath: task.outputPath,
          systemPhase: PtiloDownloadNotifyPhase.failed,
        );
      }
    }
  }

  Future<void> retryAllFailedDownloads() async {
    final failed = downloadTasks
        .where((t) => t.status == 'failed' || t.status == 'cancelled')
        .toList(growable: false);
    if (failed.isEmpty) return;
    await _safeCall(() => client.retryAllFailedDownloadTasks());
    _notifyDownloadStatus(
      '正在重试失败任务',
      '共 ${failed.length} 项',
      emitSystemNotification: false,
    );
    await Future.wait([
      for (final task in failed)
        backgroundDownloads.schedule(
          'retry:${task.taskId}',
          () async {
            if (_disposed) return;
            await retryDownloadTask(task.taskId);
          },
          shouldRetry: (_) => false,
        ),
    ]);
  }

  Future<void> deleteDownloadTask(String taskId) async {
    if (await SharedDownloadSiteRegistry.instance.cancelTask(taskId)) {
      _notifyWorkspaceListeners();
      return;
    }
    backgroundDownloads.cancel(taskId);
    _cancelDownloadProgressNotify(taskId);
    await _safeCall(() => client.deleteDownloadTask(taskId));
    downloadTasks = downloadTasks
        .where((t) => t.taskId != taskId)
        .toList(growable: false);
    unawaited(refreshDownloadHistory());
    _notifyWorkspaceListeners();
  }

  Future<int> clearCompletedDownloads({
    String? sourceId,
    List<String>? taskIds,
  }) async {
    final removed =
        await _safeCall(
          () => client.clearCompletedDownloadTasks(
            sourceId: sourceId,
            taskIds: taskIds,
          ),
        ) ??
        0;
    await Future.wait([refreshDownloadTasks(), refreshDownloadHistory()]);
    if (removed > 0) {
      _notifyDownloadStatus(
        t.ptilo.download_center_cleared_notice_title,
        t.ptilo.download_center_cleared_notice_body(count: removed),
        emitSystemNotification: false,
      );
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
  /// 只有本地热度榜预设列表（`localRankingPresets`）保留 list（grid）布局，
  /// 其他目的地读到旧的 grid 一律回落为瀑布流。
  PtiloFeedLayoutMode layoutModeFor(String destination) {
    final stored =
        layoutModesByDestination[destination] ??
        (destination == 'following' ||
                destination == 'artist' ||
                destination == 'downloads'
            ? PtiloFeedLayoutMode.masonry
            : layoutMode);
    return destination == kPtiloPresetGalleryDestination
        ? stored
        : stored.normalized;
  }

  Future<void> setLayoutModeFor(
    String destination,
    PtiloFeedLayoutMode mode,
  ) async {
    // 只有本地热度榜预设列表允许 grid（list）布局。
    final effective = destination == kPtiloPresetGalleryDestination
        ? mode
        : mode.normalized;
    layoutModesByDestination[destination] = effective;
    if (destination == 'discover' || destination == 'recommend') {
      layoutMode = effective;
    }
    _notifyWorkspaceListeners();
    await _safeCall(
      () => client.setFeedLayoutModeRust(destination, effective.name),
    );
  }

  /// 按目的地返回时间线能力声明（与 Rust `timeline.capabilities` 保持一致）。
  VenireTimelineScopeCapabilities timelineCapabilitiesFor(String destination) {
    return switch (destination.trim()) {
      'following' => VenireTimelineScopeCapabilities.following,
      'artist' => VenireTimelineScopeCapabilities.artistProfile,
      'library' ||
      'bookmarks' ||
      'watchLater' => VenireTimelineScopeCapabilities.bookmarks,
      'search' => VenireTimelineScopeCapabilities.search,
      'ranking' => VenireTimelineScopeCapabilities.ranking,
      _ => const VenireTimelineScopeCapabilities(),
    };
  }

  /// 按目的地读取当前时间线配置（自动按能力裁剪不支持的维度）。
  VenireTimelineConfig timelineConfigFor(String destination) {
    final key = destination.trim();
    final stored =
        timelineConfigsByDestination[key] ?? VenireTimelineConfig.disabled;
    return stored.normalizeFor(timelineCapabilitiesFor(key));
  }

  /// 乐观更新并经由 Rust `timeline.set_config` 持久化时间线配置。
  Future<void> setTimelineConfigFor(
    String destination,
    VenireTimelineConfig config,
  ) async {
    final key = destination.trim();
    if (key.isEmpty) return;
    final normalized = config.normalizeFor(timelineCapabilitiesFor(key));
    timelineConfigsByDestination[key] = normalized;
    _notifyWorkspaceListeners();
    final res = await _safeCall(
      () => client.setTimelineConfigRust(
        destination: key,
        config: normalized.toJson(),
      ),
    );
    final persisted = res?['config'];
    if (persisted is Map && !_disposed) {
      final canonical = VenireTimelineConfig.fromJson(
        persisted.map((k, v) => MapEntry('$k', v)),
      ).normalizeFor(timelineCapabilitiesFor(key));
      if (canonical != timelineConfigsByDestination[key]) {
        timelineConfigsByDestination[key] = canonical;
        _notifyWorkspaceListeners();
      }
    }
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
    await reloadBookmarkStatesFromStore();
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
