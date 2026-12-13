import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_feed_density_popover.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/discover/ptilo_social_feed_layout.dart';
import 'package:ptilo_flutter/features/me/ptilo_me_widgets.dart';
import 'package:ptilo_flutter/features/search/ptilo_collection_filter_bar.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_host.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

/// 独立的「收件 · 稍后再看」分拣页面：
/// - 专为待处理队列设计：支持「收件整理（单行分拣卡）」与「画廊网格」双视图；
/// - 每条收件提供一键「收藏 / 转入留存 / 下载 / 已处理移出」操作，无需逐个点进详情页。
class PtiloWatchLaterView extends StatefulWidget {
  const PtiloWatchLaterView({
    super.key,
    required this.controller,
    required this.onOpenDetail,
    this.onOpenArtist,
    this.settingsStore,
    this.showBackButton = false,
    this.onBack,
    this.onSync,
    this.onOpenSettings,
    this.onOpenSearch,
    this.onSubmitSearch,
    this.onOpenQuickReview,
    this.topBarBubble,
  });

  final PtiloWorkspaceController controller;
  final ValueChanged<PtiloArtworkItem> onOpenDetail;
  final void Function(String artistId, String artistName)? onOpenArtist;
  final PtiloSettingsStore? settingsStore;
  final bool showBackButton;
  final VoidCallback? onBack;
  final VoidCallback? onSync;
  final VoidCallback? onOpenSettings;
  final VoidCallback? onOpenSearch;
  final ValueChanged<String>? onSubmitSearch;
  final VoidCallback? onOpenQuickReview;
  final Widget? topBarBubble;

  @override
  State<PtiloWatchLaterView> createState() => _PtiloWatchLaterViewState();
}

class _PtiloWatchLaterViewState extends State<PtiloWatchLaterView> {
  final TextEditingController _searchController = TextEditingController();
  final _layoutBtnKey = GlobalKey();
  String _searchQuery = '';
  String _sort = 'recent';
  int _viewMode = 0; // 0: 收件整理列表, 1: 画廊网格

  @override
  void dispose() {
    _searchController.dispose();
    super.dispose();
  }

  List<PtiloArtworkItem> _asArtworks(PtiloWorkspaceController c) {
    return [
      for (final item in c.watchLaterItems)
        c.knownArtworksPool.firstWhere(
          (a) =>
              a.numericId == item.workId &&
              c.sourceCapabilities.isPixivBacked(a.sourceId),
          orElse: () => PtiloArtworkItem(
            id: item.workId.toString(),
            title: item.title,
            translatedTitle: item.title,
            artistId: 'artist:${item.authorName}',
            artistName: item.authorName,
            translatedArtistName: item.authorName,
            width: 900,
            height: 1200,
            pageCount: 1,
            bookmarkCount: 0,
            tags: const [],
            topColor: const Color(0xFFB4E3EA),
            bottomColor: const Color(0xFF6DA6B0),
            artistStatus: const ArtistStatusSnapshot(
              state: ArtistRelationshipState.neutral,
            ),
            previewUrl: item.coverUrl,
          ),
        ),
    ];
  }

  List<PtiloArtworkItem> _filterAndSort(
    PtiloWorkspaceController c,
    List<PtiloArtworkItem> source,
  ) {
    final q = _searchQuery.trim().toLowerCase();
    final list = source.where((a) {
      if (q.isEmpty) return true;
      return a.title.toLowerCase().contains(q) ||
          a.artistName.toLowerCase().contains(q) ||
          a.id.toLowerCase().contains(q) ||
          a.tags.any((tag) => tag.toLowerCase().contains(q));
    }).toList();
    if (_sort == 'bookmarks') {
      list.sort((a, b) => b.bookmarkCount.compareTo(a.bookmarkCount));
    } else if (_sort == 'artist') {
      list.sort((a, b) => a.artistName.compareTo(b.artistName));
    }
    return c.filterCollectionWithUnified(
      scope: 'library',
      scopeKey: 'library:watch_later',
      items: list,
    );
  }

  Future<void> _moveAllToKeep(
    PtiloWorkspaceController c,
    List<PtiloArtworkItem> items,
  ) async {
    var added = 0;
    for (final art in items) {
      if (!c.keptIds.contains(art.numericId)) {
        await c.toggleKeep(art);
        added++;
      }
    }
    if (!mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text(
          added > 0 ? '已将 $added 件作品转入本地留存' : '当前列表作品均已在本地留存中',
        ),
      ),
    );
  }

  Future<void> _confirmClearInbox(
    PtiloWorkspaceController c,
    List<PtiloArtworkItem> items,
  ) async {
    final confirmed = await showVenireDialog<bool>(
      context: context,
      title: '清空当前收件？',
      icon: Icons.delete_sweep_outlined,
      maxWidth: 400,
      builder: (ctx) => Text(
        '将移出当前列表中的 ${items.length} 件稍后再看作品（不会影响已收藏或本地留存的作品）。',
        style: Theme.of(ctx).textTheme.bodyMedium?.copyWith(
          color: Theme.of(ctx).colorScheme.onSurfaceVariant,
        ),
      ),
      actionsBuilder: (ctx) => [
        M3EButton.text(
          size: M3EButtonSize.sm,
          onPressed: () => Navigator.of(ctx).pop(false),
          child: Text(t.ptilo.cancel),
        ),
        M3EButton.filled(
          shape: M3EButtonShape.round,
          size: M3EButtonSize.sm,
          onPressed: () => Navigator.of(ctx).pop(true),
          child: const Text('清空'),
        ),
      ],
    );
    if (confirmed != true) return;
    for (final art in List<PtiloArtworkItem>.of(items)) {
      await c.toggleWatchLater(art);
    }
  }

  @override
  Widget build(BuildContext context) {
    final store = widget.settingsStore;
    if (store == null) return _buildContent(context);
    return ListenableBuilder(
      listenable: Listenable.merge([widget.controller, store]),
      builder: (context, _) => _buildContent(context),
    );
  }

  Widget _buildContent(BuildContext context) {
    final c = widget.controller;
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final isPhone = VenireViewportScope.isCompactOf(context);
    final padH = isPhone ? 12.0 : 22.0;

    final allWorks = _asArtworks(c);
    final filtered = _filterAndSort(c, allWorks);
    final hasBrandHost =
        widget.onSync != null ||
        widget.onOpenSettings != null ||
        widget.topBarBubble != null;
    final showBrandBack = isPhone && hasBrandHost;

    final titleLeading = Padding(
      padding: const EdgeInsetsDirectional.only(end: 8),
      child: PtiloWorkspaceTitleAnchor(
        child: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            M3EShapeContainer(
              kind: M3EShapeKind.clover4Leaf,
              width: 28,
              height: 28,
              color: scheme.tertiaryContainer,
              child: GlyphIcon(
                AppGlyphs.clock,
                fill: 1.0,
                size: 16,
                color: scheme.onTertiaryContainer,
              ),
            ),
            const SizedBox(width: 8),
            Flexible(
              child: Text(
                '收件 · ${t.ptilo.watch_later}',
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: (isPhone ? textTheme.titleMedium : textTheme.titleLarge)
                    ?.copyWith(fontWeight: FontWeight.w700),
              ),
            ),
            const SizedBox(width: 8),
            Container(
              padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 2),
              decoration: BoxDecoration(
                color: scheme.tertiaryContainer,
                borderRadius: BorderRadius.circular(999),
              ),
              child: Text(
                '${filtered.length} 待处理',
                style: textTheme.labelSmall?.copyWith(
                  color: scheme.onTertiaryContainer,
                  fontWeight: FontWeight.w700,
                ),
              ),
            ),
          ],
        ),
      ),
    );

    final viewTabs = <PtiloHeaderTabOption<int>>[
      PtiloHeaderTabOption<int>(
        value: 0,
        key: const ValueKey('ptilo_watch_later_triage_tab'),
        label: '收件整理',
        iconBuilder: (_) => const GlyphIcon(AppGlyphs.layoutList),
      ),
      PtiloHeaderTabOption<int>(
        value: 1,
        key: const ValueKey('ptilo_watch_later_grid_tab'),
        label: '画廊视图',
        iconBuilder: (_) => const GlyphIcon(AppGlyphs.dashboard),
      ),
    ];

    final actionSpecs = <PtiloHeaderActionSpec>[
      if (filtered.isNotEmpty) ...[
        PtiloHeaderActionSpec(
          id: 'keepAllWatchLater',
          label: '全部转入留存',
          buttonLabel: isPhone ? null : const Text('全部转留存'),
          icon: const GlyphIcon(AppGlyphs.box, size: 17),
          defaultPlacement: PtiloHeaderItemPlacement.visible,
          onPressed: () => _moveAllToKeep(c, filtered),
        ),
        PtiloHeaderActionSpec(
          id: 'downloadAllWatchLater',
          label: '全部下载',
          buttonLabel: isPhone ? null : const Text('全部下载'),
          icon: const GlyphIcon(AppGlyphs.download, size: 17),
          defaultPlacement: isPhone
              ? PtiloHeaderItemPlacement.overflow
              : PtiloHeaderItemPlacement.visible,
          onPressed: () {
            for (final art in filtered) {
              c.enqueueDownload(art);
            }
            ScaffoldMessenger.of(context).showSnackBar(
              SnackBar(content: Text('已将 ${filtered.length} 件待看作品加入下载队列')),
            );
          },
        ),
        PtiloHeaderActionSpec(
          id: 'clearWatchLater',
          label: '清空收件',
          icon: const GlyphIcon(AppGlyphs.delete, size: 17),
          defaultPlacement: PtiloHeaderItemPlacement.overflow,
          onPressed: () => _confirmClearInbox(c, filtered),
        ),
      ],
      if (_viewMode == 1)
        PtiloHeaderActionSpec(
          id: 'layout',
          key: _layoutBtnKey,
          label: '切换布局',
          icon: const Icon(Icons.dashboard_rounded, size: 18),
          defaultPlacement: PtiloHeaderItemPlacement.overflow,
          onPressed: () => c.setLayoutModeFor(
            'watchLater',
            c.layoutModeFor('watchLater').nextSelectable,
          ),
          onLongPressAnchored: (_) {
            final store =
                widget.settingsStore ??
                PtiloCardSettingsScope.storeOf(context) ??
                PtiloSettingsStore(client: c.client);
            showPtiloFeedDensityPopover(
              context: context,
              anchorOf: () {
                final box = _layoutBtnKey.currentContext?.findRenderObject();
                if (box is! RenderBox || !box.hasSize) return null;
                return box.localToGlobal(Offset.zero) & box.size;
              },
              controller: c,
              store: store,
              destination: 'watchLater',
            );
          },
        ),
      PtiloHeaderActionSpec(
        id: 'refresh',
        label: t.ptilo.refresh,
        icon: const GlyphIcon(AppGlyphs.refresh, size: 18),
        defaultPlacement: PtiloHeaderItemPlacement.overflow,
        onPressed: () => c.hydrateFromBackend(),
      ),
    ];

    void handleOpenArtist(String artistId, String artistName) {
      if (widget.onOpenArtist != null) {
        widget.onOpenArtist!(artistId, artistName);
      } else {
        c.openArtistBubble(artistId, artistName);
      }
    }

    return CustomScrollView(
      key: const PageStorageKey<String>('ptilo_watch_later_standalone_scroll'),
      slivers: [
        SliverPadding(
          padding: EdgeInsets.fromLTRB(padH, isPhone ? 10 : kPtiloDesktopHeaderInset, padH, 10),
          sliver: SliverToBoxAdapter(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                PtiloTopBarPageHost<int>(
                  pageId: PtiloTopBarPageIds.watchLater,
                  settingsStore: widget.settingsStore,
                  showBrandBar: showBrandBack,
                  showBackButton: widget.showBackButton,
                  onBack: widget.onBack,
                  brandTitle: '收件 · ${t.ptilo.watch_later}',
                  sectionHeaderTitle: '收件 · ${t.ptilo.watch_later}',
                  supportsMergeRows: false,
                  topBarBubble: widget.topBarBubble,
                  onSync: widget.onSync,
                  onOpenSettings: widget.onOpenSettings,
                  onOpenSearch: widget.onOpenSearch,
                  onSubmitSearch: widget.onSubmitSearch,
                  onOpenQuickReview: widget.onOpenQuickReview,
                  onRefresh: () => c.hydrateFromBackend(),
                  desktopLeading: titleLeading,
                  tabs: viewTabs,
                  selectedTab: _viewMode,
                  onTabChanged: (next) => setState(() => _viewMode = next),
                  pageActionSpecs: actionSpecs,
                  actionSize: ConnectedButtonSize.xs,
                  actionHeight: 36,
                ),
                const SizedBox(height: 10),
                Row(
                  children: [
                    Expanded(
                      child: TextField(
                        key: const ValueKey('ptilo_watch_later_search_input'),
                        controller: _searchController,
                        onChanged: (v) => setState(() => _searchQuery = v),
                        decoration: InputDecoration(
                          isDense: true,
                          hintText: '在收件中搜索作品 / 画师 / 标签...',
                          prefixIcon: const GlyphIcon(
                            AppGlyphs.search,
                            size: 18,
                          ),
                          suffixIcon: _searchQuery.isEmpty
                              ? null
                              : IconButton(
                                  icon: const GlyphIcon(
                                    AppGlyphs.close,
                                    size: 16,
                                  ),
                                  onPressed: () {
                                    _searchController.clear();
                                    setState(() => _searchQuery = '');
                                  },
                                ),
                        ),
                      ),
                    ),
                    const SizedBox(width: 8),
                    PtiloCollectionFilterButton(
                      controller: c,
                      scopeKey: 'library:watch_later',
                      title: t.ptilo.watch_later,
                      totalCount: allWorks.length,
                      compact: isPhone,
                    ),
                    if (!isPhone) ...[
                      const SizedBox(width: 8),
                      ConnectedButtonGroup.singleSelect<String>(
                        size: ConnectedButtonSize.s,
                        selected: _sort,
                        onChanged: (next) => setState(() => _sort = next),
                        options: const [
                          ConnectedButtonOption<String>(
                            value: 'recent',
                            label: Text('最新加入'),
                          ),
                          ConnectedButtonOption<String>(
                            value: 'bookmarks',
                            label: Text('按热度'),
                          ),
                          ConnectedButtonOption<String>(
                            value: 'artist',
                            label: Text('按画师'),
                          ),
                        ],
                      ),
                    ],
                  ],
                ),
                if (c.collectionFilterFor('library:watch_later').isActive) ...[
                  const SizedBox(height: 8),
                  PtiloCollectionActiveFilterChips(
                    controller: c,
                    scopeKey: 'library:watch_later',
                    totalCount: allWorks.length,
                    filteredCount: filtered.length,
                  ),
                ],
              ],
            ),
          ),
        ),
        SliverPadding(
          padding: EdgeInsets.fromLTRB(padH, 0, padH, 96),
          sliver: filtered.isEmpty
              ? SliverFillRemaining(
                  hasScrollBody: false,
                  child: PtiloExpressiveEmptyCard(
                    title: _searchQuery.isNotEmpty
                        ? '收件中无匹配作品'
                        : '收件箱已清空',
                    subtitle: _searchQuery.isNotEmpty
                        ? '清空搜索或筛选条件后重试'
                        : '浏览作品时点击「稍后再看」即可暂存到这里统一分拣。',
                    actionLabel: _searchQuery.isNotEmpty ? '清空搜索' : null,
                    onAction: _searchQuery.isNotEmpty
                        ? () {
                            _searchController.clear();
                            setState(() => _searchQuery = '');
                          }
                        : null,
                  ),
                )
              : _viewMode == 0
              ? SliverList.builder(
                  itemCount: filtered.length,
                  itemBuilder: (context, index) {
                    final art = filtered[index];
                    final isBookmarked = c.bookmarkedIds.contains(art.id);
                    final isKept = c.keptIds.contains(art.numericId);
                    return _WatchLaterTriageRow(
                      artwork: art,
                      client: c.client,
                      isBookmarked: isBookmarked,
                      isKept: isKept,
                      compact: isPhone,
                      onOpenDetail: () => widget.onOpenDetail(art),
                      onOpenArtist: () =>
                          handleOpenArtist(art.artistId, art.artistName),
                      onToggleBookmark: () => c.toggleBookmark(art),
                      onToggleKeep: () => c.toggleKeep(art),
                      onDownload: () => c.enqueueDownload(art),
                      onMarkDone: () => c.toggleWatchLater(art),
                    );
                  },
                )
              : SliverLayoutBuilder(
                  builder: (context, constraints) {
                    final spacing = resolvePtiloGridSpacing(context);
                    final width = constraints.crossAxisExtent;
                    final layout = c.layoutModeFor('watchLater');
                    final cols = resolvePtiloWaterfallColumns(
                      context,
                      width: width,
                      layoutMode: layout,
                      densityOffset: c.densityOffset,
                    );
                    return PtiloSliverMasonryGrid<PtiloArtworkItem>(
                      items: filtered,
                      columnCount: cols,
                      mainAxisSpacing: spacing,
                      crossAxisSpacing: spacing,
                      allowHorizontalMode: true,
                      itemBuilder: (context, art, _) {
                        return Stack(
                          children: [
                            PtiloOverlayArtworkCard(
                              artwork: art,
                              onOpenInBubble: () => c.pinArtworkToBubble(art),
                              client: c.client,
                              sourcePrefix: 'watch_later',
                              bookmarkCue: c.bookmarkCue,
                              bookmarked: c.bookmarkedIds.contains(art.id),
                              isKept: c.keptIds.contains(art.numericId),
                              infoStyle: c.cardInfoStyle,
                              enableMultiCarousel: c.masonryMultiImageCarousel,
                              enableDragFollow: c.cardDragFollow,
                              aspectRatio: computePtiloAspectRatio(
                                width: art.width,
                                height: art.height,
                                mode: layout == PtiloFeedLayoutMode.grid
                                    ? PtiloCardAspectMode.square
                                    : c.cardAspectMode,
                              ),
                              favoriteTags: c.favoriteTags,
                              blockedTags: c.mutedTags.toSet(),
                              onOpenDetail: () => widget.onOpenDetail(art),
                              onToggleBookmark: () => c.toggleBookmark(art),
                              onOpenArtist: () =>
                                  handleOpenArtist(art.artistId, art.artistName),
                              onQuickDownload: () => c.enqueueDownload(art),
                            ),
                            Positioned(
                              top: 8,
                              right: 8,
                              child: Material(
                                color: Colors.black.withValues(alpha: 0.56),
                                shape: const CircleBorder(),
                                child: InkWell(
                                  customBorder: const CircleBorder(),
                                  onTap: () => c.toggleWatchLater(art),
                                  child: const Tooltip(
                                    message: '已处理并移出收件',
                                    child: SizedBox(
                                      width: 28,
                                      height: 28,
                                      child: Icon(
                                        Icons.check_rounded,
                                        size: 16,
                                        color: Colors.white,
                                      ),
                                    ),
                                  ),
                                ),
                              ),
                            ),
                          ],
                        );
                      },
                    );
                  },
                ),
        ),
      ],
    );
  }
}

class _WatchLaterTriageRow extends StatelessWidget {
  const _WatchLaterTriageRow({
    required this.artwork,
    required this.client,
    required this.isBookmarked,
    required this.isKept,
    required this.compact,
    required this.onOpenDetail,
    required this.onOpenArtist,
    required this.onToggleBookmark,
    required this.onToggleKeep,
    required this.onDownload,
    required this.onMarkDone,
  });

  final PtiloArtworkItem artwork;
  final PtiloCoreClient client;
  final bool isBookmarked;
  final bool isKept;
  final bool compact;
  final VoidCallback onOpenDetail;
  final VoidCallback onOpenArtist;
  final VoidCallback onToggleBookmark;
  final VoidCallback onToggleKeep;
  final VoidCallback onDownload;
  final VoidCallback onMarkDone;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;

    return VenireSurfaceCard(
      padding: EdgeInsets.symmetric(
        horizontal: compact ? 10 : 12,
        vertical: compact ? 8 : 10,
      ),
      margin: const EdgeInsets.only(bottom: 8),
      child: InkWell(
        borderRadius: BorderRadius.circular(14),
        onTap: onOpenDetail,
        child: Row(
          children: [
            ClipRRect(
              borderRadius: BorderRadius.circular(12),
              child: SizedBox(
                width: compact ? 52 : 60,
                height: compact ? 52 : 60,
                child: PtiloAsyncImage(
                  url: artwork.previewUrl,
                  client: client,
                  fit: BoxFit.cover,
                  isThumbnail: true,
                  decodeLogicalWidth: 72,
                  fallbackIcon: Icons.schedule_rounded,
                ),
              ),
            ),
            const SizedBox(width: 12),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                mainAxisSize: MainAxisSize.min,
                children: [
                  Text(
                    artwork.title,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: textTheme.titleSmall?.copyWith(
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                  const SizedBox(height: 3),
                  Row(
                    children: [
                      Flexible(
                        child: GestureDetector(
                          onTap: onOpenArtist,
                          child: Text(
                            artwork.artistName,
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: textTheme.bodySmall?.copyWith(
                              color: scheme.primary,
                              fontWeight: FontWeight.w600,
                            ),
                          ),
                        ),
                      ),
                      Text(
                        ' · ${artwork.pageCount}P · ID ${artwork.id}',
                        style: textTheme.bodySmall?.copyWith(
                          color: scheme.onSurfaceVariant,
                        ),
                      ),
                    ],
                  ),
                ],
              ),
            ),
            const SizedBox(width: 6),
            IconButton(
              visualDensity: VisualDensity.compact,
              tooltip: isBookmarked ? '取消收藏' : '加入收藏',
              onPressed: onToggleBookmark,
              icon: GlyphIcon(
                AppGlyphs.bookmark,
                fill: isBookmarked ? 1.0 : 0.0,
                size: 18,
                color: isBookmarked ? scheme.primary : scheme.onSurfaceVariant,
              ),
            ),
            IconButton(
              visualDensity: VisualDensity.compact,
              tooltip: isKept ? '移出本地留存' : '转入本地留存',
              onPressed: onToggleKeep,
              icon: GlyphIcon(
                AppGlyphs.box,
                fill: isKept ? 1.0 : 0.0,
                size: 18,
                color: isKept ? scheme.secondary : scheme.onSurfaceVariant,
              ),
            ),
            if (!compact)
              IconButton(
                visualDensity: VisualDensity.compact,
                tooltip: '加入下载队列',
                onPressed: onDownload,
                icon: GlyphIcon(
                  AppGlyphs.download,
                  size: 18,
                  color: scheme.onSurfaceVariant,
                ),
              ),
            IconButton.filledTonal(
              visualDensity: VisualDensity.compact,
              constraints: const BoxConstraints.tightFor(width: 32, height: 32),
              padding: EdgeInsets.zero,
              tooltip: '已处理并移出收件',
              onPressed: onMarkDone,
              icon: const Icon(Icons.check_rounded, size: 17),
            ),
          ],
        ),
      ),
    );
  }
}
