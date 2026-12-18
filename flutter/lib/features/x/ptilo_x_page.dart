import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_media_player/venire_media_player.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';
import 'package:venire_side_detail/venire_side_detail.dart';
import 'package:venire_window_chrome/venire_window_chrome.dart';

import '../../core/ptilo_async_image.dart';
import '../../core/ptilo_vector_icons.dart';
import '../../core/ptilo_x_client.dart';
import '../../i18n/strings.g.dart';
import '../../shell/ptilo_page_badge.dart';
import '../../shell/ptilo_structural_back_policy.dart';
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
part 'ptilo_x_revoke.dart';
part 'ptilo_x_sections.dart';
part 'ptilo_x_flare_home.dart';
part 'ptilo_x_optimistic_like.dart';

enum PtiloXSection {
  home,
  following,
  search,
  notifications,
  lists,
  dm,
  account,
  settings,
}

typedef XSidebarBuilder = Widget Function(
  PtiloXSection active,
  ValueChanged<PtiloXSection> onSelect,
);
typedef XShellBuilder = Widget Function(
  PtiloXSection active,
  ValueChanged<PtiloXSection> onSelect,
  Widget body,
);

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
    this.bubbleStage,
    this.bubbleFocused = false,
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
  final Widget? bubbleStage;
  final bool bubbleFocused;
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
  // 同一条时间线在页面和详情背景之间移动时保留滚动状态。
  final _contentKey = GlobalKey();
  late final PtiloXClient _x =
      widget.xClient ??
      widget.workspaceController?.xClient ??
      PtiloXClient(widget.client);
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
      XSearchDiscoverPresenter(client: _x, settingsStore: widget.settingsStore);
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
  bool _topChromeCollapsed = false;
  PtiloXSection _section = PtiloXSection.home;
  int _sessionEpoch = 0;
  String? _cachedAccountId;
  String? get _feedAccountId =>
      _sessionAccount?['id']?.toString() ?? _cachedAccountId;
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

  void _resizeWorkSidebar(double delta) {
    setState(() => _sidebarWidth = (_sidebarWidth + delta).clamp(280.0, 820.0));
  }

  void _syncDetailPresentation({bool notify = false}) {
    final cfg = loadPtiloDetailCustomization(widget.settingsStore)
        .resolveForContext(PtiloDetailContextIds.other);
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

  Future<PtiloXPayload?> _refreshSessionStatus({bool startup = false}) async {
    final epoch = ++_sessionEpoch;
    final caps = await _x.capabilities();
    if (!mounted || epoch != _sessionEpoch) return null;
    final fingerprint = _x.sessionFingerprint;
    setState(() {
      _capabilities = caps;
      _sessionAccount = null;
      _clearFeeds();
      _profileItems = const [];
      _profileCursor = null;
      _profileLoaded = false;
      if (!_hasSession) _section = PtiloXSection.account;
      if (startup) _busy = false;
    });
    if (!_hasSession) return null;
    if (startup) {
      if (fingerprint != null) {
        _cachedAccountId = _accountsPresenter.slots
            .where(
              (slot) => slot.sessionFingerprint == fingerprint && slot.id.isNotEmpty,
            )
            .firstOrNull?.id;
        _restoreCachedFeeds();
        unawaited(_hydrateSocialCacheFeeds());
      }
      if (widget.autoRefreshOnOpen) unawaited(_loadFeed(_section));
    }
    PtiloXPayload account;
    try {
      account = await _x.account();
    } catch (error) {
      if (!mounted || epoch != _sessionEpoch) return null;
      if (!startup || _codeOf(error) == 'X_AUTHENTICATION_REQUIRED') rethrow;
      return null;
    }
    if (!mounted ||
        epoch != _sessionEpoch ||
        fingerprint != _x.sessionFingerprint) {
      return null;
    }
    _accountsPresenter.recordActiveAccount(
      account,
      sessionFingerprint: fingerprint,
      browserProfileId: startup ? null : _selectedProfileId,
    );
    unawaited(_notificationPresenter.refreshBadges());
    final hydrate = _cachedAccountId != account['id']?.toString();
    setState(() {
      if (_cachedAccountId != null && hydrate) _clearFeeds();
      _sessionAccount = account;
      if (!startup) _section = PtiloXSection.home;
    });
    if (hydrate) {
      _restoreCachedFeeds();
      unawaited(_hydrateSocialCacheFeeds());
    }
    if (startup && _section == PtiloXSection.account) {
      unawaited(_loadProfileTimeline());
    }
    return account;
  }

  void _clearFeeds() {
    _cachedAccountId = null;
    _feedItems.clear();
    _feedCursors.clear();
    _feedBatchMs.clear();
  }

  Future<void> _recordError(Object error) async {
    final code = _codeOf(error);
    var caps = _capabilities;
    if (code == 'X_AUTHENTICATION_REQUIRED') {
      final epoch = ++_sessionEpoch;
      try {
        caps = await _x.capabilities();
      } catch (_) {}
      if (epoch != _sessionEpoch) return;
    }
    if (!mounted) return;
    setState(() {
      _errorCode = code;
      if (code == 'X_AUTHENTICATION_REQUIRED') {
        _capabilities = {...?caps, 'authenticated': false};
        _clearFeeds();
        _section = PtiloXSection.account;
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
    _busy = true;
    unawaited(_hydrateLocalLikes());
    if (_isDesktop) unawaited(_discoverProfiles());
    try {
      await _x.ensureRestored();
      if (mounted) await _refreshSessionStatus(startup: true);
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _busy = false;
        _section = PtiloXSection.account;
      });
      await _recordError(e);
    }
  }

  Future<void> _discoverProfiles() async {
    try {
      final discovered = await _x.listBrowserProfiles();
      if (!mounted) return;
      setState(() {
        _browserProfiles = discovered.profiles;
        _selectedProfileId ??= discovered.defaultProfileId;
      });
    } catch (_) {
      // Manual import remains available without browser discovery.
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
      _hasSession &&
      (section == PtiloXSection.home
          ? _cap('homeTimeline')
          : _cap('followingTimeline'));

  Future<void> _loadFeed(PtiloXSection section, {bool append = false}) async {
    if (section != PtiloXSection.home && section != PtiloXSection.following) {
      return;
    }
    if (!_canLoadFeed(section) || _busy) return;
    final epoch = _sessionEpoch;
    final cursor = append ? _feedCursors[section] : null;
    if (append && (cursor == null || cursor.isEmpty)) return;
    setState(() {
      _busy = true;
      _errorCode = null;
      _notice = null;
      if (!append) {
        _feedCursors[section] = null;
      }
    });
    try {
      final page = section == PtiloXSection.home
          ? await _x.homeTimeline(cursor: cursor)
          : await _x.followingTimeline(cursor: cursor);
      if (!mounted || epoch != _sessionEpoch) return;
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
      if (_feedAccountId == null) return;
      _recommendHistory.recordBatch(
        accountId: _feedAccountId,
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
    setState(() {
      _section = section;
      _topChromeCollapsed = false;
    });
    _restoreCachedFeeds();
    unawaited(_hydrateSocialCacheFeeds());
    if (widget.autoRefreshOnOpen &&
        (section == PtiloXSection.home || section == PtiloXSection.following) &&
        !_feedItems.containsKey(section)) {
      unawaited(_loadFeed(section));
    }
    if (section == PtiloXSection.notifications &&
        _authenticated &&
        _available) {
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
    final isEmbedded =
        widget.embedded || VenireViewportScope.inSwimlaneOf(context);
    final topInset =
        !isEmbedded && widget.sidebar == null && widget.shellBuilder == null
        ? VenireWindowChromeScope.topInsetOf(context)
        : 0.0;
    final isCompactX = VenireViewportScope.isCompactOf(context);
    final collapseTopChrome = isCompactX && _topChromeCollapsed && _section != PtiloXSection.dm;
    final content = Scaffold(
      key: _contentKey,
      body: SafeArea(
        top: topInset == 0,
        bottom: false,
        child: Column(
          children: [
            if (topInset > 0) SizedBox(height: topInset),
            ClipRect(
              child: AnimatedAlign(
                duration: const Duration(milliseconds: 220),
                curve: Curves.easeOutCubic,
                alignment: Alignment.topCenter,
                heightFactor: collapseTopChrome ? 0.0 : 1.0,
                child: AnimatedOpacity(
                  duration: const Duration(milliseconds: 180),
                  opacity: collapseTopChrome ? 0.0 : 1.0,
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      _buildUnifiedTopBar(context, s, gap),
                      if (widget.sidebar == null && widget.shellBuilder == null)
                        _buildMobileSectionSwitch(context, s, gap),
                    ],
                  ),
                ),
              ),
            ),
            if (_busy) const LinearProgressIndicator(minHeight: 2),
            Expanded(
              child: NotificationListener<ScrollUpdateNotification>(
                onNotification: (notification) {
                  if (!isCompactX ||
                      notification.metrics.axis != Axis.vertical ||
                      _section == PtiloXSection.dm) {
                    return false;
                  }
                  final delta = notification.scrollDelta ?? 0.0;
                  final pixels = notification.metrics.pixels;
                  if (pixels <= 8 && _topChromeCollapsed) {
                    setState(() => _topChromeCollapsed = false);
                  } else if (pixels > 48 && delta > 8 && !_topChromeCollapsed) {
                    setState(() => _topChromeCollapsed = true);
                  } else if (delta < -8 && _topChromeCollapsed) {
                    setState(() => _topChromeCollapsed = false);
                  }
                  return false;
                },
                child: switch (_section) {
                PtiloXSection.home => _buildFlareHomeSection(context, s, gap),
                PtiloXSection.following => _buildTimelineTab(
                  context,
                  s,
                  gap,
                  _section,
                ),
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
                  widget.settingsBuilder?.call(context) ??
                      const SizedBox.shrink(),
              },
              ),
            ),
          ],
        ),
      ),
    );
    final siteBody =
        _section == PtiloXSection.settings && widget.settingsBuilder != null
        ? widget.settingsBuilder!(context)
        : LayoutBuilder(
            builder: (context, box) =>
                _wrapWithWorkDetail(context, content, box.maxWidth),
          );
    final paneChild = _wrapWithBubbleStage(siteBody);
    if (widget.shellBuilder != null) {
      return widget.shellBuilder!(
        _section,
        _selectSection,
        KeyedSubtree(key: const ValueKey('x-content'), child: paneChild),
      );
    }
    return Row(
      children: [
        if (widget.sidebar != null) widget.sidebar!(_section, _selectSection),
        Expanded(key: const ValueKey('x-content'), child: paneChild),
      ],
    );
  }
}
