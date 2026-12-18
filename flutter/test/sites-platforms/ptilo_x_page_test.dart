import 'dart:async';
import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_media_player/venire_media_player.dart';
import 'package:ptilo_flutter/core/ptilo_x_client.dart';
import 'package:ptilo_flutter/features/x/ptilo_x_page.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_live_host.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/shell/ptilo_top_bar_host.dart';

import '../x_fixture.dart';

part 'ptilo_x_profile_cases.dart';

part 'ptilo_x_session_cases.dart';

Future<void> _settle(WidgetTester tester) async {
  await tester.pump();
  for (var i = 0; i < 6; i++) {
    await tester.pump(const Duration(milliseconds: 100));
  }
}

Future<void> _selectMobileSection(WidgetTester tester, String label) async {
  final section = find.descendant(
    of: find.byKey(const ValueKey('x_mobile_section_switch')),
    matching: find.text(label),
  );
  await tester.ensureVisible(section);
  await tester.tap(section);
  await _settle(tester);
}

Future<void> _pumpXPage(
  WidgetTester tester,
  XFixture fixture,
  InMemoryXSecureStore store, {
  Size size = const Size(720, 1800),
  bool autoRefreshOnOpen = true,
  PtiloSettingsStore? settingsStore,
}) async {
  tester.view.devicePixelRatio = 1;
  tester.view.physicalSize = size;
  addTearDown(tester.view.reset);
  await tester.pumpWidget(
    TranslationProvider(
      child: MaterialApp(
        theme: VenireTheme.build(
          brightness: Brightness.light,
          preset: VenirePalettePreset.ptiloSage,
        ),
        home: PtiloXPage(
          client: fixture.client,
          xClient: PtiloXClient(fixture.client, store: store),
          autoRefreshOnOpen: autoRefreshOnOpen,
          settingsStore: settingsStore,
        ),
      ),
    ),
  );
  await _settle(tester);
}

void main() {
  for (final width in [360.0, 400.0, 1280.0]) {
    testWidgets('search content remains reachable at $width pixels', (
      tester,
    ) async {
      final fixture = XFixture(
        authenticated: true,
        available: true,
        transport: 'twikit',
      );
      fixture.handlers['searchPosts'] = (_) => {
        'items': [
          {'id': 'responsive-post', 'text': 'Responsive search result'},
        ],
        'nextCursor': null,
      };

      await _pumpXPage(
        tester,
        fixture,
        InMemoryXSecureStore(),
        size: Size(width, 890),
      );
      await _selectMobileSection(tester, 'Search & timeline');
      expect(
        find.byKey(const ValueKey('x_search_mode_switch')),
        findsOneWidget,
      );
      expect(
        find.byKey(const ValueKey('x_search_query_input')),
        findsOneWidget,
      );
      await tester.enterText(
        find.byKey(const ValueKey('x_search_query_input')),
        'flutter',
      );
      await _settle(tester);
      await tester.tap(find.byKey(const ValueKey('x_search_submit_btn')));
      await _settle(tester);
      expect(find.text('Responsive search result'), findsOneWidget);
      expect(tester.takeException(), isNull);
    });
  }

  _profileAndDetailCases();

  testWidgets('editing a search clears its previous request error', (
    tester,
  ) async {
    final fixture = XFixture(
      authenticated: true,
      available: true,
      transport: 'twikit',
    );
    var fail = true;
    fixture.handlers['searchPosts'] = (_) {
      if (fail) {
        throw const PtiloBridgeError(
          code: 'X_RATE_LIMITED',
          message: 'rate limited',
        );
      }
      return {'items': <XData>[], 'nextCursor': null};
    };

    await _pumpXPage(tester, fixture, InMemoryXSecureStore());
    await _selectMobileSection(tester, 'Search & timeline');
    final input = find.byKey(const ValueKey('x_search_query_input'));
    await tester.enterText(input, 'first query');
    await _settle(tester);
    await tester.tap(find.byKey(const ValueKey('x_search_submit_btn')));
    await _settle(tester);
    expect(find.byKey(const ValueKey('x_error_message')), findsOneWidget);
    expect(find.text('No results'), findsNothing);

    fail = false;
    await tester.enterText(input, 'second query');
    await tester.pump();
    expect(find.byKey(const ValueKey('x_error_message')), findsNothing);
    expect(find.text('Search X'), findsOneWidget);
    await tester.tap(find.byKey(const ValueKey('x_search_submit_btn')));
    await _settle(tester);
    expect(find.text('No results'), findsOneWidget);
    expect(find.byKey(const ValueKey('x_error_message')), findsNothing);
  });

  testWidgets(
    'verified account loads Home, switches feed, and paginates per feed',
    (tester) async {
      final fixture = XFixture(
        authenticated: true,
        available: true,
        transport: 'twikit',
      );
      fixture.handlers['homeTimeline'] = (params) {
        if (params['cursor'] == 'home-next') {
          return {
            'items': [
              {'id': 'home-2', 'authorId': 'author-2', 'text': 'Home page two'},
            ],
            'nextCursor': null,
          };
        }
        return {
          'items': [
            {
              'id': 'home-1',
              'authorId': 'author-1',
              'authorHandle': 'followed_artist',
              'authorName': 'Followed Artist',
              'authorFollowing': true,
              'text': 'Home timeline post',
              'favorited': true,
              'favoriteCount': 17,
            },
          ],
          'nextCursor': 'home-next',
        };
      };
      fixture.handlers['followingTimeline'] = (params) {
        expect(params['cursor'], isNull);
        return {
          'items': [
            {
              'id': 'following-1',
              'authorId': 'author-3',
              'authorHandle': 'another_artist',
              'text': 'Following timeline post',
              'favorited': false,
              'authorFollowing': true,
            },
          ],
          'nextCursor': 'following-next',
        };
      };
      await _pumpXPage(tester, fixture, InMemoryXSecureStore());

      expect(find.text('Home timeline post'), findsOneWidget);
      expect(fixture.calls.where((c) => c.$1 == 'homeTimeline'), hasLength(1));
      expect(find.text('Unfollow'), findsOneWidget);
      expect(find.text('Unlike'), findsOneWidget);

      await _selectMobileSection(tester, 'Following');
      expect(find.text('Following timeline post'), findsOneWidget);
      expect(find.text('Home timeline post'), findsNothing);

      await _selectMobileSection(tester, 'Home');
      final more = find.byKey(const ValueKey('x_feed_more_home'));
      await tester.ensureVisible(more);
      await tester.tap(more);
      await _settle(tester);
      expect(find.text('Home page two'), findsOneWidget);
      final continuation = fixture.calls.lastWhere(
        (call) => call.$1 == 'homeTimeline',
      );
      expect(continuation.$2['cursor'], 'home-next');
      expect(
        fixture.calls.where((c) => c.$1 == 'followingTimeline'),
        hasLength(1),
      );
    },
  );

  testWidgets('home feed stays single-column and renders attached media', (
    tester,
  ) async {
    final fixture = XFixture(
      authenticated: true,
      available: true,
      transport: 'twikit',
    );
    fixture.handlers['homeTimeline'] = (_) => {
      'items': [
        {
          'id': 'wide-photo-post',
          'authorId': 'wide-author',
          'authorHandle': 'image_author',
          'text': 'Post with an attached image',
          'media': [
            {
              'kind': 'photo',
              'previewUrl': 'https://img.example/post.jpg',
              'width': 1200,
              'height': 800,
            },
          ],
        },
        {
          'id': 'next-text-post',
          'authorId': 'next-author',
          'authorHandle': 'text_author',
          'text': 'Next post remains below the first',
        },
      ],
      'nextCursor': null,
    };

    await _pumpXPage(
      tester,
      fixture,
      InMemoryXSecureStore(),
      size: const Size(1280, 1000),
    );

    final first = find.byKey(const ValueKey('x_social_post_wide-photo-post'));
    final second = find.byKey(const ValueKey('x_social_post_next-text-post'));
    expect(first, findsOneWidget);
    expect(second, findsOneWidget);
    expect(tester.getSize(first).width, greaterThan(1000));
    expect(tester.getTopLeft(first).dy, lessThan(tester.getTopLeft(second).dy));
    expect(
      find.byKey(const ValueKey('x_media_tile_wide-photo-post_0')),
      findsOneWidget,
    );
    expect(find.byKey(const ValueKey('x_discover_btn')), findsOneWidget);
    expect(find.byKey(const ValueKey('x_compose_btn')), findsOneWidget);
    expect(
      find.byKey(const ValueKey('x_refresh_capabilities_btn')),
      findsOneWidget,
    );
  });

  testWidgets('plays X video through shared media player', (tester) async {
    final fixture = XFixture(
      authenticated: true,
      available: true,
      transport: 'twikit',
    );
    fixture.handlers['homeTimeline'] = (_) => {
      'items': [
        {
          'id': 'video-post',
          'authorId': 'author-1',
          'authorHandle': 'artist',
          'media': [
            {
              'kind': 'video',
              'previewUrl': 'https://video.example/post-thumb.jpg',
              'playbackUrl': 'https://video.example/post.mp4',
              'width': 1280,
              'height': 720,
            },
          ],
        },
      ],
      'nextCursor': null,
    };

    await _pumpXPage(tester, fixture, InMemoryXSecureStore());
    final play = find.byKey(const ValueKey('x_video_play_video-post_0'));
    expect(play, findsOneWidget);
    await tester.tap(play);
    await tester.pump();

    final player = tester.widget<VideoPageSurface>(
      find.byType(VideoPageSurface),
    );
    expect(
      await player.target.resolveDirectPath(),
      'https://video.example/post.mp4',
    );
    expect(player.progressStore, isNotNull);
    expect(player.historyStore, isNotNull);
    await tester.tap(find.byIcon(Icons.close_rounded));
    await tester.pump();
  });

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

      await _selectMobileSection(tester, 'Search & timeline');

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
        fixture.calls
            .map((c) => c.$1)
            .where(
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

  _sessionCases();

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

      await _selectMobileSection(tester, 'Search & timeline');

      expect(find.text('Search X'), findsOneWidget);
      expect(find.text('No results'), findsNothing);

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

      // Optimistic local save persists immediately even when remote mirror fails.
      expect(fixture.localBookmarks.containsKey('x:p1'), isTrue);
      expect(find.text('Unlike'), findsOneWidget);
      expect(find.byKey(const ValueKey('x_error_message')), findsOneWidget);
      expect(
        find.byKey(const ValueKey('x_like_mirror_error_snackbar')),
        findsOneWidget,
      );
      expect(
        find.textContaining('could not be confirmed'),
        findsAtLeastNWidgets(1),
      );
      expect(fixture.calls.where((c) => c.$1 == 'like'), hasLength(1));
      // Manual retry action on the SnackBar triggers a second like mirror attempt.
      await tester.tap(find.text('Retry sync'));
      await _settle(tester);
      expect(fixture.calls.where((c) => c.$1 == 'like'), hasLength(2));
    },
  );

  testWidgets(
    'searches users, opens their timeline, and toggles follow and like',
    (tester) async {
      final fixture = XFixture(
        authenticated: true,
        available: true,
        transport: 'twikit',
      );
      fixture.handlers['searchUsers'] = (_) => {
        'items': [
          {
            'id': '42',
            'handle': 'alice',
            'name': 'Alice',
            'description': 'Test profile',
          },
        ],
        'nextCursor': null,
        'source': 'x',
      };
      fixture.handlers['userTimeline'] = (params) {
        expect(params['userId'], '42');
        return {
          'items': [
            {'id': 'post-7', 'authorId': '42', 'text': 'Timeline post'},
          ],
          'nextCursor': null,
          'source': 'x',
        };
      };
      fixture.handlers['searchPosts'] = (_) => {
        'items': [
          {'id': 'post-8', 'authorId': '42', 'text': 'Search post'},
        ],
        'nextCursor': null,
        'source': 'x',
      };

      await _pumpXPage(tester, fixture, InMemoryXSecureStore());
      await _selectMobileSection(tester, 'Search & timeline');
      await tester.ensureVisible(find.text('Users'));
      await tester.tap(find.text('Users'));
      await _settle(tester);
      final searchMode = tester.widget<SegmentedButton<dynamic>>(
        find.byKey(const ValueKey('x_search_mode_switch')),
      );
      expect(searchMode.selected.single.toString(), contains('users'));
      await tester.enterText(
        find.byKey(const ValueKey('x_search_query_input')),
        'alice',
      );
      await tester.pump();
      expect(
        tester
            .widget<FilledButton>(
              find.byKey(const ValueKey('x_search_submit_btn')),
            )
            .onPressed,
        isNotNull,
      );
      await tester.tap(find.byKey(const ValueKey('x_search_submit_btn')));
      await _settle(tester);
      expect(fixture.calls.where((c) => c.$1 == 'searchUsers'), hasLength(1));
      expect(find.text('Alice'), findsOneWidget);
      final follow = find.byKey(const ValueKey('x_follow_btn_42'));
      await tester.tap(follow);
      await _settle(tester);
      expect(find.text('Unfollow'), findsOneWidget);
      await tester.tap(follow);
      await _settle(tester);
      expect(find.text('Follow'), findsOneWidget);

      await tester.tap(find.byKey(const ValueKey('x_view_timeline_btn_42')));
      await _settle(tester);
      expect(find.text('Timeline post'), findsOneWidget);
      expect(fixture.calls.where((c) => c.$1 == 'userTimeline'), hasLength(1));

      await tester.tap(find.text('Posts'));
      await _settle(tester);
      await tester.enterText(
        find.byKey(const ValueKey('x_search_query_input')),
        'flutter',
      );
      await tester.tap(find.byKey(const ValueKey('x_search_submit_btn')));
      await _settle(tester);
      final like = find.byKey(const ValueKey('x_like_btn_post-8'));
      await tester.tap(like);
      await _settle(tester);
      expect(find.text('Unlike'), findsOneWidget);
      await tester.tap(like);
      await _settle(tester);
      expect(find.text('Like'), findsOneWidget);

      expect(fixture.calls.where((c) => c.$1 == 'follow'), hasLength(1));
      expect(fixture.calls.where((c) => c.$1 == 'unfollow'), hasLength(1));
      expect(fixture.calls.where((c) => c.$1 == 'like'), hasLength(1));
      expect(fixture.calls.where((c) => c.$1 == 'unlike'), hasLength(1));
    },
  );

  testWidgets('supports desktop browser open and profile-scoped auto-import', (
    tester,
  ) async {
    final oldPlatform = debugDefaultTargetPlatformOverride;
    debugDefaultTargetPlatformOverride = TargetPlatform.macOS;
    addTearDown(() => debugDefaultTargetPlatformOverride = oldPlatform);
    var authenticated = false;
    final fixture = XFixture(
      authenticated: false,
      available: true,
      transport: 'twikit',
    );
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
    fixture.handlers['session.importFromBrowser'] = (params) {
      authenticated = true;
      return {
        'sessionRef': 'ref-browser',
        'envelope': {
          'version': 1,
          'reference': 'r1',
          'nonce': 'nonce',
          'ciphertext': 'sealed',
        },
        'browser': 'Google Chrome · Personal',
        'profileId': params['profileId'] ?? 'chrome:Default',
      };
    };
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
    expect(fixture.calls.where((c) => c.$1 == 'account'), hasLength(1));
    await _selectMobileSection(tester, 'Profile');
    expect(find.byKey(const ValueKey('x_verified_account')), findsOneWidget);
    expect(fixture.storedSession, isNotNull);
  });

  testWidgets(
    'like saves locally optimistically without blocking and notifies on background mirror failure',
    (tester) async {
      final mirrorCompleter = Completer<XData>();
      final fixture = XFixture(
        authenticated: true,
        available: true,
        transport: 'twikit',
      );
      fixture.localBookmarks['x:pre-saved'] = {
        'canonicalKey': 'x:pre-saved',
        'sourceId': 'x',
        'nativeId': 'pre-saved',
      };
      fixture.handlers['homeTimeline'] = (_) => {
        'items': [
          {
            'id': 'pre-saved',
            'authorId': 'u-1',
            'authorHandle': 'alice',
            'text': 'Hydrated local like post',
            'favorited': false,
            'favoriteCount': 5,
          },
          {
            'id': 'opt-1',
            'authorId': 'u-2',
            'authorHandle': 'bob',
            'text': 'Optimistic like target post',
            'favorited': false,
            'favoriteCount': 10,
          },
        ],
        'nextCursor': null,
      };
      fixture.handlers['like'] = (_) => mirrorCompleter.future;

      await _pumpXPage(tester, fixture, InMemoryXSecureStore());

      // Pre-saved local bookmark is hydrated immediately as liked.
      expect(find.text('Unlike'), findsOneWidget);
      expect(find.text('Like'), findsOneWidget);

      // Tap like on opt-1 while remote mirror is still pending.
      await tester.tap(find.byKey(const ValueKey('x_like_btn_opt-1')));
      await tester.pump();

      // UI updates immediately, page is NOT blocked with LinearProgressIndicator,
      // and local SQLite bookmark is saved immediately.
      expect(find.byType(LinearProgressIndicator), findsNothing);
      expect(find.text('Unlike'), findsNWidgets(2));
      expect(fixture.localBookmarks.containsKey('x:opt-1'), isTrue);
      expect(fixture.calls.where((c) => c.$1 == 'like'), hasLength(1));

      // Now fail the background remote mirror.
      mirrorCompleter.completeError(
        const PtiloBridgeError(code: 'X_RATE_LIMITED', message: 'rate limited'),
      );
      await _settle(tester);

      // Local save remains intact, while error banner + SnackBar notify the user.
      expect(fixture.localBookmarks.containsKey('x:opt-1'), isTrue);
      expect(find.text('Unlike'), findsNWidgets(2));
      expect(find.byKey(const ValueKey('x_error_message')), findsOneWidget);
      expect(
        find.byKey(const ValueKey('x_like_mirror_error_snackbar')),
        findsOneWidget,
      );
    },
  );
}
