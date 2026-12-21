part of 'ptilo_search_compact_and_results.dart';

/// 桌面端 / 看板态限定画师筛选条（对齐原版 `SearchArtistScopeBar`）。
class PtiloSearchArtistScopeBar extends StatelessWidget {
  const PtiloSearchArtistScopeBar({super.key, required this.controller});

  final PtiloWorkspaceController controller;

  @override
  Widget build(BuildContext context) {
    final filters = controller.searchArtistFilters;
    if (filters.isEmpty) return const SizedBox.shrink();
    final scheme = Theme.of(context).colorScheme;
    return Wrap(
      spacing: 6,
      runSpacing: 6,
      crossAxisAlignment: WrapCrossAlignment.center,
      children: [
        for (final artist in filters)
          VenireSelectablePill(
            selected: false,
            icon: Icons.person_rounded,
            label: artist.name,
            unselectedColor: scheme.secondaryContainer,
            unselectedForegroundColor: scheme.onSecondaryContainer,
            trailing: GlyphIcon(AppGlyphs.close, size: 16, color: scheme.onSecondaryContainer),
            onTap: () => controller.removeSearchArtistFilter(artist.id),
          ),
        if (filters.length >= 2)
          TextButton(
            onPressed: controller.clearSearchArtistFilters,
            child: const Text('清空画师'),
          ),
      ],
    );
  }
}

/// 真实 Pixiv 画师搜索结果列表（对接 `search.users` RPC，并支持一键「限定画师」与打开画师气泡）。
class PtiloSearchUserResultsSliver extends StatelessWidget {
  const PtiloSearchUserResultsSliver({
    super.key,
    required this.users,
    required this.fallbackArtworks,
    required this.controller,
    required this.onOpenArtist,
    required this.onFilterByArtist,
  });

  final List<PtiloUserSearchSummary> users;
  final List<PtiloArtworkItem> fallbackArtworks;
  final PtiloWorkspaceController controller;
  final void Function(String artistId, String artistName) onOpenArtist;
  final void Function(String artistId, String artistName) onFilterByArtist;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;

    if (users.isNotEmpty) {
      return SliverGrid(
        gridDelegate: const SliverGridDelegateWithMaxCrossAxisExtent(
          maxCrossAxisExtent: 380,
          mainAxisSpacing: 10,
          crossAxisSpacing: 10,
          mainAxisExtent: 214,
        ),
        delegate: SliverChildBuilderDelegate((context, idx) {
          final user = users[idx];
          final artistKey = 'artist:${user.id}';
          final isFiltered = controller.searchArtistFilters.any(
            (f) => f.id == artistKey,
          );
          final displayName = user.name.isEmpty ? 'UID ${user.id}' : user.name;
          final previews = <({String url, Color top, Color bottom})>[
            for (final url in user.sampleIllustUrls.take(6))
              if (url.isNotEmpty)
                (
                  url: url,
                  top: scheme.surfaceContainerHighest,
                  bottom: scheme.surfaceContainer,
                ),
          ];
          if (previews.isEmpty) {
            for (final art in [
              ...fallbackArtworks,
              ...controller.knownArtworksPool,
            ]) {
              if (art.artistId == artistKey) {
                previews.add((
                  url: art.previewUrl,
                  top: art.topColor,
                  bottom: art.bottomColor,
                ));
                if (previews.length >= 6) break;
              }
            }
          }
          return VenireRecommendedCreatorCard(
            name: displayName,
            width: double.infinity,
            serviceLabel: user.account.isNotEmpty
                ? '@${user.account}'
                : 'UID ${user.id}',
            avatar: PtiloAvatarImage(
              url: user.avatarUrl,
              name: displayName,
              client: controller.client,
              size: 34,
            ),
            trailing: FilledButton.tonal(
              onPressed: () => onFilterByArtist(artistKey, displayName),
              style: FilledButton.styleFrom(
                shape: const StadiumBorder(),
                visualDensity: VisualDensity.compact,
                padding: const EdgeInsets.symmetric(
                  horizontal: 10,
                  vertical: 4,
                ),
                minimumSize: const Size(0, 30),
                backgroundColor: isFiltered ? scheme.primaryContainer : null,
              ),
              child: Text(isFiltered ? '已限定' : '限定作品'),
            ),
            onTapArtist: () => onOpenArtist(artistKey, displayName),
            onTapPreview: (_) => onOpenArtist(artistKey, displayName),
            emptyPreviewLabel: '点击进入画师主页浏览作品',
            previewChildren: [
              for (final item in previews)
                PtiloAsyncImage(
                  url: item.url,
                  client: controller.client,
                  fit: BoxFit.cover,
                  isThumbnail: true,
                  decodeLogicalWidth: 220,
                  fallbackTopColor: item.top,
                  fallbackBottomColor: item.bottom,
                ),
            ],
          );
        }, childCount: users.length),
      );
    }

    // 离线预览模式回退：按本地作品聚合画师并展示代表作预览图
    final grouped = <String, List<PtiloArtworkItem>>{};
    for (final art in fallbackArtworks) {
      grouped.putIfAbsent(art.artistId, () => []).add(art);
    }
    final entries = grouped.entries.toList(growable: false);
    if (entries.isEmpty) {
      return const SliverToBoxAdapter(
        child: Padding(
          padding: EdgeInsets.all(24),
          child: Center(child: Text('暂无匹配的画师结果')),
        ),
      );
    }

    return SliverGrid(
      gridDelegate: const SliverGridDelegateWithMaxCrossAxisExtent(
        maxCrossAxisExtent: 380,
        mainAxisSpacing: 10,
        crossAxisSpacing: 10,
        mainAxisExtent: 214,
      ),
      delegate: SliverChildBuilderDelegate((context, idx) {
        final works = entries[idx].value;
        final lead = works.first;
        final isFiltered = controller.searchArtistFilters.any(
          (f) => f.id == lead.artistId,
        );
        return VenireRecommendedCreatorCard(
          name: lead.artistName,
          width: double.infinity,
          serviceLabel: '${works.length} 份相关作品',
          avatar: PtiloAvatarImage(
            url: lead.authorAvatarUrl,
            name: lead.artistName,
            client: controller.client,
            size: 34,
          ),
          trailing: FilledButton.tonal(
            onPressed: () => onFilterByArtist(lead.artistId, lead.artistName),
            style: FilledButton.styleFrom(
              shape: const StadiumBorder(),
              visualDensity: VisualDensity.compact,
              padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
              minimumSize: const Size(0, 30),
              backgroundColor: isFiltered ? scheme.primaryContainer : null,
            ),
            child: Text(isFiltered ? '已限定' : '限定作品'),
          ),
          onTapArtist: () => onOpenArtist(lead.artistId, lead.artistName),
          onTapPreview: (_) => onOpenArtist(lead.artistId, lead.artistName),
          previewChildren: [
            for (final work in works.take(6))
              PtiloAsyncImage(
                url: work.previewUrl,
                client: controller.client,
                fit: BoxFit.cover,
                isThumbnail: true,
                decodeLogicalWidth: 220,
                fallbackTopColor: work.topColor,
                fallbackBottomColor: work.bottomColor,
              ),
          ],
        );
      }, childCount: entries.length),
    );
  }
}

/// 真实 Pixiv 小说搜索结果列表（对接 `search.novels` RPC）。
class PtiloSearchNovelResultsSliver extends StatelessWidget {
  const PtiloSearchNovelResultsSliver({
    super.key,
    required this.novels,
    required this.controller,
    required this.onOpenNovel,
    required this.onSearchTag,
  });

  final List<PtiloArtworkItem> novels;
  final PtiloWorkspaceController controller;
  final ValueChanged<PtiloArtworkItem> onOpenNovel;
  final ValueChanged<String> onSearchTag;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;

    if (novels.isEmpty) {
      return const SliverToBoxAdapter(
        child: Padding(
          padding: EdgeInsets.all(24),
          child: Center(child: Text('暂无匹配的小说结果')),
        ),
      );
    }

    return SliverList.separated(
      itemCount: novels.length,
      separatorBuilder: (_, _) => const SizedBox(height: 10),
      itemBuilder: (context, idx) {
        final novel = novels[idx];
        return M3ECard(
          variant: M3ECardVariant.filled,
          borderRadius: BorderRadius.circular(20),
          elevation: 0,
          color: scheme.surfaceContainerLow,
          onPressed: () => onOpenNovel(novel),
          child: Padding(
            padding: const EdgeInsets.all(12),
            child: Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                ClipRRect(
                  borderRadius: BorderRadius.circular(12),
                  child: SizedBox(
                    width: 68,
                    height: 92,
                    child: PtiloAsyncImage(
                      url: novel.previewUrl,
                      client: controller.client,
                      fit: BoxFit.cover,
                      isThumbnail: true,
                      decodeLogicalWidth: 80,
                      fallbackTopColor: novel.topColor,
                      fallbackBottomColor: novel.bottomColor,
                    ),
                  ),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        novel.title,
                        maxLines: 2,
                        overflow: TextOverflow.ellipsis,
                        style: tt.titleSmall?.copyWith(
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                      const SizedBox(height: 4),
                      Text(
                        '${novel.artistName} · 收藏 ${novel.bookmarkCount}',
                        style: tt.labelSmall?.copyWith(
                          color: scheme.onSurfaceVariant,
                        ),
                      ),
                      if (novel.tags.isNotEmpty) ...[
                        const SizedBox(height: 6),
                        Wrap(
                          spacing: 4,
                          runSpacing: 4,
                          children: [
                            for (final tag in novel.tags.take(4))
                              VenireSelectablePill(
                                selected: false,
                                label: '#$tag',
                                minHeight: 28,
                                padding: const EdgeInsets.symmetric(
                                  horizontal: 10,
                                  vertical: 4,
                                ),
                                onTap: () => onSearchTag(tag),
                              ),
                          ],
                        ),
                      ],
                    ],
                  ),
                ),
              ],
            ),
          ),
        );
      },
    );
  }
}

/// 空搜索结果态卡片（支持日期筛选快捷清除与一键返回小组件看板）。
class PtiloSearchEmptyStateCard extends StatelessWidget {
  const PtiloSearchEmptyStateCard({
    super.key,
    required this.onBackToBoard,
    this.activeDateRangeLabel,
    this.activeFilterCount = 0,
    this.onClearDateFilter,
    this.onOpenFilter,
  });

  final VoidCallback onBackToBoard;
  final String? activeDateRangeLabel;
  final int activeFilterCount;
  final VoidCallback? onClearDateFilter;
  final VoidCallback? onOpenFilter;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final msg = ptiloSettingTranslations(context).searchDatePreview;
    return M3ECard(
      key: const ValueKey('ptilo_search_empty_card'),
      variant: M3ECardVariant.filled,
      borderRadius: BorderRadius.circular(24),
      elevation: 0,
      color: scheme.surfaceContainerLow,
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 20, vertical: 28),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            GlyphIcon(
              AppGlyphs.searchOff,
              size: 36,
              color: scheme.onSurfaceVariant,
            ),
            const SizedBox(height: 10),
            Text(
              msg.emptyTitle,
              style: tt.titleSmall?.copyWith(fontWeight: FontWeight.w700),
            ),
            const SizedBox(height: 6),
            Text(
              activeDateRangeLabel != null
                  ? msg.emptyWithDateRange(range: activeDateRangeLabel!)
                  : msg.emptySubtitle,
              textAlign: TextAlign.center,
              style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
            ),
            const SizedBox(height: 14),
            Wrap(
              spacing: 8,
              runSpacing: 8,
              alignment: WrapAlignment.center,
              children: [
                if (onClearDateFilter != null)
                  FilledButton.icon(
                    key: const ValueKey('ptilo_search_empty_clear_date_btn'),
                    onPressed: onClearDateFilter,
                    icon: const GlyphIcon(AppGlyphs.calendar, size: 16),
                    label: Text(msg.clearDateFilter),
                  ),
                if (onOpenFilter != null &&
                    (activeFilterCount > 0 || activeDateRangeLabel != null))
                  FilledButton.tonalIcon(
                    key: const ValueKey('ptilo_search_empty_open_filter_btn'),
                    onPressed: onOpenFilter,
                    icon: const GlyphIcon(AppGlyphs.sliders, size: 16),
                    label: Text(msg.adjustFilters),
                  ),
                FilledButton.tonalIcon(
                  onPressed: onBackToBoard,
                  icon: const GlyphIcon(AppGlyphs.dashboard, size: 16),
                  label: Text(msg.backToBoard),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}

/// 搜索页顶部「搜索 / 本地」连接式胶囊 Tab + 加载指示 + 保存到气泡 / 自定义动作组行。
class PtiloSearchTopTabsRow extends StatelessWidget {
  const PtiloSearchTopTabsRow({
    super.key,
    required this.isLocalTab,
    required this.isCompact,
    required this.showResultsMode,
    required this.isExternalSource,
    required this.loadingSearch,
    required this.onSelectLocalTab,
    this.onSaveToBubble,
    this.isSavedInBubble = false,
    this.bubbleActions,
    this.headerConfig,
    this.actionSpecs = const [],
    this.onOpenCustomize,
    this.translateAction,
  });

  final bool isLocalTab;
  final bool isCompact;
  final bool showResultsMode;
  final bool isExternalSource;
  final bool loadingSearch;
  final ValueChanged<bool> onSelectLocalTab;
  final VoidCallback? onSaveToBubble;
  final bool isSavedInBubble;
  final Widget? bubbleActions;
  final PtiloTopBarZoneConfig? headerConfig;
  final List<PtiloHeaderActionSpec> actionSpecs;
  final VoidCallback? onOpenCustomize;
  final Widget? translateAction;

  @override
  Widget build(BuildContext context) {
    final isCompactResults = isCompact && showResultsMode;
    final useCustomizable =
        headerConfig != null || actionSpecs.isNotEmpty || onOpenCustomize != null;
    final tabHeight = isCompactResults
        ? kPtiloCompactConnectedTabHeight
        : kPtiloConnectedTabHeight;
    final buttonSize =
        isCompactResults ? ConnectedButtonSize.xs : ConnectedButtonSize.s;

    if (!useCustomizable) {
      final topTabs = ConnectedButtonGroup.singleSelect<bool>(
        key: const ValueKey('ptilo_search_top_tabs'),
        equalWidth: true,
        size: buttonSize,
        height: tabHeight,
        selected: isLocalTab,
        options: const [
          ConnectedButtonOption<bool>(
            value: false,
            icon: GlyphIcon(AppGlyphs.search, size: 18),
            label: Text('搜索'),
          ),
          ConnectedButtonOption<bool>(
            value: true,
            icon: GlyphIcon(AppGlyphs.viewAgenda, fill: 1.0, size: 18),
            label: Text('本地'),
          ),
        ],
        onChanged: onSelectLocalTab,
      );
      return Row(
        children: [
          if (isCompact && !showResultsMode)
            Expanded(child: topTabs)
          else
            Expanded(
              child: Align(
                alignment: Alignment.centerLeft,
                child: ConstrainedBox(
                  constraints: BoxConstraints(
                    maxWidth: isCompactResults ? 226 : 320,
                  ),
                  child: topTabs,
                ),
              ),
            ),
          if (loadingSearch) ...[
            if (isCompact && !showResultsMode) const SizedBox(width: 8),
            const SizedBox(
              width: 18,
              height: 18,
              child: FittedBox(child: M3EProgressIndicator.circular()),
            ),
          ],
          if (translateAction != null) ...[
            const SizedBox(width: 8),
            translateAction!,
          ],
          if (showResultsMode && onSaveToBubble != null) ...[
            const SizedBox(width: 8),
            VenireSelectablePill(
              key: const ValueKey('ptilo_search_save_bubble_btn'),
              selected: isSavedInBubble,
              icon: isSavedInBubble
                  ? Icons.check_circle_outline_rounded
                  : Icons.bubble_chart_outlined,
              label: isSavedInBubble
                  ? '已在气泡'
                  : (isCompact ? '存为气泡' : '保存到气泡'),
              minHeight: isCompact ? 32 : 40,
              onTap: onSaveToBubble!,
            ),
          ],
          if (bubbleActions != null) ...[
            const SizedBox(width: 6),
            bubbleActions!,
          ],
        ],
      );
    }

    final cfg = headerConfig ?? PtiloTopBarZoneConfig.globalDefault;
    final topTabs = KeyedSubtree(
      key: const ValueKey('ptilo_search_top_tabs'),
      child: PtiloAdaptiveSegmentedTabs<bool>(
        options: [
          PtiloHeaderTabOption<bool>(
            value: false,
            label: '搜索',
            iconBuilder: (_) => const GlyphIcon(AppGlyphs.search, size: 18),
          ),
          PtiloHeaderTabOption<bool>(
            value: true,
            label: '本地',
            iconBuilder: (_) => const GlyphIcon(AppGlyphs.viewAgenda, fill: 1.0, size: 18),
          ),
        ],
        selected: isLocalTab,
        onChanged: onSelectLocalTab,
        mode: cfg.tabDisplayMode,
        size: buttonSize,
        height: tabHeight,
      ),
    );

    final rawActionGroup = PtiloCustomizableActionGroup(
      specs: actionSpecs,
      rules: cfg.pageActions,
      onOpenCustomize: onOpenCustomize,
      size: buttonSize,
      height: tabHeight,
      autoOverflow: cfg.pageActions.isEmpty,
      maxVisibleItems: cfg.pageActions.isEmpty
          ? (isCompact && bubbleActions != null
                ? 0
                : (isCompact ? 1 : null))
          : null,
    );
    final actionGroup = cfg.pageActions.isNotEmpty
        ? SingleChildScrollView(
            scrollDirection: Axis.horizontal,
            child: rawActionGroup,
          )
        : rawActionGroup;

    final hasTrailing = actionSpecs.isNotEmpty ||
        onOpenCustomize != null ||
        bubbleActions != null ||
        loadingSearch ||
        translateAction != null;

    final trailingRow = Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        if (loadingSearch) ...[
          const SizedBox(
            width: 18,
            height: 18,
            child: FittedBox(child: M3EProgressIndicator.circular()),
          ),
          const SizedBox(width: 8),
        ],
        if (translateAction != null) ...[
          translateAction!,
          const SizedBox(width: 6),
        ],
        Flexible(child: actionGroup),
        if (bubbleActions != null) ...[
          const SizedBox(width: 6),
          bubbleActions!,
        ],
      ],
    );

    final content = cfg.mergeHeaderRows
        ? LayoutBuilder(
            builder: (context, constraints) {
              final maxTrailingWidth = constraints.hasBoundedWidth
                  ? (constraints.maxWidth - 72).clamp(0.0, constraints.maxWidth)
                  : double.infinity;
              return Row(
                children: [
                  Expanded(
                    child: Align(
                      alignment: AlignmentDirectional.centerStart,
                      child: SingleChildScrollView(
                        scrollDirection: Axis.horizontal,
                        child: topTabs,
                      ),
                    ),
                  ),
                  if (hasTrailing) ...[
                    const SizedBox(width: 6),
                    ConstrainedBox(
                      constraints: BoxConstraints(maxWidth: maxTrailingWidth),
                      child: SingleChildScrollView(
                        scrollDirection: Axis.horizontal,
                        child: trailingRow,
                      ),
                    ),
                  ],
                ],
              );
            },
          )
        : VenireAdaptiveMergeBar(
            primary: SingleChildScrollView(
              scrollDirection: Axis.horizontal,
              child: topTabs,
            ),
            secondary: !hasTrailing ? null : trailingRow,
            mergeRows: false,
          );

    if (onOpenCustomize == null) return content;
    return GestureDetector(
      behavior: HitTestBehavior.translucent,
      onLongPress: onOpenCustomize,
      onSecondaryTap: onOpenCustomize,
      child: content,
    );
  }
}
