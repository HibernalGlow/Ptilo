part of 'ptilo_workspace_controller.dart';

extension PtiloWorkspaceDownloadEnqueue on PtiloWorkspaceController {
  void attachReactionBatchAddHook(
    Future<void> Function(PtiloArtworkItem art, List<String> emojiIds) hook,
  ) => workspace._reactionBatchAddHook = hook;

  void detachReactionBatchAddHook(
    Future<void> Function(PtiloArtworkItem art, List<String> emojiIds) hook,
  ) {
    if (workspace._reactionBatchAddHook == hook) {
      workspace._reactionBatchAddHook = null;
    }
  }

  void updateDownloadAutomation(PtiloDownloadAutomationConfig next) {
    if (downloadAutomation == next) return;
    downloadAutomation = next;
    backgroundDownloads.maxConcurrent = next.effectiveMaxConcurrent;
    backgroundDownloads.maxRetries = next.effectiveMaxRetries;
    _scheduleCoalescedNotify();
  }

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
    await backgroundDownloads.schedule(
      '${work.sourceId}:${work.id}:file:${file.name}',
      () => client.enqueueAndExecuteExternalDownload(
        sourceId: work.sourceId,
        nativeId: work.id,
        title: file.name,
        mediaUrl: file.url,
        mediaHeaders: publicMediaHeaders(work),
        fileAttachment: file.kind != 'video',
        videoAttachment: file.kind == 'video',
        rootDir: dir.isEmpty ? null : dir,
      ),
      shouldRetry: _isRetryableDownloadError,
    );
    if (!_disposed) await refreshDownloadTasks();
  }

  Future<void> enqueueSaveWhileReading(PtiloArtworkItem art) async {
    if (_disposed || !isSaveWhileReadingEnabled(art.sourceId)) return;
    if (art.sourceId == 'webpage') return;
    final canonicalKey = '${art.sourceId}:${art.id}';
    if (!_saveWhileReadingInFlight.add(canonicalKey)) return;
    try {
      if (backgroundDownloads.isTracked(canonicalKey)) return;
      final matching = downloadTasks.where(
        (t) =>
            t.taskId == canonicalKey || t.taskId.startsWith('$canonicalKey:'),
      );
      if (matching.any(
        (t) => t.status == 'downloading' || t.status == 'queued',
      )) {
        return;
      }
      final completed = matching
          .where((t) => t.status == 'completed')
          .toList(growable: false);
      if (completed.isNotEmpty) {
        var allPresent = true;
        for (final task in completed) {
          final p = task.outputPath.trim();
          if (p.isEmpty || !await File(p).exists()) {
            allPresent = false;
            break;
          }
        }
        if (allPresent) return;
      }
      await enqueueDownload(art, silent: true, isSaveWhileReading: true);
    } finally {
      _saveWhileReadingInFlight.remove(canonicalKey);
    }
  }

  Future<void> resumeInterruptedDownloads({String? onlySourceId}) async {
    if (_disposed) return;
    final normalizedSource = onlySourceId?.trim().toLowerCase();
    final pending = downloadTasks
        .where((t) {
          if (t.status != 'downloading' && t.status != 'queued') return false;
          if (normalizedSource != null &&
              normalizedSource.isNotEmpty &&
              t.sourceId.trim().toLowerCase() != normalizedSource) {
            return false;
          }
          return true;
        })
        .toList(growable: false);
    if (pending.isEmpty) return;
    await Future.wait([
      for (final task in pending)
        backgroundDownloads.schedule(
          'resume:${task.taskId}',
          () async {
            if (_disposed) return;
            await retryDownloadTask(task.taskId, silent: true);
          },
          shouldRetry: (_) => false,
        ),
    ]);
  }

  Future<void> _runPostDownloadAutomation(
    PtiloArtworkItem art, {
    required bool isSaveWhileReading,
  }) async {
    if (_disposed) return;
    final cfg = downloadAutomation;
    if (!cfg.hasAnyPostAction) return;
    if (isSaveWhileReading && !cfg.applyOnSaveWhileReading) return;

    if (cfg.autoBookmark && !bookmarkedIds.contains(art.id)) {
      await _safeCall(() => toggleBookmark(art, allowAutoDownload: false));
    }
    if (_disposed) return;

    if (cfg.autoReact && cfg.autoReactEmojiIds.isNotEmpty) {
      final emojiIds = cfg.autoReactEmojiIds;
      final hook = workspace._reactionBatchAddHook;
      if (hook != null) {
        await _safeCall(() => hook(art, emojiIds));
      } else {
        await _safeCall(() async {
          final canonicalKey = '${art.sourceId}:${art.id}';
          final res = await client.batchApplyReactions(
            subject: PtiloReactionSubject.artwork,
            subjectKeys: [canonicalKey],
            addEmojiIds: emojiIds,
            accountId: activeAccountId,
          );
          if (!_disposed &&
              (res.updatedCount > 0 || res.items.any((e) => e.isKept))) {
            syncArtworkKeptFromReaction(art, kept: true);
          }
        });
      }
    }
    if (_disposed) return;

    if (cfg.autoKeep && !isArtworkKept(art)) {
      await _safeCall(() => toggleKeep(art));
    }
    if (_disposed) return;

    if (cfg.autoWatchLater &&
        art.numericId > 0 &&
        !watchLaterItems.any((e) => e.workId == art.numericId)) {
      await _safeCall(() => toggleWatchLater(art));
    }
  }

  Future<void> enqueueDownload(
    PtiloArtworkItem art, {
    BuildContext? context,
    bool silent = false,
    bool isSaveWhileReading = false,
  }) async {
    final effectiveSilent = silent || downloadAutomation.silentBackground;
    final canonicalKey = '${art.sourceId}:${art.id}';
    final existingActive =
        backgroundDownloads.isTracked(canonicalKey) ||
        downloadTasks.any(
          (t) =>
              (t.taskId == canonicalKey ||
                  t.taskId.startsWith('$canonicalKey:')) &&
              (t.status == 'downloading' || t.status == 'queued'),
        );
    if (existingActive) {
      if (!effectiveSilent) {
        _notifyDownloadStatus(
          '已在下载队列中',
          art.title,
          context: context,
          emitSystemNotification: false,
        );
      }
      return;
    }

    final isTelegram = art.sourceId == 'telegram';
    final isX = art.sourceId == 'x';
    ({int chatId, int messageId})? telegramTarget;
    if (isTelegram) {
      telegramTarget = _parseTelegramWorkTarget(art.id);
      if (telegramTarget == null) {
        if (!_disposed) {
          lastBackendError = 'INVALID_TELEGRAM_TARGET';
          if (!effectiveSilent) {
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
        }
        return;
      }
    }

    final displayTitle = art.title.trim().isNotEmpty
        ? art.title.trim()
        : '作品 #${art.id}';
    final nowMs = DateTime.now().millisecondsSinceEpoch;
    final willQueue =
        backgroundDownloads.activeCount >= backgroundDownloads.maxConcurrent;
    final initialStatus = willQueue ? 'queued' : 'downloading';
    final initialMediaUrl = art.resolvedMediaUrls.isNotEmpty
        ? art.resolvedMediaUrls.first
        : art.previewUrl;
    final initialPlannedPath = defaultDownloadDir.isNotEmpty
        ? '$defaultDownloadDir/${_resolveRelativeDownloadDir(art)}'
        : resolveDownloadOutputPath(art, pageIndex: 0);

    _upsertOptimisticTask(
      PtiloDownloadTaskSummary(
        taskId: canonicalKey,
        title: displayTitle,
        workId: art.numericId,
        status: initialStatus,
        outputPath: initialPlannedPath,
        progress: willQueue ? 0.0 : 0.08,
        sourceId: art.sourceId,
        sourceDisplayName: sourceCapabilities.isPixivBacked(art.sourceId)
            ? 'Pixiv'
            : (isTelegram ? 'Telegram' : (isX ? 'X' : art.sourceId)),
        nativeId: art.id,
        mediaUrl: initialMediaUrl,
        createdAt: nowMs,
        updatedAt: nowMs,
      ),
    );

    if (downloadAutomation.trigger ==
        PtiloDownloadPostActionTrigger.onEnqueue) {
      unawaited(
        _runPostDownloadAutomation(
          art,
          isSaveWhileReading: isSaveWhileReading,
        ),
      );
    }

    if (!effectiveSilent) {
      _notifyDownloadStatus(
        willQueue ? '已加入后台队列' : '开始下载',
        displayTitle,
        context: context != null && context.mounted ? context : null,
        taskId: canonicalKey,
        outputPath: initialPlannedPath,
        systemPhase: PtiloDownloadNotifyPhase.progress,
      );
    }

    var resolvedArt = art;
    String plannedPath = initialPlannedPath;
    String mediaUrl = initialMediaUrl;

    try {
      await backgroundDownloads.schedule(
        canonicalKey,
        () async {
          if (_disposed) return;
          MediaWork? original;
          if (!sourceCapabilities.isPixivBacked(resolvedArt.sourceId) &&
              !isTelegram &&
              !isX) {
            try {
              original = await resolveSiteOriginal(resolvedArt);
              if (_disposed) return;
              resolvedArt = externalWorkToArtworkItem(original);
            } catch (_) {
              throw const PtiloBridgeError(
                code: 'NO_MEDIA_URL',
                message: '未找到可下载的原图地址',
              );
            }
          }

          unawaited(
            _safeCall(
              () => client.saveSharedWorkMetadata(
                source: resolvedArt.sourceId,
                workId: resolvedArt.id,
                metadata: _artworkToSharedMetadataJson(resolvedArt),
              ),
            ),
          );

          final baseDir = await resolveDownloadDirectory();
          final relDir = _resolveRelativeDownloadDir(resolvedArt);
          plannedPath = baseDir.isNotEmpty
              ? '$baseDir/$relDir'
              : resolveDownloadOutputPath(resolvedArt, pageIndex: 0);
          mediaUrl =
              original?.originalUrl ??
              (resolvedArt.resolvedMediaUrls.isNotEmpty
                  ? resolvedArt.resolvedMediaUrls.first
                  : resolvedArt.previewUrl);

          // Rust owns the external-media queue in this database. Mirroring the
          // same task through the shared host queue races booru_download.enqueue
          // and can seed it with plannedPath, which is a directory rather than
          // a file path.
          if (stateStore.revision > 0 &&
              sourceCapabilities.isPixivBacked(resolvedArt.sourceId)) {
            unawaited(
              _safeCall(
                () => stateStore.enqueueDownload(
                  taskId: canonicalKey,
                  source: mediaUrl.isNotEmpty ? mediaUrl : resolvedArt.sourceId,
                  title: displayTitle,
                  targetPath: plannedPath,
                ),
              ),
            );
          }

          String resolvedOut = plannedPath;
          String countLabel = '';

          if (telegramTarget != null) {
            final tgResult = await client.telegramDownloadMedia(
              telegramTarget.chatId,
              telegramTarget.messageId,
              title: displayTitle,
              rootDir: baseDir.isNotEmpty ? baseDir : null,
            );
            if (_disposed) return;
            final out = ((tgResult['destFilePath'] as String?) ?? '').trim();
            if (out.isNotEmpty) resolvedOut = out;
          } else if (isX) {
            final videos = resolvedArt.videoUrls
                .map((u) => u.trim())
                .where((u) => u.isNotEmpty)
                .toList(growable: false);
            final videoSet = videos.toSet();
            final photos = <String>[
              for (final u in resolvedArt.resolvedMediaUrls)
                if (u.trim().isNotEmpty && !videoSet.contains(u.trim()))
                  u.trim(),
            ];
            if (photos.isEmpty && videos.isEmpty) {
              throw const PtiloBridgeError(
                code: 'NO_MEDIA_URL',
                message: '未找到可下载的 X 媒体地址',
              );
            }
            final totalCount = photos.length + videos.length;
            for (var i = 0; i < photos.length; i++) {
              final url = photos[i];
              final effectiveHeaders = PtiloAsyncImage.effectiveNetworkHeadersFor(
                url,
                headers: resolvedArt.mediaHeaders.isEmpty
                    ? null
                    : resolvedArt.mediaHeaders,
              );
              final cacheKey = PtiloImageCacheCoordinator.externalKey(
                url,
                effectiveHeaders,
              );
              final cachedPath = await PtiloImageCacheCoordinator.instance
                  .existingPath(cacheKey);
              final pageExt = _inferMediaExtension(url, fallback: 'jpg');
              final pageDest = baseDir.isNotEmpty && i > 0
                  ? '$baseDir/x/${resolvedArt.id}_p$i.$pageExt'
                  : null;
              final pageTitle = photos.length > 1
                  ? '$displayTitle (${i + 1}/${photos.length})'
                  : displayTitle;
              final extResult = await client.enqueueAndExecuteExternalDownload(
                sourceId: 'x',
                nativeId: resolvedArt.id,
                canonicalKeyOverride:
                    i == 0 ? canonicalKey : '$canonicalKey:p$i',
                slot: 'p$i',
                sourceDisplayName: 'X',
                title: pageTitle,
                mediaUrl: url,
                existingCachePath: cachedPath,
                rootDir: baseDir.isNotEmpty ? baseDir : null,
                destFilePath: pageDest,
              );
              final out = ((extResult['destFilePath'] as String?) ?? '').trim();
              if (i == 0 && out.isNotEmpty) resolvedOut = out;
            }
            for (final videoUrl in videos) {
              final extResult = await client.enqueueAndExecuteExternalDownload(
                sourceId: 'x',
                nativeId: resolvedArt.id,
                sourceDisplayName: 'X',
                title: displayTitle,
                mediaUrl: videoUrl,
                videoAttachment: true,
                rootDir: baseDir.isNotEmpty ? baseDir : null,
              );
              final out = ((extResult['destFilePath'] as String?) ?? '').trim();
              if (photos.isEmpty && out.isNotEmpty) resolvedOut = out;
            }
            if (_disposed) return;
            if (totalCount > 1) countLabel = '（共 $totalCount 项）';
          } else if (sourceCapabilities.isPixivBacked(resolvedArt.sourceId) &&
              resolvedArt.numericId > 0) {
            final result = resolvedArt.mediaType == PtiloMediaLens.novel
                ? await client.downloadNovel(
                    resolvedArt.numericId,
                    relativePath: relDir,
                    title: displayTitle,
                    authorName: resolvedArt.artistName,
                    tags: resolvedArt.tags,
                  )
                : await client.downloadIllustration(
                    resolvedArt.numericId,
                    relativePath: relDir,
                    title: displayTitle,
                  );
            if (_disposed) return;
            final files = (result['files'] as List<Object?>?) ?? const [];
            final out = ((result['outputPath'] as String?) ?? '').trim();
            if (out.isNotEmpty) {
              resolvedOut = out;
            } else if (files.isNotEmpty && files.first is String) {
              resolvedOut = files.first as String;
            }
            if (files.length > 1) countLabel = '（共 ${files.length} 页）';
          } else {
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
            final cachedPath = await PtiloImageCacheCoordinator.instance
                .existingPath(cacheKey);
            final extResult = await client.enqueueAndExecuteExternalDownload(
              sourceId: resolvedArt.sourceId,
              nativeId: resolvedArt.id,
              title: displayTitle,
              mediaUrl: mediaUrl,
              mediaHeaders: original == null
                  ? const {}
                  : publicMediaHeaders(original),
              existingCachePath: cachedPath,
              rootDir: baseDir.isNotEmpty ? baseDir : null,
            );
            if (_disposed) return;
            final out = ((extResult['destFilePath'] as String?) ?? '').trim();
            if (out.isNotEmpty) resolvedOut = out;
          }

          await refreshDownloadTasks();
          if (downloadAutomation.trigger ==
              PtiloDownloadPostActionTrigger.onComplete) {
            await _runPostDownloadAutomation(
              resolvedArt,
              isSaveWhileReading: isSaveWhileReading,
            );
          }
          if (!effectiveSilent && !_disposed) {
            _notifyDownloadStatus(
              '下载完成',
              '$displayTitle$countLabel · 已保存至 .freya 下载目录',
              tone: VenireTone.success,
              context: context != null && context.mounted ? context : null,
              taskId: canonicalKey,
              outputPath: resolvedOut,
              systemPhase: PtiloDownloadNotifyPhase.completed,
            );
          }
        },
        onStart: () {
          if (_disposed) return;
          final current = downloadTasks
              .where((t) => t.taskId == canonicalKey)
              .firstOrNull;
          if (current != null && current.status == 'queued') {
            _upsertOptimisticTask(
              current.copyWith(status: 'downloading', progress: 0.08),
            );
          }
        },
        shouldRetry: _isRetryableDownloadError,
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
            workId: resolvedArt.numericId,
            status: 'failed',
            outputPath: plannedPath,
            progress: 0.0,
            sourceId: resolvedArt.sourceId,
            nativeId: resolvedArt.id,
            mediaUrl: mediaUrl,
            errorMessage: '$e',
            createdAt: nowMs,
            updatedAt: DateTime.now().millisecondsSinceEpoch,
          ),
        );
      }
      if (!effectiveSilent) {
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
}

bool _isRetryableDownloadError(Object error) {
  if (error is PtiloBridgeError) {
    const nonRetryable = {
      'NO_MEDIA_URL',
      'INVALID_TELEGRAM_TARGET',
      'UNAUTHORIZED',
      'FORBIDDEN',
      'NOT_FOUND',
    };
    if (nonRetryable.contains(error.code)) return false;
  }
  return true;
}

String _inferMediaExtension(String mediaUrl, {String fallback = 'jpg'}) {
  final uri = Uri.tryParse(mediaUrl);
  final fmt = uri?.queryParameters['format']?.trim().toLowerCase() ?? '';
  if (fmt.isNotEmpty && RegExp(r'^[a-z0-9]{2,5}$').hasMatch(fmt)) return fmt;
  final seg = uri?.pathSegments.isNotEmpty == true
      ? uri!.pathSegments.last
      : '';
  final dot = seg.lastIndexOf('.');
  if (dot > 0 && dot + 1 < seg.length) {
    final ext = seg.substring(dot + 1).toLowerCase();
    if (RegExp(r'^[a-z0-9]{2,5}$').hasMatch(ext)) return ext;
  }
  return fallback;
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
