part of 'ptilo_detail_and_workspace_views.dart';

enum _ArtistWorkspaceTab {
  all,
  illustrations,
  manga,
  novels,
  bookmarks,
  info,
  // Pawchive-family creator sections (ADR-0026 M1).
  tags,
  links,
  announcements;

  static const pixivTabs = [all, illustrations, manga, novels, bookmarks, info];
  static const creatorTabs = [illustrations, tags, links, announcements];

  bool get showsArtwork =>
      this == all ||
      this == illustrations ||
      this == manga ||
      this == bookmarks;

  PtiloExternalArtistSection? get externalSection => switch (this) {
    tags => PtiloExternalArtistSection.tags,
    links => PtiloExternalArtistSection.links,
    announcements => PtiloExternalArtistSection.announcements,
    _ => null,
  };

  List<PtiloArtistContent> get requests => switch (this) {
    all => const [PtiloArtistContent.manga, PtiloArtistContent.novels],
    manga => const [PtiloArtistContent.manga],
    novels => const [PtiloArtistContent.novels],
    bookmarks => const [PtiloArtistContent.bookmarks],
    _ => const [],
  };
}

class _PtiloArtistWorkspace extends StatefulWidget {
  const _PtiloArtistWorkspace({
    super.key,
    required this.controller,
    required this.workspace,
    required this.artistId,
    required this.initialTab,
    required this.onTabChanged,
    required this.illustrations,
    this.onHandoffWorks,
  });

  final PtiloWorkspaceController controller;
  final WorkspaceBubbleItem workspace;
  final String artistId;
  final _ArtistWorkspaceTab? initialTab;
  final ValueChanged<_ArtistWorkspaceTab> onTabChanged;
  final List<PtiloArtworkItem> illustrations;
  final ValueChanged<PtiloReaderWorks>? onHandoffWorks;

  @override
  State<_PtiloArtistWorkspace> createState() => _PtiloArtistWorkspaceState();
}

class _PtiloArtistWorkspaceState extends State<_PtiloArtistWorkspace> {
  static const _destination = 'artist';
  late _ArtistWorkspaceTab _tab = widget.initialTab ?? _ArtistWorkspaceTab.all;
  bool _selecting = false;
  bool _followBusy = false;
  bool _userSelectedTab = false;
  bool _autoRedirectedToBookmarks = false;
  bool _pendingAutoBookmarksLoad = false;
  final _selected = <String>{};
  final _densityBtnKey = GlobalKey();

  void _openDensityPopover() {
    final store =
        PtiloCardSettingsScope.storeOf(context) ??
        PtiloSettingsStore(client: _controller.client);
    showPtiloFeedDensityPopover(
      context: context,
      anchorOf: () {
        final box = _densityBtnKey.currentContext?.findRenderObject();
        if (box is! RenderBox || !box.hasSize) return null;
        return box.localToGlobal(Offset.zero) & box.size;
      },
      controller: _controller,
      store: store,
      destination: _destination,
    );
  }

  PtiloWorkspaceController get _controller => widget.controller;
  String get _id => widget.workspace.workspaceId;
  String get _artistId => widget.artistId;
  PtiloUserDetail? get _profile => _controller.artistProfileCache[_artistId];
  String? get _externalSource {
    if (_artistId.startsWith('booru:')) return _artistId.split(':')[1];
    return widget.illustrations
        .where((work) => work.sourceId != 'pixiv')
        .firstOrNull
        ?.sourceId;
  }

  bool get _isCreator => _controller.externalCreatorHandle(_artistId) != null;

  List<_ArtistWorkspaceTab> get _availableTabs => _externalSource == null
      ? _ArtistWorkspaceTab.pixivTabs
      : _isCreator
      ? _ArtistWorkspaceTab.creatorTabs
      : const [_ArtistWorkspaceTab.illustrations];

  _ArtistWorkspaceTab get _activeTab {
    final tabs = _availableTabs;
    return tabs.contains(_tab) ? _tab : tabs.first;
  }

  bool get _shouldAutoSwitchToBookmarks {
    if (_autoRedirectedToBookmarks || _userSelectedTab) return false;
    if (widget.initialTab != null) return false;
    if (_externalSource != null) return false;
    if (_activeTab != _ArtistWorkspaceTab.all) return false;
    final profile = _profile;
    if (profile == null) return false;
    if (profile.totalIllusts > 0 ||
        profile.totalManga > 0 ||
        profile.totalNovels > 0) {
      return false;
    }
    if (widget.illustrations.isNotEmpty) return false;
    if ((_controller.artistMangaCache[_artistId]?.isNotEmpty ?? false) ||
        (_controller.artistNovelsCache[_artistId]?.isNotEmpty ?? false)) {
      return false;
    }
    if (_controller.artistMix(_artistId).handles.length > 1) return false;
    return true;
  }

  void _scheduleAutoBookmarksRedirect() {
    _autoRedirectedToBookmarks = true;
    _tab = _ArtistWorkspaceTab.bookmarks;
    _pendingAutoBookmarksLoad = true;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      _pendingAutoBookmarksLoad = false;
      widget.onTabChanged(_ArtistWorkspaceTab.bookmarks);
      _loadTab();
      if (!_controller.isArtistLoading(
        _artistId,
        PtiloArtistContent.bookmarks,
      )) {
        setState(() {});
      }
    });
  }

  @override
  void initState() {
    super.initState();
    final autoSwitch = _shouldAutoSwitchToBookmarks;
    if (autoSwitch) {
      _autoRedirectedToBookmarks = true;
      _tab = _ArtistWorkspaceTab.bookmarks;
      _pendingAutoBookmarksLoad = true;
    }
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      if (autoSwitch) {
        _pendingAutoBookmarksLoad = false;
        widget.onTabChanged(_ArtistWorkspaceTab.bookmarks);
      }
      _loadTab();
      _controller.resolveArtistIdentity(
        _artistId,
        name: widget.workspace.displayTitle,
      );
    });
  }

  @override
  void didUpdateWidget(covariant _PtiloArtistWorkspace oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.artistId != widget.artistId) {
      _userSelectedTab = false;
      _autoRedirectedToBookmarks = false;
      _pendingAutoBookmarksLoad = false;
    }
    if (_shouldAutoSwitchToBookmarks) {
      _scheduleAutoBookmarksRedirect();
    }
  }

  void _loadTab({bool refresh = false}) {
    final section = _activeTab.externalSection;
    if (section != null) {
      _controller.loadExternalArtistSection(
        _artistId,
        section,
        forceRefresh: refresh,
      );
      return;
    }
    // ALL uses the same manga and novel caches as their dedicated tabs.
    for (final section in _activeTab.requests) {
      // A server-confirmed zero needs no request on initial load. Explicit
      // refresh still checks for newly published works.
      if (!refresh &&
          ((section == PtiloArtistContent.manga && _profile?.totalManga == 0) ||
              (section == PtiloArtistContent.novels &&
                  _profile?.totalNovels == 0))) {
        continue;
      }
      _controller.loadArtistContent(_artistId, section, forceRefresh: refresh);
    }
  }

  void _selectTab(_ArtistWorkspaceTab tab) {
    if (tab == _activeTab) return;
    setState(() {
      _userSelectedTab = true;
      _pendingAutoBookmarksLoad = false;
      _tab = tab;
      _selecting = false;
      _selected.clear();
    });
    widget.onTabChanged(tab);
    _controller.setArtistTagFilter(_id, null);
    _loadTab();
  }

  void _refresh() {
    final c = _controller;
    // Refresh the profile together with the default artwork feed.
    c.loadArtistWorkspace(_artistId, forceRefresh: true);
    setState(() {});
    _loadTab(refresh: true);
  }

  void _openSearch({String? artistName, String? tag}) {
    final c = _controller;
    if (artistName != null) {
      c.clearSearchArtistFilters();
      c.addSearchArtistFilter(_artistId, artistName);
      final workSource = widget.illustrations
          .where((work) => work.sourceId != 'pixiv')
          .firstOrNull
          ?.sourceId;
      final candidate = workSource ?? _externalSource;
      final src =
          candidate != null && c.sourceRegistry.byId(candidate) != null
          ? candidate
          : 'pixiv';
      if (c.activeSearchSourceId != src) c.selectSearchSource(src);
    }
    if (tag != null) {
      c.clearSearchArtistFilters();
      c.setSearchQuery(tag);
    }
    c.bubbles.openSpecialPanel(
      SpecialPanelKind.search,
      initialWindowMode: WorkspaceWindowMode.floating,
    );
    c.executeRemoteSearch(refresh: true, mode: 0);
  }

  Widget _header(
    BuildContext context, {
    required _ArtistWorkspaceTab tab,
    required String? externalSource,
    required List<PtiloArtworkItem> works,
  }) {
    final c = _controller;
    final labels = context.t.ptilo;
    final profile = _profile;
    final name = profile?.name.isNotEmpty == true
        ? profile!.name
        : widget.workspace.displayTitle;
    final avatar = PtiloAvatarImage(
      url: profile?.avatarUrl ?? widget.workspace.avatarUrl ?? '',
      name: name,
      client: c.client,
      size: 32,
    );
    final followed = c.followedArtistIds.contains(_artistId);
    final tabs = _availableTabs;
    final handoffItems = widget.illustrations.isNotEmpty
        ? widget.illustrations
        : c.artistMangaCache[_artistId] ?? const <PtiloArtworkItem>[];
    final loadArtistPages = widget.onHandoffWorks == null
        ? null
        : c.captureReaderArtistPages(_artistId);
    final layout = c.layoutModeFor(_destination);
    return LayoutBuilder(
      builder: (context, constraints) {
        final wide = constraints.maxWidth >= 920;
        final tabStrip = SingleChildScrollView(
          scrollDirection: Axis.horizontal,
          primary: false,
          child: tabs.length == 1
              ? DetailMiniPill(label: externalSource!.toUpperCase())
              : ConnectedButtonGroup.singleSelect<_ArtistWorkspaceTab>(
                  size: wide ? ConnectedButtonSize.s : ConnectedButtonSize.xs,
                  height: wide
                      ? kPtiloConnectedTabHeight
                      : kPtiloCompactConnectedTabHeight,
                  selected: tab,
                  options: [
                    for (final item in tabs)
                      ConnectedButtonOption<_ArtistWorkspaceTab>(
                        value: item,
                        label: Text(
                          _tabLabel(item, showCount: wide),
                          key: ValueKey('ptilo_artist_tab_${item.name}'),
                        ),
                      ),
                  ],
                  onChanged: _selectTab,
                ),
        );
        final identity = Row(
          spacing: 8,
          children: [
            avatar,
            Flexible(
              child: Tooltip(
                message: profile == null ? name : '$name · UID ${profile.id}',
                child: Text(
                  name,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: Theme.of(context).textTheme.titleSmall,
                ),
              ),
            ),
          ],
        );
        final selectEnabled = !(works.isEmpty && !_selecting);
        final followEnabled = profile != null && !_followBusy;
        final actionItems = <ConnectedButtonItem>[
          if (tab.showsArtwork) ...[
            ConnectedButtonItem(
              key: const ValueKey('ptilo_artist_layout_btn'),
              tooltip:
                  '${labels.artist_workspace_layout}: ${_layoutLabel(layout)}',
              icon: Icon(switch (layout) {
                PtiloFeedLayoutMode.masonry => Icons.dashboard_rounded,
                PtiloFeedLayoutMode.grid => Icons.grid_view_rounded,
                PtiloFeedLayoutMode.stream => Icons.view_stream_rounded,
              }),
              onPressed: () => c.setLayoutModeFor(_destination, layout.next),
            ),
            ConnectedButtonItem(
              key: _densityBtnKey,
              tooltip: '形态与密度自定义',
              icon: const Icon(Icons.tune_rounded),
              onPressed: _openDensityPopover,
            ),
            ConnectedButtonItem(
              key: const ValueKey('ptilo_artist_collection_filter_btn'),
              tooltip: '筛选作品',
              selected: c.collectionFilterFor('artist:$_id').isActive,
              icon: const Icon(Icons.filter_list_rounded),
              onPressed: () => showPtiloCollectionFilterSheet(
                context,
                initialFilter: c.collectionFilterFor('artist:$_id'),
                title: name,
                totalCount: works.length,
                onApply: (next) {
                  setState(_selected.clear);
                  c.setCollectionFilter('artist:$_id', next);
                },
              ),
            ),
            if (works.isNotEmpty)
              ConnectedButtonItem(
                key: const ValueKey('ptilo_artist_quick_review_btn'),
                tooltip: labels.quick_review,
                icon: const Icon(Icons.style_rounded),
                onPressed: () => openPtiloScopedQuickReview(
                  context,
                  controller: c,
                  works: works,
                  title: name,
                  settingsStore: PtiloCardSettingsScope.storeOf(context),
                  onOpenDetail: (art) => c.openBubbleDetail(_id, art),
                  onOpenArtist: (id, artistName) {
                    if (id != _id) c.openArtistBubble(id, artistName);
                  },
                  onHandoffWorks: widget.onHandoffWorks,
                ),
              ),
            ConnectedButtonItem(
              key: const ValueKey('ptilo_artist_select_mode_btn'),
              tooltip: labels.artist_workspace_select,
              selected: _selecting,
              enabled: selectEnabled,
              icon: const Icon(Icons.checklist_rounded),
              onPressed: selectEnabled
                  ? () => setState(() {
                      _selecting = !_selecting;
                      _selected.clear();
                    })
                  : null,
            ),
          ],
          if (widget.onHandoffWorks != null &&
              (handoffItems.isNotEmpty || loadArtistPages != null))
            ConnectedButtonItem(
              key: const ValueKey('ptilo_artist_handoff_rossi'),
              tooltip: labels.reader_handoff_artist,
              icon: const Icon(Icons.collections_bookmark_outlined),
              onPressed: () => widget.onHandoffWorks!(
                PtiloReaderWorks(
                  title: name,
                  items: handoffItems,
                  cursor: 'illust:',
                  loadPage: loadArtistPages,
                ),
              ),
            ),
          if (externalSource == null) ...[
            ConnectedButtonItem(
              key: const ValueKey('ptilo_artist_scoped_search_btn'),
              tooltip: labels.artist_workspace_search,
              icon: const Icon(Icons.search_rounded),
              onPressed: () => _openSearch(artistName: name),
            ),
            ConnectedButtonItem(
              key: const ValueKey('ptilo_artist_related_btn'),
              tooltip: labels.artist_related_title,
              icon: const Icon(Icons.group_rounded),
              onPressed: () => showPtiloRelatedArtistsSheet(
                context,
                controller: c,
                artistId: _artistId,
                artistName: name,
              ),
            ),
            ConnectedButtonItem(
              key: const ValueKey('ptilo_artist_follow_btn'),
              tooltip: followed
                  ? labels.artist_workspace_unfollow
                  : labels.artist_workspace_follow,
              selected: followed,
              enabled: followEnabled,
              icon: Icon(
                followed
                    ? Icons.person_remove_rounded
                    : Icons.person_add_rounded,
              ),
              onPressed: followEnabled
                  ? () async {
                      setState(() => _followBusy = true);
                      try {
                        await c.toggleFollowArtist(_artistId);
                      } finally {
                        if (mounted) setState(() => _followBusy = false);
                      }
                    }
                  : null,
            ),
          ],
        ];
        final Widget actions = actionItems.isEmpty
            ? const SizedBox.shrink()
            : ConnectedButtonGroup(
                key: const ValueKey('ptilo_artist_action_group'),
                size: ConnectedButtonSize.xs,
                height: kPtiloCompactConnectedTabHeight,
                items: actionItems,
              );
        return Padding(
          padding: const EdgeInsets.fromLTRB(12, 8, 12, 5),
          child: wide
              ? Row(
                  spacing: 10,
                  children: [
                    SizedBox(width: 142, child: identity),
                    Expanded(child: tabStrip),
                    actions,
                  ],
                )
              : Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  spacing: 5,
                  children: [
                    Row(
                      spacing: 6,
                      children: [
                        Expanded(child: identity),
                        ConstrainedBox(
                          constraints: BoxConstraints(
                            maxWidth: constraints.maxWidth * 0.68,
                          ),
                          child: SingleChildScrollView(
                            scrollDirection: Axis.horizontal,
                            primary: false,
                            child: actions,
                          ),
                        ),
                      ],
                    ),
                    tabStrip,
                  ],
                ),
        );
      },
    );
  }

  String _tabLabel(_ArtistWorkspaceTab tab, {required bool showCount}) {
    final labels = context.t.ptilo;
    final profile = _profile;
    final (label, count) = switch (tab) {
      _ArtistWorkspaceTab.all => (labels.all, 0),
      _ArtistWorkspaceTab.illustrations => (
        _isCreator ? labels.artist_workspace_posts : labels.illustrations,
        profile?.totalIllusts,
      ),
      _ArtistWorkspaceTab.tags => (labels.tags, 0),
      _ArtistWorkspaceTab.links => (labels.artist_workspace_links, 0),
      _ArtistWorkspaceTab.announcements => (
        labels.artist_workspace_announcements,
        0,
      ),
      _ArtistWorkspaceTab.manga => (labels.manga, profile?.totalManga),
      _ArtistWorkspaceTab.novels => (labels.novels, profile?.totalNovels),
      _ArtistWorkspaceTab.bookmarks => (
        labels.artist_workspace_bookmarks,
        profile?.totalIllustBookmarksPublic,
      ),
      _ArtistWorkspaceTab.info => (labels.artist_workspace_info, 0),
    };
    return showCount && count != null && count > 0
        ? labels.artist_workspace_count(label: label, count: count)
        : label;
  }

  String _layoutLabel(PtiloFeedLayoutMode layout) => switch (layout) {
    PtiloFeedLayoutMode.masonry => context.t.ptilo.artist_workspace_masonry,
    PtiloFeedLayoutMode.grid => context.t.ptilo.grid,
    PtiloFeedLayoutMode.stream => context.t.ptilo.feed,
  };

  @override
  Widget build(BuildContext context) {
    final c = _controller;
    final tab = _activeTab;
    final external = _externalSource;
    final isAll = tab == _ArtistWorkspaceTab.all;
    final manga = c.artistMangaCache[_artistId] ?? const [];
    final novels = (isAll || tab == _ArtistWorkspaceTab.novels)
        ? c.artistNovelsCache[_artistId] ?? const <PtiloArtworkItem>[]
        : const <PtiloArtworkItem>[];
    final mixed =
        c.artistMix(_artistId).handles.length > 1 &&
        (isAll || tab == _ArtistWorkspaceTab.illustrations);
    final rawWorks = mixed
        ? c.artistMixVisible(_artistId)
        : switch (tab) {
            _ArtistWorkspaceTab.all => {
              for (final art in [...widget.illustrations, ...manga])
                art.id: art,
            }.values.toList(),
            _ArtistWorkspaceTab.illustrations => widget.illustrations,
            _ArtistWorkspaceTab.manga => manga,
            _ArtistWorkspaceTab.bookmarks =>
              c.artistBookmarksCache[_artistId] ?? const <PtiloArtworkItem>[],
            _ => const <PtiloArtworkItem>[],
          };
    final section = tab.externalSection;
    final sectionItems = section == null
        ? const <Map<String, Object?>>[]
        : c.externalArtistSection(_artistId, section);
    final canFilter = tab.showsArtwork;
    final facets = !canFilter
        ? null
        : c.artistTagFacetsFor(
            _artistId,
            rawWorks,
            preferCached: tab == _ArtistWorkspaceTab.illustrations,
          );
    final works = canFilter
        ? c.filterArtistWorksLocally(_id, rawWorks)
        : rawWorks;
    final selectedWorks = works
        .where((art) => _selected.contains(art.id))
        .toList();
    final basicLoading = c.isArtistLoading(_artistId);
    final loading =
        (_pendingAutoBookmarksLoad && tab == _ArtistWorkspaceTab.bookmarks) ||
        (isAll ||
                tab == _ArtistWorkspaceTab.illustrations ||
                tab == _ArtistWorkspaceTab.info) &&
            basicLoading ||
        tab.requests.any((s) => c.isArtistLoading(_artistId, s)) ||
        (section != null && c.isExternalArtistLoading(_artistId, section));
    final failedSections = tab.requests.where(
      (section) => switch (section) {
        PtiloArtistContent.manga =>
          _profile?.totalManga != 0 &&
              !c.artistMangaCache.containsKey(_artistId),
        PtiloArtistContent.novels =>
          _profile?.totalNovels != 0 &&
              !c.artistNovelsCache.containsKey(_artistId),
        PtiloArtistContent.bookmarks => !c.artistBookmarksCache.containsKey(
          _artistId,
        ),
      },
    );
    final failed =
        c.isLiveBackend &&
        !loading &&
        (failedSections.isNotEmpty ||
            ((isAll || tab == _ArtistWorkspaceTab.illustrations) &&
                !c.artistIllustsCache.containsKey(_artistId)) ||
            (tab == _ArtistWorkspaceTab.info && _profile == null) ||
            (section != null && c.hasExternalArtistFailed(_artistId, section)));

    return Stack(
      children: [
        Column(
          children: [
            _header(context, tab: tab, externalSource: external, works: works),
            Expanded(
              child: PtiloRecommendationPaging(
                enabled:
                    mixed &&
                    c.artistMix(_artistId).focused == null &&
                    c.artistMix(_artistId).cursor != null &&
                    !c.artistMix(_artistId).loading,
                onMore: () => c.loadArtistMix(_artistId, more: true),
                child: CustomScrollView(
                  key: PageStorageKey('ptilo_artist_${_id}_${tab.name}'),
                  restorationId: 'artist_${tab.name}_scroll',
                  slivers: [
                    if (loading && (works.isNotEmpty || novels.isNotEmpty))
                      const SliverToBoxAdapter(
                        child: LinearProgressIndicator(),
                      ),
                    if (tab.showsArtwork &&
                        c.artistMix(_artistId).handles.length > 1)
                      SliverPadding(
                        padding: const EdgeInsets.fromLTRB(12, 2, 12, 6),
                        sliver: SliverToBoxAdapter(
                          child: _PtiloArtistMixSourceBar(
                            controller: c,
                            artistId: _artistId,
                          ),
                        ),
                      ),
                    if (mixed)
                      SliverPadding(
                        padding: const EdgeInsets.fromLTRB(12, 0, 12, 8),
                        sliver: SliverToBoxAdapter(
                          child: _PtiloArtistMixToolbar(
                            key: ValueKey(
                              'ptilo_artist_mix_toolbar_$_artistId',
                            ),
                            controller: c,
                            artistId: _artistId,
                          ),
                        ),
                      ),
                    if (facets?.isNotEmpty == true)
                      SliverPadding(
                        padding: const EdgeInsets.fromLTRB(12, 2, 12, 8),
                        sliver: SliverToBoxAdapter(
                          child: PtiloArtistTagFilterBar(
                            facets: facets!,
                            activeTag: c.artistActiveTagFilter[_id],
                            onSelectTag: (tag) {
                              setState(_selected.clear);
                              c.setArtistTagFilter(_id, tag);
                            },
                          ),
                        ),
                      ),
                    if (canFilter && c.collectionFilterFor('artist:$_id').isActive)
                      SliverPadding(
                        padding: const EdgeInsets.fromLTRB(12, 0, 12, 8),
                        sliver: SliverToBoxAdapter(
                          child: PtiloCollectionActiveFilterChips(
                            controller: c,
                            scopeKey: 'artist:$_id',
                            totalCount: rawWorks.length,
                            filteredCount: works.length,
                            onChanged: () => setState(_selected.clear),
                          ),
                        ),
                      ),
                    if (_selecting && tab.showsArtwork)
                      SliverPadding(
                        padding: const EdgeInsets.fromLTRB(12, 2, 12, 8),
                        sliver: SliverToBoxAdapter(
                          child: _selectionBar(works, selectedWorks),
                        ),
                      ),
                    if (tab == _ArtistWorkspaceTab.info && _profile != null)
                      SliverToBoxAdapter(
                        child: _PtiloArtistWorkspaceProfile(
                          key: ValueKey(_id),
                          profile: _profile!,
                          controller: c,
                        ),
                      ),
                    if ((isAll || tab == _ArtistWorkspaceTab.manga) &&
                        works.isNotEmpty)
                      ...buildPtiloArtistMangaSeriesSlivers(
                        context,
                        controller: c,
                        workspaceId: _id,
                        artistId: _artistId,
                        authorName: _profile?.name.isNotEmpty == true
                            ? _profile!.name
                            : widget.workspace.displayTitle,
                        works: works,
                        onHandoffWorks: widget.onHandoffWorks,
                      ),
                    if (works.isNotEmpty)
                      SliverPadding(
                        padding: const EdgeInsets.symmetric(horizontal: 12),
                        sliver: _workGrid(works),
                      ),
                    if (mixed)
                      SliverPadding(
                        padding: const EdgeInsets.fromLTRB(12, 12, 12, 96),
                        sliver: SliverToBoxAdapter(
                          child: _PtiloArtistMixFooter(
                            controller: c,
                            artistId: _artistId,
                          ),
                        ),
                      ),
                    if (sectionItems.isNotEmpty)
                      SliverPadding(
                        padding: const EdgeInsets.symmetric(horizontal: 12),
                        sliver: SliverList.separated(
                          itemCount: sectionItems.length,
                          separatorBuilder: (_, _) => const SizedBox(height: 6),
                          itemBuilder: (_, index) =>
                              _sectionTile(tab, sectionItems[index], index),
                        ),
                      ),
                    if (novels.isNotEmpty) ...[
                      ...buildPtiloArtistNovelSeriesSlivers(
                        context,
                        controller: c,
                        artistId: _artistId,
                        authorName: _profile?.name.isNotEmpty == true
                            ? _profile!.name
                            : widget.workspace.displayTitle,
                        novels: novels,
                      ),
                      if (isAll)
                        SliverPadding(
                          padding: const EdgeInsets.fromLTRB(12, 16, 12, 6),
                          sliver: SliverToBoxAdapter(
                            child: DetailBentoSectionHeader(
                              title: context.t.ptilo.novels,
                              trailing: [DetailMiniPill(label: '${novels.length} 篇')],
                            ),
                          ),
                        ),
                      SliverPadding(
                        padding: const EdgeInsets.symmetric(horizontal: 12),
                        sliver: SliverList.separated(
                          itemCount: novels.length,
                          separatorBuilder: (_, _) => const SizedBox(height: 6),
                          itemBuilder: (_, index) =>
                              _novelTile(novels[index], novels),
                        ),
                      ),
                    ],
                    if (failed ||
                        (works.isEmpty &&
                            novels.isEmpty &&
                            sectionItems.isEmpty &&
                            (tab != _ArtistWorkspaceTab.info ||
                                _profile == null)))
                      SliverToBoxAdapter(
                        child: _status(loading: loading, failed: failed),
                      ),
                    const SliverToBoxAdapter(child: SizedBox(height: 96)),
                  ],
                ),
              ),
            ),
          ],
        ),
        Positioned(
          left: 0,
          right: 0,
          bottom: 18,
          child: Center(child: _dock(context, loading: loading)),
        ),
      ],
    );
  }

  Widget _status({required bool loading, required bool failed}) {
    final labels = context.t.ptilo;
    return Padding(
      padding: const EdgeInsets.all(24),
      child: Center(
        child: loading
            ? Semantics(
                label: labels.loading,
                child: const SizedBox(
                  width: 28,
                  height: 28,
                  child: LoadingIndicatorM3E(),
                ),
              )
            : Column(
                mainAxisSize: MainAxisSize.min,
                spacing: 8,
                children: [
                  Text(
                    failed
                        ? labels.artist_workspace_error
                        : labels.artist_workspace_empty,
                  ),
                  if (failed)
                    TextButton(onPressed: _refresh, child: Text(labels.retry)),
                ],
              ),
      ),
    );
  }

  Widget _dock(BuildContext context, {required bool loading}) {
    final c = _controller;
    final labels = context.t.ptilo;
    final stage = WorkspaceStageScope.maybeOf(context);
    final showFloatingAction = stage?.hostsWindowActions != true;
    // 与气泡体系统一：复用 WorkspaceContextBottomBar 的 Rhythm 胶囊底栏。
    Widget tonal({
      required String tooltip,
      required IconData icon,
      VoidCallback? onPressed,
    }) => IconButton.filledTonal(
      tooltip: tooltip,
      constraints: const BoxConstraints.tightFor(width: 38, height: 38),
      padding: EdgeInsets.zero,
      iconSize: 18,
      onPressed: onPressed,
      icon: Icon(icon),
    );
    return WorkspaceContextBottomBar(
      barTestTag: 'ptilo_artist_workspace_dock',
      closeTestTag: 'ptilo_artist_workspace_close',
      onClose: () => c.bubbles.dismissWorkspace(_id),
      onToggleFloating: showFloatingAction
          ? c.bubbles.toggleFloatingMode
          : null,
      hasContextActions: true,
      contextActions: [
        tonal(
          tooltip: labels.back_one_level,
          icon: Icons.arrow_back_rounded,
          onPressed: c.bubbles.popOneLevel,
        ),
        tonal(
          tooltip: labels.refresh_artist_artworks,
          icon: Icons.refresh_rounded,
          onPressed: loading ? null : _refresh,
        ),
      ],
    );
  }

  Widget _selectionBar(
    List<PtiloArtworkItem> works,
    List<PtiloArtworkItem> selectedWorks,
  ) {
    final c = _controller;
    return PtiloArtistSelectionBar(
      selectedCount: selectedWorks.length,
      totalCount: works.length,
      onSelectAll: () => setState(() {
        _selected.clear();
        if (selectedWorks.length < works.length)
          _selected.addAll(works.map((art) => art.id));
      }),
      onBatchBookmark: () async {
        for (final work in selectedWorks) {
          if (!c.bookmarkedIds.contains(work.id)) await c.toggleBookmark(work);
        }
      },
      onBatchKeep: () async {
        for (final work in selectedWorks) {
          if (!c.isArtworkKept(work)) await c.toggleKeep(work);
        }
      },
      onBatchDownload: () async {
        for (final work in selectedWorks) {
          await c.enqueueDownload(work);
        }
      },
      onExitSelection: () => setState(() {
        _selecting = false;
        _selected.clear();
      }),
    );
  }

  Widget _workGrid(List<PtiloArtworkItem> works) {
    final c = _controller;
    final layout = c.layoutModeFor(_destination);
    final blockedTags = c.mutedTags.toSet();

    Widget buildCard(BuildContext context, PtiloArtworkItem art) {
      final card = PtiloOverlayArtworkCard(
        key: ValueKey('ptilo_artist_work_${art.id}'),
        artwork: art,
        onOpenInBubble: () => c.pinArtworkToBubble(art),
        client: c.client,
        sourcePrefix: 'artist_ws',
        bookmarkCue: c.bookmarkCue,
        bookmarked: c.bookmarkedIds.contains(art.id),
        isKept: c.isArtworkKept(art),
        infoStyle: layout == PtiloFeedLayoutMode.grid
            ? PtiloCardInfoStyle.overlay
            : c.cardInfoStyle,
        enableMultiCarousel: !_selecting && c.masonryMultiImageCarousel,
        enableDragFollow: c.cardDragFollow,
        aspectRatio: switch (layout) {
          PtiloFeedLayoutMode.masonry => computePtiloAspectRatio(
            width: art.width,
            height: art.height,
            mode: c.cardAspectMode,
          ),
          PtiloFeedLayoutMode.grid => 1,
          PtiloFeedLayoutMode.stream => 1.35,
        },
        metaBadge: ptiloArtistMixAlsoOnBadge(context, c, _artistId, art),
        favoriteTags: c.favoriteTags,
        blockedTags: blockedTags,
        onOpenDetail: () => c.openBubbleDetail(_id, art),
        onOpenPage: (page) => c.openBubbleDetail(_id, art, page: page),
        onToggleBookmark: () => c.toggleBookmark(art),
        onToggleKeep: () => c.toggleKeep(art),
        onQuickDownload: () => c.enqueueDownload(art),
        onToggleFavoriteTag: c.toggleFavoriteTag,
        onToggleMuteTag: (tag) => c.mutedTags.contains(tag)
            ? c.removeMuteTag(tag)
            : c.addMuteTag(tag),
        onSearchTagFromMenu: (tag) => _openSearch(tag: tag),
        onOpenArtist: () {
          if (art.artistId != _id)
            c.openArtistBubble(art.artistId, art.artistName);
        },
      );
      if (!_selecting) return card;
      final selected = _selected.contains(art.id);
      return BentoTileSurface(
        selected: selected,
        semanticLabel: art.title,
        onTap: () => setState(() {
          if (!_selected.add(art.id)) _selected.remove(art.id);
        }),
        child: ExcludeSemantics(
          child: ExcludeFocus(
            child: IgnorePointer(
              child: Padding(padding: const EdgeInsets.all(3), child: card),
            ),
          ),
        ),
      );
    }

    return SliverLayoutBuilder(
      builder: (context, constraints) {
        final width = constraints.crossAxisExtent;
        final spacing = resolvePtiloGridSpacing(context);
        if (layout == PtiloFeedLayoutMode.stream && !_selecting) {
          return buildPtiloStandardSocialFeedSliver(
            context,
            items: works,
            width: width,
            spacing: spacing,
            client: c.client,
            sourcePrefix: 'artist_ws',
            bookmarkCue: c.bookmarkCue,
            isBookmarked: (art) => c.bookmarkedIds.contains(art.id),
            isKept: c.isArtworkKept,
            postKeyOf: (art) => ValueKey('ptilo_artist_work_${art.id}'),
            metaBadgeOf: (art) => ptiloArtistMixAlsoOnBadge(context, c, _artistId, art),
            favoriteTags: c.favoriteTags,
            blockedTags: blockedTags,
            onOpenDetail: (art) => c.openBubbleDetail(_id, art),
            onOpenPage: (art, page) => c.openBubbleDetail(_id, art, page: page),
            onToggleBookmark: c.toggleBookmark,
            onToggleKeep: c.toggleKeep,
            onQuickDownload: c.enqueueDownload,
            onToggleFavoriteTag: c.toggleFavoriteTag,
            onToggleMuteTag: (tag) => c.mutedTags.contains(tag)
                ? c.removeMuteTag(tag)
                : c.addMuteTag(tag),
            onSearchTagFromMenu: (tag) => _openSearch(tag: tag),
            onOpenArtist: (artistId, artistName) {
              if (artistId != _id) c.openArtistBubble(artistId, artistName);
            },
            onOpenInBubble: c.pinArtworkToBubble,
          );
        }
        final cols = resolvePtiloWaterfallColumns(
          context,
          width: width,
          layoutMode: layout == PtiloFeedLayoutMode.stream
              ? PtiloFeedLayoutMode.masonry
              : layout,
          densityOffset: c.densityOffset,
        );
        if (layout == PtiloFeedLayoutMode.grid) {
          return SliverGrid.builder(
            gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
              crossAxisCount: cols,
              mainAxisSpacing: spacing,
              crossAxisSpacing: spacing,
              childAspectRatio: 1,
            ),
            itemCount: works.length,
            itemBuilder: (context, index) => buildCard(context, works[index]),
          );
        }
        return PtiloSliverMasonryGrid<PtiloArtworkItem>(
          items: works,
          columnCount: cols,
          mainAxisSpacing: spacing,
          crossAxisSpacing: spacing,
          itemBuilder: (context, artwork, _) => buildCard(context, artwork),
        );
      },
    );
  }

  /// Pawchive creator tag / link / announcement row (ADR-0026 M1).
  Widget _sectionTile(
    _ArtistWorkspaceTab tab,
    Map<String, Object?> item,
    int index,
  ) {
    String? pick(List<String> keys) {
      for (final k in keys) {
        final v = item[k];
        if (v != null && '$v'.trim().isNotEmpty) return '$v'.trim();
      }
      return null;
    }

    final title =
        pick(const ['name', 'tag', 'title', 'content', 'url']) ?? '#$index';
    final subtitle = switch (tab) {
      _ArtistWorkspaceTab.tags => pick(const ['post_count', 'count']),
      _ArtistWorkspaceTab.links => pick(const ['url', 'service']),
      _ => pick(const ['published', 'added', 'date']),
    };
    return Card.filled(
      margin: EdgeInsets.zero,
      child: ListTile(
        key: ValueKey('ptilo_artist_${tab.name}_$index'),
        dense: true,
        title: Text(title, maxLines: 3, overflow: TextOverflow.ellipsis),
        subtitle: subtitle == null || subtitle == title
            ? null
            : Text(subtitle, maxLines: 1, overflow: TextOverflow.ellipsis),
        onTap: tab == _ArtistWorkspaceTab.tags
            ? () {
                _controller.setArtistTagFilter(_id, title);
                _selectTab(_ArtistWorkspaceTab.illustrations);
              }
            : null,
      ),
    );
  }

  Widget _novelTile(
    PtiloArtworkItem novel,
    List<PtiloArtworkItem> allNovels,
  ) => PtiloArtistExpressiveNovelTile(
    controller: _controller,
    artistId: _artistId,
    authorName: _profile?.name.isNotEmpty == true
        ? _profile!.name
        : widget.workspace.displayTitle,
    novel: novel,
    allNovels: allNovels,
  );
}
