part of 'ptilo_x_page_test.dart';

void _profileAndDetailCases() {
  testWidgets('shows verified profile and loads its own timeline pages', (
    tester,
  ) async {
    final fixture = XFixture(
      authenticated: true,
      available: true,
      transport: 'twikit',
    );
    fixture.handlers['userTimeline'] = (params) {
      expect(params['userId'], '1001');
      if (params['cursor'] == 'profile-next') {
        return {
          'items': [
            {'id': 'self-1', 'authorId': '1001', 'text': 'Own first post'},
            {'id': 'self-2', 'authorId': '1001', 'text': 'Own second post'},
            {
              'id': 'self-1',
              'authorId': '1001',
              'text': 'Duplicate first post',
            },
          ],
          'nextCursor': null,
        };
      }
      return {
        'items': [
          {'id': 'self-1', 'authorId': '1001', 'text': 'Own first post'},
        ],
        'nextCursor': 'profile-next',
      };
    };

    await _pumpXPage(tester, fixture, InMemoryXSecureStore());
    await _selectMobileSection(tester, 'Profile');

    expect(find.byKey(const ValueKey('x_profile_title')), findsOneWidget);
    expect(find.textContaining('@test_account'), findsWidgets);
    expect(find.text('Fixture account'), findsOneWidget);
    expect(find.text('Own first post'), findsOneWidget);
    expect(find.byKey(const ValueKey('x_profile_load_more')), findsOneWidget);
    expect(find.byKey(const ValueKey('x_import_session_btn')), findsOneWidget);

    final more = find.byKey(const ValueKey('x_profile_load_more'));
    await tester.ensureVisible(more);
    await tester.tap(more);
    await _settle(tester);
    expect(find.text('Own second post'), findsOneWidget);
    expect(find.text('Own first post'), findsOneWidget);
    expect(find.text('Duplicate first post'), findsNothing);
    expect(
      fixture.calls.where((call) => call.$1 == 'userTimeline'),
      hasLength(2),
    );
    expect(
      fixture.calls.lastWhere((call) => call.$1 == 'userTimeline').$2['cursor'],
      'profile-next',
    );
  });

  testWidgets('opening a timeline author shows the shared user profile page', (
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
          'id': 'author-post',
          'authorId': '7001',
          'authorHandle': 'artist_seven',
          'authorName': 'Artist Seven',
          'text': 'Post from Artist Seven',
        },
      ],
      'nextCursor': null,
    };
    fixture.handlers['userById'] = (_) => {
      'id': '7001',
      'handle': 'artist_seven',
      'name': 'Artist Seven',
      'description': 'Profile opened from a post',
    };
    fixture.handlers['userTimeline'] = (_) => {
      'items': <XData>[],
      'nextCursor': null,
    };

    await _pumpXPage(tester, fixture, InMemoryXSecureStore());
    await tester.tap(find.text('@artist_seven'));
    await _settle(tester);

    expect(find.byKey(const ValueKey('x_user_hero_banner')), findsOneWidget);
    final header = tester.widget<PtiloTopBarPageHost<String>>(
      find.byKey(const ValueKey('x_user_profile_top_bar_host')),
    );
    expect(header.tabs!.map((tab) => tab.value), contains('tweets'));
    expect(find.byKey(const ValueKey('x_user_follow_btn')), findsOneWidget);
    expect(find.text('Profile opened from a post'), findsOneWidget);
    expect(fixture.calls.where((call) => call.$1 == 'userById'), hasLength(1));
  });

  testWidgets('profile request failure stays an error and can be retried', (
    tester,
  ) async {
    final fixture = XFixture(
      authenticated: true,
      available: true,
      transport: 'twikit',
    );
    var fail = true;
    fixture.handlers['userTimeline'] = (_) {
      if (fail) {
        throw const PtiloBridgeError(
          code: 'X_RATE_LIMITED',
          message: 'rate limited',
        );
      }
      return {'items': <XData>[], 'nextCursor': null};
    };

    await _pumpXPage(tester, fixture, InMemoryXSecureStore());
    await _selectMobileSection(tester, 'Profile');
    await _settle(tester);
    expect(find.byKey(const ValueKey('x_error_message')), findsOneWidget);
    expect(find.text('No results'), findsNothing);

    fail = false;
    await tester.tap(find.byKey(const ValueKey('x_profile_refresh')));
    await _settle(tester);
    expect(find.text('No results'), findsOneWidget);
    expect(find.byKey(const ValueKey('x_error_message')), findsNothing);
  });

  testWidgets(
    'unverified profile shows session recovery and no empty profile',
    (tester) async {
      final fixture = XFixture(available: true, transport: 'twikit');

      await _pumpXPage(tester, fixture, InMemoryXSecureStore());
      await _selectMobileSection(tester, 'Profile');

      expect(find.byKey(const ValueKey('x_profile_title')), findsNothing);
      expect(
        find.byKey(const ValueKey('x_import_session_btn')),
        findsOneWidget,
      );
      expect(fixture.calls.where((call) => call.$1 == 'userTimeline'), isEmpty);
    },
  );

  for (final integrated in [false, true]) {
    testWidgets(
      'X keeps the timeline when opening a photo, switching bubbles and returning (workspace $integrated)',
      (tester) async {
        final fixture = XFixture(
          authenticated: true,
          available: true,
          transport: 'twikit',
        );
        fixture.handlers['homeTimeline'] = (_) => {
          'items': [
            for (var i = 0; i < 15; i++)
              {
                'id': 'post-$i',
                'authorId': 'artist',
                'authorName': 'Artist',
                'text': 'Photo $i',
                'media': [
                  {
                    'kind': 'photo',
                    'previewUrl': 'https://img.example/$i.jpg',
                    'width': 1200,
                    'height': 900,
                  },
                ],
              },
          ],
        };
        final client = PtiloXClient(
          fixture.client,
          store: InMemoryXSecureStore(),
        );
        final controller = integrated
            ? PtiloWorkspaceController(client: fixture.client)
            : null;
        if (controller != null) addTearDown(controller.dispose);
        Widget app({required bool focused}) => TranslationProvider(
          child: MaterialApp(
            home: PtiloXPage(
              client: fixture.client,
              xClient: client,
              workspaceController: controller,
              autoRefreshOnOpen: true,
              bubbleStage: const SizedBox.expand(),
              bubbleFocused: focused,
            ),
          ),
        );
        await tester.pumpWidget(app(focused: false));
        await _settle(tester);
        final photo = find.byKey(const ValueKey('x_media_tile_post-1_0'));
        await tester.scrollUntilVisible(
          photo,
          250,
          scrollable: find
              .ancestor(
                of: find.text('Photo 0'),
                matching: find.byType(Scrollable),
              )
              .first,
        );
        await _settle(tester);
        final timeline = Scrollable.of(
          tester.element(photo),
          axis: Axis.vertical,
        );
        final offset = timeline.position.pixels;
        final originalY = tester.getTopLeft(photo).dy;
        expect(offset, greaterThan(0));
        void expectRetained() {
          expect(timeline.mounted, isTrue);
          expect(timeline.position.pixels, closeTo(offset, .01));
        }

        await tester.tap(photo);
        await tester.pump();
        expectRetained();
        await _settle(tester);
        final detail = integrated
            ? find.byType(PtiloLiveDetailHost)
            : find.byKey(const ValueKey('x_work_detail_pane'));
        expect(detail, findsOneWidget);
        expectRetained();
        final coveredPosition = timeline.position;
        await tester.pumpWidget(app(focused: true));
        expectRetained();
        expect(timeline.position, same(coveredPosition));
        await tester.pumpWidget(app(focused: false));
        expect(detail, findsOneWidget);
        expectRetained();
        expect(timeline.position, same(coveredPosition));
        await tester.binding.handlePopRoute();
        await tester.pump();
        expectRetained();
        expect(tester.getTopLeft(photo).dy, closeTo(originalY, .01));
        await _settle(tester);
        expect(detail, findsNothing);
        expectRetained();
        expect(tester.getTopLeft(photo).dy, closeTo(originalY, .01));
      },
    );
  }

  testWidgets(
    'switches between Flare social feed and waterfall and opens image detail on tap',
    (tester) async {
      final fixture = XFixture(
        authenticated: true,
        available: true,
        transport: 'twikit',
      );
      fixture.handlers['homeTimeline'] = (_) => {
        'items': [
          {
            'id': 'photo-post-1',
            'authorId': 'u-99',
            'authorHandle': 'flare_artist',
            'authorName': 'Flare Artist',
            'text': 'Sunset study over the bay',
            'createdAt': '2026-12-15T05:00:00Z',
            'replyCount': 4,
            'retweetCount': 12,
            'favoriteCount': 88,
            'media': [
              {
                'kind': 'photo',
                'previewUrl': 'https://img.example/sunset-1.jpg',
                'width': 1200,
                'height': 900,
              },
              {
                'kind': 'photo',
                'previewUrl': 'https://img.example/sunset-2.jpg',
                'width': 1200,
                'height': 900,
              },
            ],
          },
        ],
        'nextCursor': null,
      };
      final store = InMemoryXSecureStore();
      await _pumpXPage(tester, fixture, store);

      // Default mode is Flare-styled social feed.
      expect(find.byKey(const ValueKey('x_view_mode_switch')), findsOneWidget);
      expect(find.text('@flare_artist'), findsOneWidget);
      expect(find.text('Sunset study over the bay'), findsOneWidget);

      // Tapping an image in feed opens the detail pane at that media index.
      final secondTile = find.byKey(
        const ValueKey('x_media_tile_photo-post-1_1'),
      );
      expect(secondTile, findsOneWidget);
      await tester.tap(secondTile);
      await _settle(tester);
      expect(find.byKey(const ValueKey('x_work_detail_pane')), findsOneWidget);
      expect(
        find.byKey(const ValueKey('x_detail_image_photo-post-1_1')),
        findsOneWidget,
      );

      // Close detail pane.
      await tester.tap(find.byKey(const ValueKey('x_detail_close_btn')));
      await _settle(tester);
      expect(find.byKey(const ValueKey('x_work_detail_pane')), findsNothing);

      // Switch to Waterfall mode and tap media card to open detail pane.
      await tester.tap(find.text('Waterfall'));
      await _settle(tester);
      expect(
        find.byKey(const ValueKey('x_waterfall_grid_home')),
        findsOneWidget,
      );
      expect(
        find.byKey(const ValueKey('x_waterfall_card_photo-post-1')),
        findsOneWidget,
      );

      await tester.tap(
        find.byKey(const ValueKey('x_media_tile_photo-post-1_0')),
      );
      await _settle(tester);
      expect(find.byKey(const ValueKey('x_work_detail_pane')), findsOneWidget);
      expect(
        find.byKey(const ValueKey('x_detail_image_photo-post-1_0')),
        findsOneWidget,
      );
      await tester.binding.handlePopRoute();
      await _settle(tester);
      expect(find.byKey(const ValueKey('x_work_detail_pane')), findsNothing);
      expect(
        find.byKey(const ValueKey('x_waterfall_grid_home')),
        findsOneWidget,
      );
    },
  );
}
