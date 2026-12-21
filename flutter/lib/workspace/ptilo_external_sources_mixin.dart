import 'package:venire_request_scheduler/venire_request_scheduler.dart';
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
import 'package:ptilo_flutter/workspace/ptilo_qjs_site_bridge.dart';

part 'ptilo_external_detail_loads.dart';
part 'ptilo_external_collection.dart';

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
  List<String> externalMutedTags(String source) => const [];
  Map<String, PtiloIllustDetail> get detailCache;
  Map<String, List<PtiloIllustComment>> get commentsCache;
  Map<String, List<PtiloArtworkItem>> get relatedCache;

  Future<void> createLocalPool({
    required String sourceId,
    required String seedQuery,
    required String name,
  }) async {
    await client.createLocalPool(
      sourceId: sourceId,
      seedQuery: seedQuery,
      name: name,
    );
    await refreshSitePools();
  }

  Future<void> refreshSitePools() async {}

  String activeSearchSourceId = 'pixiv';
  final followedUploaders = <(String, String), String>{};
  final pendingUploaderFollows = <(String, String)>{};
  int uploaderFollowRevision = 0;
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
  final PtiloLruMap<String, _ExternalSourceSearchSnapshot>
  _externalSourceSnapshots = PtiloLruMap(maxEntries: 6);

  List<ContentSource> get inheritedExternalSources => sourceRegistry.all;
  List<ContentSource> get enabledExternalSources =>
      sourceRegistry.enabledSources;

  void attachExternalSourceListener() {
    sourceRegistry.addListener(_onSourceRegistryChanged);
  }

  void detachExternalSourceListener() {
    _sourceEpoch++;
    sourceRegistry.removeListener(_onSourceRegistryChanged);
  }

  void _onSourceRegistryChanged() {
    _resolvedWorks.clear();
    _externalDetailMedia.clear();
    _externalSourceSnapshots.clear();
    _sourceEpoch++;
    notifyListeners();
  }

  void trimExternalSourceSnapshotsUnderMemoryPressure() {
    _externalSourceSnapshots.trimTo(
      1,
      isProtected: (id) => id == activeSearchSourceId,
    );
  }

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
    final previousSourceId = activeSearchSourceId;
    if (previousSourceId != 'pixiv') {
      _externalSourceSnapshots[previousSourceId] =
          _ExternalSourceSearchSnapshot(
            creatorService: activeCreatorService,
            feedMode: activeExternalFeedMode,
            sort: activeExternalSort,
            rating: activeExternalRating,
            popularRange: activeExternalPopularRange,
            popularDate: activeExternalPopularDate,
            blacklistHiddenCount: activeExternalBlacklistHiddenCount,
            fanoutStats: activeFanoutStats,
            translatedQuery: activeTranslatedQuery,
            works: activeExternalWorks,
            page: activeExternalPage,
            hasNextPage: activeExternalHasNextPage,
            error: activeExternalError,
          );
    }
    final revision = ++_externalSearchRevision;
    activeSearchSourceId = sourceId;
    final restored = !refresh ? _externalSourceSnapshots[sourceId] : null;
    if (restored != null) {
      activeCreatorService = restored.creatorService;
      activeExternalFeedMode = restored.feedMode;
      activeExternalSort = restored.sort;
      activeExternalRating = restored.rating;
      activeExternalPopularRange = restored.popularRange;
      activeExternalPopularDate = restored.popularDate;
      activeExternalPage = restored.page;
      activeExternalHasNextPage = restored.hasNextPage;
      activeExternalError = restored.error;
      activeExternalBlacklistHiddenCount = restored.blacklistHiddenCount;
      activeFanoutStats = restored.fanoutStats;
      activeTranslatedQuery = restored.translatedQuery;
      activeExternalWorks = restored.works;
    } else {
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
      activeTranslatedQuery = null;
      activeExternalWorks = const [];
    }
    notifyListeners();
    await onSearchSourceSelected(sourceId);
    if (revision != _externalSearchRevision) return;
    if (sourceId == 'pixiv' || !refresh) {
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
    if (activeExternalSort == normalized &&
        activeExternalPopularRange == null) {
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
    if (safeBooruSearch) return const ['safe'];
    if (activeExternalRating != 'all') return [activeExternalRating];
    return searchHideR18 ? const ['safe'] : const <String>[];
  }

  bool get safeBooruSearch =>
      const {
        'danbooru',
        'gelbooru',
      }.contains(resolveRustEngineForSource(activeSearchSourceId)) &&
      (searchHideR18 ||
          !sourceRegistry.credentialsFor(activeSearchSourceId).allowNsfw);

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
        final qjsTags = await PtiloQjsSiteBridge.autocompleteTags(
          sourceId: activeSearchSourceId,
          credentials: creds,
          query: trimmed,
          baseUrl: baseUrl,
        );
        if (qjsTags != null) return qjsTags;
      } catch (_) {}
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

  /// Read a single page without changing the active search session.
  Future<({List<MediaWork> items, bool hasNextPage})?> readExternalPage({
    required String sourceId,
    required int page,
    required bool Function() isCurrent,
    required List<String> ratings,
    String query = '',
    String sort = 'date_desc',
    String? popularRange,
    String? popularDate,
    String? creatorService,
    String? taskGroupKey,
    bool countSearchHidden = false,
  }) async {
    final source = sourceRegistry.byId(sourceId);
    final creds = sourceRegistry.credentialsFor(sourceId);
    final baseUrl = creds.customBaseUrl.trim().isNotEmpty
        ? creds.customBaseUrl.trim()
        : source?.descriptor.baseUrl;
    if (!creds.enabled) throw StateError('Source disabled');
    ({List<MediaWork> items, bool hasNextPage})? result;
    try {
      result = await PtiloQjsSiteBridge.searchOrPopular(
        sourceRegistry: sourceRegistry,
        sourceId: sourceId,
        credentials: creds,
        page: page,
        query: query,
        sort: sort,
        ratings: ratings,
        baseUrl: baseUrl,
        popularRange: popularRange,
        popularDate: popularDate,
        creatorService: creatorService,
        taskGroupKey: taskGroupKey,
      );
    } on PtiloTagLimitException {
      rethrow;
    } catch (e) {
      if (ptiloExtractExternalHttpStatus(e) == 429) rethrow;
      // A failed read may use the native engine. A successful empty page stands.
    }
    if (!isCurrent()) return null;
    if (result == null) {
      final engine = resolveRustEngineForSource(sourceId);
      if (engine == null && source != null) {
        final searchRes = await source.search(
          SourceSearchQuery(
            sourceId: sourceId,
            query: query,
            page: page,
            includeR18: !ratings.contains('safe'),
            hideAi: searchHideAi,
            sort: sort,
          ),
          credentials: creds,
        );
        if (!isCurrent()) return null;
        result = (items: searchRes.works, hasNextPage: searchRes.hasNextPage);
      } else if (!isLiveBackend || engine == null) {
        throw StateError('External engine unavailable');
      } else {
        final res = popularRange != null
            ? await client.fetchExternalPopularPostsRust(
                engine: engine,
                sourceId: sourceId,
                baseUrl: baseUrl,
                range: popularRange,
                date: popularDate,
                page: page,
                ratings: ratings,
                apiKey: creds.apiKey,
                userId: creds.userId,
                login: creds.username,
                cookie: creds.cookie,
              )
            : await client.searchExternalSiteRust(
                engine: engine,
                sourceId: sourceId,
                baseUrl: baseUrl,
                query: query,
                page: page,
                sort: sort,
                creatorService: creatorService,
                ratings: ratings,
                apiKey: creds.apiKey,
                userId: creds.userId,
                login: creds.username,
                cookie: creds.cookie,
              );
        if (!isCurrent()) return null;
        if (res['items'] is! List) throw const FormatException('External items');
        final mapped = mapPtiloRustExternalItems(
          sourceRegistry,
          res['items'],
          fallbackSourceId: sourceId,
          fallbackDisplayName: source?.descriptor.displayName ?? sourceId,
        );
        result = (items: mapped, hasNextPage: res['hasNextPage'] == true);
      }
    }
    // Popular endpoints and explicit rating metatags may ignore the UI filter.
    final booru = const {
      'danbooru',
      'gelbooru',
    }.contains(resolveRustEngineForSource(sourceId));
    final items = await _applyRustBlacklistIfNeeded(
      booru && ratings.isNotEmpty
          ? result.items
                .where(
                  (work) =>
                      ratings.contains(work.rating.name) ||
                      (ratings.contains('safe') &&
                          work.rating == ContentRating.general),
                )
                .toList()
          : result.items,
      isCurrent: isCurrent,
      countSearchHidden: countSearchHidden,
    );
    if (!isCurrent()) return null;
    return (items: items, hasNextPage: result.hasNextPage);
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
    if (isLiveBackend && engine != null) {
      final targetPage = loadMore ? activeExternalPage + 1 : 1;
      try {
        final result = await readExternalPage(
          sourceId: activeSearchSourceId,
          page: targetPage,
          isCurrent: isCurrent,
          ratings: _resolvedExternalRatings,
          query: searchQuery.trim(),
          sort: activeExternalSort,
          popularRange: activeExternalPopularRange,
          popularDate: activeExternalPopularDate,
          creatorService: activeCreatorService == CreatorArchiveService.all
              ? null
              : activeCreatorService.name,
          countSearchHidden: true,
        );
        if (!isCurrent() || result == null) return;
        final filtered = result.items;
        activeTranslatedQuery = null;
        activeExternalPage = targetPage;
        activeExternalHasNextPage = result.hasNextPage;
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
            blacklistRules: const [],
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
          final filtered = await _applyRustBlacklistIfNeeded(
            works,
            isCurrent: isCurrent,
          );
          if (!isCurrent()) return;
          activeExternalPage = targetPage;
          activeExternalHasNextPage = res['hasNextPage'] == true;
          activeExternalWorks = loadMore
              ? [...activeExternalWorks, ...filtered]
              : filtered;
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
    bool countSearchHidden = true,
  }) async {
    if (!isLiveBackend || works.isEmpty) {
      return works;
    }
    final sources = works.map((w) => w.sourceId).toSet();
    if (sources.length > 1) {
      final kept = <MediaWork>{};
      for (final source in sources) {
        kept.addAll(
          await _applyRustBlacklistIfNeeded(
            works.where((w) => w.sourceId == source).toList(),
            isCurrent: isCurrent,
            countSearchHidden: countSearchHidden,
          ),
        );
      }
      return works.where(kept.contains).toList();
    }
    final rules = externalMutedTags(sources.single);
    if (rules.isEmpty) return works;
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
        rules: rules,
        posts: payload,
      );
      final hiddenCount = (res['hiddenCount'] as num?)?.toInt() ?? 0;
      if (countSearchHidden && (isCurrent?.call() ?? true)) {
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
  final _resolvedWorks = PtiloLruMap<(String, String), MediaWork>(
    maxEntries: 200,
  );
  final _pendingWorks = <(String, String, int), Future<MediaWork>>{};
  int _sourceEpoch = 0;
  bool collectingSiteWorks = false;
  PtiloArtworkItem detailedArtwork(PtiloArtworkItem art) {
    final work = _resolvedWorks[(art.sourceId, art.id)];
    return work == null ? art : externalWorkToArtworkItem(work);
  }

  PtiloExternalDetailMedia? externalDetailMedia(PtiloArtworkItem art) =>
      _externalDetailMedia[(art.sourceId, art.id)];

  void _notifyExternalChange() => notifyListeners();

  Future<void> loadExternalArtworkDetailExtras(
    PtiloArtworkItem art, {
    VenireRequestScope? scope,
  }) => _loadExternalExtras(art, scope);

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
    final links = await PtiloQjsSiteBridge.invokeCapability(
      sourceId: art.sourceId,
      credentials: creds,
      baseUrl: baseUrl,
      method: 'buildWebLinks',
      arguments: {'postId': art.id, 'artist': art.artistId, 'tag': tag},
    );
    if (links != null) return links;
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
    final items = await externalDownloadItems(artworks);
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
    final width = (work.width ?? 0) > 0 ? work.width! : 0;
    final height = (work.height ?? 0) > 0 ? work.height! : 0;
    final videoUrls = ptiloExternalVideoUrls(work);
    final resolvedPageUrls = work.resolvedPageUrls;
    String artistLabel(String name) =>
        name.trim().isEmpty ? '' : '${name.trim()} [${work.sourceDisplayName}]';
    return PtiloArtworkItem(
      id: work.id,
      externalWork: work,
      title: work.title,
      translatedTitle: work.translatedTitle ?? work.title,
      artistId: work.artistId,
      artistName: artistLabel(work.artistName),
      translatedArtistName: artistLabel(
        work.translatedArtistName ?? work.artistName,
      ),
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
      sampleUrl: work.sampleUrl,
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

class _ExternalSourceSearchSnapshot {
  const _ExternalSourceSearchSnapshot({
    required this.creatorService,
    required this.feedMode,
    required this.sort,
    required this.rating,
    required this.popularRange,
    required this.popularDate,
    required this.blacklistHiddenCount,
    required this.fanoutStats,
    required this.translatedQuery,
    required this.works,
    required this.page,
    required this.hasNextPage,
    required this.error,
  });

  final CreatorArchiveService creatorService;
  final int feedMode;
  final String sort;
  final String rating;
  final String? popularRange;
  final String? popularDate;
  final int blacklistHiddenCount;
  final List<PtiloFanoutSourceStat> fanoutStats;
  final TranslatedSiteQuery? translatedQuery;
  final List<MediaWork> works;
  final int page;
  final bool hasNextPage;
  final String? error;
}

/// Extracts an upstream HTTP status code (e.g. 429, 403, 503) from an external
/// site error without exposing raw URLs or credentials.
int? ptiloExtractExternalHttpStatus(Object error) {
  final match = RegExp(
    r'\bHTTP\s+([1-5]\d\d)\b',
    caseSensitive: false,
  ).firstMatch(error.toString());
  return match == null ? null : int.tryParse(match.group(1)!);
}

/// Formats a safe, user-facing detail string for external site load failures
/// (e.g. `HTTP 429 (Too Many Requests)`), never leaking raw URLs or credentials.
String? ptiloDescribeExternalLoadError(Object error) {
  final status = ptiloExtractExternalHttpStatus(error);
  if (status != null) {
    return switch (status) {
      429 => 'HTTP 429 (Too Many Requests)',
      401 => 'HTTP 401 (Unauthorized)',
      403 => 'HTTP 403 (Forbidden)',
      503 => 'HTTP 503 (Service Unavailable)',
      _ => 'HTTP $status',
    };
  }
  final lower = error.toString().toLowerCase();
  if (lower.contains('source disabled')) return 'Source disabled';
  if (lower.contains('timed out') || lower.contains('timeout')) {
    return 'Request timed out';
  }
  if (lower.contains('network error') ||
      lower.contains('error sending request')) {
    return 'Network error';
  }
  return null;
}
