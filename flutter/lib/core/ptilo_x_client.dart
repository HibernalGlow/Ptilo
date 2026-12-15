import 'dart:convert';
import 'dart:math';

import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_secure_store/venire_secure_store.dart';

typedef PtiloXPayload = Map<String, Object?>;

/// Host adapter for one active X account. Session material only travels over
/// the native bridge during import, local restore and explicit encrypted sync.
final class PtiloXClient {
  PtiloXClient(PtiloCoreClient client, {VenireSecureStore? store})
    : _transport = client.transport,
      _store =
          store ?? FlutterVenireSecureStore.withMacOsLoginKeychainFallback();

  static const _slot = 'ptilo.x.session.v1';
  final PtiloCoreTransport _transport;
  final VenireSecureStore _store;
  String? _reference;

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

  /// Opens https://x.com/i/flow/login in the desktop system browser.
  Future<String> openLoginInBrowser() async {
    final data = await _rpc('x.browser.open');
    return (data['url'] as String?) ?? 'https://x.com/i/flow/login';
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

  Future<PtiloXPayload> capabilities() async =>
      _canonicalize(await _call('x.capabilities'), _capabilityAliases);
  Future<PtiloXPayload> account() => _call('x.account');
  Future<PtiloXPayload> searchPosts(
    String query, {
    String? cursor,
    int limit = 20,
    String? requestId,
  }) async => _canonicalizePage(
    await _call('x.searchPosts', {
      'query': query,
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
  Future<PtiloXPayload> userTimeline(
    String userId, {
    String? cursor,
    int limit = 20,
    String? requestId,
  }) async => _canonicalizePage(
    await _call('x.userTimeline', {
      'userId': userId,
      'cursor': cursor,
      'limit': limit,
      'requestId': ?requestId,
    }),
  );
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
}

enum PtiloXAction { like, unlike, follow, unfollow }
