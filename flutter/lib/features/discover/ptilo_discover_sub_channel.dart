part of 'ptilo_discover_view.dart';

extension _PtiloDiscoverSubChannel on _PtiloDiscoverViewState {
  Widget _buildSubChannelView(
    BuildContext context,
    PtiloDiscoverChannel channel,
  ) {
    final store = widget.settingsStore;
    if (store == null) return _buildSubChannelContent(context, channel);
    return ListenableBuilder(
      listenable: store,
      builder: (context, _) => _buildSubChannelContent(context, channel),
    );
  }

  Widget _buildSubChannelContent(
    BuildContext context,
    PtiloDiscoverChannel channel,
  ) {
    return LayoutBuilder(
      builder: (context, constraints) {
        final availableWidth =
            constraints.hasBoundedWidth &&
                constraints.maxWidth.isFinite &&
                constraints.maxWidth > 0
            ? constraints.maxWidth
            : MediaQuery.sizeOf(context).width;
        return _buildSubChannelContentForWidth(
          context,
          channel,
          availableWidth,
        );
      },
    );
  }

  Widget _buildSubChannelContentForWidth(
    BuildContext context,
    PtiloDiscoverChannel channel,
    double availableWidth,
  ) {
    final c = widget.controller;
    final scheme = Theme.of(context).colorScheme;
    final isManualOverride = VenireViewportScope.isManualOverrideOf(context);
    final isCompact = isManualOverride
        ? VenireViewportScope.isCompactOf(context)
        : availableWidth < 600;
    final isMedium = !isCompact && availableWidth < 1024;
    final horizontalPad = isCompact ? 14.0 : (isMedium ? 16.0 : 20.0);
    final subScopeKey = 'discover_ch:${channel.name}';
    final rawItems = switch (channel) {
      PtiloDiscoverChannel.recommend => c.visibleFeedArtworks,
      PtiloDiscoverChannel.ranking =>
        c.rankingItems.isNotEmpty
            ? c.rankingItems
            : (_rankingPeriod == PtiloDiscoverRankingPeriod.month
                  ? c.activeMonthlyShelfList
                  : c.activeHotShelfList),
      PtiloDiscoverChannel.following =>
        c.activeFollowingList.isNotEmpty
            ? c.activeFollowingList
            : c.visibleFeedArtworks,
      PtiloDiscoverChannel.latest =>
        c.discoverNewItems.isNotEmpty
            ? c.discoverNewItems
            : c.visibleFeedArtworks,
    };
    final items = c.filterCollectionWithUnified(
      scope: 'discover_${channel.name}',
      scopeKey: subScopeKey,
      items: rawItems,
    );
    _subChannelItems = items;
    Future<bool> loadSubMore() async {
      final before = rawItems.length;
      switch (channel) {
        case PtiloDiscoverChannel.ranking:
          await c.loadRankingFeed(_rankingPeriod.dimension);
        case PtiloDiscoverChannel.recommend:
          await c.loadRecommendFeed();
        case PtiloDiscoverChannel.following:
          await c.loadFollowingFeed();
        case PtiloDiscoverChannel.latest:
          await c.hydrateFromBackend();
      }
      return switch (channel) {
            PtiloDiscoverChannel.ranking => c.rankingItems.length,
            PtiloDiscoverChannel.recommend => c.visibleFeedArtworks.length,
            PtiloDiscoverChannel.following => c.activeFollowingList.length,
            PtiloDiscoverChannel.latest => c.discoverNewItems.length,
          } >
          before;
    }

    _subFeedNav.sync(
      streamKey: _subChannelStreamKey(channel),
      itemsProvider: () => _subChannelItems,
      onRequestMore: loadSubMore,
    );

    return _subFeedNav.wrapWithPagerScope(
      CustomScrollView(
        controller: _subFeedNav.scrollController,
        key: const ValueKey('ptilo_discover_subchannel_page'),
        restorationId: 'channel_${channel.name}_scroll',
      slivers: [
        SliverPadding(
          padding: EdgeInsets.fromLTRB(
            horizontalPad,
            isCompact ? 10 : kPtiloDesktopHeaderInset,
            horizontalPad,
            12,
          ),
          sliver: SliverToBoxAdapter(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                if (isCompact) ...[
                  PtiloTopBarPageHost<void>(
                    pageId: PtiloTopBarPageIds.discover,
                    settingsStore: widget.settingsStore,
                    showBrandBar: true,
                    showControlRow: false,
                    brandTitle: PtiloTab.discover.label,
                    brandLeading: _buildDiscoverTitleRow(context),
                    sectionHeaderTitle: PtiloTab.discover.label,
                    supportsMergeRows: false,
                    topBarBubble: widget.topBarBubble,
                    onSync: widget.onSync ?? c.triggerCloudSync,
                    onOpenSettings: widget.onOpenSettings,
                    onOpenSearch: widget.onOpenSearch,
                    onSubmitSearch: widget.onOpenTagSearch,
                    onOpenQuickReview: widget.onOpenQuickReview,
                    onRefresh: c.hydrateFromBackend,
                  ),
                  const SizedBox(height: 10),
                ],
                LayoutBuilder(
                  builder: (context, constraints) {
                    final channelTabs = SingleChildScrollView(
                      scrollDirection: Axis.horizontal,
                      child: Row(
                        children: [
                          IconButton.filledTonal(
                            key: const ValueKey(
                              'ptilo_discover_subchannel_back',
                            ),
                            style: IconButton.styleFrom(
                              fixedSize: const Size.square(
                                kPtiloConnectedTabHeight,
                              ),
                              padding: EdgeInsets.zero,
                            ),
                            onPressed: () =>
                                _setDiscoverState(() => _subChannel = null),
                            icon: const GlyphIcon(
                              AppGlyphs.arrowBack,
                              size: 20,
                            ),
                          ),
                          const SizedBox(width: 8),
                          ConnectedButtonGroup.singleSelect<
                            PtiloDiscoverChannel
                          >(
                            key: const ValueKey('ptilo_discover_channel_tabs'),
                            size: ConnectedButtonSize.s,
                            height: kPtiloConnectedTabHeight,
                            selected: channel,
                            options: [
                              for (final ch in PtiloDiscoverChannel.values)
                                ConnectedButtonOption(
                                  value: ch,
                                  icon: GlyphIcon(
                                    switch (ch) {
                                      PtiloDiscoverChannel.recommend =>
                                        AppGlyphs.sparkle,
                                      PtiloDiscoverChannel.ranking =>
                                        AppGlyphs.leaderboard,
                                      PtiloDiscoverChannel.following =>
                                        AppGlyphs.dynamicFeed,
                                      PtiloDiscoverChannel.latest =>
                                        AppGlyphs.clock,
                                    },
                                    fill: channel == ch ? 1.0 : 0.0,
                                    size: 16,
                                  ),
                                  label: Text(ch.label),
                                ),
                            ],
                            onChanged: (next) {
                              _setDiscoverState(() => _subChannel = next);
                              if (next == PtiloDiscoverChannel.ranking) {
                                c.setActiveRanking(_rankingPeriod.dimension);
                              }
                            },
                          ),
                        ],
                      ),
                    );

                    final trailingItems = [
                      ConnectedButtonGroup.singleSelect<PtiloMediaLens>(
                        key: const ValueKey('ptilo_discover_media_lens_group'),
                        size: ConnectedButtonSize.s,
                        height: kPtiloConnectedTabHeight,
                        selected: switch (c.mediaLens) {
                          PtiloMediaLens.all => PtiloMediaLens.all,
                          PtiloMediaLens.novel => PtiloMediaLens.novel,
                          _ => PtiloMediaLens.illust,
                        },
                        options: [
                          ConnectedButtonOption(
                            value: PtiloMediaLens.all,
                            icon: const GlyphIcon(AppGlyphs.apps, size: 16),
                            label: Text(t.ptilo.all),
                          ),
                          ConnectedButtonOption(
                            value: PtiloMediaLens.illust,
                            icon: const GlyphIcon(
                              AppGlyphs.photos,
                              fill: 1.0,
                              size: 16,
                            ),
                            label: Text(t.ptilo.illustrations_manga),
                          ),
                          ConnectedButtonOption(
                            value: PtiloMediaLens.novel,
                            icon: const GlyphIcon(
                              AppGlyphs.openBook,
                              fill: 1.0,
                              size: 16,
                            ),
                            label: Text(t.ptilo.novel),
                          ),
                        ],
                        onChanged: c.setMediaLens,
                      ),
                      const SizedBox(width: 6),
                      ConnectedButtonGroup(
                        size: ConnectedButtonSize.s,
                        height: kPtiloConnectedTabHeight,
                        items: [
                          ConnectedButtonItem(
                            icon: PtiloVectorIcon(
                              PtiloVectorIconData.play,
                              size: 18,
                            ),
                            tooltip: t.ptilo.quick_review,
                            onPressed: widget.onOpenQuickReview,
                          ),
                          ConnectedButtonItem(
                            icon: PtiloVectorIcon(
                              c.layoutMode.normalized ==
                                      PtiloFeedLayoutMode.grid
                                  ? PtiloVectorIconData.gridView
                                  : PtiloVectorIconData.listView,
                              size: 18,
                            ),
                            tooltip: '切换布局（长按调整密度）',
                            onPressed: c.cycleLayoutMode,
                            onLongPressAnchored: widget.onOpenLayoutPopover,
                          ),
                          ConnectedButtonItem(
                            icon: PtiloVectorIcon(
                              PtiloVectorIconData.refresh,
                              size: 18,
                            ),
                            tooltip: t.ptilo.refresh,
                            onPressed: () => switch (channel) {
                              PtiloDiscoverChannel.ranking => c.loadRankingFeed(
                                _rankingPeriod.dimension,
                                refresh: true,
                              ),
                              PtiloDiscoverChannel.recommend =>
                                c.loadRecommendFeed(refresh: true),
                              PtiloDiscoverChannel.following =>
                                c.loadFollowingFeed(refresh: true),
                              PtiloDiscoverChannel.latest =>
                                c.hydrateFromBackend(),
                            },
                          ),
                        ],
                        overflowMenuItems: [
                          for (final spec in _subFeedNav.buildHeaderActions(
                            context,
                            itemCount: items.length,
                            onLoadMore: loadSubMore,
                            defaultResumePlacement:
                                PtiloHeaderItemPlacement.overflow,
                            defaultJumpPlacement:
                                PtiloHeaderItemPlacement.overflow,
                          ))
                            VenireMoreMenuItem(
                              key: spec.key,
                              leading: spec.icon,
                              label: spec.label,
                              checked: spec.selected ? true : null,
                              onPressed: spec.enabled ? spec.onPressed : null,
                            ),
                        ],
                      ),
                    ];
                    final filterButton = PtiloCollectionFilterButton(
                      controller: c,
                      scopeKey: subScopeKey,
                      title: channel.label,
                      subtitle: '共享搜索筛选全部能力，在当前发现子频道内即时过滤',
                      totalCount: rawItems.length,
                      compact: isCompact,
                    );
                    trailingItems.addAll([
                      const SizedBox(width: 6),
                      filterButton,
                    ]);
                    final trailing = Wrap(
                      spacing: 6,
                      runSpacing: 6,
                      crossAxisAlignment: WrapCrossAlignment.center,
                      children: [
                        trailingItems[0],
                        trailingItems[2],
                        filterButton,
                      ],
                    );

                    if (constraints.maxWidth < 600) {
                      return Column(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          channelTabs,
                          const SizedBox(height: 8),
                          SingleChildScrollView(
                            scrollDirection: Axis.horizontal,
                            child: Row(children: trailingItems),
                          ),
                        ],
                      );
                    }
                    if (constraints.maxWidth < 960) {
                      return Column(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          channelTabs,
                          const SizedBox(height: 8),
                          Align(
                            alignment: Alignment.centerRight,
                            child: trailing,
                          ),
                        ],
                      );
                    }
                    return Row(
                      children: [
                        Expanded(child: channelTabs),
                        const SizedBox(width: 10),
                        trailing,
                      ],
                    );
                  },
                ),
                if (channel == PtiloDiscoverChannel.ranking) ...[
                  const SizedBox(height: 10),
                  SingleChildScrollView(
                    scrollDirection: Axis.horizontal,
                    child:
                        ConnectedButtonGroup.singleSelect<
                          PtiloDiscoverRankingPeriod
                        >(
                          key: const ValueKey('ptilo_discover_ranking_periods'),
                          size: ConnectedButtonSize.s,
                          height: kPtiloConnectedTabHeight,
                          selected: _rankingPeriod,
                          options: [
                            for (final p in PtiloDiscoverRankingPeriod.values)
                              ConnectedButtonOption(
                                value: p,
                                icon: GlyphIcon(
                                  switch (p) {
                                    PtiloDiscoverRankingPeriod.day =>
                                      AppGlyphs.calendarDay,
                                    PtiloDiscoverRankingPeriod.week =>
                                      AppGlyphs.calendarWeek,
                                    PtiloDiscoverRankingPeriod.month =>
                                      AppGlyphs.calendarMonth,
                                    PtiloDiscoverRankingPeriod.original =>
                                      AppGlyphs.paintbrush,
                                    PtiloDiscoverRankingPeriod.rookie =>
                                      AppGlyphs.badgeNew,
                                  },
                                  fill: _rankingPeriod == p ? 1.0 : 0.0,
                                  size: 16,
                                ),
                                label: Text(p.label),
                              ),
                          ],
                          onChanged: (period) {
                            _setDiscoverState(() => _rankingPeriod = period);
                            c.setActiveRanking(period.dimension);
                          },
                        ),
                  ),
                ],
                if (c.collectionFilterFor(subScopeKey).isActive) ...[
                  const SizedBox(height: 8),
                  PtiloCollectionActiveFilterChips(
                    controller: c,
                    scopeKey: subScopeKey,
                    totalCount: rawItems.length,
                    filteredCount: items.length,
                  ),
                ],
                _subFeedNav.buildTopPromptBanner(),
              ],
            ),
          ),
        ),
        SliverPadding(
          padding: EdgeInsets.fromLTRB(horizontalPad, 0, horizontalPad, 12),
          sliver: SliverLayoutBuilder(
            builder: (context, constraints) {
              final spacing = resolvePtiloGridSpacing(context, fallback: 10);
              Widget buildCard(PtiloArtworkItem art) => PtiloOverlayArtworkCard(
                artwork: art,
                onOpenInBubble: () => c.pinArtworkToBubble(art),
                client: c.client,
                sourcePrefix: 'discover_ch_${channel.name}',
                bookmarkCue: c.bookmarkCue,
                bookmarked: c.bookmarkedIds.contains(art.id),
                isKept: c.keptIds.contains(art.numericId),
                infoStyle: c.cardInfoStyle,
                enableMultiCarousel: c.masonryMultiImageCarousel,
                enableDragFollow: c.cardDragFollow,
                aspectRatio: computePtiloAspectRatioOrNull(
                  width: art.width,
                  height: art.height,
                  mode: c.cardAspectMode,
                ),
                favoriteTags: c.favoriteTags,
                blockedTags: c.mutedTags.toSet(),
                onOpenDetail: () => widget.onOpenDetail(art),
                onToggleBookmark: () => c.toggleBookmark(art),
                onToggleKeep: () => c.toggleKeep(art),
                onOpenArtist: () =>
                    widget.onOpenArtist(art.artistId, art.artistName),
                onQuickDownload: () => c.enqueueDownload(art),
                onToggleFavoriteTag: c.toggleFavoriteTag,
                onToggleMuteTag: (tag) => c.mutedTags.contains(tag)
                    ? c.removeMuteTag(tag)
                    : c.addMuteTag(tag),
                onSearchTagFromMenu: widget.onOpenTagSearch,
              );
              if (c.layoutMode.normalized == PtiloFeedLayoutMode.stream) {
                return buildPtiloStandardSocialFeedSliver(
                  context,
                  items: items,
                  width: constraints.crossAxisExtent,
                  spacing: spacing,
                  client: c.client,
                  sourcePrefix: 'discover_ch_${channel.name}',
                  bookmarkCue: c.bookmarkCue,
                  isBookmarked: (art) => c.bookmarkedIds.contains(art.id),
                  isKept: (art) => c.keptIds.contains(art.numericId),
                  favoriteTags: c.favoriteTags,
                  blockedTags: c.mutedTags.toSet(),
                  onOpenDetail: (art) => widget.onOpenDetail(art),
                  onOpenPage: (art, idx) => widget.onOpenDetail(art, page: idx),
                  onToggleBookmark: c.toggleBookmark,
                  onToggleKeep: c.toggleKeep,
                  onOpenArtist: widget.onOpenArtist,
                  onQuickDownload: c.enqueueDownload,
                  onToggleFavoriteTag: c.toggleFavoriteTag,
                  onToggleMuteTag: (tag) => c.mutedTags.contains(tag)
                      ? c.removeMuteTag(tag)
                      : c.addMuteTag(tag),
                  onSearchTagFromMenu: widget.onOpenTagSearch,
                  onOpenInBubble: c.pinArtworkToBubble,
                );
              }
              final cols = resolvePtiloWaterfallColumns(
                context,
                width: constraints.crossAxisExtent,
                layoutMode: c.layoutMode.normalized,
                densityOffset: c.densityOffset,
              );
              return PtiloSliverMasonryGrid<PtiloArtworkItem>(
                items: items,
                columnCount: cols,
                mainAxisSpacing: spacing,
                crossAxisSpacing: spacing,
                itemBuilder: (context, art, _) => buildCard(art),
              );
            },
          ),
        ),
        SliverPadding(
          padding: EdgeInsets.fromLTRB(
            horizontalPad,
            8,
            horizontalPad,
            isCompact ? 96 : 28,
          ),
          sliver: SliverToBoxAdapter(
            child: Center(
              child: FilledButton.tonal(
                key: const ValueKey('ptilo_discover_subchannel_load_more'),
                style: FilledButton.styleFrom(
                  backgroundColor: scheme.surfaceContainerHigh,
                ),
                onPressed: () => switch (channel) {
                  PtiloDiscoverChannel.ranking => c.loadRankingFeed(
                    _rankingPeriod.dimension,
                  ),
                  PtiloDiscoverChannel.recommend => c.loadRecommendFeed(),
                  PtiloDiscoverChannel.following => c.loadFollowingFeed(),
                  PtiloDiscoverChannel.latest => c.hydrateFromBackend(),
                },
                child: const Text('加载更多作品'),
              ),
            ),
          ),
        ),
      ],
      ),
    );
  }
}
