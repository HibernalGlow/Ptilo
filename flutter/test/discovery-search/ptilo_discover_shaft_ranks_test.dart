import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/discover/ptilo_discover_view.dart';
import 'package:ptilo_flutter/features/discover/ptilo_shaft_rank_models.dart';
import 'package:ptilo_flutter/features/discover/ptilo_shaft_rank_view.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

void main() {
  testWidgets(
    'Discover displays Shaft ranks Bento card and drills down to pure-Rust artist/series/work ranks',
    (tester) async {
      tester.view.physicalSize = const Size(1280, 900);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.reset);
      LocaleSettings.setLocale(AppLocale.zhCn);

      final recordedMethods = <String>[];
      final transport = _MockShaftTransport(recordedMethods: recordedMethods);
      final client = PtiloCoreClient(transport: transport);
      final controller = PtiloWorkspaceController(client: client);
      final store = PtiloSettingsStore(client: client);
      addTearDown(() {
        controller.dispose();
        store.dispose();
      });

      String? openedArtistId;
      String? openedArtworkId;

      await tester.pumpWidget(
        TranslationProvider(
          child: MaterialApp(
            home: Scaffold(
              body: PtiloDiscoverView(
                controller: controller,
                settingsStore: store,
                onOpenDetail: (art, {int page = 0}) => openedArtworkId = art.id,
                onOpenArtist: (artistId, _) => openedArtistId = artistId,
                onOpenTagSearch: (_) {},
                onOpenRecommend: () {},
                onOpenRanking: () {},
                onOpenSearch: () {},
                onOpenQuickReview: () {},
                onOpenSettings: () {},
                onOpenLayoutPopover: (_) {},
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      // 1. Verify Shaft ranks Bento card is rendered on Discover.
      final artistTotalChip = find.byKey(
        const ValueKey('discover_shaft_chip_artist_total'),
      );
      await tester.scrollUntilVisible(
        artistTotalChip,
        300,
        scrollable: find.byType(Scrollable).first,
      );
      expect(artistTotalChip, findsOneWidget);

      // 2. Tap "画师总榜" to open pure-Rust Shaft drilldown view.
      await tester.tap(artistTotalChip);
      await tester.pumpAndSettle();

      expect(find.byType(PtiloShaftRankView), findsOneWidget);
      expect(recordedMethods, contains('shaft_discover.artists'));
      expect(find.text('PtiloArtist'), findsOneWidget);

      // Tap artist header -> triggers onOpenArtist.
      await tester.tap(find.text('PtiloArtist'));
      await tester.pumpAndSettle();
      expect(openedArtistId, 'artist:42');

      // Tap preview work -> triggers onOpenDetail.
      await tester.tap(find.byKey(const ValueKey('shaft_artist_preview_9001')));
      await tester.pumpAndSettle();
      expect(openedArtworkId, '9001');

      // 3. Switch to "人气画师".
      await tester.tap(
        find.byKey(const ValueKey('shaft_channel_tab_trending_artist')),
      );
      await tester.pumpAndSettle();
      expect(recordedMethods, contains('shaft_discover.trending_artists'));
      expect(find.text('RisingStar'), findsOneWidget);

      // 4. Switch to "系列榜".
      await tester.tap(find.byKey(const ValueKey('shaft_channel_tab_series')));
      await tester.pumpAndSettle();
      expect(recordedMethods, contains('shaft_discover.series'));
      expect(find.text('Rhodes Chronicles'), findsOneWidget);

      // 5. Switch to "全站收藏榜".
      await tester.tap(
        find.byKey(const ValueKey('shaft_channel_tab_most_bookmarked')),
      );
      await tester.pumpAndSettle();
      expect(recordedMethods, contains('shaft_discover.works'));
      expect(find.text('Starry Night'), findsOneWidget);

      // 6. Back button returns to Discover shelf.
      await tester.tap(find.byKey(const ValueKey('ptilo_shaft_rank_back')));
      await tester.pumpAndSettle();
      expect(find.byType(PtiloShaftRankView), findsNothing);
    },
  );

  test('PtiloBackendRoutingConfig routes shaft_discover strictly to Rust', () {
    const config = PtiloBackendRoutingConfig.singleRustFirst;
    expect(config.shouldRouteToRust('shaft_discover.artists'), isTrue);
    expect(config.isRustOnly('shaft_discover.artists'), isTrue);
    expect(config.shouldRouteToRust('shaft_discover.works'), isTrue);
    expect(config.isRustOnly('shaft_discover.works'), isTrue);
  });

  test('PtiloShaftRankChannel covers all 15 Shaft ranking channels', () {
    expect(PtiloShaftRankChannel.values.length, 15);
    expect(
      PtiloShaftRankChannel.artistTotal.isArtistRank,
      isTrue,
    );
    expect(
      PtiloShaftRankChannel.trendingArtist.isTrendingArtist,
      isTrue,
    );
    expect(
      PtiloShaftRankChannel.series.isSeriesRank,
      isTrue,
    );
  });
}

final class _MockShaftTransport implements PtiloCoreTransport {
  _MockShaftTransport({required this.recordedMethods});

  final List<String> recordedMethods;
  final LoopbackPtiloTransport _fallback = LoopbackPtiloTransport();

  @override
  String get transportName => 'mock-shaft-rust';

  @override
  bool get isConnected => true;

  @override
  Future<void> connect() => _fallback.connect();

  @override
  Future<void> disconnect() => _fallback.disconnect();

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    recordedMethods.add(method);
    switch (method) {
      case 'shaft_discover.artists':
        return const PtiloBridgeResponse(
          id: 'shaft-1',
          ok: true,
          result: {
            'ok': true,
            'data': {
              'items': [
                {
                  'user': {
                    'id': 42,
                    'name': 'PtiloArtist',
                    'account': 'ptilo_art',
                    'avatarUrl': '',
                    'isFollowed': false,
                  },
                  'previews': [
                    {
                      'id': 9001,
                      'title': 'Cloud Owl',
                      'authorId': 42,
                      'authorName': 'PtiloArtist',
                      'width': 1200,
                      'height': 1600,
                      'pageCount': 1,
                      'totalBookmarks': 3200,
                      'tags': ['arknights'],
                      'previewUrl': '',
                      'type': 'illust',
                    },
                  ],
                  'totalBookmarks': 88000,
                  'workCount': 120,
                  'followCount': 0,
                },
              ],
              'nextCursor': null,
            },
          },
        );
      case 'shaft_discover.trending_artists':
        return const PtiloBridgeResponse(
          id: 'shaft-2',
          ok: true,
          result: {
            'ok': true,
            'data': {
              'items': [
                {
                  'user': {
                    'id': 77,
                    'name': 'RisingStar',
                    'account': 'rising_star',
                    'avatarUrl': '',
                    'isFollowed': false,
                  },
                  'previews': [],
                  'totalBookmarks': 0,
                  'workCount': 0,
                  'followCount': 512,
                },
              ],
              'nextCursor': null,
            },
          },
        );
      case 'shaft_discover.series':
        return const PtiloBridgeResponse(
          id: 'shaft-3',
          ok: true,
          result: {
            'ok': true,
            'data': {
              'items': [
                {
                  'type': 'manga',
                  'seriesId': 500,
                  'title': 'Rhodes Chronicles',
                  'workCount': 12,
                  'totalBookmarks': 45000,
                  'userId': 42,
                  'userName': 'PtiloArtist',
                  'userAvatarUrl': '',
                  'coverUrl': '',
                  'rank': 1,
                },
              ],
              'nextCursor': null,
              'complete': true,
            },
          },
        );
      case 'shaft_discover.works':
        return const PtiloBridgeResponse(
          id: 'shaft-4',
          ok: true,
          result: {
            'ok': true,
            'data': {
              'items': [
                {
                  'id': 10001,
                  'title': 'Starry Night',
                  'authorId': 42,
                  'authorName': 'PtiloArtist',
                  'width': 1920,
                  'height': 1080,
                  'pageCount': 1,
                  'totalBookmarks': 9999,
                  'tags': ['landscape'],
                  'previewUrl': '',
                  'type': 'illust',
                },
              ],
              'kind': 'illust',
              'nextCursor': null,
              'complete': true,
            },
          },
        );
      default:
        return _fallback.invoke(method, params);
    }
  }
}
