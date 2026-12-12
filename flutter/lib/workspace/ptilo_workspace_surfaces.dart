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
  }) => VenireRetainedTabSwitcher(
    key: _mainTabsKey,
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

  Widget _buildRecommendSurface(bool isPhone) {
    _recommendLayouts.add(isPhone);
    _visitedRecommendR18 |= _showRecommendR18;
    return Stack(
      fit: StackFit.expand,
      children: [
        for (final phone in [false, true])
          if (_recommendLayouts.contains(phone))
            PtiloRetainedSurface(
              key: ValueKey(phone),
              visible: phone == isPhone && !_showRecommendR18,
              child: phone
                  ? _buildMobileRecommendFeed()
                  : PtiloRecommendView(
                      controller: _controller,
                      settingsStore: _settingsStore,
                      onOpenDetail: _openDetail,
                      onOpenArtist: _controller.openArtistBubble,
                      onOpenTagSearch: _openTagSearch,
                      onOpenRanking: () => _onSelectTab(PtiloTab.ranking),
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
    );
  }

  Widget _buildRetainedSurfaces({
    required Widget baseContent,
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
    final mainFeedSurface = VenirePredictiveBackContainer(
      key: const ValueKey('main_feed'),
      enabled: canPredictQuickTabBack,
      predictiveEnabled: predictiveBackEnabled,
      onBack: _backToPreviousTab,
      child: baseContent,
    );
    final main = Stack(
      fit: StackFit.expand,
      children: [
        if (!_tabDetails.containsKey(activeTab))
          if (showDetailPlaceholder)
            LayoutBuilder(
              builder: (context, constraints) {
                final sidebarWidth =
                    (_placeholderSidebarWidth ?? detailZoneConfig.sidebarWidth)
                        .clamp(280.0, 820.0);
                final placement = resolvePtiloDetailPlacement(
                  presentationStyle: detailZoneConfig.presentationStyle,
                  sidebarSide: detailZoneConfig.sidebarSide,
                  sidebarPinned: detailZoneConfig.sidebarPinned,
                  autoAdaptForNarrowWidth:
                      detailZoneConfig.autoAdaptForNarrowWidth,
                  narrowWidthFallbackStyle:
                      detailZoneConfig.narrowWidthFallbackStyle,
                  availableWidth: constraints.maxWidth,
                  sidebarWidth: sidebarWidth,
                  isPhone: false,
                );
                final docked = placement.isDocked;
                return PtiloDetailOverlayHost(
                  placement: placement,
                  isPhone: false,
                  sidebarWidth: sidebarWidth,
                  onResizeSidebarDelta: docked
                      ? (delta) => _updatePlaceholderSidebarWidth(
                          delta,
                          detailZoneConfig.sidebarWidth,
                        )
                      : null,
                  onResizeSidebarEnd: docked
                      ? () {
                          final width = _placeholderSidebarWidth;
                          if (width == null) return;
                          final current = loadPtiloDetailCustomization(
                            _settingsStore,
                          );
                          final next = current.updateEffectiveForContext(
                            PtiloDetailContextIds.fromMainTab(activeTab),
                            (c) => c.copyWith(sidebarWidth: width),
                          );
                          savePtiloDetailCustomization(_settingsStore, next);
                        }
                      : null,
                  onClose: _collapseDetailSidebarPlaceholder,
                  detail: PtiloIllustInspectorPlaceholder(
                    sidebarSide: detailZoneConfig.sidebarSide,
                  ),
                  background: mainFeedSurface,
                );
              },
            )
          else
            mainFeedSurface,
        for (final entry in _tabDetails.entries)
          PtiloRetainedSurface(
            key: ValueKey(entry.key),
            visible: entry.key == activeTab,
            child: VenireEnergyScope(
              family: entry.key.energyFamily,
              // 预测性返回由详情宿主自身挂载：非停靠形态只缩放详情层，
              // 真实列表留在缩放层之下作为目的地预览（修复侧滑黑底）。
              child: PtiloLiveDetailHost(
                predictiveBackEnabled: !focused && entry.key == activeTab,
                predictiveBackAnimated: predictiveBackEnabled,
                artwork: entry.value.artwork,
                controller: _controller,
                settingsStore: _settingsStore,
                detailContextId: PtiloDetailContextIds.fromMainTab(entry.key),
                isPhone: isPhone,
                initialPage: entry.value.page,
                background: entry.key == activeTab
                    ? baseContent
                    : const SizedBox.expand(),
                onClose: () => _closeTabDetail(entry.key),
                onPinToBubble: () {
                  _closeTabDetail(entry.key);
                  _controller.pinArtworkToBubble(
                    entry.value.artwork,
                    page: entry.value.page,
                  );
                },
                onOpenArtwork: _openDetail,
                onOpenTagSearch: _openTagSearch,
                onSearchTagFromMenu: _openTagSearchInBubble,
                onHandoffToRossi: _handoffToRossiReader,
                onHandoffWorks: _handoffWorks,
                onHandoffNovel: handoffNovelForTest,
              ),
            ),
          ),
      ],
    );
    final stageStyle =
        _settingsStore.stringValue(
              'navigation.floatingStageStyle',
              'floating',
            ) ==
            'fused'
        ? FloatingStageStyle.fused
        : FloatingStageStyle.floating;
    final bubble = WorkspaceFloatingStage(
      controller: _controller.bubbles,
      isPhone: isPhone,
      stageStyle: stageStyle,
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

  /// 「动态」Tab：绑定 Pawchive 且未绑定 Pixiv 的空间显示 Pawchive 关注创作者列表。
  Widget _buildFollowingSurface() {
    final active = _workspaceRegistry.activeWorkspace;
    final pawchiveOnly =
        active != null &&
        !active.hasPixiv &&
        active.hasProviderInstance('pawchive');
    _visitedPawchiveCreators |= pawchiveOnly;
    // 两个视图以稳定 key 常驻，只切可见性，避免保活槽位内替换子树类型导致渲染树断言。
    return Stack(
      fit: StackFit.expand,
      children: [
        PtiloRetainedSurface(
          key: const ValueKey('following_pixiv'),
          visible: !pawchiveOnly,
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
            visible: pawchiveOnly,
            child: PtiloPawchiveCreatorsView(
              followedArtistIds: _controller.followedArtistIds,
              onOpenArtist: _controller.openArtistBubble,
              title: t.ptilo.followed_artists,
              emptyLabel: t.ptilo.no_followed_artists_yet,
            ),
          ),
      ],
    );
  }
}
