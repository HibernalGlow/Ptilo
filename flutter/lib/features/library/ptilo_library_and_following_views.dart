import 'dart:async';

import 'package:flutter/material.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_active_site_scope.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/library/ptilo_bookmark_mirror_panel.dart';
import 'package:ptilo_flutter/features/library/ptilo_bookmark_organize_sheet.dart';
import 'ptilo_similarity_page.dart';
import 'ptilo_site_tag_panel.dart';
import '../../shell/ptilo_site_strings.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_extra_pages_and_panes.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_feed_density_popover.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/discover/ptilo_social_feed_layout.dart';
import 'package:ptilo_flutter/features/discover/ptilo_timeline_feed.dart';
import 'package:ptilo_flutter/features/me/ptilo_me_dialogs.dart';
import 'package:ptilo_flutter/features/me/ptilo_me_widgets.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_keep_vault_header_controls.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_batch_dialogs.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_store.dart';
import 'package:ptilo_flutter/features/search/ptilo_collection_filter_bar.dart';
import 'package:ptilo_flutter/features/settings/ptilo_composable_setting_widgets.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/shell/ptilo_structural_back_policy.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_page_badge.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_host.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

export 'package:ptilo_flutter/features/library/ptilo_following_view.dart'
    show PtiloFollowingView;

part 'ptilo_library_filter_and_grid.dart';
part 'ptilo_library_bookmarks.dart';
part 'ptilo_library_history_filter.dart';
part 'ptilo_library_sections.dart';
part 'ptilo_library_keep_section.dart';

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
  final int initialSectionIndex;
  final bool initialMirrorOnly;
  final bool hideSectionHeader;
  final bool allowSystemBack;
  final bool showBackButton;
  final VoidCallback? onBack;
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
  final TextEditingController _searchController = TextEditingController();
  final TextEditingController _historySearchController = TextEditingController();

  int _mirrorRestrict = 0;
  _LibraryBookmarks? _shelf;
  bool _preferLocal = true;
  bool _novelMarkersOnly = false;
  bool _lockToActiveSite = true;
  String _searchQuery = '';
  String _historySearchQuery = '';
  int _historyViewMode = 0; // 0: 画廊网格, 1: 列表
  String? _selectedTag;
  String _keepSort = 'recent';
  String _watchLaterSort = 'recent';
  String _mirrorSort = 'recent';
  List<String>? _rustMatchedIds;
  List<String> _rustTopTags = const [];
  int _lastFilterSig = -1;
  bool _selecting = false;
  final Set<String> _selectedIds = <String>{};

  @override
  void didUpdateWidget(covariant PtiloLibraryView oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.initialSectionIndex != widget.initialSectionIndex ||
        oldWidget.initialMirrorOnly != widget.initialMirrorOnly) {
      _sectionIndex = _initialSection;
      _rustMatchedIds = null;
      _lastFilterSig = -1;
      _selecting = false;
      _selectedIds.clear();
      if (_sectionIndex == 3) {
        unawaited(widget.controller.loadBookmarksAndHistory(refresh: true));
      }
    }
  }

  void _updateState(VoidCallback fn) {
    if (mounted) setState(fn);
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
      message: '切换布局（长按/右键调密度与时间线）',
      child: GestureDetector(
        onLongPress: () => _openDensityPopover(destination),
        onSecondaryTap: () => _openDensityPopover(destination),
        child: IconButton.filledTonal(
          key: _layoutBtnKey,
          onPressed: () {
            c.setLayoutModeFor(destination, layout.nextSelectable);
          },
          icon: VenireAutoGlyphIcon.fromIconData(icon, size: 18),
        ),
      ),
    );
  }

  @override
  void dispose() {
    _shelf?.dispose();
    _section.dispose();
    _r18Back.dispose();
    _searchController.dispose();
    _historySearchController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final store = widget.settingsStore;
    final reactionStore = PtiloReactionScope.maybeOf(context);
    final listenables = <Listenable>[?store, ?reactionStore];
    if (listenables.isEmpty) return _buildContent(context);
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
    if (site.isExternal && const {6, 7, 8, 9}.contains(_sectionIndex)) {
      _sectionIndex = 0;
    }

    final strings = siteStrings(context);
    final mirrorEnabled = widget.settingsStore?.boolValue('shaftNative.bookmarkMirrorEnabled', true) ?? true;
    final shelf = _selectShelf(site.isExternal, mirrorEnabled);
    final local = _sectionIndex == 9;
    final bookmarked = shelf != null
        ? [ ...shelf.items, if (!_lockToActiveSite) ...c.externalBookmarkItems ]
        : local && !site.isExternal ? <PtiloArtworkItem>[] : _lockToActiveSite
        ? c.bookmarksForSite(site)
        : () {
            final seen = <String>{};
            return [
              for (final art in [
                ...c.activeBookmarkList,
                ...c.externalBookmarkItems,
              ])
                if (seen.add('${art.sourceId}:${art.id}')) art,
            ];
          }();
    final keptWorks = c.keptWorksForSite(site, lockedToSite: _lockToActiveSite);
    final keptCount = c.keptCountForSite(site, lockedToSite: _lockToActiveSite);
    final siteHistory = c.historyForSite(site, lockedToSite: _lockToActiveSite);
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
    if ((_sectionIndex == 0 && shelf == null) ||
        _sectionIndex == 1 ||
        _sectionIndex == 2) {
      final secName = switch (_sectionIndex) {
        1 => 'keep',
        2 => 'watch_later',
        9 => 'mirror',
        _ => 'bookmarks',
      };
      _syncRustLibraryFilter(activeSource, secName, activeSort);
    }

    final filteredBookmarks = shelf != null && local && _lockToActiveSite
        ? c.filterCollectionWithUnified(scope:'library', scopeKey:'library:bookmarks', items:bookmarked)
        : _applyFilterAndSort(
      bookmarked,
      local ? 'recent' : _mirrorSort,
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
    Future<void> refreshLibrary() async {
      if (shelf != null) return shelf.refresh();
      if (site.isExternal) {
        await c.hydrateExternalFollowsAndBookmarks(sourceId: site.sourceId);
        return;
      }
      if (_sectionIndex == 0 || _sectionIndex == 9 || _sectionIndex == 3) {
        await c.loadBookmarksAndHistory();
      } else {
        await c.hydrateFromBackend();
      }
    }


    final currentLayout = c.layoutModeFor(_destinationForSection);
    final layoutIcon = switch (currentLayout) {
      PtiloFeedLayoutMode.masonry => Icons.dashboard_rounded,
      PtiloFeedLayoutMode.grid => Icons.grid_view_rounded,
      PtiloFeedLayoutMode.stream => Icons.view_agenda_rounded,
    };
    final libraryActionSpecs = <PtiloHeaderActionSpec>[
      if (_sectionIndex == 0 || _sectionIndex == 9) ...[
        if (!site.isExternal)
          PtiloHeaderActionSpec(
            id: 'cloudMarkers',
            label: '云端书签',
            buttonLabel: isPhone ? null : const Text('云端书签'),
            icon: const GlyphIcon(AppGlyphs.cloud, size: 17),
            selected: _novelMarkersOnly,
            defaultPlacement: isPhone
                ? PtiloHeaderItemPlacement.overflow
                : PtiloHeaderItemPlacement.visible,
            onPressed: () =>
                setState(() => _novelMarkersOnly = !_novelMarkersOnly),
          ),
        PtiloHeaderActionSpec(
          id: 'bookmarkSimilarity',
          key: const ValueKey('ptilo_library_bookmark_similarity'),
          label: siteStrings(context).similarTitle,
          buttonLabel: isPhone ? null : Text(siteStrings(context).similarTitle),
          icon: const Icon(Icons.compare_rounded, size: 18),
          onPressed: () => showBookmarkSimilarity(context, c),
        ),
        PtiloHeaderActionSpec(
          id: 'mirrorSheet',
          key: const ValueKey('ptilo_library_open_mirror_sheet_btn'),
          label: '本地书签镜像 & 跨源书签',
          icon: const GlyphIcon(AppGlyphs.bookmark, size: 18),
          onPressed: () => showPtiloBookmarkMirrorSheet(
            context,
            controller: c,
            onOpenDetail: widget.onOpenDetail,
          ),
        ),
        if (!site.isExternal) ...[
          PtiloHeaderActionSpec(
            id: 'followingArtists',
            label: t.ptilo.followed_artists,
            icon: const GlyphIcon(AppGlyphs.heart, fill: 1.0, size: 18),
            onPressed: () => showPtiloFollowingUsersDialog(context, c),
          ),
          PtiloHeaderActionSpec(
            id: 'profile',
            label: t.ptilo.homepage,
            icon: const GlyphIcon(AppGlyphs.account, size: 18),
            onPressed: () => showPtiloPersonalProfileDialog(
              context,
              c,
              onOpenLibrary: () => setState(() => _sectionIndex = 0),
              onOpenFollowing: () => showPtiloFollowingUsersDialog(context, c),
            ),
          ),
        ],
      ],
      if (_sectionIndex == 0 ||
          _sectionIndex == 1 ||
          _sectionIndex == 2 ||
          _sectionIndex == 3 ||
          _sectionIndex == 9)
        PtiloHeaderActionSpec(
          id: 'layout',
          key: _layoutBtnKey,
          label: '切换布局（长按调列数）',
          icon: VenireAutoGlyphIcon.fromIconData(layoutIcon, size: 18),
          onPressed: () {
            c.setLayoutModeFor(
              _destinationForSection,
              currentLayout.nextSelectable,
            );
          },
          onLongPressAnchored: (_) =>
              _openDensityPopover(_destinationForSection),
        ),
      PtiloHeaderActionSpec(
        id: 'refresh',
        label: t.ptilo.refresh,
        icon: const GlyphIcon(AppGlyphs.refresh, size: 18),
        defaultPlacement: PtiloHeaderItemPlacement.overflow,
        onPressed: () => refreshLibrary(),
      ),
    ];
    final sectionTabOptions = <PtiloHeaderTabOption<int>>[
      PtiloHeaderTabOption<int>(
        value: 0,
        label: site.isExternal
            ? '${site.displayName} 收藏 (${bookmarked.length})'
            : strings.mirrorCloud,
        iconBuilder: (_) => const GlyphIcon(AppGlyphs.bookmark, fill: 1.0),
      ),
      if (!site.isExternal && mirrorEnabled)
        PtiloHeaderTabOption<int>(
          value: 9,
          key: const ValueKey('ptilo_library_mirror_chip'),
          label: strings.mirrorLocal,
          iconBuilder: (_) => const GlyphIcon(AppGlyphs.cloudDone, fill: 1.0),
        ),
      PtiloHeaderTabOption<int>(
        value: 1,
        key: const ValueKey('ptilo_library_keep_chip'),
        label: t.ptilo.local_keep_c_keptids_length(ph1: keptCount),
        iconBuilder: (_) => const GlyphIcon(AppGlyphs.box),
      ),
      PtiloHeaderTabOption<int>(
        value: 2,
        key: const ValueKey('ptilo_library_watch_later_chip'),
        label: t.ptilo.watch_later_c_watchlateritems_length(
          ph1: c.watchLaterItems.length,
        ),
        iconBuilder: (_) => const GlyphIcon(AppGlyphs.clock, fill: 1.0),
      ),
      PtiloHeaderTabOption<int>(
        value: 3,
        label: t.ptilo.browse_history_c_browsehistory_length(
          ph1: siteHistory.length,
        ),
        iconBuilder: (_) => const GlyphIcon(AppGlyphs.history),
      ),
      PtiloHeaderTabOption<int>(
        value: 4,
        key: const ValueKey('ptilo_library_mute_chip'),
        label: t.ptilo.mute_management_c_mutedtags_length(
          ph1: c.tagsForSite(site.sourceId, muted: true).length,
        ),
        iconBuilder: (_) => const GlyphIcon(AppGlyphs.block),
      ),
        PtiloHeaderTabOption<int>(
          value: 5,
          key: const ValueKey('ptilo_library_official_fav_chip'),
          label: siteStrings(context).tagFavorites,
          iconBuilder: (_) => const GlyphIcon(AppGlyphs.star, fill: 1.0),
        ),
      if (!site.isExternal) ...[
        PtiloHeaderTabOption<int>(
          value: 6,
          key: const ValueKey('ptilo_library_novel_rec_chip'),
          label: t.ptilo.novels,
          iconBuilder: (_) => const GlyphIcon(AppGlyphs.openBook, fill: 1.0),
        ),
        PtiloHeaderTabOption<int>(
          value: 7,
          key: const ValueKey('ptilo_library_rec_history_chip'),
          label: t.ptilo.recommendation_pool,
          iconBuilder: (_) => const GlyphIcon(AppGlyphs.sparkle, fill: 1.0),
        ),
        PtiloHeaderTabOption<int>(
          value: 8,
          key: const ValueKey('ptilo_library_r18_chip'),
          label: t.ptilo.r18_channel,
          iconBuilder: (_) => const GlyphIcon(AppGlyphs.fire, fill: 1.0),
        ),
      ],
    ];
    final showBrandBack = isPhone && hasBrandHost;
    final libraryTitleLeading = Padding(
      padding: const EdgeInsetsDirectional.only(end: 8),
      child: PtiloWorkspaceTitleAnchor(
        child: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            const PtiloPageBadge(PtiloTopBarPageIds.library),
            const SizedBox(width: 8),
            Flexible(
              child: DropdownButtonHideUnderline(
                child: DropdownButton<int>(
                  key: const ValueKey('ptilo_library_section_select'),
                  isExpanded: true,
                  value: _sectionIndex,
                  style: (isPhone ? textTheme.titleMedium : textTheme.titleLarge)
                      ?.copyWith(fontWeight: FontWeight.w700),
                  items: [
                    for (final option in sectionTabOptions)
                      DropdownMenuItem(
                        key: option.key,
                        value: option.value,
                        child: Text(option.label, maxLines: 1, overflow: TextOverflow.ellipsis),
                      ),
                  ],
                  onChanged: (next) {
                    if (next == null || next == _sectionIndex) return;
                    setState(() {
                      if (next == 8) _r18BackSection = _sectionIndex;
                      if (next == 0 || next == 9) _preferLocal = next == 9;
                      _sectionIndex = next;
                      _rustMatchedIds = null;
                      _selecting = false;
                      _selectedIds.clear();
                    });
                    if (next == 3) unawaited(c.loadBookmarksAndHistory(refresh: true));
                  },
                ),
              ),
            ),
          ],
        ),
      ),
    );

    final library = CustomScrollView(
      key: PageStorageKey((_sectionIndex, shelf?.key)),
      restorationId: 'collection_${_sectionIndex}_${c.activeAccountId}_${_mirrorRestrict}_scroll',
      slivers: [
        if (!widget.hideSectionHeader)
          SliverPadding(
            padding: EdgeInsets.fromLTRB(padH, isPhone ? 10 : kPtiloDesktopHeaderInset, padH, 10),
            sliver: SliverToBoxAdapter(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  PtiloTopBarPageHost<int>(
                    pageId: PtiloTopBarPageIds.library,
                    settingsStore: store,
                    showBrandBar: showBrandBack,
                    showBackButton: widget.showBackButton,
                    onBack: widget.onBack,
                    brandTitle: PtiloTopBarPageIds.labelOf(
                      PtiloTopBarPageIds.library,
                    ),
                    sectionHeaderTitle: PtiloTopBarPageIds.labelOf(
                      PtiloTopBarPageIds.library,
                    ),
                    supportsMergeRows: false,
                    topBarBubble: widget.topBarBubble,
                    onSync: widget.onSync,
                    onOpenSettings: widget.onOpenSettings,
                    onOpenSearch: widget.onOpenSearch,
                    onSubmitSearch: widget.onSubmitSearch,
                    onOpenQuickReview: widget.onOpenQuickReview,
                    onRefresh: () => refreshLibrary(),
                    desktopLeading: libraryTitleLeading,
                    pageActionSpecs: libraryActionSpecs,
                    actionSize: ConnectedButtonSize.xs,
                    actionHeight: 36,
                  ),

                ],
              ),
            ),
          )
        else
          const SliverToBoxAdapter(child: SizedBox(height: 12)),
        if (store != null)
          SliverPadding(
            padding: EdgeInsets.symmetric(horizontal: padH),
            sliver: SliverToBoxAdapter(
              child: PtiloPageTopWidgetBoard(
                pageId: 'library',
                store: store,
                controller: c,
                onOpenSettings: widget.onOpenSettings,
              ),
            ),
          ),
        if (_sectionIndex == 0 || _sectionIndex == 9) ...[
          SliverPadding(
            padding: EdgeInsets.fromLTRB(padH, 0, padH, 10),
            sliver: SliverToBoxAdapter(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  PtiloMirrorControlBar(
                    local: local,
                    busy: shelf?.busy ?? false,
                    status: shelf?.status(context) ?? strings.mirrorLogin,
                    lastSync: shelf?.lastSync(context),
                    onSwitch: shelf == null || !mirrorEnabled ? null : () => setState(() {
                      _preferLocal = !local;
                      _sectionIndex = local ? 0 : 9;
                      _selecting = false;
                      _selectedIds.clear();
                    }),
                    restrictIndex: _mirrorRestrict,
                    onRestrictChanged: (v) =>
                        setState(() => _mirrorRestrict = v),
                    showRestrict: !site.isExternal,
                    siteLabel: site.displayName,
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
                    onRefresh: () => refreshLibrary(),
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
                      PtiloSiteScopeLockPill(
                        site: site,
                        lockedToSite: _lockToActiveSite,
                        compact: isPhone,
                        onToggle: () => setState(() {
                          _lockToActiveSite = !_lockToActiveSite;
                          _rustMatchedIds = null;
                        }),
                      ),
                      PtiloCollectionFilterButton(
                        controller: c,
                        scopeKey: 'library:bookmarks',
                        title: t.ptilo.bookmark,
                        totalCount: bookmarked.length,
                      ),
                      _buildLibrarySelectToggleButton(
                        context,
                        hasItems: filteredBookmarks.isNotEmpty,
                      ),
                      FilledButton.tonalIcon(
                        key: const ValueKey('ptilo_library_agent_organize_btn'),
                        onPressed: filteredBookmarks.isEmpty
                            ? null
                            : () => showPtiloBookmarkOrganizeSheet(
                                context,
                                client: c.client,
                                sourceId: site.sourceId,
                                workIds: filteredBookmarks
                                    .take(20)
                                    .map((w) => w.id)
                                    .toList(growable: false),
                              ),
                        icon: const Icon(Icons.auto_fix_high_rounded, size: 16),
                        label: Text(context.t.ptilo.bookmark_org_library_btn),
                      ),
                      PtiloCollectionActiveFilterChips(
                        controller: c,
                        scopeKey: 'library:bookmarks',
                        totalCount: bookmarked.length,
                        filteredCount: filteredBookmarks.length,
                      ),
                    ],
                  ),
                  if (_selecting && filteredBookmarks.isNotEmpty) ...[
                    const SizedBox(height: 8),
                    _buildLibrarySelectionBar(context, filteredBookmarks),
                  ],
                ],
              ),
            ),
          ),
          SliverPadding(
            padding: EdgeInsets.fromLTRB(padH, 0, padH, shelf?.hasMore == true ? 12 : 96),
            sliver: _buildMasonrySliverSection(
              context,
              filteredBookmarks,
              _sectionIndex == 9 ? 'mirror' : 'bookmark',
              site.isExternal
                  ? '暂无 ${site.displayName} 收藏作品，在作品卡片或详情页点击心形即可本地保存并同步'
                  : shelf == null ? strings.mirrorLogin
                  : shelf.readError || shelf.failed ? shelf.status(context)
                  : shelf.busy ? strings.mirrorBusy
                  : _searchQuery.isNotEmpty || bookmarked.isNotEmpty ? strings.mirrorNoResults : strings.mirrorEmpty,
              site.isExternal ? t.ptilo.refresh : local ? strings.mirrorLocal : strings.mirrorCloud,
              destination: 'library',
            ),
          ),
          if (shelf != null && shelf.hasMore)
            SliverToBoxAdapter(child: Padding(
              padding: const EdgeInsets.only(bottom:96),
              child: Center(child: OutlinedButton.icon(
                key: const ValueKey('ptilo_mirror_more'),
                onPressed: shelf.reading ? null : () => shelf.load(append:true),
                icon: const Icon(Icons.expand_more), label: Text(strings.mirrorMore),
              )),
            )),
        ],
        if (_sectionIndex == 1)
          ..._buildKeepSlivers(
            c: c,
            scheme: scheme,
            textTheme: textTheme,
            isPhone: isPhone,
            padH: padH,
            filteredKeep: filteredKeep,
            keptWorks: keptWorks,
          ),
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
                          icon: const GlyphIcon(AppGlyphs.folder, fill: 1.0, size: 15),
                          label: const Text('全部下载'),
                        ),
                      const SizedBox(width: 6),
                      IconButton.filledTonal(
                        onPressed: c.hydrateFromBackend,
                        icon: const GlyphIcon(AppGlyphs.refresh, size: 17),
                        tooltip: t.ptilo.refresh,
                      ),
                      if (widget.hideSectionHeader) ...[
                        const SizedBox(width: 6),
                        _buildLayoutButton('watchLater'),
                      ],
                    ],
                  ),
                  if (PtiloReactionScope.maybeOf(context) != null &&
                      filteredWatchLater.isNotEmpty) ...[
                    const SizedBox(height: 8),
                    Wrap(
                      spacing: 8,
                      runSpacing: 6,
                      crossAxisAlignment: WrapCrossAlignment.center,
                      children: [
                        _buildLibrarySelectToggleButton(
                          context,
                          hasItems: filteredWatchLater.isNotEmpty,
                        ),
                      ],
                    ),
                    if (_selecting) ...[
                      const SizedBox(height: 8),
                      _buildLibrarySelectionBar(context, filteredWatchLater),
                    ],
                  ],
                  if (c
                      .collectionFilterFor('library:watch_later')
                      .isActive) ...[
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
                              prefixIcon: const GlyphIcon(AppGlyphs.search, size: 18),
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
        ..._buildTrailingSlivers(c, padH),
      ],
    );
    final canCloseR18 =
        _sectionIndex == 8 &&
        !widget.hideSectionHeader &&
        widget.allowSystemBack &&
        !PtiloCoveredSurfaceBackScope.coveredOf(context) &&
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
          onRefresh: refreshLibrary,
          child: library,
        ),
      ),
    );
  }

  void _closeR18() => setState(() {
    _sectionIndex = _r18BackSection;
    _selecting = false;
    _selectedIds.clear();
  });
}
