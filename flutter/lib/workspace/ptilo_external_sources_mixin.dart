import 'package:flutter/material.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';

import 'package:venire_source_contracts/venire_source_contracts.dart';

import 'package:ptilo_flutter/core/ptilo_lru_cache.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/detail/ptilo_external_detail_widgets.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_flutter/workspace/ptilo_external_engine_resolver.dart';
import 'package:ptilo_flutter/workspace/ptilo_external_video_metadata.dart';

/// 为 `PtiloWorkspaceController` 注入跨模块共享内容源（继承自 `module_prisma` 的全 13+ 站点适配），
/// 并在 Wave 3 中全面接线至 `ptilo-engine::external_sites` 单一 Rust 内核：
/// - `booru.autocomplete` / `booru.popular` / `booru.capabilities`
/// - `booru.fanout_search`（并发多源 + FNV-1a 确定性交错 + 软重试）
/// - `booru.blacklist_eval`（Boorusama + Prisma 完整多行黑名单过滤）
/// - `booru.post_notes` / `booru.related_posts` / `booru.post_comments`
/// - `booru.extract_cloud_links` / `booru.parse_dtext` / `booru.artist_commentary`
mixin PtiloExternalSourcesMixin on ChangeNotifier {
  ContentSourceRegistry get sourceRegistry;
  PtiloCoreClient get client;
  bool get isLiveBackend;
  String get searchQuery;
  bool get searchHideR18;
  bool get searchHideAi;
  String get searchSort;
  List<String> get mutedTags;
  Map<String, PtiloIllustDetail> get detailCache;
  Map<String, List<PtiloIllustComment>> get commentsCache;
  Map<String, List<PtiloArtworkItem>> get relatedCache;

  Future<void> createLocalPool({
    required String sourceId,
    required String seedQuery,
    required String name,
  });

  String activeSearchSourceId = 'pixiv';
  CreatorArchiveService activeCreatorService = CreatorArchiveService.all;
  bool prismaDeduplicateByMd5 = true;
  int activeExternalFeedMode = 0; // 0: 最新, 1: 今日热门, 2: 本周热门, 3: 本月热门
  int activeExternalBlacklistHiddenCount = 0;
  List<PtiloFanoutSourceStat> activeFanoutStats = const [];
  TranslatedSiteQuery? activeTranslatedQuery;
  List<MediaWork> activeExternalWorks = const [];
  int activeExternalPage = 0;
  bool activeExternalHasNextPage = false;
  String? activeExternalError;

  final Map<String, Map<String, Object?>> externalSiteCapabilitiesCache = {};
  final Map<String, PtiloExternalDetailExtras> externalExtrasCache = {};

  List<ContentSource> get inheritedExternalSources => sourceRegistry.all;
  List<ContentSource> get enabledExternalSources =>
      sourceRegistry.enabledSources;

  void attachExternalSourceListener() {
    sourceRegistry.addListener(_onSourceRegistryChanged);
  }

  void detachExternalSourceListener() {
    sourceRegistry.removeListener(_onSourceRegistryChanged);
  }

  void _onSourceRegistryChanged() => notifyListeners();

  Future<void> onSearchSourceSelected(String sourceId) async {}

  /// 见 [ptiloResolveRustEngineForSource]。
  static String? resolveRustEngineForSource(String sourceId) =>
      ptiloResolveRustEngineForSource(sourceId);

  Future<Map<String, Object?>?> fetchExternalSiteCapabilities(
    String sourceId,
  ) async {
    final cached = externalSiteCapabilitiesCache[sourceId];
    if (cached != null) return cached;
    final engine = resolveRustEngineForSource(sourceId);
    if (!isLiveBackend || engine == null) return null;
    try {
      final caps = await client.getExternalSiteCapabilitiesRust(
        engine: engine,
        sourceId: sourceId,
      );
      if (caps.isNotEmpty) {
        externalSiteCapabilitiesCache[sourceId] = caps;
        notifyListeners();
        return caps;
      }
    } catch (_) {}
    return null;
  }

  Future<void> selectSearchSource(
    String sourceId, {
    bool refresh = true,
    int feedMode = 0,
  }) async {
    activeSearchSourceId = sourceId;
    activeCreatorService = CreatorArchiveService.all;
    activeExternalFeedMode = feedMode.clamp(0, 3);
    activeExternalPage = 0;
    activeExternalHasNextPage = false;
    activeExternalError = null;
    activeExternalBlacklistHiddenCount = 0;
    activeFanoutStats = const [];
    await onSearchSourceSelected(sourceId);
    if (sourceId == 'pixiv' || !refresh) {
      activeTranslatedQuery = null;
      activeExternalWorks = const [];
      notifyListeners();
      return;
    }
    if (sourceId != 'all_prisma') {
      fetchExternalSiteCapabilities(sourceId);
    }
    await refreshExternalSearch();
  }

  Future<void> setExternalFeedMode(int mode) async {
    activeExternalFeedMode = mode.clamp(0, 3);
    await refreshExternalSearch(loadMore: false);
  }

  Future<List<String>> autocompleteExternalTags(String word) async {
    final trimmed = word.trim();
    if (activeSearchSourceId == 'pixiv' ||
        activeSearchSourceId == 'all_prisma' ||
        trimmed.isEmpty) {
      return const [];
    }
    final engine = resolveRustEngineForSource(activeSearchSourceId);
    if (isLiveBackend && engine != null) {
      final caps =
          externalSiteCapabilitiesCache[activeSearchSourceId] ??
          await fetchExternalSiteCapabilities(activeSearchSourceId);
      final minChars = (caps?['autocompleteMinChars'] as num?)?.toInt() ?? 1;
      if (trimmed.length < minChars) return const [];
      final creds = sourceRegistry.credentialsFor(activeSearchSourceId);
      final source = sourceRegistry.byId(activeSearchSourceId);
      final baseUrl = creds.customBaseUrl.trim().isNotEmpty
          ? creds.customBaseUrl.trim()
          : source?.descriptor.baseUrl;
      try {
        final res = await client.autocompleteExternalTagsRust(
          engine: engine,
          sourceId: activeSearchSourceId,
          baseUrl: baseUrl,
          query: trimmed,
          limit: 20,
          apiKey: creds.apiKey,
          userId: creds.userId,
          login: creds.username,
          cookie: creds.cookie,
        );
        final rawItems = res['items'];
        if (rawItems is List && rawItems.isNotEmpty) {
          return [
            for (final e in rawItems)
              if (e is Map &&
                  ((e['name'] as String?) ?? (e['label'] as String?) ?? '')
                      .isNotEmpty)
                (e['name'] as String?) ?? (e['label'] as String?)!,
          ];
        }
      } catch (_) {}
    }
    final source = sourceRegistry.byId(activeSearchSourceId);
    if (source == null) return const [];
    try {
      return await source.autocompleteTags(trimmed);
    } catch (_) {
      return const [];
    }
  }

  Future<void> selectCreatorService(CreatorArchiveService service) async {
    activeCreatorService = service;
    await refreshExternalSearch();
  }

  Future<void> togglePrismaMd5Deduplication(bool enabled) async {
    prismaDeduplicateByMd5 = enabled;
    if (activeSearchSourceId == 'all_prisma') {
      await refreshExternalSearch();
    } else {
      notifyListeners();
    }
  }

  Future<void> refreshExternalSearch({bool loadMore = false}) async {
    if (activeSearchSourceId == 'pixiv') return;
    activeExternalError = null;
    if (!loadMore) {
      activeExternalBlacklistHiddenCount = 0;
      activeFanoutStats = const [];
    }

    if (activeSearchSourceId == 'all_prisma') {
      await _refreshFanoutSearch(loadMore: loadMore);
      return;
    }

    final source = sourceRegistry.byId(activeSearchSourceId);
    final engine = resolveRustEngineForSource(activeSearchSourceId);
    final creds = sourceRegistry.credentialsFor(activeSearchSourceId);
    final effectiveBaseUrl = creds.customBaseUrl.trim().isNotEmpty
        ? creds.customBaseUrl.trim()
        : source?.descriptor.baseUrl;

    // Wave 3: 外部站点热门/发现流直连 Rust `booru.popular`
    if (isLiveBackend && engine != null && activeExternalFeedMode > 0) {
      final range = switch (activeExternalFeedMode) {
        2 => 'week',
        3 => 'month',
        _ => 'day',
      };
      final targetPage = loadMore ? activeExternalPage + 1 : 1;
      try {
        final res = await client.fetchExternalPopularPostsRust(
          engine: engine,
          sourceId: activeSearchSourceId,
          baseUrl: effectiveBaseUrl,
          range: range,
          page: targetPage,
          limit: 30,
          apiKey: creds.apiKey,
          userId: creds.userId,
          login: creds.username,
          cookie: creds.cookie,
        );
        final mapped = _mapRustExternalItems(
          res['items'],
          fallbackSourceId: activeSearchSourceId,
          fallbackDisplayName:
              source?.descriptor.displayName ?? activeSearchSourceId,
        );
        final filtered = await _applyRustBlacklistIfNeeded(mapped);
        activeTranslatedQuery = null;
        activeExternalPage = targetPage;
        activeExternalHasNextPage = (res['hasNextPage'] as bool?) ?? false;
        activeExternalWorks = loadMore
            ? [...activeExternalWorks, ...filtered]
            : filtered;
        notifyListeners();
        return;
      } catch (e) {
        activeExternalError = e.toString();
        if (!loadMore) {
          activeExternalWorks = const [];
          activeExternalHasNextPage = false;
        }
        notifyListeners();
        return;
      }
    }

    // 单源关键词搜索：有 Rust 引擎映射时直连 `booru.search`，否则回落本地种子适配器。
    if (isLiveBackend && engine != null) {
      final targetPage = loadMore ? activeExternalPage + 1 : 1;
      try {
        final res = await client.searchExternalSiteRust(
          engine: engine,
          sourceId: activeSearchSourceId,
          baseUrl: effectiveBaseUrl,
          query: searchQuery.trim(),
          page: targetPage,
          limit: 30,
          sort: searchSort,
          creatorService: activeCreatorService == CreatorArchiveService.all
              ? null
              : activeCreatorService.name,
          ratings: searchHideR18 ? const ['safe'] : const [],
          apiKey: creds.apiKey,
          userId: creds.userId,
          login: creds.username,
          cookie: creds.cookie,
        );
        final mapped = _mapRustExternalItems(
          res['items'],
          fallbackSourceId: activeSearchSourceId,
          fallbackDisplayName:
              source?.descriptor.displayName ?? activeSearchSourceId,
        );
        final filtered = await _applyRustBlacklistIfNeeded(mapped);
        activeTranslatedQuery = null;
        activeExternalPage = targetPage;
        activeExternalHasNextPage =
            (res['hasNextPage'] as bool?) ?? mapped.length >= 30;
        activeExternalWorks = loadMore
            ? [...activeExternalWorks, ...filtered]
            : filtered;
      } catch (e) {
        activeExternalError = e.toString();
        if (!loadMore) {
          activeExternalWorks = const [];
          activeExternalHasNextPage = false;
        }
      }
      notifyListeners();
      return;
    }

    if (source == null) {
      activeTranslatedQuery = null;
      activeExternalWorks = const [];
      activeExternalHasNextPage = false;
      notifyListeners();
      return;
    }
    final initialPage = source.descriptor.zeroBasedPagination ? 0 : 1;
    final targetPage = loadMore ? activeExternalPage + 1 : initialPage;
    try {
      final res = await source.search(
        SourceSearchQuery(
          sourceId: activeSearchSourceId,
          query: searchQuery,
          page: targetPage,
          includeR18: !searchHideR18,
          hideAi: searchHideAi,
          sort: searchSort,
          creatorService: activeCreatorService,
        ),
        credentials: creds,
      );
      final filtered = await _applyRustBlacklistIfNeeded(res.works);
      activeTranslatedQuery = res.translated;
      activeExternalPage = targetPage;
      activeExternalHasNextPage = res.hasNextPage;
      activeExternalWorks = loadMore
          ? [...activeExternalWorks, ...filtered]
          : filtered;
    } catch (e) {
      activeExternalError = e.toString();
      if (!loadMore) {
        activeExternalWorks = const [];
        activeExternalHasNextPage = false;
      }
    }
    notifyListeners();
  }

  Future<void> _refreshFanoutSearch({required bool loadMore}) async {
    activeTranslatedQuery = null;
    final targetPage = loadMore ? activeExternalPage + 1 : 1;

    if (isLiveBackend) {
      final targets = <Map<String, Object?>>[];
      for (final src in sourceRegistry.enabledSources) {
        final sid = src.descriptor.id;
        final engine = resolveRustEngineForSource(sid);
        if (engine == null) continue;
        final creds = sourceRegistry.credentialsFor(sid);
        final baseUrl = creds.customBaseUrl.trim().isNotEmpty
            ? creds.customBaseUrl.trim()
            : src.descriptor.baseUrl;
        targets.add({
          'engine': engine,
          'sourceId': sid,
          'baseUrl': baseUrl,
          if (creds.apiKey.isNotEmpty) 'apiKey': creds.apiKey,
          if (creds.userId.isNotEmpty) 'userId': creds.userId,
          if (creds.username.isNotEmpty) 'login': creds.username,
          if (creds.cookie.isNotEmpty) 'cookie': creds.cookie,
          'allowNsfw': !searchHideR18 && creds.allowNsfw,
        });
      }
      if (targets.isNotEmpty) {
        try {
          final res = await client.fanoutSearchExternalSitesRust(
            sources: targets,
            query: searchQuery.trim(),
            page: targetPage,
            limitPerSource: 20,
            sort: searchSort,
            creatorService: activeCreatorService == CreatorArchiveService.all
                ? null
                : activeCreatorService.name,
            ratings: searchHideR18 ? const ['safe'] : const [],
            deduplicateByMd5: prismaDeduplicateByMd5,
            interleave: true,
            softRetry: true,
            blacklistRules: mutedTags,
          );
          final works = _mapRustExternalItems(
            res['items'],
            fallbackSourceId: 'danbooru',
            fallbackDisplayName: 'External',
          );
          final rawStats = res['perSourceStats'];
          if (rawStats is List) {
            activeFanoutStats = [
              for (final s in rawStats)
                if (s is Map)
                  PtiloFanoutSourceStat.fromJson(s.cast<String, Object?>()),
            ];
          }
          activeExternalBlacklistHiddenCount =
              (res['hiddenCount'] as num?)?.toInt() ?? 0;
          activeExternalPage = targetPage;
          activeExternalHasNextPage = works.length >= 16;
          activeExternalWorks = loadMore
              ? [...activeExternalWorks, ...works]
              : works;
          notifyListeners();
          return;
        } catch (e) {
          activeExternalError = e.toString();
        }
      }
    }

    activeExternalHasNextPage = false;
    try {
      final works = await sourceRegistry.searchAcrossSources(
        query: searchQuery,
        includeR18: !searchHideR18,
        hideAi: searchHideAi,
        creatorService: activeCreatorService,
        deduplicateByMd5: prismaDeduplicateByMd5,
      );
      activeExternalWorks = await _applyRustBlacklistIfNeeded(works);
    } catch (e) {
      activeExternalError = e.toString();
    }
    notifyListeners();
  }

  /// 调用 Rust `booru.blacklist_eval` 对外部作品执行 Boorusama + Prisma 完整多行黑名单语法过滤。
  Future<List<MediaWork>> _applyRustBlacklistIfNeeded(
    List<MediaWork> works,
  ) async {
    if (!isLiveBackend || mutedTags.isEmpty || works.isEmpty) {
      return works;
    }
    try {
      final payload = [
        for (final w in works)
          {
            'id': w.id,
            'nativeId': w.id,
            'sourceId': w.sourceId,
            'rating': w.isR18 ? 'e' : 'g',
            'score': w.score,
            'authorName': w.artistName,
            'tags': w.tags,
          },
      ];
      final res = await client.evaluateExternalBlacklistRust(
        rules: mutedTags,
        posts: payload,
      );
      final hiddenCount = (res['hiddenCount'] as num?)?.toInt() ?? 0;
      activeExternalBlacklistHiddenCount += hiddenCount;
      final kept = res['kept'];
      if (kept is List) {
        final keptIds = {
          for (final item in kept)
            if (item is Map && item['id'] != null) '${item['id']}',
        };
        return works
            .where((w) => keptIds.contains(w.id))
            .toList(growable: false);
      }
    } catch (_) {}
    return works;
  }

  final _externalDetailMedia =
      PtiloLruMap<(String, String), PtiloExternalDetailMedia>(maxEntries: 100);

  PtiloExternalDetailMedia? externalDetailMedia(PtiloArtworkItem art) =>
      _externalDetailMedia[(art.sourceId, art.id)];

  Future<void> loadExternalArtworkDetailExtras(PtiloArtworkItem art) async {
    final source = sourceRegistry.byId(art.sourceId);
    String captionText = art.caption;
    String? sourceUrl;

    final engine = resolveRustEngineForSource(art.sourceId);
    final creds = sourceRegistry.credentialsFor(art.sourceId);
    final baseUrl = creds.customBaseUrl.trim().isNotEmpty
        ? creds.customBaseUrl.trim()
        : source?.descriptor.baseUrl;
    var loadedRustDetail = false;

    if (isLiveBackend && engine == 'pawchive') {
      try {
        final result = await ptiloFetchRustExternalDetail(
          client: client,
          engine: engine,
          artwork: art,
          credentials: creds,
          baseUrl: baseUrl,
        );
        if (result != null) {
          captionText = result.detail.caption;
          sourceUrl = result.sourceUrl;
          _externalDetailMedia[(art.sourceId, art.id)] = result.media;
          detailCache[art.id] = result.detail;
          loadedRustDetail = true;
          notifyListeners();
        }
      } catch (_) {
        // The search item remains usable if the post was removed or the host is unavailable.
      }
    }
    if (!loadedRustDetail && source != null) {
      try {
        final detailed = await source.fetchWorkDetail(art.id);
        List<SourceWorkComment> comments = detailed?.comments ?? const [];
        if (comments.isEmpty && source is WorkCommentProvider) {
          comments = await (source as WorkCommentProvider).fetchWorkComments(
            art.id,
            credentials: sourceRegistry.credentialsFor(art.sourceId),
          );
        }
        if (detailed != null) {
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
          detailCache[art.id] = PtiloIllustDetail(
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
        }
        if (comments.isNotEmpty) {
          commentsCache[art.id] = [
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

    // Wave 3: 并发拉取 Rust 翻译注释、相似/关联作品、全引擎评论、画师说明、DText 与云盘外链
    if (isLiveBackend && engine != null) {
      Future<Map<String, Object?>?> safeMap(
        Future<Map<String, Object?>> Function() fn,
      ) async {
        try {
          return await fn();
        } catch (_) {
          return null;
        }
      }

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
          () => client.fetchExternalRelatedPostsRust(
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
        if ((commentsCache[art.id] ?? const []).isEmpty)
          safeMap(
            () => client.fetchExternalPostCommentsRust(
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
      ]);

      final notesMap = results[0];
      final notes = <PtiloExternalPostNote>[
        if (notesMap?['items'] is List)
          for (final n in notesMap!['items'] as List)
            if (n is Map)
              PtiloExternalPostNote.fromJson(n.cast<String, Object?>()),
      ];

      final relatedMap = results[1];
      if (relatedMap?['items'] is List) {
        final works = _mapRustExternalItems(
          relatedMap!['items'],
          fallbackSourceId: art.sourceId,
          fallbackDisplayName: source?.descriptor.displayName ?? art.sourceId,
        );
        if (works.isNotEmpty) {
          relatedCache[art.id] = [
            for (final w in works) externalWorkToArtworkItem(w),
          ];
        }
      }

      final commentsMap = results[2];
      if (commentsMap?['items'] is List) {
        final rawComments = commentsMap!['items'] as List;
        if (rawComments.isNotEmpty) {
          commentsCache[art.id] = [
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

      externalExtrasCache[art.id] = PtiloExternalDetailExtras(
        notes: notes,
        cloudLinks: cloudLinks,
        commentary: commentary,
        dtextCaptionMarkdown: dtextMd,
        cleanedCaption: cleanedCaption,
        sourceUrl: sourceUrl,
      );
    }

    notifyListeners();
  }

  /// Pawchive 系创作者需完整 handle `booru:<engine>:<service>:<id>`，
  /// 否则画师气泡会把裸 ID 当作 Pixiv 画师加载。
  String _externalArtistHandle(String sid, Map<String, Object?> m) {
    final raw = '${m['authorNativeId'] ?? m['authorId'] ?? 'unknown'}';
    final service = (m['creatorService'] as String?)?.trim() ?? '';
    final engine = resolveRustEngineForSource(sid);
    const pawchiveEngines = {'pawchive', 'pawarchive', 'kemono', 'coomer'};
    if (engine != null &&
        pawchiveEngines.contains(engine.toLowerCase()) &&
        service.isNotEmpty &&
        raw.isNotEmpty &&
        raw != 'unknown') {
      return 'booru:$engine:$service:$raw';
    }
    return raw;
  }

  List<MediaWork> _mapRustExternalItems(
    Object? rawItems, {
    required String fallbackSourceId,
    required String fallbackDisplayName,
  }) {
    if (rawItems is! List) return const [];
    final out = <MediaWork>[];
    for (final entry in rawItems) {
      if (entry is! Map) continue;
      final m = entry.cast<String, Object?>();
      final sid = (m['sourceId'] as String?) ?? fallbackSourceId;
      final srcDesc = sourceRegistry.byId(sid)?.descriptor;
      final displayName = srcDesc?.displayName ?? fallbackDisplayName;
      final nativeId = '${m['nativeId'] ?? m['id'] ?? ''}';
      if (nativeId.isEmpty) continue;
      final w = (m['width'] as num?)?.toDouble() ?? 900.0;
      final h = (m['height'] as num?)?.toDouble() ?? 1200.0;
      final ratio = (w > 0 && h > 0) ? (w / h).clamp(0.35, 3.0) : 0.75;
      final pageUrls = [
        if (m['pageUrls'] is List)
          for (final u in m['pageUrls'] as List)
            if (u is String && u.isNotEmpty) u,
      ];
      final originalUrl = (m['originalUrl'] as String?) ?? '';
      final primaryFileType = (m['primaryFileType'] as String?) ?? '';
      final attachments = ptiloExternalAttachments(m['attachments']);
      final previewUrl = (m['previewUrl'] as String?) ?? originalUrl;
      final headers = <String, String>{};
      if (m['mediaHeaders'] is Map) {
        (m['mediaHeaders'] as Map).forEach((k, v) {
          if (k is String && v is String) headers[k] = v;
        });
      }
      final tags = [
        if (m['tags'] is List)
          for (final t in m['tags'] as List)
            if (t is String && t.isNotEmpty) t,
      ];
      out.add(
        MediaWork(
          id: nativeId,
          sourceId: sid,
          sourceDisplayName: displayName,
          category: srcDesc?.category ?? ContentSourceCategory.booru,
          kind: primaryFileType == 'video' || primaryFileType == 'audio'
              ? MediaWorkKind.audioVideo
              : pageUrls.length > 1
              ? MediaWorkKind.imageGallery
              : MediaWorkKind.singleImage,
          title: ((m['title'] as String?) ?? '').isNotEmpty
              ? m['title'] as String
              : '$displayName #$nativeId',
          artistId: _externalArtistHandle(sid, m),
          artistName: ((m['authorName'] as String?) ?? '').isNotEmpty
              ? m['authorName'] as String
              : displayName,
          artistAvatarUrl: (m['authorAvatarUrl'] as String?) ?? '',
          tags: tags,
          aspectRatio: ratio,
          pageCount: (m['pageCount'] as num?)?.toInt() ?? 1,
          score: (m['score'] as num?)?.toInt() ?? 0,
          bookmarkCount: (m['totalBookmarks'] as num?)?.toInt() ?? 0,
          md5: (m['md5'] as String?) ?? '',
          rating: ((m['isR18'] as bool?) ?? false)
              ? ContentRating.explicit
              : ContentRating.general,
          previewUrl: previewUrl,
          originalUrl: originalUrl,
          primaryFileType: primaryFileType,
          attachments: attachments,
          pageUrls: pageUrls.isNotEmpty
              ? pageUrls
              : (originalUrl.isNotEmpty ? [originalUrl] : const []),
          mediaHeaders: headers,
          description: (m['caption'] as String?) ?? '',
          sourceUrl: (m['sourceUrl'] as String?) ?? '',
          accentTopHex: srcDesc?.accentColorHex ?? 0xFF356859,
          accentBottomHex: 0xFF162E27,
        ),
      );
    }
    return out;
  }

  void toggleExternalSiteEnabled(String sourceId, bool enabled) {
    final curr = sourceRegistry.credentialsFor(sourceId);
    sourceRegistry.updateCredentials(sourceId, curr.copyWith(enabled: enabled));
  }

  void updateExternalSiteMirror(String sourceId, String customBaseUrl) {
    final curr = sourceRegistry.credentialsFor(sourceId);
    sourceRegistry.updateCredentials(
      sourceId,
      curr.copyWith(customBaseUrl: customBaseUrl.trim()),
    );
  }

  /// Wave 4: 构建任意外部站点的规范浏览器外链（Post / Tag / Artist）。
  Future<Map<String, Object?>?> fetchCanonicalWebLinksForArtwork(
    PtiloArtworkItem art, {
    String? tag,
  }) async {
    final engine = resolveRustEngineForSource(art.sourceId);
    if (!isLiveBackend || engine == null) return null;
    final creds = sourceRegistry.credentialsFor(art.sourceId);
    final source = sourceRegistry.byId(art.sourceId);
    final baseUrl = creds.customBaseUrl.trim().isNotEmpty
        ? creds.customBaseUrl.trim()
        : source?.descriptor.baseUrl;
    return client.fetchCanonicalWebLinksRust(
      engine: engine,
      sourceId: art.sourceId,
      baseUrl: baseUrl,
      postId: art.id,
      tag: tag,
      artist: art.artistId,
    );
  }

  /// Wave 4: 规划批量下载模板路径与冲突策略（skip/overwrite/rename）。
  Future<Map<String, Object?>?> planExternalBulkDownload({
    required List<PtiloArtworkItem> artworks,
    String? rootDir,
    String? template,
    String conflictPolicy = 'skip',
  }) async {
    if (!isLiveBackend || artworks.isEmpty) return null;
    final items = [
      for (final art in artworks)
        {
          'sourceId': art.sourceId,
          'nativeId': art.id,
          'title': art.title,
          'authorName': art.artistName,
          'rating': art.isR18 ? 'e' : 's',
          'mediaUrl': art.resolvedMediaUrls.isNotEmpty
              ? art.resolvedMediaUrls.first
              : art.previewUrl,
        },
    ];
    return client.planBulkDownloadRust(
      items: items,
      rootDir: rootDir,
      template: template,
      conflictPolicy: conflictPolicy,
    );
  }

  /// Wave 4: 规划 WebView 过盾挑战信息（Cloudflare/WAF）。
  Future<Map<String, Object?>?> planWebChallengeForSource(
    String sourceId,
  ) async {
    final engine = resolveRustEngineForSource(sourceId);
    if (!isLiveBackend || engine == null) return null;
    final creds = sourceRegistry.credentialsFor(sourceId);
    final source = sourceRegistry.byId(sourceId);
    final baseUrl = creds.customBaseUrl.trim().isNotEmpty
        ? creds.customBaseUrl.trim()
        : source?.descriptor.baseUrl;
    return client.planWebChallengeRust(
      engine: engine,
      sourceId: sourceId,
      baseUrl: baseUrl,
    );
  }

  /// Wave 4: 将 WebView 过盾后捕获的 Cookie 与 User-Agent 同步至 Rust 持久化会话。
  Future<Map<String, Object?>?> syncWebViewSessionForSource({
    required String sourceId,
    required String cookie,
    String? userAgent,
    String? referer,
    int ttlSeconds = 86400,
  }) async {
    if (!isLiveBackend) return null;
    final res = await client.saveExternalSiteSessionRust(
      sourceId: sourceId,
      cookie: cookie,
      userAgent: userAgent,
      referer: referer,
      ttlSeconds: ttlSeconds,
      challengeCleared: true,
    );
    notifyListeners();
    return res;
  }

  Future<void> createLocalPoolFromActiveSource() async {
    final srcId = activeSearchSourceId == 'all_prisma'
        ? 'danbooru'
        : activeSearchSourceId;
    final seed = searchQuery.trim().isEmpty ? 'ptilopsis' : searchQuery.trim();
    await createLocalPool(
      sourceId: srcId,
      seedQuery: seed,
      name: t.ptilo.tag_pool_srcid_seed(ph1: srcId, ph2: seed),
    );
  }

  PtiloArtworkItem externalWorkToArtworkItem(MediaWork work) {
    final lens = switch (work.kind) {
      MediaWorkKind.chapteredManga => PtiloMediaLens.manga,
      MediaWorkKind.novel => PtiloMediaLens.novel,
      _ => PtiloMediaLens.illust,
    };
    final safeRatio = work.aspectRatio > 0 ? work.aspectRatio : 0.75;
    final width = 900;
    final height = (width / safeRatio).round().clamp(480, 2000);
    final videoUrls = ptiloExternalVideoUrls(work);
    final resolvedPageUrls = work.resolvedPageUrls;
    return PtiloArtworkItem(
      id: work.id,
      title: work.title,
      translatedTitle: work.translatedTitle ?? work.title,
      artistId: work.artistId,
      artistName: '${work.artistName} [${work.sourceDisplayName}]',
      translatedArtistName:
          '${work.translatedArtistName ?? work.artistName} [${work.sourceDisplayName}]',
      width: width,
      height: height,
      pageCount: work.pageCount,
      bookmarkCount: work.bookmarkCount,
      tags: work.tags,
      topColor: Color(work.accentTopHex),
      bottomColor: Color(work.accentBottomHex),
      artistStatus: const ArtistStatusSnapshot(
        state: ArtistRelationshipState.neutral,
      ),
      previewUrl: work.previewUrl,
      pageUrls: resolvedPageUrls,
      authorAvatarUrl: work.artistAvatarUrl,
      createDate: work.publishedAt?.toIso8601String() ?? '',
      caption: work.description,
      mediaType: lens,
      isAi: work.isAi,
      isR18: work.isR18,
      sourceId: work.sourceId,
      mediaHeaders: work.mediaHeaders,
      videoUrls: videoUrls,
    );
  }
}
