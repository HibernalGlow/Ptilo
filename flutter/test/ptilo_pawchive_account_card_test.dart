import 'dart:convert';

import 'package:flutter/material.dart';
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
  @override
  Future<PawchiveRawResponse> send(
    String method,
    Uri uri, {
    Map<String, String> headers = const {},
    Map<String, String>? form,
  }) async => PawchiveRawResponse(
    statusCode: 200,
    body: jsonEncode([
      {'id': '11', 'service': 'patreon', 'name': 'River'},
    ]),
  );
}

void main() {
  testWidgets('cookie login shows import result and actions at 360dp', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(360, 780);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final store = PtiloSettingsStore(
      client: PtiloCoreClient(transport: _Backend()),
    );
    final c = PtiloPawchiveAccountController(
      settingsStore: store,
      secureStore: MemoryVenireSecureStore(),
      service: PawchiveAccountService(transport: _Site()),
    );
    addTearDown(c.dispose);
    await tester.pumpWidget(
      TranslationProvider(
        child: MaterialApp(
          home: Scaffold(
            body: SingleChildScrollView(
              child: PtiloPawchiveAccountCard(
                settingsStore: store,
                controller: c,
              ),
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    Finder k(String s) => find.byKey(ValueKey(s));
    expect(k('ptilo_pawchive_import'), findsNothing);
    await tester.enterText(k('ptilo_pawchive_secret'), 'session=abc');
    await tester.tap(k('ptilo_pawchive_login'));
    await tester.pumpAndSettle();
    expect(c.loggedIn, isTrue);
    expect(
      tester.widget<Text>(k('ptilo_pawchive_status')).data,
      t.ptilo.pawchive_imported(count: 1),
    );
    expect(k('ptilo_pawchive_import'), findsOneWidget);
    expect(k('ptilo_pawchive_push'), findsOneWidget);
    expect(tester.takeException(), isNull);
    await tester.tap(k('ptilo_pawchive_logout'));
    await tester.pumpAndSettle();
    expect(c.loggedIn, isFalse);
    expect(k('ptilo_pawchive_login'), findsOneWidget);
  });
}
