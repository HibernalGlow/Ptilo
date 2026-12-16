import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/settings/ptilo_pawchive_account_controller.dart';
import 'package:ptilo_flutter/features/settings/ptilo_pawchive_account_service.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:venire_secure_store/venire_secure_store.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

class _Site implements PawchiveAccountApi {
  bool following = false;
  bool reject = false;
  bool loseResponse = false;
  int writes = 0;
  int status = 200;
  final calls = <(String, String)>[];
  List<PawchiveFavoriteCreator> get favorites => [
    if (following)
      const PawchiveFavoriteCreator(service: 'patreon', id: '77', name: 'Demo'),
    const PawchiveFavoriteCreator(service: 'patreon', id: '11', name: 'River'),
  ];
  @override
  Future<PawchiveSession> loginWithCredentials({
    required String username,
    required String password,
    String baseUrl = PawchiveAccountService.defaultBaseUrl,
  }) async {
    calls.add(('POST', 'login'));
    return PawchiveSession(
      username: username.trim(),
      cookie: 'abc',
      favorites: favorites,
    );
  }

  @override
  Future<PawchiveSession> loginWithCookie({
    required String cookie,
    String username = '',
    String baseUrl = PawchiveAccountService.defaultBaseUrl,
  }) async {
    calls.add(('COOKIE', cookie));
    if (status == 401)
      throw const PawchiveAccountException(PawchiveAccountError.sessionExpired);
    return PawchiveSession(
      username: username.isEmpty ? 'Pawchive' : username,
      cookie: PawchiveAccountService.normalizeCookie(cookie),
      favorites: favorites,
    );
  }

  @override
  Future<List<PawchiveFavoriteCreator>> fetchFavorites({
    required String cookie,
    String baseUrl = PawchiveAccountService.defaultBaseUrl,
  }) async {
    calls.add(('GET', cookie));
    if (status == 401)
      throw const PawchiveAccountException(PawchiveAccountError.sessionExpired);
    return favorites;
  }

  @override
  Future<bool> setFavorite({
    required String cookie,
    required String service,
    required String creatorId,
    required bool favorite,
  }) async {
    calls.add(('TOGGLE', creatorId));
    writes++;
    if (reject) throw StateError('rejected');
    following = favorite;
    if (loseResponse) throw StateError('response lost');
    return true;
  }

  @override
  Future<int> pushMissing({
    required String cookie,
    required Iterable<({String service, String id})> local,
  }) async => 0;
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
      service: site,
    );
  });

  test('detail, catalog and cloud reconcile creator changes, including remote removal', () async {
    final workspace = PtiloWorkspaceController(
      client: c.settingsStore.client,
      sourceRegistry: ContentSourceRegistry(),
    )..bindCreatorFavorites(c);
    addTearDown(workspace.dispose);
    const artist = 'booru:pawchive:patreon:77';
    const local = 'booru:pawchive:fanbox:12';
    await workspace.toggleFollowArtist(local, artistName: 'Local');
    expect(c.creatorHandles, [local]);
    secure.values[ptiloPawchiveCookieKey] = 'fixture';
    await workspace.toggleFollowArtist(artist, artistName: 'Demo');
    expect(site.following, isTrue);
    expect(c.creatorHandles, contains(artist));
    expect(workspace.followedArtistIds, contains(artist));
    expect(
      await c.toggleLocalCreator(service: 'patreon', id: '77', name: 'Demo'),
      isTrue,
    );
    expect(site.following, isFalse);
    expect(workspace.followedArtistIds, isNot(contains(artist)));
    site.following = true;
    expect(await c.restore(), isTrue);
    expect(workspace.followedArtistIds, contains(artist));
    site.following = false;
    expect(await c.importFavorites(), isTrue);
    expect(c.creatorHandles, [local]);
    expect(workspace.followedArtistIds, isNot(contains(artist)));
    expect(site.calls.where((call) => call.$1 == 'TOGGLE'), hasLength(2));
  });

  test(
    'lost follow response reads back, rejected removal retains the creator',
    () async {
      site.loseResponse = true;
      secure.values[ptiloPawchiveCookieKey] = 'fixture';
      Future<bool> toggle() =>
          c.toggleLocalCreator(service: 'patreon', id: '77', name: 'Demo');
      expect(await toggle(), isTrue);
      site.reject = true;
      expect(await toggle(), isFalse);
      expect(c.creatorHandles, ['booru:pawchive:patreon:77']);
      expect(site.writes, 2);
    },
  );

  test(
    'two follow taps while restoring keep the displayed target and write once',
    () async {
      secure.values[ptiloPawchiveCookieKey] = 'fixture';
      final restore = c.restore();
      Future<bool> follow() =>
          c.toggleCreatorFavorite(service: 'patreon', id: '77', name: 'Demo');
      expect(await Future.wait([restore, follow(), follow()]), [
        true,
        true,
        true,
      ]);
      expect(site.writes, 1);
      expect(site.following, isTrue);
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
    expect(site.calls.where((x) => x.$1 == 'TOGGLE'), isEmpty);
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
