import 'dart:convert';
import 'dart:math';

import 'package:crypto/crypto.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_secure_store/venire_secure_store.dart';

typedef PtiloXPayload = Map<String, Object?>;

/// Host adapter for one active X account. Session material only travels over
/// the native bridge during import, local restore and explicit encrypted sync.
///
/// Mirrors Flare's `social/xqt` RPC surface 1:1 via `venire_social_core` ABI v2.
final class PtiloXClient {
  PtiloXClient(PtiloCoreClient client, {VenireSecureStore? store})
    : _transport = client.transport,
      _store =
          store ?? FlutterVenireSecureStore.withMacOsLoginKeychainFallback();

  static const _slot = 'ptilo.x.session.v1';
  static const _xLoginUrl =
      'https://x'
      '.com/i/flow/login';
  final PtiloCoreTransport _transport;
  final VenireSecureStore _store;
  String? _reference;
  Future<bool>? _restoreInFlight;

  // Bind cached UI identity to the restored session without persisting its reference.
  String? get sessionFingerprint {
    final ref = _reference;
    return ref == null ? null : sha256.convert(utf8.encode(ref)).toString();
  }

  bool get hasSessionRef => _reference != null;

  static const _capabilityAliases = {
    'searchPosts': 'search_posts',
    'searchUsers': 'search_users',
    'userTimeline': 'user_timeline',
    'homeTimeline': 'home_timeline',
    'followingTimeline': 'following_timeline',
  };
  static const _pageAliases = {
    'nextCursor': 'next_cursor',
    'authorId': 'author_id',
    'createdAt': 'created_at',
    'mediaUrls': 'media_urls',
  };

  Future<PtiloXPayload> _rpc(
    String method, [
    PtiloXPayload params = const {},
  ]) async {
    final response = await _transport.invoke(method, params);
    if (!response.ok) {
      throw response.error ??
          const PtiloBridgeError(
            code: 'X_UNAVAILABLE',
            message: 'X transport unavailable',
          );
    }
    final result = response.result as PtiloXPayload;
    return result['data'] as PtiloXPayload;
  }

  Future<PtiloXPayload?> _read() async {
    final local = await _rpc('x.session.local.read');
    final stored = local['session'];
    if (stored is Map) {
      return Map<String, Object?>.from(stored);
    }
    if (local['migrationChecked'] == true) return null;
    final value = await _store.read(_slot);
    if (value == null) {
      await _rpc('x.session.local.mark-checked');
      return null;
    }
    try {
      final legacy = jsonDecode(value) as PtiloXPayload;
      await _rpc('x.session.local.write', legacy);
      await _store.delete(_slot);
      return legacy;
    } catch (_) {
      throw const PtiloBridgeError(
        code: 'X_SYNC_FAILED',
        message: 'X session migration failed',
      );
    }
  }

  Future<void> _install(PtiloXPayload result, String key) async {
    final ref = result['sessionRef'] as String;
    final old = _reference;
    try {
      await _rpc('x.session.local.write', {
        'key': key,
        'envelope': result['envelope'],
      });
    } catch (_) {
      if (ref != old) await _rpc('x.session.revoke', {'sessionRef': ref});
      throw const PtiloBridgeError(
        code: 'X_SYNC_FAILED',
        message: 'Freya session storage unavailable',
      );
    }
    _reference = ref;
    if (old != null && old != ref) {
      await _rpc('x.session.revoke', {'sessionRef': old});
    }
  }

  /// A paired host can provide its existing 32-byte key, separately from WebDAV.
  Future<void> importBrowserJson(String browserJson) async {
    final random = Random.secure();
    final key = base64Encode(List.generate(32, (_) => random.nextInt(256)));
    final result = await _rpc('x.session.importBrowserJson', {
      'browserJson': browserJson,
      'key': key,
    });
    await _install(result, result['key'] as String? ?? key);
  }

  /// Lists discovered desktop browser profiles without reading Keychain or cookies.
  Future<({List<PtiloXPayload> profiles, String? defaultProfileId})>
  listBrowserProfiles() async {
    final data = await _rpc('x.browser.profiles');
    final profiles = (data['profiles'] as List? ?? const [])
        .whereType<Map>()
        .map((m) => Map<String, Object?>.from(m))
        .toList(growable: false);
    final defaultId = data['defaultProfileId'] as String?;
    return (profiles: profiles, defaultProfileId: defaultId);
  }

  /// Opens the X login flow in the desktop system browser.
  Future<String> openLoginInBrowser() async {
    final data = await _rpc('x.browser.open');
    return (data['url'] as String?) ?? _xLoginUrl;
  }

  /// Extracts X cookies on-demand from a selected desktop browser profile (or auto)
  /// inside Rust and seals them into secure storage. Returns the matched browser label.
  Future<String> importFromBrowser({
    String browser = 'auto',
    String? profileId,
  }) async {
    final random = Random.secure();
    final key = base64Encode(List.generate(32, (_) => random.nextInt(256)));
    final result = await _rpc('x.session.importFromBrowser', {
      'browser': browser,
      if (profileId != null && profileId.isNotEmpty) 'profileId': profileId,
      'key': key,
    });
    await _install(result, result['key'] as String? ?? key);
    return (result['browser'] as String?) ?? browser;
  }

  Future<bool> restore() async {
    final saved = await _read();
    if (saved == null) return false;
    final data = await _rpc('x.session.sync', saved);
    _reference = data['sessionRef'] as String;
    return true;
  }

  Future<bool> ensureRestored() {
    if (_reference != null) return Future<bool>.value(true);
    return _restoreInFlight ??= restore().whenComplete(
      () => _restoreInFlight = null,
    );
  }

  Future<void> push() async {
    final saved = await _read();
    if (saved == null) {
      throw const PtiloBridgeError(
        code: 'X_AUTHENTICATION_REQUIRED',
        message: 'No X session',
      );
    }
    await _rpc('x.session.push', saved);
  }

  Future<void> pull() async {
    final data = await _rpc('x.session.pull');
    final key = data['key'] as String? ?? (await _read())?['key'] as String?;
    if (key == null) {
      throw const PtiloBridgeError(
        code: 'X_SYNC_FAILED',
        message: 'X session key unavailable',
      );
    }
    await _install(data, key);
  }

  Future<void> revoke({bool removeRemote = false}) async {
    final ref = _reference;
    _reference = null;
    try {
      if (ref != null) await _rpc('x.session.revoke', {'sessionRef': ref});
    } finally {
      try {
        await _rpc('x.session.local.delete');
      } finally {
        await _store.delete(_slot);
      }
    }
    if (removeRemote) await _rpc('x.session.removeRemote');
  }

  Future<PtiloXPayload> _call(
    String method, [
    PtiloXPayload params = const {},
  ]) async {
    final ref = _reference;
    try {
      return await _rpc(method, {...params, 'sessionRef': ?ref});
    } on PtiloBridgeError catch (e) {
      if (e.code == 'X_AUTHENTICATION_REQUIRED' &&
          ref != null &&
          ref == _reference) {
        _reference = null;
        await _rpc('x.session.local.delete');
        await _store.delete(_slot);
      }
      rethrow;
    }
  }

  PtiloXPayload _canonicalize(PtiloXPayload data, Map<String, String> aliases) {
    final result = Map<String, Object?>.from(data);
    for (final entry in aliases.entries) {
      if (!result.containsKey(entry.key) && result.containsKey(entry.value)) {
        result[entry.key] = result[entry.value];
      }
    }
    return result;
  }

  PtiloXPayload _canonicalizePage(PtiloXPayload data) {
    final result = _canonicalize(data, _pageAliases);
    final items = result['items'];
    if (items is List) {
      result['items'] = items
          .map(
            (item) => item is Map
                ? _canonicalize(Map<String, Object?>.from(item), _pageAliases)
                : item,
          )
          .toList(growable: false);
    }
    return result;
  }

  // --- Capabilities & Account ---
  Future<PtiloXPayload> capabilities() async =>
      _canonicalize(await _call('x.capabilities'), _capabilityAliases);
  Future<PtiloXPayload> account() => _call('x.account');

  // --- Timelines (Home, Following, Popular, Bookmarks, Likes, DeviceFollow, Tag, List, User) ---
  Future<PtiloXPayload> homeTimeline({
    String? cursor,
    int limit = 20,
    String? requestId,
  }) async => _canonicalizePage(
    await _call('x.homeTimeline', {
      'cursor': cursor,
      'limit': limit,
      'requestId': ?requestId,
    }),
  );

  Future<PtiloXPayload> followingTimeline({
    String? cursor,
    int limit = 20,
    String? requestId,
  }) async => _canonicalizePage(
    await _call('x.followingTimeline', {
      'cursor': cursor,
      'limit': limit,
      'requestId': ?requestId,
    }),
  );

  Future<PtiloXPayload> popularTimeline({
    String? cursor,
    int limit = 20,
    String? requestId,
  }) async => _canonicalizePage(
    await _call('x.popularTimeline', {
      'cursor': cursor,
      'limit': limit,
      'requestId': ?requestId,
    }),
  );

  Future<PtiloXPayload> bookmarkTimeline({
    String? cursor,
    int limit = 20,
    String? requestId,
  }) async => _canonicalizePage(
    await _call('x.bookmarkTimeline', {
      'cursor': cursor,
      'limit': limit,
      'requestId': ?requestId,
    }),
  );

  Future<PtiloXPayload> likedTimeline({
    String? userId,
    String? cursor,
    int limit = 20,
    String? requestId,
  }) async => _canonicalizePage(
    await _call('x.likedTimeline', {
      if (userId != null && userId.isNotEmpty) 'userId': userId,
      'cursor': cursor,
      'limit': limit,
      'requestId': ?requestId,
    }),
  );

  Future<PtiloXPayload> deviceFollowTimeline({
    String? cursor,
    int limit = 20,
    String? requestId,
  }) async => _canonicalizePage(
    await _call('x.deviceFollowTimeline', {
      'cursor': cursor,
      'limit': limit,
      'requestId': ?requestId,
    }),
  );

  Future<List<PtiloXPayload>> pinnableTabs() async {
    final data = await _call('x.pinnableTabs');
    return (data['tabs'] as List? ?? const [])
        .whereType<Map>()
        .map((m) => Map<String, Object?>.from(m))
        .toList(growable: false);
  }

  Future<PtiloXPayload> tagTimeline(
    String tag, {
    String? cursor,
    int limit = 20,
    String? requestId,
  }) async => _canonicalizePage(
    await _call('x.tagTimeline', {
      'tag': tag,
      'cursor': cursor,
      'limit': limit,
      'requestId': ?requestId,
    }),
  );

  Future<PtiloXPayload> listTimeline(
    String listId, {
    String? cursor,
    int limit = 20,
    String? requestId,
  }) async => _canonicalizePage(
    await _call('x.listTimeline', {
      'listId': listId,
      'cursor': cursor,
      'limit': limit,
      'requestId': ?requestId,
    }),
  );

  Future<PtiloXPayload> userTimeline(
    String userId, {
    String? tab,
    String? cursor,
    int limit = 20,
    String? requestId,
  }) async => _canonicalizePage(
    await _call('x.userTimeline', {
      'userId': userId,
      if (tab != null && tab.isNotEmpty) 'tab': tab,
      'cursor': cursor,
      'limit': limit,
      'requestId': ?requestId,
    }),
  );

  // --- Search & Discover ---
  Future<PtiloXPayload> searchPosts(
    String query, {
    String? product,
    String? cursor,
    int limit = 20,
    String? requestId,
  }) async => _canonicalizePage(
    await _call('x.searchPosts', {
      'query': query,
      if (product != null && product.isNotEmpty) 'product': product,
      'cursor': cursor,
      'limit': limit,
      'requestId': ?requestId,
    }),
  );

  Future<PtiloXPayload> searchUsers(
    String query, {
    String? cursor,
    int limit = 20,
    String? requestId,
  }) async => _canonicalizePage(
    await _call('x.searchUsers', {
      'query': query,
      'cursor': cursor,
      'limit': limit,
      'requestId': ?requestId,
    }),
  );

  Future<List<PtiloXPayload>> discoverHashtags({int limit = 20}) async {
    final data = await _call('x.discoverHashtags', {'limit': limit});
    return (data['trends'] as List? ?? const [])
        .whereType<Map>()
        .map((m) => Map<String, Object?>.from(m))
        .toList(growable: false);
  }

  Future<List<PtiloXPayload>> discoverUsers({
    String? userId,
    int limit = 20,
  }) async {
    final data = await _call('x.discoverUsers', {
      if (userId != null && userId.isNotEmpty) 'userId': userId,
      'limit': limit,
    });
    return (data['users'] as List? ?? const [])
        .whereType<Map>()
        .map((m) => Map<String, Object?>.from(m))
        .toList(growable: false);
  }

  // --- Post Detail, Quotes, Retweeters, Articles, Spaces ---
  Future<PtiloXPayload> postDetail(
    String postId, {
    String? cursor,
    String? rankingMode,
    String? requestId,
  }) => _call('x.postDetail', {
    'postId': postId,
    'cursor': cursor,
    if (rankingMode != null && rankingMode.isNotEmpty)
      'rankingMode': rankingMode,
    'requestId': ?requestId,
  });

  Future<PtiloXPayload> postQuotes(
    String postId, {
    String? cursor,
    int limit = 20,
  }) async => _canonicalizePage(
    await _call('x.postQuotes', {
      'postId': postId,
      'cursor': cursor,
      'limit': limit,
    }),
  );

  Future<PtiloXPayload> postRepostedBy(
    String postId, {
    String? cursor,
    int limit = 20,
  }) async => _canonicalizePage(
    await _call('x.postRepostedBy', {
      'postId': postId,
      'cursor': cursor,
      'limit': limit,
    }),
  );

  Future<PtiloXPayload> article(String postId) =>
      _call('x.article', {'postId': postId});

  Future<PtiloXPayload> audioSpace(String spaceId) =>
      _call('x.audioSpace', {'spaceId': spaceId});

  // --- Users & Relations ---
  Future<PtiloXPayload> userById(String userId) =>
      _call('x.userById', {'userId': userId});

  Future<PtiloXPayload> userByHandle(String handle) =>
      _call('x.userByHandle', {'handle': handle});

  Future<PtiloXPayload> following(
    String userId, {
    String? cursor,
    int limit = 20,
  }) async => _canonicalizePage(
    await _call('x.following', {
      'userId': userId,
      'cursor': cursor,
      'limit': limit,
    }),
  );

  Future<PtiloXPayload> followers(
    String userId, {
    String? cursor,
    int limit = 20,
  }) async => _canonicalizePage(
    await _call('x.followers', {
      'userId': userId,
      'cursor': cursor,
      'limit': limit,
    }),
  );

  // --- Notifications & Badges ---
  Future<PtiloXPayload> notifications({
    bool mentionsOnly = false,
    String? cursor,
    int limit = 20,
  }) async => _canonicalizePage(
    await _call('x.notifications', {
      'tab': mentionsOnly ? 'mentions' : 'all',
      'mentionsOnly': mentionsOnly,
      'cursor': cursor,
      'limit': limit,
    }),
  );

  Future<PtiloXPayload> badgeCount() => _call('x.badgeCount');

  // --- Lists ---
  Future<PtiloXPayload> lists({String? cursor, int limit = 50}) async =>
      _canonicalizePage(
        await _call('x.lists', {'cursor': cursor, 'limit': limit}),
      );

  Future<PtiloXPayload> listInfo(String listId) =>
      _call('x.listInfo', {'listId': listId});

  Future<PtiloXPayload> createList({
    required String name,
    String description = '',
    bool isPrivate = false,
  }) => _call('x.createList', {
    'name': name,
    'description': description,
    'isPrivate': isPrivate,
  });

  Future<PtiloXPayload> updateList({
    required String listId,
    required String name,
    String description = '',
    bool isPrivate = false,
  }) => _call('x.updateList', {
    'listId': listId,
    'name': name,
    'description': description,
    'isPrivate': isPrivate,
  });

  Future<PtiloXPayload> deleteList(String listId) =>
      _call('x.deleteList', {'listId': listId});

  Future<PtiloXPayload> listMembers(
    String listId, {
    String? cursor,
    int limit = 20,
  }) async => _canonicalizePage(
    await _call('x.listMembers', {
      'listId': listId,
      'cursor': cursor,
      'limit': limit,
    }),
  );

  Future<PtiloXPayload> listAddMember(String listId, String userId) =>
      _call('x.listAddMember', {'listId': listId, 'userId': userId});

  Future<PtiloXPayload> listRemoveMember(String listId, String userId) =>
      _call('x.listRemoveMember', {'listId': listId, 'userId': userId});

  // --- Direct Messages ---
  Future<PtiloXPayload> dmRooms({String? cursor}) async =>
      _canonicalizePage(await _call('x.dmRooms', {'cursor': cursor}));

  Future<PtiloXPayload> dmMessages(String roomId, {String? cursor}) async =>
      _canonicalizePage(
        await _call('x.dmMessages', {'roomId': roomId, 'cursor': cursor}),
      );

  Future<PtiloXPayload> dmSend({
    required String roomId,
    required String text,
    String? mediaId,
  }) => _call('x.dmSend', {
    'roomId': roomId,
    'text': text,
    if (mediaId != null && mediaId.isNotEmpty) 'mediaId': mediaId,
  });

  Future<PtiloXPayload> dmDeleteMessage(String messageId) =>
      _call('x.dmDeleteMessage', {'messageId': messageId});

  Future<PtiloXPayload> dmLeaveRoom(String roomId) =>
      _call('x.dmLeaveRoom', {'roomId': roomId});

  Future<PtiloXPayload> dmCreateRoom(String userId) =>
      _call('x.dmCreateRoom', {'userId': userId});

  Future<bool> dmCanSend(String userId) async =>
      (await _call('x.dmCanSend', {'userId': userId}))['canSend'] == true;

  Future<PtiloXPayload> dmMarkRead(String roomId, String lastReadEventId) =>
      _call('x.dmMarkRead', {
        'roomId': roomId,
        'lastReadEventId': lastReadEventId,
      });

  // --- Compose, Upload, Poll, Feedback & Standard Actions ---
  Future<PtiloXPayload> publishPost({
    required String text,
    String? replyToId,
    String? quoteUrl,
    List<String> mediaIds = const [],
    List<String> pollChoices = const [],
    int? pollDurationMinutes,
    String? conversationControl,
  }) => _call('x.publishPost', {
    'text': text,
    if (replyToId != null && replyToId.isNotEmpty) 'replyToId': replyToId,
    if (quoteUrl != null && quoteUrl.isNotEmpty) 'quoteUrl': quoteUrl,
    if (mediaIds.isNotEmpty) 'mediaIds': mediaIds,
    if (pollChoices.isNotEmpty) 'pollChoices': pollChoices,
    if (pollDurationMinutes != null) 'pollDurationMinutes': pollDurationMinutes,
    if (conversationControl != null && conversationControl.isNotEmpty)
      'conversationControl': conversationControl,
  });

  Future<String> uploadMedia({
    required String dataBase64,
    String mimeType = 'image/jpeg',
    String? mediaCategory,
    String? altText,
  }) async {
    final data = await _call('x.uploadMedia', {
      'dataBase64': dataBase64,
      'mimeType': mimeType,
      if (mediaCategory != null) 'mediaCategory': mediaCategory,
      if (altText != null && altText.isNotEmpty) 'altText': altText,
    });
    return (data['mediaId'] as String?) ?? '';
  }

  Future<PtiloXPayload> votePoll({
    required String cardUri,
    required String cardName,
    required String postId,
    required int choice,
  }) => _call('x.createPoll', {
    'cardUri': cardUri,
    'cardName': cardName,
    'postId': postId,
    'choice': choice,
  });

  Future<PtiloXPayload> notInterested({
    required String feedbackMetadata,
    String feedbackType = 'DontLike',
  }) => _call('x.notInterested', {
    'feedbackType': feedbackType,
    'feedbackMetadata': feedbackMetadata,
  });

  Future<PtiloXPayload> action(
    PtiloXAction action,
    String targetId, {
    String? requestId,
  }) => _call('x.${action.name}', {
    'targetId': targetId,
    'requestId': ?requestId,
  });

  Future<bool> cancel(String requestId) async =>
      (await _rpc('x.cancel', {'requestId': requestId}))['cancelled'] == true;

  // --- Unified social_cache.* local reads (instant cold-start paint) ---
  Future<PtiloXPayload> cachedTimeline(
    String feedKey, {
    String? accountId,
    int limit = 50,
  }) async => _canonicalizePage(
    await _rpc('social_cache.x.timeline', {
      'feedKey': feedKey,
      if (accountId != null && accountId.isNotEmpty) 'accountId': accountId,
      'limit': limit,
    }),
  );

  Future<PtiloXPayload> cachedPost(String postId, {String? accountId}) =>
      _rpc('social_cache.x.post', {
        'postId': postId,
        if (accountId != null && accountId.isNotEmpty) 'accountId': accountId,
      });

  Future<PtiloXPayload> cachedUser({
    String? accountId,
    String? userId,
    String? handle,
  }) => _rpc('social_cache.x.user', {
    if (accountId != null && accountId.isNotEmpty) 'accountId': accountId,
    if (userId != null && userId.isNotEmpty) 'userId': userId,
    if (handle != null && handle.isNotEmpty) 'handle': handle,
  });

  Future<PtiloXPayload> cachedSearch(
    String query, {
    String? accountId,
    int limit = 50,
  }) async => _canonicalizePage(
    await _rpc('social_cache.x.search', {
      'query': query,
      if (accountId != null && accountId.isNotEmpty) 'accountId': accountId,
      'limit': limit,
    }),
  );

  Future<PtiloXPayload> cachedDmMessages(
    String roomId, {
    String? accountId,
    int limit = 50,
  }) async => _canonicalizePage(
    await _rpc('social_cache.x.dm_messages', {
      'roomId': roomId,
      if (accountId != null && accountId.isNotEmpty) 'accountId': accountId,
      'limit': limit,
    }),
  );
}

enum PtiloXAction {
  like,
  unlike,
  retweet,
  unretweet,
  bookmark,
  unbookmark,
  deletePost,
  follow,
  unfollow,
  block,
  unblock,
  mute,
  unmute,
}
