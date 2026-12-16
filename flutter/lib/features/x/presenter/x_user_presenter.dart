import 'package:flutter/foundation.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';

import '../../../core/ptilo_x_client.dart';
import 'x_timeline_presenter.dart';

/// Mirrors Flare's `UserPresenter.kt`:
/// Loads user profile, manages all 7 Flare profile tabs (tweets, replies,
/// media, likes, highlights, articles, reposts), and relation mutations.
final class XUserPresenter extends ChangeNotifier {
  XUserPresenter({
    required this.client,
    this.userId,
    this.handle,
    PtiloXPayload? initialUser,
  }) : _user = initialUser;

  final PtiloXClient client;
  final String? userId;
  final String? handle;

  static const List<(String id, String label)> profileTabs = [
    ('tweets', '帖子'),
    ('replies', '回复'),
    ('media', '媒体'),
    ('likes', '喜欢'),
    ('highlights', '精选'),
    ('articles', '长文'),
    ('reposts', '转发'),
  ];

  PtiloXPayload? _user;
  String _activeTab = 'tweets';
  bool _loading = false;
  String? _errorCode;
  final Map<String, XTimelinePresenter> _tabPresenters = {};

  PtiloXPayload? get user => _user;
  String get activeTab => _activeTab;
  bool get loading => _loading;
  String? get errorCode => _errorCode;

  String get resolvedUserId =>
      _user?['id']?.toString() ?? userId ?? '';

  XTimelinePresenter? get activeTimeline {
    final uid = resolvedUserId;
    if (uid.isEmpty) return null;
    return _tabPresenters.putIfAbsent(
      _activeTab,
      () => XTimelinePresenter(
        client: client,
        id: 'user:$uid:$_activeTab',
        loader: (cursor) =>
            client.userTimeline(uid, tab: _activeTab, cursor: cursor),
      ),
    );
  }

  String _codeOf(Object error) =>
      error is PtiloBridgeError ? error.code : 'X_UNKNOWN';

  Future<void> loadProfile() async {
    if (_loading) return;
    _loading = true;
    _errorCode = null;
    notifyListeners();
    try {
      if (userId != null && userId!.isNotEmpty) {
        _user = await client.userById(userId!);
      } else if (handle != null && handle!.isNotEmpty) {
        _user = await client.userByHandle(handle!);
      }
      activeTimeline?.ensureLoaded();
    } catch (e) {
      _errorCode = _codeOf(e);
    } finally {
      _loading = false;
      notifyListeners();
    }
  }

  void selectTab(String tab) {
    if (_activeTab == tab) return;
    _activeTab = tab;
    notifyListeners();
    activeTimeline?.ensureLoaded();
  }

  Future<void> toggleFollow() async {
    final uid = resolvedUserId;
    if (uid.isEmpty) return;
    final currently = _user?['following'] == true;
    await client.action(
      currently ? PtiloXAction.unfollow : PtiloXAction.follow,
      uid,
    );
    _user = {...?_user, 'following': !currently};
    notifyListeners();
  }

  Future<void> toggleBlock() async {
    final uid = resolvedUserId;
    if (uid.isEmpty) return;
    final currently = _user?['blocking'] == true;
    await client.action(
      currently ? PtiloXAction.unblock : PtiloXAction.block,
      uid,
    );
    _user = {...?_user, 'blocking': !currently};
    notifyListeners();
  }

  Future<void> toggleMute() async {
    final uid = resolvedUserId;
    if (uid.isEmpty) return;
    final currently = _user?['muting'] == true;
    await client.action(
      currently ? PtiloXAction.unmute : PtiloXAction.mute,
      uid,
    );
    _user = {...?_user, 'muting': !currently};
    notifyListeners();
  }

  @override
  void dispose() {
    for (final p in _tabPresenters.values) {
      p.dispose();
    }
    _tabPresenters.clear();
    super.dispose();
  }
}
