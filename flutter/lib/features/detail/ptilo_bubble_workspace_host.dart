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

  final _artistTabs = <String, _ArtistWorkspaceTab>{};
  final _detailStackKeys = <String, GlobalKey>{};
  final _backgroundKeys = <String, GlobalKey>{};
  final _visited = <String>{};
  final _retainedDetailIdsByWorkspace = <String, List<String>>{};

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
    final liveIds = <String>{
      for (final ws in workspaces)
        if (_visited.contains(ws.workspaceId) &&
            (!ws.dormant || ws.workspaceId == activeId))
          ws.workspaceId,
    };
    _artistTabs.removeWhere((id, _) => !ids.contains(id));
    _backgroundKeys.removeWhere((id, _) => !liveIds.contains(id));
    _detailStackKeys.removeWhere((id, _) => !liveIds.contains(id));
    _retainedDetailIdsByWorkspace.removeWhere((id, _) => !liveIds.contains(id));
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
    if (current.kind == WorkspaceBubbleKind.novel) {
      return PtiloNovelWorkspaceView(
        controller: c,
        workspace: current,
        onHandoffNovelToFushi: widget.onHandoffNovelToFushi,
      );
    }
    final isFloatingWindow =
        c.bubbles.windowMode == WorkspaceWindowMode.floating;
    if (current.kind == WorkspaceBubbleKind.specialPanel &&
        current.specialPanelKind == SpecialPanelKind.quickReview) {
      final live = c.client.isLiveKotlinDaemon;
      final reviewPool = live
          ? c.quickReviewWorks
          : (c.knownArtworksPool.isNotEmpty
                ? c.knownArtworksPool
                : PtiloWorkspaceController.catalog);
      final body = PtiloQuickReviewPage(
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
        onCompleteBatch: live ? c.completeQuickReviewFromRust : null,
        onStartBatch: live
            ? ({bool refresh = false}) =>
                  c.startQuickReviewFromRust(refresh: refresh)
            : null,
        onAdvanceBatch: live ? c.advanceQuickReviewFromRust : null,
        controller: c.quickReview,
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
      if (isPinnedSearchBubble) {
        final savedQuery = current.metadata['query'] ?? '';
        final savedSource = current.metadata['sourceId'] ?? '';
        if (savedSource.isNotEmpty && c.activeSearchSourceId != savedSource) {
          WidgetsBinding.instance.addPostFrameCallback((_) {
            c.selectSearchSource(savedSource);
          });
        }
        if (savedQuery.isNotEmpty && c.searchQuery != savedQuery) {
          WidgetsBinding.instance.addPostFrameCallback((_) {
            c.setSearchQuery(savedQuery, triggerExternal: false);
            c.executeRemoteSearch(refresh: true);
          });
        }
      }
      final body = PtiloSearchView(
        controller: c,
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
      return _withLocalDetail(context, current, body, c.knownArtworksPool);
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
    Iterable<PtiloArtworkItem> knownWorks,
  ) {
    final c = widget.controller;
    final scheme = Theme.of(context).colorScheme;
    final background = KeyedSubtree(
      key: _backgroundKeys.putIfAbsent(current.workspaceId, GlobalKey.new),
      child: body,
    );
    final localDetailId = current.activeLocalDetailId;
    if (localDetailId != null) {
      final worksById = {
        for (final art in knownWorks) art.id: art,
        for (final id in current.localDetailStack)
          if (c.bubbleDetail(current.workspaceId, id) case final entry?)
            id: entry.artwork,
      };
      if (!worksById.containsKey(localDetailId)) return background;
      final isPhone = VenireViewportScope.widthOf(context) < 600;
      final localWorks = [
        for (final id in current.localDetailStack)
          if (worksById[id] case final art?) art,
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
                  artwork: detailArt,
                  controller: c,
                  settingsStore: widget.settingsStore,
                  detailContextId: PtiloDetailContextIds.fromBubble(current),
                  isPhone: isPhone,
                  initialPage:
                      c.bubbleDetail(current.workspaceId, detailArt.id)?.page ??
                      0,
                  background: detailArt.id == localDetailId
                      ? background
                      : const SizedBox.expand(),
                  onClose: c.bubbles.popOneLevel,
                  onPinToBubble: c.bubbles.collapseToFeed,
                  onOpenArtwork: (nextArt, {int page = 0}) =>
                      c.openBubbleDetail(
                        current.workspaceId,
                        nextArt,
                        page: page,
                      ),
                  onOpenTagSearch: (tag) {
                    c.setSearchQuery(tag);
                    c.executeRemoteSearch(refresh: true);
                    c.bubbles.openSpecialPanel(
                      SpecialPanelKind.search,
                      initialWindowMode: WorkspaceWindowMode.floating,
                    );
                  },
                  onSearchTagFromMenu: (tag) {
                    c.setSearchQuery(tag);
                    c.executeRemoteSearch(refresh: true);
                    c.bubbles.openSpecialPanel(
                      SpecialPanelKind.search,
                      initialWindowMode: WorkspaceWindowMode.floating,
                    );
                  },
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
      if (!isPhone) {
        if (localWorks.length <= 1) return detail;
        return Column(
          children: [
            PtiloArtistArtworkTabStrip(
              openArtworks: localWorks,
              activeArtworkId: localDetailId,
              onSelectArtwork: (id) {
                if (id != localDetailId) {
                  c.bubbles.openLocalDetail(current.workspaceId, id);
                }
              },
              onBackToGrid: () =>
                  c.bubbles.closeAllLocalDetails(current.workspaceId),
            ),
            Expanded(child: detail),
          ],
        );
      }

      // On phones the detail covers the feed, so keep the workspace's local
      // work selection and back action visible above the inspector.
      return Column(
        children: [
          Material(
            key: const ValueKey('ptilo_artist_workspace_local_details'),
            color: scheme.surfaceContainerLow,
            child: Row(
              children: [
                IconButton(
                  tooltip: t.ptilo.back_one_level,
                  icon: const GlyphIcon(AppGlyphs.arrowBack),
                  onPressed: c.bubbles.popOneLevel,
                ),
                Expanded(
                  child: SingleChildScrollView(
                    scrollDirection: Axis.horizontal,
                    padding: const EdgeInsetsDirectional.only(end: 12),
                    child: Row(
                      spacing: 8,
                      children: [
                        for (final art in localWorks)
                          ConstrainedBox(
                            constraints: const BoxConstraints(maxWidth: 220),
                            child: VenireAnimatedPill(
                              key: ValueKey(
                                'ptilo_artist_workspace_work_${art.id}',
                              ),
                              label: art.title,
                              selected: art.id == localDetailId,
                              onTap: () {
                                if (art.id != localDetailId) {
                                  c.bubbles.openLocalDetail(
                                    current.workspaceId,
                                    art.id,
                                  );
                                }
                              },
                            ),
                          ),
                      ],
                    ),
                  ),
                ),
              ],
            ),
          ),
          Expanded(child: detail),
        ],
      );
    }

    return background;
  }
}
