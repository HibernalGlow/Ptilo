part of 'ptilo_detail_and_workspace_views.dart';

extension _PtiloArtistWorkspaceHeaderExt on _PtiloArtistWorkspaceState {
  Widget _header(
    BuildContext context, {
    required _ArtistWorkspaceTab tab,
    required String? externalSource,
    required List<PtiloArtworkItem> works,
    required int selectableCount,
    required int totalCount,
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
    final layout = c.layoutModeFor(_PtiloArtistWorkspaceState._destination);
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
        final selectEnabled = selectableCount > 0 || _selecting;
        final followEnabled = profile != null && !_followBusy;
        final actionItems = <ConnectedButtonItem>[
          if (tab.showsArtwork) ...[
            ConnectedButtonItem(
              key: const ValueKey('ptilo_artist_layout_btn'),
              tooltip:
                  '${labels.artist_workspace_layout}: ${_layoutLabel(layout)}',
              icon: VenireAutoGlyphIcon.fromIconData(switch (layout) {
                PtiloFeedLayoutMode.masonry => Icons.dashboard_rounded,
                PtiloFeedLayoutMode.grid => Icons.grid_view_rounded,
                PtiloFeedLayoutMode.stream => Icons.view_stream_rounded,
              }),
              onPressed: () => c.setLayoutModeFor(
                _PtiloArtistWorkspaceState._destination,
                layout.next,
              ),
            ),
            ConnectedButtonItem(
              key: _densityBtnKey,
              tooltip: '形态与密度自定义',
              icon: const GlyphIcon(AppGlyphs.sliders),
              onPressed: _openDensityPopover,
            ),
          ],
          if (tab.supportsFiltering)
            ConnectedButtonItem(
              key: const ValueKey('ptilo_artist_collection_filter_btn'),
              tooltip: '筛选作品',
              selected: c.collectionFilterFor('artist:$_id').isActive,
              icon: const GlyphIcon(AppGlyphs.sliders),
              onPressed: () => showPtiloCollectionFilterSheet(
                context,
                initialFilter: c.collectionFilterFor('artist:$_id'),
                title: name,
                totalCount: totalCount,
                onApply: (next) {
                  _clearSelection();
                  c.setCollectionFilter('artist:$_id', next);
                },
              ),
            ),
          if (tab.showsArtwork && works.isNotEmpty)
            ConnectedButtonItem(
              key: const ValueKey('ptilo_artist_quick_review_btn'),
              tooltip: labels.quick_review,
              icon: const GlyphIcon(AppGlyphs.paintbrush),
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
          if (tab.supportsSelection)
            ConnectedButtonItem(
              key: const ValueKey('ptilo_artist_select_mode_btn'),
              tooltip: labels.artist_workspace_select,
              selected: _selecting,
              enabled: selectEnabled,
              icon: const GlyphIcon(AppGlyphs.checklist),
              onPressed: selectEnabled ? _toggleSelectionMode : null,
            ),
          if (widget.onHandoffWorks != null &&
              (handoffItems.isNotEmpty || loadArtistPages != null))
            ConnectedButtonItem(
              key: const ValueKey('ptilo_artist_handoff_rossi'),
              tooltip: labels.reader_handoff_artist,
              icon: const GlyphIcon(AppGlyphs.book),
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
              icon: const GlyphIcon(AppGlyphs.search),
              onPressed: () => _openSearch(artistName: name),
            ),
            ConnectedButtonItem(
              key: const ValueKey('ptilo_artist_related_btn'),
              tooltip: labels.artist_related_title,
              icon: const GlyphIcon(AppGlyphs.account, fill: 1.0),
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
              icon: VenireAutoGlyphIcon.fromIconData(
                followed
                    ? Icons.person_remove_rounded
                    : Icons.person_add_rounded,
              ),
              onPressed: followEnabled ? _toggleFollow : null,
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
}
