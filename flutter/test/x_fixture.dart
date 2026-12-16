import 'dart:async';

import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_secure_store/venire_secure_store.dart';

typedef XData = Map<String, Object?>;

final class InMemoryXSecureStore implements VenireSecureStore {
  final Map<String, String> values = <String, String>{};

  @override
  Future<String?> read(String key) async => values[key];

  @override
  Future<void> write(String key, String value) async {
    values[key] = value;
  }

  @override
  Future<void> delete(String key) async {
    values.remove(key);
  }
}

final class XFixture implements PtiloCoreTransport {
  final requests = <(String, XData)>[];
  XData? initialWorkspaces;
  final calls = <(String, XData)>[];
  final handlers = <String, FutureOr<XData> Function(XData)>{};
  final localBookmarks = <String, XData>{};
  XData? storedSession;
  bool legacyChecked = false;
  final fallback = LoopbackPtiloTransport();
  late final client = PtiloCoreClient(transport: this);

  XFixture({
    bool authenticated = false,
    bool available = false,
    String transport = 'disabled',
  }) {
    handlers['session.sync'] = (_) => {'sessionRef': 'ref-restored'};
    handlers['session.local.read'] = (_) => {
      'session': storedSession,
      'migrationChecked': storedSession != null || legacyChecked,
    };
    handlers['session.local.write'] = (params) {
      storedSession = Map<String, Object?>.from(params);
      return {'written': true};
    };
    handlers['session.local.delete'] = (_) {
      storedSession = null;
      return {'deleted': true};
    };
    handlers['session.local.mark-checked'] = (_) {
      legacyChecked = true;
      return {'checked': true};
    };
    handlers['capabilities'] = (_) => {
      'authenticated': authenticated,
      'available': available,
      'transport': transport,
      'searchPosts': available,
      'searchUsers': available,
      'userTimeline': available,
      'homeTimeline': available,
      'followingTimeline': available,
      'like': available,
      'follow': available,
    };
    handlers['account'] = (_) => {
      'id': '1001',
      'handle': 'test_account',
      'name': 'Test Account',
      'description': 'Fixture account',
    };
    handlers['homeTimeline'] = (_) => {
      'items': <XData>[],
      'nextCursor': null,
      'source': 'x',
    };
    handlers['followingTimeline'] = (_) => {
      'items': <XData>[],
      'nextCursor': null,
      'source': 'x',
    };
    handlers['userTimeline'] = (_) => {
      'items': <XData>[],
      'nextCursor': null,
      'source': 'x',
    };
    handlers['like'] = (_) => {'status': 'success'};
    handlers['unlike'] = (_) => {'status': 'success'};
    handlers['follow'] = (_) => {'status': 'success'};
    handlers['unfollow'] = (_) => {'status': 'success'};
    handlers['browser.profiles'] = (_) => {
      'profiles': [
        {
          'id': 'chrome:Default',
          'browser': 'chrome',
          'browserName': 'Google Chrome',
          'profileDir': 'Default',
          'profileName': 'Personal',
          'displayLabel': 'Google Chrome · Personal',
        },
      ],
    };
    handlers['browser.open'] = (_) => {
      'opened': true,
      'url': 'https://x.com/i/flow/login',
    };
    handlers['session.importFromBrowser'] = (params) => {
      'sessionRef': 'ref-browser',
      'envelope': {
        'version': 1,
        'reference': 'r1',
        'nonce': 'nonce',
        'ciphertext': 'sealed',
      },
      'browser': 'Google Chrome · Personal',
      'profileId': params['profileId'] ?? 'chrome:Default',
    };
    handlers['session.importBrowserJson'] = (_) => {
      'sessionRef': 'ref-imported',
      'envelope': {
        'version': 1,
        'reference': 'r1',
        'nonce': 'nonce',
        'ciphertext': 'sealed',
      },
    };
    handlers['session.push'] = (_) => {'pushed': true};
    handlers['session.pull'] = (_) => {
      'sessionRef': 'ref-pulled',
      'envelope': {
        'version': 1,
        'reference': 'r2',
        'nonce': 'nonce',
        'ciphertext': 'sealed',
      },
      'key': 'AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=',
    };
    handlers['session.revoke'] = (_) => {'revoked': true};
    handlers['session.removeRemote'] = (_) => {'removed': true};
  }

  @override
  String get transportName => 'x_fixture';

  @override
  bool get isConnected => true;

  @override
  Future<void> connect() => fallback.connect();

  @override
  Future<void> disconnect() => fallback.disconnect();

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    XData params = const {},
  ]) async {
    requests.add((method, params));
    if (method == 'workspace.list' && initialWorkspaces != null) {
      return PtiloBridgeResponse(
        id: method,
        ok: true,
        result: <String, Object?>{'ok': true, 'data': initialWorkspaces},
      );
    }
    if (method == 'source_bookmark.add') {
      final key = (params['canonicalKey'] as String?) ??
          '${params['sourceId'] ?? 'x'}:${params['nativeId'] ?? ''}';
      localBookmarks[key] = Map<String, Object?>.from(params);
      return PtiloBridgeResponse(
        id: method,
        ok: true,
        result: <String, Object?>{
          'ok': true,
          'data': {'canonicalKey': key, 'bookmarked': true},
        },
      );
    }
    if (method == 'source_bookmark.remove') {
      final key = (params['canonicalKey'] as String?) ??
          '${params['sourceId'] ?? 'x'}:${params['nativeId'] ?? ''}';
      localBookmarks.remove(key);
      return PtiloBridgeResponse(
        id: method,
        ok: true,
        result: <String, Object?>{
          'ok': true,
          'data': {'canonicalKey': key, 'bookmarked': false},
        },
      );
    }
    if (method == 'source_bookmark.list') {
      final src = params['sourceId'] as String?;
      final items = localBookmarks.values
          .where((item) => src == null || item['sourceId'] == src)
          .toList(growable: false);
      return PtiloBridgeResponse(
        id: method,
        ok: true,
        result: <String, Object?>{
          'ok': true,
          'data': {'count': items.length, 'items': items},
        },
      );
    }
    if (!method.startsWith('x.')) return fallback.invoke(method, params);
    final key = method.substring('x.'.length);
    calls.add((key, params));
    final handler = handlers[key];
    if (handler == null) {
      return PtiloBridgeResponse(
        id: key,
        ok: false,
        error: const PtiloBridgeError(
          code: 'X_UNAVAILABLE',
          message: 'No handler registered',
        ),
      );
    }
    try {
      final data = await handler(params);
      return PtiloBridgeResponse(
        id: key,
        ok: true,
        result: <String, Object?>{'ok': true, 'data': data},
      );
    } on PtiloBridgeError catch (error) {
      return PtiloBridgeResponse(id: key, ok: false, error: error);
    }
  }
}
