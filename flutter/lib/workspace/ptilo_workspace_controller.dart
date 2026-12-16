import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:venire_secure_store/venire_secure_store.dart';

import 'dart:async';

import 'ptilo_bookmark_similarity.dart';

import 'dart:convert';
import 'dart:developer' as developer;
import 'dart:io';

import 'package:flutter/material.dart';

import 'package:ptilo_flutter/features/downloads/ptilo_save_while_reading.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_site_credential_vault.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_site_strings.dart';

import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_notifications/venire_notifications.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_schema_catalog.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_network_direct/venire_network_direct.dart';
import 'package:venire_quick_review/venire_quick_review.dart';
import 'package:venire_gesture_commands/venire_gesture_commands.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';
import 'package:venire_shared_download/venire_shared_download.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

import 'package:ptilo_flutter/features/gesture/ptilo_gesture_commands.dart';
import 'package:ptilo_flutter/features/search/ptilo_booru_search_input.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_filter_policy.dart';
import 'package:ptilo_flutter/workspace/ptilo_external_sources_mixin.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_presentation_settings.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/discover/ptilo_recommend_history_controller.dart';
import 'package:ptilo_flutter/core/ptilo_lru_cache.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/core/ptilo_workspace_models.dart';
import 'package:ptilo_flutter/core/ptilo_source_capability_registry.dart';
import 'package:ptilo_flutter/workspace/ptilo_unified_filter.dart';
import 'package:ptilo_flutter/workspace/ptilo_rust_external_sources.dart';
import 'package:ptilo_flutter/workspace/ptilo_qjs_site_bridge.dart';
import 'package:ptilo_flutter/workspace/ptilo_sync_status_scope.dart';
import 'package:ptilo_flutter/features/settings/ptilo_pawchive_account_controller.dart';
import 'package:ptilo_flutter/workspace/ptilo_download_opener.dart';
import 'package:ptilo_flutter/workspace/ptilo_shared_download_site_bridge.dart';

export 'package:ptilo_flutter/core/ptilo_workspace_models.dart';
export 'package:ptilo_flutter/workspace/ptilo_unified_filter.dart';

part 'ptilo_workspace_controller_actions.dart';
part 'ptilo_workspace_download_enqueue.dart';
part 'ptilo_workspace_hydration.dart';
part 'ptilo_workspace_download_notify.dart';
part 'ptilo_workspace_sync_actions.dart';
part 'ptilo_workspace_user_actions.dart';
part 'ptilo_workspace_collection_loads.dart';
part 'ptilo_workspace_quick_review_actions.dart';
part 'ptilo_workspace_search_actions.dart';
part 'ptilo_workspace_search_bubbles.dart';
part 'ptilo_workspace_preview.dart';
part 'ptilo_workspace_local_ranking_run_actions.dart';
part 'ptilo_workspace_local_ranking_pages.dart';
part 'ptilo_workspace_reader_sources.dart';
part 'ptilo_workspace_bubble_loads.dart';
part 'ptilo_workspace_collection_filter.dart';
part 'ptilo_workspace_rust_review_bubbles.dart';
part 'ptilo_workspace_recommend_actions.dart';
part 'ptilo_workspace_external_artist_loads.dart';
part 'ptilo_workspace_artist_mix_loads.dart';
part 'ptilo_workspace_preset_gallery_actions.dart';
part 'ptilo_workspace_state_bridge.dart';
part 'ptilo_workspace_site_tags.dart';
part 'ptilo_workspace_browser_actions.dart';

final class PtiloWorkspaceController extends ChangeNotifier
    with PtiloExternalSourcesMixin, PtiloCardPresentationSettings {
  /// 站点账号 / API Key / Cookie 的钥匙串保管库。
  late final PtiloSiteCredentialVault siteCredentialVault;

  PtiloWorkspaceController({
    PtiloCoreClient? client,
    ContentSourceRegistry? sourceRegistry,
    PtiloSiteCredentialVault? siteCredentialVault,
    this.dispatcher,
  }) : _owner = null,
       client = client ?? PtiloCoreClient(),
       sourceRegistry = sourceRegistry ?? ContentSourceRegistry.instance {
    this.siteCredentialVault =
        siteCredentialVault ??
        PtiloSiteCredentialVault(
          secureStore: FlutterVenireSecureStore(),
          registry: this.sourceRegistry,
        );
    registerPtiloRustSources(this.sourceRegistry);
    PtiloQjsSiteBridge.ensureBuiltInPluginsRegistered();
    attachExternalSourceListener();
    // 唯一作品打开与下载入口：任何创作者页点作品/批量下载都进 Ptilo 详情页与下载队列。
    VenireCreatorPageHost.registerWorkOpener(_openHostedWork);
    VenireCreatorPageHost.registerWorksDownloader(_downloadHostedWorks);
    SharedDownloadSiteRegistry.instance.registerProvider(
      PtiloSharedDownloadSiteBridge(this),
    );
    gestureStore.addListener(_notifyWorkspaceListeners);
    bubbles.addListener(_discardClosedBubbleLoads);
    bubbles.addListener(_scheduleBubbleSave);
    _stateStoreSub = stateStore.stream.listen(_onCruxStateSnapshot);
    quickReview.onPersistError = (accountId, error) {
      if (!_disposed && _activeReviewAccountId == accountId) {
        lastBackendError = '$error';
        notifyListeners();
      }
    };
    if (!this.client.isLiveKotlinDaemon) _seedPreview();
  }

  final PtiloWorkspaceController? _owner;
  PtiloWorkspaceController get workspace => _owner ?? this;

  // A search surface owns its requests, never the app's global hosts or stores.
  PtiloWorkspaceController._search(PtiloWorkspaceController owner)
    : _owner = owner,
      client = owner.client,
      dispatcher = owner.dispatcher,
      sourceRegistry = owner.sourceRegistry {
    siteCredentialVault = owner.siteCredentialVault;
    attachExternalSourceListener();
  }

  final CapabilityDispatcher? dispatcher;
  @override
  final PtiloCoreClient client;
  late final VenireStateStore stateStore = client.createVenireStateStore();
  StreamSubscription<VenireStateSnapshot>? _stateStoreSub;
  List<VenireShadowDiff> lastStateShadowDiffs = const [];
  bool _disposed = false;
  late final similarity = PtiloBookmarkSimilarity(
    client,
    () => _disposed ? null : activeAccountId,
  );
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
  Timer? _coalescedNotifyTimer;
  int _notifyGeneration = 0;
  (int, int, List<PtiloArtworkItem>)? _knownPoolCache;

  static WorkspaceMemorySnapshot? _readWorkspaceMemorySnapshot() {
    try {
      final cache = PaintingBinding.instance.imageCache;
      final maxBytes = cache.maximumSizeBytes;
      if (maxBytes <= 0) return null;
      return WorkspaceMemorySnapshot(
        usedBytes: cache.currentSizeBytes,
        maxBytes: maxBytes,
      );
    } catch (_) {
      return null;
    }
  }

  void _scheduleCoalescedNotify() {
    if (_disposed || _coalescedNotifyTimer?.isActive == true) return;
    _coalescedNotifyTimer = Timer(const Duration(milliseconds: 16), () {
      _coalescedNotifyTimer = null;
      if (!_disposed) notifyListeners();
    });
  }

  @override
  void notifyListeners() {
    if (_disposed) return;
    _notifyGeneration++;
    _knownPoolCache = null;
    super.notifyListeners();
  }

  @override
  final ContentSourceRegistry sourceRegistry;
  late final WorkspaceBubbleController bubbles =
      _owner?.bubbles ??
      WorkspaceBubbleController(
        retentionConfig: const WorkspaceRetentionConfig(
          maxLiveWorkspaces: 4,
          maxRetainedCacheBytes: 48 * 1024 * 1024,
          highMemoryUsageRatio: 0.72,
          highMemoryTargetLiveCount: 2,
        ),
        memorySnapshotProvider: _readWorkspaceMemorySnapshot,
      );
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
  final sourceCapabilities = PtiloSourceCapabilityRegistry();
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
  bool loadingDiscoverShelves = false;

  List<PtiloArtworkItem> rankingItems = [];
  String? rankingDate;
  String? rankingNextCursor;
  bool loadingRanking = false;
  int _rankingLoadGeneration = 0;
  final _rankingPages = _LocalRankingPages();
  List<PtiloArtworkItem> localRankingItems = [];
  int localRankingTotalCount = 0;
  String localRankingSort = 'bookmarks';
  String localRankingKeyword = '';
  _RankingCollection? _rankingCollection;
  String? lastLocalRankingError;

  /// 最近一次采集任务（Rust `local_ranking.run.*`）。
  Map<String, Object?>? localRankingRun;

  /// 当前预设的采集配置（Rust `local_ranking.config.*`，存于预设 rawJson.collectionConfig）。
  Map<String, Object?>? localRankingConfig;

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
  int _autocompleteGeneration = 0;
  Timer? _autocompleteDebounce;
  List<String> autocompleteSuggestions = [];
  List<PtiloAutocompleteTag> autocompleteTagSuggestions = [];

  List<PtiloArtworkItem> remoteBookmarkItems = [];
  List<PtiloArtworkItem> externalBookmarkItems = [];
  int? _loadedBookmarkHistoryAccount;
  ({int accountId, Object token, Future<void> future})? _bookmarkHistoryRequest;
  List<PtiloBrowseHistoryItem> browseHistory = [];

  // ── 详情页与气泡工作区实时数据（有界 LRU，防止长时间看图/开气泡后 Heap 无限膨胀）──
  @override
  final PtiloLruMap<String, PtiloIllustDetail> detailCache = PtiloLruMap(
    maxEntries: 100,
  );
  @override
  final PtiloLruMap<String, List<PtiloIllustComment>> commentsCache =
      PtiloLruMap(maxEntries: 80);
  @override
  final PtiloLruMap<String, List<PtiloArtworkItem>> relatedCache = PtiloLruMap(
    maxEntries: 80,
  );
  final relatedNextCursorCache = PtiloLruMap<String, String?>(maxEntries: 80);
  bool loadingMoreRelated = false;
  final artistProfileCache = PtiloLruMap<String, PtiloUserDetail>(
    maxEntries: 60,
  );
  final artistIllustsCache = PtiloLruMap<String, List<PtiloArtworkItem>>(
    maxEntries: 32,
  );
  final artistIllustsNextCursorCache = PtiloLruMap<String, String?>(
    maxEntries: 32,
  );
  final artistMangaCache = PtiloLruMap<String, List<PtiloArtworkItem>>(
    maxEntries: 32,
  );
  final artistBookmarksCache = PtiloLruMap<String, List<PtiloArtworkItem>>(
    maxEntries: 24,
  );
  final artistNovelsCache = PtiloLruMap<String, List<PtiloArtworkItem>>(
    maxEntries: 24,
  );
  final externalArtistCaches = PtiloExternalArtistCaches();
  final artistTagsCache =
      PtiloLruMap<
        String,
        List<({String name, String? translatedName, int count})>
      >(maxEntries: 40);
  final artistRelatedCache = PtiloLruMap<String, List<PtiloUserSearchSummary>>(
    maxEntries: 40,
  );
  final Map<String, String?> artistActiveTagFilter = {};
  final Set<String> loadingArtistRelatedIds = {};
  final novelReadCache = PtiloLruMap<String, PtiloNovelRead>(maxEntries: 24);

  final Map<String, VenireTimelineConfig> timelineConfigsByDestination = {};

  @override
  void persistFeedLayoutMode(String destination, String mode) {
    _safeCall(() => client.setFeedLayoutModeRust(destination, mode));
  }

  // ── 收藏 / Keep / 稍后再看 / 屏蔽 / 本地标签池 / 账号 / 手势 ──
  late final Set<String> bookmarkedIds = _owner?.bookmarkedIds ?? {};
  late final ValueNotifier<int> bookmarkChanges =
      _owner?.bookmarkChanges ?? ValueNotifier<int>(0);
  final Set<int> keptIds = {};
  final Set<String> keptKeys = {};
  List<PtiloWatchLaterItem> watchLaterItems = [];
  @override
  List<String> mutedTags = [];
  final _siteTags = <String, Map<String, Set<String>>>{};
  int _tagGeneration = 0;
  Future<void> _tagWrites = Future.value();

  @override
  List<String> externalMutedTags(String source) =>
      tagsForSite(source, muted: true).toList();
  late final Set<int> mutedUserIds = _owner?.mutedUserIds ?? {};
  late final Set<int> mutedWorkIds = _owner?.mutedWorkIds ?? {};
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
  PtiloPawchiveAccountController? pawchiveAccount;
  VoidCallback? onFollowFailure;
  late final Set<String> favoriteTags = _owner?.favoriteTags ?? {};

  PtiloMediaLens mediaLens = PtiloMediaLens.all;
  PtiloRankingDimension activeRanking = PtiloRankingDimension.day;
  String secondaryKeyword = '';
  PtiloMediaLens secondaryMediaType = PtiloMediaLens.all;
  bool secondaryHideAi = false;
  bool secondaryHideBookmarked = false;
  int? secondaryMinBookmarks;

  @override
  String searchQuery = '';
  int searchMode = 0; // 0: 插画, 1: 画师, 2: 小说
  PtiloMediaLens searchMediaType = PtiloMediaLens.all;
  @override
  String searchSort = 'popular_desc';
  String searchTarget = 'partial';
  String searchUsersThreshold = 'none';
  int? searchMinBookmarks;
  String searchTimeRange = 'all';
  String? searchStartDate;
  String? searchEndDate;
  String? searchNoticeCode;
  String? _pendingSearchNoticeCode;
  String searchRatioPattern = 'all';
  String searchResolutionBucket = 'all';
  @override
  bool searchHideAi = false;
  @override
  bool searchHideR18 = false;
  bool searchHideBookmarked = false;
  bool searchApplyMutes = true;
  final List<({String id, String name})> searchArtistFilters = [];
  PtiloSearchProviderOverride searchEntryOverride =
      PtiloSearchProviderOverride.autoFollowWorkspace;
  PtiloSearchProviderOverride searchHistoryOverride =
      PtiloSearchProviderOverride.autoFollowWorkspace;
  final List<String> pinnedKeywords = [];
  final List<String> searchHistory = [];
  final Map<String, int> pinnedKeywordTimestamps = {};
  final Map<String, int> searchHistoryTimestamps = {};
  final List<PtiloSearchPreset> searchPresets = [];
  String? activeSearchPresetId;

  String downloadPathTemplate = '{source}/{artist}/{id}_{title}_p{page}.{ext}';
  String? previousPathTemplate;
  String defaultDownloadDir = '';
  List<PtiloDownloadTaskSummary> downloadTasks = [];
  String downloadDateGroupingMode = 'NONE';
  String downloadDateGroupingSource = 'DOWNLOADED';
  bool downloadCreateIllustSubfolder = false;
  bool downloadR18DivideSave = false;
  bool downloadAiDivideSave = false;
  bool downloadPageIndexFrom1 = true;
  bool downloadPadPageNumber = false;
  final Set<String> saveWhileReadingSites = <String>{};
  PtiloSettingsStore? saveWhileReadingSettingsStore;
  final Set<String> _saveWhileReadingInFlight = <String>{};
  bool _startupDownloadResumeTriggered = false;

  bool isSaveWhileReadingEnabled(String sourceId) {
    final normalizedSourceId = sourceId.trim().toLowerCase();
    if (normalizedSourceId.isEmpty) return false;
    final settingsStore = saveWhileReadingSettingsStore;
    return (settingsStore == null
            ? null
            : isPtiloSaveWhileReadingEnabled(
                settingsStore,
                normalizedSourceId,
              )) ??
        saveWhileReadingSites.contains(normalizedSourceId);
  }

  /// 切换单个站点的「边看边存」并写入持久化设置。
  Future<void> setSaveWhileReadingEnabled(
    String sourceId,
    bool enabled, {
    PtiloSettingsStore? settingsStore,
  }) async {
    final normalized = normalizePtiloSaveWhileReadingSiteId(sourceId);
    if (_disposed || normalized.isEmpty) return;
    if (enabled) {
      saveWhileReadingSites.add(normalized);
    } else {
      saveWhileReadingSites.remove(normalized);
    }
    notifyListeners();
    final effectiveSettingsStore =
        settingsStore ?? saveWhileReadingSettingsStore;
    if (effectiveSettingsStore != null) {
      await setPtiloSaveWhileReadingEnabled(
        effectiveSettingsStore,
        normalized,
        enabled,
      );
      return;
    }
    try {
      await client.setSetting(
        ptiloSaveWhileReadingSettingKey(normalized),
        enabled ? 'true' : 'false',
      );
    } catch (e) {
      debugPrint('Ptilo save-while-reading persist failed: $e');
    }
  }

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
  Timer? _pendingSyncRefreshDebounce;
  Timer? _syncPhaseResetTimer;
  DateTime? _lastSilentCloudSyncAt;

  /// 顶栏云同步图标的可视状态。
  PtiloSyncPhase syncPhase = PtiloSyncPhase.idle;

  /// 相对上次云同步基线尚未上传的记录数。
  int pendingSyncCount = 0;

  bool get cloudSyncConfigured => _cloudSyncConfigured;
  bool get cloudSyncing => _cloudSyncing;
  Future<void> Function()? beforeCloudSyncFlush;
  Future<void> Function()? onCloudSyncApplied;

  @override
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
  Future<void> hydrateFromBackend() => _hydrateWorkspace();

  /// 解析当前活跃账号的完整显示资料（优先 authStatus，缺失字段自动回退已登录账号表，避免空白与问号占位）。
  ({
    bool authenticated,
    int? userId,
    String displayName,
    String accountHandle,
    String avatarUrl,
    bool isPremium,
  })
  get resolvedActiveAccountProfile {
    final auth = authStatus;
    final authenticated = auth?.authenticated == true;
    final uid = auth?.activeUserId;
    PtiloAccountSummary? matched;
    if (uid != null && uid > 0) {
      for (final acc in accounts) {
        if (acc.userId == uid) {
          matched = acc;
          break;
        }
      }
    }
    matched ??= accounts.where((a) => a.isActive).firstOrNull;

    String firstNonEmpty(String? a, String? b, String fallback) {
      final ta = a?.trim() ?? '';
      if (ta.isNotEmpty) return ta;
      final tb = b?.trim() ?? '';
      if (tb.isNotEmpty) return tb;
      return fallback;
    }

    final resolvedUid = uid ?? matched?.userId;
    final displayName = authenticated
        ? firstNonEmpty(
            auth?.activeUserName,
            matched?.userName,
            resolvedUid != null ? 'UID $resolvedUid' : t.ptilo.pixiv_user,
          )
        : t.ptilo.not_signed_in_to_pixiv;
    final accountHandle = firstNonEmpty(
      auth?.activeUserAccount,
      matched?.userAccount,
      '',
    );
    final avatarUrl = firstNonEmpty(
      auth?.activeAvatarUrl,
      matched?.avatarUrl,
      '',
    );
    return (
      authenticated: authenticated,
      userId: resolvedUid,
      displayName: displayName,
      accountHandle: accountHandle,
      avatarUrl: avatarUrl,
      isPremium: matched?.isPremium ?? false,
    );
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
    loadingDiscoverShelves = true;
    notifyListeners();
    try {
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
    } finally {
      if (!_disposed) {
        loadingDiscoverShelves = false;
        notifyListeners();
      }
    }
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
    if (!sourceCapabilities.isPixivBacked(art.sourceId)) {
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
          detailCache[art.detailCacheKey] = detail;
          _scheduleCoalescedNotify();
        }
      }),
      _safeCall(() => client.getIllustComments(id)).then((comments) {
        if (comments != null && current()) {
          commentsCache[art.detailCacheKey] = comments;
          _scheduleCoalescedNotify();
        }
      }),
      _safeCall(() => client.getRelatedIllustrations(id, limit: 12))
          .then((related) {
            if (related != null && current()) {
              relatedCache[art.detailCacheKey] = _mapSummaries(related.items);
              relatedNextCursorCache[art.detailCacheKey] = related.nextCursor;
              _scheduleCoalescedNotify();
            }
          }),
    ]);
  }

  /// 分页加载更多相关推荐作品（对齐原版 `aec0be7bc`）。
  Future<void> loadMoreRelatedArtworks(PtiloArtworkItem art) async {
    // 外部来源的数字 nativeId 不得落入 Pixiv 相关推荐接口（同号冲突）。
    if (!sourceCapabilities.isPixivBacked(art.sourceId)) return;
    if (!isLiveBackend || art.numericId <= 0 || loadingMoreRelated) return;
    final cursor = relatedNextCursorCache[art.detailCacheKey];
    if (cursor == null || cursor.isEmpty) return;
    loadingMoreRelated = true;
    notifyListeners();
    try {
      final page = await client.getRelatedIllustrations(
        art.numericId,
        limit: 12,
        cursor: cursor,
      );
      final existing =
          relatedCache[art.detailCacheKey] ?? const <PtiloArtworkItem>[];
      final seen = {for (final a in existing) a.id};
      final merged = [
        ...existing,
        for (final item in _mapSummaries(page.items))
          if (seen.add(item.id)) item,
      ];
      relatedCache[art.detailCacheKey] = merged;
      relatedNextCursorCache[art.detailCacheKey] = page.nextCursor;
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

  List<PtiloArtworkItem> get visibleFeedArtworks {
    final base = activeRecommendList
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
    return filterCollectionWithUnified(
      scope: 'recommend',
      scopeKey: 'recommend',
      items: base,
    );
  }

  List<PtiloArtworkItem> get filteredRankingArtworks {
    final base =
        (rankingItems.isNotEmpty || isLiveBackend ? rankingItems : catalog)
            .where((art) {
              if (hideBookmarkedInRankings && bookmarkedIds.contains(art.id)) {
                return false;
              }
              if (isBlockedByAiShield(art)) return false;
              return true;
            })
            .toList(growable: false);
    final unified = collectionFilterFor('ranking');
    if (unified.isActive) {
      return filterCollectionWithUnified(
        scope: 'ranking',
        scopeKey: 'ranking',
        items: base,
        filter: unified,
      );
    }
    return base;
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
    final countSig =
        recommendItems.length ^
        (discoverHotItems.length << 4) ^
        (discoverMonthlyItems.length << 8) ^
        (rankingItems.length << 12) ^
        (followingItems.length << 16) ^
        (remoteSearchItems.length << 20) ^
        (remoteBookmarkItems.length << 24);
    final cached = _knownPoolCache;
    if (cached != null &&
        cached.$1 == _notifyGeneration &&
        cached.$2 == countSig) {
      return cached.$3;
    }
    final map = <String, PtiloArtworkItem>{};
    for (final list in [
      recommendItems,
      discoverHotItems,
      discoverMonthlyItems,
      rankingItems,
      followingItems,
      remoteSearchItems,
      remoteBookmarkItems,
      externalBookmarkItems,
      if (!isLiveBackend) catalog,
    ]) {
      for (final item in list) {
        map.putIfAbsent(item.id, () => item);
      }
    }
    final result = map.values.toList(growable: false);
    _knownPoolCache = (_notifyGeneration, countSig, result);
    return result;
  }

  /// 系统内存压力回调：驱动气泡 Rust LRU 紧急休眠、收缩非活跃数据缓存并清理空闲解码位图。
  void trimCachesUnderMemoryPressure() {
    if (_disposed) return;
    bubbles.trimUnderMemoryPressure(
      const WorkspaceMemorySnapshot(usedBytes: 95, maxBytes: 100),
    );
    final liveArtistIds = <String>{};
    final liveWorkIds = <String>{};
    for (final ws in bubbles.workspaces) {
      if (ws.dormant) continue;
      if (ws.artistId.isNotEmpty) liveArtistIds.add(ws.artistId);
      liveArtistIds.add(ws.workspaceId);
      liveWorkIds.addAll(ws.localDetailStack);
    }
    detailCache.trimTo(16, isProtected: liveWorkIds.contains);
    commentsCache.trimTo(16, isProtected: liveWorkIds.contains);
    relatedCache.trimTo(16, isProtected: liveWorkIds.contains);
    relatedNextCursorCache.trimTo(16, isProtected: liveWorkIds.contains);
    artistProfileCache.trimTo(12, isProtected: liveArtistIds.contains);
    artistIllustsCache.trimTo(8, isProtected: liveArtistIds.contains);
    artistIllustsNextCursorCache.trimTo(8, isProtected: liveArtistIds.contains);
    artistMangaCache.trimTo(8, isProtected: liveArtistIds.contains);
    artistBookmarksCache.trimTo(6, isProtected: liveArtistIds.contains);
    artistNovelsCache.trimTo(6, isProtected: liveArtistIds.contains);
    artistTagsCache.trimTo(12, isProtected: liveArtistIds.contains);
    artistRelatedCache.trimTo(8, isProtected: liveArtistIds.contains);
    novelReadCache.trimTo(6, isProtected: liveArtistIds.contains);
    trimExternalSourceSnapshotsUnderMemoryPressure();
    try {
      PaintingBinding.instance.imageCache.clear();
    } catch (_) {}
  }

  // ── 业务操作（直连 Rust / Kotlin 后端）──

  @override
  Future<void> onSearchSourceSelected(String sourceId) async {
    await reloadSearchHistoryForActiveSource();
    if (sourceId != 'pixiv' && sourceId != 'all_prisma') {
      unawaited(hydrateExternalFollowsAndBookmarks(sourceId: sourceId));
    }
  }

  @override
  Future<void> refreshSitePools() async {
    localPools = await client.listLocalPools();
    if (_disposed) return;
    notifyListeners();
    scheduleDebouncedCloudAutoSync();
  }

  void _openHostedWork(Object work, List<Object> all) {
    if (_disposed || work is! MediaWork) return;
    final service = work.creatorService?.name;
    if (service == null || work.artistId.isEmpty) return;
    final bubbleId = 'booru:${work.sourceId}:$service:${work.artistId}';
    openArtistBubble(bubbleId, work.artistName);
    openBubbleDetail(bubbleId, externalWorkToArtworkItem(work));
  }

  Future<void> _downloadHostedWorks(List<Object> works) async {
    if (_disposed) return;
    for (final work in works) {
      if (work is! MediaWork) continue;
      await enqueueDownload(externalWorkToArtworkItem(work));
    }
  }

  @override
  void dispose() {
    _disposed = true;
    _rankingCollection?.stop();
    pawchiveAccount?.settingsStore.removeListener(_applyCreatorFavorites);
    pawchiveAccount?.dispose();
    _coalescedNotifyTimer?.cancel();
    _autocompleteDebounce?.cancel();
    _bubbleSaveTimer?.cancel();
    _quickReviewAutoSyncDebounce?.cancel();
    _cloudAutoSyncDebounce?.cancel();
    _periodicCloudSyncTimer?.cancel();
    _pendingSyncRefreshDebounce?.cancel();
    _syncPhaseResetTimer?.cancel();
    detachExternalSourceListener();
    if (_owner == null) {
      SharedDownloadSiteRegistry.instance.unregisterProvider(
        PtiloSharedDownloadSiteBridge.kSiteId,
      );
      bookmarkChanges.dispose();
      VenireCreatorPageHost.registerWorkOpener(null);
      VenireCreatorPageHost.registerWorksDownloader(null);
      gestureStore.removeListener(_notifyWorkspaceListeners);
      gestureStore.dispose();
      bubbles.removeListener(_discardClosedBubbleLoads);
      bubbles.dispose();
      unawaited(_stateStoreSub?.cancel());
      unawaited(stateStore.dispose());
    }
    quickReview.dispose();
    bookmarkCue.dispose();
    super.dispose();
  }
}
