import 'dart:async';

import 'package:flutter/material.dart';
import 'package:ptilo_flutter/features/detail/ptilo_action_controls.dart'
    show kPtiloCompactConnectedTabHeight, kPtiloConnectedTabHeight;
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_site_archetype.dart';
import 'package:ptilo_flutter/shell/ptilo_site_strings.dart';
import 'package:ptilo_flutter/shell/ptilo_site_top_tabs.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_host.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher.dart';
import 'package:ptilo_flutter/workspace/ptilo_external_sources_mixin.dart';
import 'package:ptilo_flutter/workspace/ptilo_site_protocol.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

import 'ptilo_recommend_view.dart';
import '../search/ptilo_site_collect_action.dart';
import 'ptilo_masonry_grid.dart' show PtiloFeedLayoutMode;
import 'ptilo_ranking_and_search_views.dart';

class PtiloSiteHome extends StatefulWidget {
  const PtiloSiteHome({
    super.key,
    required this.controller,
    required this.workspaceId,
    required this.sourceId,
    required this.feeds,
    required this.active,
    required this.onOpenDetail,
    this.settingsStore,
    this.onBack,
    this.onOpenTagSearch,
    this.topBarBubble,
    this.onSync,
    this.onOpenSettings,
    this.onOpenSearch,
    this.onSubmitSearch,
    this.onOpenQuickReview,
    this.onOpenLayoutPopover,
    this.desktopMoreMenu,
  }) : assert(feeds.length > 0);

  final PtiloWorkspaceController controller;
  final PtiloSettingsStore? settingsStore;
  final String workspaceId;
  final String sourceId;
  final List<PtiloHomeFeed> feeds;
  final bool active;
  final void Function(PtiloArtworkItem, {int page}) onOpenDetail;
  final VoidCallback? onBack;
  final ValueChanged<String>? onOpenTagSearch;
  final Widget? topBarBubble;
  final VoidCallback? onSync;
  final VoidCallback? onOpenSettings;
  final VoidCallback? onOpenSearch;
  final ValueChanged<String>? onSubmitSearch;
  final VoidCallback? onOpenQuickReview;
  final void Function(Rect? Function() anchorOf)? onOpenLayoutPopover;
  final Widget? desktopMoreMenu;

  @override
  State<PtiloSiteHome> createState() => PtiloSiteHomeState();
}

class _FeedState {
  String? date;
  final items = <String, PtiloArtworkItem>{};
  int page = 0;
  int revision = 0;
  bool busy = false;
  bool hasNext = false;
  int? failedPage;
  String? errorDetail;
}

class _SiteHomeSnapshot {
  _SiteHomeSnapshot({
    required this.feeds,
    required this.selected,
    required this.positions,
  });

  final Map<String, _FeedState> feeds;
  String selected;
  final PageStorageBucket positions;
}

class PtiloSiteHomeState extends State<PtiloSiteHome> {
  final _sessionSnapshots = <Record, _SiteHomeSnapshot>{};
  Map<String, _FeedState> _feeds = <String, _FeedState>{};
  late List<PtiloSiteHomeTabSpec> _tabs;
  late String _selected;
  late Record _session;
  PageStorageBucket _positions = PageStorageBucket();

  List<PtiloSiteHomeTabSpec> _resolveTabs() => resolvePtiloSiteHomeTabs(
    sourceId: widget.sourceId,
    feedsOverride: widget.feeds,
  );

  PtiloSiteHomeTabSpec _tabFor(String id) => _tabs.firstWhere(
    (tab) => tab.id == id,
    orElse: () => _tabs.first,
  );

  bool _hasTab(String id) => _tabs.any((tab) => tab.id == id);

  // Compare the actual settings, never put credentials in a widget key or log.
  Record get _currentSession {
    final c = widget.controller;
    final creds = c.sourceRegistry.credentialsFor(widget.sourceId);
    return (
      c,
      widget.workspaceId,
      widget.sourceId,
      c.activeAccountId,
      creds.enabled,
      creds.customBaseUrl,
      creds.username,
      creds.userId,
      creds.apiKey,
      creds.cookie,
      creds.allowNsfw,
      c.searchHideR18,
      c.searchHideAi,
      Object.hashAll(c.mutedTags),
    );
  }

  @override
  void initState() {
    super.initState();
    _session = _currentSession;
    _tabs = _resolveTabs();
    _selected = _tabs.first.id;
    _sessionSnapshots[_session] = _SiteHomeSnapshot(
      feeds: _feeds,
      selected: _selected,
      positions: _positions,
    );
    _ensureLoaded();
  }

  @override
  void didUpdateWidget(PtiloSiteHome oldWidget) {
    super.didUpdateWidget(oldWidget);
    _tabs = _resolveTabs();
    final session = _currentSession;
    if (_session != session) {
      // Preserve the outgoing site's loaded feeds, active tab, and scroll positions.
      _sessionSnapshots[_session] = _SiteHomeSnapshot(
        feeds: _feeds,
        selected: _selected,
        positions: _positions,
      );
      _session = session;
      final restored = _sessionSnapshots[session];
      if (restored != null) {
        _feeds = restored.feeds;
        _positions = restored.positions;
        _selected = _hasTab(restored.selected)
            ? restored.selected
            : _tabs.first.id;
        restored.selected = _selected;
      } else {
        _feeds = <String, _FeedState>{};
        _positions = PageStorageBucket();
        _selected = _tabs.first.id;
        _sessionSnapshots[session] = _SiteHomeSnapshot(
          feeds: _feeds,
          selected: _selected,
          positions: _positions,
        );
      }
    } else if (!_hasTab(_selected)) {
      _selected = _tabs.first.id;
      _sessionSnapshots[_session]?.selected = _selected;
    }
    _ensureLoaded();
  }

  void _ensureLoaded() {
    if (!widget.active || _feeds.containsKey(_selected)) return;
    _feeds[_selected] = _FeedState();
    unawaited(_load(1));
  }

  Future<void> refresh() => _load(1);

  Future<void> _chooseDate(_FeedState state) async {
    final tabId = _selected;
    final today = DateUtils.dateOnly(DateTime.now());
    final picked = await showDatePicker(
      context: context,
      firstDate: DateTime(2000),
      lastDate: today,
      initialDate: DateTime.tryParse(state.date ?? '') ?? today,
    );
    if (!mounted ||
        picked == null ||
        _selected != tabId ||
        _feeds[tabId] != state) {
      return;
    }
    final date = picked.toIso8601String().split('T').first;
    if (state.date == date) return;
    _feeds[tabId] = _FeedState()..date = date;
    await _load(1);
  }

  Future<void> _load(int page) async {
    final tab = _tabFor(_selected);
    final tabId = tab.id;
    final state = _feeds[tabId];
    if (!widget.active || state == null || (page > 1 && state.busy)) return;
    final revision = ++state.revision;
    final c = widget.controller;
    final sourceId = widget.sourceId;
    final hideR18 =
        c.searchHideR18 || !c.sourceRegistry.credentialsFor(sourceId).allowNsfw;
    bool current() =>
        mounted &&
        _feeds[tabId] == state &&
        revision == state.revision &&
        _currentSession == _session;
    setState(() {
      state.busy = true;
      state.failedPage = null;
      state.errorDetail = null;
    });
    try {
      final result = await c.readExternalPage(
        sourceId: sourceId,
        page: page,
        sort: tab.sort,
        isCurrent: current,
        ratings: hideR18 ? const ['safe'] : const [],
        popularRange: tab.popularRange,
        popularDate: tab.supportsDate ? state.date : null,
        taskGroupKey: 'ptilo_home:$sourceId:$tabId',
      );
      if (!current() || result == null) return;
      final batch = {
        for (final work in result.items)
          if (!(hideR18 && work.isR18) && !(c.searchHideAi && work.isAi))
            work.id: c.externalWorkToArtworkItem(work),
      };
      setState(() {
        if (page == 1) state.items.clear();
        state.items.addAll(batch);
        state.page = page;
        state.hasNext = result.hasNextPage;
        state.busy = false;
      });
    } catch (e) {
      if (!current()) return;
      setState(() {
        state.busy = false;
        state.failedPage = page;
        state.errorDetail = ptiloDescribeExternalLoadError(e);
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final store = widget.settingsStore;
    final listenable = store == null
        ? widget.controller
        : Listenable.merge([widget.controller, store]);
    return ListenableBuilder(
      listenable: listenable,
      builder: (context, _) => _buildHome(context),
    );
  }

  Widget _buildHome(BuildContext context) {
    final s = siteStrings(context);
    final c = widget.controller;
    final activeTab = _tabFor(_selected);
    final state = _feeds[activeTab.id];
    final isCompact =
        VenireViewportScope.isCompactOf(context) ||
        MediaQuery.sizeOf(context).width < 600;
    final archetype = resolvePtiloSiteArchetypeForInstance(widget.sourceId);
    final pageId = PtiloTopBarPageIds.siteHomeForArchetype(archetype);
    final name =
        c.sourceRegistry.byId(widget.sourceId)?.descriptor.displayName ??
        widget.sourceId;
    final titleRow = PtiloSiteTopBarTitle(pageId: pageId, title: name);
    final feedTabs = buildPtiloSiteHomeTabOptions(context, _tabs);
    final works = state?.items.values.toList(growable: false) ?? const [];
    final canCollect =
        state != null && !c.collectingSiteWorks && works.isNotEmpty;
    final secondary = isCompact
        ? PtiloHeaderItemPlacement.overflow
        : PtiloHeaderItemPlacement.visible;
    final pageActionSpecs = <PtiloHeaderActionSpec>[
      if (widget.onOpenSearch != null)
        PtiloHeaderActionSpec(
          id: 'search',
          key: const ValueKey('site_home_search'),
          label: t.ptilo.search,
          tooltip: t.ptilo.search,
          icon: const GlyphIcon(AppGlyphs.search, size: 18),
          onPressed: widget.onOpenSearch,
        ),
      if (state != null && activeTab.supportsDate)
        PtiloHeaderActionSpec(
          id: 'date',
          key: const ValueKey('site_home_date'),
          label:
              state.date ??
              MaterialLocalizations.of(context).datePickerHelpText,
          tooltip:
              state.date ??
              MaterialLocalizations.of(context).datePickerHelpText,
          selected: state.date != null,
          icon: const VenireAutoGlyphIcon.fromIconData(
            Icons.calendar_today_outlined,
            size: 18,
          ),
          onPressed: () => _chooseDate(state),
        ),
      PtiloHeaderActionSpec(
        id: 'layout',
        defaultPlacement: secondary,
        key: const ValueKey('site_home_layout'),
        label: s.layout,
        tooltip: s.layout,
        icon: VenireAutoGlyphIcon.fromIconData(
          c.layoutMode == PtiloFeedLayoutMode.stream
              ? Icons.view_stream
              : Icons.grid_view,
          size: 18,
        ),
        onPressed: c.cycleLayoutMode,
        onLongPressAnchored: widget.onOpenLayoutPopover,
      ),
      if (state != null)
        PtiloHeaderActionSpec(
          id: 'collect',
          defaultPlacement: secondary,
          key: const ValueKey('ptilo_prisma_to_pool_btn'),
          label: s.collect,
          tooltip: s.collect,
          enabled: canCollect,
          icon: const VenireAutoGlyphIcon.fromIconData(
            Icons.playlist_add,
            size: 18,
          ),
          onPressed: canCollect
              ? () => ptiloRunSiteCollectAction(
                  context,
                  c,
                  widget.sourceId,
                  '',
                  works,
                  feed: activeTab.id,
                  date: activeTab.supportsDate ? state.date : null,
                )
              : null,
        ),
      PtiloHeaderActionSpec(
        id: 'refresh',
        defaultPlacement: secondary,
        label: s.refresh,
        tooltip: s.refresh,
        enabled: state != null && !state.busy,
        icon: const VenireAutoGlyphIcon.fromIconData(Icons.refresh, size: 18),
        onPressed: state == null || state.busy ? null : refresh,
      ),
    ];

    return SafeArea(
      bottom: false,
      child: Column(
        children: [
          Padding(
            padding: EdgeInsets.fromLTRB(
              isCompact ? 12 : 16,
              isCompact ? 8 : kPtiloDesktopHeaderInset,
              isCompact ? 12 : 16,
              6,
            ),
            child: PtiloTopBarPageHost<String>(
              pageId: pageId,
              settingsStore: widget.settingsStore,
              brandTitle: name,
              showBrandBar: isCompact,
              showBackButton: widget.onBack != null,
              onBack: widget.onBack,
              brandLeading: titleRow,
              desktopLeading: isCompact
                  ? null
                  : Padding(
                      padding: const EdgeInsets.only(right: 12),
                      child: PtiloWorkspaceTitleAnchor(child: titleRow),
                    ),
              desktopTrailing: isCompact ? null : widget.desktopMoreMenu,
              topBarBubble: widget.topBarBubble,
              onSync: widget.onSync,
              onOpenSettings: widget.onOpenSettings,
              onOpenSearch: widget.onOpenSearch,
              onSubmitSearch: widget.onSubmitSearch,
              onOpenQuickReview: widget.onOpenQuickReview,
              onRefresh: state == null || state.busy ? null : refresh,
              tabs: feedTabs,
              selectedTab: feedTabs == null ? null : activeTab.id,
              onTabChanged: feedTabs == null
                  ? null
                  : (tabId) {
                      setState(() {
                        _selected = tabId;
                        _sessionSnapshots[_session]?.selected = tabId;
                      });
                      _ensureLoaded();
                    },
              pageActionSpecs: pageActionSpecs,
              tabHeight: isCompact
                  ? kPtiloCompactConnectedTabHeight
                  : kPtiloConnectedTabHeight,
              actionHeight: isCompact
                  ? kPtiloCompactConnectedTabHeight
                  : kPtiloConnectedTabHeight,
              actionSize: isCompact
                  ? ConnectedButtonSize.xs
                  : ConnectedButtonSize.s,
            ),
          ),
          if (activeTab.supportsDate && state?.date != null)
            Padding(
              padding: const EdgeInsets.only(bottom: 4),
              child: InputChip(
                label: Text(state!.date!),
                onDeleted: () {
                  _feeds[activeTab.id] = _FeedState();
                  unawaited(_load(1));
                },
              ),
            ),
          if (state != null)
            Expanded(
              child: PageStorage(
                bucket: _positions,
                child: RefreshIndicator(
                  onRefresh: refresh,
                  child: CustomScrollView(
                    key: PageStorageKey((_positions, activeTab.id, state.date)),
                    primary: false,
                    physics: const AlwaysScrollableScrollPhysics(),
                    slivers: [
                      if (state.items.isNotEmpty)
                        SliverPadding(
                          padding: const EdgeInsets.all(12),
                          sliver: activeTab.usesRankingLayout
                              ? buildPtiloRankingFeed(
                                  controller: c,
                                  items: state.items.values.toList(
                                    growable: false,
                                  ),
                                  onOpenDetail: widget.onOpenDetail,
                                  onOpenArtist: c.openArtistBubble,
                                  sourcePrefix:
                                      'home_${widget.sourceId}_${activeTab.id}',
                                )
                              : buildPtiloRecommendationFeed(
                                  c: c,
                                  works: state.items.values.toList(
                                    growable: false,
                                  ),
                                  sourcePrefix:
                                      'home_${widget.sourceId}_${activeTab.id}',
                                  pixiv: false,
                                  onOpenDetail: widget.onOpenDetail,
                                  onOpenArtist: c.openArtistBubble,
                                  onOpenTagSearch: widget.onOpenTagSearch,
                                ),
                        ),
                      SliverToBoxAdapter(
                        child: Padding(
                          padding: const EdgeInsets.fromLTRB(16, 24, 16, 112),
                          child: Column(
                            children: [
                              if (state.busy)
                                const CircularProgressIndicator()
                              else if (state.failedPage != null) ...[
                                Text(s.error),
                                if (state.errorDetail case final String detail)
                                  Padding(
                                    padding: const EdgeInsets.only(top: 4),
                                    child: Text(
                                      detail,
                                      textAlign: TextAlign.center,
                                      style: Theme.of(context)
                                          .textTheme
                                          .bodySmall
                                          ?.copyWith(
                                            color: Theme.of(context)
                                                .colorScheme
                                                .onSurfaceVariant,
                                          ),
                                    ),
                                  ),
                                TextButton(
                                  onPressed: () => _load(state.failedPage!),
                                  child: Text(s.retry),
                                ),
                              ] else ...[
                                if (state.items.isEmpty) Text(s.empty),
                                if (state.hasNext)
                                  TextButton(
                                    onPressed: () => _load(state.page + 1),
                                    child: Text(s.more),
                                  ),
                              ],
                            ],
                          ),
                        ),
                      ),
                    ],
                  ),
                ),
              ),
            ),
        ],
      ),
    );
  }
}
