part of 'ptilo_interactive_workspace.dart';

extension _PtiloMobileRecommendFeed on _PtiloInteractiveWorkspaceState {
  Widget _buildMobileRecommendFeed() {
    final scheme = Theme.of(context).colorScheme;
    final works = _controller.visibleFeedArtworks;
    final rankStripItems =
        (_controller.rankingItems.isNotEmpty
                ? _controller.rankingItems
                : _controller.activeHotShelfList)
            .take(12)
            .toList(growable: false);
    return PtiloRecommendationPaging(
      enabled:
          _controller.autoLoadMoreRecommendations && _mobileSegmentIndex == 0,
      onMore: () {
        if (_controller.recommendNextCursor != null)
          _controller.loadRecommendFeed();
      },
      child: VenireTopEdgeRefresh(
        onRefresh: () => _controller.loadRecommendFeed(refresh: true),
        child: CustomScrollView(
          restorationId: 'mobile_scroll',
          slivers: [
            SliverPadding(
              padding: const EdgeInsets.fromLTRB(14, 10, 14, 8),
              sliver: SliverToBoxAdapter(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    Row(
                      children: [
                        // 左上角品牌区即工作区切换入口（与桌面侧栏品牌区一致）：
                        // 点击弹出切换菜单，长按 / 右键打开工作区管理。
                        Flexible(
                          child: PtiloWorkspaceSwitcherAnchor(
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
                                const PtiloBrandLogo(size: 30),
                                const SizedBox(width: 8),
                                Flexible(
                                  child: Text(
                                    _workspaceRegistry.activeWorkspace?.name ??
                                        'Ptilo',
                                    maxLines: 1,
                                    overflow: TextOverflow.ellipsis,
                                    style: Theme.of(context)
                                        .textTheme
                                        .titleMedium
                                        ?.copyWith(fontWeight: FontWeight.w800),
                                  ),
                                ),
                              ],
                            ),
                          ),
                        ),
                        const Spacer(),
                        if (_shouldShowMobileTopBarBubble()) ...[
                          TopBarInPlaceWorkspaceBubble(
                            controller: _controller.bubbles,
                            imageBuilder: _buildBubbleAvatarImage,
                            onOpenDiscoverFeed: () =>
                                _onSelectTab(PtiloTab.discover),
                            onSelectWorkspace: _selectAndHydrateBubble,
                            onDismissWorkspace:
                                _controller.bubbles.dismissWorkspace,
                          ),
                          const SizedBox(width: 6),
                        ],
                        ConnectedButtonGroup(
                          size: ConnectedButtonSize.xs,
                          height: kPtiloTopBarActionSize,
                          items: [
                            ConnectedButtonItem(
                              icon: PtiloVectorIcon(
                                PtiloVectorIconData.backup,
                                size: 17,
                              ),
                              tooltip: t.ptilo.cloud_sync,
                              onPressed: _controller.triggerCloudSync,
                            ),
                            ConnectedButtonItem(
                              icon: PtiloVectorIcon(
                                PtiloVectorIconData.settings,
                                size: 17,
                              ),
                              tooltip: t.ptilo.settings,
                              onPressed: () => _onSelectTab(PtiloTab.settings),
                            ),
                          ],
                        ),
                      ],
                    ),
                    const SizedBox(height: 10),
                    PtiloDiscoverSegments(
                      selectedIndex: _mobileSegmentIndex,
                      onChanged: _selectMobileSegment,
                    ),
                    const SizedBox(height: 8),
                    Align(
                      alignment: Alignment.centerRight,
                      child: ConnectedButtonGroup(
                        size: ConnectedButtonSize.s,
                        height: kPtiloConnectedTabHeight,
                        maxVisibleItems: 4,
                        overflowTooltip: t.ptilo.more_actions,
                        items: [
                          ConnectedButtonItem(
                            icon: PtiloVectorIcon(
                              _controller.layoutMode == PtiloFeedLayoutMode.grid
                                  ? PtiloVectorIconData.gridView
                                  : PtiloVectorIconData.listView,
                              size: 18,
                            ),
                            tooltip: '切换布局（长按调整密度）',
                            overflowLabel: '切换布局',
                            onPressed: _controller.cycleLayoutMode,
                            onLongPress: _showLayoutDensityPopover,
                          ),
                          ConnectedButtonItem(
                            icon: PtiloVectorIcon(
                              PtiloVectorIconData.play,
                              size: 18,
                            ),
                            tooltip: t.ptilo.quick_review,
                            overflowLabel: t.ptilo.quick_review,
                            onPressed: () => _onSelectTab(PtiloTab.quickReview),
                          ),
                          ConnectedButtonItem(
                            key: const ValueKey('ptilo_recommend_r18_toggle'),
                            icon: PtiloVectorIcon(
                              PtiloVectorIconData.r18Badge,
                              size: 18,
                            ),
                            tooltip: t.ptilo.r18_channel,
                            overflowLabel: t.ptilo.r18_channel,
                            onPressed: _openRecommendR18,
                          ),
                          ConnectedButtonItem(
                            icon: PtiloVectorIcon(
                              PtiloVectorIconData.refresh,
                              size: 18,
                            ),
                            tooltip: t.ptilo.refresh,
                            overflowLabel: t.ptilo.refresh,
                            onPressed: () =>
                                _controller.loadRecommendFeed(refresh: true),
                          ),
                        ],
                        overflowMenuItems: [
                          VenireMoreMenuItem(
                            icon: Icons.tune_rounded,
                            label: '布局与密度',
                            onPressed: _showLayoutDensityPopover,
                          ),
                          VenireMoreMenuItem(
                            icon: Icons.history_rounded,
                            label: t.ptilo.recommend_history,
                            onPressed: () => openPtiloRecommendationHistory(
                              context,
                              _controller,
                              _openDetail,
                            ),
                          ),
                        ],
                      ),
                    ),
                    if (_mobileSegmentIndex == 0) ...[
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
                sliver: PtiloSliverMasonryGrid<PtiloArtworkItem>(
                  items: works,
                  columnCount:
                      _controller.layoutMode == PtiloFeedLayoutMode.stream
                      ? 1
                      : 2,
                  mainAxisSpacing: 10,
                  crossAxisSpacing: 10,
                  itemBuilder: (context, art, _) => Column(
                    key: ValueKey(art.id),
                    children: [
                      PtiloRecommendationSource(
                        controller: _controller,
                        work: art,
                      ),
                      PtiloOverlayArtworkCard(
                        artwork: art,
                        client: _controller.client,
                        sourcePrefix: 'mobile',
                        bookmarkCue: _controller.bookmarkCue,
                        bookmarked: _controller.bookmarkedIds.contains(art.id),
                        isKept: _controller.keptIds.contains(art.numericId),
                        infoStyle: _controller.cardInfoStyle,
                        enableMultiCarousel:
                            _controller.masonryMultiImageCarousel,
                        enableDragFollow: _controller.cardDragFollow,
                        aspectRatio: computePtiloAspectRatio(
                          width: art.width,
                          height: art.height,
                          mode: _controller.cardAspectMode,
                        ),
                        favoriteTags: _controller.favoriteTags,
                        blockedTags: _controller.mutedTags.toSet(),
                        onOpenDetail: () => _openDetail(art),
                        onOpenPage: (idx) => _openDetail(art, page: idx),
                        onToggleBookmark: () => bookmarkPtiloRecommendation(
                          context,
                          _controller,
                          art,
                        ),
                        onToggleKeep: () => _controller.toggleKeep(art),
                        onQuickDownload: () => _controller.enqueueDownload(art),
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
                  ),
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
    );
  }
}
