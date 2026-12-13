part of 'ptilo_library_and_following_views.dart';

/// 资料库尾部分区（历史/屏蔽/官方收藏/小说推荐/推荐历史/R18）；历史经统一筛选，每次 build 只筛一次。
extension _PtiloLibrarySections on _PtiloLibraryViewState {
  String _formatVisitedAt(int rawTimestamp) {
    if (rawTimestamp <= 0) return '';
    final ms = rawTimestamp > 1000000000000 ? rawTimestamp : rawTimestamp * 1000;
    final dt = DateTime.fromMillisecondsSinceEpoch(ms);
    final now = DateTime.now();
    final diff = now.difference(dt);
    if (diff.inMinutes < 1) return '刚刚';
    if (diff.inMinutes < 60) return '${diff.inMinutes} 分钟前';
    if (diff.inHours < 24 && dt.day == now.day) return '${diff.inHours} 小时前';
    final hh = dt.hour.toString().padLeft(2, '0');
    final mm = dt.minute.toString().padLeft(2, '0');
    final yesterday = now.subtract(const Duration(days: 1));
    if (dt.year == yesterday.year &&
        dt.month == yesterday.month &&
        dt.day == yesterday.day) {
      return '昨天 $hh:$mm';
    }
    if (dt.year == now.year) {
      return '${dt.month}月${dt.day}日 $hh:$mm';
    }
    return '${dt.year}-${dt.month.toString().padLeft(2, '0')}-${dt.day.toString().padLeft(2, '0')}';
  }

  Future<void> _confirmClearHistory(PtiloWorkspaceController c) async {
    final confirmed = await showVenireDialog<bool>(
      context: context,
      title: '清空浏览历史',
      icon: Icons.delete_sweep_outlined,
      maxWidth: 400,
      builder: (dialogContext) => Text(
        '确定清空全部本地浏览历史吗？此操作无法撤销。',
        style: Theme.of(dialogContext).textTheme.bodyMedium?.copyWith(
          color: Theme.of(dialogContext).colorScheme.onSurfaceVariant,
        ),
      ),
      actionsBuilder: (dialogContext) => [
        M3EButton.text(
          size: M3EButtonSize.sm,
          onPressed: () => Navigator.of(dialogContext).pop(false),
          child: const Text('取消'),
        ),
        M3EButton.filled(
          shape: M3EButtonShape.round,
          size: M3EButtonSize.sm,
          onPressed: () => Navigator.of(dialogContext).pop(true),
          child: const Text('清空'),
        ),
      ],
    );
    if (confirmed == true) {
      await c.clearBrowseHistory();
    }
  }

  List<Widget> _buildTrailingSlivers(PtiloWorkspaceController c, double padH) {
    final site = PtiloActiveSiteScope.of(context);
    final isPhone = VenireViewportScope.isCompactOf(context);
    final totalSiteHistory = _sectionIndex == 3
        ? c.historyForSite(site, lockedToSite: _lockToActiveSite)
        : const <PtiloBrowseHistoryItem>[];
    final history = _sectionIndex == 3
        ? _filteredHistory(c)
        : const <PtiloBrowseHistoryItem>[];
    final historyArtworks = _sectionIndex == 3
        ? _historyAsArtworks(c, history)
        : const <PtiloArtworkItem>[];
    final hasHistoryFilter =
        _historySearchQuery.trim().isNotEmpty ||
        c.collectionFilterFor('library:history').isActive;

    return [
      if (_sectionIndex == 3) ...[
        SliverPadding(
          padding: EdgeInsets.fromLTRB(padH, 0, padH, 10),
          sliver: SliverToBoxAdapter(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                SingleChildScrollView(
                  scrollDirection: Axis.horizontal,
                  child: Row(
                    children: [
                      SizedBox(
                        width: isPhone ? 148 : 196,
                        height: 34,
                        child: TextField(
                          key: const ValueKey('ptilo_history_search_input'),
                          controller: _historySearchController,
                          onChanged: (v) =>
                              _updateState(() => _historySearchQuery = v),
                          style: Theme.of(context).textTheme.bodySmall,
                          decoration: InputDecoration(
                            isDense: true,
                            hintText: '搜索历史...',
                            contentPadding: const EdgeInsets.symmetric(
                              horizontal: 10,
                              vertical: 7,
                            ),
                            prefixIconConstraints: const BoxConstraints(
                              minWidth: 30,
                              minHeight: 30,
                            ),
                            prefixIcon: const Padding(
                              padding: EdgeInsetsDirectional.only(start: 8, end: 4),
                              child: GlyphIcon(
                                AppGlyphs.search,
                                size: 15,
                              ),
                            ),
                            suffixIconConstraints: const BoxConstraints(
                              minWidth: 26,
                              minHeight: 26,
                            ),
                            suffixIcon: _historySearchQuery.isNotEmpty
                                ? IconButton(
                                    padding: EdgeInsets.zero,
                                    constraints: const BoxConstraints.tightFor(
                                      width: 26,
                                      height: 26,
                                    ),
                                    tooltip: '清除搜索',
                                    onPressed: () {
                                      _historySearchController.clear();
                                      _updateState(
                                        () => _historySearchQuery = '',
                                      );
                                    },
                                    icon: const Icon(
                                      Icons.close_rounded,
                                      size: 14,
                                    ),
                                  )
                                : null,
                          ),
                        ),
                      ),
                      const SizedBox(width: 6),
                      PtiloSiteScopeLockPill(
                        site: site,
                        lockedToSite: _lockToActiveSite,
                        compact: true,
                        onToggle: () => _updateState(
                          () => _lockToActiveSite = !_lockToActiveSite,
                        ),
                      ),
                      const SizedBox(width: 6),
                      PtiloCollectionFilterButton(
                        controller: c,
                        scopeKey: 'library:history',
                        title: '浏览历史',
                        totalCount: totalSiteHistory.length,
                        compact: true,
                      ),
                      const SizedBox(width: 6),
                      ConnectedButtonGroup.singleSelect<int>(
                        size: ConnectedButtonSize.xs,
                        selected: _historyViewMode,
                        onChanged: (next) =>
                            _updateState(() => _historyViewMode = next),
                        options: const [
                          ConnectedButtonOption<int>(
                            value: 0,
                            icon: Tooltip(
                              message: '画廊视图',
                              child: Icon(Icons.grid_view_rounded, size: 15),
                            ),
                          ),
                          ConnectedButtonOption<int>(
                            value: 1,
                            icon: Tooltip(
                              message: '列表视图',
                              child: Icon(Icons.view_list_rounded, size: 15),
                            ),
                          ),
                        ],
                      ),
                      const SizedBox(width: 4),
                      IconButton.filledTonal(
                        padding: EdgeInsets.zero,
                        constraints: const BoxConstraints.tightFor(
                          width: 34,
                          height: 34,
                        ),
                        tooltip: t.ptilo.refresh,
                        onPressed: () =>
                            c.loadBookmarksAndHistory(refresh: true),
                        icon: const GlyphIcon(AppGlyphs.refresh, size: 16),
                      ),
                      if (totalSiteHistory.isNotEmpty) ...[
                        const SizedBox(width: 4),
                        IconButton.filledTonal(
                          padding: EdgeInsets.zero,
                          constraints: const BoxConstraints.tightFor(
                            width: 34,
                            height: 34,
                          ),
                          tooltip: '清空历史',
                          onPressed: () => _confirmClearHistory(c),
                          icon: const Icon(
                            Icons.delete_sweep_outlined,
                            size: 16,
                          ),
                        ),
                      ],
                    ],
                  ),
                ),
                if (c.collectionFilterFor('library:history').isActive) ...[
                  const SizedBox(height: 6),
                  PtiloCollectionActiveFilterChips(
                    controller: c,
                    scopeKey: 'library:history',
                    totalCount: totalSiteHistory.length,
                    filteredCount: history.length,
                  ),
                ],
              ],
            ),
          ),
        ),
        if (_historyViewMode == 0)
          SliverPadding(
            padding: EdgeInsets.fromLTRB(padH, 0, padH, 96),
            sliver: _buildMasonrySliverSection(
              context,
              historyArtworks,
              'history',
              hasHistoryFilter
                  ? '没有匹配当前筛选条件的浏览历史'
                  : t.ptilo.no_browse_history_yet,
              hasHistoryFilter
                  ? '尝试清空搜索词或调整局部集合筛选条件'
                  : t.ptilo.record_browse_footprint_history,
              destination: 'library',
              emptyIcon: Icons.history_rounded,
              centerEmpty: true,
            ),
          )
        else
          SliverPadding(
            padding: EdgeInsets.fromLTRB(padH, 0, padH, 96),
            sliver: history.isEmpty
                ? SliverToBoxAdapter(
                    child: PtiloExpressiveEmptyCard(
                      title: hasHistoryFilter
                          ? '没有匹配当前筛选条件的浏览历史'
                          : t.ptilo.no_browse_history_yet,
                      subtitle: hasHistoryFilter
                          ? '尝试清空搜索词或调整局部集合筛选条件'
                          : t.ptilo.record_browse_footprint_history,
                    ),
                  )
                : SliverList.builder(
                    itemCount: history.length,
                    itemBuilder: (context, index) {
                      final item = history[index];
                      final art = historyArtworks[index];
                      final scheme = Theme.of(context).colorScheme;
                      final textTheme = Theme.of(context).textTheme;
                      final visitedLabel = _formatVisitedAt(item.visitedAt);
                      final isBookmarked = c.bookmarkedIds.contains(art.id);
                      final isKept = c.keptIds.contains(art.numericId);
                      final isWatchLater = c.watchLaterItems.any(
                        (w) => w.workId == item.workId,
                      );
                      return VenireSurfaceCard(
                        padding: EdgeInsets.zero,
                        margin: const EdgeInsets.only(bottom: 8),
                        child: ListTile(
                          onTap: () => widget.onOpenDetail(art),
                          contentPadding: const EdgeInsets.symmetric(
                            horizontal: 12,
                            vertical: 4,
                          ),
                          leading: ClipRRect(
                            borderRadius: BorderRadius.circular(10),
                            child: SizedBox(
                              width: 56,
                              height: 56,
                              child: PtiloAsyncImage(
                                url: item.coverUrl,
                                client: c.client,
                                fit: BoxFit.cover,
                                isThumbnail: true,
                                decodeLogicalWidth: 64,
                                fallbackIcon: Icons.history_rounded,
                              ),
                            ),
                          ),
                          title: Text(
                            item.title,
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: textTheme.titleSmall?.copyWith(
                              fontWeight: FontWeight.w600,
                            ),
                          ),
                          subtitle: Padding(
                            padding: const EdgeInsets.only(top: 3),
                            child: Wrap(
                              spacing: 6,
                              runSpacing: 2,
                              crossAxisAlignment: WrapCrossAlignment.center,
                              children: [
                                InkWell(
                                  borderRadius: BorderRadius.circular(6),
                                  onTap: () {
                                    if (widget.onOpenArtist != null) {
                                      widget.onOpenArtist!(
                                        art.artistId,
                                        item.authorName,
                                      );
                                    } else {
                                      c.openArtistBubble(
                                        art.artistId,
                                        item.authorName,
                                      );
                                    }
                                  },
                                  child: Text(
                                    item.authorName,
                                    maxLines: 1,
                                    overflow: TextOverflow.ellipsis,
                                    style: textTheme.bodySmall?.copyWith(
                                      color: scheme.primary,
                                      fontWeight: FontWeight.w600,
                                    ),
                                  ),
                                ),
                                Text(
                                  '· ${item.pageCount < 1 ? 1 : item.pageCount}P',
                                  style: textTheme.bodySmall?.copyWith(
                                    color: scheme.onSurfaceVariant,
                                  ),
                                ),
                                if (visitedLabel.isNotEmpty)
                                  Text(
                                    '· $visitedLabel',
                                    style: textTheme.bodySmall?.copyWith(
                                      color: scheme.onSurfaceVariant,
                                    ),
                                  ),
                              ],
                            ),
                          ),
                          trailing: Row(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              IconButton(
                                visualDensity: VisualDensity.compact,
                                tooltip: isBookmarked ? '取消收藏' : '加入收藏',
                                onPressed: () => c.toggleBookmark(art),
                                icon: GlyphIcon(
                                  AppGlyphs.bookmark,
                                  fill: isBookmarked ? 1.0 : 0.0,
                                  size: 17,
                                  color: isBookmarked
                                      ? scheme.primary
                                      : scheme.onSurfaceVariant,
                                ),
                              ),
                              IconButton(
                                visualDensity: VisualDensity.compact,
                                tooltip: isKept ? '移出本地留存' : '加入本地留存',
                                onPressed: () => c.toggleKeep(art),
                                icon: GlyphIcon(
                                  AppGlyphs.box,
                                  fill: isKept ? 1.0 : 0.0,
                                  size: 17,
                                  color: isKept
                                      ? scheme.secondary
                                      : scheme.onSurfaceVariant,
                                ),
                              ),
                              IconButton(
                                visualDensity: VisualDensity.compact,
                                tooltip: isWatchLater ? '移出收件' : '加入收件 · 稍后再看',
                                onPressed: () => c.toggleWatchLater(art),
                                icon: GlyphIcon(
                                  AppGlyphs.clock,
                                  fill: isWatchLater ? 1.0 : 0.0,
                                  size: 17,
                                  color: isWatchLater
                                      ? scheme.tertiary
                                      : scheme.onSurfaceVariant,
                                ),
                              ),
                            ],
                          ),
                        ),
                      );
                    },
                  ),
          ),
      ],
      if (_sectionIndex == 4)
        SliverPadding(
          padding: EdgeInsets.fromLTRB(padH, 0, padH, 96),
          sliver: SliverToBoxAdapter(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Row(
                  children: [
                    Expanded(
                      child: TextField(
                        key: const ValueKey('ptilo_mute_tag_input'),
                        controller: _muteTagController,
                        decoration: InputDecoration(
                          isDense: true,
                          hintText: t
                              .ptilo
                              .enter_tags_to_mute_auto_synced_to_the_kotlin_backend,
                        ),
                      ),
                    ),
                    const SizedBox(width: 8),
                    FilledButton(
                      key: const ValueKey('ptilo_mute_tag_add_btn'),
                      onPressed: () async {
                        await c.addMuteTag(_muteTagController.text);
                        _muteTagController.clear();
                      },
                      child: Text(t.ptilo.add_mute),
                    ),
                  ],
                ),
                const SizedBox(height: 10),
                Wrap(
                  spacing: 8,
                  runSpacing: 8,
                  children: [
                    for (final tag in c.mutedTags)
                      InputChip(
                        label: Text(t.ptilo.muted_tag(ph1: tag)),
                        onDeleted: () => c.removeMuteTag(tag),
                      ),
                  ],
                ),
              ],
            ),
          ),
        ),
      if (_sectionIndex == 5)
        SliverFillRemaining(
          child: PtiloOfficialFavoritesPane(
            controller: c,
            onOpenArtist: (id, name) {
              if (widget.onOpenArtist != null) {
                widget.onOpenArtist!(id, name);
              } else {
                c.openArtistBubble(id, name);
              }
            },
          ),
        ),
      if (_sectionIndex == 6)
        SliverFillRemaining(
          child: PtiloNovelRecommendationView(
            controller: c,
            onOpenDetail: widget.onOpenDetail,
          ),
        ),
      if (_sectionIndex == 7)
        SliverFillRemaining(
          child: PtiloRecommendationHistoryView(
            settingsStore: widget.settingsStore,
            controller: c,
            onOpenDetail: widget.onOpenDetail,
          ),
        ),
      if (_sectionIndex == 8)
        SliverFillRemaining(
          child: PtiloR18View(
            controller: c,
            onBack: widget.hideSectionHeader ? null : _closeR18,
            settingsStore:
                widget.settingsStore ?? PtiloSettingsStore(client: c.client),
            onOpenDetail: widget.onOpenDetail,
            onOpenArtist: (id, name) {
              if (widget.onOpenArtist != null) {
                widget.onOpenArtist!(id, name);
              } else {
                c.openArtistBubble(id, name);
              }
            },
          ),
        ),
    ];
  }
}
