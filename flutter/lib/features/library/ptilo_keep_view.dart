import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_feed_density_popover.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/discover/ptilo_social_feed_layout.dart';
import 'package:ptilo_flutter/features/me/ptilo_me_widgets.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_keep_vault_header_controls.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_batch_dialogs.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_store.dart';
import 'package:ptilo_flutter/features/search/ptilo_collection_filter_bar.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_active_site_scope.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_page_badge.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_host.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

/// 独立的「本地留存 Keep」页面：
/// - 独立顶栏、内联返回、站点隔离锁、搜索、排序（最新留存 / 最早留存 / 按热度）、统一筛选与一键批量下载；
/// - 专为长期离线留存画廊优化，不再挤在「收藏」聚合页里。
class PtiloKeepView extends StatefulWidget {
  const PtiloKeepView({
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
  State<PtiloKeepView> createState() => _PtiloKeepViewState();
}

class _PtiloKeepViewState extends State<PtiloKeepView> {
  final TextEditingController _searchController = TextEditingController();
  final _layoutBtnKey = GlobalKey();
  String _searchQuery = '';
  String _sort = 'recent';
  bool _lockToActiveSite = true;
  bool _selecting = false;
  final Set<String> _selectedIds = <String>{};

  @override
  void dispose() {
    _searchController.dispose();
    super.dispose();
  }

  List<PtiloArtworkItem> _filterAndSort(
    PtiloWorkspaceController c,
    List<PtiloArtworkItem> source, {
    PtiloReactionStore? reactionStore,
  }) {
    final q = _searchQuery.trim().toLowerCase();
    var list = source.where((a) {
      if (q.isEmpty) return true;
      if (a.title.toLowerCase().contains(q) ||
          a.artistName.toLowerCase().contains(q) ||
          a.id.toLowerCase().contains(q) ||
          a.tags.any((tag) => tag.toLowerCase().contains(q))) {
        return true;
      }
      if (reactionStore != null) {
        final active = reactionStore.activeEmojisFor(
          PtiloReactionSubject.artwork,
          PtiloReactionStore.artworkSubjectKey(a),
        );
        for (final emoji in active) {
          final eq = emoji.equivalentTag?.trim().toLowerCase() ?? '';
          if ((eq.isNotEmpty && eq.contains(q)) ||
              emoji.label.toLowerCase().contains(q)) {
            return true;
          }
        }
      }
      return false;
    }).toList();
    if (_sort == 'oldest') {
      list = list.reversed.toList();
    } else if (_sort == 'bookmarks') {
      list.sort((a, b) => b.bookmarkCount.compareTo(a.bookmarkCount));
    }
    return c.filterCollectionWithUnified(
      scope: 'library',
      scopeKey: 'library:keep',
      items: list,
    );
  }

  @override
  Widget build(BuildContext context) {
    final store = widget.settingsStore;
    final reactionStore = PtiloReactionScope.maybeOf(context);
    final listenables = <Listenable>[
      widget.controller,
      ?store,
      ?reactionStore,
    ];
    return ListenableBuilder(
      listenable: Listenable.merge(listenables),
      builder: (context, _) => _buildContent(context),
    );
  }

  Widget _buildContent(BuildContext context) {
    final c = widget.controller;
    final site = PtiloActiveSiteScope.of(context);
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final isPhone = VenireViewportScope.isCompactOf(context);
    final padH = isPhone ? 12.0 : 22.0;

    final reactionStore = PtiloReactionScope.maybeOf(context);
    final keptWorks = c.keptWorksForSite(site, lockedToSite: _lockToActiveSite);
    final filteredKeep = _filterAndSort(
      c,
      keptWorks,
      reactionStore: reactionStore,
    );
    final hasBrandHost =
        widget.onSync != null ||
        widget.onOpenSettings != null ||
        widget.topBarBubble != null;
    final showBrandBack = isPhone && hasBrandHost;

    final currentLayout = c.layoutModeFor('library');
    final layoutIcon = switch (currentLayout) {
      PtiloFeedLayoutMode.masonry => Icons.dashboard_rounded,
      PtiloFeedLayoutMode.grid => Icons.grid_view_rounded,
      PtiloFeedLayoutMode.stream => Icons.view_agenda_rounded,
    };

    final titleLeading = Padding(
      padding: const EdgeInsetsDirectional.only(end: 8),
      child: PtiloWorkspaceTitleAnchor(
        child: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            const PtiloPageBadge(PtiloTopBarPageIds.keep),
            const SizedBox(width: 8),
            Flexible(
              child: Text(
                t.ptilo.local_keep,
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
                color: scheme.secondaryContainer,
                borderRadius: BorderRadius.circular(999),
              ),
              child: Text(
                filteredKeep.length == keptWorks.length
                    ? '${keptWorks.length}'
                    : '${filteredKeep.length}/${keptWorks.length}',
                style: textTheme.labelSmall?.copyWith(
                  color: scheme.onSecondaryContainer,
                  fontWeight: FontWeight.w700,
                ),
              ),
            ),
          ],
        ),
      ),
    );

    final actionSpecs = <PtiloHeaderActionSpec>[
      if (filteredKeep.isNotEmpty)
        PtiloHeaderActionSpec(
          id: 'downloadAllKeep',
          label: '全部下载',
          buttonLabel: isPhone ? null : const Text('全部下载'),
          icon: const GlyphIcon(AppGlyphs.download, size: 17),
          defaultPlacement: PtiloHeaderItemPlacement.visible,
          onPressed: () {
            for (final art in filteredKeep) {
              c.enqueueDownload(art);
            }
            ScaffoldMessenger.of(context).showSnackBar(
              SnackBar(content: Text('已将 ${filteredKeep.length} 件留存作品加入下载队列')),
            );
          },
        ),
      PtiloHeaderActionSpec(
        id: 'layout',
        key: _layoutBtnKey,
        label: '切换布局',
        icon: Icon(layoutIcon, size: 18),
        defaultPlacement: PtiloHeaderItemPlacement.visible,
        onPressed: () =>
            c.setLayoutModeFor('library', currentLayout.nextSelectable),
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
            destination: 'library',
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
      key: const PageStorageKey<String>('ptilo_keep_standalone_scroll'),
      slivers: [
        SliverPadding(
          padding: EdgeInsets.fromLTRB(
            padH,
            isPhone ? 10 : kPtiloDesktopHeaderInset,
            padH,
            10,
          ),
          sliver: SliverToBoxAdapter(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                PtiloTopBarPageHost<void>(
                  pageId: PtiloTopBarPageIds.keep,
                  settingsStore: widget.settingsStore,
                  showBrandBar: showBrandBack,
                  showBackButton: widget.showBackButton,
                  onBack: widget.onBack,
                  brandTitle: t.ptilo.local_keep,
                  sectionHeaderTitle: t.ptilo.local_keep,
                  supportsMergeRows: false,
                  topBarBubble: widget.topBarBubble,
                  onSync: widget.onSync,
                  onOpenSettings: widget.onOpenSettings,
                  onOpenSearch: widget.onOpenSearch,
                  onSubmitSearch: widget.onSubmitSearch,
                  onOpenQuickReview: widget.onOpenQuickReview,
                  onRefresh: () => c.hydrateFromBackend(),
                  desktopLeading: titleLeading,
                  pageActionSpecs: actionSpecs,
                  actionSize: ConnectedButtonSize.xs,
                  actionHeight: 36,
                ),
                const SizedBox(height: 10),
                Row(
                  children: [
                    Expanded(
                      child: TextField(
                        key: const ValueKey('ptilo_keep_search_input'),
                        controller: _searchController,
                        onChanged: (v) => setState(() => _searchQuery = v),
                        decoration: InputDecoration(
                          isDense: true,
                          hintText: '在本地留存中搜索作品 / 画师 / 标签...',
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
                    if (!isPhone) ...[
                      const SizedBox(width: 8),
                      ConnectedButtonGroup.singleSelect<String>(
                        size: ConnectedButtonSize.s,
                        selected: _sort,
                        onChanged: (next) => setState(() => _sort = next),
                        options: const [
                          ConnectedButtonOption<String>(
                            value: 'recent',
                            label: Text('最新留存'),
                          ),
                          ConnectedButtonOption<String>(
                            value: 'oldest',
                            label: Text('最早留存'),
                          ),
                          ConnectedButtonOption<String>(
                            value: 'bookmarks',
                            label: Text('按热度'),
                          ),
                        ],
                      ),
                    ],
                  ],
                ),
                const SizedBox(height: 8),
                Wrap(
                  spacing: 8,
                  runSpacing: 6,
                  crossAxisAlignment: WrapCrossAlignment.center,
                  children: [
                    PtiloSiteScopeLockPill(
                      site: site,
                      lockedToSite: _lockToActiveSite,
                      compact: isPhone,
                      onToggle: () => setState(
                        () => _lockToActiveSite = !_lockToActiveSite,
                      ),
                    ),
                    PtiloCollectionFilterButton(
                      controller: c,
                      scopeKey: 'library:keep',
                      title: t.ptilo.local_keep,
                      totalCount: keptWorks.length,
                      compact: isPhone,
                    ),
                    if (filteredKeep.isNotEmpty)
                      FilterChip(
                        key: const ValueKey('ptilo_keep_select_mode_btn'),
                        selected: _selecting,
                        avatar: Icon(
                          _selecting
                              ? Icons.checklist_rtl_rounded
                              : Icons.checklist_rounded,
                          size: 16,
                        ),
                        label: Text(
                          _selecting
                              ? t.ptilo.artist_workspace_finish_selection
                              : t.ptilo.artist_workspace_select,
                        ),
                        onSelected: (_) => setState(() {
                          _selecting = !_selecting;
                          _selectedIds.clear();
                        }),
                      ),
                    if (isPhone)
                      ConnectedButtonGroup.singleSelect<String>(
                        size: ConnectedButtonSize.xs,
                        selected: _sort,
                        onChanged: (next) => setState(() => _sort = next),
                        options: const [
                          ConnectedButtonOption<String>(
                            value: 'recent',
                            label: Text('最新'),
                          ),
                          ConnectedButtonOption<String>(
                            value: 'oldest',
                            label: Text('最早'),
                          ),
                          ConnectedButtonOption<String>(
                            value: 'bookmarks',
                            label: Text('热度'),
                          ),
                        ],
                      ),
                  ],
                ),
                if (c.collectionFilterFor('library:keep').isActive) ...[
                  const SizedBox(height: 8),
                  PtiloCollectionActiveFilterChips(
                    controller: c,
                    scopeKey: 'library:keep',
                    totalCount: keptWorks.length,
                    filteredCount: filteredKeep.length,
                  ),
                ],
                const SizedBox(height: 8),
                PtiloKeepVaultQuickFilterBar(
                  controller: c,
                  scopeKey: 'library:keep',
                ),
                const SizedBox(height: 6),
                PtiloSavedViewsStrip(
                  controller: c,
                  scopeKey: 'library:keep',
                ),
                if (_selecting && filteredKeep.isNotEmpty) ...[
                  const SizedBox(height: 8),
                  buildPtiloArtworkBatchSelectionBar(
                    context,
                    controller: c,
                    works: filteredKeep,
                    selectedIds: _selectedIds,
                    onSelectAll: () => setState(() {
                      final allSelected = filteredKeep.every(
                        (a) => _selectedIds.contains(a.id),
                      );
                      _selectedIds.clear();
                      if (!allSelected) {
                        _selectedIds.addAll(filteredKeep.map((a) => a.id));
                      }
                    }),
                    onExitSelection: () => setState(() {
                      _selecting = false;
                      _selectedIds.clear();
                    }),
                  ),
                ],
              ],
            ),
          ),
        ),
        SliverPadding(
          padding: EdgeInsets.fromLTRB(padH, 0, padH, 96),
          sliver: filteredKeep.isEmpty
              ? SliverFillRemaining(
                  hasScrollBody: false,
                  child: PtiloExpressiveEmptyCard(
                    title: _searchQuery.isNotEmpty
                        ? '没有匹配的本地留存作品'
                        : t
                              .ptilo
                              .no_kept_artworks_yet_click_keep_on_any_artwork_detail,
                    subtitle: _searchQuery.isNotEmpty
                        ? '清空搜索词或筛选条件后重试'
                        : '本地留存独立于云端收藏与收件箱，适合长期保存心仪作品。',
                    actionLabel: _searchQuery.isNotEmpty ? '清空搜索' : null,
                    onAction: _searchQuery.isNotEmpty
                        ? () {
                            _searchController.clear();
                            setState(() => _searchQuery = '');
                          }
                        : null,
                  ),
                )
              : SliverLayoutBuilder(
                  builder: (context, constraints) {
                    final spacing = resolvePtiloGridSpacing(context);
                    final width = constraints.crossAxisExtent;
                    if (currentLayout == PtiloFeedLayoutMode.stream) {
                      return buildPtiloStandardSocialFeedSliver(
                        context,
                        items: filteredKeep,
                        width: width,
                        spacing: spacing,
                        client: c.client,
                        sourcePrefix: 'keep',
                        bookmarkCue: c.bookmarkCue,
                        isBookmarked: (art) => c.bookmarkedIds.contains(art.id),
                        isKept: (art) => c.isArtworkKept(art),
                        favoriteTags: c.favoriteTags,
                        blockedTags: c.mutedTags.toSet(),
                        headerWidgetOf: (art) => Align(
                          alignment: Alignment.centerRight,
                          child: TextButton.icon(
                            onPressed: () => c.toggleKeep(art),
                            icon: const GlyphIcon(AppGlyphs.close, size: 16),
                            label: Text(t.ptilo.cancel_keep),
                          ),
                        ),
                        onOpenDetail: widget.onOpenDetail,
                        onToggleBookmark: c.toggleBookmark,
                        onToggleKeep: c.toggleKeep,
                        onOpenArtist: handleOpenArtist,
                        onQuickDownload: c.enqueueDownload,
                        onToggleFavoriteTag: c.toggleFavoriteTag,
                        onToggleMuteTag: (tag) => c.mutedTags.contains(tag)
                            ? c.removeMuteTag(tag)
                            : c.addMuteTag(tag),
                        onOpenInBubble: c.pinArtworkToBubble,
                      );
                    }
                    final cols = resolvePtiloWaterfallColumns(
                      context,
                      width: width,
                      layoutMode: currentLayout,
                      densityOffset: c.densityOffset,
                    );
                    return PtiloSliverMasonryGrid<PtiloArtworkItem>(
                      items: filteredKeep,
                      columnCount: cols,
                      mainAxisSpacing: spacing,
                      crossAxisSpacing: spacing,
                      allowHorizontalMode: true,
                      itemBuilder: (context, art, _) {
                        final card = PtiloOverlayArtworkCard(
                          artwork: art,
                          onOpenInBubble: () => c.pinArtworkToBubble(art),
                          client: c.client,
                          sourcePrefix: 'keep',
                          bookmarkCue: c.bookmarkCue,
                          bookmarked: c.bookmarkedIds.contains(art.id),
                          isKept: c.isArtworkKept(art),
                          infoStyle: c.cardInfoStyle,
                          enableMultiCarousel: c.masonryMultiImageCarousel,
                          enableDragFollow: c.cardDragFollow,
                          aspectRatio: computePtiloAspectRatioOrNull(
                            width: art.width,
                            height: art.height,
                            mode: currentLayout == PtiloFeedLayoutMode.grid
                                ? PtiloCardAspectMode.square
                                : c.cardAspectMode,
                          ),
                          favoriteTags: c.favoriteTags,
                          blockedTags: c.mutedTags.toSet(),
                          onOpenDetail: () => widget.onOpenDetail(art),
                          onToggleBookmark: () => c.toggleBookmark(art),
                          onToggleKeep: () => c.toggleKeep(art),
                          onOpenArtist: () => handleOpenArtist(
                            art.artistId,
                            art.artistName,
                          ),
                          onQuickDownload: () => c.enqueueDownload(art),
                        );
                        if (!_selecting) return card;
                        return PtiloSelectableArtworkTile(
                          artwork: art,
                          selected: _selectedIds.contains(art.id),
                          onToggle: () => setState(() {
                            if (!_selectedIds.remove(art.id)) {
                              _selectedIds.add(art.id);
                            }
                          }),
                          child: card,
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
