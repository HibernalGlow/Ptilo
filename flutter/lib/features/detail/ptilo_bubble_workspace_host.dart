part of 'ptilo_detail_and_workspace_views.dart';

/// Routes the active bubble to its workspace and retains local artwork detail.
class PtiloBubbleWorkspaceHost extends StatefulWidget {
  const PtiloBubbleWorkspaceHost({
    super.key,
    required this.controller,
    required this.onOpenDetail,
    this.settingsStore,
    this.onHandoffNovelToFushi,
    this.onHandoffToRossi,
    this.onHandoffWorks,
    this.onSelectMainTab,
    this.sidebarExpanded = true,
    this.onToggleSidebarExpanded,
  });

  final PtiloWorkspaceController controller;
  final ValueChanged<PtiloArtworkItem> onOpenDetail;
  final PtiloSettingsStore? settingsStore;
  final PtiloNovelHandoffCallback? onHandoffNovelToFushi;
  final void Function(PtiloArtworkItem, {int page})? onHandoffToRossi;
  final ValueChanged<PtiloReaderWorks>? onHandoffWorks;
  final ValueChanged<PtiloTab>? onSelectMainTab;
  final bool sidebarExpanded;
  final VoidCallback? onToggleSidebarExpanded;

  @override
  State<PtiloBubbleWorkspaceHost> createState() =>
      _PtiloBubbleWorkspaceHostState();
}

class _PtiloBubbleWorkspaceHostState extends State<PtiloBubbleWorkspaceHost> {
  static const int _maxRetainedDetailsPerBubble = 2;
  static const String _kBottomBarCustomizationKey =
      'navigation.bubbleBottomBarCustomization';

  final _artistTabs = <String, _ArtistWorkspaceTab>{};
  final _detailStackKeys = <String, GlobalKey>{};
  final _backgroundKeys = <String, GlobalKey>{};
  final _visited = <String>{};
  final _searches = <String, PtiloWorkspaceController>{};

  @override
  void dispose() {
    for (final search in _searches.values) {
      search.dispose();
    }
    super.dispose();
  }

  final _retainedDetailIdsByWorkspace = <String, List<String>>{};
  final _placeholderClosedWorkspaces = <String>{};
  final _placeholderWidths = <String, double>{};

  void _syncBottomBarPersistence(PtiloSettingsStore? store) {
    if (store == null) return;
    WorkspaceBottomBarCustomizationController.instance.attachPersistence(
      initialJson: store.stringValue(_kBottomBarCustomizationKey, ''),
      onPersist: (raw) => store.setValue(_kBottomBarCustomizationKey, raw),
    );
  }

  @override
  void initState() {
    super.initState();
    _syncBottomBarPersistence(widget.settingsStore);
  }

  @override
  void didUpdateWidget(covariant PtiloBubbleWorkspaceHost oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.settingsStore != widget.settingsStore) {
      _syncBottomBarPersistence(widget.settingsStore);
    }
  }

  @override
  Widget build(BuildContext context) {
    final bubbles = widget.controller.bubbles;
    final workspaces = bubbles.workspaces;
    final ids = workspaces.map((item) => item.workspaceId).toSet();
    final activeId = bubbles.isWorkspaceFocused
        ? bubbles.selectedWorkspaceId
        : null;
    if (activeId != null && ids.contains(activeId)) _visited.add(activeId);
    _visited.retainAll(ids);
    bool isProtectedRankingOrSearchPanel(WorkspaceBubbleItem ws) =>
        ws.kind == WorkspaceBubbleKind.specialPanel &&
        (ws.specialPanelKind == SpecialPanelKind.localRanking ||
            ws.specialPanelKind == SpecialPanelKind.search ||
            ws.specialPanelKind == SpecialPanelKind.quickReview);
    final liveIds = <String>{
      for (final ws in workspaces)
        if (_visited.contains(ws.workspaceId) &&
            (!ws.dormant ||
                ws.workspaceId == activeId ||
                isProtectedRankingOrSearchPanel(ws)))
          ws.workspaceId,
    };
    _artistTabs.removeWhere((id, _) => !ids.contains(id));
    _searches.removeWhere((id, search) {
      if (liveIds.contains(id) && search.workspace == widget.controller) {
        return false;
      }
      search.dispose();
      return true;
    });
    _backgroundKeys.removeWhere((id, _) => !liveIds.contains(id));
    _detailStackKeys.removeWhere((id, _) => !liveIds.contains(id));
    _retainedDetailIdsByWorkspace.removeWhere((id, _) => !liveIds.contains(id));
    _placeholderClosedWorkspaces.removeWhere((id) => !ids.contains(id));
    _placeholderWidths.removeWhere((id, _) => !ids.contains(id));
    return Stack(
      fit: StackFit.expand,
      children: [
        for (final workspace in workspaces)
          if (liveIds.contains(workspace.workspaceId))
            PtiloRetainedSurface(
              key: ValueKey(workspace.workspaceId),
              visible: activeId == workspace.workspaceId,
              child: RestorationScope(
                restorationId: workspace.workspaceId,
                child: VenireEnergyScope(
                  family: _energyFamilyForBubble(workspace),
                  child: Builder(
                    builder: (context) => _buildWorkspace(context, workspace),
                  ),
                ),
              ),
            ),
      ],
    );
  }

  VenireEnergyAccentFamily _energyFamilyForBubble(WorkspaceBubbleItem item) {
    if (item.kind == WorkspaceBubbleKind.novel) {
      return VenireEnergyAccentFamily.blue;
    }
    if (item.kind == WorkspaceBubbleKind.custom &&
        item.customKind == 'search_query') {
      return PtiloTab.search.energyFamily;
    }
    if (item.kind == WorkspaceBubbleKind.specialPanel) {
      return switch (item.specialPanelKind) {
        SpecialPanelKind.quickReview => PtiloTab.quickReview.energyFamily,
        SpecialPanelKind.search ||
        SpecialPanelKind.localRanking => PtiloTab.search.energyFamily,
        SpecialPanelKind.settings => PtiloTab.settings.energyFamily,
        SpecialPanelKind.recommendedArtists => PtiloTab.following.energyFamily,
        _ => VenireEnergyAccentFamily.blue,
      };
    }
    if (item.kind == WorkspaceBubbleKind.artist) {
      return VenireEnergyAccentFamily.violet;
    }
    return VenireEnergyAccentFamily.red;
  }

  Widget _buildWorkspace(BuildContext context, WorkspaceBubbleItem current) {
    final c = widget.controller;
    if (current.kind == WorkspaceBubbleKind.custom &&
        current.customKind == ptiloBrowserWorkspaceKind) {
      final id = current.workspaceId;
      return PtiloWebMediaDetailLifecycle(
        artworks: [
          for (final workId in current.localDetailStack)
            if (c.bubbleDetail(id, workId) case final detail?) detail.artwork,
        ],
        child: _withLocalDetail(
          context,
          current,
          PtiloBrowserBubble(
            key: ValueKey(id),
            controller: c,
            workspaceId: id,
          ),
          const [],
          placeholderWhenEmpty: false,
        ),
      );
    }
    if (current.kind == WorkspaceBubbleKind.novel) {
      return PtiloNovelWorkspaceView(
        controller: c,
        workspace: current,
        onHandoffNovelToFushi: widget.onHandoffNovelToFushi,
      );
    }
    if (current.kind == WorkspaceBubbleKind.custom &&
        current.customKind == 'telegram_search') {
      final query = current.metadata['query']?.trim() ?? '';
      final isChannelSearch = current.metadata['scope'] == 'channel';
      final channelId = int.tryParse(current.metadata['chatId'] ?? '');
      if (query.isEmpty || (isChannelSearch && channelId == null)) {
        return Center(child: Text(telegramStrings(context).noChat));
      }
      return PtiloTelegramPage(
        key: ValueKey(current.workspaceId),
        client: c.client,
        workspaceController: c,
        onHandoffWorks: widget.onHandoffWorks,
        embedded: true,
        settingsStore: widget.settingsStore,
        siteTitle: Text(current.displayTitle),
        initialGlobalSearchQuery: isChannelSearch ? null : query,
        initialChannelSearchId: isChannelSearch ? channelId : null,
        initialChannelSearchTitle: current.metadata['chatTitle'],
        initialChannelSearchQuery: isChannelSearch ? query : null,
        initialChannelSearchKind: current.metadata['chatKind'],
      );
    }
    if (current.kind == WorkspaceBubbleKind.custom &&
        current.customKind == 'telegram_profile') {
      final chatId = int.tryParse(current.metadata['chatId'] ?? '');
      if (chatId == null) {
        return Center(child: Text(telegramStrings(context).noChat));
      }
      final isFloatingWindow =
          c.bubbles.windowMode == WorkspaceWindowMode.floating;
      return PtiloTelegramProfilePage(
        key: ValueKey(current.workspaceId),
        client: c.client,
        chatId: chatId,
        title: current.metadata['title']?.trim().isNotEmpty == true
            ? current.metadata['title']!.trim()
            : current.displayTitle,
        username: current.metadata['username'],
        subtitle: current.metadata['subtitle'],
        kind: TelegramChatKind.fromWire(current.metadata['kind']),
        verified: current.metadata['verified'] == 'true',
        online: current.metadata['online'] == 'true',
        memberCount: int.tryParse(current.metadata['memberCount'] ?? ''),
        onlineCount: int.tryParse(current.metadata['onlineCount'] ?? ''),
        initialMessageId: int.tryParse(current.metadata['messageId'] ?? ''),
        workspaceController: c,
        onHandoffWorks: widget.onHandoffWorks,
        settingsStore: widget.settingsStore,
        onBack: c.bubbles.navigateBackInWorkspace,
        onMinimizeBubble: c.bubbles.collapseToFeed,
        onCloseBubble: () => c.bubbles.dismissWorkspace(current.workspaceId),
        onToggleFloating: c.bubbles.toggleFloatingMode,
        isFloatingWindow: isFloatingWindow,
      );
    }
    if (current.kind == WorkspaceBubbleKind.custom &&
        current.customKind == ptiloPawchiveCatalogWorkspaceKind) {
      final catalog = PtiloSearchPawchiveCatalog(
        key: ObjectKey(widget.settingsStore ?? c.client),
        client: c.client,
        registry: c.sourceRegistry,
        settingsStore: widget.settingsStore,
        onBack: c.bubbles.navigateBackInWorkspace,
        onOpenCreator: (_, creator) {
          final ref = creator.ref;
          c.openArtistBubble(
            'booru:${ref.providerId}:${ref.service}:${ref.creatorId}',
            creator.effectiveName,
          );
        },
        // 作品直接在本气泡内开详情：不再先开作者页再叠一层详情，
        // 返回时也就落回作品收藏列表，而不是被作者页截走。
        onOpenWork: (_, work) => c.openBubbleDetail(current.workspaceId, work),
      );
      return _withLocalDetail(
        context,
        current,
        catalog,
        const <PtiloArtworkItem>[],
        placeholderWhenEmpty: false,
      );
    }
    final isFloatingWindow =
        c.bubbles.windowMode == WorkspaceWindowMode.floating;
    if (current.kind == WorkspaceBubbleKind.specialPanel &&
        current.specialPanelKind == SpecialPanelKind.quickReview) {
      final site = PtiloActiveSiteScope.of(context);
      final live = c.client.isLiveKotlinDaemon && site.isPixiv;
      final reviewPool = c.quickReviewPoolForSite(site);
      final review = c.quickReviewForSite(site);
      final body = PtiloQuickReviewPage(
        key: ObjectKey(review),
        onOpenInBubble: (art) => c.pinArtworkToBubble(art),
        onHandoffWorks: widget.onHandoffWorks,
        artworks: reviewPool,
        ready: !live || c.quickReviewReady,
        settingsStore: live ? widget.settingsStore : null,
        workspaceController: c,
        onOpenDetailPage: (art, {int page = 0}) =>
            c.openBubbleDetail(current.workspaceId, art, page: page),
        onOpenBubbles: c.bubbles.toggleBarExpanded,
        bubbleCount: c.bubbles.workspaces.length,
        enableDragFollow: c.cardDragFollow,
        onRetryRestore: live ? c.syncQuickReviewForActiveAccount : null,
        onRestoreBatch: live ? c.restoreQuickReviewWorks : null,
        onSavePreferences: live ? c.saveQuickReviewPreferences : null,
        onPreviousBatch: live ? c.previousQuickReviewFromRust : null,
        onUndo: live ? c.undoQuickReviewFromRust : null,
        onCompleteBatch: live ? c.completeQuickReviewFromRust : null,
        onStartBatch: live
            ? ({bool refresh = false}) =>
                  c.startQuickReviewFromRust(refresh: refresh)
            : null,
        onAdvanceBatch: live ? c.advanceQuickReviewFromRust : null,
        controller: review,
        currentIndex: 0,
        onAdvanceIndex: (_) {},
        client: c.client,
        bookmarkedIds: c.bookmarkedIds,
        keptIds: c.keptIds,
        hasAccount: c.authStatus?.authenticated ?? true,
        isBubble: true,
        onOpenDetail: (art) => c.openBubbleDetail(current.workspaceId, art),
        onToggleBookmark: c.toggleBookmark,
        onToggleKeep: c.toggleKeep,
        onOpenArtist: c.openArtistBubble,
        onMinimize: c.bubbles.collapseToFeed,
        onClose: () => c.bubbles.dismissWorkspace(current.workspaceId),
        onTogglePresentation: () {
          c.bubbles.dismissWorkspace(current.workspaceId);
          c.bubbles.unfocusToMain();
          widget.onSelectMainTab?.call(PtiloTab.quickReview);
        },
      );
      return _withLocalDetail(context, current, body, reviewPool);
    }
    final isPinnedSearchBubble =
        current.kind == WorkspaceBubbleKind.custom &&
        current.customKind == 'search_query';
    if (isPinnedSearchBubble ||
        (current.kind == WorkspaceBubbleKind.specialPanel &&
            (current.specialPanelKind == SpecialPanelKind.search ||
                current.specialPanelKind == SpecialPanelKind.localRanking))) {
      final search = isPinnedSearchBubble
          ? _searches.putIfAbsent(current.workspaceId, () {
              final session = c.createBubbleSearch(current);
              WidgetsBinding.instance.addPostFrameCallback(
                (_) => session.startBubbleSearch(),
              );
              return session;
            })
          : c;
      search.syncSearchWorkspace();
      Widget buildSearch() => PtiloSearchView(
        controller: search,
        onHandoffWorks: widget.onHandoffWorks,
        settingsStore: widget.settingsStore,
        initialLocalTab:
            current.specialPanelKind == SpecialPanelKind.localRanking,
        onOpenDetail: (art, {int page = 0}) =>
            c.openBubbleDetail(current.workspaceId, art, page: page),
        onOpenArtist: c.openArtistBubble,
        onMinimizeBubble: c.bubbles.collapseToFeed,
        onCloseBubble: () => c.bubbles.dismissWorkspace(current.workspaceId),
        onToggleFloating: c.bubbles.toggleFloatingMode,
        isFloatingWindow: isFloatingWindow,
      );
      final body = isPinnedSearchBubble
          ? ListenableBuilder(
              listenable: search,
              builder: (_, _) => buildSearch(),
            )
          : buildSearch();
      return _withLocalDetail(context, current, body, search.knownArtworksPool);
    }
    if (current.kind == WorkspaceBubbleKind.specialPanel &&
        current.specialPanelKind == SpecialPanelKind.settings) {
      return PtiloSettingsView(
        controller: c,
        settingsStore: widget.settingsStore,
        sidebarExpanded: widget.sidebarExpanded,
        onToggleSidebarExpanded: widget.onToggleSidebarExpanded ?? () {},
        onMinimizeBubble: c.bubbles.collapseToFeed,
        onCloseBubble: () => c.bubbles.dismissWorkspace(current.workspaceId),
        onToggleFloating: c.bubbles.toggleFloatingMode,
        isFloatingWindow: isFloatingWindow,
      );
    }
    if (current.kind == WorkspaceBubbleKind.specialPanel &&
        current.specialPanelKind == SpecialPanelKind.recommendedArtists) {
      final body = PtiloArtistRecommendationsPanel(
        controller: c,
        onOpenDetail: (art) => c.openBubbleDetail(current.workspaceId, art),
        onOpenArtist: c.openArtistBubble,
        onMinimizeBubble: c.bubbles.collapseToFeed,
        onCloseBubble: () => c.bubbles.dismissWorkspace(current.workspaceId),
        onToggleFloating: c.bubbles.toggleFloatingMode,
        isFloatingWindow: isFloatingWindow,
      );
      return _withLocalDetail(context, current, body, c.knownArtworksPool);
    }

    if (current.kind != WorkspaceBubbleKind.artist) {
      return const SizedBox.shrink();
    }
    final id = current.workspaceId;
    final artistId = current.artistId.isEmpty ? id : current.artistId;
    final illustrations =
        c.artistIllustsCache[artistId] ??
        c.knownArtworksPool.where((art) => art.artistId == artistId).toList();
    return _withLocalDetail(
      context,
      current,
      _PtiloArtistWorkspace(
        key: ValueKey(id),
        controller: c,
        workspace: current,
        artistId: artistId,
        initialTab: _artistTabs[id],
        onTabChanged: (tab) => _artistTabs[id] = tab,
        illustrations: illustrations,
        settingsStore: widget.settingsStore,
        onHandoffWorks: widget.onHandoffWorks,
      ),
      [
        ...illustrations,
        ...?c.artistMangaCache[artistId],
        ...?c.artistBookmarksCache[artistId],
      ],
    );
  }

  Widget _withLocalDetail(
    BuildContext context,
    WorkspaceBubbleItem current,
    Widget body,
    Iterable<PtiloArtworkItem> knownWorks, {
    bool placeholderWhenEmpty = true,
  }) {
    final c = widget.controller;
    final background = KeyedSubtree(
      key: _backgroundKeys.putIfAbsent(current.workspaceId, GlobalKey.new),
      child: body,
    );
    final localDetailId = current.activeLocalDetailId;
    final guardedBackground = localDetailId == null
        ? background
        : PtiloCoveredSurfaceBackScope(covered: true, child: background);
    final isPhone = VenireViewportScope.isCompactOf(context);
    final viewportWidth = VenireViewportScope.widthOf(context);
    final isTablet = !isPhone && viewportWidth < 1024;
    final sidebarWidthInset = isPhone
        ? 0.0
        : PtiloSidebarMetrics.width(
                expanded: widget.sidebarExpanded,
                isTablet: isTablet,
              ) +
              10.0;
    final availableWidth = (viewportWidth - sidebarWidthInset).clamp(
      0.0,
      double.infinity,
    );
    if (localDetailId != null) {
      _placeholderClosedWorkspaces.remove(current.workspaceId);
      final worksById = {
        for (final art in knownWorks) art.id: art,
        for (final id in current.localDetailStack)
          if (c.bubbleDetail(current.workspaceId, id) case final entry?)
            id: entry.artwork,
      };
      if (!worksById.containsKey(localDetailId)) return background;
      final localWorks = [
        for (final id in current.localDetailStack)
          ?worksById[id],
      ];
      // 限制单气泡内同时挂载的详情宿主数量（保留当前活跃 + 最近 1 个），
      // 其余保留在顶部标签条/药丸条元数据中，点选即按页码恢复，避免连开多图爆显存。
      final retainedOrder = _retainedDetailIdsByWorkspace.putIfAbsent(
        current.workspaceId,
        () => <String>[],
      );
      final validLocalIds = {for (final art in localWorks) art.id};
      retainedOrder
        ..removeWhere((id) => !validLocalIds.contains(id))
        ..remove(localDetailId)
        ..add(localDetailId);
      while (retainedOrder.length > _maxRetainedDetailsPerBubble) {
        retainedOrder.removeAt(0);
      }
      final retainedDetailSet = retainedOrder.toSet();
      final detail = KeyedSubtree(
        key: _detailStackKeys.putIfAbsent(current.workspaceId, GlobalKey.new),
        child: Stack(
          fit: StackFit.expand,
          children: [
            for (final detailArt in localWorks)
              if (retainedDetailSet.contains(detailArt.id))
                PtiloRetainedSurface(
                  key: ValueKey(detailArt.id),
                  visible: detailArt.id == localDetailId,
                  child: PtiloLiveDetailHost(
                    availableWidth: availableWidth,
                    artwork: detailArt,
                    detailStripKey: isPhone
                        ? const ValueKey('ptilo_artist_workspace_local_details')
                        : const ValueKey('ptilo_artist_artwork_tab_strip'),
                    detailTabLeading: isPhone
                        ? IconButton(
                            tooltip: t.ptilo.back_one_level,
                            icon: const GlyphIcon(AppGlyphs.arrowBack),
                            onPressed: c.bubbles.popOneLevel,
                          )
                        : VenireAnimatedPill(
                            icon: Icons.grid_view_rounded,
                            label: context.detailStrings.workWall,
                            selected: false,
                            onTap: () => c.bubbles.closeAllLocalDetails(
                              current.workspaceId,
                            ),
                          ),
                    detailTabs: detailArt.id != localDetailId
                        ? const []
                        : [
                            for (final art in localWorks)
                              VenireSideDetailTab(
                                id: art.id,
                                label: art.title,
                                leading: VenireSideDetailTabCover(
                                  fallbackIcon: Icons.image_rounded,
                                  child: PtiloAsyncImage(
                                    url: art.cardThumbnailUrl,
                                    client: c.client,
                                    isThumbnail: true,
                                    decodeLogicalWidth: 64,
                                    headers: art.mediaHeaders.isEmpty
                                        ? null
                                        : art.mediaHeaders,
                                    fallbackTopColor: art.topColor,
                                    fallbackBottomColor: art.bottomColor,
                                  ),
                                ),
                                itemKey: ValueKey(
                                  isPhone
                                      ? 'ptilo_artist_workspace_work_${art.id}'
                                      : 'artist_artwork_tab_${art.id}',
                                ),
                              ),
                          ],
                    activeDetailTabId: localDetailId,
                    onSelectDetailTab: (id) {
                      if (id != localDetailId) {
                        c.bubbles.openLocalDetail(current.workspaceId, id);
                      }
                    },
                    controller: c,
                    settingsStore: widget.settingsStore,
                    detailContextId: PtiloDetailContextIds.fromBubble(current),
                    isPhone: isPhone,
                    initialPage:
                        c
                            .bubbleDetail(current.workspaceId, detailArt.id)
                            ?.page ??
                        0,
                    background: detailArt.id == localDetailId
                        ? guardedBackground
                        : const SizedBox.expand(),
                    onClose: c.bubbles.popOneLevel,
                    onPinToBubble: c.bubbles.collapseToFeed,
                    onOpenArtwork: (nextArt, {int page = 0}) =>
                        c.openBubbleDetail(
                          current.workspaceId,
                          nextArt,
                          page: page,
                        ),
                    onOpenTagSearch: (tag) =>
                        (_searches[current.workspaceId] ?? c)
                            .openDetailTagSearch(tag, detailArt),
                    onSearchTagFromMenu: (tag) =>
                        (_searches[current.workspaceId] ?? c)
                            .openDetailTagSearch(tag, detailArt),
                    onHandoffToRossi: widget.onHandoffToRossi,
                    onHandoffWorks: widget.onHandoffWorks,
                    onHandoffNovel:
                        ({
                          required String novelId,
                          required String title,
                          required String contentText,
                          String? authorName,
                          String? seriesId,
                          String? seriesTitle,
                        }) async {
                          if (widget.onHandoffNovelToFushi != null) {
                            await widget.onHandoffNovelToFushi!(
                              novelId: novelId,
                              title: title,
                              contentText: contentText,
                              authorName: authorName,
                              seriesId: seriesId,
                              seriesTitle: seriesTitle,
                            );
                          }
                        },
                  ),
                ),
          ],
        ),
      );
      return detail;
    }

    final store = widget.settingsStore;
    final placeholderEnabled =
        store?.boolValue('cards.detailSidebarPlaceholderEnabled', true) ?? true;
    final zoneConfig = loadPtiloDetailCustomization(store)
        .resolveForContext(PtiloDetailContextIds.fromBubble(current));
    final showPlaceholder =
        !isPhone &&
        !_placeholderClosedWorkspaces.contains(current.workspaceId) &&
        placeholderEnabled &&
        zoneConfig.presentationStyle ==
            PtiloDetailPresentationStyle.sidePanel &&
        zoneConfig.sidebarPinned;
    if (!placeholderWhenEmpty || !showPlaceholder) return background;
    final sidebarWidth =
        (_placeholderWidths[current.workspaceId] ?? zoneConfig.sidebarWidth)
            .clamp(280.0, 820.0);
    final placement = resolvePtiloDetailPlaceholderPlacement(
      presentationStyle: zoneConfig.presentationStyle,
      sidebarSide: zoneConfig.sidebarSide,
      sidebarPinned: zoneConfig.sidebarPinned,
      autoAdaptForNarrowWidth: zoneConfig.autoAdaptForNarrowWidth,
      narrowWidthFallbackStyle: zoneConfig.narrowWidthFallbackStyle,
      availableWidth: availableWidth,
      sidebarWidth: sidebarWidth,
      isPhone: isPhone,
    );
    if (placement == null) return background;
    return PtiloDockedDetailRow(
      placement: placement,
      sidebarWidth: sidebarWidth,
      availableWidth: availableWidth,
      onResizeDelta: (delta) => setState(() {
        final cur =
            _placeholderWidths[current.workspaceId] ?? zoneConfig.sidebarWidth;
        _placeholderWidths[current.workspaceId] = (cur + delta).clamp(
          280.0,
          820.0,
        );
      }),
      onResizeEnd: () {
        final width = _placeholderWidths[current.workspaceId];
        if (width == null || store == null) return;
        final currentCfg = loadPtiloDetailCustomization(store);
        final next = currentCfg.updateEffectiveForContext(
          PtiloDetailContextIds.fromBubble(current),
          (cfg) => cfg.copyWith(sidebarWidth: width),
        );
        savePtiloDetailCustomization(store, next);
      },
      onCollapseSidebar: () =>
          setState(() => _placeholderClosedWorkspaces.add(current.workspaceId)),
      detail: PtiloIllustInspectorPlaceholder(
        sidebarSide: zoneConfig.sidebarSide,
      ),
      background: background,
    );
  }
}
