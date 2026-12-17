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
  bool _disposed = false;
  String? _errorCode;
  final Map<String, XTimelinePresenter> _tabPresenters = {};

  PtiloXPayload? get user => _user;
  String get activeTab => _activeTab;
  bool get loading => _loading;
  String? get errorCode => _errorCode;

  String get _cleanUserId {
    final raw = userId?.trim() ?? '';
    return raw.startsWith('x:') ? raw.substring(2).trim() : raw;
  }

  String get _cleanHandle =>
      (handle ?? '').trim().replaceFirst(RegExp(r'^@+'), '');

  String get resolvedUserId {
    final loadedId = _user?['id']?.toString().trim() ?? '';
    if (loadedId.isNotEmpty) return loadedId;
    final cid = _cleanUserId;
    if (cid.isNotEmpty && RegExp(r'^\d+$').hasMatch(cid)) return cid;
    return '';
  }

  XTimelinePresenter? get activeTimeline {
    final uid = resolvedUserId;
    if (uid.isEmpty) return null;
    final tab = _activeTab;
    return _tabPresenters.putIfAbsent(
      '$uid:$tab',
      () => XTimelinePresenter(
        client: client,
        id: 'user:$uid:$tab',
        loader: (cursor) => client.userTimeline(uid, tab: tab, cursor: cursor),
      ),
    );
  }

  String _codeOf(Object error) =>
      error is PtiloBridgeError ? error.code : 'X_UNKNOWN';

  Future<void> loadProfile() async {
    if (_loading || _disposed) return;
    _loading = true;
    _errorCode = null;
    notifyListeners();
    try {
      if (!client.hasSessionRef) {
        try {
          await client.ensureRestored();
        } catch (_) {}
      }
      if (_disposed) return;
      final cid = _cleanUserId;
      final chandle = _cleanHandle;
      if (cid.isNotEmpty && RegExp(r'^\d+$').hasMatch(cid)) {
        try {
          _user = await client.userById(cid);
        } on PtiloBridgeError catch (error) {
          if (_disposed || error.code == 'X_AUTHENTICATION_REQUIRED') rethrow;
          if (chandle.isNotEmpty) {
            final fallback = await client.userByHandle(chandle);
            if (fallback['id']?.toString() != cid) rethrow;
            _user = fallback;
          } else {
            rethrow;
          }
        }
      } else if (chandle.isNotEmpty) {
        _user = await client.userByHandle(chandle);
      }
    } catch (e) {
      _errorCode = _codeOf(e);
    } finally {
      _loading = false;
      if (!_disposed) {
        if (resolvedUserId.isNotEmpty) {
          activeTimeline?.ensureLoaded();
        }
        notifyListeners();
      }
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
    _disposed = true;
    for (final p in _tabPresenters.values) {
      p.dispose();
    }
    _tabPresenters.clear();
    super.dispose();
  }
}
