import 'dart:convert';
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/core/ptilo_x_client.dart';
import 'package:venire_secure_store/venire_secure_store.dart';

class _Transport implements PtiloCoreTransport {
  final calls = <String>[];
  final requests = <(String, Map<String, Object?>)>[];
  String? code;
  Map<String, Object?>? responseData;
  Map<String, Object?>? localSession;
  bool migrationChecked = false;
  @override
  bool get isConnected => true;
  @override
  String get transportName => 'fixture';
  @override
  Future<void> connect() async {}
  @override
  Future<void> disconnect() async {}
  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    calls.add(method);
    requests.add((method, Map<String, Object?>.from(params)));
    final localResponse = switch (method) {
      'x.session.local.read' => {
        'session': localSession,
        'migrationChecked': localSession != null || migrationChecked,
      },
      'x.session.local.write' => {'written': true},
      'x.session.local.delete' => {'deleted': true},
      'x.session.local.mark-checked' => {'checked': true},
      _ => null,
    };
    if (method == 'x.session.local.read') {
      // Rust file state is modeled independently from the legacy secure store.
    } else if (method == 'x.session.local.write') {
      localSession = Map<String, Object?>.from(params);
    } else if (method == 'x.session.local.delete') {
      localSession = null;
    } else if (method == 'x.session.local.mark-checked') {
      migrationChecked = true;
    }
    if (!method.startsWith('x.session.')) {
      expect(params.containsKey('browserJson'), false);
      expect(params.containsKey('key'), false);
      expect(params.containsKey('envelope'), false);
    }
    return PtiloBridgeResponse(
      id: '1',
      ok: code == null,
      error: code == null
          ? null
          : PtiloBridgeError(code: code!, message: 'fixture'),
      result: {
        'ok': true,
        'data':
            localResponse ??
            responseData ??
            {
              'sessionRef': 'opaque',
              'envelope': {'ciphertext': 'encrypted'},
            },
      },
    );
  }
}

Matcher fails(String code) =>
    throwsA(isA<PtiloBridgeError>().having((e) => e.code, 'code', code));

final class _RecordingSecureStore implements VenireSecureStore {
  final values = <String, String>{};
  var reads = 0;

  @override
  Future<String?> read(String key) async {
    reads++;
    return values[key];
  }

  @override
  Future<void> write(String key, String value) async {
    values[key] = value;
  }

  @override
  Future<void> delete(String key) async {
    values.remove(key);
  }
}

void main() {
  test(
    'X methods are Rust-only, propagate codes and never replay writes',
    () async {
      final rust = _Transport(), kotlin = _Transport();
      final store = MemoryVenireSecureStore();
      final client = PtiloXClient(
        PtiloCoreClient(
          transport: PtiloBackendRouter(
            kotlinTransport: kotlin,
            rustTransport: rust,
            config: PtiloBackendRoutingConfig.singleRustFirst,
          ),
        ),
        store: store,
      );
      await client.importBrowserJson('private browser export');
      expect(store.values, isEmpty);
      expect(client, isNotNull);
      expect(rust.localSession?['key'], isNotEmpty);
      await client.push();
      await client.pull();
      await client.restore();
      await client.searchPosts('q');
      await client.searchUsers('q');
      await client.userTimeline('1');
      await client.homeTimeline(cursor: 'home-next');
      await client.followingTimeline(cursor: 'following-next');
      for (final code in [
        'X_UNAVAILABLE',
        'X_CANCELLED',
        'X_PERMISSION_DENIED',
        'X_RATE_LIMITED',
        'X_SYNC_FAILED',
        'X_RESULT_UNKNOWN',
        'X_AUTHENTICATION_REQUIRED',
      ]) {
        rust.code = code;
        final count = rust.calls.length;
        await expectLater(client.action(PtiloXAction.like, '2'), fails(code));
        expect(rust.calls.length, count + 1);
      }
      expect(kotlin.calls, isEmpty);
      expect(store.values, isEmpty);
    },
  );

  test(
    'migrates the legacy secure-store session once into Rust storage',
    () async {
      final rust = _Transport();
      final store = _RecordingSecureStore()
        ..values['ptilo.x.session.v1'] = jsonEncode({
          'key': 'legacy-key',
          'envelope': {'ciphertext': 'legacy-envelope'},
        });
      final client = PtiloXClient(
        PtiloCoreClient(transport: rust),
        store: store,
      );

      expect(await client.restore(), true);
      expect(rust.localSession?['key'], 'legacy-key');
      expect(store.values, isEmpty);
      final localReads = rust.calls
          .where((method) => method == 'x.session.local.read')
          .length;
      expect(await client.restore(), true);
      expect(
        rust.calls.where((method) => method == 'x.session.local.read').length,
        localReads + 1,
      );
      expect(store.reads, 1);
      expect(store.values, isEmpty);
    },
  );

  test(
    'normalizes legacy snake-case Rust DTO fields for the Flutter client',
    () async {
      final rust = _Transport()
        ..responseData = {
          'authenticated': true,
          'available': true,
          'search_posts': true,
          'search_users': true,
          'user_timeline': true,
          'home_timeline': true,
          'following_timeline': true,
        };
      final client = PtiloXClient(
        PtiloCoreClient(transport: rust),
        store: MemoryVenireSecureStore(),
      );

      final capabilities = await client.capabilities();
      expect(capabilities['searchPosts'], true);
      expect(capabilities['searchUsers'], true);
      expect(capabilities['userTimeline'], true);
      expect(capabilities['homeTimeline'], true);
      expect(capabilities['followingTimeline'], true);

      rust.responseData = {
        'items': [
          {
            'id': 'post-1',
            'author_id': '42',
            'created_at': '2026-12-15T00:00:00Z',
            'media_urls': ['https://example.invalid/image.jpg'],
          },
        ],
        'next_cursor': 'cursor-2',
        'source': 'x',
      };
      final page = await client.searchPosts('test');
      expect(page['nextCursor'], 'cursor-2');
      final item = (page['items'] as List).first as Map<String, Object?>;
      expect(item['authorId'], '42');
      expect(item['createdAt'], '2026-12-15T00:00:00Z');
      expect(item['mediaUrls'], ['https://example.invalid/image.jpg']);
      rust.responseData = {
        'items': [
          {
            'id': 'post-media',
            'authorId': '42',
            'text': 'post',
            'media': [
              {
                'kind': 'video',
                'previewUrl': 'https://example.invalid/preview.jpg',
                'playbackUrl': 'https://example.invalid/movie.mp4',
                'width': 1280,
              },
            ],
            'favorited': true,
          },
        ],
        'next_cursor': 'feed-cursor',
      };
      final home = await client.homeTimeline(cursor: 'home-cursor');
      final following = await client.followingTimeline(
        cursor: 'following-cursor',
      );
      expect(home['nextCursor'], 'feed-cursor');
      expect(following['nextCursor'], 'feed-cursor');
      final homeCall = rust.requests.lastWhere(
        (call) => call.$1 == 'x.homeTimeline',
      );
      final followingCall = rust.requests.lastWhere(
        (call) => call.$1 == 'x.followingTimeline',
      );
      expect(homeCall.$2['cursor'], 'home-cursor');
      expect(followingCall.$2['cursor'], 'following-cursor');
      final homeItem = (home['items'] as List).single as Map<String, Object?>;
      expect(homeItem['favorited'], true);
      expect(
        (homeItem['media'] as List).single['playbackUrl'],
        'https://example.invalid/movie.mp4',
      );
    },
  );

  final lib = Platform.environment['PTILO_RUST_LIB'];
  test(
    'FRB restores local X state while the transport is disabled and rejects revoked references',
    () async {
      final dir = await Directory.systemTemp.createTemp('x-frb-');
      addTearDown(() => dir.delete(recursive: true));
      final store = MemoryVenireSecureStore();
      final client = PtiloCoreClient(
        transport: PtiloRustFrbTransport(
          libraryPath: lib,
          prepareHost: () async =>
              (cacheDir: dir.path, storageSpec: '${dir.path}/x-test.db'),
        ),
      );
      addTearDown(client.disconnect);
      final x = PtiloXClient(client, store: store);
      expect((await x.capabilities())['authenticated'], false);
      await expectLater(x.pull(), fails('X_SYNC_FAILED'));
      await x.importBrowserJson(
        jsonEncode([
          {'name': 'auth_token', 'value': 'fixture-token', 'domain': '.x.com'},
          {'name': 'ct0', 'value': 'fixture-csrf', 'domain': 'x.com'},
        ]),
      );
      expect(store.values.values.single, isNot(contains('fixture-')));
      final restored = PtiloXClient(client, store: store);
      expect(await restored.restore(), true);
      final caps = await restored.capabilities();
      expect(caps['authenticated'], true);
      expect(caps['transport'], 'twikit');
      expect(caps['available'], true);
      expect(caps['searchPosts'], true);
      expect(caps['searchUsers'], true);
      expect(caps['userTimeline'], true);
      expect(caps['like'], true);
      expect(caps['follow'], true);
      await expectLater(restored.searchPosts(' '), fails('X_INVALID_ARGUMENT'));
      await restored.revoke();
      expect(store.values, isEmpty);
      expect((await x.capabilities())['authenticated'], false);
      await expectLater(restored.account(), fails('X_AUTHENTICATION_REQUIRED'));
    },
    skip: lib == null
        ? 'Set PTILO_RUST_LIB to run the generated bridge'
        : false,
  );
}
