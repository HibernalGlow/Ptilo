part of 'ptilo_interactive_workspace.dart';

extension _PtiloWorkspaceSites on _PtiloInteractiveWorkspaceState {
  bool get _inTelegram =>
      _workspaceRegistry.activeWorkspace?.isTelegram ?? false;

  bool get _inX => _workspaceRegistry.activeWorkspace?.isX ?? false;

  bool get _inStandaloneSite => _inTelegram || _inX;

  Future<void> _startSites(Future<void> settingsHydration) async {
    await _workspaceRegistry.refresh();
    if (!mounted) return;
    _updateWorkspace(() => _registryReady = true);
    if (!_inStandaloneSite) await _ensureGalleryStarted(settingsHydration);
  }

  Future<void> _ensureGalleryStarted([Future<void>? settings]) =>
      _galleryStartup ??= _startGallery(settings);

  Future<void> _startGallery(Future<void>? settings) async {
    await Future.wait([
      _controller.hydrateFromBackend(),
      settings ?? _settingsStore.ensureHydrated(),
    ]);
    if (!mounted) return;
    // When leaving a restored standalone site, the switch handler owns tab
    // restoration. Applying the startup default would overwrite its snapshot.
    final openingHome = settings != null && !_inStandaloneSite;
    if (openingHome) {
      final active = _workspaceRegistry.activeWorkspace;
      if (active != null) {
        final session = await _workspaceRegistry.getSession(active.id);
        if (!mounted) return;
        _syncSearchSourceForWorkspace(active, session: session);
      }
      _applyStartupHomeTab();
    }
    // The ad-hoc macOS debug build can prompt for the login keychain
    // after a rebuild. Restore on account access or refresh instead.
    final deferPawchive =
        kDebugMode && !kIsWeb && defaultTargetPlatform == TargetPlatform.macOS;
    if (!_inStandaloneSite && !deferPawchive) {
      unawaited(_controller.pawchiveAccount!.restore());
    }
    _updateWorkspace(() => _viewportIdentityReady = true);
    if (openingHome) _prepareTab(_activeTab, restorePawchive: false);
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
  }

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
        if (!_registryReady) {
          return const Center(child: CircularProgressIndicator());
        }
        final telegram = _inTelegram;
        final xSite = _inX;
        final standalone = telegram || xSite;
        // Freeze the last artwork tree while the registry points at a standalone site.
        // The standalone site tree is disposed on departure to discard private input.
        if (!standalone) _lastGallery = _buildGallery(context);
        final action = !standalone && TickerMode.valuesOf(context).enabled
            ? _currentBackAction()
            : null;
        return PopScope(
          canPop: action == null,
          onPopInvokedWithResult: (didPop, _) {
            if (!didPop && action != null) _dispatchStructuredBack(action);
          },
          child: Stack(
            fit: StackFit.expand,
            children: [
              if (_lastGallery case final gallery?)
                PtiloRetainedSurface(visible: !standalone, child: gallery),
              if (telegram) _telegramSite(),
              if (xSite) _xSite(),
            ],
          ),
        );
      },
    );
  }

  Widget _telegramSite() => PtiloActiveSiteScope(
    site: PtiloActiveSiteContext.resolve(
      workspace: _workspaceRegistry.activeWorkspace,
      controller: _controller,
    ),
    child: PtiloWorkspaceSwitcherScope(
      registry: _workspaceRegistry,
      workspaceController: _controller,
      onSwitchWorkspace: _switchActiveWorkspace,
      onWorkspaceSwitched: (active) => _applySwitchedWorkspace(active),
      child: LayoutBuilder(
        builder: (context, box) {
          final mobile = _uiLayoutMode.resolveIsPhone(box.maxWidth);
          final expanded = _settingsStore.boolValue(
            'navigation.sidebarExpanded',
            _sidebarExpanded,
          );
          final labels = telegramStrings(context);
          return PtiloTelegramPage(
            client: _controller.client,
            workspaceController: _controller,
            dispatcher: widget.dispatcher,
            embedded: widget.embedded,
            settingsStore: _settingsStore,
            topBarBubble: _buildMobileTopBarBubble(),
            onSync: _controller.triggerCloudSync,
            onOpenSettings: () => _openSpecialPanelOrTab(
              PtiloTab.settings,
              SpecialPanelKind.settings,
              'navigation.settingsInBubble',
            ),
            onOpenLayoutPopover: _showLayoutDensityPopover,
            desktopMoreMenu: mobile ? null : _buildDesktopMoreMenu(),
            siteTitle: mobile
                ? PtiloMobileWorkspacePill(
                    registry: _workspaceRegistry,
                    workspaceController: _controller,
                    onSwitchWorkspace: _switchActiveWorkspace,
                  )
                : null,
            sidebar: mobile
                ? null
                : (section, select) {
                    final chrome = VenireWindowChromeScope.maybeOf(context);
                    final fuseIntoSidebar =
                        (chrome?.topInset ?? 0) > 0 &&
                        (chrome?.contentUnderTitleBar ?? false);
                    final windowControls = fuseIntoSidebar
                        ? (chrome?.trafficLightsArea ?? Size.zero)
                        : Size.zero;
                    return VenireSidebar(
                      destinations: section == null
                          ? const []
                          : [
                              VenireSidebarDestination(
                                id: 'chats',
                                label: labels.chats,
                                icon: const Icon(Icons.chat_bubble_outline),
                                selectedIcon: const Icon(Icons.chat_bubble),
                              ),
                              VenireSidebarDestination(
                                id: 'messages',
                                label: labels.messages,
                                icon: const Icon(Icons.search),
                              ),
                              VenireSidebarDestination(
                                id: 'account',
                                label: t.ptilo.tab_me,
                                icon: const Icon(Icons.person_outline_rounded),
                                selectedIcon: const Icon(Icons.person_rounded),
                              ),
                            ],
                      actions: [
                        VenireSidebarAction(
                          id: 'settings',
                          label: t.ptilo.tab_settings,
                          tooltip: t.ptilo.tab_settings,
                          icon: const Icon(Icons.settings_outlined),
                          onTap: () => _openSpecialPanelOrTab(
                            PtiloTab.settings,
                            SpecialPanelKind.settings,
                            'navigation.settingsInBubble',
                          ),
                        ),
                      ],
                      windowControls: windowControls,
                      topSpacerBuilder: windowControls.height > 0
                          ? (_, height) =>
                                VenireTrafficLightsSpacer(height: height)
                          : null,
                      togglePlacement: VenireSidebarTogglePlacement.bottom,
                      expanded: expanded,
                      selectedIndex: switch (section) {
                        PtiloTelegramSection.messages => 1,
                        PtiloTelegramSection.account => 2,
                        _ => 0,
                      },
                      onToggle: () => _toggleSidebarExpanded(expanded),
                      onSelected: (index) => select(switch (index) {
                        1 => PtiloTelegramSection.messages,
                        2 => PtiloTelegramSection.account,
                        _ => PtiloTelegramSection.chats,
                      }),
                      workspaceConfig: buildPtiloSidebarWorkspaceConfig(
                        context: context,
                        registry: _workspaceRegistry,
                        workspaceController: _controller,
                        onSwitchWorkspace: _switchActiveWorkspace,
                      ),
                    );
                  },
          );
        },
      ),
    ),
  );

  Widget _xSite() => PtiloActiveSiteScope(
    site: PtiloActiveSiteContext.resolve(
      workspace: _workspaceRegistry.activeWorkspace,
      controller: _controller,
    ),
    child: PtiloWorkspaceSwitcherScope(
      registry: _workspaceRegistry,
      workspaceController: _controller,
      onSwitchWorkspace: _switchActiveWorkspace,
      onWorkspaceSwitched: (active) => _applySwitchedWorkspace(active),
      child: LayoutBuilder(
        builder: (context, box) {
          final mobile = _uiLayoutMode.resolveIsPhone(box.maxWidth);
          final expanded = _settingsStore.boolValue(
            'navigation.sidebarExpanded',
            _sidebarExpanded,
          );
          final labels = xStrings(context);
          return PtiloXPage(
            client: _controller.client,
            workspaceController: _controller,
            dispatcher: widget.dispatcher,
            embedded: widget.embedded,
            settingsStore: _settingsStore,
            topBarBubble: _buildMobileTopBarBubble(),
            onSync: _controller.triggerCloudSync,
            onOpenSettings: () => _openSpecialPanelOrTab(
              PtiloTab.settings,
              SpecialPanelKind.settings,
              'navigation.settingsInBubble',
            ),
            onOpenLayoutPopover: _showLayoutDensityPopover,
            desktopMoreMenu: mobile ? null : _buildDesktopMoreMenu(),
            siteTitle: mobile
                ? PtiloMobileWorkspacePill(
                    registry: _workspaceRegistry,
                    workspaceController: _controller,
                    onSwitchWorkspace: _switchActiveWorkspace,
                  )
                : null,
            sidebar: mobile
                ? null
                : (active, selectSection) => VenireSidebar(
                    destinations: [
                      VenireSidebarDestination(
                        id: 'home',
                        label: labels.homeTab,
                        icon: const Icon(Icons.home_outlined),
                        selectedIcon: const Icon(Icons.home_rounded),
                      ),
                      VenireSidebarDestination(
                        id: 'following',
                        label: labels.followingTab,
                        icon: const Icon(Icons.people_outline),
                        selectedIcon: const Icon(Icons.people_rounded),
                      ),
                      VenireSidebarDestination(
                        id: 'search',
                        label: labels.searchTab,
                        icon: const Icon(Icons.search_rounded),
                      ),
                      const VenireSidebarDestination(
                        id: 'notifications',
                        label: '通知',
                        icon: Icon(Icons.notifications_outlined),
                        selectedIcon: Icon(Icons.notifications_rounded),
                      ),
                      const VenireSidebarDestination(
                        id: 'lists',
                        label: '列表',
                        icon: Icon(Icons.list_alt_outlined),
                        selectedIcon: Icon(Icons.list_alt_rounded),
                      ),
                      const VenireSidebarDestination(
                        id: 'dm',
                        label: '私信',
                        icon: Icon(Icons.mail_outline_rounded),
                        selectedIcon: Icon(Icons.mail_rounded),
                      ),
                      VenireSidebarDestination(
                        id: 'overview',
                        label: labels.overviewTab,
                        icon: const Icon(Icons.verified_user_outlined),
                        selectedIcon: const Icon(Icons.verified_user_rounded),
                      ),
                    ],
                    expanded: expanded,
                    selectedIndex: switch (active) {
                      PtiloXSection.home => 0,
                      PtiloXSection.following => 1,
                      PtiloXSection.search => 2,
                      PtiloXSection.notifications => 3,
                      PtiloXSection.lists => 4,
                      PtiloXSection.dm => 5,
                      PtiloXSection.account => 6,
                    },
                    onToggle: () => _toggleSidebarExpanded(expanded),
                    onSelected: (index) => selectSection(switch (index) {
                      0 => PtiloXSection.home,
                      1 => PtiloXSection.following,
                      2 => PtiloXSection.search,
                      3 => PtiloXSection.notifications,
                      4 => PtiloXSection.lists,
                      5 => PtiloXSection.dm,
                      _ => PtiloXSection.account,
                    }),
                    workspaceConfig: buildPtiloSidebarWorkspaceConfig(
                      context: context,
                      registry: _workspaceRegistry,
                      workspaceController: _controller,
                      onSwitchWorkspace: _switchActiveWorkspace,
                    ),
                  ),
          );
        },
      ),
    ),
  );
}
