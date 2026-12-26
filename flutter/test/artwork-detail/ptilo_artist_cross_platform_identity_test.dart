import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_and_workspace_views.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_bento_cards.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

class _CrossPlatformTransport implements PtiloCoreTransport {
  final calls = <(String, Map<String, Object?>)>[];

  @override
  String get transportName => 'rust-frb-cross-platform-fixture';

  @override
  bool get isConnected => true;

  @override
  Future<void> connect() async {}

  @override
  Future<void> disconnect() async {}

  Iterable<Map<String, Object?>> paramsFor(String method) =>
      calls.where((entry) => entry.$1 == method).map((entry) => entry.$2);

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    calls.add((method, params));
    final workspaceId = '${params['workspaceId'] ?? ''}';
    final data = switch (method) {
      'booru.search' => {
        'items': [
          {
            'sourceId': 'danbooru',
            'nativeId': '501',
            'title': 'Sample External Work',
            'authorNativeId': 'wlop_demo',
            'authorName': 'WLOP Demo',
            'tags': ['original'],
            'width': 800,
            'height': 1000,
          },
        ],
      },
      'artist.resolve' when workspaceId == 'booru:danbooru:wlop_demo' => {
        'identityId': 'pixiv:2188232',
        'displayName': 'WLOP Demo',
        'primary': 'pixiv:2188232',
        'pixivUserId': '2188232',
        'bio': 'Artist bio https://x.com/wlop_demo',
        'bioMarkdown': 'Artist bio https://x.com/wlop_demo',
        'aliases': ['WLOP', '鬼刀'],
        'platformIds': [
          {
            'platform': 'pixiv',
            'service': 'pixiv',
            'nativeId': '2188232',
            'workspaceId': 'artist:2188232',
            'profileUrl': 'https://www.pixiv.net/users/2188232',
            'displayLabel': '2188232',
            'confidence': 1.0,
            'isActive': true,
          },
          {
            'platform': 'twitter',
            'service': 'twitter',
            'nativeId': 'wlop_demo',
            'profileUrl': 'https://x.com/wlop_demo',
            'displayLabel': '@wlop_demo',
            'confidence': 0.9,
            'isActive': true,
          },
          {
            'platform': 'danbooru',
            'service': 'danbooru',
            'nativeId': 'wlop_demo',
            'workspaceId': 'booru:danbooru:wlop_demo',
            'profileUrl': 'https://danbooru.donmai.us/artists?name=wlop_demo',
            'displayLabel': 'wlop_demo',
            'confidence': 0.9,
            'isActive': true,
          },
        ],
        'handles': [
          {'workspaceId': 'artist:2188232', 'engine': 'pixiv', 'confidence': 1.0},
          {
            'workspaceId': 'booru:danbooru:wlop_demo',
            'engine': 'danbooru',
            'confidence': 0.9,
          },
        ],
      },
      'artist.resolve' when workspaceId == 'booru:gelbooru:unknown_artist' => {
        'identityId': 'booru:gelbooru:unknown_artist',
        'displayName': 'Unknown Artist',
        'primary': 'booru:gelbooru:unknown_artist',
        'bio': 'External artist bio without Pixiv link',
        'platformIds': [
          {
            'platform': 'gelbooru',
            'service': 'gelbooru',
            'nativeId': 'unknown_artist',
            'workspaceId': 'booru:gelbooru:unknown_artist',
            'displayLabel': 'unknown_artist',
            'confidence': 0.9,
            'isActive': true,
          },
        ],
        'handles': [
          {
            'workspaceId': 'booru:gelbooru:unknown_artist',
            'engine': 'gelbooru',
            'confidence': 0.9,
          },
        ],
      },
      'user.workspace_bundle' => {
        'profile': {'id': 2188232, 'name': 'WLOP Pixiv', 'account': 'wlop'},
        'illusts': {'items': <Object?>[]},
      },
      _ => <String, Object?>{'items': <Object?>[]},
    };
    return PtiloBridgeResponse(
      id: '1',
      ok: true,
      result: {'ok': true, 'data': data},
    );
  }
}

Future<PtiloWorkspaceController> _mountWorkspace(
  WidgetTester tester,
  _CrossPlatformTransport transport, {
  required Size size,
  required String artistId,
  required String title,
}) async {
  transport.calls.clear();
  tester.view.physicalSize = size;
  tester.view.devicePixelRatio = 1;
  addTearDown(tester.view.resetPhysicalSize);
  addTearDown(tester.view.resetDevicePixelRatio);

  final controller = PtiloWorkspaceController(
    client: PtiloCoreClient(transport: transport),
  );
  addTearDown(controller.dispose);
  controller.openArtistBubble(artistId, title);

  await tester.pumpWidget(
    TranslationProvider(
      child: MaterialApp(
        theme: VenireTheme.build(brightness: Brightness.light),
        home: Scaffold(
          body: ListenableBuilder(
            listenable: Listenable.merge([controller, controller.bubbles]),
            builder: (_, _) => PtiloBubbleWorkspaceHost(
              controller: controller,
              onOpenDetail: (_) {},
            ),
          ),
        ),
      ),
    ),
  );
  await tester.pumpAndSettle();
  return controller;
}

void main() {
  for (final size in const [Size(360, 800), Size(1280, 800)]) {
    testWidgets(
      'External Danbooru artist shows bio, aliases, platform IDs in info tab and jumps to Pixiv at ${size.width.toInt()}dp',
      (tester) async {
        final transport = _CrossPlatformTransport();
        final controller = await _mountWorkspace(
          tester,
          transport,
          size: size,
          artistId: 'booru:danbooru:wlop_demo',
          title: 'WLOP Demo',
        );

        expect(transport.paramsFor('artist.resolve'), isNotEmpty);
        expect(controller.followedArtistIds, isEmpty);

        final heroPixivBtn = find.byKey(
          const ValueKey('ptilo_artist_hero_pixiv_btn'),
        );
        expect(heroPixivBtn, findsOneWidget);
        final resolvedGlyph = tester.widget<GlyphIcon>(
          find.descendant(of: heroPixivBtn, matching: find.byType(GlyphIcon)),
        );
        expect(resolvedGlyph.glyph, AppGlyphs.pixiv);
        if (size.width >= 1200) {
          expect(
            find.byKey(const ValueKey('ptilo_artist_header_pixiv_btn')),
            findsOneWidget,
          );
        }

        final infoTab = find.byKey(const ValueKey('ptilo_artist_tab_info'));
        expect(infoTab, findsOneWidget);
        await tester.tap(infoTab);
        await tester.pumpAndSettle();

        expect(find.textContaining('https://x.com/wlop_demo'), findsWidgets);
        expect(find.text('WLOP'), findsWidgets);
        expect(find.text('鬼刀'), findsWidgets);
        expect(
          find.byKey(const ValueKey('ptilo_platform_id_pixiv_2188232')),
          findsOneWidget,
        );
        expect(
          find.byKey(const ValueKey('ptilo_platform_id_twitter_wlop_demo')),
          findsOneWidget,
        );
        expect(
          find.byKey(const ValueKey('ptilo_artist_identities_pixiv_btn')),
          findsOneWidget,
        );
        expect(tester.takeException(), isNull);

        await tester.tap(heroPixivBtn);
        await tester.pumpAndSettle();

        expect(
          controller.bubbles.workspaces.any(
            (w) => w.workspaceId == 'artist:2188232',
          ),
          isTrue,
        );
        expect(tester.takeException(), isNull);
      },
    );
  }

  testWidgets(
    'External artist without Pixiv UID defaults Pixiv button to in-app Pixiv artist search',
    (tester) async {
      final transport = _CrossPlatformTransport();
      final controller = await _mountWorkspace(
        tester,
        transport,
        size: const Size(1280, 800),
        artistId: 'booru:gelbooru:unknown_artist',
        title: 'Unknown Artist',
      );

      final heroPixivBtn = find.byKey(
        const ValueKey('ptilo_artist_hero_pixiv_btn'),
      );
      expect(heroPixivBtn, findsOneWidget);
      final heroGlyph = tester.widget<GlyphIcon>(
        find.descendant(of: heroPixivBtn, matching: find.byType(GlyphIcon)),
      );
      expect(heroGlyph.glyph, AppGlyphs.pixivSearch);
      expect(heroGlyph.color, isNotNull);
      expect(heroGlyph.color!.a, lessThan(0.7));
      await tester.tap(heroPixivBtn);
      await tester.pumpAndSettle();

      final searchWs = controller.bubbles.workspaces.where(
        (w) =>
            w.customKind == 'search_query' &&
            w.metadata['sourceId'] == 'pixiv' &&
            w.metadata['mode'] == '1',
      );
      expect(searchWs, hasLength(1));
      expect(searchWs.single.metadata['query'], 'Unknown Artist');
      expect(
        searchWs.single.preferredWindowMode,
        WorkspaceWindowMode.fullscreen,
      );
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets(
    'External artwork detail identity card shows Pixiv glyph button next to author pill',
    (tester) async {
      await tester.binding.setSurfaceSize(const Size(600, 800));
      addTearDown(() => tester.binding.setSurfaceSize(null));

      final transport = _CrossPlatformTransport();
      final controller = PtiloWorkspaceController(
        client: PtiloCoreClient(transport: transport),
      );
      addTearDown(controller.dispose);

      const artwork = PtiloArtworkItem(
        id: 'danbooru_501',
        title: 'External Detail Work',
        translatedTitle: 'External Detail Work',
        artistId: 'booru:danbooru:wlop_demo',
        artistName: 'WLOP Demo',
        translatedArtistName: 'WLOP Demo',
        width: 800,
        height: 1000,
        pageCount: 1,
        bookmarkCount: 12,
        tags: ['original'],
        topColor: Color(0xFF222222),
        bottomColor: Color(0xFF444444),
        artistStatus: ArtistStatusSnapshot(
          state: ArtistRelationshipState.neutral,
        ),
        sourceId: 'danbooru',
      );

      var pixivTapped = 0;
      await tester.pumpWidget(
        TranslationProvider(
          child: MaterialApp(
            theme: VenireTheme.build(brightness: Brightness.light),
            home: Scaffold(
              body: SingleChildScrollView(
                child: PtiloDetailIdentityActionCard(
                  artwork: artwork,
                  controller: controller,
                  isBookmarked: false,
                  isKept: false,
                  isFollowed: false,
                  resolvedPixivUserId: '2188232',
                  onOpenPixivArtist: () => pixivTapped++,
                  onOpenArtist: () {},
                  onToggleFollow: () {},
                  onDownload: () {},
                  onToggleBookmark: () {},
                  onToggleKeep: () {},
                  onOpenReader: () {},
                ),
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      expect(
        find.byKey(const ValueKey('ptilo_detail_author_pill')),
        findsOneWidget,
      );
      final pixivBtn = find.byKey(
        const ValueKey('ptilo_detail_author_pixiv_btn'),
      );
      expect(pixivBtn, findsOneWidget);
      await tester.tap(pixivBtn);
      await tester.pumpAndSettle();
      expect(pixivTapped, 1);
      expect(tester.takeException(), isNull);
    },
  );
}
