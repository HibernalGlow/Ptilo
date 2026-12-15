import 'dart:convert';
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/core/ptilo_x_client.dart';
import 'package:venire_secure_store/venire_secure_store.dart';

class _Transport implements PtiloCoreTransport {
  final calls = <String>[];
  String? code;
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
        'data': {
          'sessionRef': 'opaque',
          'envelope': {'ciphertext': 'encrypted'},
        },
      },
    );
  }
}

Matcher fails(String code) =>
    throwsA(isA<PtiloBridgeError>().having((e) => e.code, 'code', code));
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
      expect(
        store.values.values.single,
        isNot(contains('private browser export')),
      );
      expect(
        base64Decode(jsonDecode(store.values.values.single)['key']),
        hasLength(32),
      );
      await client.push();
      await client.pull();
      await client.restore();
      await client.searchPosts('q');
      await client.searchUsers('q');
      await client.userTimeline('1');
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
