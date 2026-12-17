part of 'ptilo_search_view.dart';

mixin _SearchInteraction on State<PtiloSearchView> {
  late final TextEditingController _queryController;
  late final PtiloFeedNavigationCoordinator _feedNav;
  List<PtiloArtworkItem> _latestSearchResults = const [];

  bool _isLocalTab = false;
  bool _showSearchResults = false;
  bool _isEditingBoard = false;
  int _searchMode = 0; // 0: 插画, 1: 画师, 2: 小说
  int _booruFeedMode = 0; // 0: 最新, 1: 今日热门, 2: 本周热门, 3: 本月热门
  PtiloSearchType _searchType = PtiloSearchType.smart;
  bool _booruChipMode = true;
  List<String> _committedBooruChips = const [];
  String _lastSyncedSourceId = '';

  bool get _isBooruSource =>
      isBooruTagSearchSource(widget.controller.activeSearchSourceId);

  bool get _isBooruChipActive =>
      _isBooruSource && _searchType.supportsTagChips && _booruChipMode;

  void _syncBooruSourceTransition() {
    final sourceId = widget.controller.activeSearchSourceId;
    if (_lastSyncedSourceId == sourceId) return;
    final wasBooru = isBooruTagSearchSource(_lastSyncedSourceId);
    final nowBooru = isBooruTagSearchSource(sourceId);
    _lastSyncedSourceId = sourceId;
    if (nowBooru && _booruChipMode) {
      _committedBooruChips = chipsFromSearchQuery(
        widget.controller.searchQuery,
      );
      _queryController.clear();
    } else if (wasBooru && !nowBooru) {
      final combined = composeBooruSearchQuery(
        _committedBooruChips,
        draft: _queryController.text,
        chipMode: _booruChipMode,
      );
      _committedBooruChips = const [];
      final targetText = combined.isNotEmpty
          ? combined
          : widget.controller.searchQuery;
      _queryController.value = TextEditingValue(
        text: targetText,
        selection: TextSelection.collapsed(offset: targetText.length),
      );
    }
  }

  void _toggleBooruChipMode() {
    if (!_isBooruSource) return;
    widget.controller.clearAutocomplete();
    setState(() {
      if (_booruChipMode) {
        final combined = composeBooruSearchQuery(
          _committedBooruChips,
          draft: _queryController.text,
          chipMode: true,
        );
        _booruChipMode = false;
        _committedBooruChips = const [];
        _queryController.value = TextEditingValue(
          text: combined,
          selection: TextSelection.collapsed(offset: combined.length),
        );
        widget.controller.setSearchDraft(combined);
      } else {
        final parsed = chipsFromSearchQuery(_queryController.text);
        _booruChipMode = true;
        _committedBooruChips = parsed;
        _queryController.clear();
        widget.controller.setSearchDraft(parsed.join(' '));
      }
    });
  }

  String _searchStreamKey(PtiloWorkspaceController c) {
    final normalized = c.searchQuery.trim().toLowerCase();
    final filterHash = c.collectionFilterFor('search').hashCode;
    return 'search:$_searchMode:$normalized:$filterHash';
  }

  @override
  void initState() {
    super.initState();
    _isLocalTab = widget.initialLocalTab;
    _searchMode = widget.controller.searchMode;
    _lastSyncedSourceId = widget.controller.activeSearchSourceId;
    if (_isBooruSource && _booruChipMode) {
      _committedBooruChips = chipsFromSearchQuery(
        widget.controller.searchQuery,
      );
      _queryController = TextEditingController();
    } else {
      _queryController = TextEditingController(
        text: widget.controller.searchQuery,
      );
    }
    _showSearchResults = widget.controller.searchQuery.trim().isNotEmpty;
    _feedNav = PtiloFeedNavigationCoordinator(
      workspaceController: widget.controller,
      streamKey: _searchStreamKey(widget.controller),
      settingsStore: widget.settingsStore,
      itemsProvider: () => _latestSearchResults,
      onRequestMore: () async {
        final before = widget.controller.searchResultArtworks.length;
        await widget.controller.executeRemoteSearch(
          refresh: false,
          mode: _searchMode,
        );
        return widget.controller.searchResultArtworks.length > before;
      },
    );
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    _feedNav.syncTickerActive(context);
  }

  @override
  void didUpdateWidget(covariant PtiloSearchView oldWidget) {
    super.didUpdateWidget(oldWidget);
    _syncBooruSourceTransition();
    // 输入法组合态（拼音未上屏）期间不回写，否则会清掉 composing 区间与光标。
    final current = _queryController.value;
    final external = widget.controller.searchQuery;
    if (current.composing.isValid) return;
    if (_isBooruChipActive) {
      final activeComposed = composeBooruSearchQuery(
        _committedBooruChips,
        draft: current.text,
        chipMode: true,
      );
      if (external.isNotEmpty && external != activeComposed) {
        _committedBooruChips = chipsFromSearchQuery(external);
        _queryController.clear();
        _showSearchResults = true;
      }
      return;
    }
    if (external != current.text && external.isNotEmpty) {
      _queryController.value = TextEditingValue(
        text: external,
        selection: TextSelection.collapsed(offset: external.length),
      );
      _showSearchResults = true;
    }
  }

  @override
  void dispose() {
    _feedNav.dispose();
    _queryController.dispose();
    super.dispose();
  }

  int _activeFilterCount(PtiloWorkspaceController c) =>
      c.activeSearchFilterCount;

  void _selectSearchMode(int nextMode) {
    if (_searchMode == nextMode) return;
    setState(() => _searchMode = nextMode);
    widget.controller.searchMode = nextMode;
    widget.controller.clearAutocomplete();
    if (_showSearchResults && widget.controller.searchQuery.trim().isNotEmpty) {
      widget.controller.executeRemoteSearch(refresh: true, mode: nextMode);
    }
  }

  void _openSmartTarget(PtiloSearchSmartRouteKind kind, String id) {
    final c = widget.controller;
    switch (kind) {
      case PtiloSearchSmartRouteKind.artist:
        if (widget.onOpenArtist != null) {
          widget.onOpenArtist!('artist:$id', 'UID $id');
        } else {
          c.openArtistBubble('artist:$id', 'UID $id');
        }
      case PtiloSearchSmartRouteKind.artwork:
        final existing = c.knownArtworksPool
            .cast<PtiloArtworkItem?>()
            .firstWhere((a) => a?.id == id, orElse: () => null);
        widget.onOpenDetail(
          existing ??
              PtiloArtworkItem(
                id: id,
                title: 'Pixiv #$id',
                translatedTitle: 'Pixiv #$id',
                artistId: '0',
                artistName: 'Pixiv',
                translatedArtistName: 'Pixiv',
                artistStatus: const ArtistStatusSnapshot(
                  state: ArtistRelationshipState.neutral,
                ),
                width: 0,
                height: 0,
                pageCount: 1,
                bookmarkCount: 0,
                tags: const [],
                topColor: const Color(0xFF3A4A3A),
                bottomColor: const Color(0xFF1F2B20),
              ),
        );
      case PtiloSearchSmartRouteKind.novel:
        c.workspace.openNovelBubble(ptiloNovelPlaceholderArtwork(id));
      case PtiloSearchSmartRouteKind.novelSeries:
        showPtiloNovelSeriesWorkspaceSheet(
          context,
          controller: c.workspace,
          seriesTitle: 'Series #$id',
          seriesId: id,
        );
      case PtiloSearchSmartRouteKind.pixivision:
        _searchWithTerm('pixivision:$id');
      case PtiloSearchSmartRouteKind.tag:
        _searchWithTerm(id);
      case PtiloSearchSmartRouteKind.externalUrl:
        _openWebMediaBrowser(id);
    }
  }

  void _openWebMediaBrowser(String rawUrl) {
    final uri = Uri.tryParse(rawUrl.trim());
    if (uri == null ||
        (uri.scheme != 'http' && uri.scheme != 'https') ||
        uri.host.isEmpty ||
        uri.userInfo.isNotEmpty) {
      VenireToast.show(
        context,
        context.t.ptilo.web_media_invalid_page_url,
        tone: VenireTone.warning,
      );
      return;
    }
    openPtiloBrowserBubble(
      context,
      widget.controller.workspace.bubbles,
      initialUrl: uri,
      launcher: widget.webMediaBrowserLauncher,
    );
  }

  Future<void> _submitSearch(String raw) async {
    final q = raw.trim();
    if (_searchType == PtiloSearchType.illustId) {
      final digits = RegExp(r'(\d+)').firstMatch(q)?.group(1);
      if (digits != null) {
        _openSmartTarget(PtiloSearchSmartRouteKind.artwork, digits);
        return;
      }
    } else if (_searchType == PtiloSearchType.artistId) {
      final digits = RegExp(r'(\d+)').firstMatch(q)?.group(1);
      if (digits != null) {
        _openSmartTarget(PtiloSearchSmartRouteKind.artist, digits);
        return;
      }
    } else if (_searchType == PtiloSearchType.novelId) {
      final digits = RegExp(r'(\d+)').firstMatch(q)?.group(1);
      if (digits != null) {
        _openSmartTarget(PtiloSearchSmartRouteKind.novel, digits);
        return;
      }
    } else if (_searchType == PtiloSearchType.smart ||
        _searchType == PtiloSearchType.urlJump) {
      PtiloSearchSmartRoute? route;
      final rustRoute = await widget.controller.client.parseSmartSearchRoute(q);
      if (rustRoute != null && rustRoute.id.isNotEmpty) {
        final kind = switch (rustRoute.kind) {
          'artwork' => PtiloSearchSmartRouteKind.artwork,
          'artist' => PtiloSearchSmartRouteKind.artist,
          'novel' => PtiloSearchSmartRouteKind.novel,
          'novel_series' => PtiloSearchSmartRouteKind.novelSeries,
          'pixivision' => PtiloSearchSmartRouteKind.pixivision,
          'tag' => PtiloSearchSmartRouteKind.tag,
          'external_url' => PtiloSearchSmartRouteKind.externalUrl,
          _ => null,
        };
        if (kind != null) {
          route = PtiloSearchSmartRoute(kind: kind, id: rustRoute.id);
        }
      }
      route ??= PtiloSearchSmartRoute.parse(q);
      if (route != null) {
        if (!mounted) return;
        _openSmartTarget(route.kind, route.id);
        return;
      }
    }

    if (!mounted) return;
    String effectiveQuery;
    if (_isBooruChipActive) {
      if (q.isNotEmpty) {
        final parsed = parseBooruSingleTagInput(q);
        final next = List<String>.of(_committedBooruChips);
        for (final t in parsed) {
          if (!next.contains(t)) next.add(t);
        }
        _committedBooruChips = next;
        _queryController.clear();
      }
      effectiveQuery = _committedBooruChips.join(' ');
    } else {
      final normalizedQuery = q.replaceFirst(RegExp(r'^#+'), '').trim();
      effectiveQuery = normalizedQuery.isEmpty ? q : normalizedQuery;
    }
    widget.controller.clearAutocomplete();
    widget.controller.setSearchQuery(effectiveQuery, triggerExternal: false);
    widget.controller.executeRemoteSearch(refresh: true, mode: _searchMode);
    setState(() {
      _isLocalTab = false;
      _showSearchResults = true;
    });
  }

  void _searchWithTerm(String term) {
    final clean = term.trim().replaceFirst(RegExp(r'^#+'), '').trim();
    final effective = clean.isEmpty ? term.trim() : clean;
    if (_isBooruChipActive) {
      _committedBooruChips = chipsFromSearchQuery(effective);
      _queryController.clear();
      widget.controller.setSearchDraft(effective);
      _submitSearch('');
      return;
    }
    _queryController.value = TextEditingValue(
      text: effective,
      selection: TextSelection.collapsed(offset: effective.length),
    );
    widget.controller.setSearchDraft(effective);
    _submitSearch(effective);
  }

  void _selectAutocompleteTag(String tag) {
    final raw = _queryController.text;
    final trimmed = raw.trim();
    final cleanTag = tag.trim().replaceFirst(RegExp(r'^#+'), '').trim();
    final effectiveTag = cleanTag.isEmpty ? tag.trim() : cleanTag;
    if (_isBooruChipActive) {
      _committedBooruChips = commitBooruAutocompleteToChips(
        committedChips: _committedBooruChips,
        currentDraft: raw,
        selectedTag: effectiveTag,
      );
      _queryController.clear();
      final nextQuery = _committedBooruChips.join(' ');
      widget.controller.setSearchDraft(nextQuery);
      widget.controller.clearAutocomplete();
      _submitSearch('');
      return;
    }
    final String nextQuery;
    if (_isBooruSource) {
      nextQuery = replaceBooruAutocompleteInRawQuery(raw, effectiveTag);
    } else {
      final hasMultipleTokens =
          trimmed.isNotEmpty &&
          RegExp(r'\s').hasMatch(trimmed) &&
          !RegExp(r'\s$').hasMatch(raw);
      nextQuery = hasMultipleTokens
          ? '${trimmed.replaceFirst(RegExp(r'\S+$'), '').trimRight()} $effectiveTag'
                .trim()
          : effectiveTag;
    }
    _queryController.value = TextEditingValue(
      text: nextQuery,
      selection: TextSelection.collapsed(offset: nextQuery.length),
    );
    widget.controller.setSearchDraft(nextQuery);
    widget.controller.clearAutocomplete();
    _submitSearch(nextQuery);
  }

  void _openFilterSheet(BuildContext context, PtiloWorkspaceController c) {
    final store = widget.settingsStore ?? PtiloSettingsStore(client: c.client);
    String? autoNotice;
    showPtiloSearchFilterSheet(
      context,
      store,
      query: _queryController.text.trim().isNotEmpty
          ? _queryController.text.trim()
          : c.searchQuery,
      isPremium: c.resolvedActiveAccountProfile.isPremium,
      onAutoSwitchNotice: (code) => autoNotice = code,
      onApply: () {
        final rawSort = store.stringValue('search.sort', c.searchSort);
        final mappedSort = toSearchApiSort(rawSort);
        final aiMode = store.stringValue('search.aiMode', 'ALL');
        final r18Mode = store.stringValue('search.r18Mode', 'ALL');
        final workType = store.stringValue('search.workType', 'illust_ugoira');
        final minBmRaw = store.stringValue('search.minBookmarks', 'none');
        final rawStartDate = store.stringValue('search.startDate', '').trim();
        final rawEndDate = store.stringValue('search.endDate', '').trim();
        var timeRange = store.stringValue('search.timeRange', 'all');
        if (timeRange == 'custom' &&
            rawStartDate.isEmpty &&
            rawEndDate.isEmpty) {
          timeRange = 'all';
        }
        final mediaLens = switch (workType) {
          'illust' => PtiloMediaLens.illust,
          'ugoira' => PtiloMediaLens.ugoira,
          'manga' => PtiloMediaLens.manga,
          _ => PtiloMediaLens.all,
        };
        c.searchSort = mappedSort;
        c.searchUsersThreshold = store.stringValue(
          'search.usersThreshold',
          'none',
        );
        c.searchMinBookmarks = int.tryParse(minBmRaw);
        c.searchTimeRange = timeRange;
        c.searchStartDate = rawStartDate.isEmpty ? null : rawStartDate;
        c.searchEndDate = rawEndDate.isEmpty ? null : rawEndDate;
        c.searchRatioPattern = store.stringValue('search.aspect', 'all');
        c.searchResolutionBucket = store.stringValue(
          'search.resolution',
          'all',
        );
        c.searchHideAi = aiMode == 'EXCLUDE_AI';
        c.searchHideR18 = r18Mode == 'SAFE';
        c.searchHideBookmarked = store.boolValue(
          'search.hideBookmarked',
          false,
        );
        c.searchApplyMutes = store.boolValue('search.applyMutes', true);
        c.searchMediaType = mediaLens;
        c.setPendingSearchNotice(autoNotice);
        _submitSearch(_queryController.text);
      },
    );
  }

  void _clearSearchFilterDimension(String dimKey) {
    widget.controller.clearSearchFilterDimension(dimKey);
    final store = widget.settingsStore;
    if (store == null) return;
    switch (dimKey) {
      case 'sort':
        store.setValue('search.sort', 'popular_desc');
      case 'users':
        store.setValue('search.usersThreshold', 'none');
      case 'bookmarks':
        store.setValue('search.minBookmarks', 'none');
        store.setValue('search.maxBookmarks', 'none');
      case 'time':
        store.setValue('search.timeRange', 'all');
        store.setValue('search.startDate', '');
        store.setValue('search.endDate', '');
      case 'ratio':
        store.setValue('search.aspect', 'all');
      case 'resolution':
        store.setValue('search.resolution', 'all');
      case 'ai':
        store.setValue('search.aiMode', 'ALL');
      case 'r18':
        store.setValue('search.r18Mode', 'ALL');
      case 'bookmarked':
        store.setValue('search.hideBookmarked', false);
    }
  }

  void _openVisibilityDialog(BuildContext context, PtiloWorkspaceController c) {
    final store = widget.settingsStore ?? PtiloSettingsStore(client: c.client);
    showSearchProviderVisibilityDialog(context, store, [
      'pixiv',
      'all_prisma',
      for (final s in c.inheritedExternalSources) s.descriptor.id,
    ]);
  }

  void _openLayoutDensityPopover(
    BuildContext context,
    Rect? Function() anchorOf,
  ) {
    final store =
        widget.settingsStore ??
        PtiloCardSettingsScope.storeOf(context) ??
        PtiloSettingsStore(client: widget.controller.client);
    showPtiloFeedDensityPopover(
      context: context,
      anchorOf: anchorOf,
      controller: widget.controller,
      store: store,
      destination: 'search',
    );
  }

  void _cycleSearchLayout(PtiloWorkspaceController c) {
    c.workspace.setLayoutModeFor(
      'search',
      c.workspace.layoutModeFor('search').nextSelectable,
    );
  }

  String _pinnedSearchWorkspaceId(PtiloWorkspaceController c) {
    final q = _queryController.text.trim().isNotEmpty
        ? _queryController.text.trim()
        : c.searchQuery.trim();
    return 'search_pin:${c.activeSearchSourceId}:$_searchMode:$q';
  }

  void _saveCurrentSearchToBubble(
    BuildContext context,
    PtiloWorkspaceController c,
    int activeResultCount,
  ) {
    final q = _queryController.text.trim().isNotEmpty
        ? _queryController.text.trim()
        : c.searchQuery.trim();
    final label = q.isNotEmpty ? q : c.activeSearchSourceId;
    final workspaceId = _pinnedSearchWorkspaceId(c);
    final alreadyPinned = c.bubbles.workspaces.any(
      (w) => w.workspaceId == workspaceId,
    );
    final thumb = c.activeSearchSourceId != 'pixiv'
        ? c.activeExternalWorks.firstOrNull == null
              ? null
              : c
                    .externalWorkToArtworkItem(c.activeExternalWorks.first)
                    .cardThumbnailUrl
        : _searchMode == 2
        ? c.searchResultNovels.firstOrNull?.previewUrl
        : c.searchResultArtworks.firstOrNull?.cardThumbnailUrl;
    c.bubbles.openCustomWorkspace(
      workspaceId: workspaceId,
      displayTitle: label,
      kind: WorkspaceBubbleKind.custom,
      customKind: 'search_query',
      avatarUrl: thumb,
      itemCount: activeResultCount,
      pinnedAsBubble: true,
      focus: false,
      preferredWindowMode: WorkspaceWindowMode.floating,
      metadata: {
        'query': q,
        'sourceId': c.activeSearchSourceId,
        'mode': '$_searchMode',
      },
    );
    VenireToast.show(
      context,
      alreadyPinned ? '已更新气泡：$label' : '已保存到气泡栏：$label',
      tone: VenireTone.success,
    );
  }
}
