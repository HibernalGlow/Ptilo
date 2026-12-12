import 'dart:async';
import 'dart:ui' show AppExitType;

import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';

import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';
import 'package:flutter/services.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';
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
import 'package:ptilo_flutter/features/library/ptilo_library_and_following_views.dart';
import 'package:ptilo_flutter/features/library/ptilo_pawchive_creators_view.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/discover/ptilo_social_feed_layout.dart';
import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_host.dart';
import 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_control_dial.dart';
import 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_page.dart';
import 'package:ptilo_flutter/core/ptilo_performance.dart';
import 'package:ptilo_flutter/core/ptilo_retained_surface.dart';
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
import 'package:ptilo_flutter/features/settings/ptilo_settings_view.dart';
import 'package:ptilo_flutter/core/ptilo_theme_sync.dart';
import 'package:ptilo_flutter/shell/ptilo_structural_back_policy.dart';
import 'package:ptilo_flutter/core/ptilo_ui_strings_scope.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_utility_views.dart'
    show PtiloDownloadsView, PtiloStatsView;
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_flutter/workspace/ptilo_novel_body_loader.dart';
import 'package:ptilo_flutter/shell/ptilo_active_site_scope.dart';
import 'package:ptilo_flutter/shell/ptilo_direct_site_catalog.dart';
import 'package:ptilo_flutter/shell/ptilo_site_archetype.dart';
import 'package:ptilo_flutter/shell/ptilo_ui_layout_mode.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_entry_placement.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher_state.dart';

part 'ptilo_mobile_recommend_feed.dart';
part 'ptilo_workspace_navigation.dart';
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
  });

  final CapabilityDispatcher dispatcher;
  final PtiloCoreClient? client;
  final PtiloSettingsStore? settingsStore;

  /// 作为宿主泳道嵌入式面板运行（紧凑顶部标签条，无侧栏）。
  final bool embedded;

  @override
  State<PtiloInteractiveWorkspace> createState() =>
      _PtiloInteractiveWorkspaceState();
}

class _PtiloInteractiveWorkspaceState extends State<PtiloInteractiveWorkspace>
    with RestorationMixin, WidgetsBindingObserver {
  late final PtiloWorkspaceController _controller;
  late final PtiloSettingsStore _settingsStore;
  late final PtiloWorkspaceRegistryController _workspaceRegistry;
  bool _viewportIdentityReady = false;

  // These keys move the same subtree when the surrounding chrome changes.
  final _workspaceBodyKey = GlobalKey();
  final _mainTabsKey = GlobalKey();
  final _bubbleHostKey = GlobalKey();
  final _recommendLayouts = <bool>{};
  bool _visitedRecommendR18 = false;
  bool _visitedPawchiveCreators = false;

  final _tabName = RestorableString(PtiloTab.discover.name);
  PtiloTab get _activeTab =>
      PtiloTab.values.asNameMap()[_tabName.value] ?? PtiloTab.discover;
  set _activeTab(PtiloTab tab) => _tabName.value = tab.name;

  @override
  String get restorationId =>
      widget.embedded ? 'ptilo_panel' : 'ptilo_workspace';

  @override
  void restoreState(RestorationBucket? oldBucket, bool initialRestore) {
    registerForRestoration(_tabName, 'active_tab');
    registerForRestoration(_recommendR18, 'recommend_r18');
    registerForRestoration(_mobileSegment, 'recommend_mobile_segment');
    // 冷启动直接进入当前工作空间配置的默认首页 Tab。
    // Flutter 侧未启用状态恢复时 `_tabName` 始终回到 discover，必须在此显式覆盖。
    final startupTab = resolvePtiloWorkspaceHomeTab(
      _workspaceRegistry.activeWorkspace ?? PtiloWorkspaceDef.defaultPresets().first,
    );
    if (startupTab != null) _tabName.value = startupTab.name;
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
  final _tabDetails = <PtiloTab, ({PtiloArtworkItem artwork, int page})>{};
  PtiloArtworkItem? get _selectedDetail => _tabDetails[_activeTab]?.artwork;
  bool _detailSidebarPlaceholderClosed = false;
  double? _placeholderSidebarWidth;

  bool _detailTabSupportsDetail(PtiloTab tab) => switch (tab) {
    PtiloTab.recommend ||
    PtiloTab.discover ||
    PtiloTab.ranking ||
    PtiloTab.following ||
    PtiloTab.search ||
    PtiloTab.library ||
    PtiloTab.quickReview ||
    PtiloTab.downloads => true,
    PtiloTab.stats || PtiloTab.me || PtiloTab.settings => false,
  };

  void _closeTabDetail(PtiloTab tab) => setState(() => _tabDetails.remove(tab));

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
    unawaited(_settingsStore.setValue(kPtiloUiLayoutModeKey, next.storageValue));
    if (!showToast || !mounted) return;
    final isPhoneAfter = next.resolveIsPhone(_lastViewportWidth);
    final message = switch (next) {
      PtiloUiLayoutMode.mobile => '已切换为移动端 UI（${PtiloUiLayoutMode.shortcutHint} 可随时切回）',
      PtiloUiLayoutMode.desktop => '已切换为桌面端 UI（${PtiloUiLayoutMode.shortcutHint} 可随时切回）',
      PtiloUiLayoutMode.auto => isPhoneAfter
          ? '已切回移动端 UI（跟随窗口宽度自动适配）'
          : '已切回桌面端 UI（跟随窗口宽度自动适配）',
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
    _controller.gestureBackend.attachSettingsStore(_settingsStore);
    _workspaceRegistry = PtiloWorkspaceRegistryController(
      client: _controller.client,
    );
    _syncBubbleRestoreSetting();
    _settingsStore.addListener(_syncBubbleRestoreSetting);
    _settingsStore.onSettingsPersisted =
        _controller.scheduleDebouncedCloudAutoSync;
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
    );
    unawaited(PtiloQuickReviewControlConfigStore.instance.ensureHydrated());
    final settingsHydration = _settingsStore.hydrate().then((_) {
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
    Future.wait([
      _controller.hydrateFromBackend(),
      _workspaceRegistry.refresh(),
      settingsHydration,
    ]).then((_) {
      if (!mounted) return;
      _applyStartupHomeTab();
      setState(() => _viewportIdentityReady = true);
      _prepareTab(_activeTab);
      unawaited(
        _controller.refreshCloudSyncSchedule().then((_) {
          if (mounted) {
            unawaited(
              _controller.syncQuickReviewCloudSilently(
                force: true,
                requireAutoEnabled: true,
              ),
            );
          }
        }),
      );
    });
    // 延迟优化：首帧后静默预热 Rossi 图片阅读器与 Fushi 小说阅读器引擎，消除首次打开冷启动等待。
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) {
        VenireImageReaderHost.prewarm(context);
        VenireNovelReaderHost.prewarm(context);
      }
    });
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) {
      unawaited(
        _controller.syncQuickReviewCloudSilently(requireAutoEnabled: true),
      );
    }
  }

  @override
  void didHaveMemoryPressure() {
    _controller.trimCachesUnderMemoryPressure();
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _controller.beforeCloudSyncFlush = null;
    _controller.onCloudSyncApplied = null;
    PtiloQuickReviewControlConfigStore.instance.detachSettingsStore(
      _settingsStore,
    );
    _settingsStore.onSettingsPersisted = null;
    _settingsStore.removeListener(_syncBubbleRestoreSetting);
    if (widget.settingsStore == null) _settingsStore.dispose();
    _workspaceRegistry.dispose();
    _tabName.dispose();
    _recommendR18.dispose();
    _mobileSegment.dispose();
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
    var detail = _controller.detailCache[art.id];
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
          _controller.detailCache[art.id] = fetched;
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

  Future<void> _openRossiWork(
    PtiloArtworkItem art, {
    int page = 0,
    MediaReaderCollection? collection,
    PtiloIllustDetail? detail,
  }) => handoffIllustToRossi(
    context: context,
    dispatcher: widget.dispatcher,
    art: art,
    // State.context 在工作台创建的 VenireViewportScope 之上。
    inSwimlane: widget.embedded,
    detail: detail ?? _controller.detailCache[art.id],
    client: _controller.client,
    collection: collection,
    page: page,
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

  void _openDetail(PtiloArtworkItem art, {int page = 0}) {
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
      _tabDetails[_activeTab] = (artwork: art, page: page);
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
              child: VenireExpressiveThemeBridge(child: _buildWorkspace()),
            ),
          ),
        ),
      ),
    ),
  );

  Widget _buildWorkspace() {
    return ListenableBuilder(
      listenable: Listenable.merge([
        _controller,
        _controller.bubbles,
        _settingsStore,
        _workspaceRegistry,
        PtiloQuickReviewControlConfigStore.instance,
      ]),
      builder: (context, _) {
        final dockConfig = PtiloDockConfig.fromSettings(
          _settingsStore,
          fallbackExpanded: _sidebarExpanded,
        );
        final effectiveSidebarExpanded = dockConfig.sidebarExpanded;
        final backEnabled = TickerMode.valuesOf(context).enabled;
        final backAction = backEnabled ? _currentBackAction() : null;
        final childBackEnabled =
            backEnabled &&
            !_quickHubOpen &&
            !_controller.bubbles.isWorkspaceFocused &&
            _controller.bubbles.barState != BubbleBarVisualState.expanded &&
            _selectedDetail == null;
        final resolvedTier = VenireMotionTier.resolveFromSettings(
          rawTier: _settingsStore.stringValue('appearance.motionTier', ''),
          legacyReducedMotion: _settingsStore.boolValue(
            'appearance.reducedMotion',
            false,
          ),
        );
        final reduceMotionSetting = _settingsStore.boolValue(
          'appearance.reducedMotion',
          false,
        );
        final hasMotionScope = VenireMotionScope.maybeOf(context) != null;
        final reduceDockMotion =
            (hasMotionScope
                ? VenireMotionScope.isOff(context)
                : resolvedTier.isOff) ||
            reduceMotionSetting;
        final uiLayoutMode = _uiLayoutMode;
        final mobileBubblePlacement = MobileBubblePlacement.fromSetting(
          _settingsStore.stringValue(
            'navigation.mobileBubblePlacement',
            MobileBubblePlacement.floatingAboveDock.settingValue,
          ),
        );
        final activeSite = PtiloActiveSiteContext.resolve(
          workspace: _workspaceRegistry.activeWorkspace,
          controller: _controller,
        );
        final shellContent = PtiloActiveSiteScope(
          site: activeSite,
          child: PtiloWorkspaceSwitcherScope(
          registry: _workspaceRegistry,
          workspaceController: _controller,
          onSwitchWorkspace: _switchActiveWorkspace,
          onWorkspaceSwitched: (active) => _applySwitchedWorkspace(active),
          onCrossSiteReSearch: _crossSiteReSearch,
          child: PopScope(
          canPop: backAction == null,
          onPopInvokedWithResult: (didPop, _) {
            if (!didPop && backAction != null) {
              _dispatchStructuredBack(backAction);
            }
          },
          child: VenireResponsiveContainer(
            inSwimlane: widget.embedded,
            viewportClassResolver: uiLayoutMode.resolveViewportClassOverride,
            child: Builder(
              builder: (viewportContext) {
                final viewportWidth = VenireViewportScope.widthOf(viewportContext);
                _lastViewportWidth = viewportWidth;
                final isPhoneViewport = VenireViewportScope.isCompactOf(viewportContext);
                final workspaceEntryPlacement =
                    resolvePtiloWorkspaceEntryPlacement(
                      _settingsStore,
                      mobile: isPhoneViewport,
                    );
                final mobileBubbleDecision = resolveMobileBubblePlacement(
                  isPhone: isPhoneViewport,
                  hasWorkspaces: _controller.bubbles.workspaces.isNotEmpty,
                  placement: mobileBubblePlacement,
                  barState: _controller.bubbles.barState,
                  isWorkspaceFocused: _controller.bubbles.isWorkspaceFocused,
                );
                final effectiveMobileTabs = [
                  for (final tab in dockConfig.mobileVisibleTabs)
                    if (_workspaceRegistry.activeWorkspace?.allowsTabName(
                          tab.name,
                        ) ??
                        true)
                      tab,
                ];
                final bottomDockVisible = shouldShowPtiloBottomDock(
                  activeTab: _activeTab,
                  bottomDockTabs: effectiveMobileTabs,
                  hasModalDetail: _selectedDetail != null,
                  isWorkspaceFocused: _controller.bubbles.isWorkspaceFocused,
                  isQuickHubOpen: _quickHubOpen,
                  hideForExpandedBubbles: mobileBubbleDecision.hideBottomDock,
                );
                final toggleShortcut = SingleActivator(
                  LogicalKeyboardKey.keyM,
                  shift: true,
                  meta: !kIsWeb && defaultTargetPlatform == TargetPlatform.macOS,
                  control: kIsWeb || defaultTargetPlatform != TargetPlatform.macOS,
                );
                return CallbackShortcuts(
                  bindings: {
                    toggleShortcut: () => _quickToggleUiLayoutMode(viewportWidth),
                  },
                  child: PtiloUiModeScope(
                    mode: uiLayoutMode,
                    isMobileUi: isPhoneViewport,
                    onQuickToggle: () => _quickToggleUiLayoutMode(viewportWidth),
                    onSelectMode: (next) => _setUiLayoutMode(next),
                    child: PtiloWorkspaceEntryScope(
                      showHeaderEntry: workspaceEntryPlacement.showsHeader,
                      child: PtiloNavigationShell(
                      activeTab: _activeTab,
                      brandLabel: _workspaceRegistry.activeWorkspace?.name,
                      activeArchetype:
                          _workspaceRegistry.activeWorkspace?.archetype ??
                          PtiloSiteArchetype.pixiv,
                      workspaceConfig: buildPtiloSidebarWorkspaceConfig(
                        context: viewportContext,
                        registry: _workspaceRegistry,
                        workspaceController: _controller,
                        onSwitchWorkspace: _switchActiveWorkspace,
                        showHeader: workspaceEntryPlacement.showsHeader,
                        showQuickSwitchStrip: workspaceEntryPlacement.showsHeader,
                      ),
                      brandWrapper: (ctx, brand) =>
                          workspaceEntryPlacement.showsHeader
                          ? PtiloWorkspaceSwitcherAnchor(
                              registry: _workspaceRegistry,
                              workspaceController: _controller,
                              onWorkspaceSwitched: (active) =>
                                  _applySwitchedWorkspace(active),
                              child: brand,
                            )
                          : brand,
                      visibleTabs: [
                        for (final tab in dockConfig.visibleTabs)
                          if (_workspaceRegistry.activeWorkspace?.allowsTabName(
                                tab.name,
                              ) ??
                              true)
                            tab,
                      ],
                      hasCustomTabOrder: dockConfig.hasCustomOrder,
                      labelDisplayMode: dockConfig.labelDisplayMode,
                      mainEntryIds: [
                        for (final id in dockConfig.mainEntryIds)
                          if (_workspaceRegistry.activeWorkspace?.allowsTabName(id) ??
                              true)
                            id,
                      ],
                      bottomActionIds: dockConfig.desktopActionIds,
                      mobileVisibleTabs: effectiveMobileTabs,
                      dockStyle: dockConfig.dockStyle,
                      bottomDockVisible: bottomDockVisible,
                      hideBottomDockOnScroll: _settingsStore.boolValue(
                        'navigation.bottomBarHideOnScroll',
                        true,
                      ),
                      showBottomDockBubble: mobileBubbleDecision.showInBottomDock,
                      showWorkspaceDockEntry: workspaceEntryPlacement.showsDock,
                      embedBubblesInSidebar:
                          _settingsStore.stringValue(
                            'navigation.floatingStageStyle',
                            'floating',
                          ) ==
                          'sidebar',
                      autoCompactNav: _settingsStore.boolValue(
                        'navigation.sidebarAutoCompactNav',
                        false,
                      ),
                      onToggleAutoCompactNav: () {
                        final cur = _settingsStore.boolValue(
                          'navigation.sidebarAutoCompactNav',
                          false,
                        );
                        unawaited(
                          _settingsStore.setValue(
                            'navigation.sidebarAutoCompactNav',
                            !cur,
                          ),
                        );
                      },
                      bubbleImageBuilder: _buildBubbleAvatarImage,
                      onInvokeAction: _handleSidebarAction,
                      reduceDockMotion: reduceDockMotion,
                      sidebarExpanded: effectiveSidebarExpanded,
                      embedded: widget.embedded,
                      bubbleController: _controller.bubbles,
                      onTabSelect: (tab) => _onSelectTab(tab, asRoot: true),
                      onToggleSidebarExpand: () =>
                          _toggleSidebarExpanded(effectiveSidebarExpanded),
                      onCustomizeNavigation: () => showPtiloDockCustomizationDialog(
                        viewportContext,
                        settingsStore: _settingsStore,
                      ),
                      onSelectBubble: (id) {
                        _controller.bubbles.selectWorkspace(id);
                        if (id.startsWith('artist:'))
                          _controller.loadArtistWorkspace(id);
                        if (id.startsWith('novel:')) _controller.loadNovelContent(id);
                      },
                      onDismissBubble: (id) => _controller.bubbles.dismissWorkspace(id),
                      body: KeyedSubtree(
                        key: _workspaceBodyKey,
                        child: Builder(
                          builder: (context) {
                          final isPhone = VenireViewportScope.isCompactOf(context);
                  final liveReview =
                      _controller.client.isLiveKotlinDaemon &&
                      activeSite.isPixiv;
                  final reviewPool =
                      _controller.quickReviewPoolForSite(activeSite);

                  final reduceMotion =
                      VenireMotionScope.isOff(context) ||
                      _settingsStore.boolValue(
                        'appearance.reducedMotion',
                        false,
                      );
                  bool needsMobileBack(PtiloTab tab) =>
                      isPhone && !effectiveMobileTabs.contains(tab);
                  final baseContent = _buildMainTabs(
                    reduceMotion: reduceMotion,
                    children: [
                      _buildRecommendSurface(
                        isPhone,
                        showBackButton: needsMobileBack(PtiloTab.recommend),
                      ),
                      PtiloDiscoverView(
                        controller: _controller,
                        shelfCheckpointId: _discoverShelfCheckpointId,
                        active:
                            _activeTab == PtiloTab.discover &&
                            _selectedDetail == null &&
                            !_controller.bubbles.isWorkspaceFocused &&
                            !_quickHubOpen,
                        settingsStore: _settingsStore,
                        onOpenDetail: _openDetail,
                        onOpenArtist: _controller.openArtistBubble,
                        onOpenTagSearch: _openTagSearch,
                        onOpenRecommend: () => _onSelectTab(PtiloTab.recommend),
                        onOpenRanking: () => _onSelectTab(PtiloTab.ranking),
                        onOpenSearch: () => _openSpecialPanelOrTab(
                          PtiloTab.search,
                          SpecialPanelKind.search,
                          'navigation.searchInBubble',
                        ),
                        onOpenQuickReview: () => _openSpecialPanelOrTab(
                          PtiloTab.quickReview,
                          SpecialPanelKind.quickReview,
                          'navigation.quickReviewInBubble',
                        ),
                        onOpenSettings: () => _openSpecialPanelOrTab(
                          PtiloTab.settings,
                          SpecialPanelKind.settings,
                          'navigation.settingsInBubble',
                        ),
                        onOpenLayoutPopover: _showLayoutDensityPopover,
                        showBackButton: needsMobileBack(PtiloTab.discover),
                        onBack: _backToPreviousTab,
                        onSync: _controller.triggerCloudSync,
                        topBarBubble: _buildMobileTopBarBubble(),
                        desktopMoreMenu: isPhone
                            ? null
                            : _buildDesktopMoreMenu(),
                      ),
                      PtiloRankingView(
                        controller: _controller,
                        settingsStore: _settingsStore,
                        onOpenDetail: _openDetail,
                        onOpenArtist: _controller.openArtistBubble,
                        showBackButton: needsMobileBack(PtiloTab.ranking),
                        onBack: _backToPreviousTab,
                        onSync: _controller.triggerCloudSync,
                        onOpenSettings: () => _openSpecialPanelOrTab(
                          PtiloTab.settings,
                          SpecialPanelKind.settings,
                          'navigation.settingsInBubble',
                        ),
                        onOpenSearch: () => _openSpecialPanelOrTab(
                          PtiloTab.search,
                          SpecialPanelKind.search,
                          'navigation.searchInBubble',
                        ),
                        onSubmitSearch: _openTagSearch,
                        onOpenQuickReview: () => _openSpecialPanelOrTab(
                          PtiloTab.quickReview,
                          SpecialPanelKind.quickReview,
                          'navigation.quickReviewInBubble',
                        ),
                        topBarBubble: _buildMobileTopBarBubble(),
                      ),
                      _buildFollowingSurface(
                        showBackButton: needsMobileBack(PtiloTab.following),
                      ),
                      PtiloSearchView(
                        allowSystemBack:
                            childBackEnabled && _activeTab == PtiloTab.search,
                        controller: _controller,
                        settingsStore: _settingsStore,
                        onOpenDetail: _openDetail,
                        onOpenArtist: _controller.openArtistBubble,
                        onHandoffWorks: _handoffWorks,
                        showBackButton: needsMobileBack(PtiloTab.search),
                        onBack: _backToPreviousTab,
                        onSync: _controller.triggerCloudSync,
                        onOpenSettings: () => _openSpecialPanelOrTab(
                          PtiloTab.settings,
                          SpecialPanelKind.settings,
                          'navigation.settingsInBubble',
                        ),
                        onOpenQuickReview: () => _openSpecialPanelOrTab(
                          PtiloTab.quickReview,
                          SpecialPanelKind.quickReview,
                          'navigation.quickReviewInBubble',
                        ),
                        topBarBubble: _buildMobileTopBarBubble(),
                        onPopOutToBubble: () {
                          if (_activeTab == PtiloTab.search) {
                            _backToPreviousTab();
                          }
                          _controller.openSpecialPanelBubble(
                            SpecialPanelKind.search,
                            initialWindowMode: WorkspaceWindowMode.floating,
                          );
                        },
                        onPopOutLocalRankingToBubble: () {
                          if (_activeTab == PtiloTab.search) {
                            _backToPreviousTab();
                          }
                          _controller.openSpecialPanelBubble(
                            SpecialPanelKind.localRanking,
                            initialWindowMode: WorkspaceWindowMode.floating,
                          );
                        },
                      ),
                      PtiloLibraryView(
                        allowSystemBack:
                            childBackEnabled && _activeTab == PtiloTab.library,
                        initialSectionIndex: _libraryTargetSection,
                        controller: _controller,
                        settingsStore: _settingsStore,
                        onOpenDetail: _openDetail,
                        onOpenArtist: _controller.openArtistBubble,
                        showBackButton: needsMobileBack(PtiloTab.library),
                        onBack: _backToPreviousTab,
                        onSync: _controller.triggerCloudSync,
                        onOpenSettings: () => _openSpecialPanelOrTab(
                          PtiloTab.settings,
                          SpecialPanelKind.settings,
                          'navigation.settingsInBubble',
                        ),
                        onOpenSearch: () => _openSpecialPanelOrTab(
                          PtiloTab.search,
                          SpecialPanelKind.search,
                          'navigation.searchInBubble',
                        ),
                        onSubmitSearch: _openTagSearch,
                        onOpenQuickReview: () => _openSpecialPanelOrTab(
                          PtiloTab.quickReview,
                          SpecialPanelKind.quickReview,
                          'navigation.quickReviewInBubble',
                        ),
                        topBarBubble: _buildMobileTopBarBubble(),
                      ),
                      PtiloQuickReviewPage(
                        onOpenInBubble: (art) =>
                            _controller.pinArtworkToBubble(art),
                        onHandoffWorks: _handoffWorks,
                        artworks: reviewPool,
                        ready: !liveReview || _controller.quickReviewReady,
                        active:
                            _activeTab == PtiloTab.quickReview &&
                            _controller.bubbles.activeWorkspace == null,
                        settingsStore: liveReview ? _settingsStore : null,
                        topBarSettingsStore: _settingsStore,
                        workspaceController: _controller,
                        showBackButton: needsMobileBack(PtiloTab.quickReview),
                        onBack: _backToPreviousTab,
                        onSync: _controller.triggerCloudSync,
                        onOpenSettings: () => _openSpecialPanelOrTab(
                          PtiloTab.settings,
                          SpecialPanelKind.settings,
                          'navigation.settingsInBubble',
                        ),
                        onOpenSearch: () => _openSpecialPanelOrTab(
                          PtiloTab.search,
                          SpecialPanelKind.search,
                          'navigation.searchInBubble',
                        ),
                        onSubmitSearch: _openTagSearch,
                        topBarBubble: _buildMobileTopBarBubble(),
                        onOpenDetailPage: _openDetail,
                        onOpenBubbles: _controller.bubbles.toggleBarExpanded,
                        bubbleCount: _controller.bubbles.workspaces.length,
                        onOpenLayoutPopover: _showLayoutDensityPopover,
                        enableDragFollow: _controller.cardDragFollow,
                        onRetryRestore: liveReview
                            ? _controller.syncQuickReviewForActiveAccount
                            : null,
                        onRestoreBatch: liveReview
                            ? _controller.restoreQuickReviewWorks
                            : null,
                        onSavePreferences: liveReview
                            ? _controller.saveQuickReviewPreferences
                            : null,
                        onPreviousBatch: liveReview
                            ? _controller.previousQuickReviewFromRust
                            : null,
                        onCompleteBatch: liveReview
                            ? _controller.completeQuickReviewFromRust
                            : null,
                        onStartBatch: liveReview
                            ? ({bool refresh = false}) => _controller
                                  .startQuickReviewFromRust(refresh: refresh)
                            : null,
                        onAdvanceBatch: liveReview
                            ? _controller.advanceQuickReviewFromRust
                            : null,
                        controller: _controller.quickReview,
                        currentIndex: _reviewIndex,
                        client: _controller.client,
                        bookmarkedIds: _controller.bookmarkedIds,
                        keptIds: _controller.keptIds,
                        hasAccount:
                            _controller.authStatus?.authenticated ?? true,
                        onAdvanceIndex: (next) =>
                            setState(() => _reviewIndex = next),
                        onOpenDetail: _openDetail,
                        onToggleBookmark: _controller.toggleBookmark,
                        onToggleKeep: _controller.toggleKeep,
                        onOpenArtist: _controller.openArtistBubble,
                        onTogglePresentation: () {
                          if (_activeTab == PtiloTab.quickReview) {
                            _backToPreviousTab();
                          }
                          _controller.openSpecialPanelBubble(
                            SpecialPanelKind.quickReview,
                            initialWindowMode: WorkspaceWindowMode.floating,
                          );
                        },
                      ),
                      PtiloStatsView(
                        controller: _controller,
                        settingsStore: _settingsStore,
                        onOpenDetail: _openDetail,
                        onOpenTagSearch: _openTagSearch,
                        onSync: _controller.triggerCloudSync,
                        onOpenSettings: () => _openSpecialPanelOrTab(
                          PtiloTab.settings,
                          SpecialPanelKind.settings,
                          'navigation.settingsInBubble',
                        ),
                        onOpenSearch: () => _openSpecialPanelOrTab(
                          PtiloTab.search,
                          SpecialPanelKind.search,
                          'navigation.searchInBubble',
                        ),
                        onSubmitSearch: _openTagSearch,
                        onOpenQuickReview: () => _openSpecialPanelOrTab(
                          PtiloTab.quickReview,
                          SpecialPanelKind.quickReview,
                          'navigation.quickReviewInBubble',
                        ),
                        topBarBubble: _buildMobileTopBarBubble(),
                        showBackButton: needsMobileBack(PtiloTab.stats),
                        onBack: _backToPreviousTab,
                      ),
                      PtiloMePage(
                        controller: _controller,
                        settingsStore: _settingsStore,
                        sidebarExpanded: effectiveSidebarExpanded,
                        onToggleSidebarExpanded: () =>
                            _toggleSidebarExpanded(effectiveSidebarExpanded),
                        onNavigateTab: _onSelectTab,
                        onOpenLibrarySection: _openLibrarySection,
                        onOpenDetail: _openDetail,
                        showBackButton: needsMobileBack(PtiloTab.me),
                        onBack: _backToPreviousTab,
                        topBarBubble: _buildMobileTopBarBubble(),
                      ),
                      PtiloDownloadsView(
                        controller: _controller,
                        settingsStore: _settingsStore,
                        onOpenDetail: _openDetail,
                        onSync: _controller.triggerCloudSync,
                        onOpenSettings: () => _openSpecialPanelOrTab(
                          PtiloTab.settings,
                          SpecialPanelKind.settings,
                          'navigation.settingsInBubble',
                        ),
                        onOpenSearch: () => _openSpecialPanelOrTab(
                          PtiloTab.search,
                          SpecialPanelKind.search,
                          'navigation.searchInBubble',
                        ),
                        onSubmitSearch: _openTagSearch,
                        onOpenQuickReview: () => _openSpecialPanelOrTab(
                          PtiloTab.quickReview,
                          SpecialPanelKind.quickReview,
                          'navigation.quickReviewInBubble',
                        ),
                        topBarBubble: _buildMobileTopBarBubble(),
                        showBackButton: needsMobileBack(PtiloTab.downloads),
                        onBack: _backToPreviousTab,
                      ),
                      PtiloSettingsView(
                        allowSystemBack:
                            childBackEnabled && _activeTab == PtiloTab.settings,
                        controller: _controller,
                        settingsStore: _settingsStore,
                        sidebarExpanded: effectiveSidebarExpanded,
                        onToggleSidebarExpanded: () =>
                            _toggleSidebarExpanded(effectiveSidebarExpanded),
                        showBackButton: isPhone,
                        onBack: isPhone ? _backToPreviousTab : null,
                        onPopOutToBubble: () {
                          if (_activeTab == PtiloTab.settings) {
                            _backToPreviousTab();
                          }
                          _controller.openSpecialPanelBubble(
                            SpecialPanelKind.settings,
                            initialWindowMode: WorkspaceWindowMode.floating,
                          );
                        },
                      ),
                    ],
                  );

                  final predictiveBackEnabled = _settingsStore.boolValue(
                    'navigation.predictiveBackEnabled',
                    true,
                  );
                  return Stack(
                    children: [
                      _buildRetainedSurfaces(
                        baseContent: baseContent,
                        isPhone: isPhone,
                        reduceMotion: reduceMotion,
                        predictiveBackEnabled: predictiveBackEnabled,
                        effectiveSidebarExpanded: effectiveSidebarExpanded,
                        backAction: backAction,
                      ),
                      if (!widget.embedded &&
                          _controller.bubbles.windowMode !=
                              WorkspaceWindowMode.floating)
                        Padding(
                          padding: EdgeInsets.only(
                            bottom:
                                (isPhone &&
                                    _controller.bubbles.barState ==
                                        BubbleBarVisualState.expanded)
                                ? 74.0
                                : 0.0,
                          ),
                          child: WorkspaceBubbleBarOverlay(
                            controller: _controller.bubbles,
                            isPhone: isPhone,
                            hasSideRail: !isPhone,
                            sideRailInset: _sidebarExpanded ? 244.0 : 96.0,
                            hideCollapsedPhoneBubble:
                                !mobileBubbleDecision.showFloatingCapsule ||
                                (_activeTab == PtiloTab.quickReview &&
                                    isPhone &&
                                    PtiloQuickReviewControlConfigStore
                                        .instance
                                        .usesRightDialOnPhone),
                            mobileBubblePlacement: mobileBubblePlacement,
                            predictiveBackEnabled: predictiveBackEnabled,
                            imageBuilder: _buildBubbleAvatarImage,
                            onSelectWorkspace: _selectAndHydrateBubble,
                            onDismissWorkspace:
                                _controller.bubbles.dismissWorkspace,
                            onOpenDiscoverFeed: () =>
                                _onSelectTab(PtiloTab.discover),
                          ),
                        ),
                      if (_quickHubOpen)
                        VenirePredictiveBackContainer(
                          enabled: true,
                          predictiveEnabled: predictiveBackEnabled,
                          showDestinationScrim: false,
                          onBack: () => setState(() => _quickHubOpen = false),
                          child: _PtiloQuickHubOverlay(
                            controller: _controller,
                            isPhone: isPhone,
                            activeLayout: _quickHubLayout,
                            onChangeLayout: (layout) =>
                                setState(() => _quickHubLayout = layout),
                            onSelectWorkspace: (id) {
                              setState(() => _quickHubOpen = false);
                              _controller.bubbles.selectWorkspace(
                                id,
                                collapseBar: true,
                              );
                              if (id.startsWith('artist:')) {
                                _controller.loadArtistWorkspace(id);
                              } else if (id.startsWith('novel:')) {
                                _controller.loadNovelContent(id);
                              }
                            },
                            onDismissWorkspace:
                                _controller.bubbles.dismissWorkspace,
                            onOpenDiscoverFeed: () {
                              setState(() => _quickHubOpen = false);
                              _onSelectTab(PtiloTab.discover);
                            },
                            onDismiss: () =>
                                setState(() => _quickHubOpen = false),
                          ),
                        ),
                      if (_settingsStore.boolValue(
                            'navigation.pulseHubEnabled',
                            true,
                          ) &&
                          !_dismissedTopNotice &&
                          _controller.lastSyncStatus != null)
                        Positioned(
                          top: 12,
                          left: 16,
                          right: 16,
                          child: Center(
                            child: FadeScaleEnterBox(
                              child: PtiloTopNotificationOverlay(
                                message: _controller.lastSyncStatus,
                                onDismiss: () =>
                                    setState(() => _dismissedTopNotice = true),
                              ),
                            ),
                          ),
                        ),
                      if (_settingsStore.boolValue(
                            'navigation.pulseHubEnabled',
                            true,
                          ) &&
                          !isPhone &&
                          (_controller.downloadTasks.isNotEmpty ||
                              _controller.lastSyncStatus != null))
                        Positioned(
                          right: 16,
                          bottom: 16,
                          width: 240,
                          child: FadeScaleEnterBox(
                            child: PtiloGlobalHubOverlay(
                              activeTasks: _controller.downloadTasks.length,
                              syncStatus: _controller.lastSyncStatus,
                              onOpenDownloads: () =>
                                  _onSelectTab(PtiloTab.downloads),
                            ),
                          ),
                        ),
                    ],
                  );
                  },
                ),
              ),
            ),
                  ),
                ),
              );
              },
            ),
          ),
          ),
          ),
        );
        final gestureWrapped = PtiloGestureCommandLayer(
          store: _controller.gestureStore,
          controller: _controller,
          activeArtwork: _selectedDetail,
          onScrollToTop: () {
            final primary = PrimaryScrollController.maybeOf(context);
            if (primary != null && primary.hasClients) {
              primary.animateTo(
                0,
                duration: VenireMotion.defaultEffects,
                curve: VenireMotion.standardSpatialCurve,
              );
            }
          },
          onNavigateBack: () {
            final action = _currentBackAction();
            if (action != null) {
              _dispatchStructuredBack(action);
            } else {
              _backToPreviousTab();
            }
          },
          onRefreshCurrent: () {
            switch (_activeTab) {
              case PtiloTab.discover:
                unawaited(_controller.refreshDiscoverShelves());
              case PtiloTab.recommend:
                unawaited(_controller.loadRecommendFeed(refresh: true));
              case PtiloTab.ranking:
                unawaited(
                  _controller.loadRankingFeed(
                    _controller.activeRanking,
                    refresh: true,
                  ),
                );
              case PtiloTab.following:
                unawaited(_controller.loadFollowingFeed(refresh: true));
              case PtiloTab.library:
                unawaited(_controller.loadBookmarksAndHistory(refresh: true));
              default:
                unawaited(_controller.hydrateFromBackend());
            }
          },
          onOpenSearch: () => _openSpecialPanelOrTab(
            PtiloTab.search,
            SpecialPanelKind.search,
            'navigation.searchInBubble',
          ),
          onOpenSettings: () => _openSpecialPanelOrTab(
            PtiloTab.settings,
            SpecialPanelKind.settings,
            'navigation.settingsInBubble',
          ),
          child: shellContent,
        );
        final nestedBackContent = PtiloNestedBackScope(
          onConsume: _consumeNestedBack,
          child: VenireMagneticLensScope(
            enabled: _settingsStore.boolValue(
              'cards.masonryHoverMagnifier',
              false,
            ),
            child: gestureWrapped,
          ),
        );
        if (hasMotionScope) return nestedBackContent;
        return VenireMotionScope(tier: resolvedTier, child: nestedBackContent);
      },
    );
  }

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
          label: t.ptilo.nav_customize_title,
          onPressed: () => showPtiloDockCustomizationDialog(
            context,
            settingsStore: _settingsStore,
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
    _controller.bubbles.selectWorkspace(id, collapseBar: true);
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
