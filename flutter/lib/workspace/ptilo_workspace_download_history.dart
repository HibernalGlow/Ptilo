part of 'ptilo_workspace_controller.dart';

extension PtiloWorkspaceDownloadHistory on PtiloWorkspaceController {
  Future<void> refreshDownloadHistory({
    String? sourceId,
    String? query,
    String? state,
    String? fileStatus,
    int limit = 200,
    int offset = 0,
  }) async {
    loadingDownloadHistory = true;
    _scheduleCoalescedNotify();
    try {
      final page = await _safeCall(
        () => client.listDownloadHistory(
          sourceId: sourceId,
          query: query,
          state: state,
          fileStatus: fileStatus,
          limit: limit,
          offset: offset,
        ),
      );
      if (page != null && !_disposed) {
        downloadHistory = page.items;
        downloadHistoryTotalCount = page.totalCount;
        downloadHistoryExistingCount = page.existingCount;
        downloadHistoryMissingCount = page.missingCount;
      }
    } finally {
      if (!_disposed) {
        loadingDownloadHistory = false;
        _notifyWorkspaceListeners();
      }
    }
  }

  List<PtiloDownloadHistoryItem> downloadHistoryForSite(
    PtiloActiveSiteContext site, {
    bool lockedToSite = true,
  }) {
    if (!lockedToSite || site.isMultiSource) return downloadHistory;
    return [
      for (final item in downloadHistory)
        if (site.matchesDownload(item.toTaskSummary())) item,
    ];
  }

  Future<bool> deleteDownloadHistoryItem(String taskId) async {
    final ok =
        await _safeCall(() => client.deleteDownloadHistoryEntry(taskId)) ??
        false;
    if (ok && !_disposed) {
      downloadHistory = downloadHistory
          .where((item) => item.taskId != taskId)
          .toList(growable: false);
      if (downloadHistoryTotalCount > 0) downloadHistoryTotalCount--;
      downloadHistoryExistingCount = downloadHistory
          .where((item) => item.fileExists)
          .length;
      downloadHistoryMissingCount = downloadHistory
          .where((item) => !item.fileExists)
          .length;
      _notifyWorkspaceListeners();
    }
    return ok;
  }

  Future<int> clearDownloadHistory({
    String? sourceId,
    List<String>? taskIds,
  }) async {
    final removed =
        await _safeCall(
          () => client.clearDownloadHistory(
            sourceId: sourceId,
            taskIds: taskIds,
          ),
        ) ??
        0;
    await refreshDownloadHistory();
    if (removed > 0) {
      _notifyDownloadStatus(
        t.ptilo.download_history_cleared_notice(count: removed),
        '',
        emitSystemNotification: false,
      );
    }
    return removed;
  }

  Map<String, String> _safePublicMediaHeadersForHistory(
    PtiloDownloadHistoryItem item,
  ) {
    final matchedArt = knownArtworksPool
        .where(
          (a) =>
              a.sourceId == item.sourceId &&
              (a.id == item.nativeId ||
                  (item.workId > 0 && a.numericId == item.workId)),
        )
        .firstOrNull;
    if (matchedArt != null && matchedArt.mediaHeaders.isNotEmpty) {
      return matchedArt.mediaHeaders;
    }
    if (matchedArt?.externalWork != null) {
      return publicMediaHeaders(matchedArt!.externalWork!);
    }
    if (item.sourceId.toLowerCase() == 'webpage') {
      return const <String, String>{};
    }
    final rawReferer = item.mediaReferer?.trim() ?? '';
    if (rawReferer.isEmpty) return const <String, String>{};
    final uri = Uri.tryParse(rawReferer);
    if (uri == null ||
        !const {'http', 'https'}.contains(uri.scheme) ||
        uri.host.isEmpty ||
        uri.userInfo.isNotEmpty) {
      return const <String, String>{};
    }
    return {'Referer': '${uri.origin}/'};
  }

  Future<void> redownloadTask(
    PtiloDownloadTaskSummary task, {
    BuildContext? context,
  }) {
    final existing = downloadHistory
        .where((item) => item.taskId == task.taskId)
        .firstOrNull;
    final item =
        existing ??
        PtiloDownloadHistoryItem(
          taskId: task.taskId,
          canonicalKey: task.taskId,
          sourceId: task.sourceId,
          sourceDisplayName: task.sourceDisplayName,
          nativeId: task.nativeId,
          workId: task.workId,
          title: task.title,
          mediaUrl: task.mediaUrl,
          destFilePath: task.outputPath,
          lastState: task.status.toUpperCase(),
          status: task.status,
          downloadedBytes: task.downloadedBytes,
          totalBytes: task.totalBytes,
          errorMessage: task.errorMessage,
          firstDownloadedAt: task.createdAt,
          lastDownloadedAt: task.updatedAt,
        );
    return redownloadFromHistory(item, context: context);
  }

  Future<void> redownloadFromHistory(
    PtiloDownloadHistoryItem item, {
    BuildContext? context,
  }) async {
    if (item.nativeId.startsWith('novel-merge:')) {
      _notifyDownloadStatus(
        t.ptilo.download_history_merged_local_only,
        item.title,
        tone: VenireTone.info,
        context: context != null && context.mounted ? context : null,
        emitSystemNotification: false,
      );
      return;
    }
    if (item.mediaUrl.trim().isEmpty &&
        item.sourceId != 'telegram' &&
        !(!item.isExternal &&
            (item.nativeId.startsWith('novel:') || item.workId > 0))) {
      final artwork = await resolveArtworkForDownloadTask(item.toTaskSummary());
      await enqueueDownload(
        artwork,
        context: context != null && context.mounted ? context : null,
      );
      await refreshDownloadHistory();
      return;
    }

    _upsertOptimisticTask(
      item.toTaskSummary().copyWith(
        status: 'downloading',
        progress: 0.1,
        clearError: true,
      ),
    );
    _notifyDownloadStatus(
      t.ptilo.download_history_redownload_started,
      item.title,
      context: context != null && context.mounted ? context : null,
      taskId: item.taskId,
      outputPath: item.destFilePath,
      systemPhase: PtiloDownloadNotifyPhase.progress,
    );

    await backgroundDownloads.schedule(
      'redownload:${item.taskId}',
      () async {
        if (_disposed) return;
        try {
          var resolvedOut = item.destFilePath;
          final isNovel = item.nativeId.startsWith('novel:');
          if (item.sourceId == 'telegram') {
            final target = _parseTelegramWorkTarget(item.nativeId);
            if (target == null) {
              throw const PtiloBridgeError(
                code: 'INVALID_TELEGRAM_TARGET',
                message: 'Invalid Telegram download target',
              );
            }
            final baseDir = await resolveDownloadDirectory();
            final res = await client.telegramDownloadMedia(
              target.chatId,
              target.messageId,
              title: item.title,
              rootDir: baseDir.isNotEmpty ? baseDir : null,
            );
            final out = ((res['destFilePath'] as String?) ?? '').trim();
            if (out.isNotEmpty) resolvedOut = out;
          } else if (!item.isExternal && (isNovel || item.workId > 0)) {
            final res = isNovel
                ? await client.downloadNovel(
                    int.parse(item.nativeId.substring('novel:'.length)),
                    title: item.title,
                  )
                : await client.downloadIllustration(
                    item.workId,
                    title: item.title,
                  );
            final out = ((res['outputPath'] as String?) ?? '').trim();
            if (out.isNotEmpty) resolvedOut = out;
          } else {
            final baseDir = await resolveDownloadDirectory();
            final pageSlotMatch = RegExp(r':(p\d+)$').firstMatch(item.taskId);
            final res = await client.enqueueAndExecuteExternalDownload(
              sourceId: item.sourceId,
              nativeId: item.nativeId.isNotEmpty
                  ? item.nativeId
                  : '${item.workId}',
              canonicalKeyOverride: item.taskId,
              slot: pageSlotMatch?.group(1),
              sourceDisplayName: item.sourceDisplayName.isNotEmpty
                  ? item.sourceDisplayName
                  : null,
              title: item.title,
              mediaUrl: item.mediaUrl,
              mediaHeaders: _safePublicMediaHeadersForHistory(item),
              rootDir: baseDir.isNotEmpty ? baseDir : null,
              destFilePath: null,
              videoAttachment: item.taskId.startsWith(
                '${item.sourceId}:${item.nativeId}:video-',
              ),
              fileAttachment: item.taskId.startsWith(
                '${item.sourceId}:${item.nativeId}:file-',
              ),
              forceRedownload: true,
            );
            final out = ((res['destFilePath'] as String?) ?? '').trim();
            if (out.isNotEmpty) resolvedOut = out;
          }
          await Future.wait([refreshDownloadTasks(), refreshDownloadHistory()]);
          _notifyDownloadStatus(
            t.ptilo.download_history_redownload_completed,
            item.title,
            tone: VenireTone.success,
            context: context != null && context.mounted ? context : null,
            taskId: item.taskId,
            outputPath: resolvedOut,
            systemPhase: PtiloDownloadNotifyPhase.completed,
          );
        } catch (e) {
          await Future.wait([refreshDownloadTasks(), refreshDownloadHistory()]);
          _notifyDownloadStatus(
            t.ptilo.download_history_redownload_failed,
            '${item.title}: $e',
            tone: VenireTone.error,
            context: context != null && context.mounted ? context : null,
            taskId: item.taskId,
            outputPath: item.destFilePath,
            systemPhase: PtiloDownloadNotifyPhase.failed,
          );
        }
      },
      shouldRetry: (_) => false,
    );
  }
}
