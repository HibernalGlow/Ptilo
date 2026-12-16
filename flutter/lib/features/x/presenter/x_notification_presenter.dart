import 'package:flutter/foundation.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';

import '../../../core/ptilo_x_client.dart';

/// Mirrors Flare's `NotificationPresenter.kt`:
/// All notifications, Mentions filter, and unread badge counts.
final class XNotificationPresenter extends ChangeNotifier {
  XNotificationPresenter({required this.client});

  final PtiloXClient client;

  bool _mentionsOnly = false;
  List<PtiloXPayload> _items = const [];
  String? _nextCursor;
  bool _loading = false;
  bool _loaded = false;
  int _notificationsUnread = 0;
  int _dmUnread = 0;
  String? _errorCode;

  bool get mentionsOnly => _mentionsOnly;
  List<PtiloXPayload> get items => _items;
  bool get hasMore => _nextCursor != null && _nextCursor!.isNotEmpty;
  bool get loading => _loading;
  bool get loaded => _loaded;
  int get notificationsUnread => _notificationsUnread;
  int get dmUnread => _dmUnread;
  String? get errorCode => _errorCode;

  String _codeOf(Object error) =>
      error is PtiloBridgeError ? error.code : 'X_UNKNOWN';

  Future<void> refreshBadges() async {
    try {
      final badge = await client.badgeCount();
      _notificationsUnread =
          (badge['notificationsUnread'] as num?)?.toInt() ?? 0;
      _dmUnread = (badge['dmUnread'] as num?)?.toInt() ?? 0;
      notifyListeners();
    } catch (_) {}
  }

  void setMentionsOnly(bool mentionsOnly) {
    if (_mentionsOnly == mentionsOnly) return;
    _mentionsOnly = mentionsOnly;
    _items = const [];
    _nextCursor = null;
    _loaded = false;
    notifyListeners();
    refresh();
  }

  Future<void> ensureLoaded() async {
    if (_loaded || _loading) return;
    await refresh();
  }

  Future<void> refresh() => _load(append: false);

  Future<void> loadMore() async {
    if (!hasMore) return;
    await _load(append: true);
  }

  Future<void> _load({required bool append}) async {
    if (_loading) return;
    final cursor = append ? _nextCursor : null;
    if (append && (cursor == null || cursor.isEmpty)) return;
    _loading = true;
    _errorCode = null;
    notifyListeners();
    try {
      final page = await client.notifications(
        mentionsOnly: _mentionsOnly,
        cursor: cursor,
      );
      final rows = (page['items'] as List? ?? const [])
          .whereType<Map>()
          .map((m) => Map<String, Object?>.from(m))
          .toList(growable: false);
      _items = append ? [..._items, ...rows] : rows;
      _nextCursor = page['nextCursor'] as String?;
      _loaded = true;
    } catch (e) {
      _errorCode = _codeOf(e);
    } finally {
      _loading = false;
      notifyListeners();
    }
  }
}
