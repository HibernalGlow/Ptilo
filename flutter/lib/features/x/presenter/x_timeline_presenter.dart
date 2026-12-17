import 'package:flutter/foundation.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';

import '../../../core/ptilo_x_client.dart';

/// Mirrors Flare's `TimelinePresenter.kt`:
/// Generic cursor-paginated timeline presenter with optimistic interaction
/// state (like, retweet, bookmark, delete, not-interested, poll vote).
final class XTimelinePresenter extends ChangeNotifier {
  XTimelinePresenter({
    required this.client,
    required this.loader,
    this.id,
    this.onPersistLocalLike,
    this.onLikeMirrorError,
  });

  final PtiloXClient client;
  final String? id;
  final Future<PtiloXPayload> Function(String? cursor) loader;
  final Future<void> Function(PtiloXPayload post, bool nextLiked)?
      onPersistLocalLike;
  final void Function(String postId, bool nextLiked, String errorCode)?
      onLikeMirrorError;

  List<PtiloXPayload> _items = const [];
  String? _nextCursor;
  bool _loading = false;
  bool _disposed = false;

  @override
  void dispose() {
    _disposed = true;
    super.dispose();
  }
  bool _loaded = false;
  String? _errorCode;

  List<PtiloXPayload> get items => _items;
  String? get nextCursor => _nextCursor;
  bool get loading => _loading;
  bool get loaded => _loaded;
  bool get hasMore => _nextCursor != null && _nextCursor!.isNotEmpty;
  String? get errorCode => _errorCode;

  String _codeOf(Object error) =>
      error is PtiloBridgeError ? error.code : 'X_UNKNOWN';

  Future<void> refresh() => _load(append: false);

  Future<void> loadMore() async {
    if (!hasMore) return;
    await _load(append: true);
  }

  Future<void> ensureLoaded() async {
    if (_loaded || _loading) return;
    await refresh();
  }

  Future<void> _load({required bool append}) async {
    if (_loading) return;
    final cursor = append ? _nextCursor : null;
    if (append && (cursor == null || cursor.isEmpty)) return;
    _loading = true;
    _errorCode = null;
    notifyListeners();
    try {
      final page = await loader(cursor);
      final rows = (page['items'] as List? ?? const [])
          .whereType<Map>()
          .map((m) => Map<String, Object?>.from(m))
          .toList(growable: false);
      if (!append) {
        _items = rows;
      } else {
        final merged = <String, PtiloXPayload>{
          for (final item in _items) _postId(item): item,
        };
        for (final row in rows) {
          final key = _postId(row);
          if (key.isNotEmpty) merged[key] = row;
        }
        _items = merged.values.toList(growable: false);
      }
      _nextCursor = page['nextCursor'] as String?;
      _loaded = true;
    } catch (e) {
      _errorCode = _codeOf(e);
    } finally {
      _loading = false;
      if (!_disposed) notifyListeners();
    }
  }

  void prependPost(PtiloXPayload post) {
    final pid = _postId(post);
    if (pid.isEmpty) return;
    _items = [
      post,
      ..._items.where((e) => _postId(e) != pid),
    ];
    notifyListeners();
  }

  void removePost(String postId) {
    final next = _items.where((e) => _postId(e) != postId).toList(growable: false);
    if (next.length == _items.length) return;
    _items = next;
    notifyListeners();
  }

  void patchPost(String postId, PtiloXPayload Function(PtiloXPayload) updater) {
    var changed = false;
    final next = _items.map((item) {
      if (_postId(item) != postId) return item;
      changed = true;
      return updater(Map<String, Object?>.from(item));
    }).toList(growable: false);
    if (changed) {
      _items = next;
      notifyListeners();
    }
  }

  Future<void> toggleLike(String postId, bool currentlyLiked) async {
    final nextLiked = !currentlyLiked;
    PtiloXPayload? targetPost;
    for (final item in _items) {
      if (_postId(item) == postId) {
        targetPost = Map<String, Object?>.from(item);
        break;
      }
    }
    patchPost(postId, (p) {
      final count = (p['favoriteCount'] as num?)?.toInt() ?? 0;
      p['favorited'] = nextLiked;
      p['favoriteCount'] = (count + (nextLiked ? 1 : -1)).clamp(0, 1 << 30);
      return p;
    });
    if (targetPost != null && onPersistLocalLike != null) {
      try {
        await onPersistLocalLike!(targetPost, nextLiked);
      } catch (_) {}
    }
    try {
      await client.action(
        nextLiked ? PtiloXAction.like : PtiloXAction.unlike,
        postId,
      );
    } catch (e) {
      final code = _codeOf(e);
      _errorCode = code;
      notifyListeners();
      onLikeMirrorError?.call(postId, nextLiked, code);
    }
  }

  Future<void> toggleRetweet(String postId, bool currentlyRetweeted) async {
    final nextRt = !currentlyRetweeted;
    patchPost(postId, (p) {
      final count = (p['retweetCount'] as num?)?.toInt() ?? 0;
      p['retweeted'] = nextRt;
      p['retweetCount'] = (count + (nextRt ? 1 : -1)).clamp(0, 1 << 30);
      return p;
    });
    try {
      await client.action(
        nextRt ? PtiloXAction.retweet : PtiloXAction.unretweet,
        postId,
      );
    } catch (e) {
      patchPost(postId, (p) {
        final count = (p['retweetCount'] as num?)?.toInt() ?? 0;
        p['retweeted'] = currentlyRetweeted;
        p['retweetCount'] = (count + (currentlyRetweeted ? 1 : -1)).clamp(0, 1 << 30);
        return p;
      });
      _errorCode = _codeOf(e);
      notifyListeners();
    }
  }

  Future<void> toggleBookmark(String postId, bool currentlyBookmarked) async {
    final nextBm = !currentlyBookmarked;
    patchPost(postId, (p) {
      p['bookmarked'] = nextBm;
      return p;
    });
    try {
      await client.action(
        nextBm ? PtiloXAction.bookmark : PtiloXAction.unbookmark,
        postId,
      );
    } catch (e) {
      patchPost(postId, (p) {
        p['bookmarked'] = currentlyBookmarked;
        return p;
      });
      _errorCode = _codeOf(e);
      notifyListeners();
    }
  }

  Future<void> deletePost(String postId) async {
    await client.action(PtiloXAction.deletePost, postId);
    removePost(postId);
  }

  Future<void> markNotInterested(String postId, String feedbackMetadata) async {
    await client.notInterested(feedbackMetadata: feedbackMetadata);
    removePost(postId);
  }

  void clear() {
    _items = const [];
    _nextCursor = null;
    _loaded = false;
    _errorCode = null;
    notifyListeners();
  }

  static String _postId(PtiloXPayload item) => item['id']?.toString() ?? '';
}
