import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:module_prisma/module_prisma.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/settings/ptilo_pawchive_account_controller.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:venire_secure_store/venire_secure_store.dart';

class _Backend implements PtiloCoreTransport {
  final calls = <(String, Map<String, Object?>)>[];
  bool failWrites = false;
  @override
  String get transportName => 'pawchive-fixture';
  @override
  bool get isConnected => true;
  @override
  Future<void> connect() async {}
  @override
  Future<void> disconnect() async {}
  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    calls.add((method, params));
    if (failWrites && method == 'settings.set') {
      throw StateError('write failed');
    }
    return PtiloBridgeResponse(
      id: '1',
      ok: true,
      result: {'ok': true, 'data': <String, Object?>{}},
    );
  }
}

class _Site implements PawchiveAccountTransport {
  final calls = <(String, Uri)>[];
  int status = 200;
  @override
  Future<PawchiveRawResponse> send(
    String method,
    Uri uri, {
    Map<String, String> headers = const {},
    Map<String, String>? form,
  }) async {
    calls.add((method, uri));
    if (method != 'GET') return const PawchiveRawResponse(statusCode: 204);
    return PawchiveRawResponse(
      statusCode: status,
      body: jsonEncode([
        {'id': '11', 'service': 'patreon', 'name': 'River'},
      ]),
    );
  }
}

void main() {
  late _Backend backend;
  late _Site site;
  late MemoryVenireSecureStore secure;
  late PtiloPawchiveAccountController c;

  setUp(() {
    backend = _Backend();
    site = _Site();
    secure = MemoryVenireSecureStore();
    c = PtiloPawchiveAccountController(
      settingsStore: PtiloSettingsStore(
        client: PtiloCoreClient(transport: backend),
      ),
      secureStore: secure,
      service: PawchiveAccountService(transport: site),
    );
  });

  test('cookie login stores cookie securely and imports creators', () async {
    expect(await c.loginWithCookie('session=abc; Path=/'), isTrue);
    expect(secure.values[ptiloPawchiveCookieKey], 'abc');
    expect(c.loggedIn, isTrue);
    expect(c.creatorHandles, ['booru:pawchive:patreon:11']);
    expect(c.lastImported, 1);
    // Cookie never goes to the backend settings KV.
    final sets = backend.calls.where((x) => x.$1 == 'settings.set');
    expect(sets, isNotEmpty);
    expect('${sets.map((x) => x.$2).toList()}', isNot(contains('abc')));
  });

  test('re-import is idempotent; push sends only missing', () async {
    await c.loginWithCookie('abc');
    expect(await c.importFavorites(), isTrue);
    expect(c.lastImported, 0);
    expect(c.creatorHandles, hasLength(1));
    expect(await c.pushFavorites(), isTrue);
    expect(c.lastPushed, 0);
    expect(site.calls.where((x) => x.$1 == 'POST'), isEmpty);
  });

  test('expired session clears cookie', () async {
    await c.loginWithCookie('abc');
    site.status = 401;
    expect(await c.importFavorites(), isFalse);
    expect(c.lastError, PawchiveAccountError.sessionExpired);
    expect(c.loggedIn, isFalse);
    expect(secure.values.containsKey(ptiloPawchiveCookieKey), isFalse);
  });

  test('failed settings write rolls back an uncommitted session', () async {
    backend.failWrites = true;

    expect(await c.loginWithCookie('abc'), isFalse);
    expect(c.localFailure, isTrue);
    expect(c.loggedIn, isFalse);
    expect(c.creatorHandles, isEmpty);
    expect(secure.values, isEmpty);
  });

  test(
    'restoring a stored cookie verifies it before showing signed in',
    () async {
      secure.values[ptiloPawchiveCookieKey] = 'stale';
      site.status = 401;

      expect(await c.restore(), isFalse);
      expect(c.loggedIn, isFalse);
      expect(c.lastError, PawchiveAccountError.sessionExpired);
      expect(secure.values, isEmpty);

      secure.values[ptiloPawchiveCookieKey] = 'valid';
      site.status = 200;

      expect(await c.restore(), isTrue);
      expect(c.loggedIn, isTrue);
      expect(c.lastError, isNull);
      expect(site.calls.map((call) => call.$1), ['GET', 'GET']);
    },
  );
}
