part of 'ptilo_external_sources_mixin.dart';

extension _PtiloExternalDetailLoads on PtiloExternalSourcesMixin {
  Future<void> _loadExternalExtras(
    PtiloArtworkItem art,
    VenireRequestScope? scope,
  ) async {
    if (art.sourceId == 'webpage') return;
    final epoch = _sourceEpoch;
    Future<T> read<T>(Future<T> Function() fetch, {bool focused = false}) =>
        VenireRequestScheduler.shared.run(
          () {
            if (epoch != _sourceEpoch) throw const VenireRequestCancelled();
            return fetch();
          },
          priority: focused
              ? VenireRequestPriority.focused
              : VenireRequestPriority.high,
          scope: scope,
        );
    final source = sourceRegistry.byId(art.sourceId);
    String captionText = art.caption;
    String? sourceUrl;

    final engine = PtiloExternalSourcesMixin.resolveRustEngineForSource(
      art.sourceId,
    );
    final creds = sourceRegistry.credentialsFor(art.sourceId);
    final baseUrl = creds.customBaseUrl.trim().isNotEmpty
        ? creds.customBaseUrl.trim()
        : source?.descriptor.baseUrl;
    Future<Map<String, Object?>?> plugin(String method) =>
        PtiloQjsSiteBridge.invokeCapability(
          sourceId: art.sourceId,
          credentials: creds,
          baseUrl: baseUrl,
          method: method,
          arguments: {'postId': art.id},
        );
    var loadedDetail = false;

    if (isLiveBackend && engine != null) {
      try {
        final result = await read(
          () => ptiloFetchRustExternalDetail(
            client: client,
            engine: engine,
            artwork: art,
            credentials: creds,
            baseUrl: baseUrl,
          ),
          focused: true,
        );
        if (result != null) {
          if (epoch != _sourceEpoch) return;
          _rememberWork(art, result.payload);
          captionText = result.detail.caption;
          sourceUrl = result.sourceUrl;
          _externalDetailMedia[(art.sourceId, art.id)] = result.media;
          detailCache[art.detailCacheKey] = result.detail;
          loadedDetail = true;
          _notifyExternalChange();
        }
      } catch (_) {
        // The search item remains usable if the post was removed or the host is unavailable.
      }
    }
    if (!loadedDetail && source != null) {
      try {
        final detailed = await read(
          () => source.fetchWorkDetail(art.id),
          focused: true,
        );
        if (epoch != _sourceEpoch) return;
        List<SourceWorkComment> comments = detailed?.comments ?? const [];
        if (detailed != null) {
          _resolvedWorks[(art.sourceId, art.id)] = detailed;
          captionText = detailed.description.isNotEmpty
              ? detailed.description
              : captionText;
          sourceUrl = detailed.sourceUrl;
          final resolvedPages = detailed.resolvedPageUrls.isNotEmpty
              ? detailed.resolvedPageUrls
              : art.resolvedMediaUrls;
          final media = PtiloExternalDetailMedia.fromWork(
            detailed,
            resolvedPages,
          );
          _externalDetailMedia[(art.sourceId, art.id)] = media;
          detailCache[art.detailCacheKey] = PtiloIllustDetail(
            summary: PtiloIllustSummary(
              id: art.numericId,
              title: detailed.title,
              authorId: art.numericArtistId,
              authorName: detailed.artistName,
              width: art.width,
              height: art.height,
              pageCount: resolvedPages.isNotEmpty
                  ? resolvedPages.length
                  : detailed.pageCount,
              totalBookmarks: detailed.bookmarkCount,
              tags: detailed.tags,
              previewUrl: detailed.previewUrl.isNotEmpty
                  ? detailed.previewUrl
                  : art.previewUrl,
              pageUrls: resolvedPages,
              authorAvatarUrl: detailed.artistAvatarUrl.isNotEmpty
                  ? detailed.artistAvatarUrl
                  : art.authorAvatarUrl,
              createDate: detailed.publishedAt?.toIso8601String() ?? '',
            ),
            caption: detailed.description,
            pageUrls: media.imagePages,
          );
          _notifyExternalChange();
        }
        if (comments.isEmpty && source is WorkCommentProvider) {
          comments = await read(
            () => (source as WorkCommentProvider).fetchWorkComments(
              art.id,
              credentials: creds,
            ),
          );
          if (epoch != _sourceEpoch) return;
        }
        if (comments.isNotEmpty) {
          commentsCache[art.detailCacheKey] = [
            for (var i = 0; i < comments.length; i++)
              PtiloIllustComment(
                id: int.tryParse(comments[i].id) ?? (i + 1),
                comment: comments[i].body,
                date: comments[i].publishedAt?.toIso8601String() ?? '',
                userId: 0,
                userName: comments[i].authorName,
              ),
          ];
        }
      } catch (_) {}
    }

    if (epoch != _sourceEpoch || scope?.isDisposed == true) return;
    // Wave 3: 并发拉取 Rust 翻译注释、相似/关联作品、全引擎评论、画师说明、DText 与云盘外链
    if (isLiveBackend && engine != null) {
      Future<Map<String, Object?>?> safeMap(
        Future<Map<String, Object?>> Function() fn,
      ) async {
        try {
          return await read(fn);
        } catch (_) {
          return null;
        }
      }

      final resolvedWork =
          _resolvedWorks[(art.sourceId, art.id)] ?? art.externalWork;
      final tagsToQuery = <String>{
        ...art.tags,
        if (resolvedWork != null) ...resolvedWork.tags,
        if (resolvedWork != null)
          ...resolvedWork.tagGroups.values.expand((v) => v),
      }.where((t) => t.trim().isNotEmpty).toList(growable: false);
      final isPawchive = engine == 'pawchive' || engine == 'creatorArchive';
      final pawService = resolvedWork?.creatorService?.name ?? '';
      final pawArtistId = resolvedWork?.artistId.trim() ?? art.artistId.trim();

      final results = await Future.wait([
        safeMap(
          () => client.fetchExternalPostNotesRust(
            engine: engine,
            sourceId: art.sourceId,
            baseUrl: baseUrl,
            postId: art.id,
            apiKey: creds.apiKey,
            login: creds.username,
            cookie: creds.cookie,
          ),
        ),
        safeMap(
          () async =>
              await plugin('getRelated') ??
              await client.fetchExternalRelatedPostsRust(
                engine: engine,
                sourceId: art.sourceId,
                baseUrl: baseUrl,
                postId: art.id,
                tags: art.tags.take(3).toList(growable: false),
                limit: 12,
                apiKey: creds.apiKey,
                userId: creds.userId,
                login: creds.username,
                cookie: creds.cookie,
              ),
        ),
        if ((commentsCache[art.detailCacheKey] ?? const []).isEmpty)
          safeMap(
            () async =>
                await plugin('getComments') ??
                await client.fetchExternalPostCommentsRust(
                  engine: engine,
                  sourceId: art.sourceId,
                  baseUrl: baseUrl,
                  postId: art.id,
                ),
          )
        else
          Future<Map<String, Object?>?>.value(null),
        safeMap(
          () => client.fetchExternalArtistCommentaryRust(
            engine: engine,
            sourceId: art.sourceId,
            baseUrl: baseUrl,
            postId: art.id,
            apiKey: creds.apiKey,
            login: creds.username,
            cookie: creds.cookie,
          ),
        ),
        if (captionText.trim().isNotEmpty ||
            (sourceUrl != null && sourceUrl.isNotEmpty))
          safeMap(
            () => client.extractCloudLinksRust(
              content: captionText,
              source: sourceUrl,
            ),
          )
        else
          Future<Map<String, Object?>?>.value(null),
        if (captionText.trim().isNotEmpty)
          safeMap(
            () => client.parseDtextRust(text: captionText, baseUrl: baseUrl),
          )
        else
          Future<Map<String, Object?>?>.value(null),
        if (isPawchive && pawService.isNotEmpty && pawArtistId.isNotEmpty)
          safeMap(
            () => client.fetchPawchiveCreatorTagsRust(
              engine: engine,
              sourceId: art.sourceId,
              baseUrl: baseUrl,
              service: pawService,
              artistId: pawArtistId,
            ),
          )
        else if (!isPawchive && tagsToQuery.isNotEmpty)
          safeMap(
            () => client.fetchExternalTagsMetadataRust(
              engine: engine,
              sourceId: art.sourceId,
              baseUrl: baseUrl,
              tags: tagsToQuery,
              apiKey: creds.apiKey,
              userId: creds.userId,
              login: creds.username,
              cookie: creds.cookie,
            ),
          )
        else
          Future<Map<String, Object?>?>.value(null),
      ]);

      if (epoch != _sourceEpoch) return;
      final notesMap = results[0];
      final notes = <PtiloExternalPostNote>[
        if (notesMap?['items'] is List)
          for (final n in notesMap!['items'] as List)
            if (n is Map)
              PtiloExternalPostNote.fromJson(n.cast<String, Object?>()),
      ];

      final relatedMap = results[1];
      if (relatedMap?['items'] is List) {
        final works = mapPtiloRustExternalItems(
          sourceRegistry,
          relatedMap!['items'],
          fallbackSourceId: art.sourceId,
          fallbackDisplayName: source?.descriptor.displayName ?? art.sourceId,
        );
        if (works.isNotEmpty) {
          relatedCache[art.detailCacheKey] = [
            for (final w in works) externalWorkToArtworkItem(w),
          ];
        }
      }

      final commentsMap = results[2];
      if (commentsMap?['items'] is List) {
        final rawComments = commentsMap!['items'] as List;
        if (rawComments.isNotEmpty) {
          commentsCache[art.detailCacheKey] = [
            for (var i = 0; i < rawComments.length; i++)
              if (rawComments[i] is Map)
                PtiloIllustComment(
                  id:
                      int.tryParse('${(rawComments[i] as Map)['id'] ?? ''}') ??
                      (i + 1),
                  comment:
                      ((rawComments[i] as Map)['markdownBody'] as String?) ??
                      ((rawComments[i] as Map)['body'] as String?) ??
                      '',
                  date:
                      ((rawComments[i] as Map)['publishedAt'] as String?) ?? '',
                  userId: 0,
                  userName:
                      ((rawComments[i] as Map)['authorName'] as String?) ??
                      'anonymous',
                ),
          ];
        }
      }

      final commentaryMap = results[3];
      final rawCommentary = commentaryMap?['commentary'];
      final commentary = rawCommentary is Map
          ? PtiloArtistCommentary.fromJson(
              rawCommentary.cast<String, Object?>(),
            )
          : null;

      final cloudMap = results[4];
      final cloudLinks = <PtiloCloudLinkItem>[
        if (cloudMap?['items'] is List)
          for (final c in cloudMap!['items'] as List)
            if (c is Map)
              PtiloCloudLinkItem.fromJson(c.cast<String, Object?>()),
      ];
      final cleanedCaption = cloudMap?['cleanedText'] as String?;

      final dtextMap = results[5];
      final dtextMd = dtextMap?['markdown'] as String?;

      final tagMetaMap = results[6];
      final tagCounts = <String, int>{};
      if (tagMetaMap?['items'] is List) {
        for (final entry in tagMetaMap!['items'] as List) {
          if (entry is Map) {
            final rawName = (entry['name'] ?? entry['tag'] ?? '')
                .toString()
                .trim();
            final count =
                (entry['postCount'] ??
                        entry['post_count'] ??
                        entry['count'] ??
                        0)
                    as num;
            if (rawName.isNotEmpty && count.toInt() > 0) {
              final norm = rawName.toLowerCase();
              tagCounts[norm] = count.toInt();
              tagCounts[norm.replaceAll('_', ' ')] = count.toInt();
              tagCounts[norm.replaceAll(' ', '_')] = count.toInt();
            }
          }
        }
      }

      externalExtrasCache[art.detailCacheKey] = PtiloExternalDetailExtras(
        notes: notes,
        cloudLinks: cloudLinks,
        commentary: commentary,
        dtextCaptionMarkdown: dtextMd,
        cleanedCaption: cleanedCaption,
        sourceUrl: sourceUrl,
        tagCounts: tagCounts,
      );
    }

    _notifyExternalChange();
  }
}
