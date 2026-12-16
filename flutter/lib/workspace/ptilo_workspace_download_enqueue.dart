part of 'ptilo_workspace_controller.dart';

extension PtiloWorkspaceDownloadEnqueue on PtiloWorkspaceController {
  Future<void> downloadSiteFile(
    MediaWork work,
    CreatorPostAttachment file,
  ) async {
    if (file.previewOnly ||
        !work.attachments.contains(file) ||
        !sourceRegistry.credentialsFor(work.sourceId).enabled) {
      throw StateError('Attachment unavailable');
    }
    final dir = await resolveDownloadDirectory();
    await client.enqueueAndExecuteExternalDownload(
      sourceId: work.sourceId,
      nativeId: work.id,
      title: file.name,
      mediaUrl: file.url,
      mediaHeaders: publicMediaHeaders(work),
      fileAttachment: file.kind != 'video',
      videoAttachment: file.kind == 'video',
      rootDir: dir.isEmpty ? null : dir,
    );
    if (!_disposed) await refreshDownloadTasks();
  }

  Future<void> enqueueDownload(
    PtiloArtworkItem art, {
    BuildContext? context,
  }) async {
    final canonicalKey = '${art.sourceId}:${art.id}';
    final existingActive = downloadTasks.any(
      (t) =>
          t.taskId == canonicalKey &&
          (t.status == 'downloading' || t.status == 'queued'),
    );
    if (existingActive) {
      _notifyDownloadStatus(
        '已在下载队列中',
        art.title,
        context: context,
        emitSystemNotification: false,
      );
      return;
    }

    final isTelegram = art.sourceId == 'telegram';
    ({int chatId, int messageId})? telegramTarget;
    if (isTelegram) {
      telegramTarget = _parseTelegramWorkTarget(art.id);
      if (telegramTarget == null) {
        if (!_disposed) {
          lastBackendError = 'INVALID_TELEGRAM_TARGET';
          final strings = context != null && context.mounted
              ? siteStrings(context)
              : siteStringsForLanguage(
                  LocaleSettings.currentLocale.languageCode,
                );
          _notifyDownloadStatus(
            strings.missingOriginal,
            art.title,
            tone: VenireTone.error,
            context: context != null && context.mounted ? context : null,
          );
        }
        return;
      }
    }

    MediaWork? original;
    if (!sourceCapabilities.isPixivBacked(art.sourceId) && !isTelegram) {
      try {
        original = await resolveSiteOriginal(art);
        if (_disposed) return;
        art = externalWorkToArtworkItem(original);
      } catch (_) {
        if (!_disposed) {
          lastBackendError = 'NO_MEDIA_URL';
          final strings = context != null && context.mounted
              ? siteStrings(context)
              : siteStringsForLanguage(
                  LocaleSettings.currentLocale.languageCode,
                );
          _notifyDownloadStatus(
            strings.missingOriginal,
            art.title,
            tone: VenireTone.error,
            context: context != null && context.mounted ? context : null,
          );
        }
        return;
      }
    }
    unawaited(
      _safeCall(
        () => client.saveSharedWorkMetadata(
          source: art.sourceId,
          workId: art.id,
          metadata: _artworkToSharedMetadataJson(art),
        ),
      ),
    );

    final baseDir = await resolveDownloadDirectory();
    final relDir = _resolveRelativeDownloadDir(art);
    final displayTitle = art.title.trim().isNotEmpty
        ? art.title.trim()
        : '作品 #${art.id}';
    final plannedPath = baseDir.isNotEmpty
        ? '$baseDir/$relDir'
        : resolveDownloadOutputPath(art, pageIndex: 0);
    final nowMs = DateTime.now().millisecondsSinceEpoch;
    final mediaUrl =
        original?.originalUrl ??
        (art.resolvedMediaUrls.isNotEmpty
            ? art.resolvedMediaUrls.first
            : art.previewUrl);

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
            : (isTelegram ? 'Telegram' : art.sourceId),
        nativeId: art.id,
        mediaUrl: mediaUrl,
        createdAt: nowMs,
        updatedAt: nowMs,
      ),
    );
    _notifyDownloadStatus(
      '开始下载',
      displayTitle,
      context: context != null && context.mounted ? context : null,
      taskId: canonicalKey,
      outputPath: plannedPath,
      systemPhase: PtiloDownloadNotifyPhase.progress,
    );

    // Rust owns the external-media queue in this database. Mirroring the same
    // task through the shared host queue races booru_download.enqueue and can
    // seed it with plannedPath, which is a directory rather than a file path.
    if (stateStore.revision > 0 &&
        sourceCapabilities.isPixivBacked(art.sourceId)) {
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
      if (telegramTarget != null) {
        final tgResult = await client.telegramDownloadMedia(
          telegramTarget.chatId,
          telegramTarget.messageId,
          title: displayTitle,
          rootDir: baseDir.isNotEmpty ? baseDir : null,
        );
        if (_disposed) return;
        await refreshDownloadTasks();
        final resolvedOut =
            ((tgResult['destFilePath'] as String?) ?? '').trim().isNotEmpty
            ? (tgResult['destFilePath'] as String).trim()
            : plannedPath;
        _notifyDownloadStatus(
          '下载完成',
          '$displayTitle · 已保存至 .freya 下载目录',
          tone: VenireTone.success,
          context: context != null && context.mounted ? context : null,
          taskId: canonicalKey,
          outputPath: resolvedOut,
          systemPhase: PtiloDownloadNotifyPhase.completed,
        );
        return;
      }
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
        final resolvedOut =
            ((result['outputPath'] as String?) ?? '').trim().isNotEmpty
            ? (result['outputPath'] as String).trim()
            : (files.isNotEmpty && files.first is String
                  ? (files.first as String)
                  : plannedPath);
        final countLabel = files.length > 1 ? '（共 ${files.length} 页）' : '';
        _notifyDownloadStatus(
          '下载完成',
          '$displayTitle$countLabel · 已保存至 .freya 下载目录',
          tone: VenireTone.success,
          context: context != null && context.mounted ? context : null,
          taskId: canonicalKey,
          outputPath: resolvedOut,
          systemPhase: PtiloDownloadNotifyPhase.completed,
        );
        return;
      }

      if (mediaUrl.trim().isEmpty) {
        throw const PtiloBridgeError(
          code: 'NO_MEDIA_URL',
          message: '未找到可下载的原图地址',
        );
      }
      final effectiveHeaders = PtiloAsyncImage.effectiveNetworkHeadersFor(
        mediaUrl,
        headers: original == null ? null : publicMediaHeaders(original),
      );
      final cacheKey = PtiloImageCacheCoordinator.externalKey(
        mediaUrl,
        effectiveHeaders,
      );
      final cachedPath = await PtiloImageCacheCoordinator.instance.existingPath(
        cacheKey,
      );
      final extResult = await client.enqueueAndExecuteExternalDownload(
        sourceId: art.sourceId,
        nativeId: art.id,
        title: displayTitle,
        mediaUrl: mediaUrl,
        mediaHeaders: original == null
            ? const {}
            : publicMediaHeaders(original),
        existingCachePath: cachedPath,
        rootDir: baseDir.isNotEmpty ? baseDir : null,
      );
      if (_disposed) return;
      await refreshDownloadTasks();
      final resolvedOut =
          ((extResult['destFilePath'] as String?) ?? '').trim().isNotEmpty
          ? (extResult['destFilePath'] as String).trim()
          : plannedPath;
      _notifyDownloadStatus(
        '下载完成',
        '$displayTitle · 已保存至 .freya 下载目录',
        tone: VenireTone.success,
        context: context != null && context.mounted ? context : null,
        taskId: canonicalKey,
        outputPath: resolvedOut,
        systemPhase: PtiloDownloadNotifyPhase.completed,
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
      _notifyDownloadStatus(
        '下载失败',
        '$displayTitle：$e',
        tone: VenireTone.error,
        context: context != null && context.mounted ? context : null,
        taskId: canonicalKey,
        outputPath: plannedPath,
        systemPhase: PtiloDownloadNotifyPhase.failed,
      );
    }
  }
}

({int chatId, int messageId})? _parseTelegramWorkTarget(String rawId) {
  final parts = rawId.trim().split(':');
  if (parts.length != 2) return null;
  final chatId = int.tryParse(parts[0]);
  final messageId = int.tryParse(parts[1]);
  if (chatId == null || chatId == 0 || messageId == null || messageId <= 0) {
    return null;
  }
  return (chatId: chatId, messageId: messageId);
}
