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
  final _artistTabs = <String, _ArtistWorkspaceTab>{};

  @override
  Widget build(BuildContext context) {
    final c = widget.controller;
    _artistTabs.removeWhere(
      (id, _) => !c.bubbles.workspaces.any((item) => item.workspaceId == id),
    );
    final current = c.bubbles.activeWorkspace;
    if (current == null) return const SizedBox.shrink();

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
        onHandoffWorks: widget.onHandoffWorks,
        artworks: reviewPool,
        ready: !live || c.quickReviewReady,
        settingsStore: live ? widget.settingsStore : null,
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
    if (current.kind == WorkspaceBubbleKind.specialPanel &&
        (current.specialPanelKind == SpecialPanelKind.search ||
            current.specialPanelKind == SpecialPanelKind.localRanking)) {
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
    Widget background,
    Iterable<PtiloArtworkItem> knownWorks,
  ) {
    final c = widget.controller;
    final scheme = Theme.of(context).colorScheme;
    final localDetailId = current.activeLocalDetailId;
    if (localDetailId != null) {
      final worksById = {
        for (final art in knownWorks) art.id: art,
        for (final id in current.localDetailStack)
          if (c.bubbleDetail(current.workspaceId, id) case final entry?)
            id: entry.artwork,
      };
      final detailArt = worksById[localDetailId];
      if (detailArt == null) return background;
      final isPhone = VenireViewportScope.widthOf(context) < 600;
      final detail = PtiloLiveDetailHost(
        artwork: detailArt,
        controller: c,
        settingsStore: widget.settingsStore,
        isPhone: isPhone,
        initialPage:
            c.bubbleDetail(current.workspaceId, localDetailId)?.page ?? 0,
        background: background,
        onClose: c.bubbles.popOneLevel,
        onPinToBubble: c.bubbles.collapseToFeed,
        onOpenArtwork: (nextArt, {int page = 0}) =>
            c.openBubbleDetail(current.workspaceId, nextArt, page: page),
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
      );
      final localWorks = [
        for (final id in current.localDetailStack)
          if (worksById[id] case final art?) art,
      ];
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
                  icon: const Icon(Icons.arrow_back_rounded),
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
                          ChoiceChip(
                            key: ValueKey(
                              'ptilo_artist_workspace_work_${art.id}',
                            ),
                            label: ConstrainedBox(
                              constraints: const BoxConstraints(maxWidth: 220),
                              child: Text(
                                art.title,
                                maxLines: 1,
                                overflow: TextOverflow.ellipsis,
                              ),
                            ),
                            selected: art.id == localDetailId,
                            onSelected: (selected) {
                              if (selected && art.id != localDetailId) {
                                c.bubbles.openLocalDetail(
                                  current.workspaceId,
                                  art.id,
                                );
                              }
                            },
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
