import 'package:venire_secure_store/venire_secure_store.dart';

import 'dart:async';
import 'dart:developer' as developer;

import 'package:flutter/material.dart';

import 'package:ptilo_flutter/features/settings/ptilo_site_credential_vault.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_network_direct/venire_network_direct.dart';
import 'package:venire_quick_review/venire_quick_review.dart';
import 'package:venire_gesture_commands/venire_gesture_commands.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

import 'package:ptilo_flutter/features/gesture/ptilo_gesture_commands.dart';
import 'package:ptilo_flutter/workspace/ptilo_external_sources_mixin.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_presentation_settings.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/discover/ptilo_recommend_history_controller.dart';
import 'package:ptilo_flutter/features/reader/ptilo_reader_handoff.dart'
    show buildPtiloMediaRequest;
import 'package:ptilo_flutter/core/ptilo_workspace_models.dart';

export 'package:ptilo_flutter/core/ptilo_workspace_models.dart';

part 'ptilo_workspace_controller_actions.dart';
part 'ptilo_workspace_sync_actions.dart';
part 'ptilo_workspace_collection_loads.dart';
part 'ptilo_workspace_quick_review_actions.dart';
part 'ptilo_workspace_search_actions.dart';
part 'ptilo_workspace_reader_sources.dart';
part 'ptilo_workspace_bubble_loads.dart';
part 'ptilo_workspace_collection_filter.dart';
part 'ptilo_workspace_rust_review_bubbles.dart';
part 'ptilo_workspace_recommend_actions.dart';
part 'ptilo_workspace_external_artist_loads.dart';
part 'ptilo_workspace_artist_mix_loads.dart';

final class PtiloWorkspaceController extends ChangeNotifier
    with PtiloExternalSourcesMixin, PtiloCardPresentationSettings {
  /// 站点账号 / API Key / Cookie 的钥匙串保管库。
  late final PtiloSiteCredentialVault siteCredentialVault;

  PtiloWorkspaceController({
    PtiloCoreClient? client,
    ContentSourceRegistry? sourceRegistry,
    PtiloSiteCredentialVault? siteCredentialVault,
    this.dispatcher,
  }) : client = client ?? PtiloCoreClient(),
       sourceRegistry = sourceRegistry ?? ContentSourceRegistry.instance {
    this.siteCredentialVault =
        siteCredentialVault ??
        PtiloSiteCredentialVault(
          secureStore: FlutterVenireSecureStore(),
          registry: this.sourceRegistry,
        );
    attachExternalSourceListener();
    gestureStore.addListener(_notifyWorkspaceListeners);
    bubbles.addListener(_discardClosedBubbleLoads);
    bubbles.addListener(() => this._scheduleBubbleSave());
    quickReview.onPersistError = (accountId, error) {
      if (!_disposed && _activeReviewAccountId == accountId) {
        lastBackendError = '$error';
        notifyListeners();
      }
    };
    if (!this.client.isLiveKotlinDaemon) {
      bookmarkedIds.addAll([
        for (final art in catalog)
          if (art.initialBookmarked) art.id,
      ]);
      keptIds.add(120002);
      keptKeys.add('pixiv:120002');
      mutedTags = ['R-18G'];
      followedArtistIds.addAll(const [
        'artist:ptilopsis',
        'artist:ink_leaf',
        'artist:maki',
      ]);
      favoriteTags.addAll([
        t.ptilo.ptilopsis,
        t.ptilo.impasto,
        t.ptilo.landscape_2,
      ]);
      pinnedKeywords.addAll([
        t.ptilo.ptilopsis,
        t.ptilo.impasto,
        t.ptilo.rainy_night,
      ]);
      searchHistory.addAll([
        t.ptilo.arknights,
        t.ptilo.landscape_2,
        t.ptilo.manga,
      ]);
      searchPresets.addAll(const [
        PtiloSearchPreset(
          id: 'preset_ptilopsis',
          name: '白面鸮 · 1000+',
          query: '白面鸮',
          unreadNewCount: 3,
          collectedCount: 128,
        ),
        PtiloSearchPreset(
          id: 'preset_arknights_landscape',
          name: '明日方舟 风景',
          query: '明日方舟 风景',
          autoCheckEnabled: false,
        ),
      ]);
      bubbles.openOrFocus(
        WorkspaceBubbleItem(
          workspaceId: 'artist:ptilopsis',
          displayTitle: t.ptilo.ptilopsis_artist,
          kind: WorkspaceBubbleKind.artist,
          itemCount: 18,
        ),
      );
      bubbles.openOrFocus(
        WorkspaceBubbleItem(
          workspaceId: 'novel:fuyunjian',
          displayTitle: t.ptilo.fuyun_jian_artbook,
          kind: WorkspaceBubbleKind.novel,
          progress: 0.64,
        ),
      );
      bubbles.unfocusToMain();
    }
  }

  final CapabilityDispatcher? dispatcher;
  final PtiloCoreClient client;
  bool _disposed = false;
  int _quickReviewLoadGeneration = 0;
  int? _quickReviewLoadedAccountId;
  int _bubbleLoadGeneration = 0;
  int? _bubblePersistAccountId;
  bool _restoringBubbles = false;
  bool restoreBubblesOnStartup = true;
  Timer? _bubbleSaveTimer;
  List<PtiloArtworkItem> quickReviewWorks = const [];
  final _bubbleRequests =
      <(String, PtiloArtistContent?), ({Object token, bool inBubble})>{};
  final _bubbleDetails =
      <(String, String), ({PtiloArtworkItem artwork, int page})>{};

  void _notifyWorkspaceListeners() => notifyListeners();
  @override
  final ContentSourceRegistry sourceRegistry;
  final WorkspaceBubbleController bubbles = WorkspaceBubbleController();
  final QuickReviewController quickReview = QuickReviewController(
    useStackMode: true,
  );
  final BookmarkArtistCueStore bookmarkCue = BookmarkArtistCueStore();

  /// 仅供无 JVM 离线预览 / Widget 测试回退使用；连接真实 Kotlin 守护进程后主列表 100% 来自后端。
  static const List<PtiloArtworkItem> catalog = ptiloOfflineFallbackCatalog;

  // ── 实时后端连接与数据状态 ──
  bool isBootstrapping = false;
  String? lastBackendError;
  PtiloCapabilities? capabilities;
  PtiloAuthStatus? authStatus;

  late final recommendHistory = PtiloRecommendHistoryController(client);
  bool autoLoadMoreRecommendations = false;
  bool noRefreshRecommendedArtists = true;
  List<PtiloArtworkItem> recommendItems = [];
  String? recommendNextCursor;
  bool loadingRecommend = false;

  List<PtiloArtworkItem> discoverHotItems = [];
  List<PtiloArtworkItem> discoverMonthlyItems = [];
  List<PtiloArtworkItem> discoverNewItems = [];
  List<PtiloTrendingTag> trendingTags = [];
  List<PtiloSpotlightArticle> spotlightArticles = [];

  List<PtiloArtworkItem> rankingItems = [];
  String? rankingDate;
  String? rankingNextCursor;
  bool loadingRanking = false;
  int _rankingLoadGeneration = 0;
  List<PtiloArtworkItem> localRankingItems = [];
  int localRankingTotalCount = 0;
  String localRankingSort = 'bookmarks';
  String localRankingKeyword = '';
  bool loadingLocalRanking = false;
  bool collectingLocalRanking = false;
  String? lastLocalRankingError;

  List<PtiloArtworkItem> followingItems = [];
  List<PtiloArtworkItem> followingNovelItems = [];
  String followingRestrict = 'all';
  String? followingNextCursor;
  String? followingNovelNextCursor;
  bool loadingFollowing = false;

  List<PtiloArtworkItem> remoteSearchItems = [];
  String? searchNextCursor;
  List<PtiloUserSearchSummary> remoteSearchUsers = [];
  String? searchUsersNextCursor;
  List<PtiloArtworkItem> remoteSearchNovels = [];
  String? searchNovelsNextCursor;
  bool loadingSearch = false;
  String? lastSearchError;
  int _searchGeneration = 0;
  List<String> autocompleteSuggestions = [];

  List<PtiloArtworkItem> remoteBookmarkItems = [];
  int? _loadedBookmarkHistoryAccount;
  ({int accountId, Object token, Future<void> future})? _bookmarkHistoryRequest;
  List<PtiloBrowseHistoryItem> browseHistory = [];

  // ── 详情页与气泡工作区实时数据 ──
  final Map<String, PtiloIllustDetail> detailCache = {};
  final Map<String, List<PtiloIllustComment>> commentsCache = {};
  final Map<String, List<PtiloArtworkItem>> relatedCache = {};
  final Map<String, String?> relatedNextCursorCache = {};
  bool loadingMoreRelated = false;
  final Map<String, PtiloUserDetail> artistProfileCache = {};
  final Map<String, List<PtiloArtworkItem>> artistIllustsCache = {};
  final Map<String, List<PtiloArtworkItem>> artistMangaCache = {};
  final Map<String, List<PtiloArtworkItem>> artistBookmarksCache = {};
  final Map<String, List<PtiloArtworkItem>> artistNovelsCache = {};
  final externalArtistCaches = PtiloExternalArtistCaches();
  final Map<String, List<({String name, String? translatedName, int count})>>
  artistTagsCache = {};
  final Map<String, List<PtiloUserSearchSummary>> artistRelatedCache = {};
  final Map<String, String?> artistActiveTagFilter = {};
  final Set<String> loadingArtistRelatedIds = {};
  final Map<String, PtiloNovelRead> novelReadCache = {};

  @override
  void persistFeedLayoutMode(String destination, String mode) {
    _safeCall(() => client.setFeedLayoutModeRust(destination, mode));
  }

  // ── 收藏 / Keep / 稍后再看 / 屏蔽 / 本地标签池 / 账号 / 手势 ──
  final Set<String> bookmarkedIds = {};
  final Set<int> keptIds = {};
  final Set<String> keptKeys = {};
  List<PtiloWatchLaterItem> watchLaterItems = [];
  List<String> mutedTags = [];
  final Set<int> mutedUserIds = {};
  final Set<int> mutedWorkIds = {};
  List<PtiloLocalPoolSummary> localPools = [];
  List<PtiloAccountSummary> accounts = [];
  late final PtiloGestureBackend gestureBackend = PtiloGestureBackend(
    client: client,
  );
  late final VenireGestureCommandStore gestureStore = VenireGestureCommandStore(
    backend: gestureBackend,
    actions: kPtiloGestureActionDefs,
    defaultEngineConfig: defaultPtiloGestureEngineConfig(),
  );
  List<PtiloGestureTemplate> gestureTemplates = [];
  PtiloGestureRecognition? lastGestureResult;
  final Set<String> followedArtistIds = {};
  final Set<String> favoriteTags = {};

  PtiloMediaLens mediaLens = PtiloMediaLens.all;
  PtiloRankingDimension activeRanking = PtiloRankingDimension.day;
  String secondaryKeyword = '';
  PtiloMediaLens secondaryMediaType = PtiloMediaLens.all;
  bool secondaryHideAi = false;
  bool secondaryHideBookmarked = false;
  int? secondaryMinBookmarks;

  String searchQuery = '';
  int searchMode = 0; // 0: 插画, 1: 画师, 2: 小说
  PtiloMediaLens searchMediaType = PtiloMediaLens.all;
  String searchSort = 'popular_desc';
  String searchTarget = 'partial';
  String searchUsersThreshold = 'none';
  int? searchMinBookmarks;
  String searchTimeRange = 'all';
  String searchRatioPattern = 'all';
  String searchResolutionBucket = 'all';
  bool searchHideAi = false;
  bool searchHideR18 = true;
  bool searchHideBookmarked = false;
  bool searchApplyMutes = true;
  final List<({String id, String name})> searchArtistFilters = [];
  PtiloSearchProviderOverride searchEntryOverride =
      PtiloSearchProviderOverride.autoFollowWorkspace;
  PtiloSearchProviderOverride searchHistoryOverride =
      PtiloSearchProviderOverride.autoFollowWorkspace;
  final List<String> pinnedKeywords = [];
  final List<String> searchHistory = [];
  final List<PtiloSearchPreset> searchPresets = [];
  String? activeSearchPresetId;

  String downloadPathTemplate = '{source}/{artist}/{id}_{title}_p{page}.{ext}';
  String? previousPathTemplate;
  List<PtiloDownloadTaskSummary> downloadTasks = [];
  String downloadDateGroupingMode = 'NONE';
  String downloadDateGroupingSource = 'DOWNLOADED';
  bool downloadCreateIllustSubfolder = false;
  bool downloadR18DivideSave = false;
  bool downloadAiDivideSave = false;
  bool downloadPageIndexFrom1 = true;
  bool downloadPadPageNumber = false;
  bool deleteAiIllust = false;
  int aiBlockStrength = 0;
  bool aiBlockExemptFollowedAuthors = true;
  bool aiTagAssistEnabled = true;
  bool hideBookmarkedInRankings = false;
  bool hideBookmarkedInRecommend = false;
  bool hideBookmarkedInSearch = false;
  bool bookmarkPrivateByDefault = false;
  bool bookmarkAllowUnbookmark = true;
  bool bookmarkAutoFollowAfterStar = false;
  bool bookmarkAutoDownloadAfterStar = false;
  bool bookmarkShowCardButton = true;
  int novelFilterMinTextLength = 0;
  int novelFilterMaxTextLength = 0;
  int novelFilterMaxTagNameLength = 0;

  bool translationEnabled = true;
  PtiloTranslationDisplayStyle translationStyle =
      PtiloTranslationDisplayStyle.sideBySide;
  bool danmakuSpamFilterEnabled = true;
  final Set<DanmakuSource> danmakuSources = {
    DanmakuSource.comments,
    DanmakuSource.tags,
  };
  final Map<String, List<String>> customCommentsByWorkId = {};
  DirectTransportConfig directNetworkConfig = const DirectTransportConfig();
  bool silentAutoRestoreProgress = true;
  String? lastSyncStatus;
  Map<String, String> get gestureBindings =>
      gestureStore.bindingSummaryBySymbol;

  bool _cloudSyncing = false;
  bool _cloudSyncConfigured = false;
  bool _autoSyncEnabled = false;
  int _autoSyncIntervalMinutes = 60;
  Timer? _quickReviewAutoSyncDebounce;
  Timer? _cloudAutoSyncDebounce;
  Timer? _periodicCloudSyncTimer;
  DateTime? _lastSilentCloudSyncAt;
  Future<void> Function()? beforeCloudSyncFlush;
  Future<void> Function()? onCloudSyncApplied;

  bool get isLiveBackend => client.isLiveKotlinDaemon;

  List<PtiloArtworkItem> _mapNovelSummaries(List<PtiloNovelSummary> list) {
    final muteSet = mutedTags.toSet();
    final mapped = <PtiloArtworkItem>[];
    for (final dto in list) {
      if (dto.isBookmarked) bookmarkedIds.add('novel:${dto.id}');
      mapped.add(
        PtiloArtworkItem.fromNovelSummary(
          dto,
          followedArtistIds: followedArtistIds,
          bookmarkedIds: bookmarkedIds,
          mutedTags: muteSet,
        ),
      );
    }
    return mapped;
  }

  List<PtiloArtworkItem> _mapSummaries(List<PtiloIllustSummary> list) {
    final muteSet = mutedTags.toSet();
    final mapped = <PtiloArtworkItem>[];
    for (final dto in list) {
      if (dto.isBookmarked) bookmarkedIds.add(dto.id.toString());
      mapped.add(
        PtiloArtworkItem.fromSummary(
          dto,
          followedArtistIds: followedArtistIds,
          bookmarkedIds: bookmarkedIds,
          mutedTags: muteSet,
        ),
      );
    }
    return mapped;
  }

  /// 初始化并从纯血 Kotlin 后端拉取真实账号、发现货架、推荐流、本地存储状态。
  Future<void> hydrateFromBackend() async {
    isBootstrapping = true;
    lastBackendError = null;
    notifyListeners();

    try {
      await client.connect();
      capabilities = await client.getCapabilities();
      authStatus = await _safeCall(() => client.getAuthStatus());
      final loadedAccounts = await _safeCall(() => client.listAccounts());
      accounts = loadedAccounts ?? accounts;
      if (loadedAccounts != null) await syncQuickReviewForActiveAccount();
      final activeAid = activeAccountId;
      final remoteKeepKeys = await _safeCall(
        () => client.listKeptKeys(accountId: activeAid),
      );
      keptKeys.clear();
      keptIds.clear();
      if (remoteKeepKeys != null) {
        keptKeys.addAll(remoteKeepKeys);
        for (final key in remoteKeepKeys) {
          if (key.startsWith('pixiv:')) {
            final parsed = int.tryParse(key.substring('pixiv:'.length));
            if (parsed != null) keptIds.add(parsed);
          }
        }
      }
      final remoteWatchLater = await _safeCall(
        () => client.listWatchLater(accountId: activeAid),
      );
      watchLaterItems = remoteWatchLater ?? const [];
      for (final dest in const [
        'discover',
        'following',
        'artist',
        'library',
        'watchLater',
        'r18',
        'search',
        'ranking',
        'recommendations',
        'recommendationHistory',
      ]) {
        final layoutRes = await _safeCall(
          () => client.getFeedLayoutModeRust(dest),
        );
        final modeName = layoutRes?['layoutMode'] as String?;
        if (modeName != null) {
          for (final m in PtiloFeedLayoutMode.values) {
            if (m.name == modeName) {
              layoutModesByDestination[dest] = m;
              break;
            }
          }
        }
      }
      final mutes = await _safeCall(() => client.getMutes());
      if (mutes != null) {
        mutedTags = mutes.tags;
        mutedUserIds
          ..clear()
          ..addAll(mutes.userIds);
        mutedWorkIds
          ..clear()
          ..addAll(mutes.workIds);
      }
      localPools = await _safeCall(() => client.listLocalPools()) ?? localPools;
      gestureTemplates =
          await _safeCall(() => client.listGestureTemplates()) ??
          gestureTemplates;
      await _safeCall(() => gestureStore.hydrate());
      downloadTasks =
          await _safeCall(() => client.listDownloadTasks()) ?? downloadTasks;
      browseHistory =
          await _safeCall(() => client.listBrowseHistory()) ?? browseHistory;
      await hydrateSearchAndPresetsFromBackend();
      // 站点登录凭据只存钥匙串，启动时回灌 registry（对齐 Prisma CredentialStore）。
      await _safeCall(() => siteCredentialVault.hydrate());

      if (isLiveBackend) {
        await Future.wait([
          restoreRecommendations(),
          _loadDiscoverShelves(),
          loadRankingFeed(activeRanking, refresh: true),
        ]);
      }
    } catch (e) {
      lastBackendError = '$e';
    } finally {
      isBootstrapping = false;
      notifyListeners();
    }
  }

  Future<T?> _safeCall<T>(Future<T> Function() fn) async {
    try {
      return await fn();
    } catch (error, stack) {
      developer.log(
        '_safeCall swallowed error',
        name: 'PtiloWorkspaceController',
        error: error,
        stackTrace: stack,
      );
      return null;
    }
  }

  /// A shelf refresh must not rehydrate other tabs and replace their pages.
  Future<void> refreshDiscoverShelves() => _loadDiscoverShelves();

  Future<void> _loadDiscoverShelves() async {
    final accountId = activeAccountId;
    final results = await Future.wait([
      _safeCall(() => client.getTrendingTags()),
      _safeCall(() => client.getRankingFeed(mode: 'day', limit: 24)),
      _safeCall(() => client.getRankingFeed(mode: 'month', limit: 24)),
      _safeCall(() => client.getNewIllusts(limit: 20)),
      _safeCall(() => client.getSpotlightArticles(limit: 10)),
    ]);

    if (_disposed || activeAccountId != accountId) return;
    final tags = results[0] as List<PtiloTrendingTag>?;
    if (tags != null && tags.isNotEmpty) trendingTags = tags;

    final hot = results[1] as PtiloPagedResult<PtiloIllustSummary>?;
    if (hot != null && hot.items.isNotEmpty) {
      discoverHotItems = _mapSummaries(hot.items);
    }

    final monthly = results[2] as PtiloPagedResult<PtiloIllustSummary>?;
    if (monthly != null && monthly.items.isNotEmpty) {
      discoverMonthlyItems = _mapSummaries(monthly.items);
    }

    final newest = results[3] as PtiloPagedResult<PtiloIllustSummary>?;
    if (newest != null && newest.items.isNotEmpty) {
      discoverNewItems = _mapSummaries(newest.items);
    }

    final spots = results[4] as PtiloPagedResult<PtiloSpotlightArticle>?;
    if (spots != null && spots.items.isNotEmpty) {
      spotlightArticles = spots.items;
    }
    notifyListeners();
  }

  Future<void> loadRankingFeed(
    PtiloRankingDimension dim, {
    bool refresh = false,
  }) async {
    activeRanking = dim;
    if (!isLiveBackend) {
      notifyListeners();
      return;
    }
    if (!refresh && loadingRanking) return;
    final gen = ++_rankingLoadGeneration;
    loadingRanking = true;
    if (refresh) rankingNextCursor = null;
    notifyListeners();
    try {
      final page = await client.getRankingFeed(
        mode: dim.apiMode,
        date: rankingDate,
        limit: 30,
        cursor: refresh ? null : rankingNextCursor,
      );
      if (_disposed || gen != _rankingLoadGeneration) return;
      final mapped = _mapSummaries(page.items);
      rankingItems = refresh ? mapped : [...rankingItems, ...mapped];
      rankingNextCursor = page.nextCursor;
    } catch (e) {
      if (!_disposed && gen == _rankingLoadGeneration) lastBackendError = '$e';
    } finally {
      if (!_disposed && gen == _rankingLoadGeneration) {
        loadingRanking = false;
        notifyListeners();
      }
    }
  }

  Future<void> loadFollowingFeed({
    bool refresh = false,
    String? restrict,
  }) async {
    if (restrict != null) followingRestrict = restrict;
    if (!isLiveBackend || loadingFollowing) return;
    loadingFollowing = true;
    notifyListeners();
    try {
      final results = await Future.wait([
        _safeCall(
          () => client.getFollowingFeed(
            restrict: followingRestrict,
            limit: 30,
            cursor: refresh ? null : followingNextCursor,
          ),
        ),
        _safeCall(
          () => client.getFollowingNovels(
            restrict: followingRestrict,
            limit: 30,
            cursor: refresh ? null : followingNovelNextCursor,
          ),
        ),
      ]);
      final illustPage = results[0] as PtiloPagedResult<PtiloIllustSummary>?;
      if (illustPage != null) {
        final mapped = _mapSummaries(illustPage.items);
        followingItems = refresh ? mapped : [...followingItems, ...mapped];
        followingNextCursor = illustPage.nextCursor;
      }
      final novelPage = results[1] as PtiloPagedResult<PtiloNovelSummary>?;
      if (novelPage != null) {
        final mappedNovels = _mapNovelSummaries(novelPage.items);
        followingNovelItems = refresh
            ? mappedNovels
            : [...followingNovelItems, ...mappedNovels];
        followingNovelNextCursor = novelPage.nextCursor;
      }
    } catch (e) {
      lastBackendError = '$e';
    } finally {
      loadingFollowing = false;
      notifyListeners();
    }
  }

  Future<void> loadArtworkDetailExtras(PtiloArtworkItem art) async {
    if (art.sourceId != 'pixiv') {
      await loadExternalArtworkDetailExtras(art);
      return;
    }
    if (!isLiveBackend || art.numericId <= 0) return;
    final id = art.numericId;
    final accountId = activeAccountId;
    bool current() => !_disposed && activeAccountId == accountId;
    await Future.wait([
      _safeCall(() => client.getIllustrationDetail(id)).then((detail) {
        if (detail != null && current()) {
          detailCache[art.id] = detail;
          notifyListeners();
        }
      }),
      _safeCall(() => client.getIllustComments(id)).then((comments) {
        if (comments != null && current()) {
          commentsCache[art.id] = comments;
          notifyListeners();
        }
      }),
      _safeCall(() => client.getRelatedIllustrations(id, limit: 12))
          .then((related) {
            if (related != null && current()) {
              relatedCache[art.id] = _mapSummaries(related.items);
              relatedNextCursorCache[art.id] = related.nextCursor;
              notifyListeners();
            }
          }),
    ]);
  }

  /// 分页加载更多相关推荐作品（对齐原版 `aec0be7bc`）。
  Future<void> loadMoreRelatedArtworks(PtiloArtworkItem art) async {
    if (!isLiveBackend || art.numericId <= 0 || loadingMoreRelated) return;
    final cursor = relatedNextCursorCache[art.id];
    if (cursor == null || cursor.isEmpty) return;
    loadingMoreRelated = true;
    notifyListeners();
    try {
      final page = await client.getRelatedIllustrations(
        art.numericId,
        limit: 12,
        cursor: cursor,
      );
      final existing = relatedCache[art.id] ?? const <PtiloArtworkItem>[];
      final seen = {for (final a in existing) a.id};
      final merged = [
        ...existing,
        for (final item in _mapSummaries(page.items))
          if (seen.add(item.id)) item,
      ];
      relatedCache[art.id] = merged;
      relatedNextCursorCache[art.id] = page.nextCursor;
    } catch (e) {
      lastBackendError = '$e';
    } finally {
      loadingMoreRelated = false;
      notifyListeners();
    }
  }

  // ── 统一数据源 Getter（真实后端优先，离线回环回退 sample catalog）──

  List<PtiloArtworkItem> get activeRecommendList =>
      recommendItems.isNotEmpty || isLiveBackend ? recommendItems : catalog;

  List<PtiloArtworkItem> get activeHotShelfList =>
      discoverHotItems.isNotEmpty || isLiveBackend ? discoverHotItems : catalog;

  List<PtiloArtworkItem> get activeMonthlyShelfList =>
      discoverMonthlyItems.isNotEmpty || isLiveBackend
      ? discoverMonthlyItems
      : catalog.reversed.toList(growable: false);

  bool isArtworkMuted(PtiloArtworkItem art) {
    if (art.numericId > 0 && mutedWorkIds.contains(art.numericId)) return true;
    if (art.numericArtistId > 0 && mutedUserIds.contains(art.numericArtistId)) {
      return true;
    }
    if (mutedTags.isEmpty) return false;
    final lowerMuted = {for (final m in mutedTags) m.trim().toLowerCase()};
    return art.tags.any((t) => lowerMuted.contains(t.trim().toLowerCase()));
  }

  /// 调用 Rust `mute.filter_works` 按浏览场景过滤作品列表（含大小写不敏感标签、译名、用户与作品屏蔽）。
  Future<List<PtiloArtworkItem>> filterArtworksWithRustMute(
    String context,
    List<PtiloArtworkItem> items,
  ) async {
    if (items.isEmpty) return items;
    final payload = [
      for (final art in items)
        {
          'id': art.numericId,
          'authorId': art.numericArtistId,
          'tags': art.tags,
        },
    ];
    final res = await _safeCall(
      () => client.filterWorksByMuteContext(context: context, items: payload),
    );
    final keptList = res?['items'];
    if (keptList is! List) {
      return items.where((a) => !isArtworkMuted(a)).toList(growable: false);
    }
    final keptIds = {
      for (final e in keptList)
        if (e is Map && e['id'] != null) '${e['id']}',
    };
    return items
        .where((a) => keptIds.contains('${a.numericId}'))
        .toList(growable: false);
  }

  static const _kAiHintTags = <String>{
    'ai',
    'ai-generated',
    'aiイラスト',
    'ai生成',
    'novelai',
    'stable diffusion',
    'midjourney',
  };

  bool isBlockedByAiShield(PtiloArtworkItem art) {
    if (aiBlockExemptFollowedAuthors &&
        followedArtistIds.contains(art.artistId)) {
      return false;
    }
    if (!deleteAiIllust && aiBlockStrength <= 0) return false;
    if (art.isAi) return true;
    if (aiBlockStrength >= 1 && aiTagAssistEnabled) {
      return art.tags.any(
        (tag) => _kAiHintTags.contains(tag.trim().toLowerCase()),
      );
    }
    return false;
  }

  String resolveDownloadOutputPath(
    PtiloArtworkItem art, {
    int pageIndex = 0,
    DateTime? now,
  }) {
    final date = now ?? DateTime.now();
    final y = date.year.toString().padLeft(4, '0');
    final m = date.month.toString().padLeft(2, '0');
    final d = date.day.toString().padLeft(2, '0');
    final prefix = <String>[];
    if (downloadR18DivideSave && art.isR18) prefix.add('R18');
    if (downloadAiDivideSave && art.isAi) prefix.add('AI');
    switch (downloadDateGroupingMode) {
      case 'YEAR':
        prefix.add(y);
      case 'YEAR_MONTH':
        prefix.addAll([y, m]);
      case 'YEAR_MONTH_DAY':
        prefix.addAll([y, m, d]);
    }
    if (downloadCreateIllustSubfolder) {
      prefix.add('${art.id}_${art.title}');
    }
    final effectivePage = downloadPageIndexFrom1 ? pageIndex + 1 : pageIndex;
    final pageStr = downloadPadPageNumber
        ? effectivePage.toString().padLeft(2, '0')
        : '$effectivePage';
    final fileName = downloadPathTemplate
        .replaceAll('{source}', art.sourceId)
        .replaceAll('{artist}', art.artistName)
        .replaceAll('{id}', art.id)
        .replaceAll('{title}', art.title)
        .replaceAll('{page}', pageStr)
        .replaceAll('{ext}', 'png');
    return prefix.isEmpty ? fileName : '${prefix.join('/')}/$fileName';
  }

  List<PtiloArtworkItem> get visibleFeedArtworks => activeRecommendList
      .where((art) {
        if (isArtworkMuted(art)) return false;
        if (isBlockedByAiShield(art)) return false;
        if (hideBookmarkedInRecommend && bookmarkedIds.contains(art.id)) {
          return false;
        }
        if (mediaLens == PtiloMediaLens.all) return true;
        if (mediaLens == PtiloMediaLens.illust) {
          return art.mediaType != PtiloMediaLens.novel;
        }
        return art.mediaType == mediaLens;
      })
      .toList(growable: false);

  List<PtiloArtworkItem> get filteredRankingArtworks {
    final base = rankingItems.isNotEmpty || isLiveBackend
        ? rankingItems
        : catalog;
    return base
        .where((art) {
          if ((secondaryHideBookmarked || hideBookmarkedInRankings) &&
              bookmarkedIds.contains(art.id)) {
            return false;
          }
          if ((secondaryHideAi && art.isAi) || isBlockedByAiShield(art)) {
            return false;
          }
          if (secondaryMediaType != PtiloMediaLens.all &&
              art.mediaType != secondaryMediaType) {
            return false;
          }
          if (secondaryMinBookmarks != null &&
              art.bookmarkCount < secondaryMinBookmarks!) {
            return false;
          }
          final kw = secondaryKeyword.trim().toLowerCase();
          if (kw.isNotEmpty) {
            final match =
                art.title.toLowerCase().contains(kw) ||
                art.artistName.toLowerCase().contains(kw) ||
                art.tags.any((t) => t.toLowerCase().contains(kw));
            if (!match) return false;
          }
          return true;
        })
        .toList(growable: false);
  }

  List<PtiloArtworkItem> get activeFollowingList {
    if (isLiveBackend) {
      if (followingNovelItems.isEmpty) return followingItems;
      if (followingItems.isEmpty) return followingNovelItems;
      final merged = <PtiloArtworkItem>[];
      final maxLen = followingItems.length > followingNovelItems.length
          ? followingItems.length
          : followingNovelItems.length;
      for (var i = 0; i < maxLen; i++) {
        if (i < followingItems.length) merged.add(followingItems[i]);
        if (i < followingNovelItems.length) merged.add(followingNovelItems[i]);
      }
      return merged;
    }
    return catalog
        .where(
          (a) =>
              followedArtistIds.contains(a.artistId) ||
              a.mediaType == PtiloMediaLens.novel,
        )
        .toList(growable: false);
  }

  List<PtiloArtworkItem> get activeBookmarkList {
    if (isLiveBackend && remoteBookmarkItems.isNotEmpty) {
      return remoteBookmarkItems;
    }
    final all = <String, PtiloArtworkItem>{
      for (final a in catalog) a.id: a,
      for (final a in recommendItems) a.id: a,
      for (final a in discoverHotItems) a.id: a,
      for (final a in rankingItems) a.id: a,
    };
    return [
      for (final id in bookmarkedIds)
        if (all.containsKey(id)) all[id]!,
    ];
  }

  List<PtiloArtworkItem> get knownArtworksPool {
    final map = <String, PtiloArtworkItem>{};
    for (final list in [
      recommendItems,
      discoverHotItems,
      discoverMonthlyItems,
      rankingItems,
      followingItems,
      remoteSearchItems,
      remoteBookmarkItems,
      if (!isLiveBackend) catalog,
    ]) {
      for (final item in list) {
        map.putIfAbsent(item.id, () => item);
      }
    }
    return map.values.toList(growable: false);
  }

  // ── 业务操作（直连 Rust / Kotlin 后端）──

  /// 全局记录单页已读（供详情页、多图轮播、回顾与收藏统一调用，1:1 对齐原版 `QuickReviewActivityStore.recordSeenPage`）。
  void recordArtworkPageSeen(
    PtiloArtworkItem art,
    int pageIndex, {
    int? totalPages,
  }) {
    if (isLiveBackend && !quickReviewReady) return;
    final detailPages = detailCache[art.id]?.pageUrls.length ?? 0;
    final resolvedTotal =
        totalPages ?? (detailPages > 0 ? detailPages : art.pageCount);
    quickReview.recordSeenPage(
      art.id,
      pageIndex,
      pageCount: resolvedTotal < 1 ? 1 : resolvedTotal,
    );
  }

  Future<void> toggleBookmark(PtiloArtworkItem art) async {
    final wasBookmarked = bookmarkedIds.contains(art.id);
    if (wasBookmarked && !bookmarkAllowUnbookmark) {
      return;
    }
    if (wasBookmarked) {
      bookmarkedIds.remove(art.id);
    } else {
      bookmarkedIds.add(art.id);
      if (!isLiveBackend || quickReviewReady) {
        final detailPages = detailCache[art.id]?.pageUrls.length ?? 0;
        final resolvedTotal = detailPages > 0 ? detailPages : art.pageCount;
        quickReview.recordBookmarked(
          art.id,
          pageCount: resolvedTotal < 1 ? 1 : resolvedTotal,
        );
      }
    }
    notifyListeners();
    if (art.numericId > 0) {
      await _safeCall(
        () => wasBookmarked
            ? client.removeBookmark(art.numericId)
            : client.addBookmark(
                art.numericId,
                restrict: bookmarkPrivateByDefault ? 'private' : 'public',
              ),
      );
    }
    if (!wasBookmarked) {
      if (bookmarkAutoFollowAfterStar &&
          art.artistId.isNotEmpty &&
          !followedArtistIds.contains(art.artistId)) {
        await toggleFollowArtist(art.artistId);
      }
      if (bookmarkAutoDownloadAfterStar) {
        await enqueueDownload(art);
      }
    }
  }

  Future<String?> loginWithRefreshToken(String refreshToken) async {
    try {
      await client.loginWithRefreshToken(refreshToken.trim());
      await hydrateFromBackend();
      return null;
    } catch (e) {
      return '$e';
    }
  }

  Future<PtiloPkceLoginStart?> startPkceLogin() =>
      _safeCall(() => client.startPkceLogin());

  Future<String?> completePkceLogin({
    required String codeOrCallbackUrl,
    required String codeVerifier,
  }) async {
    try {
      await client.completePkceLogin(
        codeOrCallbackUrl: codeOrCallbackUrl.trim(),
        codeVerifier: codeVerifier,
      );
      await hydrateFromBackend();
      return null;
    } catch (e) {
      return '$e';
    }
  }

  Future<void> toggleFollowArtist(String artistId) async {
    final wasFollowed = followedArtistIds.contains(artistId);
    if (wasFollowed) {
      followedArtistIds.remove(artistId);
    } else {
      followedArtistIds.add(artistId);
    }
    notifyListeners();
    final raw = artistId.startsWith('artist:')
        ? artistId.substring('artist:'.length)
        : artistId;
    final uid = int.tryParse(raw);
    if (uid != null && uid > 0) {
      await _safeCall(
        () => wasFollowed ? client.unfollowUser(uid) : client.followUser(uid),
      );
    }
  }

  @override
  Future<void> onSearchSourceSelected(String sourceId) async {
    await reloadSearchHistoryForActiveSource();
  }

  Future<void> toggleFavoriteTag(String tag) async {
    final clean = tag.trim();
    if (clean.isEmpty) return;
    if (favoriteTags.contains(clean)) {
      favoriteTags.remove(clean);
    } else {
      favoriteTags.add(clean);
    }
    notifyListeners();
    if (isLiveBackend) {
      await _safeCall(() => client.toggleFavoriteTagRust(clean));
      scheduleDebouncedCloudAutoSync();
    }
  }

  void setMediaLens(PtiloMediaLens lens) {
    mediaLens = lens;
    notifyListeners();
  }

  @override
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
    localPools = await client.listLocalPools();
    notifyListeners();
    scheduleDebouncedCloudAutoSync();
  }

  @override
  void dispose() {
    _disposed = true;
    _bubbleSaveTimer?.cancel();
    _quickReviewAutoSyncDebounce?.cancel();
    _cloudAutoSyncDebounce?.cancel();
    _periodicCloudSyncTimer?.cancel();
    detachExternalSourceListener();
    gestureStore.removeListener(_notifyWorkspaceListeners);
    gestureStore.dispose();
    bubbles.removeListener(_discardClosedBubbleLoads);
    bubbles.dispose();
    quickReview.dispose();
    bookmarkCue.dispose();
    super.dispose();
  }
}
