import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_media_player/venire_media_player.dart';
import 'package:venire_side_detail/venire_side_detail.dart';
import 'package:venire_window_chrome/venire_window_chrome.dart';

import '../../core/ptilo_async_image.dart';
import '../../core/ptilo_vector_icons.dart';
import '../../core/ptilo_x_client.dart';
import '../../i18n/strings.g.dart';
import '../../shell/ptilo_page_badge.dart';
import '../../shell/ptilo_top_bar.dart';
import '../../shell/ptilo_top_bar_config.dart';
import '../../shell/ptilo_top_bar_host.dart';
import '../../shell/ptilo_workspace_switcher.dart';
import '../../workspace/ptilo_card_settings_scope.dart';
import '../../workspace/ptilo_workspace_controller.dart';
import '../detail/ptilo_artist_and_tag_badges.dart';
import '../detail/ptilo_detail_live_host.dart';
import '../detail/ptilo_detail_presentation.dart';
import '../detail/ptilo_detail_toolbar_config.dart';
import '../discover/ptilo_masonry_grid.dart';
import '../discover/ptilo_social_feed_layout.dart';
import '../reader/ptilo_reader_handoff.dart';
import '../reader/ptilo_reader_collection.dart';
import '../settings/ptilo_settings_store.dart';
import 'presenter/x_accounts_presenter.dart';
import 'presenter/x_dm_presenter.dart';
import 'presenter/x_home_timeline_tabs_presenter.dart';
import 'presenter/x_list_presenter.dart';
import 'presenter/x_notification_presenter.dart';
import 'presenter/x_recommend_history_store.dart';
import 'presenter/x_search_discover_presenter.dart';
import 'presenter/x_timeline_presenter.dart';
import 'ui/x_article_sheet.dart';
import 'ui/x_compose_sheet.dart';
import 'ui/x_discover_and_tabs_sheet.dart';
import 'ui/x_dm_view.dart';
import 'ui/x_lists_view.dart';
import 'ui/x_notifications_view.dart';
import 'ui/x_post_card.dart';
import 'ui/x_post_detail_view.dart';
import 'ui/x_user_profile_view.dart';
import 'x_strings.dart';

part 'ptilo_x_video.dart';
part 'ptilo_x_work.dart';
part 'ptilo_x_feed.dart';
part 'ptilo_x_sections.dart';
part 'ptilo_x_flare_home.dart';
part 'ptilo_x_optimistic_like.dart';

enum PtiloXSection { home, following, search, notifications, lists, dm, account, settings }

typedef XSidebarBuilder = Widget Function(PtiloXSection active, ValueChanged<PtiloXSection> onSelect);
typedef XShellBuilder = Widget Function(PtiloXSection active, ValueChanged<PtiloXSection> onSelect, Widget body);

enum _XSearchMode { posts, users, timeline }

class PtiloXPage extends StatefulWidget {
  const PtiloXPage({
    super.key,
    required this.client,
    this.xClient,
    this.workspaceController,
    this.dispatcher,
    this.onHandoffWorks,
    this.embedded = false,
    this.settingsStore,
    this.siteTitle,
    this.sidebar,
    this.shellBuilder,
    this.settingsBuilder,
    this.topBarBubble,
    this.onSync,
    this.onOpenSettings,
    this.onOpenLayoutPopover,
    this.desktopMoreMenu,
    this.autoRefreshOnOpen = false,
  });

  final PtiloCoreClient client;
  final PtiloXClient? xClient;
  final PtiloWorkspaceController? workspaceController;
  final CapabilityDispatcher? dispatcher;
  final ValueChanged<PtiloReaderWorks>? onHandoffWorks;
  final bool embedded;
  final PtiloSettingsStore? settingsStore;
  final Widget? siteTitle;
  final XSidebarBuilder? sidebar;
  final XShellBuilder? shellBuilder;
  final WidgetBuilder? settingsBuilder;
  final Widget? topBarBubble;
  final VoidCallback? onSync;
  final VoidCallback? onOpenSettings;
  final void Function([Rect? Function()? anchorOf])? onOpenLayoutPopover;
  final Widget? desktopMoreMenu;
  final bool autoRefreshOnOpen;

  @override
  State<PtiloXPage> createState() => _PtiloXPageState();
}

class _PtiloXPageState extends State<PtiloXPage> {
  late final PtiloXClient _x = widget.xClient ?? PtiloXClient(widget.client);
  late final XHomeTimelineTabsPresenter _homeTabsPresenter =
      XHomeTimelineTabsPresenter(
        client: _x,
        settingsStore: widget.settingsStore,
      );
  late final XNotificationPresenter _notificationPresenter =
      XNotificationPresenter(client: _x);
  late final XListPresenter _listPresenter = XListPresenter(client: _x);
  late final XDmPresenter _dmPresenter = XDmPresenter(client: _x);
  late final XSearchDiscoverPresenter _discoverPresenter =
      XSearchDiscoverPresenter(
        client: _x,
        settingsStore: widget.settingsStore,
      );
  late final XAccountsPresenter _accountsPresenter = XAccountsPresenter(
    settingsStore: widget.settingsStore,
  );
  late final XRecommendHistoryStore _recommendHistory = XRecommendHistoryStore(
    settingsStore: widget.settingsStore,
  );
  final _cookieInput = TextEditingController();
  final _queryInput = TextEditingController();
  final BookmarkArtistCueStore _bookmarkCue = BookmarkArtistCueStore();

  PtiloXPayload? _capabilities;
  PtiloXPayload? _sessionAccount;
  List<PtiloXPayload> _browserProfiles = const [];
  String? _selectedProfileId;
  bool _busy = false;
  PtiloXSection _section = PtiloXSection.account;
  PtiloFeedLayoutMode _fallbackLayoutMode = PtiloFeedLayoutMode.stream;
  String? _errorCode;
  String? _notice;

  // 多标签作品详情状态（对齐 Telegram PtiloLiveDetailHost / PtiloDetailOverlayHost 逻辑）
  List<_XWorkEntry> _works = const [];
  String? _activeWorkId;
  int _activeInitialPage = 0;
  PtiloDetailPresentationStyle _presentationStyle =
      PtiloDetailPresentationStyle.sidePanel;
  PtiloDetailSidebarSide _sidebarSide = PtiloDetailSidebarSide.right;
  bool _sidebarPinned = true;
  double _sidebarWidth = 440;
  bool _autoAdaptForNarrowWidth = true;
  PtiloDetailPresentationStyle _narrowWidthFallbackStyle =
      PtiloDetailPresentationStyle.floatingCenter;

  bool get _isDesktop =>
      !kIsWeb &&
      (defaultTargetPlatform == TargetPlatform.macOS ||
          defaultTargetPlatform == TargetPlatform.windows ||
          defaultTargetPlatform == TargetPlatform.linux);

  _XSearchMode _searchMode = _XSearchMode.posts;
  String _searchProduct = 'Top';
  List<_XPostData> _items = const [];
  String? _nextCursor;
  bool _queryCompleted = false;
  List<_XPostData> _profileItems = const [];
  String? _profileCursor;
  bool _profileLoaded = false;
  final Map<String, bool> _likedOverrides = <String, bool>{};
  final Map<String, int> _likeMirrorSeq = <String, int>{};
  final Map<String, bool> _followedOverrides = <String, bool>{};
  final Map<String, bool> _retweetedOverrides = <String, bool>{};
  final Map<String, bool> _bookmarkedOverrides = <String, bool>{};
  final Map<PtiloXSection, List<_XPostData>> _feedItems = {};
  final Map<PtiloXSection, String?> _feedCursors = {};
  final Map<PtiloXSection, int> _feedBatchMs = {};

  bool get _hasSession => _capabilities?['authenticated'] == true;
  bool get _authenticated => _sessionAccount != null;
  bool get _available => _capabilities?['available'] == true;
  bool get _canInteract => _available && _authenticated && !_busy;
  String get _transport => (_capabilities?['transport'] as String?) ?? 'none';

  bool _cap(String key) => _capabilities?[key] == true;

  _XWorkEntry? get _activeWork {
    if (_works.isEmpty) return null;
    final id = _activeWorkId;
    if (id != null) {
      for (final entry in _works) {
        if (_xPostId(entry.item) == id) return entry;
      }
    }
    return _works.last;
  }

  void _syncDetailPresentation({bool notify = false}) {
    final cfg = loadPtiloDetailCustomization(
      widget.settingsStore,
    ).resolveForContext(PtiloDetailContextIds.other);
    void apply() {
      _presentationStyle = cfg.presentationStyle;
      _sidebarSide = cfg.sidebarSide;
      _sidebarPinned = cfg.sidebarPinned;
      _sidebarWidth = cfg.sidebarWidth.clamp(280.0, 820.0);
      _autoAdaptForNarrowWidth = cfg.autoAdaptForNarrowWidth;
      _narrowWidthFallbackStyle = cfg.narrowWidthFallbackStyle;
    }

    if (notify && mounted) {
      setState(apply);
    } else {
      apply();
    }
  }

  void _onSettingsChanged() => _syncDetailPresentation(notify: true);

  void _onWorkspaceChanged() {
    if (mounted) setState(() {});
  }

  void _openWork(
    _XPostData item, {
    int initialPage = 0,
    List<_XPostData> pool = const [],
  }) {
    final id = _xPostId(item);
    if (id.isEmpty) return;
    final existingIdx = _works.indexWhere((e) => _xPostId(e.item) == id);
    final entry = (item: item, pool: pool, initialPage: initialPage);
    setState(() {
      if (existingIdx >= 0) {
        final next = List<_XWorkEntry>.of(_works);
        next[existingIdx] = entry;
        _works = next;
      } else {
        _works = [..._works, entry];
      }
      _activeWorkId = id;
      _activeInitialPage = initialPage;
    });
  }

  void _selectWorkTab(String id) {
    final idx = _works.indexWhere((e) => _xPostId(e.item) == id);
    if (idx < 0) return;
    setState(() {
      _activeWorkId = id;
      _activeInitialPage = _works[idx].initialPage;
    });
  }

  void _closeWorkTab(String id) {
    final idx = _works.indexWhere((e) => _xPostId(e.item) == id);
    if (idx < 0) return;
    setState(() {
      final next = List<_XWorkEntry>.of(_works)..removeAt(idx);
      _works = next;
      if (next.isEmpty) {
        _activeWorkId = null;
        _activeInitialPage = 0;
      } else if (_activeWorkId == id) {
        final fallback = next[(idx - 1).clamp(0, next.length - 1)];
        _activeWorkId = _xPostId(fallback.item);
        _activeInitialPage = fallback.initialPage;
      }
    });
  }

  void _reorderWorkTabs(int oldIndex, int newIndex) {
    setState(() {
      final next = List<_XWorkEntry>.of(_works);
      final target = newIndex > oldIndex ? newIndex - 1 : newIndex;
      final item = next.removeAt(oldIndex);
      next.insert(target, item);
      _works = next;
    });
  }

  void _closeAllWorkTabs() {
    setState(() {
      _works = const [];
      _activeWorkId = null;
      _activeInitialPage = 0;
    });
  }

  void _switchRelativeWork(int delta) {
    final current = _activeWork;
    if (current == null || current.pool.length < 2) return;
    final currentId = _xPostId(current.item);
    final idx = current.pool.indexWhere((p) => _xPostId(p) == currentId);
    if (idx < 0) return;
    final nextIdx = idx + delta;
    if (nextIdx < 0 || nextIdx >= current.pool.length) return;
    _openWork(current.pool[nextIdx], initialPage: 0, pool: current.pool);
  }

  void _handleChangeDetailStyle(
    PtiloDetailPresentationStyle style,
    PtiloDetailSidebarSide side,
  ) {
    setState(() {
      _presentationStyle = style;
      _sidebarSide = side;
    });
    final store = widget.settingsStore;
    if (store != null) {
      final current = loadPtiloDetailCustomization(store);
      final next = current.updateEffectiveForContext(
        PtiloDetailContextIds.other,
        (c) => c.copyWith(presentationStyle: style, sidebarSide: side),
      );
      unawaited(savePtiloDetailCustomization(store, next));
    }
  }

  void _handleToggleDetailPinned() {
    final nextPinned = !_sidebarPinned;
    setState(() => _sidebarPinned = nextPinned);
    final store = widget.settingsStore;
    if (store != null) {
      final current = loadPtiloDetailCustomization(store);
      final next = current.updateEffectiveForContext(
        PtiloDetailContextIds.other,
        (c) => c.copyWith(sidebarPinned: nextPinned),
      );
      unawaited(savePtiloDetailCustomization(store, next));
    }
  }

  @override
  void initState() {
    super.initState();
    _syncDetailPresentation();
    widget.settingsStore?.addListener(_onSettingsChanged);
    widget.workspaceController?.addListener(_onWorkspaceChanged);
    unawaited(_bootstrap());
  }

  @override
  void didUpdateWidget(covariant PtiloXPage oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.settingsStore != widget.settingsStore) {
      oldWidget.settingsStore?.removeListener(_onSettingsChanged);
      widget.settingsStore?.addListener(_onSettingsChanged);
      _syncDetailPresentation();
    }
    if (oldWidget.workspaceController != widget.workspaceController) {
      oldWidget.workspaceController?.removeListener(_onWorkspaceChanged);
      widget.workspaceController?.addListener(_onWorkspaceChanged);
    }
  }

  @override
  void dispose() {
    widget.settingsStore?.removeListener(_onSettingsChanged);
    widget.workspaceController?.removeListener(_onWorkspaceChanged);
    _homeTabsPresenter.dispose();
    _notificationPresenter.dispose();
    _listPresenter.dispose();
    _dmPresenter.dispose();
    _discoverPresenter.dispose();
    _accountsPresenter.dispose();
    _recommendHistory.dispose();
    _cookieInput.clear();
    _cookieInput.dispose();
    _queryInput.dispose();
    super.dispose();
  }

  String _codeOf(Object error) =>
      error is PtiloBridgeError ? error.code : 'X_UNKNOWN';

  Future<PtiloXPayload?> _refreshSessionStatus() async {
    final caps = await _x.capabilities();
    if (!mounted) return null;
    setState(() {
      _capabilities = caps;
      _sessionAccount = null;
      _profileItems = const [];
      _profileCursor = null;
      _profileLoaded = false;
    });
    if (caps['authenticated'] != true) return null;
    final account = await _x.account();
    if (!mounted) return null;
    _accountsPresenter.recordActiveAccount(
      account,
      browserProfileId: _selectedProfileId,
    );
    unawaited(_notificationPresenter.refreshBadges());
    setState(() {
      _sessionAccount = account;
      _section = PtiloXSection.home;
    });
    return account;
  }

  Future<void> _recordError(Object error) async {
    final code = _codeOf(error);
    var caps = _capabilities;
    if (code == 'X_AUTHENTICATION_REQUIRED') {
      try {
        caps = await _x.capabilities();
      } catch (_) {}
    }
    if (!mounted) return;
    setState(() {
      _errorCode = code;
      if (code == 'X_AUTHENTICATION_REQUIRED') {
        _capabilities = caps;
        _sessionAccount = null;
        _profileItems = const [];
        _profileCursor = null;
        _profileLoaded = false;
        _works = const [];
        _activeWorkId = null;
      }
    });
  }

  Future<void> _bootstrap() async {
    setState(() {
      _busy = true;
      _errorCode = null;
    });
    try {
      await _hydrateLocalLikes();
      try {
        await _x.restore();
      } catch (_) {}
      try {
        await _refreshSessionStatus();
      } catch (e) {
        await _recordError(e);
      }
      List<PtiloXPayload> profiles = const [];
      String? defaultProfileId;
      if (_isDesktop) {
        try {
          final discovered = await _x.listBrowserProfiles();
          profiles = discovered.profiles;
          defaultProfileId = discovered.defaultProfileId;
        } catch (_) {
          profiles = const [];
        }
      }
      if (!mounted) return;
      setState(() {
        _browserProfiles = profiles;
        _selectedProfileId ??= defaultProfileId;
      });
    } catch (e) {
      await _recordError(e);
    } finally {
      if (mounted) {
        setState(() => _busy = false);
        _restoreCachedFeeds();
        if (_authenticated && _available && widget.autoRefreshOnOpen) {
          unawaited(_loadFeed(_section));
        }
      }
    }
  }

  Future<void> _refreshCapabilities() async {
    if (_busy) return;
    setState(() {
      _busy = true;
      _errorCode = null;
    });
    try {
      await _refreshSessionStatus();
    } catch (e) {
      await _recordError(e);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _openLoginInBrowser() async {
    if (_busy) return;
    final s = xStrings(context);
    setState(() {
      _busy = true;
      _errorCode = null;
      _notice = null;
    });
    try {
      await _x.openLoginInBrowser();
      if (!mounted) return;
      setState(() => _notice = s.browserOpenedNotice);
    } catch (e) {
      if (!mounted) return;
      setState(() => _errorCode = _codeOf(e));
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _importFromBrowser() async {
    if (_busy) return;
    final s = xStrings(context);
    setState(() {
      _busy = true;
      _errorCode = null;
      _notice = null;
    });
    try {
      final label = await _x.importFromBrowser(profileId: _selectedProfileId);
      final account = await _refreshSessionStatus();
      if (account == null) {
        throw const PtiloBridgeError(
          code: 'X_AUTHENTICATION_REQUIRED',
          message: 'X account verification failed',
        );
      }
      if (!mounted) return;
      setState(() {
        _notice = '${s.browserImportedPrefix}$label · @${account['handle']}';
      });
    } catch (e) {
      await _recordError(e);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _importSession() async {
    final raw = _cookieInput.text.trim();
    if (raw.isEmpty || _busy) return;
    _cookieInput.clear();
    final s = xStrings(context);
    setState(() {
      _busy = true;
      _errorCode = null;
      _notice = null;
    });
    try {
      await _x.importBrowserJson(raw);
      final account = await _refreshSessionStatus();
      if (account == null) {
        throw const PtiloBridgeError(
          code: 'X_AUTHENTICATION_REQUIRED',
          message: 'X account verification failed',
        );
      }
      if (!mounted) return;
      setState(() {
        _notice = '${s.importSuccess} · @${account['handle']}';
      });
    } catch (e) {
      await _recordError(e);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _pushSession() async {
    if (_busy) return;
    final s = xStrings(context);
    setState(() {
      _busy = true;
      _errorCode = null;
      _notice = null;
    });
    try {
      await _x.push();
      if (!mounted) return;
      setState(() => _notice = s.pushSuccess);
    } catch (e) {
      await _recordError(e);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _pullSession() async {
    if (_busy) return;
    final s = xStrings(context);
    setState(() {
      _busy = true;
      _errorCode = null;
      _notice = null;
    });
    try {
      await _x.pull();
      final account = await _refreshSessionStatus();
      if (account == null) {
        throw const PtiloBridgeError(
          code: 'X_AUTHENTICATION_REQUIRED',
          message: 'X account verification failed',
        );
      }
      if (!mounted) return;
      setState(() {
        _notice = '${s.pullSuccess} · @${account['handle']}';
      });
    } catch (e) {
      await _recordError(e);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _revokeSession() async {
    if (_busy) return;
    final s = xStrings(context);
    var removeRemote = false;
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (dialogCtx) => StatefulBuilder(
        builder: (dialogCtx, setDialogState) => AlertDialog(
          title: Text(s.revokeConfirmTitle),
          content: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(s.revokeConfirmBody),
              const SizedBox(height: 8),
              CheckboxListTile(
                contentPadding: EdgeInsets.zero,
                value: removeRemote,
                onChanged: (v) =>
                    setDialogState(() => removeRemote = v == true),
                title: Text(s.revokeAlsoRemote),
              ),
            ],
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.pop(dialogCtx, false),
              child: Text(
                MaterialLocalizations.of(dialogCtx).cancelButtonLabel,
              ),
            ),
            FilledButton(
              onPressed: () => Navigator.pop(dialogCtx, true),
              child: Text(s.revokeButton),
            ),
          ],
        ),
      ),
    );
    if (!mounted || confirmed != true) return;
    setState(() {
      _busy = true;
      _errorCode = null;
      _notice = null;
    });
    try {
      await _x.revoke(removeRemote: removeRemote);
      await _refreshSessionStatus();
      if (!mounted) return;
      setState(() {
        _items = const [];
        _nextCursor = null;
        _profileItems = const [];
        _profileCursor = null;
        _profileLoaded = false;
        _feedItems.clear();
        _feedCursors.clear();
        _feedBatchMs.clear();
        _likedOverrides.clear();
        _followedOverrides.clear();
        _retweetedOverrides.clear();
        _bookmarkedOverrides.clear();
        _homeTabsPresenter.clearAll();
        _works = const [];
        _activeWorkId = null;
        _notice = s.revokeSuccess;
      });
    } catch (e) {
      await _recordError(e);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  bool get _canRunCurrentQuery {
    if (!_available || !_authenticated || _busy) return false;
    return switch (_searchMode) {
      _XSearchMode.posts => _cap('searchPosts'),
      _XSearchMode.users => _cap('searchUsers'),
      _XSearchMode.timeline => _cap('userTimeline'),
    };
  }

  bool _canLoadFeed(PtiloXSection section) =>
      _available &&
      _authenticated &&
      (section == PtiloXSection.home
          ? _cap('homeTimeline')
          : _cap('followingTimeline'));

  Future<void> _loadFeed(PtiloXSection section, {bool append = false}) async {
    if (section != PtiloXSection.home && section != PtiloXSection.following) {
      return;
    }
    if (!_canLoadFeed(section) || _busy) return;
    final cursor = append ? _feedCursors[section] : null;
    if (append && (cursor == null || cursor.isEmpty)) return;
    setState(() {
      _busy = true;
      _errorCode = null;
      _notice = null;
      if (!append) {
        _feedItems[section] = const [];
        _feedCursors[section] = null;
      }
    });
    try {
      final page = section == PtiloXSection.home
          ? await _x.homeTimeline(cursor: cursor)
          : await _x.followingTimeline(cursor: cursor);
      if (!mounted) return;
      final rows = (page['items'] as List? ?? const [])
          .whereType<Map>()
          .map((row) => Map<String, Object?>.from(row))
          .toList(growable: false);
      final nextCursor = page['nextCursor'] as String?;
      final nowMs = DateTime.now().millisecondsSinceEpoch;
      setState(() {
        final existing = append
            ? (_feedItems[section] ?? const <_XPostData>[])
            : const <_XPostData>[];
        final byId = <String, _XPostData>{
          for (final row in existing) _xPostId(row): row,
        };
        for (final row in rows) {
          final id = _xPostId(row);
          if (id.isNotEmpty) byId[id] = row;
        }
        _feedItems[section] = byId.values.toList(growable: false);
        _feedCursors[section] = nextCursor;
        _feedBatchMs[section] = nowMs;
      });
      _recommendHistory.recordBatch(
        accountId: _sessionAccount?['id']?.toString(),
        tabId: section == PtiloXSection.following ? 'following' : 'for_you',
        tabTitle: section == PtiloXSection.following ? '正在关注' : '推荐',
        items: rows,
        nextCursor: nextCursor,
        mergeIntoLatest: append,
      );
    } catch (e) {
      await _recordError(e);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  void _selectSection(PtiloXSection section) {
    if (_section == section) return;
    setState(() => _section = section);
    _restoreCachedFeeds();
    if (widget.autoRefreshOnOpen &&
        (section == PtiloXSection.home || section == PtiloXSection.following) &&
        !_feedItems.containsKey(section)) {
      unawaited(_loadFeed(section));
    }
    if (section == PtiloXSection.notifications && _authenticated && _available) {
      unawaited(_notificationPresenter.ensureLoaded());
    }
    if (section == PtiloXSection.lists && _authenticated && _available) {
      unawaited(_listPresenter.ensureLoaded());
    }
    if (section == PtiloXSection.dm && _authenticated && _available) {
      unawaited(_dmPresenter.ensureRoomsLoaded());
    }
    if (section == PtiloXSection.account && _authenticated && !_profileLoaded) {
      unawaited(_loadProfileTimeline());
    }
  }

  Future<void> _runQuery({bool append = false}) async {
    final value = _queryInput.text.trim();
    if (value.isEmpty || !_canRunCurrentQuery) return;
    if (!append) _discoverPresenter.recordHistory(value);
    setState(() {
      _busy = true;
      _errorCode = null;
      _notice = null;
      _queryCompleted = false;
      if (!append) {
        _items = const [];
        _nextCursor = null;
      }
    });
    try {
      final cursor = append ? _nextCursor : null;
      final page = switch (_searchMode) {
        _XSearchMode.posts => await _x.searchPosts(
          value,
          product: _searchProduct,
          cursor: cursor,
        ),
        _XSearchMode.users => await _x.searchUsers(value, cursor: cursor),
        _XSearchMode.timeline => await _x.userTimeline(value, cursor: cursor),
      };
      if (!mounted) return;
      final rawItems = (page['items'] as List? ?? const [])
          .whereType<Map>()
          .map((m) => Map<String, Object?>.from(m))
          .toList(growable: false);
      setState(() {
        _items = append ? [..._items, ...rawItems] : rawItems;
        _nextCursor = page['nextCursor'] as String?;
        _queryCompleted = true;
      });
    } catch (e) {
      await _recordError(e);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _loadProfileTimeline({bool append = false}) async {
    final account = _sessionAccount;
    if (account == null || !_available || !_cap('userTimeline') || _busy) {
      return;
    }
    final userId = account['id']?.toString() ?? '';
    if (userId.isEmpty) return;
    final cursor = append ? _profileCursor : null;
    if (append && (cursor == null || cursor.isEmpty)) return;
    setState(() {
      _busy = true;
      _errorCode = null;
      _notice = null;
      if (!append) {
        _profileItems = const [];
        _profileCursor = null;
      }
    });
    try {
      final page = await _x.userTimeline(userId, cursor: cursor);
      if (!mounted) return;
      final rows = (page['items'] as List? ?? const [])
          .whereType<Map>()
          .map((row) => Map<String, Object?>.from(row))
          .toList(growable: false);
      setState(() {
        final merged = <_XPostData>[];
        final seenIds = <String>{};
        for (final row in [if (append) ..._profileItems, ...rows]) {
          final id = _xPostId(row);
          if (id.isEmpty || seenIds.add(id)) {
            merged.add(row);
          }
        }
        _profileItems = merged;
        _profileCursor = page['nextCursor'] as String?;
        _profileLoaded = true;
      });
    } catch (e) {
      await _recordError(e);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _performAction(PtiloXAction action, String targetId) async {
    if (!_available || !_authenticated || _busy) return;
    final allowed = switch (action) {
      PtiloXAction.like || PtiloXAction.unlike => _cap('like'),
      PtiloXAction.follow || PtiloXAction.unfollow => _cap('follow'),
      PtiloXAction.retweet ||
      PtiloXAction.unretweet ||
      PtiloXAction.bookmark ||
      PtiloXAction.unbookmark ||
      PtiloXAction.deletePost ||
      PtiloXAction.block ||
      PtiloXAction.unblock ||
      PtiloXAction.mute ||
      PtiloXAction.unmute => true,
    };
    if (!allowed) return;
    final s = xStrings(context);
    setState(() {
      _busy = true;
      _errorCode = null;
      _notice = null;
    });
    try {
      await _x.action(action, targetId);
      if (!mounted) return;
      setState(() {
        switch (action) {
          case PtiloXAction.like:
            _likedOverrides[targetId] = true;
          case PtiloXAction.unlike:
            _likedOverrides[targetId] = false;
          case PtiloXAction.retweet:
            _retweetedOverrides[targetId] = true;
          case PtiloXAction.unretweet:
            _retweetedOverrides[targetId] = false;
          case PtiloXAction.bookmark:
            _bookmarkedOverrides[targetId] = true;
          case PtiloXAction.unbookmark:
            _bookmarkedOverrides[targetId] = false;
          case PtiloXAction.follow:
            _followedOverrides[targetId] = true;
          case PtiloXAction.unfollow:
            _followedOverrides[targetId] = false;
          case PtiloXAction.deletePost:
          case PtiloXAction.block:
          case PtiloXAction.unblock:
          case PtiloXAction.mute:
          case PtiloXAction.unmute:
            break;
        }
        _notice = s.actionSucceeded;
      });
    } catch (e) {
      await _recordError(e);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final s = xStrings(context);
    final gap = CalmMetrics.of(context).compactRowVPadding;
    final topInset = widget.sidebar == null && widget.shellBuilder == null
        ? VenireWindowChromeScope.topInsetOf(context)
        : 0.0;
    final content = Scaffold(
      body: SafeArea(
        top: topInset == 0,
        child: Column(
          children: [
            if (topInset > 0) SizedBox(height: topInset),
            _buildUnifiedTopBar(context, s, gap),
            if (_busy) const LinearProgressIndicator(minHeight: 2),
            if (widget.sidebar == null && widget.shellBuilder == null)
              _buildMobileSectionSwitch(context, s, gap),
            Expanded(
              child: switch (_section) {
                PtiloXSection.home => _buildFlareHomeSection(context, s, gap),
                PtiloXSection.following =>
                  _buildTimelineTab(context, s, gap, _section),
                PtiloXSection.search => _buildSearchTab(context, s, gap),
                PtiloXSection.notifications => XNotificationsView(
                  presenter: _notificationPresenter,
                  onOpenPost: (post) => _openPostDetail(
                    post['id']?.toString() ?? '',
                    initialPost: post,
                  ),
                  onOpenUser: (uid, handle) =>
                      _openUserProfile(userId: uid, handle: handle),
                ),
                PtiloXSection.lists => XListsView(
                  presenter: _listPresenter,
                  onOpenPost: (post) => _openPostDetail(
                    post['id']?.toString() ?? '',
                    initialPost: post,
                  ),
                  onOpenUser: (uid, handle) =>
                      _openUserProfile(userId: uid, handle: handle),
                ),
                PtiloXSection.dm => XDmView(
                  presenter: _dmPresenter,
                  myUserId: _sessionAccount?['id']?.toString(),
                ),
                PtiloXSection.account => _buildOverviewTab(context, s, gap),
                PtiloXSection.settings =>
                  widget.settingsBuilder?.call(context) ?? const SizedBox.shrink(),
              },
            ),
          ],
        ),
      ),
    );
    final body = _section == PtiloXSection.settings && widget.settingsBuilder != null
        ? widget.settingsBuilder!(context)
        : _wrapWithWorkDetail(context, content);
    if (widget.shellBuilder != null) {
      return widget.shellBuilder!(
        _section,
        _selectSection,
        KeyedSubtree(key: const ValueKey('x-content'), child: body),
      );
    }
    return Row(
      children: [
        if (widget.sidebar != null) widget.sidebar!(_section, _selectSection),
        Expanded(key: const ValueKey('x-content'), child: body),
      ],
    );
  }

}
