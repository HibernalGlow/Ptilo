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
import 'package:ptilo_flutter/workspace/ptilo_external_work_mapper.dart';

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
  String activeExternalSort = 'date_desc';
  String activeExternalRating = 'all';
  String? activeExternalPopularRange;
  String? activeExternalPopularDate;
  int activeExternalBlacklistHiddenCount = 0;
  List<PtiloFanoutSourceStat> activeFanoutStats = const [];
  TranslatedSiteQuery? activeTranslatedQuery;
  List<MediaWork> activeExternalWorks = const [];
  int activeExternalPage = 0;
  bool activeExternalHasNextPage = false;
  String? activeExternalError;
  int _externalSearchRevision = 0;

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
    final revision = ++_externalSearchRevision;
    activeSearchSourceId = sourceId;
    activeCreatorService = CreatorArchiveService.all;
    activeExternalFeedMode = feedMode.clamp(0, 3);
    activeExternalSort = 'date_desc';
    activeExternalRating = 'all';
    activeExternalPopularRange = switch (activeExternalFeedMode) {
      1 => 'day',
      2 => 'week',
      3 => 'month',
      _ => null,
    };
    activeExternalPopularDate = null;
    activeExternalPage = 0;
    activeExternalHasNextPage = false;
    activeExternalError = null;
    activeExternalBlacklistHiddenCount = 0;
    activeFanoutStats = const [];
    await onSearchSourceSelected(sourceId);
    if (revision != _externalSearchRevision) return;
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
    activeExternalPopularRange = switch (activeExternalFeedMode) {
      1 => 'day',
      2 => 'week',
      3 => 'month',
      _ => null,
    };
    if (activeExternalPopularRange == null) {
      activeExternalPopularDate = null;
    }
    await refreshExternalSearch(loadMore: false);
  }

  Future<void> setExternalSort(String sort) async {
    final normalized = sort.trim().isEmpty ? 'date_desc' : sort.trim();
    if (activeExternalSort == normalized && activeExternalPopularRange == null) {
      return;
    }
    activeExternalSort = normalized;
    activeExternalPopularRange = null;
    activeExternalPopularDate = null;
    activeExternalFeedMode = 0;
    await refreshExternalSearch(loadMore: false);
  }

  Future<void> setExternalRating(String rating) async {
    final normalized = rating.trim().isEmpty ? 'all' : rating.trim();
    if (activeExternalRating == normalized) return;
    activeExternalRating = normalized;
    await refreshExternalSearch(loadMore: false);
  }

  Future<void> setExternalPopularRange(String? range) async {
    final normalized = range?.trim();
    final nextRange = (normalized == null || normalized.isEmpty)
        ? null
        : normalized;
    activeExternalPopularRange = nextRange;
    activeExternalFeedMode = switch (nextRange) {
      null => 0,
      'day' => 1,
      'week' => 2,
      'month' => 3,
      _ => 1,
    };
    if (nextRange == null) {
      activeExternalPopularDate = null;
    }
    await refreshExternalSearch(loadMore: false);
  }

  Future<void> setExternalPopularDate(String? date) async {
    final normalized = date?.trim();
    activeExternalPopularDate = (normalized == null || normalized.isEmpty)
        ? null
        : normalized;
    if (activeExternalPopularDate != null &&
        activeExternalPopularRange == null) {
      activeExternalPopularRange = 'day';
      activeExternalFeedMode = 1;
    }
    await refreshExternalSearch(loadMore: false);
  }

  List<String> get _resolvedExternalRatings {
    if (activeExternalRating != 'all') return [activeExternalRating];
    return searchHideR18 ? const ['safe'] : const <String>[];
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
        if (rawItems is List) {
          return [
            for (final e in rawItems)
              if (e is Map &&
                  ((e['name'] as String?) ?? (e['label'] as String?) ?? '')
                      .isNotEmpty)
                (e['name'] as String?) ?? (e['label'] as String?)!,
          ];
        }
      } catch (_) {}
      return const [];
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
    final revision = ++_externalSearchRevision;
    bool isCurrent() => revision == _externalSearchRevision;
    activeExternalError = null;
    if (!loadMore) {
      activeExternalBlacklistHiddenCount = 0;
      activeFanoutStats = const [];
    }

    if (activeSearchSourceId == 'all_prisma') {
      await _refreshFanoutSearch(loadMore: loadMore, isCurrent: isCurrent);
      return;
    }

    final source = sourceRegistry.byId(activeSearchSourceId);
    final engine = resolveRustEngineForSource(activeSearchSourceId);
    final creds = sourceRegistry.credentialsFor(activeSearchSourceId);
    final effectiveBaseUrl = creds.customBaseUrl.trim().isNotEmpty
        ? creds.customBaseUrl.trim()
        : source?.descriptor.baseUrl;

    if (isLiveBackend && engine != null) {
      final sourceId = activeSearchSourceId;
      final query = searchQuery.trim();
      final popularRange = activeExternalPopularRange;
      final popularDate = activeExternalPopularDate;
      final ratings = _resolvedExternalRatings;
      final targetPage = loadMore ? activeExternalPage + 1 : 1;
      try {
        final res = popularRange != null
            ? await client.fetchExternalPopularPostsRust(
                engine: engine,
                sourceId: sourceId,
                baseUrl: effectiveBaseUrl,
                range: popularRange,
                date: popularDate,
                page: targetPage,
                ratings: ratings,
                apiKey: creds.apiKey,
                userId: creds.userId,
                login: creds.username,
                cookie: creds.cookie,
              )
            : await client.searchExternalSiteRust(
                engine: engine,
                sourceId: sourceId,
                baseUrl: effectiveBaseUrl,
                query: query,
                page: targetPage,
                sort: activeExternalSort,
                creatorService:
                    activeCreatorService == CreatorArchiveService.all
                    ? null
                    : activeCreatorService.name,
                ratings: ratings,
                apiKey: creds.apiKey,
                userId: creds.userId,
                login: creds.username,
                cookie: creds.cookie,
              );
        if (!isCurrent()) return;
        final mapped = mapPtiloRustExternalItems(
          sourceRegistry,
          res['items'],
          fallbackSourceId: sourceId,
          fallbackDisplayName: source?.descriptor.displayName ?? sourceId,
        );
        final filtered = await _applyRustBlacklistIfNeeded(
          mapped,
          isCurrent: isCurrent,
        );
        if (!isCurrent()) return;
        activeTranslatedQuery = null;
        activeExternalPage = targetPage;
        activeExternalHasNextPage = res['hasNextPage'] == true;
        activeExternalWorks = loadMore
            ? [...activeExternalWorks, ...filtered]
            : filtered;
      } catch (e) {
        if (!isCurrent()) return;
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
      if (!isCurrent()) return;
      final filtered = await _applyRustBlacklistIfNeeded(
        res.works,
        isCurrent: isCurrent,
      );
      if (!isCurrent()) return;
      activeTranslatedQuery = res.translated;
      activeExternalPage = targetPage;
      activeExternalHasNextPage = res.hasNextPage;
      activeExternalWorks = loadMore
          ? [...activeExternalWorks, ...filtered]
          : filtered;
    } catch (e) {
      if (!isCurrent()) return;
      activeExternalError = e.toString();
      if (!loadMore) {
        activeExternalWorks = const [];
        activeExternalHasNextPage = false;
      }
    }
    notifyListeners();
  }

  Future<void> _refreshFanoutSearch({
    required bool loadMore,
    required bool Function() isCurrent,
  }) async {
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
            sort: activeExternalSort,
            creatorService: activeCreatorService == CreatorArchiveService.all
                ? null
                : activeCreatorService.name,
            ratings: _resolvedExternalRatings,
            deduplicateByMd5: prismaDeduplicateByMd5,
            interleave: true,
            softRetry: true,
            blacklistRules: mutedTags,
          );
          if (!isCurrent()) return;
          final works = mapPtiloRustExternalItems(
            sourceRegistry,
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
          activeExternalHasNextPage = res['hasNextPage'] == true;
          activeExternalWorks = loadMore
              ? [...activeExternalWorks, ...works]
              : works;
          notifyListeners();
          return;
        } catch (e) {
          if (!isCurrent()) return;
          activeExternalError = e.toString();
          if (!loadMore) {
            activeExternalWorks = const [];
            activeExternalHasNextPage = false;
          }
          notifyListeners();
          return;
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
      if (!isCurrent()) return;
      final filtered = await _applyRustBlacklistIfNeeded(
        works,
        isCurrent: isCurrent,
      );
      if (!isCurrent()) return;
      activeExternalWorks = filtered;
    } catch (e) {
      if (!isCurrent()) return;
      activeExternalError = e.toString();
    }
    notifyListeners();
  }

  /// 调用 Rust `booru.blacklist_eval` 对外部作品执行 Boorusama + Prisma 完整多行黑名单语法过滤。
  Future<List<MediaWork>> _applyRustBlacklistIfNeeded(
    List<MediaWork> works, {
    bool Function()? isCurrent,
  }) async {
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
            'rating': w.rating.name,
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
      if (isCurrent?.call() ?? true) {
        activeExternalBlacklistHiddenCount += hiddenCount;
      }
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

    if (isLiveBackend && engine != null) {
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
        final works = mapPtiloRustExternalItems(
          sourceRegistry,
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
