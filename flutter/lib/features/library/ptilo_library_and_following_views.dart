import 'package:flutter/material.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/library/ptilo_bookmark_mirror_panel.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_extra_pages_and_panes.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_feed_density_popover.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/discover/ptilo_social_feed_layout.dart';
import 'package:ptilo_flutter/features/me/ptilo_me_dialogs.dart';
import 'package:ptilo_flutter/features/me/ptilo_me_widgets.dart';
import 'package:ptilo_flutter/features/search/ptilo_collection_filter_bar.dart';
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/shell/ptilo_structural_back_policy.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_customizer.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

export 'package:ptilo_flutter/features/library/ptilo_following_view.dart'
    show PtiloFollowingView;

part 'ptilo_library_filter_and_grid.dart';

/// 1:1 对齐原版 `PtiloLibraryPage.kt` & `PtiloBookmarkMirrorView.kt` & `PtiloKeepPage.kt` & `PtiloWatchLaterPage.kt`：
/// 个人收藏库：云端收藏/本地镜像 / 留存 Keep / 稍后再看 / 浏览历史 / 屏蔽 / 官方收藏 / 小说推荐 / 推荐历史 / R-18。
class PtiloLibraryView extends StatefulWidget {
  const PtiloLibraryView({
    super.key,
    required this.controller,
    required this.onOpenDetail,
    this.onOpenArtist,
    this.settingsStore,
    this.initialSectionIndex = 0,
    this.initialMirrorOnly = false,
    this.hideSectionHeader = false,
    this.allowSystemBack = true,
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
  final int initialSectionIndex;
  final bool initialMirrorOnly;
  final bool hideSectionHeader;
  final bool allowSystemBack;
  final VoidCallback? onSync;
  final VoidCallback? onOpenSettings;
  final VoidCallback? onOpenSearch;
  final ValueChanged<String>? onSubmitSearch;
  final VoidCallback? onOpenQuickReview;
  final Widget? topBarBubble;

  @override
  State<PtiloLibraryView> createState() => _PtiloLibraryViewState();
}

class _PtiloLibraryViewState extends State<PtiloLibraryView>
    with RestorationMixin {
  int get _initialSection =>
      widget.initialMirrorOnly ? 9 : widget.initialSectionIndex;
  late final _section = RestorableInt(_initialSection);
  final _r18Back = RestorableInt(0);
  int get _sectionIndex => _section.value;
  set _sectionIndex(int value) => _section.value = value;
  int get _r18BackSection => _r18Back.value;
  set _r18BackSection(int value) => _r18Back.value = value;

  @override
  String get restorationId => 'library_navigation';

  @override
  void restoreState(RestorationBucket? oldBucket, bool initialRestore) {
    registerForRestoration(_section, 'section');
    registerForRestoration(_r18Back, 'r18_back');
  }

  final _sectionScrollStorage = PageStorageBucket();
  final _layoutBtnKey = GlobalKey();
  final TextEditingController _muteTagController = TextEditingController();
  final TextEditingController _searchController = TextEditingController();

  int _mirrorRestrict = 0;
  bool _novelMarkersOnly = false;
  String _searchQuery = '';
  String? _selectedTag;
  String _keepSort = 'recent';
  String _watchLaterSort = 'recent';
  String _mirrorSort = 'recent';
  List<String>? _rustMatchedIds;
  List<String> _rustTopTags = const [];
  int _lastFilterSig = -1;

  @override
  void didUpdateWidget(covariant PtiloLibraryView oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.initialSectionIndex != widget.initialSectionIndex ||
        oldWidget.initialMirrorOnly != widget.initialMirrorOnly) {
      _sectionIndex = _initialSection;
      _rustMatchedIds = null;
      _lastFilterSig = -1;
    }
  }

  String get _destinationForSection =>
      _sectionIndex == 2 ? 'watchLater' : 'library';

  void _openDensityPopover(String destination) {
    final store =
        widget.settingsStore ??
        PtiloCardSettingsScope.storeOf(context) ??
        PtiloSettingsStore(client: widget.controller.client);
    showPtiloFeedDensityPopover(
      context: context,
      anchorOf: () {
        final box = _layoutBtnKey.currentContext?.findRenderObject();
        if (box is! RenderBox || !box.hasSize) return null;
        return box.localToGlobal(Offset.zero) & box.size;
      },
      controller: widget.controller,
      store: store,
      destination: destination,
    );
  }

  Widget _buildLayoutButton(String destination) {
    final c = widget.controller;
    final layout = c.layoutModeFor(destination);
    final icon = switch (layout) {
      PtiloFeedLayoutMode.masonry => Icons.dashboard_rounded,
      PtiloFeedLayoutMode.grid => Icons.grid_view_rounded,
      PtiloFeedLayoutMode.stream => Icons.view_agenda_rounded,
    };
    return Tooltip(
      message: '切换布局（长按调列数）',
      child: GestureDetector(
        onLongPress: () => _openDensityPopover(destination),
        child: IconButton.filledTonal(
          key: _layoutBtnKey,
          onPressed: () {
            final values = PtiloFeedLayoutMode.values;
            final next = values[(values.indexOf(layout) + 1) % values.length];
            c.setLayoutModeFor(destination, next);
          },
          icon: Icon(icon, size: 18),
        ),
      ),
    );
  }

  @override
  void dispose() {
    _section.dispose();
    _r18Back.dispose();
    _muteTagController.dispose();
    _searchController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final store = widget.settingsStore;
    if (store == null) return _buildContent(context);
    return ListenableBuilder(
      listenable: store,
      builder: (context, _) => _buildContent(context),
    );
  }

  Widget _buildContent(BuildContext context) {
    final c = widget.controller;
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final width = VenireViewportScope.widthOf(context);
    final isPhone = width < 600;
    final padH = isPhone ? 12.0 : 22.0;

    final bookmarked = c.activeBookmarkList;
    final keptWorks = c.knownArtworksPool
        .where((a) => c.keptIds.contains(a.numericId))
        .toList(growable: false);
    final watchLaterWorks = _watchLaterAsArtworks(c);

    final activeSource = switch (_sectionIndex) {
      0 || 9 => bookmarked,
      1 => keptWorks,
      2 => watchLaterWorks,
      _ => const <PtiloArtworkItem>[],
    };
    final activeSort = switch (_sectionIndex) {
      1 => _keepSort,
      2 => _watchLaterSort,
      _ => _mirrorSort,
    };
    if (_sectionIndex == 0 ||
        _sectionIndex == 1 ||
        _sectionIndex == 2 ||
        _sectionIndex == 9) {
      final secName = switch (_sectionIndex) {
        1 => 'keep',
        2 => 'watch_later',
        9 => 'mirror',
        _ => 'bookmarks',
      };
      _syncRustLibraryFilter(activeSource, secName, activeSort);
    }

    final filteredBookmarks = _applyFilterAndSort(
      bookmarked,
      _mirrorSort,
      scopeKey: 'library:bookmarks',
    );
    final filteredKeep = _applyFilterAndSort(
      keptWorks,
      _keepSort,
      scopeKey: 'library:keep',
    );
    final filteredWatchLater = _applyFilterAndSort(
      watchLaterWorks,
      _watchLaterSort,
      scopeKey: 'library:watch_later',
    );
    final topTags = _rustTopTags.isNotEmpty
        ? _rustTopTags
        : {for (final w in watchLaterWorks) ...w.tags}.take(10).toList();

    final store = widget.settingsStore;
    final hasBrandHost =
        widget.onSync != null ||
        widget.onOpenSettings != null ||
        widget.topBarBubble != null;
    final headerConfig = store != null
        ? loadPtiloTopBarCustomization(
            store,
          ).resolveForPage(PtiloTopBarPageIds.library)
        : null;
    Future<void> refreshLibrary() async {
      if (_sectionIndex == 0 || _sectionIndex == 9 || _sectionIndex == 3) {
        await c.loadBookmarksAndHistory();
      } else {
        await c.hydrateFromBackend();
      }
    }
    final topBarSpecs = buildPtiloDefaultTopBarSpecs(
      onSync: widget.onSync,
      onOpenSettings: widget.onOpenSettings,
      onOpenSearch: widget.onOpenSearch,
      onOpenQuickReview: widget.onOpenQuickReview,
      onRefresh: () => refreshLibrary(),
    );
    final currentLayout = c.layoutModeFor(_destinationForSection);
    final layoutIcon = switch (currentLayout) {
      PtiloFeedLayoutMode.masonry => Icons.dashboard_rounded,
      PtiloFeedLayoutMode.grid => Icons.grid_view_rounded,
      PtiloFeedLayoutMode.stream => Icons.view_agenda_rounded,
    };
    final libraryActionSpecs = <PtiloHeaderActionSpec>[
      if (_sectionIndex == 0 || _sectionIndex == 9) ...[
        PtiloHeaderActionSpec(
          id: 'cloudMarkers',
          label: '云端书签',
          buttonLabel: isPhone ? null : const Text('云端书签'),
          icon: const Icon(Icons.cloud_outlined, size: 17),
          selected: _novelMarkersOnly,
          defaultPlacement: isPhone
              ? PtiloHeaderItemPlacement.overflow
              : PtiloHeaderItemPlacement.visible,
          onPressed: () =>
              setState(() => _novelMarkersOnly = !_novelMarkersOnly),
        ),
        PtiloHeaderActionSpec(
          id: 'mirrorSheet',
          key: const ValueKey('ptilo_library_open_mirror_sheet_btn'),
          label: '本地书签镜像 & 跨源书签',
          icon: const Icon(Icons.bookmarks_outlined, size: 18),
          onPressed: () => showPtiloBookmarkMirrorSheet(
            context,
            controller: c,
            onOpenDetail: widget.onOpenDetail,
          ),
        ),
        PtiloHeaderActionSpec(
          id: 'followingArtists',
          label: t.ptilo.followed_artists,
          icon: const Icon(Icons.favorite_rounded, size: 18),
          onPressed: () => showPtiloFollowingUsersDialog(context, c),
        ),
        PtiloHeaderActionSpec(
          id: 'profile',
          label: t.ptilo.homepage,
          icon: const Icon(Icons.person_outline_rounded, size: 18),
          onPressed: () => showPtiloPersonalProfileDialog(
            context,
            c,
            onOpenLibrary: () => setState(() => _sectionIndex = 0),
            onOpenFollowing: () => showPtiloFollowingUsersDialog(context, c),
          ),
        ),
      ],
      if (_sectionIndex == 0 ||
          _sectionIndex == 1 ||
          _sectionIndex == 2 ||
          _sectionIndex == 9)
        PtiloHeaderActionSpec(
          id: 'layout',
          key: _layoutBtnKey,
          label: '切换布局（长按调列数）',
          icon: Icon(layoutIcon, size: 18),
          onPressed: () {
            final values = PtiloFeedLayoutMode.values;
            final next =
                values[(values.indexOf(currentLayout) + 1) % values.length];
            c.setLayoutModeFor(_destinationForSection, next);
          },
          onLongPressAnchored: (_) =>
              _openDensityPopover(_destinationForSection),
        ),
      PtiloHeaderActionSpec(
        id: 'refresh',
        label: t.ptilo.refresh,
        icon: const Icon(Icons.refresh_rounded, size: 18),
        defaultPlacement: PtiloHeaderItemPlacement.overflow,
        onPressed: () => refreshLibrary(),
      ),
    ];
    final sectionTabOptions = <PtiloHeaderTabOption<int>>[
      PtiloHeaderTabOption<int>(
        value: 0,
        label: t.ptilo.cloud_bookmarks_bookmarked_length(
          ph1: bookmarked.length,
        ),
        iconBuilder: (_) => const Icon(Icons.bookmark_rounded),
      ),
      PtiloHeaderTabOption<int>(
        value: 9,
        key: const ValueKey('ptilo_library_mirror_chip'),
        label: t.ptilo.image_host_mirror,
        iconBuilder: (_) => const Icon(Icons.cloud_done_rounded),
      ),
      PtiloHeaderTabOption<int>(
        value: 1,
        key: const ValueKey('ptilo_library_keep_chip'),
        label: t.ptilo.local_keep_c_keptids_length(ph1: c.keptIds.length),
        iconBuilder: (_) => const Icon(Icons.inventory_2_rounded),
      ),
      PtiloHeaderTabOption<int>(
        value: 2,
        key: const ValueKey('ptilo_library_watch_later_chip'),
        label: t.ptilo.watch_later_c_watchlateritems_length(
          ph1: c.watchLaterItems.length,
        ),
        iconBuilder: (_) => const Icon(Icons.watch_later_rounded),
      ),
      PtiloHeaderTabOption<int>(
        value: 3,
        label: t.ptilo.browse_history_c_browsehistory_length(
          ph1: c.browseHistory.length,
        ),
        iconBuilder: (_) => const Icon(Icons.history_rounded),
      ),
      PtiloHeaderTabOption<int>(
        value: 4,
        key: const ValueKey('ptilo_library_mute_chip'),
        label: t.ptilo.mute_management_c_mutedtags_length(
          ph1: c.mutedTags.length,
        ),
        iconBuilder: (_) => const Icon(Icons.block_rounded),
      ),
      PtiloHeaderTabOption<int>(
        value: 5,
        key: const ValueKey('ptilo_library_official_fav_chip'),
        label: t.ptilo.official_favorite_tags_followed_artists,
        iconBuilder: (_) => const Icon(Icons.star_rounded),
      ),
      PtiloHeaderTabOption<int>(
        value: 6,
        key: const ValueKey('ptilo_library_novel_rec_chip'),
        label: t.ptilo.novels,
        iconBuilder: (_) => const Icon(Icons.menu_book_rounded),
      ),
      PtiloHeaderTabOption<int>(
        value: 7,
        key: const ValueKey('ptilo_library_rec_history_chip'),
        label: t.ptilo.recommendation_pool,
        iconBuilder: (_) => const Icon(Icons.auto_awesome_rounded),
      ),
      PtiloHeaderTabOption<int>(
        value: 8,
        key: const ValueKey('ptilo_library_r18_chip'),
        label: t.ptilo.r18_channel,
        iconBuilder: (_) => const Icon(Icons.local_fire_department_rounded),
      ),
    ];
    final openLibraryCustomizer = store == null
        ? null
        : () => showPtiloTopBarCustomizer(
            context,
            settingsStore: store,
            pageId: PtiloTopBarPageIds.library,
            pageTitle: PtiloTopBarPageIds.labelOf(PtiloTopBarPageIds.library),
            topBarSpecs: topBarSpecs,
            pageActionSpecs: libraryActionSpecs,
            sampleTabs: sectionTabOptions.take(4).toList(growable: false),
            showBrandBarPreview: isPhone && hasBrandHost,
            supportsMergeRows: false,
            brandTitle: PtiloTopBarPageIds.labelOf(PtiloTopBarPageIds.library),
            sectionHeaderTitle: PtiloTopBarPageIds.labelOf(
              PtiloTopBarPageIds.library,
            ),
          );
    final headerRow = Row(
      children: [
        Expanded(
          child: Align(
            alignment: AlignmentDirectional.centerStart,
            child: PtiloWorkspaceTitleAnchor(
              child: Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  M3EShapeContainer(
                    kind: M3EShapeKind.clover4Leaf,
                    width: 28,
                    height: 28,
                    color: scheme.primaryContainer,
                    child: Icon(
                      Icons.collections_bookmark_rounded,
                      size: 16,
                      color: scheme.onPrimaryContainer,
                    ),
                  ),
                  const SizedBox(width: 8),
                  Flexible(
                    child: Text(
                      t.ptilo.bookmarks_local_keep_watch_later_muted,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style:
                          (isPhone
                                  ? textTheme.titleMedium
                                  : textTheme.titleLarge)
                              ?.copyWith(fontWeight: FontWeight.w700),
                    ),
                  ),
                ],
              ),
            ),
          ),
        ),
        if (headerConfig != null)
          PtiloCustomizableActionGroup(
            specs: libraryActionSpecs,
            rules: headerConfig.pageActions,
            onOpenCustomize: openLibraryCustomizer,
            size: ConnectedButtonSize.xs,
            height: 36,
            autoOverflow: headerConfig.pageActions.isEmpty,
          )
        else ...[
          if (_sectionIndex == 0 || _sectionIndex == 9) ...[
            if (!isPhone) ...[
              VenireAnimatedPill(
                selected: _novelMarkersOnly,
                onTap: () =>
                    setState(() => _novelMarkersOnly = !_novelMarkersOnly),
                label: '云端书签',
              ),
              const SizedBox(width: 6),
            ],
            ConnectedButtonGroup(
              size: ConnectedButtonSize.xs,
              height: 36,
              items: [
                ConnectedButtonItem(
                  key: const ValueKey('ptilo_library_open_mirror_sheet_btn'),
                  onPressed: () => showPtiloBookmarkMirrorSheet(
                    context,
                    controller: c,
                    onOpenDetail: widget.onOpenDetail,
                  ),
                  icon: const Icon(Icons.bookmarks_outlined),
                  tooltip: '本地书签镜像 & 跨源书签',
                ),
                ConnectedButtonItem(
                  onPressed: () => showPtiloFollowingUsersDialog(context, c),
                  icon: const Icon(Icons.favorite_rounded),
                  tooltip: t.ptilo.followed_artists,
                ),
                ConnectedButtonItem(
                  onPressed: () => showPtiloPersonalProfileDialog(
                    context,
                    c,
                    onOpenLibrary: () => setState(() => _sectionIndex = 0),
                    onOpenFollowing: () =>
                        showPtiloFollowingUsersDialog(context, c),
                  ),
                  icon: const Icon(Icons.person_outline_rounded),
                  tooltip: t.ptilo.homepage,
                ),
              ],
            ),
          ],
          if (_sectionIndex == 0 ||
              _sectionIndex == 1 ||
              _sectionIndex == 2 ||
              _sectionIndex == 9) ...[
            const SizedBox(width: 6),
            _buildLayoutButton(_destinationForSection),
          ],
        ],
      ],
    );

    final library = CustomScrollView(
      key: PageStorageKey<int>(_sectionIndex),
      restorationId: 'collection_${_sectionIndex}_scroll',
      slivers: [
        if (!widget.hideSectionHeader)
          SliverPadding(
            padding: EdgeInsets.fromLTRB(padH, isPhone ? 10 : 16, padH, 10),
            sliver: SliverToBoxAdapter(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  if (isPhone && hasBrandHost && headerConfig != null) ...[
                    PtiloMobileBrandTopBar(
                      config: headerConfig,
                      actionSpecs: topBarSpecs,
                      workspaceBubble: widget.topBarBubble,
                      onOpenSearch: widget.onOpenSearch,
                      onSubmitSearch: widget.onSubmitSearch,
                      onOpenCustomize: openLibraryCustomizer,
                      leading: Row(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          const PtiloBrandLogo(size: 30),
                          const SizedBox(width: 8),
                          Flexible(
                            child: Text(
                              PtiloTopBarPageIds.labelOf(
                                PtiloTopBarPageIds.library,
                              ),
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style: textTheme.titleMedium?.copyWith(
                                fontWeight: FontWeight.w800,
                              ),
                            ),
                          ),
                        ],
                      ),
                    ),
                    const SizedBox(height: 8),
                  ],
                  if (openLibraryCustomizer != null)
                    GestureDetector(
                      behavior: HitTestBehavior.translucent,
                      onLongPress: openLibraryCustomizer,
                      onSecondaryTap: openLibraryCustomizer,
                      child: headerRow,
                    )
                  else
                    headerRow,
                  const SizedBox(height: 10),
                  SingleChildScrollView(
                    scrollDirection: Axis.horizontal,
                    child: headerConfig != null
                        ? PtiloAdaptiveSegmentedTabs<int>(
                            size: ConnectedButtonSize.s,
                            mode: headerConfig.tabDisplayMode,
                            selected: _sectionIndex,
                            onChanged: (next) {
                              if (next == _sectionIndex) return;
                              setState(() {
                                if (next == 8) {
                                  _r18BackSection = _sectionIndex;
                                }
                                _sectionIndex = next;
                                if (next == 0 ||
                                    next == 1 ||
                                    next == 2 ||
                                    next == 9) {
                                  _rustMatchedIds = null;
                                }
                              });
                            },
                            options: sectionTabOptions,
                          )
                        : ConnectedButtonGroup.singleSelect<int>(
                            size: ConnectedButtonSize.s,
                            selected: _sectionIndex,
                            onChanged: (next) {
                              if (next == _sectionIndex) return;
                              setState(() {
                                if (next == 8) {
                                  _r18BackSection = _sectionIndex;
                                }
                                _sectionIndex = next;
                                if (next == 0 ||
                                    next == 1 ||
                                    next == 2 ||
                                    next == 9) {
                                  _rustMatchedIds = null;
                                }
                              });
                            },
                            options: [
                              for (final opt in sectionTabOptions)
                                ConnectedButtonOption<int>(
                                  key: opt.key,
                                  value: opt.value,
                                  icon: opt.iconBuilder(
                                    opt.value == _sectionIndex,
                                  ),
                                  label: Text(opt.label),
                                ),
                            ],
                          ),
                  ),
                ],
              ),
            ),
          )
        else
          const SliverToBoxAdapter(child: SizedBox(height: 12)),
        if (_sectionIndex == 0 || _sectionIndex == 9) ...[
          SliverPadding(
            padding: EdgeInsets.fromLTRB(padH, 0, padH, 10),
            sliver: SliverToBoxAdapter(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  PtiloMirrorControlBar(
                    restrictIndex: _mirrorRestrict,
                    onRestrictChanged: (v) =>
                        setState(() => _mirrorRestrict = v),
                    totalCount: bookmarked.length,
                    matchedCount: filteredBookmarks.length,
                    sortValue: _mirrorSort,
                    onToggleSort: (next) => setState(() {
                      _mirrorSort = next;
                      _rustMatchedIds = null;
                    }),
                    searchController: _searchController,
                    onSearchChanged: (v) => setState(() {
                      _searchQuery = v;
                      _rustMatchedIds = null;
                    }),
                    onRefresh: c.loadBookmarksAndHistory,
                    onClearFilters: () {
                      c.clearCollectionFilter('library:bookmarks');
                      setState(() {
                        _selectedTag = null;
                        _searchQuery = '';
                        _searchController.clear();
                        _rustMatchedIds = null;
                      });
                    },
                  ),
                  const SizedBox(height: 8),
                  Wrap(
                    spacing: 8,
                    runSpacing: 6,
                    crossAxisAlignment: WrapCrossAlignment.center,
                    children: [
                      PtiloCollectionFilterButton(
                        controller: c,
                        scopeKey: 'library:bookmarks',
                        title: t.ptilo.bookmark,
                        totalCount: bookmarked.length,
                      ),
                      PtiloCollectionActiveFilterChips(
                        controller: c,
                        scopeKey: 'library:bookmarks',
                        totalCount: bookmarked.length,
                        filteredCount: filteredBookmarks.length,
                      ),
                    ],
                  ),
                ],
              ),
            ),
          ),
          SliverPadding(
            padding: EdgeInsets.fromLTRB(padH, 0, padH, 96),
            sliver: _buildMasonrySliverSection(
              context,
              filteredBookmarks,
              _sectionIndex == 9 ? 'mirror' : 'bookmark',
              t
                  .ptilo
                  .no_bookmarked_artworks_yet_cloud_bookmarks_sync_after_signing_in_to_pixiv,
              t.ptilo.refresh_mirror,
              destination: 'library',
            ),
          ),
        ],
        if (_sectionIndex == 1) ...[
          SliverPadding(
            padding: EdgeInsets.fromLTRB(padH, 0, padH, 10),
            sliver: SliverToBoxAdapter(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  Row(
                    children: [
                      M3EShapeContainer(
                        kind: M3EShapeKind.sunny,
                        width: 14,
                        height: 14,
                        color: scheme.primary,
                        child: const SizedBox.shrink(),
                      ),
                      const SizedBox(width: 8),
                      Text(
                        t.ptilo.local_keep,
                        style: textTheme.titleLarge?.copyWith(
                          fontWeight: FontWeight.w800,
                        ),
                      ),
                      const SizedBox(width: 8),
                      Container(
                        padding: const EdgeInsets.symmetric(
                          horizontal: 8,
                          vertical: 2,
                        ),
                        decoration: BoxDecoration(
                          color: scheme.secondaryContainer,
                          borderRadius: BorderRadius.circular(999),
                        ),
                        child: Text(
                          '${filteredKeep.length}',
                          style: textTheme.labelSmall?.copyWith(
                            color: scheme.onSecondaryContainer,
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                      ),
                      const Spacer(),
                      PtiloCollectionFilterButton(
                        controller: c,
                        scopeKey: 'library:keep',
                        title: t.ptilo.local_keep,
                        totalCount: keptWorks.length,
                        compact: isPhone,
                      ),
                      const SizedBox(width: 6),
                      ConnectedButtonGroup.singleSelect<String>(
                        size: ConnectedButtonSize.s,
                        selected: _keepSort,
                        onChanged: (next) => setState(() {
                          _keepSort = next;
                          _rustMatchedIds = null;
                        }),
                        options: const [
                          ConnectedButtonOption<String>(
                            value: 'recent',
                            label: Text('最新留存'),
                          ),
                          ConnectedButtonOption<String>(
                            value: 'oldest',
                            label: Text('最早留存'),
                          ),
                        ],
                      ),
                      if (widget.hideSectionHeader) ...[
                        const SizedBox(width: 6),
                        _buildLayoutButton('library'),
                      ],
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
                  Card(
                    color: scheme.secondaryContainer.withValues(alpha: 0.45),
                    child: ListTile(
                      dense: true,
                      leading: const Icon(Icons.inventory_2_rounded),
                      title: Text(
                        t
                            .ptilo
                            .local_keep_is_fully_independent_of_pixiv_bookmarks_and_watch_later_has_no_rating_field_and_is_persisted_by_pure_kotlin,
                      ),
                    ),
                  ),
                ],
              ),
            ),
          ),
          SliverPadding(
            padding: EdgeInsets.fromLTRB(padH, 0, padH, 96),
            sliver: _buildMasonrySliverSection(
              context,
              filteredKeep,
              'keep',
              t.ptilo.no_kept_artworks_yet_click_keep_on_any_artwork_detail,
              t
                  .ptilo
                  .local_keep_is_fully_independent_of_pixiv_bookmarks_and_watch_later_has_no_rating_field_and_is_persisted_by_pure_kotlin,
              destination: 'library',
              onRemoveBadgeTap: (art) => c.toggleKeep(art),
              removeTooltip: t.ptilo.cancel_keep,
            ),
          ),
        ],
        if (_sectionIndex == 2) ...[
          SliverPadding(
            padding: EdgeInsets.fromLTRB(padH, 0, padH, 10),
            sliver: SliverToBoxAdapter(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  Row(
                    children: [
                      M3EShapeContainer(
                        kind: M3EShapeKind.clover4Leaf,
                        width: 14,
                        height: 14,
                        color: scheme.primary,
                        child: const SizedBox.shrink(),
                      ),
                      const SizedBox(width: 8),
                      Text(
                        t.ptilo.watch_later,
                        style: textTheme.titleLarge?.copyWith(
                          fontWeight: FontWeight.w800,
                        ),
                      ),
                      const SizedBox(width: 8),
                      Container(
                        padding: const EdgeInsets.symmetric(
                          horizontal: 8,
                          vertical: 2,
                        ),
                        decoration: BoxDecoration(
                          color: scheme.secondaryContainer,
                          borderRadius: BorderRadius.circular(999),
                        ),
                        child: Text(
                          '${filteredWatchLater.length}/${watchLaterWorks.length}',
                          style: textTheme.labelSmall?.copyWith(
                            color: scheme.onSecondaryContainer,
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                      ),
                      const Spacer(),
                      PtiloCollectionFilterButton(
                        controller: c,
                        scopeKey: 'library:watch_later',
                        title: t.ptilo.watch_later,
                        totalCount: watchLaterWorks.length,
                        compact: isPhone,
                      ),
                      const SizedBox(width: 6),
                      if (watchLaterWorks.isNotEmpty)
                        FilledButton.tonalIcon(
                          onPressed: () {
                            for (final art in filteredWatchLater) {
                              c.enqueueDownload(art);
                            }
                          },
                          style: FilledButton.styleFrom(
                            visualDensity: VisualDensity.compact,
                            shape: const StadiumBorder(),
                          ),
                          icon: const Icon(Icons.folder_rounded, size: 15),
                          label: const Text('全部下载'),
                        ),
                      const SizedBox(width: 6),
                      IconButton.filledTonal(
                        onPressed: c.hydrateFromBackend,
                        icon: const Icon(Icons.refresh_rounded, size: 17),
                        tooltip: t.ptilo.refresh,
                      ),
                      if (widget.hideSectionHeader) ...[
                        const SizedBox(width: 6),
                        _buildLayoutButton('watchLater'),
                      ],
                    ],
                  ),
                  if (c.collectionFilterFor('library:watch_later').isActive) ...[
                    const SizedBox(height: 8),
                    PtiloCollectionActiveFilterChips(
                      controller: c,
                      scopeKey: 'library:watch_later',
                      totalCount: watchLaterWorks.length,
                      filteredCount: filteredWatchLater.length,
                    ),
                  ],
                  if (watchLaterWorks.isNotEmpty) ...[
                    const SizedBox(height: 10),
                    Row(
                      children: [
                        Expanded(
                          child: TextField(
                            controller: _searchController,
                            onChanged: (v) => setState(() {
                              _searchQuery = v;
                              _rustMatchedIds = null;
                            }),
                            decoration: InputDecoration(
                              isDense: true,
                              hintText: '在稍后再看中搜索作品/作者/标签...',
                              prefixIcon: const Icon(
                                Icons.search_rounded,
                                size: 18,
                              ),
                              border: OutlineInputBorder(
                                borderRadius: BorderRadius.circular(999),
                              ),
                            ),
                          ),
                        ),
                        if (!isPhone) ...[
                          const SizedBox(width: 8),
                          ConnectedButtonGroup.singleSelect<String>(
                            size: ConnectedButtonSize.s,
                            selected: _watchLaterSort,
                            onChanged: (next) => setState(() {
                              _watchLaterSort = next;
                              _rustMatchedIds = null;
                            }),
                            options: [
                              const ConnectedButtonOption<String>(
                                value: 'recent',
                                label: Text('最新'),
                              ),
                              ConnectedButtonOption<String>(
                                value: 'bookmarks',
                                label: Text(t.ptilo.bookmark),
                              ),
                              const ConnectedButtonOption<String>(
                                value: 'title',
                                label: Text('名称'),
                              ),
                            ],
                          ),
                        ],
                      ],
                    ),
                    if (topTags.isNotEmpty) ...[
                      const SizedBox(height: 8),
                      Wrap(
                        spacing: 6,
                        runSpacing: 6,
                        children: [
                          VenireAnimatedPill(
                            selected: _selectedTag == null,
                            onTap: () => setState(() {
                              _selectedTag = null;
                              _rustMatchedIds = null;
                            }),
                            label: t.ptilo.all_allcount(
                              ph1: watchLaterWorks.length,
                            ),
                          ),
                          for (final tag in topTags)
                            VenireAnimatedPill(
                              selected: _selectedTag == tag,
                              onTap: () => setState(() {
                                _selectedTag = _selectedTag == tag ? null : tag;
                                _rustMatchedIds = null;
                              }),
                              label: '#$tag',
                            ),
                        ],
                      ),
                    ],
                  ],
                ],
              ),
            ),
          ),
          SliverPadding(
            padding: EdgeInsets.fromLTRB(padH, 0, padH, 96),
            sliver: _buildMasonrySliverSection(
              context,
              filteredWatchLater,
              'watch_later',
              '暂无稍后再看的作品',
              '在浏览插画时点击「稍后再看」即可保存至本地 SQLite，无需登录或公开收藏。',
              destination: 'watchLater',
              emptyIcon: Icons.watch_later_rounded,
              emptyIconBg: scheme.tertiaryContainer,
              emptyIconFg: scheme.onTertiaryContainer,
              centerEmpty: true,
              onRemoveBadgeTap: (art) async {
                await c.client.removeWatchLater(art.numericId);
                await c.hydrateFromBackend();
              },
              removeTooltip: t.ptilo.remove_from_watch_later,
            ),
          ),
        ],
        if (_sectionIndex == 3)
          SliverPadding(
            padding: EdgeInsets.fromLTRB(padH, 0, padH, 96),
            sliver: c.browseHistory.isEmpty
                ? SliverToBoxAdapter(
                    child: PtiloExpressiveEmptyCard(
                      title: t.ptilo.no_browse_history_yet,
                      subtitle: t.ptilo.record_browse_footprint_history,
                    ),
                  )
                : SliverList.builder(
                    itemCount: c.browseHistory.length,
                    itemBuilder: (context, index) {
                      final item = c.browseHistory[index];
                      return Card(
                        margin: const EdgeInsets.only(bottom: 8),
                        child: ListTile(
                          leading: ClipRRect(
                            borderRadius: BorderRadius.circular(10),
                            child: SizedBox(
                              width: 48,
                              height: 48,
                              child: PtiloAsyncImage(
                                url: item.coverUrl,
                                client: c.client,
                                fit: BoxFit.cover,
                                fallbackIcon: Icons.history_rounded,
                              ),
                            ),
                          ),
                          title: Text(item.title),
                          subtitle: Text(
                            '${item.authorName} · ${item.pageCount}P · ID ${item.workId}',
                          ),
                        ),
                      );
                    },
                  ),
          ),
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
                            border: const OutlineInputBorder(),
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
      ],
    );
    final canCloseR18 =
        _sectionIndex == 8 &&
        !widget.hideSectionHeader &&
        widget.allowSystemBack &&
        TickerMode.valuesOf(context).enabled;
    return PopScope(
      canPop: !canCloseR18,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop && canCloseR18) {
          PtiloNestedBackScope.consume(context);
          _closeR18();
        }
      },
      child: PageStorage(
        key: const ValueKey('ptilo_library_page'),
        bucket: _sectionScrollStorage,
        child: VenireTopEdgeRefresh(
          onRefresh: () async {
            if (_sectionIndex == 0 ||
                _sectionIndex == 9 ||
                _sectionIndex == 3) {
              await c.loadBookmarksAndHistory();
            } else {
              await c.hydrateFromBackend();
            }
          },
          child: library,
        ),
      ),
    );
  }

  void _closeR18() => setState(() => _sectionIndex = _r18BackSection);
}
