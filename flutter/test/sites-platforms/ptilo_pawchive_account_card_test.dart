import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/settings/ptilo_pawchive_account_card.dart';
import 'package:ptilo_flutter/features/settings/ptilo_pawchive_account_controller.dart';
import 'package:ptilo_flutter/features/settings/ptilo_pawchive_account_service.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_pawchive_strings.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_secure_store/venire_secure_store.dart';

class _Backend implements PtiloCoreTransport {
  Map<String, Object?>? importParams;
  Map<String, Object?> importResult = {'added': 2, 'existing': 1, 'skipped': 1};

  @override
  String get transportName => 'pawchive-card-fixture';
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
    final isImport = method == 'pawchive.import_post_favorites';
    if (isImport) importParams = params;
    return PtiloBridgeResponse(
      id: '1',
      ok: true,
      result: {
        'ok': true,
        'data': isImport ? importResult : <String, Object?>{},
      },
    );
  }
}

class _Site implements PawchiveAccountApi {
  String? submittedPassword;
  @override
  Future<PawchiveSession> loginWithCredentials({
    required String username,
    required String password,
    String baseUrl = PawchiveAccountService.defaultBaseUrl,
  }) async {
    submittedPassword = password;
    return const PawchiveSession(
      username: 'River',
      cookie: 'abc',
      favorites: [
        PawchiveFavoriteCreator(service: 'patreon', id: '11', name: 'River'),
      ],
    );
  }

  @override
  Future<PawchiveSession> loginWithCookie({
    required String cookie,
    String username = '',
    String baseUrl = PawchiveAccountService.defaultBaseUrl,
  }) async => PawchiveSession(
    username: username.isEmpty ? 'Pawchive' : username,
    cookie: PawchiveAccountService.normalizeCookie(cookie),
    favorites: const [
      PawchiveFavoriteCreator(service: 'patreon', id: '11', name: 'River'),
    ],
  );
  @override
  Future<List<PawchiveFavoriteCreator>> fetchFavorites({
    required String cookie,
    String baseUrl = PawchiveAccountService.defaultBaseUrl,
  }) async => const [
    PawchiveFavoriteCreator(service: 'patreon', id: '11', name: 'River'),
  ];
  @override
  Future<bool> setFavorite({
    required String cookie,
    required String service,
    required String creatorId,
    required bool favorite,
  }) async => true;
  @override
  Future<int> pushMissing({
    required String cookie,
    required Iterable<({String service, String id})> local,
  }) async => 0;
}

class _UnavailableKeychain implements VenireSecureStore {
  @override
  Future<String?> read(String key) async => null;

  @override
  Future<void> write(String key, String value) async =>
      throw PlatformException(code: '-34018');

  @override
  Future<void> delete(String key) async {}
}

Finder k(String name) => find.byKey(ValueKey('ptilo_pawchive_$name'));

Future<void> _pumpCard(
  WidgetTester tester,
  _Site site, {
  VenireSecureStore? secureStore,
  _Backend? backend,
}) async {
  tester.view.physicalSize = const Size(360, 780);
  tester.view.devicePixelRatio = 1;
  addTearDown(tester.view.resetPhysicalSize);
  addTearDown(tester.view.resetDevicePixelRatio);
  final store = PtiloSettingsStore(
    client: PtiloCoreClient(transport: backend ?? _Backend()),
  );
  final controller = PtiloPawchiveAccountController(
    settingsStore: store,
    secureStore: secureStore ?? MemoryVenireSecureStore(),
    service: site,
  );
  addTearDown(controller.dispose);
  await tester.pumpWidget(
    TranslationProvider(
      child: MaterialApp(
        home: Scaffold(
          body: SingleChildScrollView(
            child: PtiloPawchiveAccountCard(
              settingsStore: store,
              controller: controller,
            ),
          ),
        ),
      ),
    ),
  );
  await tester.pumpAndSettle();
}

void main() {
  testWidgets('cookie login shows import result and actions at 360dp', (
    tester,
  ) async {
    await _pumpCard(tester, _Site());
    expect(k('import'), findsNothing);
    await tester.enterText(k('secret'), 'session=abc');
    await tester.tap(k('login'));
    await tester.pumpAndSettle();
    expect(
      tester.widget<Text>(k('status')).data,
      t.ptilo.pawchive_imported(count: 1),
    );
    expect(k('import'), findsOneWidget);
    expect(k('push'), findsOneWidget);
    expect(tester.takeException(), isNull);
    await tester.tap(k('logout'));
    await tester.pumpAndSettle();
    expect(k('login'), findsOneWidget);
  });

  testWidgets('work import reuses login, reports counts and handles expiry', (
    tester,
  ) async {
    final backend = _Backend();
    await _pumpCard(tester, _Site(), backend: backend);
    await tester.enterText(k('secret'), 'session=abc');
    await tester.tap(k('login'));
    await tester.pumpAndSettle();
    final strings = tester.element(k('account_card')).pawchiveStrings;
    final import = k('import_works');
    expect(find.text(strings.importWorks), findsOneWidget);
    await tester.tap(import);
    await tester.pumpAndSettle();
    expect(backend.importParams, {'session': 'abc'});
    expect(
      tester.widget<Text>(k('status')).data,
      '${strings.worksImported(added: 2, existing: 1)} ${strings.worksSkipped(count: 1)}',
    );

    backend.importResult = {'added': 0, 'existing': 0, 'skipped': 0};
    await tester.tap(import);
    await tester.pumpAndSettle();
    expect(tester.widget<Text>(k('status')).data, strings.workFavoritesEmpty);

    backend.importResult = {'sessionExpired': true};
    await tester.tap(import);
    await tester.pumpAndSettle();
    expect(import, findsNothing);
    expect(tester.widget<Text>(k('status')).data, t.ptilo.pawchive_err_expired);
    expect(tester.takeException(), isNull);
  });

  testWidgets('password submit shows progress, rejection, and retry success', (
    tester,
  ) async {
    final site = _Site();
    await _pumpCard(tester, site);
    await tester.tap(find.text(t.ptilo.pawchive_mode_password));
    await tester.pumpAndSettle();
    await tester.enterText(k('user'), 'River');
    await tester.enterText(k('secret'), 'fixture');
    await tester.testTextInput.receiveAction(TextInputAction.done);
    await tester.pump();
    expect(tester.widget<Text>(k('account_state')).data, t.ptilo.loading);
    expect(tester.widget<FilledButton>(k('login')).onPressed, isNull);

    await tester.pumpAndSettle();
    expect(
      tester.widget<Text>(k('status')).data,
      t.ptilo.pawchive_logged_in(user: 'River', count: 1),
    );
    expect(tester.widget<FilledButton>(k('login')).onPressed, isNotNull);
    expect(site.submittedPassword, 'fixture');
    expect(
      tester.widget<Text>(k('account_state')).data,
      t.ptilo.pawchive_logged_in(user: 'River', count: 1),
    );
    expect(k('secret'), findsNothing);
  });

  testWidgets('keychain failure is visible and login remains retryable', (
    tester,
  ) async {
    await _pumpCard(tester, _Site(), secureStore: _UnavailableKeychain());
    await tester.enterText(k('secret'), 'session=abc');
    await tester.tap(k('login'));
    await tester.pumpAndSettle();
    expect(
      tester.widget<Text>(k('account_state')).data,
      t.ptilo.pawchive_logged_out,
    );
    expect(tester.widget<Text>(k('status')).data, t.ptilo.failed);
    expect(tester.widget<FilledButton>(k('login')).onPressed, isNotNull);
    expect(tester.takeException(), isNull);
  });
}
