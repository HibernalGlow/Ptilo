part of 'ptilo_external_sources_mixin.dart';

extension PtiloExternalCollection on PtiloExternalSourcesMixin {
  MediaWork _rememberWork(PtiloArtworkItem art, Map<String, Object?> payload) {
    final work = mapPtiloRustExternalItems(
      sourceRegistry,
      [
        {
          ...payload,
          'sourceId': art.sourceId,
          if (payload['tags'] is! List || (payload['tags'] as List).isEmpty)
            'tags': art.tags,
          if (payload['previewUrl'] == null) 'previewUrl': art.previewUrl,
        },
      ],
      fallbackSourceId: art.sourceId,
      fallbackDisplayName: art.externalWork?.sourceDisplayName ?? art.sourceId,
    ).single;
    _resolvedWorks[(art.sourceId, art.id)] = work;
    return work;
  }

  Future<MediaWork> resolveSiteOriginal(PtiloArtworkItem art) async {
    final source = art.sourceId;
    final engine = PtiloExternalSourcesMixin.resolveRustEngineForSource(source);
    final known = _resolvedWorks[(source, art.id)] ?? art.externalWork;
    bool usable(MediaWork work) {
      final uri = Uri.tryParse(work.originalUrl);
      return uri != null &&
          ['http', 'https'].contains(uri.scheme) &&
          uri.host.isNotEmpty &&
          (work.originalUrl != work.previewUrl ||
              !{'gelbooru', 'danbooru'}.contains(engine));
    }

    if (known != null && usable(known)) return known;
    final key = (source, art.id, _sourceEpoch);
    return _pendingWorks.putIfAbsent(key, () async {
      try {
        final creds = sourceRegistry.credentialsFor(source);
        if (!creds.enabled) throw StateError('Source disabled');
        final adapter = sourceRegistry.byId(source);
        if (engine != null) {
          final result = await ptiloFetchRustExternalDetail(
            client: client,
            engine: engine,
            artwork: art,
            credentials: creds,
            baseUrl: creds.customBaseUrl.trim().isNotEmpty
                ? creds.customBaseUrl.trim()
                : adapter?.descriptor.baseUrl,
          );
          if (result != null && key.$3 == _sourceEpoch) {
            final work = _rememberWork(art, result.payload);
            _externalDetailMedia[(source, art.id)] = result.media;
            if (usable(work)) return work;
          }
        } else {
          final work = await adapter?.fetchWorkDetail(art.id);
          if (work != null &&
              work.id == art.id &&
              work.sourceId == source &&
              key.$3 == _sourceEpoch &&
              usable(work)) {
            _resolvedWorks[(source, art.id)] = work;
            return work;
          }
        }
        throw StateError('Original unavailable');
      } finally {
        _pendingWorks.remove(key);
      }
    });
  }

  Future<List<Map<String, Object?>>> externalDownloadItems(
    List<PtiloArtworkItem> artworks,
  ) async {
    final items = <Map<String, Object?>>[];
    for (final art in artworks) {
      final work = await resolveSiteOriginal(art);
      items.add({
        'sourceId': art.sourceId,
        'nativeId': art.id,
        'title': work.title,
        'authorName': work.artistName,
        'rating': work.rating.name,
        'mediaUrl': work.originalUrl,
        'mediaHeaders': publicMediaHeaders(work),
      });
    }
    return items;
  }

  Map<String, String> publicMediaHeaders(MediaWork work) {
    for (final entry in work.mediaHeaders.entries) {
      if (entry.key.toLowerCase() != 'referer') continue;
      final uri = Uri.tryParse(entry.value);
      if (uri != null &&
          ['http', 'https'].contains(uri.scheme) &&
          uri.host.isNotEmpty &&
          uri.userInfo.isEmpty) {
        return {'Referer': '${uri.origin}/'};
      }
    }
    return const {};
  }

  Future<({int count, int total})> collectSiteWorks(
    String sourceId,
    String query,
    Iterable<PtiloArtworkItem> artworks, {
    String? feed,
    String? date,
  }) async {
    final engine = PtiloExternalSourcesMixin.resolveRustEngineForSource(
      sourceId,
    );
    final works = {
      for (final a in artworks)
        if (a.sourceId == sourceId) a.id: a,
    }.values.toList();
    if (collectingSiteWorks || engine == null || works.isEmpty) {
      throw StateError('Invalid collection');
    }
    collectingSiteWorks = true;
    _notifyExternalChange();
    final epoch = _sourceEpoch;
    final scope = feed == null
        ? {
            'sort': activeExternalSort,
            'rating': activeExternalRating,
            'service': activeCreatorService.name,
            'period': activeExternalPopularRange,
            'date': activeExternalPopularDate,
          }
        : {'feed': feed, 'date': date};
    final name = [
      sourceId,
      if (query.isNotEmpty) query,
      feed ?? activeExternalPopularRange ?? activeExternalSort,
      if (scope['date'] != null) scope['date'],
    ].join(' · ');
    try {
      final items = <Map<String, Object?>>[];
      if (engine == 'gelbooru' || engine == 'danbooru') {
        for (var start = 0; start < works.length; start += 4) {
          final batch = await Future.wait(
            works.skip(start).take(4).map((art) async {
              try {
                return await resolveSiteOriginal(art);
              } on Exception {
                return art.externalWork;
              } on StateError {
                return art.externalWork;
              }
            }),
          );
          if (epoch != _sourceEpoch) throw StateError('Source changed');
          for (var i = 0; i < batch.length; i++) {
            final detail = batch[i];
            if (detail != null) {
              works[start + i] = externalWorkToArtworkItem(detail);
            }
          }
        }
      }
      for (final art in works) {
        final w = _resolvedWorks[(art.sourceId, art.id)] ?? art.externalWork;
        if (w == null || w.id != art.id) {
          throw StateError('Missing source work');
        }
        items.add({
          'sourceId': sourceId,
          'nativeId': w.id,
          'title': w.title,
          'authorName': w.artistName,
          'authorNativeId': w.artistId,
          'tags': w.tags,
          'tagGroups': w.tagGroups,
          'publishedAt': w.publishedAt?.toIso8601String(),
          'originalUrl': w.originalUrl,
          'primaryFileType': w.primaryFileType,
          'previewUrl': w.previewUrl,
          'sourceUrl': w.sourceUrl,
          'rating': w.rating.name,
          'score': w.score,
          'md5': w.md5,
          'width': w.width,
          'height': w.height,
          'totalBookmarks': w.bookmarkCount,
          'fileSize': w.fileSize,
          'originUrl': w.originUrl,
          'uploaderName': w.uploaderName,
          'description': w.description,
        });
      }
      final res = await client.collectLocalPool(
        poolId: '',
        engine: engine,
        sourceId: sourceId,
        items: items,
        snapshot: {'name': name, 'query': query, 'scope': scope},
      );
      await refreshSitePools();
      return (
        count: res['collectedCount'] as int,
        total: res['artworkCount'] as int,
      );
    } finally {
      collectingSiteWorks = false;
      _notifyExternalChange();
    }
  }
}
