part of 'ptilo_detail_and_workspace_views.dart';

extension _PtiloArtistWorkspaceHeaderExt on _PtiloArtistWorkspaceState {
  Glyph _tabGlyph(_ArtistWorkspaceTab tab) => switch (tab) {
    _ArtistWorkspaceTab.all => AppGlyphs.apps,
    _ArtistWorkspaceTab.illustrations => AppGlyphs.photos,
    _ArtistWorkspaceTab.manga => AppGlyphs.book,
    _ArtistWorkspaceTab.novels => AppGlyphs.article,
    _ArtistWorkspaceTab.bookmarks => AppGlyphs.heart,
    _ArtistWorkspaceTab.info => AppGlyphs.account,
    _ArtistWorkspaceTab.tags => AppGlyphs.sell,
    _ArtistWorkspaceTab.links => AppGlyphs.link,
    _ArtistWorkspaceTab.announcements => AppGlyphs.bell,
  };

  Widget _header(
    BuildContext context, {
    required _ArtistWorkspaceTab tab,
    required String? externalSource,
    required List<PtiloArtworkItem> works,
    required int totalCount,
    required int selectableCount,
    required List<({String name, String? translatedName, int count})> tagFacets,
  }) {
    final c = _controller;
    final labels = context.t.ptilo;
    final profile = _profile;
    final name = profile?.name.isNotEmpty == true
        ? profile!.name
        : widget.workspace.displayTitle;
    final store =
        widget.settingsStore ??
        PtiloCardSettingsScope.storeOf(context) ??
        PtiloSettingsStore(client: c.client);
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
    final layout = c.layoutModeFor(_PtiloArtistWorkspaceState._destination);
    return ListenableBuilder(
      listenable: store,
      builder: (context, _) {
        final headerConfig = loadPtiloTopBarCustomization(store)
            .resolveForPage(PtiloTopBarPageIds.artist);
        return LayoutBuilder(
          builder: (context, constraints) {
            final wide = constraints.maxWidth >= 920;
            final tabOptions = [
              for (final item in tabs)
                PtiloHeaderTabOption<_ArtistWorkspaceTab>(
                  key: ValueKey('ptilo_artist_tab_${item.name}'),
                  value: item,
                  label: _tabLabel(item, showCount: wide),
                  iconBuilder: (selected) => GlyphIcon(
                    _tabGlyph(item),
                    size: 16,
                    fill: selected ? 1.0 : 0.0,
                  ),
                ),
            ];
            final tabStrip = SingleChildScrollView(
              scrollDirection: Axis.horizontal,
              primary: false,
              child: tabs.length == 1
                  ? DetailMiniPill(label: externalSource!.toUpperCase())
                  : PtiloAdaptiveSegmentedTabs<_ArtistWorkspaceTab>(
                      options: tabOptions,
                      selected: tab,
                      onChanged: _selectTab,
                      mode: headerConfig.tabDisplayMode,
                      size: wide
                          ? ConnectedButtonSize.s
                          : ConnectedButtonSize.xs,
                      height: wide
                          ? kPtiloConnectedTabHeight
                          : kPtiloCompactConnectedTabHeight,
                    ),
            );
            final identity = Row(
              spacing: 8,
              children: [
                avatar,
                Flexible(
                  child: Tooltip(
                    message: profile == null
                        ? name
                        : '$name · UID ${profile.id}',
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
            final selectEnabled = selectableCount > 0 || _selecting;
            final followEnabled =
                (profile != null || externalSource != null) && !_followBusy;
            final activeFilter = c.collectionFilterFor('artist:$_id');
            final actionSpecs = <PtiloHeaderActionSpec>[
              if (tab.showsArtwork) ...[
                PtiloHeaderActionSpec(
                  id: 'layout',
                  key: const ValueKey('ptilo_artist_layout_btn'),
                  label: labels.artist_workspace_layout,
                  tooltip:
                      '${labels.artist_workspace_layout}: ${_layoutLabel(layout)}（长按调密度）',
                  icon: VenireAutoGlyphIcon.fromIconData(switch (layout) {
                    PtiloFeedLayoutMode.masonry => Icons.dashboard_rounded,
                    PtiloFeedLayoutMode.grid => Icons.grid_view_rounded,
                    PtiloFeedLayoutMode.stream => Icons.view_stream_rounded,
                  }, size: 17),
                  onPressed: () => c.setLayoutModeFor(
                    _PtiloArtistWorkspaceState._destination,
                    layout.nextSelectable,
                  ),
                  onLongPressAnchored: (anchorOf) =>
                      showPtiloFeedDensityPopover(
                        context: context,
                        anchorOf: anchorOf,
                        controller: c,
                        store: store,
                        destination: _PtiloArtistWorkspaceState._destination,
                      ),
                ),
              ],
              if (tab.supportsFiltering)
                PtiloHeaderActionSpec(
                  id: 'filter',
                  key: const ValueKey('ptilo_artist_collection_filter_btn'),
                  label: '筛选作品',
                  tooltip: '筛选作品与标签',
                  selected: activeFilter.isActive,
                  icon: const GlyphIcon(AppGlyphs.sliders, size: 17),
                  onPressed: () => showPtiloCollectionFilterSheet(
                    context,
                    initialFilter: activeFilter,
                    title: name,
                    totalCount: totalCount,
                    tagFacets: tagFacets,
                    onApply: (next) {
                      _clearSelection();
                      final normalizedTag = next.tag?.trim();
                      if (normalizedTag == null || normalizedTag.isEmpty) {
                        c.artistActiveTagFilter.remove(_id);
                      } else {
                        c.artistActiveTagFilter[_id] = normalizedTag;
                      }
                      c.setCollectionFilter('artist:$_id', next);
                    },
                  ),
                ),
              if (tab.showsArtwork) ...[
                if (works.isNotEmpty)
                  PtiloHeaderActionSpec(
                    id: 'quick_review',
                    key: const ValueKey('ptilo_artist_quick_review_btn'),
                    label: labels.quick_review,
                    tooltip: labels.quick_review,
                    icon: const GlyphIcon(AppGlyphs.paintbrush, size: 17),
                    onPressed: () => openPtiloScopedQuickReview(
                      context,
                      controller: c,
                      works: works,
                      title: name,
                      settingsStore: store,
                      onOpenDetail: (art) => c.openBubbleDetail(_id, art),
                      onOpenArtist: (id, artistName) {
                        if (id != _id) c.openArtistBubble(id, artistName);
                      },
                      onHandoffWorks: widget.onHandoffWorks,
                    ),
                  ),
              ],
              if (tab.supportsSelection)
                PtiloHeaderActionSpec(
                  id: 'select',
                  key: const ValueKey('ptilo_artist_select_mode_btn'),
                  label: labels.artist_workspace_select,
                  tooltip: labels.artist_workspace_select,
                  selected: _selecting,
                  enabled: selectEnabled,
                  icon: const GlyphIcon(AppGlyphs.checklist, size: 17),
                  onPressed: selectEnabled ? _toggleSelectionMode : null,
                ),
              if (widget.onHandoffWorks != null &&
                  (handoffItems.isNotEmpty || loadArtistPages != null))
                PtiloHeaderActionSpec(
                  id: 'handoff_rossi',
                  key: const ValueKey('ptilo_artist_handoff_rossi'),
                  label: labels.reader_handoff_artist,
                  tooltip: labels.reader_handoff_artist,
                  icon: const GlyphIcon(AppGlyphs.book, size: 17),
                  onPressed: () => widget.onHandoffWorks!(
                    PtiloReaderWorks(
                      title: name,
                      items: handoffItems,
                      cursor: 'illust:',
                      loadPage: loadArtistPages,
                    ),
                  ),
                ),
              if (externalSource == null)
                PtiloHeaderActionSpec(
                  id: 'scoped_search',
                  key: const ValueKey('ptilo_artist_scoped_search_btn'),
                  label: labels.artist_workspace_search,
                  tooltip: labels.artist_workspace_search,
                  icon: const GlyphIcon(AppGlyphs.search, size: 17),
                  onPressed: () => _openSearch(artistName: name),
                ),
              PtiloHeaderActionSpec(
                id: 'open_in_browser',
                key: const ValueKey('ptilo_artist_open_browser_btn'),
                label: '在浏览器打开原站',
                tooltip: '在浏览器打开原站',
                icon: VenireAutoGlyphIcon.fromIconData(
                  Icons.open_in_new_rounded,
                  size: 17,
                ),
                defaultPlacement: PtiloHeaderItemPlacement.overflow,
                onPressed: () => c.openArtistInBrowser(_artistId),
              ),
              PtiloHeaderActionSpec(
                id: 'related',
                key: const ValueKey('ptilo_artist_related_btn'),
                label: labels.artist_related_title,
                tooltip: labels.artist_related_title,
                icon: const GlyphIcon(AppGlyphs.account, fill: 1.0, size: 17),
                defaultPlacement: PtiloHeaderItemPlacement.overflow,
                onPressed: () => showPtiloRelatedArtistsSheet(
                  context,
                  controller: c,
                  artistId: _artistId,
                  artistName: name,
                ),
              ),
              PtiloHeaderActionSpec(
                id: 'follow',
                key: const ValueKey('ptilo_artist_follow_btn'),
                label: followed
                    ? labels.artist_workspace_unfollow
                    : labels.artist_workspace_follow,
                tooltip: followed
                    ? labels.artist_workspace_unfollow
                    : labels.artist_workspace_follow,
                selected: followed,
                enabled: followEnabled,
                icon: VenireAutoGlyphIcon.fromIconData(
                  followed
                      ? Icons.person_remove_rounded
                      : Icons.person_add_rounded,
                  size: 17,
                ),
                onPressed: followEnabled ? _toggleFollow : null,
              ),
            ];
            void openCustomizer() {
              PtiloTopBarContextRegistry.openCustomizer<_ArtistWorkspaceTab>(
                context,
                settingsStore: store,
                pageId: PtiloTopBarPageIds.artist,
                topBarSpecs: const [],
                pageActionSpecs: actionSpecs,
                tabs: tabOptions,
                showBrandBarPreview: false,
                supportsMergeRows: true,
              );
            }

            final Widget actions = actionSpecs.isEmpty
                ? const SizedBox.shrink()
                : PtiloCustomizableActionGroup(
                    key: const ValueKey('ptilo_artist_action_group'),
                    specs: actionSpecs,
                    rules: headerConfig.pageActions,
                    onOpenCustomize: openCustomizer,
                    size: ConnectedButtonSize.xs,
                    height: kPtiloCompactConnectedTabHeight,
                    autoOverflow: headerConfig.pageActions.isEmpty,
                  );

            final Widget headerBody = wide
                ? (headerConfig.mergeHeaderRows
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
                          spacing: 6,
                          children: [
                            Row(
                              spacing: 10,
                              children: [
                                Expanded(child: identity),
                                actions,
                              ],
                            ),
                            tabStrip,
                          ],
                        ))
                : (headerConfig.mergeHeaderRows
                      ? Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          spacing: 6,
                          children: [
                            identity,
                            Row(
                              spacing: 6,
                              children: [
                                Flexible(
                                  flex: 0,
                                  child: ConstrainedBox(
                                    constraints: BoxConstraints(
                                      maxWidth: constraints.maxWidth * 0.56,
                                    ),
                                    child: tabStrip,
                                  ),
                                ),
                                Expanded(
                                  child: Align(
                                    alignment: AlignmentDirectional.centerEnd,
                                    child: SingleChildScrollView(
                                      scrollDirection: Axis.horizontal,
                                      primary: false,
                                      child: actions,
                                    ),
                                  ),
                                ),
                              ],
                            ),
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
                        ));

            return GestureDetector(
              behavior: HitTestBehavior.translucent,
              onLongPress: openCustomizer,
              onSecondaryTap: openCustomizer,
              child: Padding(
                padding: const EdgeInsets.fromLTRB(12, 8, 12, 5),
                child: headerBody,
              ),
            );
          },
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
}
