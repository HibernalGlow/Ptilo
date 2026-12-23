import '../features/discover/ptilo_site_home.dart';
import '../features/telegram/ptilo_telegram_page.dart';
import '../features/x/ptilo_x_page.dart';
import 'ptilo_site_protocol.dart';

import 'dart:async';

import '../features/library/ptilo_similarity_page.dart';
import '../shell/ptilo_site_strings.dart';

import 'dart:ui' show AppExitType, ViewFocusEvent, ViewFocusState;

import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';

import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_sync_status_scope.dart';
import 'package:flutter/services.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';
import 'package:venire_side_detail/venire_side_detail.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_and_workspace_views.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_live_host.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_presentation.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_toolbar_config.dart';
import 'package:ptilo_flutter/features/detail/ptilo_side_detail_settings.dart';
import 'package:ptilo_flutter/features/discover/ptilo_discover_view.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_dock_customization_dialog.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_extra_dialogs.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_extra_pages_and_panes.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_feed_density_popover.dart';
import 'package:ptilo_flutter/features/gesture/ptilo_gesture_commands.dart';
import 'package:ptilo_flutter/features/library/ptilo_keep_view.dart';
import 'package:ptilo_flutter/features/library/ptilo_library_and_following_views.dart';
import 'package:ptilo_flutter/features/library/ptilo_pawchive_creators_view.dart';
import 'package:ptilo_flutter/features/library/ptilo_watch_later_view.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/discover/ptilo_social_feed_layout.dart';
import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/shell/ptilo_standalone_site_shell.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/shell/ptilo_page_badge.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_host.dart';
import 'package:ptilo_flutter/shell/ptilo_window_startup_scheduler.dart';
import 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_control_dial.dart';
import 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_page.dart';
import 'package:ptilo_flutter/core/ptilo_lru_cache.dart';
import 'package:ptilo_flutter/core/ptilo_performance.dart';
import 'package:ptilo_flutter/core/ptilo_retained_surface.dart';
import 'package:ptilo_flutter/features/reader/ptilo_feed_navigation_controls.dart';
import 'package:ptilo_flutter/features/reader/ptilo_reader_collection.dart';
import 'package:ptilo_flutter/features/reader/ptilo_reader_handoff.dart';
import 'package:ptilo_flutter/features/me/ptilo_me_page.dart';
import 'package:ptilo_flutter/features/discover/ptilo_ranking_and_search_views.dart';
import 'package:ptilo_flutter/features/discover/ptilo_recommend_view.dart';
import 'package:ptilo_flutter/features/discover/ptilo_recommendation_paging.dart';
import 'package:ptilo_flutter/features/discover/ptilo_recommendation_history_page.dart';
import 'package:ptilo_flutter/features/discover/ptilo_recommended_artists_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_pawchive_account_controller.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_view.dart';
import 'package:ptilo_flutter/features/web_media/ptilo_browser_tab_view.dart';
import 'package:ptilo_flutter/core/ptilo_theme_sync.dart';
import 'package:ptilo_flutter/shell/ptilo_structural_back_policy.dart';
import 'package:ptilo_flutter/core/ptilo_ui_strings_scope.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_utility_views.dart'
    show PtiloDownloadsView, PtiloStatsView;
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/workspace/ptilo_breeze_site_adapter.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_flutter/workspace/ptilo_qjs_site_bridge.dart';
import 'package:ptilo_flutter/workspace/ptilo_novel_body_loader.dart';
import 'package:ptilo_flutter/shell/ptilo_active_site_scope.dart';
import 'package:ptilo_flutter/shell/ptilo_direct_site_catalog.dart';
import 'package:ptilo_flutter/shell/ptilo_site_archetype.dart';
import 'package:ptilo_flutter/shell/ptilo_site_logo.dart';
import 'package:ptilo_flutter/shell/ptilo_ui_layout_mode.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_entry_placement.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher_state.dart';

part 'ptilo_mobile_recommend_feed.dart';
part 'ptilo_workspace_navigation.dart';
part 'ptilo_workspace_sites.dart';
part 'ptilo_workspace_frame.dart';
part 'ptilo_workspace_surfaces.dart';
part 'ptilo_workspace_reader_presentation.dart';
part 'ptilo_quick_hub_overlay.dart';

/// Ptilo 高保真 1:1 交互工作台（ADR-0011）：
/// - 后端 100% 接入 `PtiloCoreClient`（纯血 Kotlin / CMP 兼容核心）；
/// - 完整区分「发现货架（热门标签 / 当前最热 / 本月精选 / 最新 / Pixivision）」与
///   「推荐瀑布流（真瀑布流 + 长按密度与卡片风格面板 + 多图轮播 + 翻页）」；
/// - 全部 11 个主导航 Tab、三态侧栏、气泡工作区、便当详情与真实弹簧 `StackReviewEngine`。
class PtiloInteractiveWorkspace extends StatefulWidget {
  const PtiloInteractiveWorkspace({
    super.key,
    required this.dispatcher,
    this.client,
    this.settingsStore,
    this.embedded = false,
    this.siteWindowKey,
  });

  final CapabilityDispatcher dispatcher;
  final PtiloCoreClient? client;
  final PtiloSettingsStore? settingsStore;

  /// 作为宿主泳道嵌入式面板运行（紧凑顶部标签条，无侧栏）。
  final bool embedded;

  /// Canonical site key when this subtree is hosted in a dedicated site window.
  final String? siteWindowKey;

  @override
  State<PtiloInteractiveWorkspace> createState() =>
      _PtiloInteractiveWorkspaceState();
}

class _PtiloInteractiveWorkspaceState extends State<PtiloInteractiveWorkspace>
    with RestorationMixin, WidgetsBindingObserver {
  late final PtiloWorkspaceController _controller;
  void _onSettingsPersisted() {
    final scheduler = PtiloWindowStartupScheduler.instance;
    final siteKey = widget.siteWindowKey;
    final isForegroundWindow = siteKey == null
        ? scheduler.foregroundSiteKey == null
        : scheduler.isForegroundSite(siteKey);
    if (isForegroundWindow) _controller.scheduleDebouncedCloudAutoSync();
  }

  late final PtiloSettingsStore _settingsStore;
  late final PtiloBreezeSiteSyncService _breezeSiteSync;
  late final PtiloWorkspaceRegistryController _workspaceRegistry;
  late final PtiloFeedNavigationCoordinator _mobileRecommendNav;
  List<PtiloArtworkItem> _mobileRecommendWorks = const [];
  bool _viewportIdentityReady = false;
  bool _registryReady = false;
  String? _siteWindowError;
  Future<void>? _galleryStartup;
  Widget? _lastGallery;
  Widget? _lastTelegram;
  Widget? _lastX;

  // These keys move the same subtree when the surrounding chrome changes.
  final _workspaceBodyKey = GlobalKey();
  final _mainTabsKey = GlobalKey();
  final _bubbleHostKey = GlobalKey();
  final _telegramBubbleHostKey = GlobalKey();
  final _xBubbleHostKey = GlobalKey();
  final _recommendLayouts = <bool>{};
  bool _visitedPixivRecommend = false;
  final _visitedPluginHomes =
      <
        String,
        ({
          String workspaceId,
          String sourceId,
          GlobalKey<PtiloSiteHomeState> key,
        })
      >{};
  final _workspaceRuntimeSnapshots =
      PtiloLruMap<String, _PtiloWorkspaceRuntimeSnapshot>(maxEntries: 8);
  final _siteSurfaceLastUsedAt = <String, int>{};
  int _siteSurfaceAccessTick = 0;
  bool _visitedRecommendR18 = false;
  bool _visitedPawchiveCreators = false;
  bool _telegramBrowserActive = false;
  bool _xBrowserActive = false;

  final _tabName = RestorableString(PtiloTab.discover.name);
  bool _hasRestoredTab = false;
  bool _startupTabApplied = false;
  int _userTabSelectionGeneration = 0;
  PtiloTab get _activeTab =>
      PtiloTab.values.asNameMap()[_tabName.value] ?? PtiloTab.discover;
  set _activeTab(PtiloTab tab) => _tabName.value = tab.name;

  @override
  String get restorationId => widget.embedded
      ? 'ptilo_panel'
      : widget.siteWindowKey == null
      ? 'ptilo_workspace'
      : 'ptilo_site_${widget.siteWindowKey}';

  String? get _windowSessionKey => widget.siteWindowKey == null
      ? null
      : 'site-window:${widget.siteWindowKey}';

  @override
  void restoreState(RestorationBucket? oldBucket, bool initialRestore) {
    final hadRestoredTab = bucket?.contains('active_tab') ?? false;
    _hasRestoredTab = hadRestoredTab;
    registerForRestoration(_tabName, 'active_tab');
    registerForRestoration(_recommendR18, 'recommend_r18');
    registerForRestoration(_mobileSegment, 'recommend_mobile_segment');
    // 冷启动直接进入当前工作空间配置的默认首页 Tab。
    // Flutter 侧未启用状态恢复时 `_tabName` 始终回到 discover，必须在此显式覆盖；
    // 若用户已提前手动切过 Tab，则尊重用户抢先操作不再覆盖。
    if (!hadRestoredTab && _userTabSelectionGeneration == 0) {
      final startupTab = resolvePtiloWorkspaceHomeTab(
        _workspaceRegistry.activeWorkspace ??
            PtiloWorkspaceDef.defaultPresets().first,
      );
      if (startupTab != null) _tabName.value = startupTab.name;
    }
  }

  final List<PtiloTab> _tabHistory = [];
  final _recommendR18 = RestorableBool(false);
  bool get _showRecommendR18 => _recommendR18.value;
  set _showRecommendR18(bool value) => _recommendR18.value = value;
  bool _showingExitConfirmation = false;
  bool _nestedBackConsumed = false;
  bool _sidebarExpanded = true;
  final _mobileSegment = RestorableInt(0);
  int get _mobileSegmentIndex => _mobileSegment.value;
  set _mobileSegmentIndex(int value) => _mobileSegment.value = value;
  final _tabDetails = <PtiloTab, _PtiloTabDetailStack>{};
  final _tabDetailHostKeys = <PtiloTab, GlobalKey>{};
  PtiloArtworkItem? get _selectedDetail =>
      _tabDetails[_activeTab]?.active.artwork;
  bool _detailSidebarPlaceholderClosed = false;
  double? _placeholderSidebarWidth;

  bool _detailTabSupportsDetail(PtiloTab tab) => switch (tab) {
    PtiloTab.recommend ||
    PtiloTab.discover ||
    PtiloTab.ranking ||
    PtiloTab.following ||
    PtiloTab.search ||
    PtiloTab.library ||
    PtiloTab.keep ||
    PtiloTab.watchLater ||
    PtiloTab.quickReview ||
    PtiloTab.downloads => true,
    PtiloTab.stats ||
    PtiloTab.me ||
    PtiloTab.settings ||
    PtiloTab.browser => false,
  };

  void _updateWorkspace(VoidCallback update) => setState(update);

  void _closeTabDetail(PtiloTab tab) => _closeActiveTabDetail(tab);

  void _closeActiveTabDetail(PtiloTab tab) => setState(() {
    final stack = _tabDetails[tab];
    if (stack == null) return;
    if (stack.closeActive()) {
      _tabDetails.remove(tab);
    }
  });

  void _closeAllTabDetails(PtiloTab tab) =>
      setState(() => _tabDetails.remove(tab));

  void _selectTabDetailById(PtiloTab tab, String tabId) => setState(() {
    _tabDetails[tab]?.selectById(tabId);
  });

  void _closeTabDetailById(PtiloTab tab, String tabId) => setState(() {
    final stack = _tabDetails[tab];
    if (stack == null) return;
    if (stack.closeById(tabId)) {
      _tabDetails.remove(tab);
    }
  });

  void _closeOtherTabDetails(PtiloTab tab, String tabId) => setState(() {
    _tabDetails[tab]?.closeOthersById(tabId);
  });

  void _closeTabDetailsToRight(PtiloTab tab, String tabId) => setState(() {
    _tabDetails[tab]?.closeToRightById(tabId);
  });

  void _reorderTabDetails(PtiloTab tab, int oldIndex, int newIndex) =>
      setState(() {
        _tabDetails[tab]?.moveTab(oldIndex, newIndex);
      });

  void _updateActiveTabDetailPage(PtiloTab tab, int page) {
    _tabDetails[tab]?.updateActivePage(page);
  }

  PtiloArtworkItem? _resolveAdjacentTabDetailArtwork(PtiloTab tab, int delta) {
    final stack = _tabDetails[tab];
    if (stack == null || delta == 0) return null;
    if (stack.tabs.length > 1) {
      final targetIdx = stack.activeIndex + delta;
      if (targetIdx < 0 || targetIdx >= stack.tabs.length) return null;
      return stack.tabs[targetIdx].artwork;
    }
    final current = stack.active.artwork;
    final pool = _controller.knownArtworksPool
        .where((item) => item.mediaType != PtiloMediaLens.novel)
        .toList(growable: false);
    final currentIdx = pool.indexWhere(
      (item) => item.id == current.id && item.sourceId == current.sourceId,
    );
    if (currentIdx < 0) return null;
    final targetIdx = currentIdx + delta;
    if (targetIdx < 0 || targetIdx >= pool.length) return null;
    return pool[targetIdx];
  }

  bool _canStepTabDetail(PtiloTab tab, int delta) =>
      _resolveAdjacentTabDetailArtwork(tab, delta) != null;

  void _stepTabDetail(PtiloTab tab, int delta) {
    final stack = _tabDetails[tab];
    if (stack == null || delta == 0) return;
    if (stack.tabs.length > 1) {
      final targetIdx = stack.activeIndex + delta;
      if (targetIdx < 0 || targetIdx >= stack.tabs.length) return;
      setState(() => stack.activeIndex = targetIdx);
      return;
    }
    final nextArt = _resolveAdjacentTabDetailArtwork(tab, delta);
    if (nextArt == null) return;
    _openDetailInTab(tab, nextArt, preserveExistingTabs: false);
  }

  void _updatePlaceholderSidebarWidth(double delta, double fallbackWidth) {
    setState(() {
      final current = _placeholderSidebarWidth ?? fallbackWidth;
      _placeholderSidebarWidth = (current + delta).clamp(280.0, 820.0);
    });
  }

  void _collapseDetailSidebarPlaceholder() {
    setState(() => _detailSidebarPlaceholderClosed = true);
  }

  int _libraryTargetSection = 0;
  int _reviewIndex = 0;

  void _openLibrarySection(int sectionIndex) {
    if (sectionIndex == 1) {
      _onSelectTab(PtiloTab.keep);
      return;
    }
    if (sectionIndex == 2) {
      _onSelectTab(PtiloTab.watchLater);
      return;
    }
    setState(() => _libraryTargetSection = sectionIndex);
    _onSelectTab(PtiloTab.library);
  }

  bool _dismissedTopNotice = false;
  bool _quickHubOpen = false;
  int _quickHubLayout = 0; // 0: 双列, 1: 扇形, 2: 分层
  double _lastViewportWidth = 1024.0;

  PtiloUiLayoutMode get _uiLayoutMode => PtiloUiLayoutMode.fromStorage(
    _settingsStore.stringValue(kPtiloUiLayoutModeKey, 'AUTO'),
  );

  void _setUiLayoutMode(PtiloUiLayoutMode next, {bool showToast = false}) {
    unawaited(
      _settingsStore.setValue(kPtiloUiLayoutModeKey, next.storageValue),
    );
    if (!showToast || !mounted) return;
    final isPhoneAfter = next.resolveIsPhone(_lastViewportWidth);
    final message = switch (next) {
      PtiloUiLayoutMode.mobile =>
        '已切换为移动端 UI（${PtiloUiLayoutMode.shortcutHint} 可随时切回）',
      PtiloUiLayoutMode.desktop =>
        '已切换为桌面端 UI（${PtiloUiLayoutMode.shortcutHint} 可随时切回）',
      PtiloUiLayoutMode.auto =>
        isPhoneAfter ? '已切回移动端 UI（跟随窗口宽度自动适配）' : '已切回桌面端 UI（跟随窗口宽度自动适配）',
    };
    VenireToast.show(context, message);
  }

  void _quickToggleUiLayoutMode([double? actualWidth]) {
    final width = actualWidth ?? _lastViewportWidth;
    final next = _uiLayoutMode.quickToggle(actualWidth: width);
    _setUiLayoutMode(next, showToast: true);
  }

  @visibleForTesting
  void setQuickHubOpenForTest(bool open) {
    if (_quickHubOpen != open) {
      setState(() => _quickHubOpen = open);
    }
  }

  @visibleForTesting
  void selectTabForTest(PtiloTab tab) => _onSelectTab(tab);

  @visibleForTesting
  PtiloWorkspaceController get controllerForTest => _controller;

  void _syncBubbleRestoreSetting() {
    _controller.autoLoadMoreRecommendations = _settingsStore.boolValue(
      'browsing.autoLoadMoreRecommendations',
      false,
    );
    _controller.noRefreshRecommendedArtists = !_settingsStore.boolValue(
      'browsing.recommendedArtistsRefreshOnEnter',
      false,
    );
    applyHydratedSettingsToController(
      settingsStore: _settingsStore,
      controller: _controller,
    );
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) _tombstoneSiteSurfaces();
    });
  }

  void _configureImageCacheBudget() {
    final cache = PaintingBinding.instance.imageCache;
    if (cache.maximumSizeBytes <= (100 << 20)) {
      final isDesktop =
          defaultTargetPlatform == TargetPlatform.macOS ||
          defaultTargetPlatform == TargetPlatform.windows ||
          defaultTargetPlatform == TargetPlatform.linux;
      cache.maximumSizeBytes = isDesktop ? (256 << 20) : (160 << 20);
      cache.maximumSize = isDesktop ? 500 : 300;
    }
  }

  @override
  void initState() {
    super.initState();
    _configureImageCacheBudget();
    WidgetsBinding.instance.addObserver(this);
    _controller = PtiloWorkspaceController(
      client: widget.client,
      dispatcher: widget.dispatcher,
    );
    _settingsStore =
        widget.settingsStore ?? PtiloSettingsStore(client: _controller.client);
    _controller.saveWhileReadingSettingsStore = _settingsStore;
    PtiloQjsSiteBridge.attachNetworkSettingsStore(_settingsStore, owner: this);
    _breezeSiteSync = PtiloBreezeSiteSyncService(
      settingsStore: _settingsStore,
      sourceRegistry: _controller.sourceRegistry,
    )..attach();
    _mobileRecommendNav = PtiloFeedNavigationCoordinator(
      workspaceController: _controller,
      streamKey: 'recommend:all',
      settingsStore: _settingsStore,
      itemsProvider: () => _mobileRecommendWorks,
      onRequestMore: () async {
        final before = _controller.visibleFeedArtworks.length;
        await _controller.loadRecommendFeed();
        return _controller.visibleFeedArtworks.length > before;
      },
    );
    _controller.bindCreatorFavorites(
      PtiloPawchiveAccountController(settingsStore: _settingsStore),
    );
    _controller.similarity.onMatch = () {
      if (!mounted) return;
      final s = siteStrings(context);
      ScaffoldMessenger.maybeOf(context)?.showSnackBar(
        SnackBar(
          content: Text(s.similarFound),
          action: SnackBarAction(
            label: s.similarReview,
            onPressed: () {
              if (mounted) showBookmarkSimilarity(context, _controller);
            },
          ),
        ),
      );
    };
    _controller.similarity.onFailure = () {
      if (mounted) {
        VenireToast.show(context, siteStrings(context).similarFailure);
      }
    };
    _controller.onFollowFailure = () {
      if (mounted) {
        ScaffoldMessenger.maybeOf(context)
            ?.showSnackBar(SnackBar(content: Text(context.t.ptilo.failed)));
      }
    };
    _controller.gestureBackend.attachSettingsStore(_settingsStore);
    _workspaceRegistry = PtiloWorkspaceRegistryController(
      client: _controller.client,
    );
    _syncBubbleRestoreSetting();
    _settingsStore.addListener(_syncBubbleRestoreSetting);
    _settingsStore.addSettingsPersistListener(this, _onSettingsPersisted);
    _controller.beforeCloudSyncFlush = _settingsStore.flushSettingsWrites;
    _controller.onCloudSyncApplied = () async {
      if (!mounted) return;
      await Future.wait([
        _settingsStore.hydrate(),
        _workspaceRegistry.refresh(),
      ]);
      if (!mounted) return;
      applyHydratedSettingsToController(
        settingsStore: _settingsStore,
        controller: _controller,
      );
    };
    PtiloQuickReviewControlConfigStore.instance.attachSettingsStore(
      _settingsStore,
      owner: this,
    );
    unawaited(PtiloQuickReviewControlConfigStore.instance.ensureHydrated());
    final settingsHydration = _settingsStore.ensureHydrated().then((_) {
      if (!mounted) return;
      applyHydratedSettingsToController(
        settingsStore: _settingsStore,
        controller: _controller,
      );
      unawaited(_controller.gestureStore.hydrate());
      // 旧版明文 booru.site.<id>.* 迁入钥匙串后清空，并回灌 registry。
      unawaited(
        _controller.siteCredentialVault.hydrate(legacyStore: _settingsStore),
      );
    });
    unawaited(_startSites(settingsHydration));
    // 延迟优化：首帧后静默预热 Rossi 图片阅读器与 Fushi 小说阅读器引擎，消除首次打开冷启动等待。
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted && widget.siteWindowKey == null) {
        VenireImageReaderHost.prewarm(context);
        VenireNovelReaderHost.prewarm(context);
      }
    });
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    final foregroundSiteKey =
        PtiloWindowStartupScheduler.instance.foregroundSiteKey;
    final isForegroundWindow = widget.siteWindowKey == null
        ? foregroundSiteKey == null
        : foregroundSiteKey == widget.siteWindowKey;
    if (state == AppLifecycleState.resumed && isForegroundWindow) {
      unawaited(
        _controller.syncQuickReviewCloudSilently(requireAutoEnabled: true),
      );
    }
  }

  @override
  void didChangeViewFocus(ViewFocusEvent event) {
    if (!mounted || View.maybeOf(context)?.viewId != event.viewId) return;
    final scheduler = PtiloWindowStartupScheduler.instance;
    final siteKey = widget.siteWindowKey;
    if (event.state == ViewFocusState.focused) {
      if (siteKey == null) {
        scheduler.prioritizeHomeWindow();
      } else {
        scheduler.prioritizeSite(siteKey);
      }
    } else if (siteKey != null && scheduler.isForegroundSite(siteKey)) {
      scheduler.prioritizeHomeWindow();
    }
  }

  @override
  void didHaveMemoryPressure() {
    _controller.trimCachesUnderMemoryPressure();
    _workspaceRuntimeSnapshots.trimTo(
      2,
      isProtected: (id) => id == _workspaceRegistry.activeWorkspaceId,
    );
    _tombstoneSiteSurfaces(
      memorySnapshot: const WorkspaceMemorySnapshot(
        usedBytes: 95,
        maxBytes: 100,
      ),
    );
  }

  @override
  void dispose() {
    PtiloWindowStartupScheduler.instance.cancelOwner(this);
    _breezeSiteSync.dispose();
    PtiloQjsSiteBridge.detachNetworkSettingsStore(_settingsStore, owner: this);
    WidgetsBinding.instance.removeObserver(this);
    _controller.beforeCloudSyncFlush = null;
    _controller.onCloudSyncApplied = null;
    PtiloQuickReviewControlConfigStore.instance.detachSettingsStore(
      _settingsStore,
      owner: this,
    );
    _settingsStore.removeSettingsPersistListener(this);
    _settingsStore.removeListener(_syncBubbleRestoreSetting);
    if (widget.settingsStore == null) _settingsStore.dispose();
    _workspaceRegistry.dispose();
    _tabName.dispose();
    _recommendR18.dispose();
    _mobileSegment.dispose();
    _mobileRecommendNav.dispose();
    _controller.dispose();
    super.dispose();
  }

  Future<void> _handoffToRossiReader(PtiloArtworkItem art, {int page = 0}) =>
      _openRossiWork(art, page: page);

  /// 从卡片右键/长按直接移交 Rossi 阅读器，跳过详情页；
  /// 多图作品若列表仅带首图，先轻量拉取完整分页再移交，失败时回退列表已有图片。
  Future<void> _handoffArtworkDirectToRossi(
    PtiloArtworkItem art, {
    int page = 0,
  }) async {
    if (art.mediaType == PtiloMediaLens.novel) return;
    var detail = _controller.detailCache[art.detailCacheKey];
    final needsFullPages =
        detail == null &&
        _controller.isLiveBackend &&
        _controller.sourceCapabilities.isPixivBacked(art.sourceId) &&
        art.numericId > 0 &&
        art.pageCount > 1 &&
        art.resolvedMediaUrls.length < art.pageCount;
    if (needsFullPages) {
      try {
        final fetched = await _controller.client
            .getIllustrationDetail(art.numericId)
            .timeout(const Duration(seconds: 4));
        if (mounted) {
          _controller.detailCache[art.detailCacheKey] = fetched;
        }
        detail = fetched;
      } catch (_) {
        // 回退到卡片已有的预览/原图列表。
      }
    }
    if (!mounted) return;
    await _openRossiWork(art, page: page, detail: detail);
  }

  /// 测试入口：直接驱动图片/漫画打开 Rossi 阅读器组件（带会话委托与历史隔离）。
  @visibleForTesting
  Future<void> handoffForTest(PtiloArtworkItem art, {int page = 0}) =>
      _openRossiWork(art, page: page);

  Future<CapabilityResult?> _openRossiWork(
    PtiloArtworkItem art, {
    int page = 0,
    MediaReaderCollection? collection,
    PtiloIllustDetail? detail,
    OpenMediaRequest? requestOverride,
  }) async {
    unawaited(_controller.recordBrowseHistory(art));
    var effectiveOverride = requestOverride;
    if (effectiveOverride == null && isVenireBreezeSourceId(art.sourceId)) {
      final detailed = _controller.detailedArtwork(art);
      var work = detailed.externalWork;
      if (work == null || work.chapters.isEmpty) {
        final source = _controller.sourceRegistry.byId(art.sourceId);
        if (source != null) {
          try {
            work = await source.fetchWorkDetail(art.id);
          } catch (_) {}
        }
      }
      if (work != null && work.chapters.isNotEmpty) {
        try {
          effectiveOverride = await buildPtiloBreezeChapterReadRequest(
            art: detailed,
            work: work,
            chapterIndex: page,
            controller: _controller,
            onOpenTag: _openTagSearch,
          );
        } catch (e) {
          if (mounted) {
            VenireToast.show(
              context,
              e is BreezePluginAuthRequiredException
                  ? e.message
                  : '加载章节失败：$e',
              tone: VenireTone.warning,
            );
          }
          return null;
        }
      }
      if (!mounted) return null;
    }
    final result = await handoffIllustToRossi(
      context: context,
      dispatcher: widget.dispatcher,
      art: art,
      // State.context 在工作台创建的 VenireViewportScope 之上。
      inSwimlane: widget.embedded,
      detail: detail ?? _controller.detailCache[art.detailCacheKey],
      client: _controller.client,
      collection: collection,
      page: effectiveOverride != null ? 0 : page,
      requestOverride: effectiveOverride,
      // 视频也交给同一条阅读器泳道；详情接口拿到的附件可能比列表更全。
      videoUrls:
          _controller
              .externalDetailMedia(art)
              ?.videoUrls
              .toList(growable: false) ??
          const <String>[],
      sessionDelegate: buildPtiloReaderSessionDelegate(
        _controller,
        art,
        onOpenTag: _openTagSearch,
      ),
    );
    if (result?.success == true &&
        _controller.isSaveWhileReadingEnabled(art.sourceId)) {
      unawaited(_controller.enqueueSaveWhileReading(art));
    }
    return result;
  }

  /// 测试入口：直接驱动小说打开 Fushi 小说阅读器组件（自动挂载 Rust 缓存与会话委托）。
  @visibleForTesting
  Future<void> handoffNovelForTest({
    required String novelId,
    required String title,
    required String contentText,
    String? authorName,
    String? seriesId,
    String? seriesTitle,
  }) async {
    // 入口只拿到简介/标题时经 `novel.read` 取真实正文；失败直接提示，不拿标题凑数。
    final r = await ensurePtiloNovelBody(_controller, novelId);
    if (!mounted) return;
    final read = r.read;
    if (read == null) {
      VenireToast.show(
        context,
        'novel.read 失败：${r.error}',
        tone: VenireTone.error,
      );
      return;
    }
    await handoffNovelToFushi(
      context: context,
      dispatcher: widget.dispatcher,
      novelId: novelId,
      title: title,
      contentText: read.text.trim(),
      authorName: authorName,
      seriesId: seriesId ?? read.seriesId?.toString(),
      seriesTitle: seriesTitle ?? read.seriesTitle,
      client: _controller.client,
      accountId: _controller.activeAccountId,
      embeddedImageUrls: read.embeddedImageUrls,
      sessionDelegate: buildPtiloNovelSessionDelegate(
        _controller,
        novelId: novelId,
        title: title,
        authorName: authorName ?? '',
        onOpenTag: _openTagSearch,
      ),
    );
  }

  void _openDetail(PtiloArtworkItem art, {int page = 0}) =>
      _openDetailInTab(_activeTab, art, page: page);

  void _openDetailInTab(
    PtiloTab tab,
    PtiloArtworkItem art, {
    int page = 0,
    bool preserveExistingTabs = false,
  }) {
    unawaited(_controller.recordBrowseHistory(art));
    if (art.mediaType == PtiloMediaLens.novel &&
        _settingsStore.boolValue(
          'novelReader.novelListDirectToReader',
          false,
        )) {
      handoffNovelForTest(
        novelId: art.id,
        title: art.title,
        contentText: art.caption.isNotEmpty ? art.caption : art.title,
        authorName: art.artistName,
        seriesTitle: art.seriesTitle,
      );
      return;
    }
    // 进入作品详情时再做一次幂等预热与配色同步，保证点击看图瞬间直出首帧。
    VenireImageReaderHost.prewarm(context);
    setState(() {
      _detailSidebarPlaceholderClosed = false;
      final existing = _tabDetails[tab];
      if (existing == null) {
        _tabDetails[tab] = _PtiloTabDetailStack(art, page: page);
      } else if (preserveExistingTabs || existing.tabs.length > 1) {
        existing.openOrReuse(art, page: page);
      } else {
        _tabDetails[tab] = _PtiloTabDetailStack(art, page: page);
      }
    });
  }

  void _openTagSearch(String tag) {
    final clean = tag.trim().replaceFirst(RegExp(r'^#+'), '').trim();
    _controller.setSearchQuery(
      clean.isEmpty ? tag.trim() : clean,
      triggerExternal: false,
    );
    _controller.executeRemoteSearch(refresh: true);
    _onSelectTab(PtiloTab.search);
  }

  /// 按 `navigation.tagSearchInBubble` 设置决定标签菜单搜索走浮动搜索气泡还是内联搜索页（GAP-SET-006）。
  void _openTagSearchInBubble(String tag) {
    if (!_settingsStore.boolValue('navigation.tagSearchInBubble', true)) {
      _openTagSearch(tag);
      return;
    }
    final clean = tag.trim().replaceFirst(RegExp(r'^#+'), '').trim();
    _controller.setSearchQuery(
      clean.isEmpty ? tag.trim() : clean,
      triggerExternal: false,
    );
    _controller.executeRemoteSearch(refresh: true);
    _controller.openSpecialPanelBubble(
      SpecialPanelKind.search,
      initialWindowMode: WorkspaceWindowMode.floating,
    );
  }

  /// 按对应 `navigation.*InBubble` 开关决定特殊面板走气泡还是主 Tab（GAP-SET-006）。
  void _openSpecialPanelOrTab(
    PtiloTab tab,
    SpecialPanelKind kind,
    String settingKey, {
    bool defaultInBubble = false,
  }) {
    if (tab == PtiloTab.search) {
      _ensureSingleSiteSearchSourceSynced();
    }
    if (_settingsStore.boolValue(settingKey, defaultInBubble)) {
      _controller.openSpecialPanelBubble(
        kind,
        initialWindowMode: WorkspaceWindowMode.floating,
      );
      return;
    }
    _onSelectTab(tab);
  }

  void _showLayoutDensityPopover([Rect? Function()? anchorOf]) {
    showPtiloFeedDensityPopover(
      context: context,
      anchorOf: anchorOf ?? _fallbackDensityAnchor,
      controller: _controller,
      store: _settingsStore,
    );
  }

  void _toggleSidebarExpanded(bool currentExpanded) {
    final next = !currentExpanded;
    setState(() => _sidebarExpanded = next);
    _settingsStore.setValue('navigation.sidebarExpanded', next);
  }

  @override
  Widget build(BuildContext context) => PtiloRossiHandoffScope(
    onOpenInRossi: _handoffArtworkDirectToRossi,
    child: PtiloReactionScopeHost(
      controller: _controller,
      settingsStore: _settingsStore,
      child: PtiloCardSettingsScope(
        store: _settingsStore,
        child: ListenableBuilder(
          listenable: _settingsStore,
          builder: (context, child) => VenireImageLoadFrameScope(
            config: loadPtiloImageLoadFrameConfig(_settingsStore),
            child: child!,
          ),
          child: PtiloPerformanceHost(
            store: _settingsStore,
            ownsWindow: !widget.embedded,
            child: UnmanagedRestorationScope(
              bucket: bucket,
              child: PtiloUiStringsScope(
                child: VenireSharedOriginScope(
                  child: VenireExpressiveThemeBridge(child: _buildWorkspace()),
                ),
              ),
            ),
          ),
        ),
      ),
    ),
  );

  Widget _buildDesktopMoreMenu() {
    return VenireMoreMenuButton(
      key: const ValueKey('ptilo_desktop_more_menu'),
      tooltip: t.ptilo.more_actions,
      size: kPtiloActionButtonSize,
      iconSize: kPtiloActionIconSize,
      itemsBuilder: (context) => [
        VenireMoreMenuItem(
          key: const ValueKey('ptilo_more_menu_toggle_ui_mode'),
          leading: const GlyphIcon(AppGlyphs.devices, size: 18),
          label: '切换移动端 UI',
          detail: PtiloUiLayoutMode.shortcutHint,
          onPressed: () => _quickToggleUiLayoutMode(),
        ),
        VenireMoreMenuItem(
          key: const ValueKey('ptilo_more_menu_customize_nav'),
          icon: Icons.tune_rounded,
          label: t.ptilo.nav_action_customize,
          onPressed: () => showPtiloDockCustomizationDialog(
            context,
            settingsStore: _settingsStore,
            workspace: _workspaceRegistry.activeWorkspace,
          ),
        ),
        VenireMoreMenuItem(
          key: const ValueKey('ptilo_more_menu_quick_hub'),
          icon: Icons.hub_outlined,
          label: '快捷中枢',
          checked: _quickHubOpen,
          onPressed: () => setState(() => _quickHubOpen = !_quickHubOpen),
        ),
      ],
    );
  }

  void _handleSidebarAction(String actionId) {
    switch (actionId) {
      case PtiloSidebarActionIds.toggleUiMode:
        _quickToggleUiLayoutMode();
      case PtiloSidebarActionIds.quickHub:
        setState(() => _quickHubOpen = !_quickHubOpen);
      case PtiloSidebarActionIds.customizeNavigation:
        showPtiloDockCustomizationDialog(
          context,
          settingsStore: _settingsStore,
          workspace: _workspaceRegistry.activeWorkspace,
        );
    }
  }

  bool _shouldShowMobileTopBarBubble() {
    final placement = MobileBubblePlacement.fromSetting(
      _settingsStore.stringValue(
        'navigation.mobileBubblePlacement',
        MobileBubblePlacement.floatingAboveDock.settingValue,
      ),
    );
    return resolveMobileBubblePlacement(
      isPhone: true,
      hasWorkspaces: _controller.bubbles.workspaces.isNotEmpty,
      placement: placement,
      barState: _controller.bubbles.barState,
      isWorkspaceFocused: _controller.bubbles.isWorkspaceFocused,
    ).showInTopBar;
  }

  Widget? _buildMobileTopBarBubble() {
    if (!_shouldShowMobileTopBarBubble()) return null;
    return TopBarInPlaceWorkspaceBubble(
      controller: _controller.bubbles,
      imageBuilder: _buildBubbleAvatarImage,
      onOpenDiscoverFeed: () => _onSelectTab(PtiloTab.discover),
      onSelectWorkspace: _selectAndHydrateBubble,
      onDismissWorkspace: _controller.bubbles.dismissWorkspace,
    );
  }

  void _selectAndHydrateBubble(String id) {
    if (id.startsWith('telegram_search:')) {
      _controller.selectTelegramSearchBubble(id);
    } else {
      _controller.bubbles.selectWorkspace(id, collapseBar: true);
    }
    if (id.startsWith('artist:')) {
      _controller.loadArtistWorkspace(id);
    } else if (id.startsWith('novel:')) {
      _controller.loadNovelContent(id);
    }
  }

  Widget _buildBubbleAvatarImage(BuildContext context, String url, BoxFit fit) {
    return PtiloAsyncImage(
      url: url,
      client: _controller.client,
      fit: fit,
      isThumbnail: true,
      decodeLogicalWidth: 48,
    );
  }

  void _selectMobileSegment(int index) {
    if (index != _mobileSegmentIndex) {
      setState(() => _mobileSegmentIndex = index);
    }
  }
}

class _PtiloWorkspaceRuntimeSnapshot {
  const _PtiloWorkspaceRuntimeSnapshot({
    required this.tabHistory,
    required this.tabDetails,
    required this.showRecommendR18,
  });

  final List<PtiloTab> tabHistory;
  final Map<PtiloTab, _PtiloTabDetailStack> tabDetails;
  final bool showRecommendR18;
}

typedef _PtiloDetailTabEntry = ({PtiloArtworkItem artwork, int page});

/// 主工作台单个导航 Tab 内的多详情页标签栈：
/// - 从详情页内推荐图片/相关作品跳转时保留既有标签页；
/// - 若目标作品已在标签页中则直接复用切换，不重复新建；
/// - 切换标签页时保留每个标签的当前页码。
class _PtiloTabDetailStack {
  _PtiloTabDetailStack(PtiloArtworkItem artwork, {int page = 0})
    : tabs = [(artwork: artwork, page: page)],
      activeIndex = 0;

  final List<_PtiloDetailTabEntry> tabs;
  int activeIndex;

  _PtiloDetailTabEntry get active => tabs[activeIndex];

  static String tabIdOf(PtiloArtworkItem art) => '${art.sourceId}:${art.id}';

  static bool _sameArtwork(PtiloArtworkItem a, PtiloArtworkItem b) =>
      a.id == b.id && a.sourceId == b.sourceId;

  int indexOfArtwork(PtiloArtworkItem art) =>
      tabs.indexWhere((entry) => _sameArtwork(entry.artwork, art));

  int indexOfTabId(String tabId) =>
      tabs.indexWhere((entry) => tabIdOf(entry.artwork) == tabId);

  void openOrReuse(PtiloArtworkItem artwork, {int page = 0}) {
    final existingIdx = indexOfArtwork(artwork);
    if (existingIdx >= 0) {
      tabs[existingIdx] = (
        artwork: artwork,
        page: page != 0 ? page : tabs[existingIdx].page,
      );
      activeIndex = existingIdx;
      return;
    }
    tabs.add((artwork: artwork, page: page));
    activeIndex = tabs.length - 1;
  }

  void updateActivePage(int page) {
    if (tabs.isEmpty) return;
    final cur = tabs[activeIndex];
    if (cur.page != page) {
      tabs[activeIndex] = (artwork: cur.artwork, page: page);
    }
  }

  bool selectById(String tabId) {
    final idx = indexOfTabId(tabId);
    if (idx < 0) return false;
    activeIndex = idx;
    return true;
  }

  bool closeById(String tabId) {
    final idx = indexOfTabId(tabId);
    if (idx < 0) return tabs.isEmpty;
    tabs.removeAt(idx);
    if (tabs.isEmpty) {
      activeIndex = 0;
      return true;
    }
    if (activeIndex >= tabs.length) {
      activeIndex = tabs.length - 1;
    } else if (idx < activeIndex) {
      activeIndex -= 1;
    }
    return false;
  }

  bool closeActive() {
    if (tabs.isEmpty) return true;
    tabs.removeAt(activeIndex);
    if (tabs.isEmpty) {
      activeIndex = 0;
      return true;
    }
    if (activeIndex >= tabs.length) {
      activeIndex = tabs.length - 1;
    }
    return false;
  }

  /// 浏览器式「关闭其他标签页」：保留 [tabId]，若它已被关掉则回退到相邻标签。
  void closeOthersById(String tabId) {
    final keepIdx = indexOfTabId(tabId);
    if (keepIdx < 0 || tabs.length <= 1) return;
    final keep = tabs[keepIdx];
    tabs
      ..clear()
      ..add(keep);
    activeIndex = 0;
  }

  /// 浏览器式「关闭右侧标签页」：保留 [tabId] 及其左侧全部标签。
  void closeToRightById(String tabId) {
    final idx = indexOfTabId(tabId);
    if (idx < 0 || idx >= tabs.length - 1) return;
    tabs.removeRange(idx + 1, tabs.length);
    if (activeIndex > idx) activeIndex = idx;
  }

  /// 拖拽调序：索引按 Flutter 的「移除前目标位置」语义传入。
  void moveTab(int oldIndex, int newIndex) {
    if (oldIndex == newIndex) return;
    if (oldIndex < 0 || oldIndex >= tabs.length) return;
    if (newIndex < 0 || newIndex >= tabs.length) return;
    final activeEntry = active;
    final entry = tabs.removeAt(oldIndex);
    tabs.insert(newIndex, entry);
    final restored = tabs.indexWhere(
      (e) => _sameArtwork(e.artwork, activeEntry.artwork),
    );
    activeIndex = restored >= 0 ? restored : newIndex.clamp(0, tabs.length - 1);
  }
}
