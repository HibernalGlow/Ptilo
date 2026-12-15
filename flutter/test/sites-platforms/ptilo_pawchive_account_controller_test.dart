import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:module_prisma/module_prisma.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/settings/ptilo_pawchive_account_controller.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:venire_secure_store/venire_secure_store.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

import './ptilo_pawchive_qjs_test.dart' show FixtureSiteHost;

class _Cloud extends FixtureSiteHost {
  bool following = false;
  bool reject = false;
  bool loseResponse = false;
  int writes = 0;
  final requests = <String>[];

  @override
  Future<Map<String, Object?>> callJson({
    required String runtimeName,
    required String sourceId,
    required String fnPath,
    required Map<String, Object?> args,
    Map<String, Object?> extern = const {},
    String taskGroupKey = '',
  }) async {
    requests.add(fnPath);
    expect(args['baseUrl'], 'https://pawchive.pw');
    expect(args['cookie'], 'session=fixture');
    if (fnPath == 'getFavorites') {
      expect(args['type'], 'artist');
      return {
        'items': [
          if (following) {'service': 'patreon', 'id': '77', 'name': 'Demo'},
        ],
      };
    }
    expect(fnPath, 'toggleFollow');
    expect(args['service'], 'patreon');
    expect(args['creatorId'], '77');
    writes++;
    if (reject) throw StateError('rejected');
    following = args['following'] as bool;
    if (loseResponse) throw StateError('response lost');
    return {'following': following};
  }
}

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
  TestWidgetsFlutterBinding.ensureInitialized();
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

  test('detail, catalog and cloud reconcile creator changes, including remote removal', () async {
    final host = _Cloud();
    final hosts = VenireQjsPluginHostRegistry.instance;
    hosts.registerHost(host);
    addTearDown(() => hosts.unregisterHost(host));
    final workspace = PtiloWorkspaceController(
      client: c.settingsStore.client,
      sourceRegistry: ContentSourceRegistry(),
    )..bindCreatorFavorites(c);
    addTearDown(workspace.dispose);
    const artist = 'booru:pawchive:patreon:77';
    const local = 'booru:pawchive:fanbox:12';
    await workspace.toggleFollowArtist(local, artistName: 'Local');
    expect(c.creatorHandles, [local]);
    expect(host.writes, 0);
    secure.values[ptiloPawchiveCookieKey] = 'fixture';
    await workspace.toggleFollowArtist(artist, artistName: 'Demo');
    expect(host.following, isTrue);
    expect(c.creatorHandles, contains(artist));
    expect(workspace.followedArtistIds, contains(artist));
    expect(
      await c.toggleLocalCreator(service: 'patreon', id: '77', name: 'Demo'),
      isTrue,
    );
    expect(host.following, isFalse);
    expect(workspace.followedArtistIds, isNot(contains(artist)));
    host.following = true;
    expect(await c.restore(), isTrue);
    expect(workspace.followedArtistIds, contains(artist));
    host.following = false;
    expect(await c.importFavorites(), isTrue);
    expect(c.creatorHandles, [local]);
    expect(workspace.followedArtistIds, isNot(contains(artist)));
    expect(host.writes, 2);
    expect(site.calls, isEmpty);
  });

  test(
    'lost follow response reads back, rejected removal retains the creator',
    () async {
      final host = _Cloud()..loseResponse = true;
      final hosts = VenireQjsPluginHostRegistry.instance;
      hosts.registerHost(host);
      addTearDown(() => hosts.unregisterHost(host));
      secure.values[ptiloPawchiveCookieKey] = 'fixture';
      Future<bool> toggle() =>
          c.toggleLocalCreator(service: 'patreon', id: '77', name: 'Demo');
      expect(await toggle(), isTrue);
      expect(host.requests, ['toggleFollow', 'getFavorites']);
      host.reject = true;
      expect(await toggle(), isFalse);
      expect(c.creatorHandles, ['booru:pawchive:patreon:77']);
      expect(host.writes, 2);
      expect(site.calls, isEmpty);
    },
  );

  test(
    'two follow taps while restoring keep the displayed target and write once',
    () async {
      final host = _Cloud();
      final hosts = VenireQjsPluginHostRegistry.instance;
      hosts.registerHost(host);
      addTearDown(() => hosts.unregisterHost(host));
      secure.values[ptiloPawchiveCookieKey] = 'fixture';
      final restore = c.restore();
      Future<bool> follow() =>
          c.toggleCreatorFavorite(service: 'patreon', id: '77', name: 'Demo');
      expect(await Future.wait([restore, follow(), follow()]), [
        true,
        true,
        true,
      ]);
      expect(host.writes, 1);
      expect(host.following, isTrue);
      expect(await c.logout(), isTrue);
      expect(c.creatorHandles, isEmpty);
    },
  );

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
