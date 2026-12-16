import 'package:flutter/foundation.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';

import '../../../core/ptilo_x_client.dart';
import 'x_timeline_presenter.dart';

/// Mirrors Flare's `ListPresenter.kt`:
/// List directory, CRUD (create/update/delete), list members, and list timeline.
final class XListPresenter extends ChangeNotifier {
  XListPresenter({required this.client});

  final PtiloXClient client;

  List<PtiloXPayload> _lists = const [];
  String? _nextCursor;
  bool _loading = false;
  bool _loaded = false;
  String? _errorCode;

  PtiloXPayload? _activeList;
  List<PtiloXPayload> _members = const [];
  XTimelinePresenter? _activeTimeline;

  List<PtiloXPayload> get lists => _lists;
  bool get hasMore => _nextCursor != null && _nextCursor!.isNotEmpty;
  bool get loading => _loading;
  bool get loaded => _loaded;
  String? get errorCode => _errorCode;
  PtiloXPayload? get activeList => _activeList;
  List<PtiloXPayload> get members => _members;
  XTimelinePresenter? get activeTimeline => _activeTimeline;

  String _codeOf(Object error) =>
      error is PtiloBridgeError ? error.code : 'X_UNKNOWN';

  Future<void> ensureLoaded() async {
    if (_loaded || _loading) return;
    await refresh();
  }

  Future<void> refresh({bool append = false}) async {
    if (_loading) return;
    final cursor = append ? _nextCursor : null;
    if (append && (cursor == null || cursor.isEmpty)) return;
    _loading = true;
    _errorCode = null;
    notifyListeners();
    try {
      final page = await client.lists(cursor: cursor);
      final rows = (page['items'] as List? ?? const [])
          .whereType<Map>()
          .map((m) => Map<String, Object?>.from(m))
          .toList(growable: false);
      _lists = append ? [..._lists, ...rows] : rows;
      _nextCursor = page['nextCursor'] as String?;
      _loaded = true;
    } catch (e) {
      _errorCode = _codeOf(e);
    } finally {
      _loading = false;
      notifyListeners();
    }
  }

  Future<void> openList(PtiloXPayload list) async {
    final id = list['id']?.toString() ?? '';
    if (id.isEmpty) return;
    _activeTimeline?.dispose();
    _activeList = list;
    _members = const [];
    _activeTimeline = XTimelinePresenter(
      client: client,
      id: 'list:$id',
      loader: (cursor) => client.listTimeline(id, cursor: cursor),
    );
    notifyListeners();
    await _activeTimeline!.refresh();
  }

  void closeActiveList() {
    _activeTimeline?.dispose();
    _activeTimeline = null;
    _activeList = null;
    _members = const [];
    notifyListeners();
  }

  Future<void> loadMembers(String listId) async {
    try {
      final page = await client.listMembers(listId);
      _members = (page['items'] as List? ?? const [])
          .whereType<Map>()
          .map((m) => Map<String, Object?>.from(m))
          .toList(growable: false);
      notifyListeners();
    } catch (e) {
      _errorCode = _codeOf(e);
      notifyListeners();
    }
  }

  Future<void> createList({
    required String name,
    String description = '',
    bool isPrivate = false,
  }) async {
    final created = await client.createList(
      name: name,
      description: description,
      isPrivate: isPrivate,
    );
    _lists = [created, ..._lists];
    notifyListeners();
  }

  Future<void> updateList({
    required String listId,
    required String name,
    String description = '',
    bool isPrivate = false,
  }) async {
    final updated = await client.updateList(
      listId: listId,
      name: name,
      description: description,
      isPrivate: isPrivate,
    );
    _lists = _lists
        .map((l) => l['id']?.toString() == listId ? updated : l)
        .toList(growable: false);
    if (_activeList?['id']?.toString() == listId) {
      _activeList = updated;
    }
    notifyListeners();
  }

  Future<void> deleteList(String listId) async {
    await client.deleteList(listId);
    _lists = _lists
        .where((l) => l['id']?.toString() != listId)
        .toList(growable: false);
    if (_activeList?['id']?.toString() == listId) {
      closeActiveList();
    } else {
      notifyListeners();
    }
  }

  Future<void> addMember(String listId, String userId) async {
    await client.listAddMember(listId, userId);
    await loadMembers(listId);
  }

  Future<void> removeMember(String listId, String userId) async {
    await client.listRemoveMember(listId, userId);
    _members = _members
        .where((u) => u['id']?.toString() != userId)
        .toList(growable: false);
    notifyListeners();
  }

  @override
  void dispose() {
    _activeTimeline?.dispose();
    super.dispose();
  }
}
