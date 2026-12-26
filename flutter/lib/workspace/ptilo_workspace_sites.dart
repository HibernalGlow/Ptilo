part of 'ptilo_interactive_workspace.dart';

extension _PtiloWorkspaceSites on _PtiloInteractiveWorkspaceState {
  WorkspaceRetentionConfig get _siteSurfaceRetentionConfig {
    final maxLive = resolvePtiloMaxLiveSites(_settingsStore);
    return WorkspaceRetentionConfig(
      maxLiveWorkspaces: maxLive,
      maxRetainedCacheBytes: maxLive * 16 * 1024 * 1024,
      highMemoryUsageRatio: 0.75,
      highMemoryTargetLiveCount: maxLive <= 2 ? 1 : 2,
      criticalMemoryUsageRatio: 0.88,
      criticalMemoryTargetLiveCount: 1,
    );
  }

  bool get _inTelegram =>
      _workspaceRegistry.activeWorkspace?.isTelegram ?? false;

  bool get _inX => _workspaceRegistry.activeWorkspace?.isX ?? false;

  bool get _inStandaloneSite => _inTelegram || _inX;

  String _activeSiteSurfaceKey() {
    if (_inTelegram) return 'site:telegram';
    if (_inX) return 'site:x';
    final active = _workspaceRegistry.activeWorkspace;
    if (active != null &&
        active.hasPluginHome &&
        active.allowsTabName('RECOMMEND')) {
      return 'plugin:${active.id}';
    }
    return 'plugin:pixiv';
  }

  WorkspaceMemorySnapshot? _readSiteMemorySnapshot() {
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

  void _touchActiveSiteSurface() {
    final key = _activeSiteSurfaceKey();
    _siteSurfaceLastUsedAt[key] = ++_siteSurfaceAccessTick;
  }

  /// 复用 `venire_workspace_bubbles` 的 `computeDormantWorkspaceIds` 策略
  ///（LRU + 内存预算 + 三档内存压力），对久未访问的后台站点执行墓碑卸载：
  /// 释放重型 Widget 树，同时保留轻量会话与运行态快照供切回时恢复。
  void _tombstoneSiteSurfaces({WorkspaceMemorySnapshot? memorySnapshot}) {
    final activeKey = _activeSiteSurfaceKey();
    _siteSurfaceLastUsedAt[activeKey] = ++_siteSurfaceAccessTick;

    final liveItems = <WorkspaceBubbleItem>[];
    final usageById = <String, WorkspaceResourceUsage>{};

    void addLive(String surfaceKey, int estimatedBytes) {
      liveItems.add(
        WorkspaceBubbleItem(
          workspaceId: surfaceKey,
          displayTitle: surfaceKey,
          kind: WorkspaceBubbleKind.custom,
          lastUsedAt: _siteSurfaceLastUsedAt[surfaceKey] ?? 0,
        ),
      );
      usageById[surfaceKey] = WorkspaceResourceUsage(
        estimatedBytes: estimatedBytes,
      );
    }

    if (_lastTelegram != null) addLive('site:telegram', 12 * 1024 * 1024);
    if (_lastX != null) addLive('site:x', 14 * 1024 * 1024);
    if (_visitedPixivRecommend) addLive('plugin:pixiv', 12 * 1024 * 1024);
    for (final workspaceId in _visitedPluginHomes.keys) {
      addLive('plugin:$workspaceId', 10 * 1024 * 1024);
    }

    if (liveItems.length <= 1) return;

    final dormantIds = computeDormantWorkspaceIds(
      workspaces: liveItems,
      protectedWorkspaceId: activeKey,
      usageById: usageById,
      memorySnapshot: memorySnapshot ?? _readSiteMemorySnapshot(),
      config: _siteSurfaceRetentionConfig,
    );
    if (dormantIds.isEmpty) return;

    var changed = false;
    for (final id in dormantIds) {
      if (id == activeKey) continue;
      if (id == 'site:telegram' && _lastTelegram != null) {
        _lastTelegram = null;
        changed = true;
      } else if (id == 'site:x' && _lastX != null) {
        _lastX = null;
        changed = true;
      } else if (id == 'plugin:pixiv' && _visitedPixivRecommend) {
        _visitedPixivRecommend = false;
        _recommendLayouts.clear();
        _visitedRecommendR18 = false;
        changed = true;
      } else if (id.startsWith('plugin:')) {
        final wsId = id.substring('plugin:'.length);
        if (_visitedPluginHomes.remove(wsId) != null) {
          changed = true;
        }
      }
    }
    if (changed && mounted) {
      _updateWorkspace(() {});
    }
  }

  Future<void> _startSites(Future<void> settingsHydration) async {
    final siteWindowKey = widget.siteWindowKey;
    await PtiloWindowStartupScheduler.instance.schedule(
      owner: this,
      key: 'registry:${identityHashCode(this)}',
      siteKey: siteWindowKey,
      priority: siteWindowKey == null ? 0 : 10,
      task: (cancellation) async {
        await _workspaceRegistry.refresh();
        if (!mounted || cancellation.isCancelled) return;
        if (siteWindowKey != null) {
          final workspaceId = await ensurePtiloWorkspaceForSiteKey(
            siteWindowKey,
            registry: _workspaceRegistry,
            workspaceController: _controller,
          );
          if (!mounted || cancellation.isCancelled) return;
          if (workspaceId == null) {
            _updateWorkspace(() {
              _siteWindowError = '该站点当前不可用';
              _registryReady = true;
            });
            return;
          }
          _workspaceRegistry.pinActiveWorkspace(workspaceId);
          final active = _workspaceRegistry.activeWorkspace;
          if (active != null) {
            final session = await _workspaceRegistry.getSession(
              active.id,
              sessionKey: _windowSessionKey,
            );
            if (!mounted || cancellation.isCancelled) return;
            final savedTabName = session['activeTab']?.toString();
            PtiloTab? savedTab;
            if (savedTabName != null) {
              for (final tab in PtiloTab.values) {
                if (tab.name.toUpperCase() == savedTabName.toUpperCase() &&
                    active.allowsTabName(tab.name)) {
                  savedTab = tab;
                  break;
                }
              }
            }
            final startupTab = savedTab ?? resolvePtiloWorkspaceHomeTab(active);
            if (startupTab != null &&
                !_hasRestoredTab &&
                _userTabSelectionGeneration == 0) {
              _tabName.value = startupTab.name;
              _startupTabApplied = true;
            }
            final savedQuery = session['searchQuery']?.toString();
            if (savedQuery != null) _controller.setSearchDraft(savedQuery);
            _syncSearchSourceForWorkspace(active, session: session);
          }
          _updateWorkspace(() => _registryReady = true);
        } else {
          // 工作空间注册表就绪后立即恢复默认启动 Tab，无需等待耗时的全量后端水合与网络拉取；
          // 若用户已抢先手动切过 Tab，则尊重用户选择不再覆盖。
          PtiloTab? immediateStartupTab;
          if (!_inStandaloneSite &&
              !_hasRestoredTab &&
              _userTabSelectionGeneration == 0) {
            final active = _workspaceRegistry.activeWorkspace;
            if (active != null) {
              immediateStartupTab = _resolveStartupHomeTab(active);
              _startupTabApplied = true;
            }
          }
          _updateWorkspace(() {
            if (immediateStartupTab != null &&
                immediateStartupTab != _activeTab) {
              _activeTab = immediateStartupTab;
            }
            _registryReady = true;
          });
          if (immediateStartupTab != null) {
            _persistActiveTab();
          }
        }
      },
    );
    if (!mounted) return;
    if (siteWindowKey == null && !_inStandaloneSite) {
      await _ensureGalleryStarted(settingsHydration);
    }
  }

  Future<void> _ensureGalleryStarted([Future<void>? settings]) =>
      _galleryStartup ??= _startGallery(settings);

  Future<void> _startGallery(
    Future<void>? settings,
  ) => PtiloWindowStartupScheduler.instance.schedule(
    owner: this,
    key: 'gallery:${identityHashCode(this)}',
    priority: 0,
    task: (cancellation) async {
      // When leaving a restored standalone site, the switch handler owns tab
      // restoration. Applying the startup default would overwrite its snapshot.
      final openingHome =
          settings != null &&
          !_inStandaloneSite &&
          widget.siteWindowKey == null;
      final initialActive = openingHome
          ? _workspaceRegistry.activeWorkspace
          : null;
      final sessionFuture = initialActive != null
          ? _workspaceRegistry.getSession(initialActive.id)
          : null;
      await Future.wait([
        _controller.hydrateFromBackend(),
        settings ?? _settingsStore.ensureHydrated(),
        if (sessionFuture != null) sessionFuture,
      ]);
      if (!mounted || cancellation.isCancelled) return;
      if (openingHome) {
        final active = _workspaceRegistry.activeWorkspace;
        if (active != null) {
          final session =
              (sessionFuture != null && active.id == initialActive?.id)
              ? await sessionFuture
              : await _workspaceRegistry.getSession(active.id);
          if (!mounted || cancellation.isCancelled) return;
          _syncSearchSourceForWorkspace(active, session: session);
        }
        if (!_startupTabApplied &&
            !_hasRestoredTab &&
            _userTabSelectionGeneration == 0) {
          _applyStartupHomeTab();
        }
      }
      // The ad-hoc macOS debug build can prompt for the login keychain
      // after a rebuild. Restore on account access or refresh instead.
      final deferPawchive =
          kDebugMode &&
          !kIsWeb &&
          defaultTargetPlatform == TargetPlatform.macOS;
      if (!_inStandaloneSite && !deferPawchive) {
        unawaited(_controller.pawchiveAccount!.restore());
      }
      _updateWorkspace(() => _viewportIdentityReady = true);
      if (openingHome || widget.siteWindowKey != null) {
        _prepareTab(_activeTab, restorePawchive: false);
      }
      unawaited(
        _controller.refreshCloudSyncSchedule().then((_) {
          if (mounted && !cancellation.isCancelled) {
            unawaited(
              _controller.syncQuickReviewCloudSilently(
                force: true,
                requireAutoEnabled: true,
              ),
            );
          }
        }),
      );
    },
  );

  Widget _buildWorkspace() => PtiloFeedArtistScope(
    controller: _controller,
    child: _buildWorkspaceBody(),
  );

  Widget _buildWorkspaceBody() {
    return ListenableBuilder(
      listenable: Listenable.merge([
        _controller,
        _controller.bubbles,
        _settingsStore,
        _workspaceRegistry,
        PtiloQuickReviewControlConfigStore.instance,
      ]),
      builder: (context, _) {
        if (!_registryReady) {
          return const Center(child: CircularProgressIndicator());
        }
        if (_siteWindowError case final error?) {
          return Center(child: Text(error));
        }
        final telegram = _inTelegram;
        final xSite = _inX;
        final standalone = telegram || xSite;
        // Retain opened sites up to the LRU + memory budget; evicted sites are
        // tombstoned while keeping their lightweight session/runtime snapshots.
        if (!standalone) _lastGallery = _buildGallery(context);
        if (telegram) _lastTelegram = _telegramSite();
        if (xSite) _lastX = _xSite();
        _touchActiveSiteSurface();
        final action = TickerMode.valuesOf(context).enabled
            ? (standalone
                  ? _currentStandaloneBackAction()
                  : _currentBackAction())
            : null;
        return PopScope(
          canPop: action == null,
          onPopInvokedWithResult: (didPop, _) {
            if (!didPop && action != null) _dispatchStructuredBack(action);
          },
          child: PtiloNestedBackScope(
            onConsume: _consumeNestedBack,
            child: Stack(
              fit: StackFit.expand,
              children: [
                if (_lastGallery case final gallery?)
                  PtiloRetainedSurface(
                    key: const ValueKey('site_surface_gallery'),
                    visible: !standalone,
                    child: gallery,
                  ),
                if (_lastTelegram case final telegramSite?)
                  PtiloRetainedSurface(
                    key: const ValueKey('site_surface_telegram'),
                    visible: telegram,
                    child: telegramSite,
                  ),
                if (_lastX case final xSiteWidget?)
                  PtiloRetainedSurface(
                    key: const ValueKey('site_surface_x'),
                    visible: xSite,
                    child: xSiteWidget,
                  ),
              ],
            ),
          ),
        );
      },
    );
  }

  Widget _wrapStandaloneSite(
    BuildContext context, {
    required Widget Function(
      BuildContext viewportContext,
      bool isPhoneViewport,
      bool effectiveSidebarExpanded,
      PtiloWorkspaceEntryPlacement workspaceEntryPlacement,
      bool reduceDockMotion,
      MobileBubblePlacementDecision mobileBubbleDecision,
    )
    builder,
  }) {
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
    final effectiveSidebarExpanded = _settingsStore.boolValue(
      'navigation.sidebarExpanded',
      _sidebarExpanded,
    );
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
    final content = PtiloSyncStatusScope(
      status: PtiloSyncStatus(
        phase: _controller.syncPhase,
        pendingCount: _controller.pendingSyncCount,
        configured: _controller.cloudSyncConfigured,
      ),
      child: PtiloSiteIconStyleScope(
        useUnifiedGlyph: _settingsStore.boolValue(
          kPtiloUseUnifiedSiteGlyphIconsKey,
          true,
        ),
        child: PtiloActiveSiteScope(
          site: activeSite,
          child: PtiloWorkspaceSwitcherScope(
            registry: _workspaceRegistry,
            workspaceController: _controller,
            settingsStore: _settingsStore,
            onSwitchWorkspace: _switchActiveWorkspace,
            onWorkspaceSwitched: (active) => _applySwitchedWorkspace(active),
            onCrossSiteReSearch: _crossSiteReSearch,
            child: VenireResponsiveContainer(
              inSwimlane: widget.embedded,
              viewportClassResolver: uiLayoutMode.resolveViewportClassOverride,
              child: Builder(
                builder: (viewportContext) {
                  final viewportWidth = VenireViewportScope.widthOf(
                    viewportContext,
                  );
                  _lastViewportWidth = viewportWidth;
                  final isPhoneViewport = VenireViewportScope.isCompactOf(
                    viewportContext,
                  );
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
                  final toggleShortcut = SingleActivator(
                    LogicalKeyboardKey.keyM,
                    shift: true,
                    meta:
                        !kIsWeb &&
                        defaultTargetPlatform == TargetPlatform.macOS,
                    control:
                        kIsWeb || defaultTargetPlatform != TargetPlatform.macOS,
                  );
                  return CallbackShortcuts(
                    bindings: {
                      toggleShortcut: () =>
                          _quickToggleUiLayoutMode(viewportWidth),
                    },
                    child: PtiloUiModeScope(
                      mode: uiLayoutMode,
                      isMobileUi: isPhoneViewport,
                      onQuickToggle: () =>
                          _quickToggleUiLayoutMode(viewportWidth),
                      onSelectMode: (next) => _setUiLayoutMode(next),
                      child: PtiloWorkspaceEntryScope(
                        showHeaderEntry: workspaceEntryPlacement.showsHeader,
                        child: builder(
                          viewportContext,
                          isPhoneViewport,
                          effectiveSidebarExpanded,
                          workspaceEntryPlacement,
                          reduceDockMotion,
                          mobileBubbleDecision,
                        ),
                      ),
                    ),
                  );
                },
              ),
            ),
          ),
        ),
      ),
    );
    if (hasMotionScope) return content;
    return VenireMotionScope(tier: resolvedTier, child: content);
  }

  Widget _buildStandaloneSiteShell({
    required BuildContext viewportContext,
    required String? activeId,
    required bool effectiveSidebarExpanded,
    required PtiloWorkspaceEntryPlacement workspaceEntryPlacement,
    required bool reduceDockMotion,
    required MobileBubblePlacementDecision mobileBubbleDecision,
    required ValueChanged<String> onSelectId,
    required Widget body,
  }) {
    final workspace = _workspaceRegistry.activeWorkspace;
    final mobileIds = resolvePtiloMobileMainEntryIds(
      _settingsStore,
      workspace: workspace,
    );
    final bottomDockVisible =
        !_controller.bubbles.isWorkspaceFocused &&
        !_quickHubOpen &&
        !mobileBubbleDecision.hideBottomDock &&
        (activeId == null || mobileIds.contains(activeId));
    return PtiloStandaloneSiteShell(
      activeId: activeId,
      settingsStore: _settingsStore,
      workspace: workspace,
      sidebarExpanded: effectiveSidebarExpanded,
      bubbleController: _controller.bubbles,
      workspaceConfig: buildPtiloSidebarWorkspaceConfig(
        context: viewportContext,
        registry: _workspaceRegistry,
        workspaceController: _controller,
        settingsStore: _settingsStore,
        onSwitchWorkspace: _switchActiveWorkspace,
        showHeader: workspaceEntryPlacement.showsHeader,
        showQuickSwitchStrip: workspaceEntryPlacement.showsHeader,
      ),
      embedded: widget.embedded,
      reduceDockMotion: reduceDockMotion,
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
          _settingsStore.setValue('navigation.sidebarAutoCompactNav', !cur),
        );
      },
      bubbleImageBuilder: _buildBubbleAvatarImage,
      onSelectId: onSelectId,
      onInvokeAction: _handleSidebarAction,
      onToggleSidebarExpand: () =>
          _toggleSidebarExpanded(effectiveSidebarExpanded),
      onCustomizeNavigation: () => showPtiloDockCustomizationDialog(
        viewportContext,
        settingsStore: _settingsStore,
        workspace: workspace,
      ),
      onSelectBubble: _selectAndHydrateBubble,
      onDismissBubble: (id) => _controller.bubbles.dismissWorkspace(id),
      body: body,
    );
  }

  Widget _buildStandaloneSettingsView({
    required bool isPhoneViewport,
    required bool effectiveSidebarExpanded,
    required VoidCallback onBackToDefaultSection,
  }) {
    final workspace = _workspaceRegistry.activeWorkspace;
    final showBackButton = isPhoneViewport
        ? !resolvePtiloMobileMainEntryIds(
            _settingsStore,
            workspace: workspace,
          ).contains('settings')
        : !resolvePtiloDesktopMainEntryIds(
            _settingsStore,
            workspace: workspace,
          ).contains('settings');
    final settingsView = PtiloSettingsView(
      controller: _controller,
      settingsStore: _settingsStore,
      sidebarExpanded: effectiveSidebarExpanded,
      onToggleSidebarExpanded: () =>
          _toggleSidebarExpanded(effectiveSidebarExpanded),
      showBackButton: showBackButton,
      onBack: showBackButton ? onBackToDefaultSection : null,
      onSync: _controller.triggerCloudSync,
      topBarBubble: _buildMobileTopBarBubble(),
    );
    if (!showBackButton) return settingsView;
    return _StandaloneSettingsBackGuard(
      active: !_controller.bubbles.isWorkspaceFocused,
      onBack: onBackToDefaultSection,
      child: settingsView,
    );
  }

  Widget _buildStandaloneBubbleStage({
    required Key bubbleHostKey,
    required bool isPhoneViewport,
    required bool effectiveSidebarExpanded,
  }) {
    final predictiveBackEnabled = _settingsStore.boolValue(
      'navigation.predictiveBack',
      true,
    );
    final stageStyle = switch (_settingsStore.stringValue(
      'navigation.floatingStageStyle',
      'floating',
    )) {
      'fused' => FloatingStageStyle.fused,
      'sidebar' => FloatingStageStyle.sidebar,
      _ => FloatingStageStyle.floating,
    };
    final islandPresentation = _settingsStore.stringValue(
      'navigation.workspaceIslandPresentation',
      'pill',
    ) == 'full'
        ? WorkspaceIslandPresentation.full
        : WorkspaceIslandPresentation.pill;
    const telegramSearchSidebarKey =
        'navigation.telegramSearchBubbleSidebarExpanded';
    final selectedBubble = _controller.bubbles.activeWorkspace;
    final isFloatingTelegramSearch =
        _controller.bubbles.windowMode == WorkspaceWindowMode.floating &&
        selectedBubble?.kind == WorkspaceBubbleKind.custom &&
        selectedBubble?.customKind == 'telegram_search';
    final bubbleSidebarExpanded = isFloatingTelegramSearch
        ? _settingsStore.boolValue(telegramSearchSidebarKey, false)
        : effectiveSidebarExpanded;
    return WorkspaceFloatingStage(
      controller: _controller.bubbles,
      isPhone: isPhoneViewport,
      stageStyle: stageStyle,
      islandPresentation: islandPresentation,
      onSelectWorkspace: _selectAndHydrateBubble,
      predictiveBackEnabled: predictiveBackEnabled,
      imageBuilder: _buildBubbleAvatarImage,
      child: PtiloBubbleWorkspaceHost(
        key: bubbleHostKey,
        controller: _controller,
        settingsStore: _settingsStore,
        onOpenDetail: _openDetail,
        onHandoffNovelToFushi: handoffNovelForTest,
        onHandoffToRossi: _handoffToRossiReader,
        onHandoffWorks: _handoffWorks,
        onSelectMainTab: _onSelectTab,
        sidebarExpanded: bubbleSidebarExpanded,
        onToggleSidebarExpanded: isFloatingTelegramSearch
            ? () => _settingsStore.setValue(
                telegramSearchSidebarKey,
                !bubbleSidebarExpanded,
              )
            : () => _toggleSidebarExpanded(effectiveSidebarExpanded),
      ),
    );
  }

  Widget _telegramSite() => Builder(
    builder: (context) => _wrapStandaloneSite(
      context,
      builder:
          (
            viewportContext,
            isPhoneViewport,
            effectiveSidebarExpanded,
            workspaceEntryPlacement,
            reduceDockMotion,
            mobileBubbleDecision,
          ) {
            final focused = _controller.bubbles.isWorkspaceFocused;
            final bubbleStage = _buildStandaloneBubbleStage(
              bubbleHostKey: _telegramBubbleHostKey,
              isPhoneViewport: isPhoneViewport,
              effectiveSidebarExpanded: effectiveSidebarExpanded,
            );
            return PtiloTelegramPage(
              client: _controller.client,
              workspaceController: _controller,
              autoOpenSearchResultsInBubble: true,
              dispatcher: widget.dispatcher,
              onHandoffWorks: _handoffWorks,
              embedded: widget.embedded,
              settingsStore: _settingsStore,
              bubbleStage: bubbleStage,
              bubbleFocused: focused,
              topBarBubble: _buildMobileTopBarBubble(),
              onSync: _controller.triggerCloudSync,
              onOpenSettings: () => _openSpecialPanelOrTab(
                PtiloTab.settings,
                SpecialPanelKind.settings,
                'navigation.settingsInBubble',
              ),
              onOpenLayoutPopover: _showLayoutDensityPopover,
              desktopMoreMenu: isPhoneViewport ? null : _buildDesktopMoreMenu(),
              siteTitle: isPhoneViewport
                  ? PtiloMobileWorkspacePill(
                      registry: _workspaceRegistry,
                      workspaceController: _controller,
                      onSwitchWorkspace: _switchActiveWorkspace,
                    )
                  : null,
              settingsBuilder: (_) => _buildStandaloneSettingsView(
                isPhoneViewport: isPhoneViewport,
                effectiveSidebarExpanded: effectiveSidebarExpanded,
                onBackToDefaultSection: () {},
              ),
              shellBuilder: (section, select, body) {
                final showBrowser = _telegramBrowserActive && !focused;
                final siteContent =
                    section == PtiloTelegramSection.settings && !focused
                    ? _buildStandaloneSettingsView(
                        isPhoneViewport: isPhoneViewport,
                        effectiveSidebarExpanded: effectiveSidebarExpanded,
                        onBackToDefaultSection: () =>
                            select(PtiloTelegramSection.chats),
                      )
                    : body;
                return _buildStandaloneSiteShell(
                  viewportContext: viewportContext,
                  activeId: _telegramBrowserActive
                      ? PtiloTab.browser.name
                      : switch (section) {
                          PtiloTelegramSection.chats => 'chats',
                          PtiloTelegramSection.messages => 'messages',
                          PtiloTelegramSection.account => 'account',
                          PtiloTelegramSection.settings => 'settings',
                          null => null,
                        },
                  effectiveSidebarExpanded: effectiveSidebarExpanded,
                  workspaceEntryPlacement: workspaceEntryPlacement,
                  reduceDockMotion: reduceDockMotion,
                  mobileBubbleDecision: mobileBubbleDecision,
                  onSelectId: (id) {
                    _controller.bubbles.unfocusToMain();
                    if (id == PtiloTab.browser.name) {
                      if (!_telegramBrowserActive) {
                        _updateWorkspace(() => _telegramBrowserActive = true);
                      }
                      return;
                    }
                    if (_telegramBrowserActive) {
                      _updateWorkspace(() => _telegramBrowserActive = false);
                    }
                    select(switch (id) {
                      'messages' => PtiloTelegramSection.messages,
                      'account' => PtiloTelegramSection.account,
                      'settings' => PtiloTelegramSection.settings,
                      _ => PtiloTelegramSection.chats,
                    });
                  },
                  body: Stack(
                    fit: StackFit.expand,
                    children: [
                      PtiloRetainedSurface(
                        key: const ValueKey('telegram_site_main_surface'),
                        visible: !showBrowser,
                        child: siteContent,
                      ),
                      PtiloRetainedSurface(
                        key: const ValueKey('telegram_site_browser_surface'),
                        visible: showBrowser,
                        child: PtiloBrowserTabView(
                          active: showBrowser && !_quickHubOpen,
                          onOpenArtwork: (art) =>
                              _controller.pinArtworkToBubble(art),
                          onExitBrowser: () => _updateWorkspace(
                            () => _telegramBrowserActive = false,
                          ),
                        ),
                      ),
                    ],
                  ),
                );
              },
            );
          },
    ),
  );

  Widget _xSite() => Builder(
    builder: (context) => _wrapStandaloneSite(
      context,
      builder:
          (
            viewportContext,
            isPhoneViewport,
            effectiveSidebarExpanded,
            workspaceEntryPlacement,
            reduceDockMotion,
            mobileBubbleDecision,
          ) {
            final focused = _controller.bubbles.isWorkspaceFocused;
            final bubbleStage = _buildStandaloneBubbleStage(
              bubbleHostKey: _xBubbleHostKey,
              isPhoneViewport: isPhoneViewport,
              effectiveSidebarExpanded: effectiveSidebarExpanded,
            );
            return PtiloXPage(
              client: _controller.client,
              workspaceController: _controller,
              dispatcher: widget.dispatcher,
              onHandoffWorks: _handoffWorks,
              embedded: widget.embedded,
              settingsStore: _settingsStore,
              bubbleStage: bubbleStage,
              bubbleFocused: focused,
              topBarBubble: _buildMobileTopBarBubble(),
              onSync: _controller.triggerCloudSync,
              onOpenSettings: () => _openSpecialPanelOrTab(
                PtiloTab.settings,
                SpecialPanelKind.settings,
                'navigation.settingsInBubble',
              ),
              onOpenLayoutPopover: _showLayoutDensityPopover,
              desktopMoreMenu: isPhoneViewport ? null : _buildDesktopMoreMenu(),
              siteTitle: isPhoneViewport
                  ? PtiloMobileWorkspacePill(
                      registry: _workspaceRegistry,
                      workspaceController: _controller,
                      onSwitchWorkspace: _switchActiveWorkspace,
                    )
                  : null,
              settingsBuilder: (_) => _buildStandaloneSettingsView(
                isPhoneViewport: isPhoneViewport,
                effectiveSidebarExpanded: effectiveSidebarExpanded,
                onBackToDefaultSection: () {},
              ),
              shellBuilder: (active, selectSection, body) {
                final showBrowser = _xBrowserActive && !focused;
                final siteContent =
                    active == PtiloXSection.settings && !focused
                    ? _buildStandaloneSettingsView(
                        isPhoneViewport: isPhoneViewport,
                        effectiveSidebarExpanded: effectiveSidebarExpanded,
                        onBackToDefaultSection: () =>
                            selectSection(PtiloXSection.home),
                      )
                    : body;
                return _buildStandaloneSiteShell(
                  viewportContext: viewportContext,
                  activeId: _xBrowserActive
                      ? PtiloTab.browser.name
                      : switch (active) {
                          PtiloXSection.home => 'home',
                          PtiloXSection.following => 'following',
                          PtiloXSection.search => 'search',
                          PtiloXSection.notifications => 'notifications',
                          PtiloXSection.lists => 'lists',
                          PtiloXSection.dm => 'dm',
                          PtiloXSection.account => 'overview',
                          PtiloXSection.settings => 'settings',
                        },
                  effectiveSidebarExpanded: effectiveSidebarExpanded,
                  workspaceEntryPlacement: workspaceEntryPlacement,
                  reduceDockMotion: reduceDockMotion,
                  mobileBubbleDecision: mobileBubbleDecision,
                  onSelectId: (id) {
                    _controller.bubbles.unfocusToMain();
                    if (id == PtiloTab.browser.name) {
                      if (!_xBrowserActive) {
                        _updateWorkspace(() => _xBrowserActive = true);
                      }
                      return;
                    }
                    if (_xBrowserActive) {
                      _updateWorkspace(() => _xBrowserActive = false);
                    }
                    selectSection(switch (id) {
                      'following' => PtiloXSection.following,
                      'search' => PtiloXSection.search,
                      'notifications' => PtiloXSection.notifications,
                      'lists' => PtiloXSection.lists,
                      'dm' => PtiloXSection.dm,
                      'overview' => PtiloXSection.account,
                      'settings' => PtiloXSection.settings,
                      _ => PtiloXSection.home,
                    });
                  },
                  body: Stack(
                    fit: StackFit.expand,
                    children: [
                      PtiloRetainedSurface(
                        key: const ValueKey('x_site_main_surface'),
                        visible: !showBrowser,
                        child: siteContent,
                      ),
                      PtiloRetainedSurface(
                        key: const ValueKey('x_site_browser_surface'),
                        visible: showBrowser,
                        child: PtiloBrowserTabView(
                          active: showBrowser && !_quickHubOpen,
                          onOpenArtwork: (art) =>
                              _controller.pinArtworkToBubble(art),
                          onExitBrowser: () =>
                              _updateWorkspace(() => _xBrowserActive = false),
                        ),
                      ),
                    ],
                  ),
                );
              },
            );
          },
    ),
  );
}

class _StandaloneSettingsBackGuard extends StatefulWidget {
  const _StandaloneSettingsBackGuard({
    required this.active,
    required this.onBack,
    required this.child,
  });

  final bool active;
  final VoidCallback onBack;
  final Widget child;

  @override
  State<_StandaloneSettingsBackGuard> createState() =>
      _StandaloneSettingsBackGuardState();
}

class _StandaloneSettingsBackGuardState
    extends State<_StandaloneSettingsBackGuard> {
  bool _childConsumed = false;

  void _consumeFromChild() {
    _childConsumed = true;
    PtiloNestedBackScope.consume(context);
    scheduleMicrotask(
      () => scheduleMicrotask(() => _childConsumed = false),
    );
  }

  @override
  Widget build(BuildContext context) {
    final canIntercept =
        widget.active && TickerMode.valuesOf(context).enabled;
    return PopScope(
      canPop: !canIntercept,
      onPopInvokedWithResult: (didPop, _) {
        if (didPop || !canIntercept) return;
        PtiloNestedBackScope.consume(context);
        scheduleMicrotask(() {
          final consumed = _childConsumed;
          _childConsumed = false;
          if (mounted && !consumed) {
            widget.onBack();
          }
        });
      },
      child: PtiloNestedBackScope(
        onConsume: _consumeFromChild,
        child: widget.child,
      ),
    );
  }
}
