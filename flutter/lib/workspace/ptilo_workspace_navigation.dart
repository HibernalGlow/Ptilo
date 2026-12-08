part of 'ptilo_interactive_workspace.dart';

extension _PtiloWorkspaceNavigation on _PtiloInteractiveWorkspaceState {
  void _onSelectTab(PtiloTab tab, {bool asRoot = false}) {
    _controller.bubbles.unfocusToMain();
    final isChangingTab = tab != _activeTab;
    setState(() {
      if (asRoot) {
        _tabHistory.clear();
        _showRecommendR18 = false;
      } else if (isChangingTab) {
        _tabHistory.add(_activeTab);
      }
      _activeTab = tab;
      _selectedDetail = null;
    });
    _persistActiveTab();
    if (!isChangingTab) return;
    switch (tab) {
      case PtiloTab.following:
        _controller.loadAuxiliaryRecommendations(
          PtiloRecommendationType.artist,
          onEnter: true,
        );
        if (_controller.followingItems.isEmpty) {
          _controller.loadFollowingFeed(refresh: true);
        }
      case PtiloTab.library:
        _controller.loadBookmarksAndHistory();
      case PtiloTab.ranking:
        if (_controller.rankingItems.isEmpty) {
          _controller.loadRankingFeed(_controller.activeRanking, refresh: true);
        }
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
      _workspaceRegistry.saveSession(id, _captureWorkspaceSessionSnapshot()),
    );
  }

  Future<void> _switchActiveWorkspace(String targetWorkspaceId) async {
    final session = await _workspaceRegistry.switchTo(
      targetWorkspaceId,
      currentSessionSnapshot: _captureWorkspaceSessionSnapshot(),
    );
    final active = _workspaceRegistry.activeWorkspace;
    if (active == null || !mounted) return;
    await _applySwitchedWorkspace(active, preloadedSession: session);
  }

  Future<void> _applySwitchedWorkspace(
    PtiloWorkspaceDef active, {
    Map<String, Object?>? preloadedSession,
  }) async {
    final session =
        preloadedSession ?? await _workspaceRegistry.getSession(active.id);
    if (!mounted) return;

    // 1. 无损恢复搜索词与默认/上次图源（严格受目标空间绑定实例约束）
    final savedQuery = session['searchQuery']?.toString();
    if (savedQuery != null) {
      _controller.setSearchDraft(savedQuery);
    }
    final savedSrc = session['activeSearchSourceId']?.toString();
    final enabledIds = active.enabledInstanceIds;
    final targetSrc =
        (savedSrc != null &&
            savedSrc.isNotEmpty &&
            (enabledIds.isEmpty ||
                enabledIds.contains(savedSrc) ||
                savedSrc == 'all_prisma'))
        ? savedSrc
        : active.resolveDefaultSearchInstanceId();
    if (targetSrc != null &&
        targetSrc.isNotEmpty &&
        targetSrc != _controller.activeSearchSourceId) {
      unawaited(_controller.selectSearchSource(targetSrc));
    }
    final savedFeedMode = (session['activeExternalFeedMode'] as num?)?.toInt();
    if (savedFeedMode != null &&
        savedFeedMode != _controller.activeExternalFeedMode) {
      _controller.activeExternalFeedMode = savedFeedMode;
    }

    // 2. 无损恢复目标空间上次激活 Tab，若被空间门控则回落至空间 homeTabName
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
    if (targetTab != _activeTab) {
      _onSelectTab(targetTab, asRoot: true);
    }
  }

  void _backToPreviousTab() {
    if (_tabHistory.isEmpty && _activeTab == PtiloTab.discover) return;
    setState(() {
      _activeTab = _tabHistory.isEmpty
          ? PtiloTab.discover
          : _tabHistory.removeLast();
    });
    _persistActiveTab();
  }

  void _openRecommendR18() => setState(() => _showRecommendR18 = true);

  void _closeRecommendR18() => setState(() => _showRecommendR18 = false);

  Widget _buildRecommendBranch(Widget feed) => IndexedStack(
    index: _showRecommendR18 ? 1 : 0,
    sizing: StackFit.expand,
    children: [
      TickerMode(enabled: !_showRecommendR18, child: feed),
      if (_showRecommendR18)
        PtiloR18View(
          controller: _controller,
          settingsStore: _settingsStore,
          onOpenDetail: _openDetail,
          onOpenArtist: _controller.openArtistBubble,
          onBack: _closeRecommendR18,
          ignoreHiddenGate: true,
        ),
    ],
  );

  PtiloStructuralBackAction? _currentBackAction() =>
      resolvePtiloStructuralBackAction(
        bubbleBarState: _controller.bubbles.barState,
        isWorkspaceFocused: _controller.bubbles.isWorkspaceFocused,
        hasModalDetail: _selectedDetail != null,
        hasQuickHub: _quickHubOpen,
        hasRecommendR18: _activeTab == PtiloTab.recommend && _showRecommendR18,
        hasTabHistory: _tabHistory.isNotEmpty,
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
          setState(() => _quickHubOpen = false);
        case PtiloStructuralBackAction.collapseBubbleBar:
          _controller.bubbles.setBarState(BubbleBarVisualState.collapsed);
        case PtiloStructuralBackAction.navigateBackInWorkspace:
          _controller.bubbles.navigateBackInWorkspace();
        case PtiloStructuralBackAction.closeModalDetail:
          setState(() => _selectedDetail = null);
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
      final confirmed = await showDialog<bool>(
        context: context,
        builder: (context) => AlertDialog(
          key: const ValueKey('ptilo_confirm_exit_dialog'),
          icon: const Icon(Icons.info_outline),
          title: Text(strings.confirm_exit_title),
          content: Text(strings.confirm_exit_message),
          actions: [
            TextButton(
              onPressed: () => Navigator.pop(context, false),
              child: Text(strings.cancel),
            ),
            TextButton(
              key: const ValueKey('ptilo_confirm_exit_action'),
              onPressed: () => Navigator.pop(context, true),
              style: TextButton.styleFrom(
                foregroundColor: Theme.of(context).colorScheme.error,
              ),
              child: Text(strings.confirm_exit_action),
            ),
          ],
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
