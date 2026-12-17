part of 'ptilo_x_page_test.dart';

void _sessionCases() {
  testWidgets(
    'reopening shows only the matching cached feed before verification',
    (tester) async {
      final fixture = XFixture(authenticated: true, available: true)
        ..storedSession = {'key': 'fixture', 'envelope': <String, Object?>{}};
      final settings = PtiloSettingsStore(client: fixture.client);
      final store = InMemoryXSecureStore();
      await _pumpXPage(
        tester,
        fixture,
        store,
        settingsStore: settings,
        autoRefreshOnOpen: false,
      );
      await tester.pumpWidget(const SizedBox.shrink());
      final pending = Completer<XData>();
      fixture.handlers['account'] = (_) => pending.future;
      fixture.handlers['homeTimeline'] = (_) => {
        'items': [
          {'id': 'post', 'authorId': 'u', 'text': 'Cached for 1001'},
        ],
      };
      await _pumpXPage(tester, fixture, store, settingsStore: settings);
      await tester.pumpWidget(const SizedBox.shrink());
      fixture.calls.clear();
      await _pumpXPage(
        tester,
        fixture,
        store,
        settingsStore: settings,
        autoRefreshOnOpen: false,
      );
      expect(find.text('Cached for 1001'), findsOneWidget);
      expect(fixture.calls.where((c) => c.$1 == 'homeTimeline'), isEmpty);
      await tester.pumpWidget(const SizedBox.shrink());
      fixture.handlers['session.sync'] = (_) => {'sessionRef': 'other-session'};
      await _pumpXPage(
        tester,
        fixture,
        store,
        settingsStore: settings,
        autoRefreshOnOpen: false,
      );
      expect(find.text('Cached for 1001'), findsNothing);
      pending.complete({'id': 'other', 'handle': 'other'});
      await _settle(tester);
    },
  );

  testWidgets(
    'Home works during verification and late success preserves navigation',
    (tester) async {
      final fixture = XFixture(authenticated: true, available: true)
        ..storedSession = {'key': 'fixture', 'envelope': <String, Object?>{}};
      final pending = Completer<XData>();
      fixture.handlers['account'] = (_) => pending.future;
      fixture.handlers['homeTimeline'] = (_) => {
        'items': [
          {
            'id': 'early',
            'authorId': 'u',
            'text': 'Visible before verification',
          },
        ],
      };
      await _pumpXPage(tester, fixture, InMemoryXSecureStore());
      expect(find.text('Visible before verification'), findsOneWidget);
      expect(find.byKey(const ValueKey('x_account_unverified')), findsNothing);
      await _selectMobileSection(tester, 'Search & timeline');
      pending.complete({'id': '1', 'handle': 'fixture'});
      await _settle(tester);
      expect(find.byKey(const ValueKey('x_search_submit_btn')), findsOneWidget);
      expect(fixture.calls.where((c) => c.$1 == 'account'), hasLength(1));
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
          'envelope': {
            'version': 1,
            'reference': 'r1',
            'nonce': 'nonce',
            'ciphertext': 'sealed',
          },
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
      expect(find.textContaining('secret_auth_999'), findsNothing);
      expect(find.textContaining('secret_ct0_888'), findsNothing);
      expect(find.byKey(const ValueKey('x_notice_message')), findsOneWidget);
      expect(find.byKey(const ValueKey('x_degraded_banner')), findsOneWidget);
      await _selectMobileSection(tester, 'Profile');
      final inputWidget = tester.widget<TextField>(inputFinder);
      expect(inputWidget.controller!.text, isEmpty);
      expect(find.byKey(const ValueKey('x_verified_account')), findsOneWidget);
      expect(find.textContaining('@test_account'), findsAtLeastNWidgets(2));
      expect(fixture.calls.where((c) => c.$1 == 'account'), hasLength(1));
      expect(fixture.storedSession, isNotNull);
    },
  );

  testWidgets('clears a restored session rejected by X during account check', (
    tester,
  ) async {
    var authenticated = true;
    final fixture = XFixture(authenticated: true, available: true);
    final store = InMemoryXSecureStore()
      ..values['ptilo.x.session.v1'] = jsonEncode({
        'key': 'AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=',
        'envelope': {'ciphertext': 'saved-envelope'},
      });
    fixture.handlers['capabilities'] = (_) => {
      'authenticated': authenticated,
      'available': true,
      'transport': 'twikit',
      'searchPosts': authenticated,
      'searchUsers': authenticated,
      'userTimeline': authenticated,
      'like': authenticated,
      'follow': authenticated,
    };
    fixture.handlers['account'] = (_) {
      authenticated = false;
      throw const PtiloBridgeError(
        code: 'X_AUTHENTICATION_REQUIRED',
        message: 'expired session',
      );
    };

    await _pumpXPage(tester, fixture, store);

    expect(store.values, isEmpty);
    expect(fixture.storedSession, isNull);
    expect(find.byKey(const ValueKey('x_verified_account')), findsNothing);
    expect(find.text('No local session'), findsOneWidget);
    await _selectMobileSection(tester, 'Search & timeline');
    final submit = tester.widget<FilledButton>(
      find.byKey(const ValueKey('x_search_submit_btn')),
    );
    expect(submit.onPressed, isNull);
    expect(fixture.calls.where((c) => c.$1 == 'searchPosts'), isEmpty);
  });

  testWidgets('keeps a session after a temporary account verification error', (
    tester,
  ) async {
    final fixture = XFixture(authenticated: true, available: true);
    final store = InMemoryXSecureStore()
      ..values['ptilo.x.session.v1'] = jsonEncode({
        'key': 'AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=',
        'envelope': {'ciphertext': 'saved-envelope'},
      });
    fixture.handlers['account'] = (_) => throw const PtiloBridgeError(
      code: 'X_REQUEST_FAILED',
      message: 'network unavailable',
    );

    await _pumpXPage(tester, fixture, store);

    expect(fixture.storedSession, isNotNull);
    expect(find.byKey(const ValueKey('x_feed_home')), findsOneWidget);
    expect(find.byKey(const ValueKey('x_account_unverified')), findsNothing);
    await _selectMobileSection(tester, 'Profile');
    expect(find.byKey(const ValueKey('x_account_unverified')), findsOneWidget);
    await _selectMobileSection(tester, 'Search & timeline');
    final submit = tester.widget<FilledButton>(
      find.byKey(const ValueKey('x_search_submit_btn')),
    );
    expect(submit.onPressed, isNull);
    expect(fixture.calls.where((c) => c.$1 == 'searchPosts'), isEmpty);
  });

  testWidgets('supports WebDAV push, pull, and revoke with remote option', (
    tester,
  ) async {
    var authed = true;
    final fixture = XFixture(authenticated: true, available: false);
    final store = InMemoryXSecureStore()
      ..values['ptilo.x.session.v1'] = jsonEncode({
        'key': 'AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=',
        'envelope': {'ciphertext': 'saved-envelope'},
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
        'envelope': {
          'version': 1,
          'reference': 'r2',
          'nonce': 'nonce',
          'ciphertext': 'sealed',
        },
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
    await _selectMobileSection(tester, 'Profile');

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

    await _selectMobileSection(tester, 'Profile');
    final revokeBtn = find.byKey(const ValueKey('x_revoke_session_btn'));
    await Scrollable.ensureVisible(tester.element(revokeBtn), alignment: 0.5);
    await _settle(tester);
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
}
