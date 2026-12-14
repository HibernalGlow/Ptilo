part of 'ptilo_interactive_workspace.dart';

extension _PtiloMobileRecommendFeed on _PtiloInteractiveWorkspaceState {
  Widget _buildMobileRecommendFeed({bool showBackButton = false}) {
    final scheme = Theme.of(context).colorScheme;
    final works = _controller.visibleFeedArtworks;
    _mobileRecommendWorks = works;
    final mediaKey = switch (_controller.mediaLens) {
      PtiloMediaLens.novel => 'novel',
      PtiloMediaLens.illust => 'illust',
      _ => 'all',
    };
    _mobileRecommendNav.sync(
      streamKey: 'recommend:$mediaKey',
      fallbackStreamKeys: const ['recommend:all'],
      itemsProvider: () => _mobileRecommendWorks,
      onRequestMore: () async {
        final before = _controller.visibleFeedArtworks.length;
        await _controller.loadRecommendFeed();
        return _controller.visibleFeedArtworks.length > before;
      },
    );
    final rankStripItems =
        (_controller.rankingItems.isNotEmpty
                ? _controller.rankingItems
                : _controller.activeHotShelfList)
            .take(12)
            .toList(growable: false);
    final brandTitle = _workspaceRegistry.activeWorkspace?.name ?? 'Ptilo';
    final recommendTabs = [
      PtiloHeaderTabOption<int>(
        value: 0,
        label: t.ptilo.recommended,
        iconBuilder: (selected) => PtiloVectorIcon(
          PtiloVectorIconData.recommend,
          size: 18,
          filled: selected,
          animated: true,
        ),
      ),
      PtiloHeaderTabOption<int>(
        value: 1,
        label: t.ptilo.hot_tags,
        iconBuilder: (selected) => PtiloVectorIcon(
          PtiloVectorIconData.label,
          size: 18,
          filled: selected,
          animated: true,
        ),
      ),
    ];
    final pageActionSpecs = [
      PtiloHeaderActionSpec(
        id: 'layout',
        label: '切换布局',
        tooltip: '切换布局（长按调整密度）',
        icon: PtiloVectorIcon(
          _controller.layoutMode.normalized == PtiloFeedLayoutMode.grid
              ? PtiloVectorIconData.gridView
              : PtiloVectorIconData.listView,
          size: 18,
        ),
        onPressed: _controller.cycleLayoutMode,
        onLongPressAnchored: _showLayoutDensityPopover,
      ),
      PtiloHeaderActionSpec(
        id: 'search',
        key: const ValueKey('ptilo_recommend_search_button'),
        label: t.ptilo.search,
        tooltip: t.ptilo.search,
        icon: PtiloVectorIcon(PtiloVectorIconData.search, size: 18),
        onPressed: () => _onSelectTab(PtiloTab.search),
      ),
      PtiloHeaderActionSpec(
        id: 'quickReview',
        label: t.ptilo.quick_review,
        tooltip: t.ptilo.quick_review,
        icon: PtiloVectorIcon(PtiloVectorIconData.play, size: 18),
        onPressed: () => _onSelectTab(PtiloTab.quickReview),
      ),
      PtiloHeaderActionSpec(
        id: 'r18',
        key: const ValueKey('ptilo_recommend_r18_toggle'),
        label: t.ptilo.r18_channel,
        tooltip: t.ptilo.r18_channel,
        icon: PtiloVectorIcon(PtiloVectorIconData.r18Badge, size: 18),
        onPressed: _openRecommendR18,
      ),
      PtiloHeaderActionSpec(
        id: 'refresh',
        label: t.ptilo.refresh,
        tooltip: t.ptilo.refresh,
        icon: PtiloVectorIcon(PtiloVectorIconData.refresh, size: 18),
        onPressed: () => _controller.loadRecommendFeed(refresh: true),
      ),
      PtiloHeaderActionSpec(
        id: 'density',
        label: '布局与密度',
        icon: const GlyphIcon(AppGlyphs.sliders, size: 18),
        onPressed: () => _showLayoutDensityPopover(),
        defaultPlacement: PtiloHeaderItemPlacement.overflow,
      ),
      PtiloHeaderActionSpec(
        id: 'history',
        label: t.ptilo.recommend_history,
        icon: const GlyphIcon(AppGlyphs.history, size: 18),
        onPressed: () =>
            openPtiloRecommendationHistory(context, _controller, _openDetail),
        defaultPlacement: PtiloHeaderItemPlacement.overflow,
      ),
      if (_mobileSegmentIndex == 0)
        ..._mobileRecommendNav.buildHeaderActions(
          context,
          itemCount: works.length,
          onLoadMore: _controller.recommendNextCursor != null
              ? () => _controller.loadRecommendFeed()
              : null,
          defaultResumePlacement: PtiloHeaderItemPlacement.overflow,
          defaultJumpPlacement: PtiloHeaderItemPlacement.overflow,
        ),
    ];

    return PtiloRecommendationPaging(
      enabled:
          _controller.autoLoadMoreRecommendations && _mobileSegmentIndex == 0,
      onMore: () {
        if (_controller.recommendNextCursor != null)
          _controller.loadRecommendFeed();
      },
      child: VenireTopEdgeRefresh(
        onRefresh: () => _controller.loadRecommendFeed(refresh: true),
        child: _mobileRecommendNav.wrapWithPagerScope(
          CustomScrollView(
            controller: _mobileRecommendNav.scrollController,
            restorationId: 'mobile_scroll',
          slivers: [
            SliverPadding(
              padding: const EdgeInsets.fromLTRB(14, 10, 14, 8),
              sliver: SliverToBoxAdapter(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    PtiloTopBarPageHost<int>(
                      pageId: PtiloTopBarPageIds.recommend,
                      settingsStore: _settingsStore,
                      brandTitle: brandTitle,
                      showBrandBar: true,
                      showBackButton: showBackButton,
                      onBack: showBackButton ? _backToPreviousTab : null,
                      brandRowSpacing: 10,
                      topBarBubble: _buildMobileTopBarBubble(),
                      onSync: _controller.triggerCloudSync,
                      onOpenSettings: () => _onSelectTab(PtiloTab.settings),
                      onOpenSearch: () => _onSelectTab(PtiloTab.search),
                      onSubmitSearch: _openTagSearch,
                      onOpenQuickReview: () =>
                          _onSelectTab(PtiloTab.quickReview),
                      onRefresh: () =>
                          _controller.loadRecommendFeed(refresh: true),
                      brandLeading: PtiloWorkspaceEntryScope.headerEntryEnabledOf(
                        context,
                      )
                          ? PtiloWorkspaceSwitcherAnchor(
                              key: const ValueKey(
                                'ptilo_mobile_top_bar_workspace_anchor',
                              ),
                              registry: _workspaceRegistry,
                              workspaceController: _controller,
                              onWorkspaceSwitched: (active) =>
                                  _applySwitchedWorkspace(active),
                              child: Row(
                                mainAxisSize: MainAxisSize.min,
                                children: [
                                  const PtiloPageBadge(
                                    PtiloTopBarPageIds.recommend,
                                    size: 30,
                                  ),
                                  const SizedBox(width: 8),
                                  Flexible(
                                    child: Text(
                                      brandTitle,
                                      maxLines: 1,
                                      overflow: TextOverflow.ellipsis,
                                      style: Theme.of(context)
                                          .textTheme
                                          .titleMedium
                                          ?.copyWith(
                                            fontWeight: FontWeight.w800,
                                          ),
                                    ),
                                  ),
                                ],
                              ),
                            )
                          : Row(
                              mainAxisSize: MainAxisSize.min,
                              children: [
                                const PtiloPageBadge(
                                  PtiloTopBarPageIds.recommend,
                                  size: 30,
                                ),
                                const SizedBox(width: 8),
                                Flexible(
                                  child: Text(
                                    brandTitle,
                                    maxLines: 1,
                                    overflow: TextOverflow.ellipsis,
                                    style: Theme.of(context)
                                        .textTheme
                                        .titleMedium
                                        ?.copyWith(
                                          fontWeight: FontWeight.w800,
                                        ),
                                  ),
                                ),
                              ],
                            ),
                      tabs: recommendTabs,
                      selectedTab: _mobileSegmentIndex,
                      onTabChanged: _selectMobileSegment,
                      pageActionSpecs: pageActionSpecs,
                      maxVisibleActions: 4,
                    ),
                    if (_mobileSegmentIndex == 0) ...[
                      _mobileRecommendNav.buildTopPromptBanner(),
                      const SizedBox(height: 12),
                      Material(
                        color: scheme.surfaceContainerLow,
                        borderRadius: BorderRadius.circular(24),
                        clipBehavior: Clip.antiAlias,
                        child: Padding(
                          padding: const EdgeInsets.fromLTRB(12, 12, 12, 12),
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.stretch,
                            children: [
                              Row(
                                children: [
                                  M3EShapeContainer(
                                    kind: M3EShapeKind.clover4Leaf,
                                    width: 10,
                                    height: 10,
                                    color: scheme.primary,
                                    child: const SizedBox.shrink(),
                                  ),
                                  const SizedBox(width: 6),
                                  Text(
                                    t.ptilo.today_s_ranking,
                                    style: Theme.of(context)
                                        .textTheme
                                        .titleSmall
                                        ?.copyWith(fontWeight: FontWeight.w700),
                                  ),
                                  const Spacer(),
                                  GestureDetector(
                                    onTap: () => _onSelectTab(PtiloTab.ranking),
                                    child: Text(
                                      t.ptilo.view_more,
                                      style: Theme.of(context)
                                          .textTheme
                                          .labelSmall
                                          ?.copyWith(
                                            color: scheme.primary,
                                            fontWeight: FontWeight.w600,
                                          ),
                                    ),
                                  ),
                                ],
                              ),
                              const SizedBox(height: 8),
                              SizedBox(
                                height: 146,
                                child: ListView.separated(
                                  scrollDirection: Axis.horizontal,
                                  itemCount: rankStripItems.length.clamp(0, 6),
                                  separatorBuilder: (_, _) =>
                                      const SizedBox(width: 10),
                                  itemBuilder: (context, index) {
                                    final art = rankStripItems[index];
                                    return PtiloMobileRankMiniCard(
                                      rank: index + 1,
                                      artwork: art,
                                      client: _controller.client,
                                      onTap: () => _openDetail(art),
                                    );
                                  },
                                ),
                              ),
                            ],
                          ),
                        ),
                      ),
                    ],
                  ],
                ),
              ),
            ),
            if (_mobileSegmentIndex == 1)
              SliverPadding(
                padding: const EdgeInsets.fromLTRB(14, 6, 14, 88),
                sliver: SliverGrid(
                  gridDelegate: const SliverGridDelegateWithFixedCrossAxisCount(
                    crossAxisCount: 2,
                    mainAxisSpacing: 10,
                    crossAxisSpacing: 10,
                    childAspectRatio: 1.1,
                  ),
                  delegate: SliverChildBuilderDelegate(
                    (context, index) {
                      const fallback = [
                        ('原创', '#オリジナル', Color(0xFF47573D)),
                        ('风景', '#風景', Color(0xFF1E5E63)),
                        ('女孩子', '#女の子', Color(0xFF3E631D)),
                        ('明日方舟', '#アークナイツ', Color(0xFF4F5D75)),
                      ];
                      final tags = _controller.trendingTags;
                      final tag = tags.isNotEmpty
                          ? tags[index].tag
                          : fallback[index].$2.replaceFirst('#', '');
                      final sub = tags.isNotEmpty
                          ? (tags[index].translatedName ?? '')
                          : fallback[index].$1;
                      final url = tags.isNotEmpty ? tags[index].previewUrl : '';
                      final color = fallback[index % fallback.length].$3;
                      return Material(
                        color: scheme.surfaceContainerHigh,
                        borderRadius: BorderRadius.circular(18),
                        clipBehavior: Clip.antiAlias,
                        child: InkWell(
                          onTap: () => _openTagSearch(tag),
                          child: Stack(
                            fit: StackFit.expand,
                            children: [
                              PtiloAsyncImage(
                                isThumbnail: true,
                                url: url,
                                client: _controller.client,
                                fit: BoxFit.cover,
                                fallbackTopColor: color,
                                fallbackBottomColor: color.withValues(
                                  alpha: 0.72,
                                ),
                              ),
                              const DecoratedBox(
                                decoration: BoxDecoration(
                                  gradient: LinearGradient(
                                    begin: Alignment.topCenter,
                                    end: Alignment.bottomCenter,
                                    colors: [
                                      Colors.transparent,
                                      Color(0xB8000000),
                                    ],
                                  ),
                                ),
                              ),
                              Positioned(
                                left: 10,
                                right: 10,
                                bottom: 10,
                                child: Column(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  mainAxisSize: MainAxisSize.min,
                                  children: [
                                    Text(
                                      '#$tag',
                                      maxLines: 1,
                                      overflow: TextOverflow.ellipsis,
                                      style: const TextStyle(
                                        color: Colors.white,
                                        fontWeight: FontWeight.w700,
                                        fontSize: 13,
                                      ),
                                    ),
                                    if (sub.isNotEmpty)
                                      Text(
                                        sub,
                                        maxLines: 1,
                                        overflow: TextOverflow.ellipsis,
                                        style: TextStyle(
                                          color: Colors.white.withValues(
                                            alpha: 0.85,
                                          ),
                                          fontSize: 11,
                                        ),
                                      ),
                                  ],
                                ),
                              ),
                            ],
                          ),
                        ),
                      );
                    },
                    childCount: _controller.trendingTags.isNotEmpty
                        ? _controller.trendingTags.length
                        : 4,
                  ),
                ),
              )
            else
              SliverPadding(
                padding: const EdgeInsets.fromLTRB(14, 6, 14, 88),
                sliver: SliverLayoutBuilder(
                  builder: (sliverContext, constraints) {
                    final spacing = resolvePtiloGridSpacing(
                      sliverContext,
                      fallback: 10,
                    );
                    Widget buildCard(PtiloArtworkItem art) => Column(
                      key: ValueKey(art.id),
                      children: [
                        PtiloRecommendationSource(
                          controller: _controller,
                          work: art,
                        ),
                        PtiloOverlayArtworkCard(
                          artwork: art,
                          onOpenInBubble: () =>
                              _controller.pinArtworkToBubble(art),
                          client: _controller.client,
                          sourcePrefix: 'mobile',
                          bookmarkCue: _controller.bookmarkCue,
                          bookmarked: _controller.bookmarkedIds.contains(art.id),
                          isKept: _controller.keptIds.contains(art.numericId),
                          infoStyle: _controller.cardInfoStyle,
                          enableMultiCarousel:
                              _controller.masonryMultiImageCarousel,
                          enableDragFollow: _controller.cardDragFollow,
                          aspectRatio: computePtiloAspectRatioOrNull(
                            width: art.width,
                            height: art.height,
                            mode: _controller.cardAspectMode,
                          ),
                          favoriteTags: _controller.favoriteTags,
                          blockedTags: _controller.mutedTags.toSet(),
                          onOpenDetail: () => _openDetail(art),
                          onOpenPage: (idx) => _openDetail(art, page: idx),
                          onToggleBookmark: () => bookmarkPtiloRecommendation(
                            sliverContext,
                            _controller,
                            art,
                          ),
                          onToggleKeep: () => _controller.toggleKeep(art),
                          onQuickDownload: () =>
                              _controller.enqueueDownload(art),
                          onToggleFavoriteTag: _controller.toggleFavoriteTag,
                          onToggleMuteTag: (tag) =>
                              _controller.mutedTags.contains(tag)
                              ? _controller.removeMuteTag(tag)
                              : _controller.addMuteTag(tag),
                          onSearchTagFromMenu: _openTagSearchInBubble,
                          onOpenArtist: () => _controller.openArtistBubble(
                            art.artistId,
                            art.artistName,
                          ),
                        ),
                      ],
                    );
                    if (_controller.layoutMode.normalized == PtiloFeedLayoutMode.stream) {
                      return buildPtiloStandardSocialFeedSliver(
                        sliverContext,
                        items: works,
                        width: constraints.crossAxisExtent,
                        spacing: spacing,
                        client: _controller.client,
                        sourcePrefix: 'mobile',
                        bookmarkCue: _controller.bookmarkCue,
                        isBookmarked: (art) =>
                            _controller.bookmarkedIds.contains(art.id),
                        isKept: (art) =>
                            _controller.keptIds.contains(art.numericId),
                        favoriteTags: _controller.favoriteTags,
                        blockedTags: _controller.mutedTags.toSet(),
                        postKeyOf: (art) => ValueKey(art.id),
                        headerWidgetOf: (art) => PtiloRecommendationSource(
                          controller: _controller,
                          work: art,
                        ),
                        onOpenDetail: _openDetail,
                        onOpenPage: (art, idx) => _openDetail(art, page: idx),
                        onToggleBookmark: (art) => bookmarkPtiloRecommendation(
                          sliverContext,
                          _controller,
                          art,
                        ),
                        onToggleKeep: _controller.toggleKeep,
                        onOpenArtist: _controller.openArtistBubble,
                        onQuickDownload: _controller.enqueueDownload,
                        onToggleFavoriteTag: _controller.toggleFavoriteTag,
                        onToggleMuteTag: (tag) =>
                            _controller.mutedTags.contains(tag)
                            ? _controller.removeMuteTag(tag)
                            : _controller.addMuteTag(tag),
                        onSearchTagFromMenu: _openTagSearchInBubble,
                        onOpenInBubble: _controller.pinArtworkToBubble,
                      );
                    }
                    final cols = resolvePtiloWaterfallColumns(
                      sliverContext,
                      width: constraints.crossAxisExtent,
                      layoutMode: _controller.layoutMode.normalized,
                      densityOffset: _controller.densityOffset,
                    );
                    return PtiloSliverMasonryGrid<PtiloArtworkItem>(
                      items: works,
                      columnCount: cols,
                      mainAxisSpacing: spacing,
                      crossAxisSpacing: spacing,
                      itemBuilder: (context, art, _) => buildCard(art),
                    );
                  },
                ),
              ),
            if (_mobileSegmentIndex == 0 &&
                _controller.recommendNextCursor != null)
              SliverToBoxAdapter(
                child: Center(
                  child: Padding(
                    padding: const EdgeInsets.only(bottom: 96),
                    child: FilledButton.tonal(
                      onPressed: _controller.loadingRecommend
                          ? null
                          : () => _controller.loadRecommendFeed(),
                      child: Text(t.ptilo.load_more_recommended_artworks),
                    ),
                  ),
                ),
              ),
          ],
        ),
        ),
      ),
    );
  }
}
