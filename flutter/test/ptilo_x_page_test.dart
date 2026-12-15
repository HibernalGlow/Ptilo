import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/core/ptilo_x_client.dart';
import 'package:ptilo_flutter/features/x/ptilo_x_page.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'x_fixture.dart';

Future<void> _settle(WidgetTester tester) async {
  await tester.pump();
  for (var i = 0; i < 6; i++) {
    await tester.pump(const Duration(milliseconds: 100));
  }
}

Future<void> _pumpXPage(
  WidgetTester tester,
  XFixture fixture,
  InMemoryXSecureStore store,
) async {
  tester.view.devicePixelRatio = 1;
  tester.view.physicalSize = const Size(720, 1800);
  addTearDown(tester.view.reset);
  await tester.pumpWidget(
    MaterialApp(
      theme: VenireTheme.build(
        brightness: Brightness.light,
        preset: VenirePalettePreset.ptiloSage,
      ),
      home: PtiloXPage(
        client: fixture.client,
        xClient: PtiloXClient(fixture.client, store: store),
      ),
    ),
  );
  await _settle(tester);
}

void main() {
  testWidgets(
    'shows degraded banner and blocks online queries when backend is paused even if authenticated',
    (tester) async {
      final fixture = XFixture(
        authenticated: true,
        available: false,
        transport: 'disabled',
      );
      final store = InMemoryXSecureStore();
      await _pumpXPage(tester, fixture, store);

      expect(find.byKey(const ValueKey('x_degraded_banner')), findsOneWidget);
      expect(find.byKey(const ValueKey('x_auth_status_chip')), findsOneWidget);
      expect(find.textContaining('disabled'), findsOneWidget);

      await tester.tap(find.text('Search & timeline'));
      await _settle(tester);

      expect(find.byKey(const ValueKey('x_degraded_banner')), findsOneWidget);
      final input = tester.widget<TextField>(
        find.byKey(const ValueKey('x_search_query_input')),
      );
      expect(input.enabled, isFalse);
      final submit = tester.widget<FilledButton>(
        find.byKey(const ValueKey('x_search_submit_btn')),
      );
      expect(submit.onPressed, isNull);
      expect(
        fixture.calls.map((c) => c.$1).where(
          (m) =>
              m == 'searchPosts' ||
              m == 'searchUsers' ||
              m == 'userTimeline' ||
              m == 'like' ||
              m == 'follow',
        ),
        isEmpty,
      );
    },
  );

  testWidgets(
    'imports Cookie Editor JSON, clears input immediately, and never echoes secrets',
    (tester) async {
      var authed = false;
      final fixture = XFixture(authenticated: false, available: false);
      final store = InMemoryXSecureStore();
      fixture.handlers['session.importBrowserJson'] = (_) {
        authed = true;
        return {
          'sessionRef': 'ref-1',
          'envelope': 'encrypted-payload',
        };
      };
      fixture.handlers['capabilities'] = (_) => {
        'authenticated': authed,
        'available': false,
        'transport': 'disabled',
        'searchPosts': false,
        'searchUsers': false,
        'userTimeline': false,
        'like': false,
        'follow': false,
      };
      await _pumpXPage(tester, fixture, store);

      const secretJson =
          '[{"name":"auth_token","value":"secret_auth_999"},{"name":"ct0","value":"secret_ct0_888"}]';
      final inputFinder = find.byKey(const ValueKey('x_cookie_json_input'));
      await tester.enterText(inputFinder, secretJson);
      await _settle(tester);

      final importBtn = find.byKey(const ValueKey('x_import_session_btn'));
      await tester.ensureVisible(importBtn);
      await tester.tap(importBtn);
      await _settle(tester);

      final importCall = fixture.calls.singleWhere(
        (c) => c.$1 == 'session.importBrowserJson',
      );
      expect(importCall.$2['browserJson'], secretJson);
      final inputWidget = tester.widget<TextField>(inputFinder);
      expect(inputWidget.controller!.text, isEmpty);
      expect(find.textContaining('secret_auth_999'), findsNothing);
      expect(find.textContaining('secret_ct0_888'), findsNothing);
      expect(find.byKey(const ValueKey('x_notice_message')), findsOneWidget);
      expect(find.byKey(const ValueKey('x_degraded_banner')), findsOneWidget);
      expect(store.values['ptilo.x.session.v1'], isNotNull);
    },
  );

  testWidgets('supports WebDAV push, pull, and revoke with remote option', (
    tester,
  ) async {
    var authed = true;
    final fixture = XFixture(authenticated: true, available: false);
    final store = InMemoryXSecureStore()
      ..values['ptilo.x.session.v1'] = jsonEncode({
        'key': 'AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=',
        'envelope': 'saved-envelope',
      });
    fixture.handlers['capabilities'] = (_) => {
      'authenticated': authed,
      'available': false,
      'transport': 'disabled',
      'searchPosts': false,
      'searchUsers': false,
      'userTimeline': false,
      'like': false,
      'follow': false,
    };
    var currentRef = 'ref-restored';
    fixture.handlers['session.pull'] = (_) {
      currentRef = 'ref-pulled';
      return {
        'sessionRef': currentRef,
        'envelope': 'enc-envelope-2',
        'key': 'AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=',
      };
    };
    fixture.handlers['session.revoke'] = (params) {
      if (params['sessionRef'] == currentRef) {
        authed = false;
      }
      return {'revoked': true};
    };
    await _pumpXPage(tester, fixture, store);

    final pushBtn = find.byKey(const ValueKey('x_push_session_btn'));
    await tester.ensureVisible(pushBtn);
    await tester.tap(pushBtn);
    await _settle(tester);
    expect(fixture.calls.where((c) => c.$1 == 'session.push'), hasLength(1));

    final pullBtn = find.byKey(const ValueKey('x_pull_session_btn'));
    await tester.ensureVisible(pullBtn);
    await tester.tap(pullBtn);
    await _settle(tester);
    expect(fixture.calls.where((c) => c.$1 == 'session.pull'), hasLength(1));

    final revokeBtn = find.byKey(const ValueKey('x_revoke_session_btn'));
    await tester.ensureVisible(revokeBtn);
    await tester.tap(revokeBtn);
    await _settle(tester);

    await tester.tap(find.byType(CheckboxListTile));
    await _settle(tester);
    await tester.tap(
      find.descendant(
        of: find.byType(AlertDialog),
        matching: find.byType(FilledButton),
      ),
    );
    await _settle(tester);

    expect(
      fixture.calls.where(
        (c) => c.$1 == 'session.revoke' && c.$2['sessionRef'] == 'ref-pulled',
      ),
      hasLength(1),
    );
    expect(
      fixture.calls.where((c) => c.$1 == 'session.removeRemote'),
      hasLength(1),
    );
    expect(store.values['ptilo.x.session.v1'], isNull);
  });

  testWidgets(
    'runs search, pagination, like, and surfaces X_RESULT_UNKNOWN without auto-replay',
    (tester) async {
      final fixture = XFixture(
        authenticated: true,
        available: true,
        transport: 'mock_online',
      );
      final store = InMemoryXSecureStore();
      fixture.handlers['searchPosts'] = (params) {
        if (params['cursor'] == 'cursor-2') {
          return {
            'items': [
              {'id': 'p2', 'authorHandle': 'bob', 'text': 'Second page post'},
            ],
            'nextCursor': null,
          };
        }
        return {
          'items': [
            {'id': 'p1', 'authorHandle': 'alice', 'text': 'Hello X'},
          ],
          'nextCursor': 'cursor-2',
        };
      };
      fixture.handlers['like'] = (_) => throw const PtiloBridgeError(
        code: 'X_RESULT_UNKNOWN',
        message: 'transport interrupted',
      );

      await _pumpXPage(tester, fixture, store);
      expect(find.byKey(const ValueKey('x_degraded_banner')), findsNothing);

      await tester.tap(find.text('Search & timeline'));
      await _settle(tester);

      await tester.enterText(
        find.byKey(const ValueKey('x_search_query_input')),
        'flutter',
      );
      await _settle(tester);
      await tester.tap(find.byKey(const ValueKey('x_search_submit_btn')));
      await _settle(tester);

      expect(find.text('Hello X'), findsOneWidget);
      expect(find.byKey(const ValueKey('x_load_more_btn')), findsOneWidget);

      await tester.tap(find.byKey(const ValueKey('x_load_more_btn')));
      await _settle(tester);
      expect(find.text('Second page post'), findsOneWidget);

      await tester.tap(find.byKey(const ValueKey('x_like_btn_p1')));
      await _settle(tester);

      expect(find.byKey(const ValueKey('x_error_message')), findsOneWidget);
      expect(find.textContaining('could not be confirmed'), findsOneWidget);
      expect(fixture.calls.where((c) => c.$1 == 'like'), hasLength(1));
    },
  );

  testWidgets(
    'supports desktop browser open and profile-scoped auto-import',
    (tester) async {
      final fixture = XFixture(
        authenticated: false,
        available: true,
        transport: 'twikit',
      );
      final store = InMemoryXSecureStore();
      await _pumpXPage(tester, fixture, store);

      final openBtn = find.byKey(const ValueKey('x_open_browser_btn'));
      expect(openBtn, findsOneWidget);
      await tester.ensureVisible(openBtn);
      await tester.tap(openBtn);
      await _settle(tester);
      expect(fixture.calls.where((c) => c.$1 == 'browser.open'), hasLength(1));

      final autoBtn = find.byKey(const ValueKey('x_import_from_browser_btn'));
      await tester.ensureVisible(autoBtn);
      await tester.tap(autoBtn);
      await _settle(tester);
      expect(
        fixture.calls.where((c) => c.$1 == 'session.importFromBrowser'),
        hasLength(1),
      );
      expect(store.values['ptilo.x.session.v1'], isNotNull);
    },
  );
}
