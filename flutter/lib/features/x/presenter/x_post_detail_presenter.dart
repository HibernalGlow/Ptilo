import 'package:flutter/foundation.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';

import '../../../core/ptilo_x_client.dart';

/// Mirrors Flare's `PostDetailPresenter.kt`:
/// Loads ancestors + focal post + replies, reply ranking modes, quotes,
/// retweeters, X Articles, and Audio Spaces.
final class XPostDetailPresenter extends ChangeNotifier {
  XPostDetailPresenter({
    required this.client,
    required this.postId,
    PtiloXPayload? initialPost,
  }) : _focalPost = initialPost;

  final PtiloXClient client;
  final String postId;

  PtiloXPayload? _focalPost;
  List<PtiloXPayload> _ancestors = const [];
  List<PtiloXPayload> _replies = const [];
  List<PtiloXPayload> _quotes = const [];
  List<PtiloXPayload> _retweeters = const [];
  PtiloXPayload? _article;
  PtiloXPayload? _audioSpace;
  String? _nextCursor;
  String _rankingMode = 'Relevance';
  bool _loading = false;
  String? _errorCode;

  PtiloXPayload? get focalPost => _focalPost;
  List<PtiloXPayload> get ancestors => _ancestors;
  List<PtiloXPayload> get replies => _replies;
  List<PtiloXPayload> get quotes => _quotes;
  List<PtiloXPayload> get retweeters => _retweeters;
  PtiloXPayload? get article => _article;
  PtiloXPayload? get audioSpace => _audioSpace;
  String get rankingMode => _rankingMode;
  bool get hasMoreReplies => _nextCursor != null && _nextCursor!.isNotEmpty;
  bool get loading => _loading;
  String? get errorCode => _errorCode;

  String _codeOf(Object error) =>
      error is PtiloBridgeError ? error.code : 'X_UNKNOWN';

  Future<void> load({bool append = false}) async {
    if (_loading) return;
    final cursor = append ? _nextCursor : null;
    if (append && (cursor == null || cursor.isEmpty)) return;
    _loading = true;
    _errorCode = null;
    notifyListeners();
    try {
      final detail = await client.postDetail(
        postId,
        cursor: cursor,
        rankingMode: _rankingMode,
      );
      if (!append) {
        final focal = detail['focalPost'];
        if (focal is Map) {
          _focalPost = Map<String, Object?>.from(focal);
        }
        _ancestors = _mapList(detail['ancestors']);
        _replies = _mapList(detail['replies']);
      } else {
        _replies = [..._replies, ..._mapList(detail['replies'])];
      }
      _nextCursor = detail['nextCursor'] as String?;

      if (!append && _focalPost?['isArticle'] == true && _article == null) {
        try {
          _article = await client.article(postId);
        } catch (_) {}
      }
      final spaceId = _focalPost?['audioSpaceId']?.toString();
      if (!append && spaceId != null && spaceId.isNotEmpty && _audioSpace == null) {
        try {
          _audioSpace = await client.audioSpace(spaceId);
        } catch (_) {}
      }
    } catch (e) {
      _errorCode = _codeOf(e);
    } finally {
      _loading = false;
      notifyListeners();
    }
  }

  Future<void> setRankingMode(String mode) async {
    if (_rankingMode == mode) return;
    _rankingMode = mode;
    _nextCursor = null;
    await load(append: false);
  }

  Future<void> loadQuotes() async {
    try {
      final page = await client.postQuotes(postId);
      _quotes = _mapList(page['items']);
      notifyListeners();
    } catch (e) {
      _errorCode = _codeOf(e);
      notifyListeners();
    }
  }

  Future<void> loadRetweeters() async {
    try {
      final page = await client.postRepostedBy(postId);
      _retweeters = _mapList(page['items']);
      notifyListeners();
    } catch (e) {
      _errorCode = _codeOf(e);
      notifyListeners();
    }
  }

  Future<void> votePoll(int choice) async {
    final poll = _focalPost?['poll'];
    if (poll is! Map) return;
    final cardUri = poll['id']?.toString() ?? '';
    final choices = poll['choices'] as List? ?? const [];
    if (cardUri.isEmpty || choices.isEmpty) return;
    final cardName = 'poll${choices.length}choice_text_only';
    await client.votePoll(
      cardUri: cardUri,
      cardName: cardName,
      postId: postId,
      choice: choice,
    );
    await load(append: false);
  }

  static List<PtiloXPayload> _mapList(Object? raw) => (raw as List? ?? const [])
      .whereType<Map>()
      .map((m) => Map<String, Object?>.from(m))
      .toList(growable: false);
}
