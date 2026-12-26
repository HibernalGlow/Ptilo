part of 'ptilo_interactive_workspace.dart';

/// 解析工作空间配置的默认启动 Tab（`homeTabName`），并受该空间的导航门控约束。
///
/// 返回 `null` 表示未配置或该 Tab 被当前空间禁用，调用方应自行回退。
PtiloTab? resolvePtiloWorkspaceHomeTab(PtiloWorkspaceDef workspace) {
  final raw = workspace.homeTabName.trim();
  if (raw.isEmpty) return null;
  final upper = raw.toUpperCase();
  for (final tab in PtiloTab.values) {
    if (tab.name.toUpperCase() == upper) {
      return workspace.allowsTabName(tab.name) ? tab : null;
    }
  }
  return null;
}

/// 解析工作空间应同步的搜索图源 ID：
/// - 独立社交/消息站点返回 `null`；
/// - 单站点空间严格锁定至该空间绑定的站点实例（避免冷启动或旧会话中残留的 `'pixiv'` 覆盖目标站点）；
/// - 多源空间优先恢复会话中仍处于启用列表内的图源（含规范键匹配与 `'all_prisma'`），否则按 `defaultGalleryScope` 回退；
/// - 统一通过 [PtiloSiteProtocol.resolveInstance] 解析为 `sourceRegistry` 中的规范 ID。
String? resolvePtiloWorkspaceSearchSourceId({
  required PtiloWorkspaceDef workspace,
  required ContentSourceRegistry sourceRegistry,
  Map<String, Object?> session = const <String, Object?>{},
}) {
  if (workspace.isStandaloneSite) return null;
  final enabledIds = workspace.enabledInstanceIds;
  final scope = workspace.defaultGalleryScope.toUpperCase();
  final scopeDefault =
      (scope != PtiloWorkspaceGalleryScopes.single && enabledIds.length > 1)
      ? 'all_prisma'
      : (workspace.resolveDefaultSearchInstanceId() ??
            (workspace.id == 'ptilo' ? 'pixiv' : workspace.id));

  String? requestedSrc;
  if (workspace.isSingleSite) {
    requestedSrc = scopeDefault;
  } else {
    final savedSrc = session['activeSearchSourceId']?.toString().trim();
    if (savedSrc != null && savedSrc.isNotEmpty) {
      final savedKey = ptiloCanonicalSiteKey(savedSrc);
      final matchesEnabled =
          savedSrc == 'all_prisma' ||
          enabledIds.any(
            (id) => id == savedSrc || ptiloCanonicalSiteKey(id) == savedKey,
          );
      if (matchesEnabled) {
        requestedSrc = savedSrc;
      }
    }
    requestedSrc ??= scopeDefault;
  }

  final trimmed = requestedSrc.trim();
  if (trimmed.isEmpty) return null;
  if (trimmed == 'pixiv' || trimmed == 'all_prisma') return trimmed;
  return PtiloSiteProtocol.resolveInstance(sourceRegistry, trimmed);
}

extension _PtiloWorkspaceNavigation on _PtiloInteractiveWorkspaceState {
  void _openTagSearch(String tag) {
    final clean = tag.trim().replaceFirst(RegExp(r'^#+'), '').trim();
    _controller.setSearchQuery(
      clean.isEmpty ? tag.trim() : clean,
      triggerExternal: false,
    );
    _controller.executeRemoteSearch(refresh: true);
    _onSelectTab(PtiloTab.search);
  }

  /// 按 `navigation.tagSearchInBubble` 设置决定标签菜单搜索走搜索气泡还是内联搜索页（GAP-SET-006）。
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
    _controller.openSpecialPanelBubble(SpecialPanelKind.search);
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
      _controller.openSpecialPanelBubble(kind);
      return;
    }
    _onSelectTab(tab);
  }

  /// 溢出菜单等无按钮锚点的入口：锚定在视图顶部居中。
  Rect? _fallbackDensityAnchor() {
    if (!mounted) return null;
    final size = MediaQuery.sizeOf(context);
    final top = MediaQuery.paddingOf(context).top + 56;
    return Rect.fromCenter(
      center: Offset(size.width / 2, top),
      width: 1,
      height: 1,
    );
  }

  void _syncSearchSourceForWorkspace(
    PtiloWorkspaceDef active, {
    Map<String, Object?> session = const <String, Object?>{},
  }) {
    final targetSrc = resolvePtiloWorkspaceSearchSourceId(
      workspace: active,
      sourceRegistry: _controller.sourceRegistry,
      session: session,
    );
    final savedFeedMode = (session['activeExternalFeedMode'] as num?)?.toInt();
    if (targetSrc != null &&
        targetSrc.isNotEmpty &&
        targetSrc != _controller.activeSearchSourceId) {
      unawaited(
        _controller.selectSearchSource(
          targetSrc,
          refresh: false,
          feedMode: savedFeedMode ?? 0,
        ),
      );
    } else if (savedFeedMode != null &&
        savedFeedMode != _controller.activeExternalFeedMode) {
      _controller.activeExternalFeedMode = savedFeedMode.clamp(0, 3);
    }
  }

  void _ensureSingleSiteSearchSourceSynced() {
    final active = _workspaceRegistry.activeWorkspace;
    if (active == null || !active.isSingleSite || active.isStandaloneSite) {
      return;
    }
    final expected = resolvePtiloWorkspaceSearchSourceId(
      workspace: active,
      sourceRegistry: _controller.sourceRegistry,
    );
    if (expected != null &&
        ptiloCanonicalSiteKey(_controller.activeSearchSourceId) !=
            ptiloCanonicalSiteKey(expected)) {
      unawaited(_controller.selectSearchSource(expected, refresh: false));
    }
  }

  void _onSelectTab(PtiloTab tab, {bool asRoot = false, bool prepare = true}) {
    _userTabSelectionGeneration++;
    _controller.bubbles.unfocusToMain();
    final isChangingTab = tab != _activeTab;
    _updateWorkspace(() {
      if (asRoot) {
        _tabHistory.clear();
      } else if (isChangingTab) {
        _tabHistory.add(_activeTab);
      }
      _activeTab = tab;
    });
    _persistActiveTab();
    if (isChangingTab && tab == PtiloTab.recommend) {
      _mobileRecommendNav.onBecameActive();
    }
    if (isChangingTab && prepare) _prepareTab(tab);
  }

  Widget _withWorkspaceGestures(BuildContext context, Widget shellContent) =>
      PtiloGestureCommandLayer(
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
              if (_workspaceRegistry.activeWorkspace?.hasPluginHome ?? false) {
                _visitedPluginHomes[_workspaceRegistry.activeWorkspaceId]
                    ?.key
                    .currentState
                    ?.refresh();
              } else {
                unawaited(_controller.loadRecommendFeed(refresh: true));
              }
            case PtiloTab.ranking:
              unawaited(
                _controller.loadRankingFeed(
                  _controller.activeRanking,
                  refresh: true,
                ),
              );
            case PtiloTab.following:
              if (_workspaceRegistry.activeWorkspace
                      ?.resolveDefaultSearchInstanceId() ==
                  'pawchive') {
                unawaited(_controller.pawchiveAccount?.restore());
              } else {
                unawaited(_controller.loadFollowingFeed(refresh: true));
              }
            case PtiloTab.library:
            case PtiloTab.keep:
            case PtiloTab.watchLater:
              unawaited(_controller.loadBookmarksAndHistory(refresh: true));
              unawaited(_controller.hydrateExternalFollowsAndBookmarks());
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

  void _prepareTab(PtiloTab tab, {bool restorePawchive = true}) {
    switch (tab) {
      case PtiloTab.search:
        _ensureSingleSiteSearchSourceSynced();
      case PtiloTab.following:
        if (_workspaceRegistry.activeWorkspace
                ?.resolveDefaultSearchInstanceId() ==
            'pawchive') {
          if (restorePawchive) {
            unawaited(_controller.pawchiveAccount?.restore());
          }
          return;
        }
        _controller.loadAuxiliaryRecommendations(
          PtiloRecommendationType.artist,
          onEnter: true,
        );
        if (_controller.followingItems.isEmpty) {
          _controller.loadFollowingFeed(refresh: true);
        }
      case PtiloTab.library:
      case PtiloTab.keep:
      case PtiloTab.watchLater:
        _controller.loadBookmarksAndHistory(refresh: false);
        unawaited(_controller.hydrateExternalFollowsAndBookmarks());
      case PtiloTab.ranking:
        if (_controller.rankingItems.isEmpty) {
          _controller.loadRankingFeed(_controller.activeRanking, refresh: true);
        }
      case PtiloTab.quickReview:
        unawaited(_controller.syncQuickReviewCloudSilently());
      case PtiloTab.me:
        unawaited(_controller.refreshMeOverview());
      default:
        break;
    }
  }

  Map<String, Object?> _captureWorkspaceSessionSnapshot() => {
    'activeTab': _activeTab.name,
    'searchQuery': _controller.searchQuery,
    'activeSearchSourceId': _controller.activeSearchSourceId,
    'activeExternalFeedMode': _controller.activeExternalFeedMode,
  };

  void _persistActiveTab() {
    final id = _workspaceRegistry.activeWorkspaceId;
    if (id.isEmpty) return;
    unawaited(
      _workspaceRegistry.saveSession(
        id,
        _captureWorkspaceSessionSnapshot(),
        sessionKey: _windowSessionKey,
      ),
    );
  }

  Future<void> _switchActiveWorkspace(String targetWorkspaceId) async {
    if (isPtiloHostModuleTarget(targetWorkspaceId)) {
      await handlePtiloHostModuleTarget(context, targetWorkspaceId);
      return;
    }
    if (widget.siteWindowKey != null) {
      final windowService = VenireShellScope.maybeOf(context)?.windowService;
      if (windowService?.supportsWindowInstances != true) return;
      await openPtiloWorkspaceInSiteWindow(
        context,
        targetWorkspaceId: targetWorkspaceId,
        registry: _workspaceRegistry,
        workspaceController: _controller,
        windowService: windowService!,
      );
      return;
    }
    final prevWorkspace = _workspaceRegistry.activeWorkspace;
    final prevWorkspaceId = _workspaceRegistry.activeWorkspaceId;
    final resolvedId = await ensurePtiloWorkspaceForTarget(
      targetWorkspaceId,
      registry: _workspaceRegistry,
      workspaceController: _controller,
    );
    if (resolvedId == null || !mounted) return;
    if (prevWorkspace != null &&
        !prevWorkspace.isStandaloneSite &&
        prevWorkspaceId.isNotEmpty) {
      _workspaceRuntimeSnapshots[prevWorkspaceId] =
          _PtiloWorkspaceRuntimeSnapshot(
            tabHistory: List<PtiloTab>.of(_tabHistory),
            tabDetails: Map<PtiloTab, _PtiloTabDetailStack>.of(_tabDetails),
            showRecommendR18: _showRecommendR18,
          );
    }
    final session = await _workspaceRegistry.switchTo(
      resolvedId,
      currentSessionSnapshot: _captureWorkspaceSessionSnapshot(),
    );
    final active = _workspaceRegistry.activeWorkspace;
    if (active == null || !mounted) return;
    await _applySwitchedWorkspace(active, preloadedSession: session);
    if (mounted) _tombstoneSiteSurfaces();
  }

  /// 轻量「换站重搜」：切到目标站点、确保停留在搜索页并带着关键词主动执行一次搜索。
  Future<void> _crossSiteReSearch(
    String targetWorkspaceId,
    String query,
  ) async {
    await _switchActiveWorkspace(targetWorkspaceId);
    if (!mounted || _inStandaloneSite) return;
    final clean = query.trim();
    if (_activeTab != PtiloTab.search) {
      _onSelectTab(PtiloTab.search, asRoot: true, prepare: false);
    }
    _controller.setSearchDraft(clean);
    if (clean.isNotEmpty) {
      await _controller.executeRemoteSearch(refresh: true);
    }
  }

  PtiloTab? _resolveStartupHomeTab(PtiloWorkspaceDef active) {
    final configured = resolvePtiloWorkspaceHomeTab(active);
    if (configured != null) return configured;
    for (final tab in PtiloTab.values) {
      if (active.allowsTabName(tab.name)) return tab;
    }
    return null;
  }

  Future<void> _applySwitchedWorkspace(
    PtiloWorkspaceDef active, {
    Map<String, Object?>? preloadedSession,
  }) async {
    if (active.isStandaloneSite) return;
    final selectionGeneration = _userTabSelectionGeneration;
    // A cold start on a standalone site intentionally defers artwork initialization.
    if (_galleryStartup == null) await _ensureGalleryStarted();
    final session =
        preloadedSession ?? await _workspaceRegistry.getSession(active.id);
    if (!mounted || active.id != _workspaceRegistry.activeWorkspaceId) return;

    // 1. 无损恢复搜索词与默认/上次图源（严格受目标空间绑定实例约束）
    final savedQuery = session['searchQuery']?.toString();
    if (savedQuery != null) {
      _controller.setSearchDraft(savedQuery);
    }
    _syncSearchSourceForWorkspace(active, session: session);

    // 2. 无损恢复目标空间上次激活 Tab，若被空间门控则回落至空间 homeTabName；
    // 若用户在异步切换等待期间已抢先点击了允许的 Tab，则保留用户选择。
    PtiloTab? resolveTab(String? raw) {
      if (raw == null || raw.isEmpty) return null;
      final upper = raw.toUpperCase();
      for (final tab in PtiloTab.values) {
        if (tab.name.toUpperCase() == upper && active.allowsTabName(tab.name)) {
          return tab;
        }
      }
      return null;
    }

    final targetTab =
        resolveTab(session['activeTab']?.toString()) ??
        resolveTab(active.homeTabName) ??
        PtiloTab.values.firstWhere(
          (t) => active.allowsTabName(t.name),
          orElse: () => PtiloTab.discover,
        );
    final userPreemptedTab =
        _userTabSelectionGeneration != selectionGeneration;
    final effectiveTab =
        userPreemptedTab && active.allowsTabName(_activeTab.name)
        ? _activeTab
        : targetTab;
    final runtimeSnapshot = _workspaceRuntimeSnapshots[active.id];
    _controller.bubbles.unfocusToMain();
    _updateWorkspace(() {
      _tabHistory
        ..clear()
        ..addAll(runtimeSnapshot?.tabHistory ?? const <PtiloTab>[]);
      _tabDetails
        ..clear()
        ..addAll(
          runtimeSnapshot?.tabDetails ??
              const <PtiloTab, _PtiloTabDetailStack>{},
        );
      _showRecommendR18 = runtimeSnapshot?.showRecommendR18 ?? false;
      if (_showRecommendR18) {
        _visitedRecommendR18 = true;
      }
      _activeTab = effectiveTab;
    });
    _persistActiveTab();

    // 切换工作空间仅恢复空间上下文与导航状态，不自动触发任何站点的远端刷新。
  }

  /// 冷启动时按当前工作空间的 `homeTabName` 进入默认启动 Tab。
  ///
  /// Flutter 侧未启用状态恢复，`_activeTab` 每次启动都会回到 `discover`；
  /// 若不显式应用空间配置，「工作空间配置的默认启动 Tab」永远不会生效。
  /// 若用户已抢先切换过其他 Tab，则不再覆盖用户选择。
  void _applyStartupHomeTab({bool persist = true}) {
    if (_hasRestoredTab || _userTabSelectionGeneration > 0) return;
    final active = _workspaceRegistry.activeWorkspace;
    if (active == null) return;
    _startupTabApplied = true;
    final target = _resolveStartupHomeTab(active);
    if (target == null || target == _activeTab) return;
    _updateWorkspace(() => _activeTab = target);
    if (persist) _persistActiveTab();
  }

  PtiloTab _resolveFallbackHomeTab() {
    final active = _workspaceRegistry.activeWorkspace;
    final dockConfig = PtiloDockConfig.fromSettings(
      _settingsStore,
      workspace: active,
      fallbackExpanded: _sidebarExpanded,
    );
    final allowedMobile = [
      for (final tab in dockConfig.mobileVisibleTabs)
        if (active?.allowsTabName(tab.name) ?? true) tab,
    ];
    if (allowedMobile.contains(PtiloTab.discover)) return PtiloTab.discover;
    if (allowedMobile.isNotEmpty) return allowedMobile.first;
    final homeName = active?.homeTabName;
    if (homeName != null && homeName.isNotEmpty) {
      for (final tab in PtiloTab.values) {
        if (tab.name.toUpperCase() == homeName.toUpperCase()) return tab;
      }
    }
    return PtiloTab.discover;
  }

  void _backToPreviousTab() {
    _userTabSelectionGeneration++;
    PtiloTab? target;
    while (_tabHistory.isNotEmpty) {
      final candidate = _tabHistory.removeLast();
      if (candidate != _activeTab &&
          (_workspaceRegistry.activeWorkspace?.allowsTabName(candidate.name) ??
              true)) {
        target = candidate;
        break;
      }
    }
    target ??= _resolveFallbackHomeTab();
    if (target == _activeTab) return;
    _updateWorkspace(() => _activeTab = target!);
    _persistActiveTab();
  }

  void _openRecommendR18() => _updateWorkspace(() {
    _visitedRecommendR18 = true;
    _showRecommendR18 = true;
  });

  void _closeRecommendR18() =>
      _updateWorkspace(() => _showRecommendR18 = false);

  PtiloStructuralBackAction? _currentBackAction() =>
      resolvePtiloStructuralBackAction(
        bubbleBarState: _controller.bubbles.barState,
        isWorkspaceFocused: _controller.bubbles.isWorkspaceFocused,
        hasModalDetail: _selectedDetail != null,
        hasQuickHub: _quickHubOpen,
        hasRecommendR18:
            _activeTab == PtiloTab.recommend &&
            _showRecommendR18 &&
            !(_workspaceRegistry.activeWorkspace?.hasPluginHome ?? false),
        hasTabHistory: _tabHistory.isNotEmpty,
        confirmExitEnabled:
            !widget.embedded &&
            (ModalRoute.of(context)?.isFirst ?? false) &&
            _settingsStore.boolValue('navigation.confirmExitEnabled', true),
      );

  PtiloStructuralBackAction? _currentStandaloneBackAction() =>
      resolvePtiloStructuralBackAction(
        bubbleBarState: _controller.bubbles.barState,
        isWorkspaceFocused: _controller.bubbles.isWorkspaceFocused,
        hasModalDetail: false,
        hasQuickHub: _quickHubOpen,
        hasRecommendR18: false,
        hasTabHistory: false,
        confirmExitEnabled:
            !widget.embedded &&
            (ModalRoute.of(context)?.isFirst ?? false) &&
            _settingsStore.boolValue('navigation.confirmExitEnabled', true),
      );

  void _consumeNestedBack() {
    _nestedBackConsumed = true;
    // Predictive back can run the child callback without invoking PopScope.
    // Clear that claim once any fallback scheduled for this event has run.
    scheduleMicrotask(
      () => scheduleMicrotask(() => _nestedBackConsumed = false),
    );
  }

  void _dispatchStructuredBack(PtiloStructuralBackAction action) {
    scheduleMicrotask(() {
      final wasConsumed = _nestedBackConsumed;
      _nestedBackConsumed = false;
      if (!mounted || wasConsumed) return;
      switch (action) {
        case PtiloStructuralBackAction.closeQuickHub:
          _updateWorkspace(() => _quickHubOpen = false);
        case PtiloStructuralBackAction.collapseBubbleBar:
          _controller.bubbles.setBarState(BubbleBarVisualState.collapsed);
        case PtiloStructuralBackAction.navigateBackInWorkspace:
          _controller.bubbles.navigateBackInWorkspace();
        case PtiloStructuralBackAction.closeModalDetail:
          _closeTabDetail(_activeTab);
        case PtiloStructuralBackAction.closeRecommendR18:
          _closeRecommendR18();
        case PtiloStructuralBackAction.popTab:
          _backToPreviousTab();
        case PtiloStructuralBackAction.confirmExit:
          unawaited(_confirmExit());
      }
    });
  }

  Future<void> _confirmExit() async {
    if (_showingExitConfirmation) return;
    _showingExitConfirmation = true;
    try {
      final strings = ptiloSettingTranslations(context).ptilo;
      final confirmed = await showVenireOverlay<bool>(
        context: context,
        builder: (dialogCtx) => VenireDialogShell(
          key: const ValueKey('ptilo_confirm_exit_dialog'),
          icon: Icons.info_outline_rounded,
          title: strings.confirm_exit_title,
          actions: [
            TextButton(
              onPressed: () => Navigator.pop(dialogCtx, false),
              child: Text(strings.cancel),
            ),
            TextButton(
              key: const ValueKey('ptilo_confirm_exit_action'),
              onPressed: () => Navigator.pop(dialogCtx, true),
              style: TextButton.styleFrom(
                foregroundColor: Theme.of(dialogCtx).colorScheme.error,
              ),
              child: Text(strings.confirm_exit_action),
            ),
          ],
          child: Text(strings.confirm_exit_message),
        ),
      );
      if (confirmed != true || !mounted) return;
      if (!kIsWeb &&
          (defaultTargetPlatform == TargetPlatform.macOS ||
              defaultTargetPlatform == TargetPlatform.windows ||
              defaultTargetPlatform == TargetPlatform.linux)) {
        await ServicesBinding.instance.exitApplication(AppExitType.required);
      } else {
        await SystemNavigator.pop();
      }
    } finally {
      _showingExitConfirmation = false;
    }
  }
}
