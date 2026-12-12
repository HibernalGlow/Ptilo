import 'dart:async';
import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:module_prisma/module_prisma.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/settings/ptilo_pawchive_account_card.dart';
import 'package:ptilo_flutter/features/settings/ptilo_pawchive_account_controller.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_secure_store/venire_secure_store.dart';

class _Backend implements PtiloCoreTransport {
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
  ]) async => PtiloBridgeResponse(
    id: '1',
    ok: true,
    result: {'ok': true, 'data': <String, Object?>{}},
  );
}

class _Site implements PawchiveAccountTransport {
  Completer<PawchiveRawResponse>? passwordResponse;

  @override
  Future<PawchiveRawResponse> send(
    String method,
    Uri uri, {
    Map<String, String> headers = const {},
    Map<String, String>? form,
  }) async => method == 'POST'
      ? passwordResponse!.future
      : PawchiveRawResponse(
          statusCode: 200,
          body: jsonEncode([
            {'id': '11', 'service': 'patreon', 'name': 'River'},
          ]),
        );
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
}) async {
  tester.view.physicalSize = const Size(360, 780);
  tester.view.devicePixelRatio = 1;
  addTearDown(tester.view.resetPhysicalSize);
  addTearDown(tester.view.resetDevicePixelRatio);
  final store = PtiloSettingsStore(
    client: PtiloCoreClient(transport: _Backend()),
  );
  final controller = PtiloPawchiveAccountController(
    settingsStore: store,
    secureStore: secureStore ?? MemoryVenireSecureStore(),
    service: PawchiveAccountService(transport: site),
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

  testWidgets('password submit shows progress, rejection, and retry success', (
    tester,
  ) async {
    final site = _Site()..passwordResponse = Completer();
    await _pumpCard(tester, site);
    await tester.tap(find.text(t.ptilo.pawchive_mode_password));
    await tester.pumpAndSettle();
    await tester.enterText(k('user'), 'River');
    await tester.enterText(k('secret'), 'fixture');
    await tester.testTextInput.receiveAction(TextInputAction.done);
    await tester.pump();
    expect(tester.widget<Text>(k('account_state')).data, t.ptilo.loading);
    expect(tester.widget<FilledButton>(k('login')).onPressed, isNull);

    site.passwordResponse!.complete(const PawchiveRawResponse(statusCode: 401));
    await tester.pumpAndSettle();
    expect(
      tester.widget<Text>(k('status')).data,
      t.ptilo.pawchive_err_credentials,
    );
    expect(tester.widget<FilledButton>(k('login')).onPressed, isNotNull);

    site.passwordResponse = Completer();
    await tester.tap(k('login'));
    await tester.pump();
    expect(k('status'), findsNothing);
    site.passwordResponse!.complete(
      const PawchiveRawResponse(
        statusCode: 302,
        headers: {
          'set-cookie': ['session=abc; HttpOnly'],
          'location': ['/artists'],
        },
      ),
    );
    await tester.pumpAndSettle();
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
