part of 'ptilo_interactive_workspace.dart';

extension _PtiloWorkspaceSurfaces on _PtiloInteractiveWorkspaceState {
  String? get _discoverShelfCheckpointId {
    if (!_viewportIdentityReady) return null;
    final host = widget.embedded ? 'panel' : 'root';
    final workspaceId = Uri.encodeComponent(
      _workspaceRegistry.activeWorkspaceId,
    );
    return 'flutter.viewport.v1:$host:$workspaceId:${_controller.activeAccountId}:discover.shelf';
  }

  Widget _buildMainTabs({
    required bool reduceMotion,
    required List<Widget> children,
  }) {
    assert(
      children.length == PtiloTab.values.length,
      'Main tab children (${children.length}) must match PtiloTab.values (${PtiloTab.values.length})',
    );
    return VenireRetainedTabSwitcher(
      index: _activeTab.index,
      reduceMotion: reduceMotion,
      children: [
        for (final (index, page) in children.indexed)
          RestorationScope(
            restorationId: PtiloTab.values[index].name,
            child: VenireEnergyScope(
              family: PtiloTab.values[index].energyFamily,
              child: ExcludeFocus(
                excluding: index != _activeTab.index,
                child: page,
              ),
            ),
          ),
      ],
    );
  }

  Widget _buildRecommendSurface(bool isPhone, {bool showBackButton = false}) {
    final active = _workspaceRegistry.activeWorkspace;
    final usePluginHome =
        active != null &&
        active.hasPluginHome &&
        active.allowsTabName('RECOMMEND');
    if (usePluginHome) {
      final sourceId = PtiloSiteProtocol.resolveInstance(
        _controller.sourceRegistry,
        active.resolveDefaultSearchInstanceId()!,
      );
      final existing = _visitedPluginHomes[active.id];
      if (existing == null || existing.sourceId != sourceId) {
        _visitedPluginHomes[active.id] = (
          workspaceId: active.id,
          sourceId: sourceId,
          key: GlobalKey<PtiloSiteHomeState>(),
        );
      }
    } else {
      _visitedPixivRecommend = true;
      _recommendLayouts.add(isPhone);
      _visitedRecommendR18 |= _showRecommendR18;
    }

    return Stack(
      fit: StackFit.expand,
      children: [
        if (_visitedPixivRecommend)
          PtiloRetainedSurface(
            key: const ValueKey('recommend_pixiv_root'),
            visible: !usePluginHome,
            child: Stack(
              fit: StackFit.expand,
              children: [
                for (final phone in [false, true])
                  if (_recommendLayouts.contains(phone))
                    PtiloRetainedSurface(
                      key: ValueKey(phone),
                      visible: phone == isPhone && !_showRecommendR18,
                      child: phone
                          ? _buildMobileRecommendFeed(
                              showBackButton: showBackButton,
                            )
                          : PtiloRecommendView(
                              controller: _controller,
                              settingsStore: _settingsStore,
                              onOpenDetail: _openDetail,
                              onOpenArtist: _controller.openArtistBubble,
                              onOpenTagSearch: _openTagSearch,
                              onOpenRanking: () =>
                                  _onSelectTab(PtiloTab.ranking),
                              onOpenQuickReview: () => _openSpecialPanelOrTab(
                                PtiloTab.quickReview,
                                SpecialPanelKind.quickReview,
                                'navigation.quickReviewInBubble',
                              ),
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
                              onOpenLayoutPopover: _showLayoutDensityPopover,
                              desktopMoreMenu: _buildDesktopMoreMenu(),
                              onOpenR18: _openRecommendR18,
                              showBackButton: showBackButton,
                              onBack: _backToPreviousTab,
                            ),
                    ),
                if (_visitedRecommendR18)
                  PtiloRetainedSurface(
                    key: const ValueKey('recommend_r18'),
                    visible: _showRecommendR18,
                    child: PtiloR18View(
                      controller: _controller,
                      settingsStore: _settingsStore,
                      onOpenDetail: _openDetail,
                      onOpenArtist: _controller.openArtistBubble,
                      onBack: _closeRecommendR18,
                      ignoreHiddenGate: true,
                    ),
                  ),
              ],
            ),
          ),
        for (final entry in _visitedPluginHomes.values)
          PtiloRetainedSurface(
            key: ValueKey('site_home_${entry.workspaceId}'),
            visible: usePluginHome && active.id == entry.workspaceId,
            child: PtiloSiteHome(
              key: entry.key,
              controller: _controller,
              settingsStore: _settingsStore,
              workspaceId: entry.workspaceId,
              sourceId: entry.sourceId,
              feeds:
                  PtiloSiteProtocol.forSource(entry.sourceId).home.isNotEmpty
                  ? PtiloSiteProtocol.forSource(entry.sourceId).home
                  : const [PtiloHomeFeed.latest],
              active:
                  _activeTab == PtiloTab.recommend &&
                  usePluginHome &&
                  active.id == entry.workspaceId,
              onOpenDetail: _openDetail,
              onOpenTagSearch: _openTagSearch,
              onBack: showBackButton ? _backToPreviousTab : null,
              topBarBubble: _buildMobileTopBarBubble(),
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
              onOpenLayoutPopover: _showLayoutDensityPopover,
              desktopMoreMenu: isPhone ? null : _buildDesktopMoreMenu(),
            ),
          ),
      ],
    );
  }

  Widget _buildRetainedSurfaces({
    required Widget baseContent,
    required double viewportWidth,
    required bool isPhone,
    required bool reduceMotion,
    required bool predictiveBackEnabled,
    required bool effectiveSidebarExpanded,
    required PtiloStructuralBackAction? backAction,
  }) {
    final focused = _controller.bubbles.isWorkspaceFocused;
    final activeTab = _activeTab;
    final canPredictQuickTabBack =
        !_quickHubOpen &&
        _controller.bubbles.barState != BubbleBarVisualState.expanded &&
        backAction == PtiloStructuralBackAction.popTab &&
        activeTab != PtiloTab.search &&
        activeTab != PtiloTab.settings;
    final detailZoneConfig = loadPtiloDetailCustomization(_settingsStore)
        .resolveForContext(PtiloDetailContextIds.fromMainTab(activeTab));
    final showDetailPlaceholder =
        !isPhone &&
        !_tabDetails.containsKey(activeTab) &&
        _detailTabSupportsDetail(activeTab) &&
        !_detailSidebarPlaceholderClosed &&
        _settingsStore.boolValue(
          'cards.detailSidebarPlaceholderEnabled',
          true,
        ) &&
        detailZoneConfig.presentationStyle ==
            PtiloDetailPresentationStyle.sidePanel &&
        detailZoneConfig.sidebarPinned;
    // Move the semantics boundary with the retained tabs. Replacing it when
    // opening the inspector would reparent every accessible feed control.
    final mainFeedSurface = KeyedSubtree(
      key: _mainTabsKey,
      child: Semantics(
        key: const ValueKey('main_feed'),
        container: true,
        explicitChildNodes: true,
        child: VenirePredictiveBackContainer(
          enabled:
              !_tabDetails.containsKey(activeTab) && canPredictQuickTabBack,
          predictiveEnabled: predictiveBackEnabled,
          onBack: _backToPreviousTab,
          child: baseContent,
        ),
      ),
    );
    // 在常规 build 阶段直接基于视口与侧栏宽度计算可用宽度，不再用 LayoutBuilder 包裹
    // 含 _mainTabsKey (GlobalKey) 的 Stack，避免在 _RenderLayoutBuilder.performLayout
    // 阶段重挂载 GlobalKey 触发 RenderFlex 变更断言、Duplicate GlobalKey 与 _dependents.isEmpty 崩溃。
    final isTablet = !isPhone && viewportWidth < 1024;
    final sidebarWidth = isPhone
        ? 0.0
        : PtiloSidebarMetrics.width(
                expanded: (widget.embedded && isTablet)
                    ? false
                    : effectiveSidebarExpanded,
                isTablet: isTablet,
              ) +
              10.0;
    final availableWidth = (viewportWidth - sidebarWidth).clamp(
      0.0,
      double.infinity,
    );
    final placeholderSidebarWidth =
        (_placeholderSidebarWidth ?? detailZoneConfig.sidebarWidth).clamp(
          280.0,
          820.0,
        );
    final placeholderPlacement = showDetailPlaceholder
        ? resolvePtiloDetailPlaceholderPlacement(
            presentationStyle: detailZoneConfig.presentationStyle,
            sidebarSide: detailZoneConfig.sidebarSide,
            sidebarPinned: detailZoneConfig.sidebarPinned,
            autoAdaptForNarrowWidth: detailZoneConfig.autoAdaptForNarrowWidth,
            narrowWidthFallbackStyle: detailZoneConfig.narrowWidthFallbackStyle,
            availableWidth: availableWidth,
            sidebarWidth: placeholderSidebarWidth,
            isPhone: isPhone,
          )
        : null;
    _tabDetailHostKeys.removeWhere((tab, _) => !_tabDetails.containsKey(tab));
    final activeDetailEntry = _tabDetails[activeTab];
    final activeDetailPlacement = activeDetailEntry == null
        ? null
        : resolvePtiloDetailPlacement(
            presentationStyle: detailZoneConfig.presentationStyle,
            sidebarSide: detailZoneConfig.sidebarSide,
            sidebarPinned: detailZoneConfig.sidebarPinned,
            autoAdaptForNarrowWidth: detailZoneConfig.autoAdaptForNarrowWidth,
            narrowWidthFallbackStyle: detailZoneConfig.narrowWidthFallbackStyle,
            availableWidth: availableWidth,
            sidebarWidth: placeholderSidebarWidth,
            isPhone: isPhone,
          );

    Widget buildTabDetailHost(PtiloTab tab, _PtiloTabDetailStack stack) {
      return KeyedSubtree(
        key: _tabDetailHostKeys.putIfAbsent(tab, GlobalKey.new),
        child: VenireEnergyScope(
          family: tab.energyFamily,
          child: PtiloWebMediaDetailLifecycle(
            artworks: [for (final tabEntry in stack.tabs) tabEntry.artwork],
            child: PtiloLiveDetailHost(
              availableWidth: availableWidth,
              predictiveBackEnabled: !focused && tab == activeTab,
              predictiveBackAnimated: predictiveBackEnabled,
              artwork: stack.active.artwork,
              controller: _controller,
              settingsStore: _settingsStore,
              detailContextId: PtiloDetailContextIds.fromMainTab(tab),
              isPhone: isPhone,
              initialPage: stack.active.page,
              detailTabs: [
                for (final tabEntry in stack.tabs)
                  VenireSideDetailTab(
                    id: _PtiloTabDetailStack.tabIdOf(tabEntry.artwork),
                    label: tabEntry.artwork.title.trim().isEmpty
                        ? t.ptilo.detail_untitled
                        : tabEntry.artwork.title.trim(),
                    leading: VenireSideDetailTabCover(
                      fallbackIcon: Icons.image_rounded,
                      child: PtiloAsyncImage(
                        url: tabEntry.artwork.cardThumbnailUrl,
                        client: _controller.client,
                        isThumbnail: true,
                        decodeLogicalWidth: 64,
                        headers: tabEntry.artwork.mediaHeaders.isEmpty
                            ? null
                            : tabEntry.artwork.mediaHeaders,
                        fallbackTopColor: tabEntry.artwork.topColor,
                        fallbackBottomColor: tabEntry.artwork.bottomColor,
                      ),
                    ),
                    closable: true,
                    itemKey: ValueKey(
                      'ptilo_detail_tab_${tabEntry.artwork.sourceId}_${tabEntry.artwork.id}',
                    ),
                  ),
              ],
              activeDetailTabId: _PtiloTabDetailStack.tabIdOf(
                stack.active.artwork,
              ),
              onSelectDetailTab: (tabId) => _selectTabDetailById(tab, tabId),
              onCloseDetailTab: (tabId) => _closeTabDetailById(tab, tabId),
              onCloseOtherDetailTabs: (tabId) =>
                  _closeOtherTabDetails(tab, tabId),
              onCloseDetailTabsToRight: (tabId) =>
                  _closeTabDetailsToRight(tab, tabId),
              onReorderDetailTabs: (oldIndex, newIndex) =>
                  _reorderTabDetails(tab, oldIndex, newIndex),
              onCloseAllDetailTabs: () => _closeAllTabDetails(tab),
              onActivePageChanged: (page) =>
                  _updateActiveTabDetailPage(tab, page),
              onSwitchPreviousArtwork: _canStepTabDetail(tab, -1)
                  ? () => _stepTabDetail(tab, -1)
                  : null,
              onSwitchNextArtwork: _canStepTabDetail(tab, 1)
                  ? () => _stepTabDetail(tab, 1)
                  : null,
              onClose: () => _closeActiveTabDetail(tab),
              onPinToBubble: () {
                final activeEntry = stack.active;
                _closeActiveTabDetail(tab);
                _controller.pinArtworkToBubble(
                  activeEntry.artwork,
                  page: activeEntry.page,
                );
              },
              onOpenArtwork: (art, {int page = 0}) => _openDetailInTab(
                tab,
                art,
                page: page,
                preserveExistingTabs: true,
              ),
              onOpenTagSearch: tab == PtiloTab.search
                  ? (tag) =>
                        _controller.openDetailTagSearch(tag, stack.active.artwork)
                  : _openTagSearch,
              onSearchTagFromMenu: (tag) {
                if (tab != PtiloTab.search &&
                    !_settingsStore.boolValue(
                      'navigation.tagSearchInBubble',
                      true,
                    )) {
                  _openTagSearch(tag);
                  return;
                }
                _controller.openDetailTagSearch(tag, stack.active.artwork);
              },
              onHandoffToRossi: _handoffToRossiReader,
              onHandoffWorks: _handoffWorks,
              onHandoffNovel: handoffNovelForTest,
            ),
          ),
        ),
      );
    }

    final activeIsDocked =
        activeDetailEntry != null &&
        activeDetailPlacement != null &&
        activeDetailPlacement.isDocked;
    final activeIsOverlay =
        activeDetailEntry != null &&
        activeDetailPlacement != null &&
        !activeDetailPlacement.isDocked;
    final dockedPlacement = activeIsDocked
        ? activeDetailPlacement
        : (activeDetailEntry == null ? placeholderPlacement : null);
    final Widget? dockedDetail = activeIsDocked
        ? PtiloRetainedSurface(
            key: ValueKey('docked_${activeTab.name}'),
            visible: true,
            child: buildTabDetailHost(activeTab, activeDetailEntry),
          )
        : (activeDetailEntry == null && placeholderPlacement != null
              ? PtiloIllustInspectorPlaceholder(
                  sidebarSide: detailZoneConfig.sidebarSide,
                )
              : null);
    final overlayEntries = [
      for (final entry in _tabDetails.entries)
        if (!(activeIsDocked && entry.key == activeTab)) entry,
    ];
    final Widget? overlay = overlayEntries.isEmpty
        ? null
        : Stack(
            fit: StackFit.expand,
            children: [
              for (final entry in overlayEntries)
                PtiloRetainedSurface(
                  key: ValueKey(entry.key),
                  visible: activeIsOverlay && entry.key == activeTab,
                  child: buildTabDetailHost(entry.key, entry.value),
                ),
            ],
          );
    void persistSidebarWidth() {
      final width = _placeholderSidebarWidth;
      if (width == null) return;
      final current = loadPtiloDetailCustomization(_settingsStore);
      final next = current.updateEffectiveForContext(
        PtiloDetailContextIds.fromMainTab(activeTab),
        (c) => c.copyWith(sidebarWidth: width),
      );
      savePtiloDetailCustomization(_settingsStore, next);
      _updateWorkspace(() => _placeholderSidebarWidth = null);
    }

    // mainFeedSurface 终身固定在 PtiloDetailStage 槽位 0，绝不随详情开关或形态切换而迁移/失活。
    final main = PtiloDetailStage(
      background: mainFeedSurface,
      dockedPlacement: dockedPlacement,
      sidebarWidth: placeholderSidebarWidth,
      availableWidth: availableWidth,
      dockedDetail: dockedDetail,
      onResizeSidebarDelta: (delta) =>
          _updatePlaceholderSidebarWidth(delta, detailZoneConfig.sidebarWidth),
      onResizeSidebarEnd: persistSidebarWidth,
      onCollapseSidebar: activeIsDocked
          ? () => _closeActiveTabDetail(activeTab)
          : _collapseDetailSidebarPlaceholder,
      overlay: overlay,
      overlayInteractive: activeIsOverlay,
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
    final bubble = WorkspaceFloatingStage(
      controller: _controller.bubbles,
      isPhone: isPhone,
      stageStyle: stageStyle,
      islandPresentation: islandPresentation,
      onSelectWorkspace: _selectAndHydrateBubble,
      predictiveBackEnabled: predictiveBackEnabled,
      imageBuilder: _buildBubbleAvatarImage,
      child: PtiloBubbleWorkspaceHost(
        key: _bubbleHostKey,
        controller: _controller,
        settingsStore: _settingsStore,
        onOpenDetail: _openDetail,
        onHandoffNovelToFushi: handoffNovelForTest,
        onHandoffToRossi: _handoffToRossiReader,
        onHandoffWorks: _handoffWorks,
        onSelectMainTab: _onSelectTab,
        sidebarExpanded: effectiveSidebarExpanded,
        onToggleSidebarExpanded: () =>
            _toggleSidebarExpanded(effectiveSidebarExpanded),
      ),
    );
    return VenireRetainedTabSwitcher(
      index: focused ? 1 : 0,
      reduceMotion: reduceMotion,
      children: [
        ExcludeFocus(excluding: focused, child: main),
        ExcludeFocus(
          excluding: !focused,
          child: RestorationScope(restorationId: 'bubbles', child: bubble),
        ),
      ],
    );
  }

  /// 「动态 / 关注创作者」Tab：按站点原型分派（Creator Archive 原型显示关注创作者列表，
  /// Pixiv 原型保持原版动态流），不再对单个站名做硬编码特判。
  Widget _buildFollowingSurface({bool showBackButton = false}) {
    final active = _workspaceRegistry.activeWorkspace;
    final isCreatorArchive =
        active?.archetype == PtiloSiteArchetype.creatorArchive;
    _visitedPawchiveCreators |= isCreatorArchive;
    // 两个视图以稳定 key 常驻，只切可见性，避免保活槽位内替换子树类型导致渲染树断言。
    return Stack(
      fit: StackFit.expand,
      children: [
        PtiloRetainedSurface(
          key: const ValueKey('following_pixiv'),
          visible: !isCreatorArchive,
          child: PtiloFollowingView(
            controller: _controller,
            settingsStore: _settingsStore,
            onOpenDetail: _openDetail,
            onOpenArtist: _controller.openArtistBubble,
            onOpenQuickReview: () => _onSelectTab(PtiloTab.quickReview),
            onOpenSearch: () => _openSpecialPanelOrTab(
              PtiloTab.search,
              SpecialPanelKind.search,
              'navigation.searchInBubble',
            ),
            onSubmitSearch: _openTagSearch,
            onOpenSettings: () => _openSpecialPanelOrTab(
              PtiloTab.settings,
              SpecialPanelKind.settings,
              'navigation.settingsInBubble',
            ),
            showBackButton: showBackButton,
            onBack: showBackButton ? _backToPreviousTab : null,
            onSync: _controller.triggerCloudSync,
            topBarBubble: _buildMobileTopBarBubble(),
            onOpenRecommendedArtists: () => showPtiloArtistRecommendations(
              context,
              _controller,
              _openDetail,
            ),
            onOpenLayoutPopover: _showLayoutDensityPopover,
          ),
        ),
        if (_visitedPawchiveCreators)
          PtiloRetainedSurface(
            key: const ValueKey('following_pawchive'),
            visible: isCreatorArchive,
            child: PtiloPawchiveCreatorsView(
              followedArtistIds: _controller.followedArtistIds,
              onOpenArtist: _controller.openArtistBubble,
              title: t.ptilo.followed_artists,
              emptyLabel: t.ptilo.no_followed_artists_yet,
              settingsStore: _settingsStore,
              showBackButton: showBackButton,
              onBack: showBackButton ? _backToPreviousTab : null,
              client: _controller.client,
              topBarBubble: _buildMobileTopBarBubble(),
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
              desktopMoreMenu: _buildDesktopMoreMenu(),
              previewUrlsForArtist: (handle) => [
                for (final art in _controller.knownArtworksPool)
                  if (art.artistId == handle && art.previewUrl.isNotEmpty)
                    art.previewUrl,
              ],
              onRefresh: () => _controller.hydrateExternalFollowsAndBookmarks(
                sourceId: active?.resolveDefaultSearchInstanceId(),
              ),
            ),
          ),
      ],
    );
  }
}
