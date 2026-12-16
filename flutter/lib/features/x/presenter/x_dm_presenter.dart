import 'package:flutter/foundation.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';

import '../../../core/ptilo_x_client.dart';

/// Mirrors Flare's `DmPresenter.kt`:
/// DM inbox rooms, conversation message history, send message, mark read,
/// delete message, leave room, and create 1:1 room.
final class XDmPresenter extends ChangeNotifier {
  XDmPresenter({required this.client});

  final PtiloXClient client;

  List<PtiloXPayload> _rooms = const [];
  String? _roomsCursor;
  bool _loadingRooms = false;
  bool _roomsLoaded = false;

  PtiloXPayload? _activeRoom;
  List<PtiloXPayload> _messages = const [];
  String? _messagesCursor;
  bool _loadingMessages = false;
  bool _sending = false;
  String? _errorCode;

  List<PtiloXPayload> get rooms => _rooms;
  bool get hasMoreRooms => _roomsCursor != null && _roomsCursor!.isNotEmpty;
  bool get loadingRooms => _loadingRooms;
  bool get roomsLoaded => _roomsLoaded;

  PtiloXPayload? get activeRoom => _activeRoom;
  List<PtiloXPayload> get messages => _messages;
  bool get hasMoreMessages =>
      _messagesCursor != null && _messagesCursor!.isNotEmpty;
  bool get loadingMessages => _loadingMessages;
  bool get sending => _sending;
  String? get errorCode => _errorCode;

  String _codeOf(Object error) =>
      error is PtiloBridgeError ? error.code : 'X_UNKNOWN';

  Future<void> ensureRoomsLoaded() async {
    if (_roomsLoaded || _loadingRooms) return;
    await refreshRooms();
  }

  Future<void> refreshRooms({bool append = false}) async {
    if (_loadingRooms) return;
    final cursor = append ? _roomsCursor : null;
    if (append && (cursor == null || cursor.isEmpty)) return;
    _loadingRooms = true;
    _errorCode = null;
    notifyListeners();
    try {
      final page = await client.dmRooms(cursor: cursor);
      final rows = (page['items'] as List? ?? const [])
          .whereType<Map>()
          .map((m) => Map<String, Object?>.from(m))
          .toList(growable: false);
      _rooms = append ? [..._rooms, ...rows] : rows;
      _roomsCursor = page['nextCursor'] as String?;
      _roomsLoaded = true;
    } catch (e) {
      _errorCode = _codeOf(e);
    } finally {
      _loadingRooms = false;
      notifyListeners();
    }
  }

  Future<void> openRoom(PtiloXPayload room) async {
    final id = room['id']?.toString() ?? '';
    if (id.isEmpty) return;
    _activeRoom = room;
    _messages = const [];
    _messagesCursor = null;
    notifyListeners();
    await loadMessages(append: false);
  }

  void closeRoom() {
    _activeRoom = null;
    _messages = const [];
    _messagesCursor = null;
    notifyListeners();
  }

  Future<void> loadMessages({bool append = false}) async {
    final roomId = _activeRoom?['id']?.toString() ?? '';
    if (roomId.isEmpty || _loadingMessages) return;
    final cursor = append ? _messagesCursor : null;
    if (append && (cursor == null || cursor.isEmpty)) return;
    _loadingMessages = true;
    _errorCode = null;
    notifyListeners();
    if (!append && _messages.isEmpty) {
      try {
        final cached = await client.cachedDmMessages(roomId);
        final cachedRows = (cached['items'] as List? ?? const [])
            .whereType<Map>()
            .map((m) => Map<String, Object?>.from(m))
            .toList(growable: false);
        if (cachedRows.isNotEmpty && _activeRoom?['id']?.toString() == roomId) {
          _messages = cachedRows;
          notifyListeners();
        }
      } catch (_) {
        // Local cache is best-effort; proceed directly to live fetch.
      }
    }
    try {
      final page = await client.dmMessages(roomId, cursor: cursor);
      final rows = (page['items'] as List? ?? const [])
          .whereType<Map>()
          .map((m) => Map<String, Object?>.from(m))
          .toList(growable: false);
      _messages = append ? [..._messages, ...rows] : rows;
      _messagesCursor = page['nextCursor'] as String?;
      if (!append && _messages.isNotEmpty) {
        final latestId = _messages.first['id']?.toString() ?? '';
        if (latestId.isNotEmpty) {
          try {
            await client.dmMarkRead(roomId, latestId);
          } catch (_) {}
        }
      }
    } catch (e) {
      _errorCode = _codeOf(e);
    } finally {
      _loadingMessages = false;
      notifyListeners();
    }
  }

  Future<void> sendMessage(String text, {String? mediaId}) async {
    final roomId = _activeRoom?['id']?.toString() ?? '';
    final trimmed = text.trim();
    if (roomId.isEmpty || (trimmed.isEmpty && mediaId == null) || _sending) {
      return;
    }
    _sending = true;
    _errorCode = null;
    notifyListeners();
    try {
      final msg = await client.dmSend(
        roomId: roomId,
        text: trimmed,
        mediaId: mediaId,
      );
      _messages = [msg, ..._messages];
    } catch (e) {
      _errorCode = _codeOf(e);
    } finally {
      _sending = false;
      notifyListeners();
    }
  }

  Future<void> deleteMessage(String messageId) async {
    await client.dmDeleteMessage(messageId);
    _messages = _messages
        .where((m) => m['id']?.toString() != messageId)
        .toList(growable: false);
    notifyListeners();
  }

  Future<void> leaveActiveRoom() async {
    final roomId = _activeRoom?['id']?.toString() ?? '';
    if (roomId.isEmpty) return;
    await client.dmLeaveRoom(roomId);
    _rooms = _rooms
        .where((r) => r['id']?.toString() != roomId)
        .toList(growable: false);
    closeRoom();
  }
}
