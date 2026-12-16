part of 'ptilo_interactive_workspace.dart';

extension _PtiloWorkspaceFrame on _PtiloInteractiveWorkspaceState {
  Widget _buildGallery(BuildContext context) {
        final dockConfig = PtiloDockConfig.fromSettings(
          _settingsStore,
          workspace: _workspaceRegistry.activeWorkspace,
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
        final shellContent = PtiloSiteIconStyleScope(
          useUnifiedGlyph: _settingsStore.boolValue(
            kPtiloUseUnifiedSiteGlyphIconsKey,
            true,
          ),
          child: PtiloActiveSiteScope(
            site: activeSite,
            child: PtiloWorkspaceSwitcherScope(
            registry: _workspaceRegistry,
            workspaceController: _controller,
            onSwitchWorkspace: _switchActiveWorkspace,
            onWorkspaceSwitched: (active) => _applySwitchedWorkspace(active),
            onCrossSiteReSearch: _crossSiteReSearch,
            child: VenireResponsiveContainer(
                inSwimlane: widget.embedded,
                viewportClassResolver:
                    uiLayoutMode.resolveViewportClassOverride,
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
                      isWorkspaceFocused:
                          _controller.bubbles.isWorkspaceFocused,
                    );
                    final effectiveMobileTabs = [
                      for (final tab in dockConfig.mobileVisibleTabs)
                        if (_workspaceRegistry.activeWorkspace?.allowsTabName(
                              tab.name,
                            ) ??
                            true)
                          tab,
                    ];
                    final effectiveDesktopVisibleTabs = [
                      for (final tab in dockConfig.visibleTabs)
                        if (_workspaceRegistry.activeWorkspace?.allowsTabName(
                              tab.name,
                            ) ??
                            true)
                          tab,
                    ];
                    final effectiveDesktopMainEntryIds = [
                      for (final id in dockConfig.mainEntryIds)
                        if (_workspaceRegistry.activeWorkspace?.allowsTabName(
                              id,
                            ) ??
                            true)
                          id,
                    ];
                    final effectiveDesktopTabIds =
                        effectiveDesktopMainEntryIds.isNotEmpty
                        ? effectiveDesktopMainEntryIds.toSet()
                        : effectiveDesktopVisibleTabs
                              .map((t) => t.name)
                              .toSet();
                    final bottomDockVisible = shouldShowPtiloBottomDock(
                      activeTab: _activeTab,
                      bottomDockTabs: effectiveMobileTabs,
                      hasModalDetail: _selectedDetail != null,
                      isWorkspaceFocused:
                          _controller.bubbles.isWorkspaceFocused,
                      isQuickHubOpen: _quickHubOpen,
                      hideForExpandedBubbles:
                          mobileBubbleDecision.hideBottomDock,
                    );
                    final toggleShortcut = SingleActivator(
                      LogicalKeyboardKey.keyM,
                      shift: true,
                      meta:
                          !kIsWeb &&
                          defaultTargetPlatform == TargetPlatform.macOS,
                      control:
                          kIsWeb ||
                          defaultTargetPlatform != TargetPlatform.macOS,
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
                          child: PtiloNavigationShell(
                            activeTab: _activeTab,
                            settingsStore: _settingsStore,
                            brandLabel:
                                _workspaceRegistry.activeWorkspace?.name,
                            activeArchetype:
                                _workspaceRegistry.activeWorkspace?.archetype ??
                                PtiloSiteArchetype.pixiv,
                            workspaceConfig: buildPtiloSidebarWorkspaceConfig(
                              context: viewportContext,
                              registry: _workspaceRegistry,
                              workspaceController: _controller,
                              onSwitchWorkspace: _switchActiveWorkspace,
                              showHeader: workspaceEntryPlacement.showsHeader,
                              showQuickSwitchStrip:
                                  workspaceEntryPlacement.showsHeader,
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
                                if (_workspaceRegistry.activeWorkspace
                                        ?.allowsTabName(tab.name) ??
                                    true)
                                  tab,
                            ],
                            hasCustomTabOrder: dockConfig.hasCustomOrder,
                            labelDisplayMode: dockConfig.labelDisplayMode,
                            mainEntryIds: [
                              for (final id in dockConfig.mainEntryIds)
                                if (_workspaceRegistry.activeWorkspace
                                        ?.allowsTabName(id) ??
                                    true)
                                  id,
                            ],
                            bottomActionIds: dockConfig.desktopActionIds,
                            mobileVisibleTabs: effectiveMobileTabs,
                            layers: dockConfig.layers,
                            layeredIcons: dockConfig.layeredIcons,
                            dockStyle: dockConfig.dockStyle,
                            bottomDockVisible: bottomDockVisible,
                            hideBottomDockOnScroll: _settingsStore.boolValue(
                              'navigation.bottomBarHideOnScroll',
                              true,
                            ),
                            showBottomDockBubble:
                                mobileBubbleDecision.showInBottomDock,
                            showWorkspaceDockEntry:
                                workspaceEntryPlacement.showsDock,
                            embedBubblesInSidebar:
                                _settingsStore.stringValue(
                                  'navigation.floatingStageStyle',
                                  'floating',
                                ) ==
                                'sidebar',
                            sidebarMaterialEnabled: _settingsStore.boolValue(
                              'appearance.sidebarMaterial',
                              false,
                            ),
                            sidebarMaterialOpacity: _settingsStore
                                    .intValue(
                                      'appearance.sidebarMaterialOpacity',
                                      50,
                                    )
                                    .clamp(0, 100) /
                                100,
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
                            onTabSelect: (tab) =>
                                _onSelectTab(tab, asRoot: true),
                            onToggleSidebarExpand: () => _toggleSidebarExpanded(
                              effectiveSidebarExpanded,
                            ),
                            onCustomizeNavigation: () =>
                                showPtiloDockCustomizationDialog(
                                  viewportContext,
                                  settingsStore: _settingsStore,
                                  workspace: _workspaceRegistry.activeWorkspace,
                                ),
                            onSelectBubble: (id) {
                              _controller.bubbles.selectWorkspace(id);
                              if (id.startsWith('artist:')) {
                                _controller.loadArtistWorkspace(id);
                              }
                              if (id.startsWith('novel:')) {
                                _controller.loadNovelContent(id);
                              }
                            },
                            onDismissBubble: (id) =>
                                _controller.bubbles.dismissWorkspace(id),
                            body: KeyedSubtree(
                              key: _workspaceBodyKey,
                              child: Builder(
                                builder: (context) {
                                  final isPhone =
                                      VenireViewportScope.isCompactOf(context);
                                  final liveReview =
                                      _controller.client.isLiveKotlinDaemon &&
                                      activeSite.isPixiv;
                                  final reviewPool = _controller
                                      .quickReviewPoolForSite(activeSite);

                                  final reduceMotion =
                                      VenireMotionScope.isOff(context) ||
                                      _settingsStore.boolValue(
                                        'appearance.reducedMotion',
                                        false,
                                      );
                                  bool needsTabBack(PtiloTab tab) => isPhone
                                      ? !effectiveMobileTabs.contains(tab)
                                      : !effectiveDesktopTabIds.contains(
                                          tab.name,
                                        );
                                  final baseContent = _buildMainTabs(
                                    reduceMotion: reduceMotion,
                                    children: [
                                      _buildRecommendSurface(
                                        isPhone,
                                        showBackButton: needsTabBack(
                                          PtiloTab.recommend,
                                        ),
                                      ),
                                      PtiloDiscoverView(
                                        controller: _controller,
                                        shelfCheckpointId:
                                            _discoverShelfCheckpointId,
                                        active:
                                            _activeTab == PtiloTab.discover &&
                                            _selectedDetail == null &&
                                            !_controller
                                                .bubbles
                                                .isWorkspaceFocused &&
                                            !_quickHubOpen,
                                        settingsStore: _settingsStore,
                                        onOpenDetail: _openDetail,
                                        onOpenArtist:
                                            _controller.openArtistBubble,
                                        onOpenTagSearch: _openTagSearch,
                                        onOpenRecommend: () =>
                                            _onSelectTab(PtiloTab.recommend),
                                        onOpenRanking: () =>
                                            _onSelectTab(PtiloTab.ranking),
                                        onOpenSearch: () =>
                                            _openSpecialPanelOrTab(
                                              PtiloTab.search,
                                              SpecialPanelKind.search,
                                              'navigation.searchInBubble',
                                            ),
                                        onOpenQuickReview: () =>
                                            _openSpecialPanelOrTab(
                                              PtiloTab.quickReview,
                                              SpecialPanelKind.quickReview,
                                              'navigation.quickReviewInBubble',
                                            ),
                                        onOpenSettings: () =>
                                            _openSpecialPanelOrTab(
                                              PtiloTab.settings,
                                              SpecialPanelKind.settings,
                                              'navigation.settingsInBubble',
                                            ),
                                        onOpenLayoutPopover:
                                            _showLayoutDensityPopover,
                                        showBackButton: needsTabBack(
                                          PtiloTab.discover,
                                        ),
                                        onBack: _backToPreviousTab,
                                        onSync: _controller.triggerCloudSync,
                                        topBarBubble:
                                            _buildMobileTopBarBubble(),
                                        desktopMoreMenu: isPhone
                                            ? null
                                            : _buildDesktopMoreMenu(),
                                      ),
                                      PtiloRankingView(
                                        controller: _controller,
                                        settingsStore: _settingsStore,
                                        onOpenDetail: _openDetail,
                                        onOpenArtist:
                                            _controller.openArtistBubble,
                                        showBackButton: needsTabBack(
                                          PtiloTab.ranking,
                                        ),
                                        onBack: _backToPreviousTab,
                                        onSync: _controller.triggerCloudSync,
                                        onOpenSettings: () =>
                                            _openSpecialPanelOrTab(
                                              PtiloTab.settings,
                                              SpecialPanelKind.settings,
                                              'navigation.settingsInBubble',
                                            ),
                                        onOpenSearch: () =>
                                            _openSpecialPanelOrTab(
                                              PtiloTab.search,
                                              SpecialPanelKind.search,
                                              'navigation.searchInBubble',
                                            ),
                                        onSubmitSearch: _openTagSearch,
                                        onOpenQuickReview: () =>
                                            _openSpecialPanelOrTab(
                                              PtiloTab.quickReview,
                                              SpecialPanelKind.quickReview,
                                              'navigation.quickReviewInBubble',
                                            ),
                                        topBarBubble:
                                            _buildMobileTopBarBubble(),
                                      ),
                                      _buildFollowingSurface(
                                        showBackButton: needsTabBack(
                                          PtiloTab.following,
                                        ),
                                      ),
                                      PtiloSearchView(
                                        allowSystemBack:
                                            childBackEnabled &&
                                            _activeTab == PtiloTab.search,
                                        controller: _controller,
                                        settingsStore: _settingsStore,
                                        onOpenDetail: _openDetail,
                                        onOpenArtist:
                                            _controller.openArtistBubble,
                                        onHandoffWorks: _handoffWorks,
                                        showBackButton: needsTabBack(
                                          PtiloTab.search,
                                        ),
                                        onBack: _backToPreviousTab,
                                        onSync: _controller.triggerCloudSync,
                                        onOpenSettings: () =>
                                            _openSpecialPanelOrTab(
                                              PtiloTab.settings,
                                              SpecialPanelKind.settings,
                                              'navigation.settingsInBubble',
                                            ),
                                        onOpenQuickReview: () =>
                                            _openSpecialPanelOrTab(
                                              PtiloTab.quickReview,
                                              SpecialPanelKind.quickReview,
                                              'navigation.quickReviewInBubble',
                                            ),
                                        topBarBubble:
                                            _buildMobileTopBarBubble(),
                                        onPopOutToBubble: () {
                                          if (_activeTab == PtiloTab.search) {
                                            _backToPreviousTab();
                                          }
                                          _controller.openSpecialPanelBubble(
                                            SpecialPanelKind.search,
                                            initialWindowMode:
                                                WorkspaceWindowMode.floating,
                                          );
                                        },
                                        onPopOutLocalRankingToBubble: () {
                                          if (_activeTab == PtiloTab.search) {
                                            _backToPreviousTab();
                                          }
                                          _controller.openSpecialPanelBubble(
                                            SpecialPanelKind.localRanking,
                                            initialWindowMode:
                                                WorkspaceWindowMode.floating,
                                          );
                                        },
                                      ),
                                      PtiloLibraryView(
                                        allowSystemBack:
                                            childBackEnabled &&
                                            _activeTab == PtiloTab.library,
                                        initialSectionIndex:
                                            _libraryTargetSection,
                                        controller: _controller,
                                        settingsStore: _settingsStore,
                                        onOpenDetail: _openDetail,
                                        onOpenArtist:
                                            _controller.openArtistBubble,
                                        showBackButton: needsTabBack(
                                          PtiloTab.library,
                                        ),
                                        onBack: _backToPreviousTab,
                                        onSync: _controller.triggerCloudSync,
                                        onOpenSettings: () =>
                                            _openSpecialPanelOrTab(
                                              PtiloTab.settings,
                                              SpecialPanelKind.settings,
                                              'navigation.settingsInBubble',
                                            ),
                                        onOpenSearch: () =>
                                            _openSpecialPanelOrTab(
                                              PtiloTab.search,
                                              SpecialPanelKind.search,
                                              'navigation.searchInBubble',
                                            ),
                                        onSubmitSearch: _openTagSearch,
                                        onOpenQuickReview: () =>
                                            _openSpecialPanelOrTab(
                                              PtiloTab.quickReview,
                                              SpecialPanelKind.quickReview,
                                              'navigation.quickReviewInBubble',
                                            ),
                                        topBarBubble:
                                            _buildMobileTopBarBubble(),
                                      ),
                                      PtiloKeepView(
                                        controller: _controller,
                                        settingsStore: _settingsStore,
                                        onOpenDetail: _openDetail,
                                        onOpenArtist:
                                            _controller.openArtistBubble,
                                        showBackButton: needsTabBack(
                                          PtiloTab.keep,
                                        ),
                                        onBack: _backToPreviousTab,
                                        onSync: _controller.triggerCloudSync,
                                        onOpenSettings: () =>
                                            _openSpecialPanelOrTab(
                                              PtiloTab.settings,
                                              SpecialPanelKind.settings,
                                              'navigation.settingsInBubble',
                                            ),
                                        onOpenSearch: () =>
                                            _openSpecialPanelOrTab(
                                              PtiloTab.search,
                                              SpecialPanelKind.search,
                                              'navigation.searchInBubble',
                                            ),
                                        onSubmitSearch: _openTagSearch,
                                        onOpenQuickReview: () =>
                                            _openSpecialPanelOrTab(
                                              PtiloTab.quickReview,
                                              SpecialPanelKind.quickReview,
                                              'navigation.quickReviewInBubble',
                                            ),
                                        topBarBubble:
                                            _buildMobileTopBarBubble(),
                                      ),
                                      PtiloWatchLaterView(
                                        controller: _controller,
                                        settingsStore: _settingsStore,
                                        onOpenDetail: _openDetail,
                                        onOpenArtist:
                                            _controller.openArtistBubble,
                                        showBackButton: needsTabBack(
                                          PtiloTab.watchLater,
                                        ),
                                        onBack: _backToPreviousTab,
                                        onSync: _controller.triggerCloudSync,
                                        onOpenSettings: () =>
                                            _openSpecialPanelOrTab(
                                              PtiloTab.settings,
                                              SpecialPanelKind.settings,
                                              'navigation.settingsInBubble',
                                            ),
                                        onOpenSearch: () =>
                                            _openSpecialPanelOrTab(
                                              PtiloTab.search,
                                              SpecialPanelKind.search,
                                              'navigation.searchInBubble',
                                            ),
                                        onSubmitSearch: _openTagSearch,
                                        onOpenQuickReview: () =>
                                            _openSpecialPanelOrTab(
                                              PtiloTab.quickReview,
                                              SpecialPanelKind.quickReview,
                                              'navigation.quickReviewInBubble',
                                            ),
                                        topBarBubble:
                                            _buildMobileTopBarBubble(),
                                      ),
                                      PtiloQuickReviewPage(
                                        onOpenInBubble: (art) =>
                                            _controller.pinArtworkToBubble(art),
                                        onHandoffWorks: _handoffWorks,
                                        artworks: reviewPool,
                                        ready:
                                            !liveReview ||
                                            _controller.quickReviewReady,
                                        active:
                                            _activeTab ==
                                                PtiloTab.quickReview &&
                                            _controller
                                                    .bubbles
                                                    .activeWorkspace ==
                                                null,
                                        settingsStore: liveReview
                                            ? _settingsStore
                                            : null,
                                        topBarSettingsStore: _settingsStore,
                                        workspaceController: _controller,
                                        showBackButton: needsTabBack(
                                          PtiloTab.quickReview,
                                        ),
                                        onBack: _backToPreviousTab,
                                        onSync: _controller.triggerCloudSync,
                                        onOpenSettings: () =>
                                            _openSpecialPanelOrTab(
                                              PtiloTab.settings,
                                              SpecialPanelKind.settings,
                                              'navigation.settingsInBubble',
                                            ),
                                        onOpenSearch: () =>
                                            _openSpecialPanelOrTab(
                                              PtiloTab.search,
                                              SpecialPanelKind.search,
                                              'navigation.searchInBubble',
                                            ),
                                        onSubmitSearch: _openTagSearch,
                                        topBarBubble:
                                            _buildMobileTopBarBubble(),
                                        onOpenDetailPage: _openDetail,
                                        onOpenBubbles: _controller
                                            .bubbles
                                            .toggleBarExpanded,
                                        bubbleCount: _controller
                                            .bubbles
                                            .workspaces
                                            .length,
                                        onOpenLayoutPopover:
                                            _showLayoutDensityPopover,
                                        enableDragFollow:
                                            _controller.cardDragFollow,
                                        onRetryRestore: liveReview
                                            ? _controller
                                                  .syncQuickReviewForActiveAccount
                                            : null,
                                        onRestoreBatch: liveReview
                                            ? _controller
                                                  .restoreQuickReviewWorks
                                            : null,
                                        onSavePreferences: liveReview
                                            ? _controller
                                                  .saveQuickReviewPreferences
                                            : null,
                                        onPreviousBatch: liveReview
                                            ? _controller
                                                  .previousQuickReviewFromRust
                                            : null,
                                        onCompleteBatch: liveReview
                                            ? _controller
                                                  .completeQuickReviewFromRust
                                            : null,
                                        onStartBatch: liveReview
                                            ? ({bool refresh = false}) =>
                                                  _controller
                                                      .startQuickReviewFromRust(
                                                        refresh: refresh,
                                                      )
                                            : null,
                                        onAdvanceBatch: liveReview
                                            ? _controller
                                                  .advanceQuickReviewFromRust
                                            : null,
                                        controller: _controller.quickReview,
                                        currentIndex: _reviewIndex,
                                        client: _controller.client,
                                        bookmarkedIds:
                                            _controller.bookmarkedIds,
                                        keptIds: _controller.keptIds,
                                        hasAccount:
                                            _controller
                                                .authStatus
                                                ?.authenticated ??
                                            true,
                                        onAdvanceIndex: (next) =>
                                            _updateWorkspace(
                                              () => _reviewIndex = next,
                                            ),
                                        onOpenDetail: _openDetail,
                                        onToggleBookmark:
                                            _controller.toggleBookmark,
                                        onToggleKeep: _controller.toggleKeep,
                                        onOpenArtist:
                                            _controller.openArtistBubble,
                                        onTogglePresentation: () {
                                          if (_activeTab ==
                                              PtiloTab.quickReview) {
                                            _backToPreviousTab();
                                          }
                                          _controller.openSpecialPanelBubble(
                                            SpecialPanelKind.quickReview,
                                            initialWindowMode:
                                                WorkspaceWindowMode.floating,
                                          );
                                        },
                                      ),
                                      PtiloStatsView(
                                        controller: _controller,
                                        settingsStore: _settingsStore,
                                        onOpenDetail: _openDetail,
                                        onOpenTagSearch: _openTagSearch,
                                        onSync: _controller.triggerCloudSync,
                                        onOpenSettings: () =>
                                            _openSpecialPanelOrTab(
                                              PtiloTab.settings,
                                              SpecialPanelKind.settings,
                                              'navigation.settingsInBubble',
                                            ),
                                        onOpenSearch: () =>
                                            _openSpecialPanelOrTab(
                                              PtiloTab.search,
                                              SpecialPanelKind.search,
                                              'navigation.searchInBubble',
                                            ),
                                        onSubmitSearch: _openTagSearch,
                                        onOpenQuickReview: () =>
                                            _openSpecialPanelOrTab(
                                              PtiloTab.quickReview,
                                              SpecialPanelKind.quickReview,
                                              'navigation.quickReviewInBubble',
                                            ),
                                        topBarBubble:
                                            _buildMobileTopBarBubble(),
                                        showBackButton: needsTabBack(
                                          PtiloTab.stats,
                                        ),
                                        onBack: _backToPreviousTab,
                                      ),
                                      PtiloMePage(
                                        controller: _controller,
                                        settingsStore: _settingsStore,
                                        sidebarExpanded:
                                            effectiveSidebarExpanded,
                                        onToggleSidebarExpanded: () =>
                                            _toggleSidebarExpanded(
                                              effectiveSidebarExpanded,
                                            ),
                                        onNavigateTab: _onSelectTab,
                                        onOpenLibrarySection:
                                            _openLibrarySection,
                                        onOpenDetail: _openDetail,
                                        showBackButton: needsTabBack(
                                          PtiloTab.me,
                                        ),
                                        onBack: _backToPreviousTab,
                                        topBarBubble:
                                            _buildMobileTopBarBubble(),
                                      ),
                                      PtiloDownloadsView(
                                        controller: _controller,
                                        settingsStore: _settingsStore,
                                        onOpenDetail: _openDetail,
                                        onSync: _controller.triggerCloudSync,
                                        onOpenSettings: () =>
                                            _openSpecialPanelOrTab(
                                              PtiloTab.settings,
                                              SpecialPanelKind.settings,
                                              'navigation.settingsInBubble',
                                            ),
                                        onOpenSearch: () =>
                                            _openSpecialPanelOrTab(
                                              PtiloTab.search,
                                              SpecialPanelKind.search,
                                              'navigation.searchInBubble',
                                            ),
                                        onSubmitSearch: _openTagSearch,
                                        onOpenQuickReview: () =>
                                            _openSpecialPanelOrTab(
                                              PtiloTab.quickReview,
                                              SpecialPanelKind.quickReview,
                                              'navigation.quickReviewInBubble',
                                            ),
                                        topBarBubble:
                                            _buildMobileTopBarBubble(),
                                        showBackButton: needsTabBack(
                                          PtiloTab.downloads,
                                        ),
                                        onBack: _backToPreviousTab,
                                      ),
                                      PtiloSettingsView(
                                        allowSystemBack:
                                            childBackEnabled &&
                                            _activeTab == PtiloTab.settings,
                                        controller: _controller,
                                        settingsStore: _settingsStore,
                                        sidebarExpanded:
                                            effectiveSidebarExpanded,
                                        onToggleSidebarExpanded: () =>
                                            _toggleSidebarExpanded(
                                              effectiveSidebarExpanded,
                                            ),
                                        showBackButton: needsTabBack(
                                          PtiloTab.settings,
                                        ),
                                        onBack: needsTabBack(PtiloTab.settings)
                                            ? _backToPreviousTab
                                            : null,
                                        onSync: _controller.triggerCloudSync,
                                        onOpenSearch: () =>
                                            _openSpecialPanelOrTab(
                                              PtiloTab.search,
                                              SpecialPanelKind.search,
                                              'navigation.searchInBubble',
                                            ),
                                        onSubmitSearch: _openTagSearch,
                                        onOpenQuickReview: () =>
                                            _openSpecialPanelOrTab(
                                              PtiloTab.quickReview,
                                              SpecialPanelKind.quickReview,
                                              'navigation.quickReviewInBubble',
                                            ),
                                        topBarBubble:
                                            _buildMobileTopBarBubble(),
                                        onPopOutToBubble: () {
                                          if (_activeTab == PtiloTab.settings) {
                                            _backToPreviousTab();
                                          }
                                          _controller.openSpecialPanelBubble(
                                            SpecialPanelKind.settings,
                                            initialWindowMode:
                                                WorkspaceWindowMode.floating,
                                          );
                                        },
                                      ),
                                    ],
                                  );

                                  final predictiveBackEnabled = _settingsStore
                                      .boolValue(
                                        'navigation.predictiveBackEnabled',
                                        true,
                                      );
                                  return Stack(
                                    children: [
                                      _buildRetainedSurfaces(
                                        baseContent: baseContent,
                                        viewportWidth: viewportWidth,
                                        isPhone: isPhone,
                                        reduceMotion: reduceMotion,
                                        predictiveBackEnabled:
                                            predictiveBackEnabled,
                                        effectiveSidebarExpanded:
                                            effectiveSidebarExpanded,
                                        backAction: backAction,
                                      ),
                                      if (!widget.embedded &&
                                          _controller.bubbles.windowMode !=
                                              WorkspaceWindowMode.floating)
                                        Padding(
                                          padding: EdgeInsets.only(
                                            bottom:
                                                (isPhone &&
                                                    _controller
                                                            .bubbles
                                                            .barState ==
                                                        BubbleBarVisualState
                                                            .expanded)
                                                ? 74.0
                                                : 0.0,
                                          ),
                                          child: WorkspaceBubbleBarOverlay(
                                            controller: _controller.bubbles,
                                            isPhone: isPhone,
                                            hasSideRail: !isPhone,
                                            sideRailInset: _sidebarExpanded
                                                ? 244.0
                                                : 96.0,
                                            hideCollapsedPhoneBubble:
                                                !mobileBubbleDecision
                                                    .showFloatingCapsule ||
                                                (_activeTab ==
                                                        PtiloTab.quickReview &&
                                                    isPhone &&
                                                    PtiloQuickReviewControlConfigStore
                                                        .instance
                                                        .usesRightDialOnPhone),
                                            mobileBubblePlacement:
                                                mobileBubblePlacement,
                                            predictiveBackEnabled:
                                                predictiveBackEnabled,
                                            imageBuilder:
                                                _buildBubbleAvatarImage,
                                            onSelectWorkspace:
                                                _selectAndHydrateBubble,
                                            onDismissWorkspace: _controller
                                                .bubbles
                                                .dismissWorkspace,
                                            onOpenDiscoverFeed: () =>
                                                _onSelectTab(PtiloTab.discover),
                                          ),
                                        ),
                                      if (_quickHubOpen)
                                        VenirePredictiveBackContainer(
                                          enabled: true,
                                          predictiveEnabled:
                                              predictiveBackEnabled,
                                          showDestinationScrim: false,
                                          onBack: () => _updateWorkspace(
                                            () => _quickHubOpen = false,
                                          ),
                                          child: _PtiloQuickHubOverlay(
                                            controller: _controller,
                                            isPhone: isPhone,
                                            activeLayout: _quickHubLayout,
                                            onChangeLayout: (layout) =>
                                                _updateWorkspace(
                                                  () =>
                                                      _quickHubLayout = layout,
                                                ),
                                            onSelectWorkspace: (id) {
                                              _updateWorkspace(
                                                () => _quickHubOpen = false,
                                              );
                                              _controller.bubbles
                                                  .selectWorkspace(
                                                    id,
                                                    collapseBar: true,
                                                  );
                                              if (id.startsWith('artist:')) {
                                                {
                                                  _controller
                                                      .loadArtistWorkspace(id);
                                                }
                                              } else if (id.startsWith(
                                                'novel:',
                                              )) {
                                                _controller.loadNovelContent(
                                                  id,
                                                );
                                              }
                                            },
                                            onDismissWorkspace: _controller
                                                .bubbles
                                                .dismissWorkspace,
                                            onOpenDiscoverFeed: () {
                                              _updateWorkspace(
                                                () => _quickHubOpen = false,
                                              );
                                              _onSelectTab(PtiloTab.discover);
                                            },
                                            onDismiss: () => _updateWorkspace(
                                              () => _quickHubOpen = false,
                                            ),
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
                                                message:
                                                    _controller.lastSyncStatus,
                                                onDismiss: () =>
                                                    _updateWorkspace(
                                                      () =>
                                                          _dismissedTopNotice =
                                                              true,
                                                    ),
                                              ),
                                            ),
                                          ),
                                        ),
                                      if (_settingsStore.boolValue(
                                            'navigation.pulseHubEnabled',
                                            true,
                                          ) &&
                                          !isPhone &&
                                          (_controller
                                                  .downloadTasks
                                                  .isNotEmpty ||
                                              _controller.lastSyncStatus !=
                                                  null))
                                        Positioned(
                                          right: 16,
                                          bottom: 16,
                                          width: 240,
                                          child: FadeScaleEnterBox(
                                            child: PtiloGlobalHubOverlay(
                                              activeTasks: _controller
                                                  .downloadTasks
                                                  .length,
                                              syncStatus:
                                                  _controller.lastSyncStatus,
                                              onOpenDownloads: () =>
                                                  _onSelectTab(
                                                    PtiloTab.downloads,
                                                  ),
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
        final syncAwareContent = PtiloSyncStatusScope(
          status: PtiloSyncStatus(
            phase: _controller.syncPhase,
            pendingCount: _controller.pendingSyncCount,
            configured: _controller.cloudSyncConfigured,
          ),
          child: shellContent,
        );
        final gestureWrapped = _withWorkspaceGestures(
          context,
          syncAwareContent,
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
  }
}
