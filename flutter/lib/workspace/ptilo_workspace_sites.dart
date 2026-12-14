part of 'ptilo_interactive_workspace.dart';

extension _PtiloWorkspaceSites on _PtiloInteractiveWorkspaceState {
  bool get _inTelegram =>
      _workspaceRegistry.activeWorkspace?.isTelegram ?? false;

  Future<void> _startSites(Future<void> settingsHydration) async {
    await _workspaceRegistry.refresh();
    if (!mounted) return;
    _updateWorkspace(() => _registryReady = true);
    if (!_inTelegram) await _ensureGalleryStarted(settingsHydration);
  }

  Future<void> _ensureGalleryStarted([Future<void>? settings]) =>
      _galleryStartup ??= _startGallery(settings);

  Future<void> _startGallery(Future<void>? settings) async {
    await Future.wait([
      _controller.hydrateFromBackend(),
      settings ?? _settingsStore.ensureHydrated(),
    ]);
    if (!mounted) return;
    // When leaving a restored message site, the switch handler owns tab
    // restoration. Applying the startup default would overwrite its snapshot.
    final openingHome = settings != null && !_inTelegram;
    if (openingHome) _applyStartupHomeTab();
    // The ad-hoc macOS debug build can prompt for the login keychain
    // after a rebuild. Restore on account access or refresh instead.
    final deferPawchive =
        kDebugMode && !kIsWeb && defaultTargetPlatform == TargetPlatform.macOS;
    if (!_inTelegram && !deferPawchive) {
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
        final messaging = _inTelegram;
        // Freeze the last artwork tree while the registry points at Telegram.
        // The message tree is disposed on departure to discard private input.
        if (!messaging) _lastGallery = _buildGallery(context);
        final action = !messaging && TickerMode.valuesOf(context).enabled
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
                PtiloRetainedSurface(visible: !messaging, child: gallery),
              if (messaging) _telegramSite(),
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
            siteTitle: mobile
                ? PtiloMobileWorkspacePill(
                    registry: _workspaceRegistry,
                    workspaceController: _controller,
                    onSwitchWorkspace: _switchActiveWorkspace,
                  )
                : null,
            sidebar: mobile
                ? null
                : (messages, select) => VenireSidebar(
                    destinations: messages == null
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
                          ],
                    expanded: expanded,
                    selectedIndex: messages == true ? 1 : 0,
                    onToggle: () => _toggleSidebarExpanded(expanded),
                    onSelected: (index) => select(index == 1),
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
