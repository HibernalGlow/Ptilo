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
  static const creatorTabs = [illustrations, tags, links, announcements, info];

  bool get showsArtwork =>
      this == all ||
      this == illustrations ||
      this == manga ||
      this == bookmarks;

  bool get supportsSelection => showsArtwork || this == novels;

  bool get supportsFiltering => supportsSelection;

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
    this.settingsStore,
    this.onHandoffWorks,
  });

  final PtiloWorkspaceController controller;
  final WorkspaceBubbleItem workspace;
  final String artistId;
  final _ArtistWorkspaceTab? initialTab;
  final ValueChanged<_ArtistWorkspaceTab> onTabChanged;
  final List<PtiloArtworkItem> illustrations;
  final PtiloSettingsStore? settingsStore;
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

  PtiloWorkspaceController get _controller => widget.controller;
  String get _id => widget.workspace.workspaceId;
  String get _artistId => widget.artistId;
  bool get _isXArtist => _artistId.startsWith('x:');
  PtiloUserDetail? get _profile => _controller.artistProfileCache[_artistId];
  String? get _externalSource {
    if (_isXArtist) return 'x';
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
      : const [_ArtistWorkspaceTab.illustrations, _ArtistWorkspaceTab.info];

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
    if (_controller.isArtistIdentityLoading(_artistId)) return false;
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
    if (_isXArtist) return;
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
      if (_controller.stateStore.revision > 0) {
        _controller.stateStore
            .openArtist(
              sourceId: _externalSource ?? 'pixiv',
              artistId: _artistId,
              displayName: _profile?.name.isNotEmpty == true
                  ? _profile!.name
                  : widget.workspace.displayTitle,
            )
            .catchError((_) => _controller.stateStore.current);
      }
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
    if (_autoRedirectedToBookmarks &&
        !_userSelectedTab &&
        _tab == _ArtistWorkspaceTab.bookmarks &&
        _controller.artistMix(_artistId).handles.length > 1) {
      _tab = _ArtistWorkspaceTab.all;
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (!mounted) return;
        widget.onTabChanged(_ArtistWorkspaceTab.all);
        _loadTab();
      });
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
    if (_controller.stateStore.revision > 0) {
      final rustTab = switch (tab) {
        _ArtistWorkspaceTab.manga => 'manga',
        _ArtistWorkspaceTab.novels => 'novels',
        _ArtistWorkspaceTab.bookmarks => 'bookmarks',
        _ => 'illusts',
      };
      _controller.stateStore
          .selectArtistTab(rustTab)
          .catchError((_) => _controller.stateStore.current);
    }
    _loadTab();
  }

  void _refresh() {
    final c = _controller;
    // Refresh the profile together with the default artwork feed.
    c.loadArtistWorkspace(_artistId, forceRefresh: true);
    c.resolveArtistIdentity(
      _artistId,
      name: widget.workspace.displayTitle,
      forceRefresh: true,
    );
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
      final src = candidate != null && c.sourceRegistry.byId(candidate) != null
          ? candidate
          : 'pixiv';
      if (c.activeSearchSourceId != src) c.selectSearchSource(src);
    }
    if (tag != null) {
      c.clearSearchArtistFilters();
      c.setSearchQuery(tag);
    }
    c.openSpecialPanelBubble(
      SpecialPanelKind.search,
      initialWindowMode: WorkspaceWindowMode.floating,
    );
    c.executeRemoteSearch(refresh: true, mode: 0);
  }

  /// Pawchive 系画师直接复用宿主注册的创作者主页（与「创作者」目录同一个页面），
  /// 不再渲染 Ptilo 自己的第二套画师页；宿主未注册时返回 null 走原有实现。
  Widget? _hostCreatorPage(BuildContext context) {
    final handle = _controller.externalCreatorHandle(_artistId);
    if (handle == null || !VenireCreatorPageHost.canBuild(handle.engine)) {
      return null;
    }
    final page = VenireCreatorPageHost.build(
      context,
      VenireCreatorPageRequest(
        providerId: handle.engine,
        service: handle.service,
        creatorId: handle.creatorId,
        name: widget.workspace.displayTitle,
        pixivUserId: _controller.resolvedPixivUserIdForArtist(_artistId),
        isFavorite: _controller.followedArtistIds.contains(_artistId),
        onToggleFavorite: _toggleFollow,
        onOpenPixiv: (uid) => _controller.openPixivForExternalArtist(
          _artistId,
          displayName: widget.workspace.displayTitle,
          explicitPixivUserId: uid,
        ),
        onOpenLinkedCreator: (url) {
          final match = RegExp(
            r'pixiv\.net/(?:[a-z]{2}/)?users/(\d+)|member(?:_illust)?\.php\?id=(\d+)',
          ).firstMatch(url);
          final uid = match?.group(1) ?? match?.group(2);
          if (uid != null && uid.isNotEmpty) {
            _controller.openPixivForExternalArtist(
              _artistId,
              displayName: widget.workspace.displayTitle,
              explicitPixivUserId: uid,
            );
          } else {
            _controller.openExternalUrl(url);
          }
        },
        onReportCreatorMetadata: (bio, urls, aliases) =>
            _controller.reportExternalCreatorMetadata(
              _artistId,
              displayName: widget.workspace.displayTitle,
              bio: bio,
              urls: urls,
              aliases: aliases,
            ),
        // 点作品直接走 Ptilo 现有的气泡详情页，与 Pixiv 画师页同一路径。
        onOpenWork: (work, _) {
          if (work is! MediaWork) return;
          _controller.openBubbleDetail(
            _id,
            _controller.externalWorkToArtworkItem(work),
          );
        },
        onDownloadWorks: (works) async {
          for (final work in works) {
            if (work is! MediaWork) continue;
            await _controller.enqueueDownload(
              _controller.externalWorkToArtworkItem(work),
            );
          }
        },
        // 顶栏返回只退气泡一层，避免 maybePop 穿透外层导航连退两级。
        onBack: _controller.bubbles.popOneLevel,
      ),
    );
    if (page == null) return null;
    return _wrapHostedCreatorPage(context, page);
  }

  Widget _buildXUserPage(BuildContext context) {
    final xClient = _controller.xClient;
    final raw = _artistId.substring(2).trim().replaceFirst(RegExp(r'^@+'), '');
    final isNumeric = RegExp(r'^\d+$').hasMatch(raw);
    PtiloArtworkItem? knownWork;
    for (final w in widget.illustrations) {
      if (w.artistId == _artistId) {
        knownWork = w;
        break;
      }
    }
    if (knownWork == null) {
      for (final w in _controller.knownArtworksPool) {
        if (w.artistId == _artistId) {
          knownWork = w;
          break;
        }
      }
    }
    final hint = _controller.xArtistHints[_artistId];
    final knownHandle = (hint?.handle ?? knownWork?.authorHandle ?? '')
        .trim()
        .replaceFirst(RegExp(r'^@+'), '');
    final knownAvatar = (hint?.avatarUrl ?? knownWork?.authorAvatarUrl ?? '')
        .trim();
    final rawDisplay = widget.workspace.displayTitle.trim();
    final displayName = rawDisplay.isNotEmpty
        ? rawDisplay
        : (hint?.displayName ?? '').trim();
    final resolvedUserId = isNumeric ? raw : null;
    final resolvedHandle = isNumeric
        ? (knownHandle.isNotEmpty ? knownHandle : null)
        : (raw.isNotEmpty
              ? raw
              : (knownHandle.isNotEmpty ? knownHandle : null));
    final initialUser = <String, Object?>{
      'id': ?resolvedUserId,
      'handle': ?resolvedHandle,
      if (displayName.isNotEmpty) 'name': displayName,
      if (knownAvatar.isNotEmpty) 'profileImageUrl': knownAvatar,
    };

    return Stack(
      children: [
        Positioned.fill(
          child: XUserProfileView(
            key: ValueKey('x_artist_bubble_$_artistId'),
            client: xClient,
            coreClient: _controller.client,
            settingsStore: widget.settingsStore,
            embedded: true,
            userId: resolvedUserId,
            handle: resolvedHandle,
            initialUser: initialUser.isEmpty ? null : initialUser,
            bottomPadding: 96,
            onBack: _controller.bubbles.popOneLevel,
            onOpenPost: (post) {
              final postId = post['id']?.toString() ?? '';
              if (postId.isEmpty) return;
              Navigator.of(context).push(
                MaterialPageRoute<void>(
                  builder: (_) => XPostDetailView(
                    client: xClient,
                    coreClient: _controller.client,
                    postId: postId,
                    initialPost: post,
                    onOpenUser: (uid, handle) {
                      final nextId = uid.isNotEmpty
                          ? 'x:$uid'
                          : (handle != null && handle.isNotEmpty
                                ? 'x:$handle'
                                : '');
                      if (nextId.isNotEmpty) {
                        _controller.openArtistBubble(nextId, handle ?? uid);
                      }
                    },
                  ),
                ),
              );
            },
          ),
        ),
        Positioned(
          left: 0,
          right: 0,
          bottom: 18,
          child: Center(child: _dock(context, loading: false, hosted: true)),
        ),
      ],
    );
  }

  @override
  Widget build(BuildContext context) {
    if (_isXArtist) return _buildXUserPage(context);
    final hosted = _hostCreatorPage(context);
    if (hosted != null) {
      // 保留气泡的最小化 / 关闭 / 悬浮 / 返回一层，否则整页被换掉后这些入口会丢。
      return Stack(
        children: [
          Positioned.fill(child: hosted),
          Positioned(
            left: 0,
            right: 0,
            bottom: 18,
            child: Center(child: _dock(context, loading: false, hosted: true)),
          ),
        ],
      );
    }
    final c = _controller;
    final tab = _activeTab;
    final external = _externalSource;
    final isAll = tab == _ArtistWorkspaceTab.all;
    final manga = c.artistMangaCache[_artistId] ?? const [];
    final rawNovels = (isAll || tab == _ArtistWorkspaceTab.novels)
        ? c.artistNovelsCache[_artistId] ?? const <PtiloArtworkItem>[]
        : const <PtiloArtworkItem>[];
    final mix = c.artistMix(_artistId);
    final mixed =
        mix.handles.length > 1 &&
        (isAll || tab == _ArtistWorkspaceTab.illustrations);
    final pixivIllustrationsActive =
        external == null && (isAll || tab == _ArtistWorkspaceTab.illustrations);
    final artistNextCursor = c.artistIllustsNextCursorCache[_artistId];
    final artistHasMoreIllustrations =
        pixivIllustrationsActive &&
        artistNextCursor != null &&
        artistNextCursor.isNotEmpty;
    final fallbackWorks = switch (tab) {
      _ArtistWorkspaceTab.all => {
        for (final art in [...widget.illustrations, ...manga]) art.id: art,
      }.values.toList(),
      _ArtistWorkspaceTab.illustrations => widget.illustrations,
      _ArtistWorkspaceTab.manga => manga,
      _ArtistWorkspaceTab.bookmarks =>
        c.artistBookmarksCache[_artistId] ?? const <PtiloArtworkItem>[],
      _ => const <PtiloArtworkItem>[],
    };
    final mixVisible = mixed
        ? c.artistMixVisible(_artistId)
        : const <PtiloArtworkItem>[];
    final useMix =
        mixed &&
        (mixVisible.isNotEmpty ||
            mix.items.isNotEmpty ||
            mix.loading ||
            mix.query.isNotEmpty ||
            mix.favoritesOnly ||
            mix.focused != null);
    final rawWorks = useMix ? mixVisible : fallbackWorks;
    final section = tab.externalSection;
    final sectionItems = section == null
        ? const <Map<String, Object?>>[]
        : c.externalArtistSection(_artistId, section);
    final canFilter = tab.supportsFiltering;
    final rawItems = [...rawWorks, ...rawNovels];
    final facets = !canFilter
        ? null
        : c.artistTagFacetsFor(
            _artistId,
            rawItems,
            preferCached: tab == _ArtistWorkspaceTab.illustrations,
          );
    final filteredItems = canFilter
        ? c.filterArtistWorksLocally(_id, rawItems)
        : rawItems;
    final works = filteredItems
        .where((item) => item.mediaType != PtiloMediaLens.novel)
        .toList(growable: false);
    final novels = filteredItems
        .where((item) => item.mediaType == PtiloMediaLens.novel)
        .toList(growable: false);
    final selectedWorks = filteredItems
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
            (tab == _ArtistWorkspaceTab.info &&
                external == null &&
                _profile == null) ||
            (section != null && c.hasExternalArtistFailed(_artistId, section)));

    return Stack(
      children: [
        Positioned.fill(
          child: VenireCreatorProfileWorkspace(
            wrapInScaffold: false,
            safeArea: false,
            topBar: _header(
              context,
              tab: tab,
              externalSource: external,
              works: works,
              selectableCount: filteredItems.length,
              totalCount: rawItems.length,
              tagFacets: facets ?? const [],
            ),
            tabs: const SizedBox.shrink(),
            content: PtiloRecommendationPaging(
              enabled: useMix
                  ? c.artistMix(_artistId).focused == null &&
                        c.artistMix(_artistId).cursor != null &&
                        !c.artistMix(_artistId).loading
                  : artistHasMoreIllustrations && !basicLoading,
              onMore: useMix
                  ? () => c.loadArtistMix(_artistId, more: true)
                  : () => c.loadMoreArtistIllustrations(_artistId),
              child: CustomScrollView(
                key: PageStorageKey('ptilo_artist_${_id}_${tab.name}'),
                restorationId: 'artist_${tab.name}_scroll',
                slivers: [
                  if (loading && (works.isNotEmpty || novels.isNotEmpty))
                    const SliverToBoxAdapter(
                      child: M3EProgressIndicator.linear(),
                    ),
                  SliverToBoxAdapter(
                    child: _PtiloArtistHeroBanner(
                      key: ValueKey('ptilo_artist_hero_$_artistId'),
                      controller: c,
                      artistId: _artistId,
                      displayName: widget.workspace.displayTitle,
                      profile: _profile,
                      avatarUrl: widget.workspace.avatarUrl ?? '',
                      followed: c.followedArtistIds.contains(_artistId),
                      followBusy: _followBusy,
                      isExternal: external != null,
                      identity: c.artistIdentity(_artistId),
                      resolvedPixivUserId: external != null
                          ? c.resolvedPixivUserIdForArtist(_artistId)
                          : null,
                      onOpenPixiv: external != null
                          ? () => c.openPixivForExternalArtist(
                              _artistId,
                              displayName: widget.workspace.displayTitle,
                            )
                          : null,
                      fallbackArtworkUrl: widget.illustrations.isNotEmpty
                          ? widget.illustrations.first.cardThumbnailUrl
                          : (rawWorks.isNotEmpty
                                ? rawWorks.first.cardThumbnailUrl
                                : null),
                      onToggleFollow: (_profile == null && external == null)
                          ? null
                          : _toggleFollow,
                      onOpenInfoTab: tab != _ArtistWorkspaceTab.info
                          ? () => _selectTab(_ArtistWorkspaceTab.info)
                          : null,
                    ),
                  ),
                  if (PtiloReactionScope.maybeOf(context) != null)
                    SliverPadding(
                      padding: const EdgeInsets.fromLTRB(12, 4, 12, 6),
                      sliver: SliverToBoxAdapter(
                        child: PtiloReactionInlineRow.artist(
                          key: ValueKey('ptilo_artist_reaction_row_$_artistId'),
                          artistId: _artistId,
                          identity: c.artistIdentity(_artistId),
                          trailing: PtiloArtistApplyAllReactionsButton(
                            artistId: _artistId,
                            identity: c.artistIdentity(_artistId),
                            artworks: rawWorks.isNotEmpty ? rawWorks : works,
                          ),
                        ),
                      ),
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
                          key: ValueKey('ptilo_artist_mix_toolbar_$_artistId'),
                          controller: c,
                          artistId: _artistId,
                        ),
                      ),
                    ),
                  if (canFilter &&
                      c.collectionFilterFor('artist:$_id').isActive)
                    SliverPadding(
                      padding: const EdgeInsets.fromLTRB(12, 0, 12, 8),
                      sliver: SliverToBoxAdapter(
                        child: PtiloCollectionActiveFilterChips(
                          controller: c,
                          scopeKey: 'artist:$_id',
                          totalCount: rawItems.length,
                          filteredCount: filteredItems.length,
                          onChanged: () => setState(_selected.clear),
                        ),
                      ),
                    ),
                  if (_selecting && tab.supportsSelection)
                    SliverPadding(
                      padding: const EdgeInsets.fromLTRB(12, 2, 12, 8),
                      sliver: SliverToBoxAdapter(
                        child: _selectionBar(filteredItems, selectedWorks),
                      ),
                    ),
                  if (tab == _ArtistWorkspaceTab.info &&
                      (_profile != null || external != null))
                    SliverToBoxAdapter(
                      child: _PtiloArtistWorkspaceProfile(
                        key: ValueKey(_id),
                        profile: _profile,
                        controller: c,
                        artistId: _artistId,
                        displayName: widget.workspace.displayTitle,
                        identity: c.artistIdentity(_artistId),
                        identityLoading: c.isArtistIdentityLoading(_artistId),
                        resolvedPixivUserId: external != null
                            ? c.resolvedPixivUserIdForArtist(_artistId)
                            : null,
                        onOpenPixiv: external != null
                            ? () => c.openPixivForExternalArtist(
                                _artistId,
                                displayName: widget.workspace.displayTitle,
                              )
                            : null,
                        showHeaderCard: false,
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
                  if (!useMix && artistHasMoreIllustrations)
                    SliverPadding(
                      padding: const EdgeInsets.fromLTRB(12, 16, 12, 96),
                      sliver: SliverToBoxAdapter(
                        child: Center(
                          child: basicLoading
                              ? const SizedBox(
                                  width: 24,
                                  height: 24,
                                  child: LoadingIndicatorM3E(),
                                )
                              : FilledButton.tonal(
                                  key: const ValueKey(
                                    'ptilo_artist_load_more_illustrations',
                                  ),
                                  onPressed: () =>
                                      c.loadMoreArtistIllustrations(_artistId),
                                  child: Text(t.ptilo.load_more_illustrations),
                                ),
                        ),
                      ),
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
                    if (!_selecting)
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
                            trailing: [
                              DetailMiniPill(label: '${novels.length} 篇'),
                            ],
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
                              (external == null && _profile == null))))
                    SliverToBoxAdapter(
                      child: _status(loading: loading, failed: failed),
                    ),
                  const SliverToBoxAdapter(child: SizedBox(height: 96)),
                ],
              ),
            ),
          ),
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

  Widget _dock(
    BuildContext context, {
    required bool loading,
    bool hosted = false,
  }) {
    final c = _controller;
    final labels = context.t.ptilo;
    final stage = WorkspaceStageScope.maybeOf(context);
    final showFloatingAction = stage?.hostsWindowActions != true;
    // 与气泡体系统一：全部底栏动作汇入单一连续 ConnectedButtonGroup，长按即可自定义。
    return WorkspaceContextBottomBar(
      barTestTag: 'ptilo_artist_workspace_dock',
      closeTestTag: 'ptilo_artist_workspace_close',
      customizationScopeId: 'ptilo_artist_workspace_dock',
      customizationTitle: '画师底栏',
      onClose: () {
        if (c.stateStore.revision > 0) {
          c.stateStore.closeArtist().catchError((_) => c.stateStore.current);
        }
        c.bubbles.dismissWorkspace(_id);
      },
      onToggleFloating: showFloatingAction
          ? c.bubbles.toggleFloatingMode
          : null,
      hasContextActions: true,
      contextActionItems: [
        WorkspaceBottomBarAction(
          id: 'back',
          label: labels.back_one_level,
          tooltip: labels.back_one_level,
          icon: const GlyphIcon(AppGlyphs.arrowBack, size: 18),
          onPressed: c.bubbles.popOneLevel,
        ),
        if (!hosted)
          WorkspaceBottomBarAction(
            id: 'refresh',
            label: labels.refresh_artist_artworks,
            tooltip: labels.refresh_artist_artworks,
            enabled: !loading,
            icon: const GlyphIcon(AppGlyphs.refresh, size: 18),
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
    return buildPtiloArtworkBatchSelectionBar(
      context,
      controller: c,
      works: works,
      selectedIds: _selected,
      onSelectAll: () => setState(() {
        final selectedCount = selectedWorks.length;
        _selected.clear();
        if (selectedCount < works.length) {
          _selected.addAll(works.map((art) => art.id));
        }
      }),
      onDownloadOverride: (chosen) async {
        final novels = chosen.where(
          (work) => work.mediaType == PtiloMediaLens.novel,
        );
        if (chosen.isNotEmpty && novels.length == chosen.length) {
          await showPtiloNovelMergeStudioSheet(
            context,
            client: c.client,
            onDownloadsChanged: c.refreshDownloadTasks,
            items: [
              for (final work in novels)
                PtiloNovelMergeItem(
                  id: work.id,
                  title: work.title,
                  authorName: work.artistName,
                  seriesId: work.seriesId,
                  seriesTitle: work.seriesTitle,
                  totalBookmarks: work.bookmarkCount,
                  createDate: work.createDate,
                  tags: work.tags,
                ),
            ],
          );
          return;
        }
        for (final work in chosen) {
          await c.enqueueDownload(work);
        }
      },
      onExitSelection: () => setState(() {
        _selecting = false;
        _selected.clear();
      }),
    );
  }

  void _clearSelection() => setState(_selected.clear);

  void _toggleSelectionMode() {
    setState(() {
      _selecting = !_selecting;
      _selected.clear();
    });
  }

  Future<void> _toggleFollow() async {
    setState(() => _followBusy = true);
    try {
      await _controller.toggleFollowArtist(
        _artistId,
        artistName: _profile?.name.isNotEmpty == true
            ? _profile!.name
            : widget.workspace.displayTitle,
        avatarUrl: _profile?.avatarUrl ?? widget.workspace.avatarUrl,
      );
    } finally {
      if (mounted) {
        setState(() => _followBusy = false);
      }
    }
  }

  void _toggleWorkSelection(String workId) {
    setState(() {
      if (!_selected.add(workId)) _selected.remove(workId);
    });
  }
}
