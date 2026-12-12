import 'dart:async';
import 'dart:io';
import 'dart:typed_data';
import 'dart:ui' as ui;

import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/core/ptilo_workspace_models.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_social_post_card.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';
import 'package:venire_design_system/venire_design_system.dart';

class _LocalFileHttpOverrides extends HttpOverrides {
  _LocalFileHttpOverrides(this.bytesByPath);

  final Map<String, Uint8List> bytesByPath;

  @override
  HttpClient createHttpClient(SecurityContext? context) =>
      _MockHttpClient(bytesByPath);
}

class _MockHttpClient implements HttpClient {
  _MockHttpClient(this.bytesByPath);
  final Map<String, Uint8List> bytesByPath;

  @override
  bool autoUncompress = true;

  @override
  Future<HttpClientRequest> getUrl(Uri url) async =>
      _MockHttpRequest(bytesByPath[url.path] ?? Uint8List(0));

  @override
  dynamic noSuchMethod(Invocation invocation) => super.noSuchMethod(invocation);
}

class _MockHttpRequest implements HttpClientRequest {
  _MockHttpRequest(this.bytes);
  final Uint8List bytes;
  final _MockHttpHeaders _headers = _MockHttpHeaders();

  @override
  HttpHeaders get headers => _headers;

  @override
  Future<HttpClientResponse> close() async => _MockHttpResponse(bytes);

  @override
  dynamic noSuchMethod(Invocation invocation) => super.noSuchMethod(invocation);
}

class _MockHttpHeaders implements HttpHeaders {
  @override
  void add(String name, Object value, {bool preserveHeaderCase = false}) {}
  @override
  void set(String name, Object value, {bool preserveHeaderCase = false}) {}
  @override
  dynamic noSuchMethod(Invocation invocation) => super.noSuchMethod(invocation);
}

class _MockHttpResponse extends Stream<List<int>>
    implements HttpClientResponse {
  _MockHttpResponse(this.bytes);
  final Uint8List bytes;

  @override
  int get statusCode => bytes.isEmpty ? 404 : 200;

  @override
  int get contentLength => bytes.length;

  @override
  HttpClientResponseCompressionState get compressionState =>
      HttpClientResponseCompressionState.notCompressed;

  @override
  StreamSubscription<List<int>> listen(
    void Function(List<int> event)? onData, {
    Function? onError,
    void Function()? onDone,
    bool? cancelOnError,
  }) => Stream<List<int>>.fromIterable([bytes]).listen(
    onData,
    onError: onError,
    onDone: onDone,
    cancelOnError: cancelOnError,
  );

  @override
  dynamic noSuchMethod(Invocation invocation) => super.noSuchMethod(invocation);
}

PtiloArtworkItem _ugoira85761382({String previewUrl = ''}) => PtiloArtworkItem(
  id: '85761382',
  title: 'Killer Queen’s atomic sneeze',
  translatedTitle: 'Killer Queen’s atomic sneeze',
  artistId: 'artist:miserdirt',
  artistName: 'MiserDirt',
  translatedArtistName: 'MiserDirt',
  width: 480,
  height: 335,
  pageCount: 1,
  bookmarkCount: 14820,
  tags: const ['JOJO', '吉良吉影', 'キラークイーン', 'うごイラ'],
  topColor: const Color(0xFF4A3D5C),
  bottomColor: const Color(0xFF1E1826),
  artistStatus: const ArtistStatusSnapshot(
    state: ArtistRelationshipState.followed,
    isFollowed: true,
  ),
  previewUrl: previewUrl,
  pageUrls: previewUrl.isEmpty ? const [] : [previewUrl],
  mediaType: PtiloMediaLens.ugoira,
  createDate: '2020-11-19',
);

PtiloArtworkItem _staticIllust() => const PtiloArtworkItem(
  id: '999001',
  title: 'Static Illustration Sample',
  translatedTitle: 'Static Illustration Sample',
  artistId: 'artist:static',
  artistName: 'StaticArtist',
  translatedArtistName: 'StaticArtist',
  width: 900,
  height: 1200,
  pageCount: 1,
  bookmarkCount: 820,
  tags: ['原创', '插画'],
  topColor: Color(0xFF335C67),
  bottomColor: Color(0xFF1B2E35),
  artistStatus: ArtistStatusSnapshot(state: ArtistRelationshipState.neutral),
  mediaType: PtiloMediaLens.illust,
);

void main() {
  test('PtiloArtworkItem.isAnimatedGif 准确识别 Ugoira 与外站 .gif 动图', () {
    expect(_ugoira85761382().isAnimatedGif, isTrue);
    expect(_staticIllust().isAnimatedGif, isFalse);

    const externalGif = PtiloArtworkItem(
      id: 'ext_gif_1',
      title: 'External GIF',
      translatedTitle: 'External GIF',
      artistId: 'artist:booru',
      artistName: 'BooruArtist',
      translatedArtistName: 'BooruArtist',
      width: 600,
      height: 600,
      pageCount: 1,
      bookmarkCount: 42,
      tags: ['animated_gif'],
      topColor: Color(0xFF333333),
      bottomColor: Color(0xFF111111),
      artistStatus: ArtistStatusSnapshot(state: ArtistRelationshipState.neutral),
      previewUrl: 'http://localhost/sample.gif?v=2',
      mediaType: PtiloMediaLens.illust,
      sourceId: 'danbooru',
    );
    expect(externalGif.isAnimatedGif, isTrue);
  });

  testWidgets('瀑布流与信息流卡片对动图 85761382 显示 GIF 图标角标，静图不显示', (
    tester,
  ) async {
    tester.view.devicePixelRatio = 1.0;
    tester.view.physicalSize = const Size(1160, 820);
    addTearDown(tester.view.reset);

    final previewFile = File('/tmp/ugoira_85761382/preview.jpg');
    final hasPreview = previewFile.existsSync();
    final previewBytes = hasPreview ? previewFile.readAsBytesSync() : null;
    final prevOverrides = HttpOverrides.current;
    if (previewBytes != null) {
      HttpOverrides.global = _LocalFileHttpOverrides({
        '/preview_85761382.jpg': previewBytes,
      });
      addTearDown(() => HttpOverrides.global = prevOverrides);
    }

    final ugoira = _ugoira85761382(
      previewUrl: hasPreview ? 'http://localhost/preview_85761382.jpg' : '',
    );
    final staticItem = _staticIllust();
    final cue = BookmarkArtistCueStore();
    final boundaryKey = GlobalKey();

    await tester.pumpWidget(
      TranslationProvider(
        child: MaterialApp(
          theme: ThemeData(
            useMaterial3: true,
            colorSchemeSeed: const Color(0xFF6750A4),
            brightness: Brightness.dark,
          ),
          home: Scaffold(
            body: PtiloCardSettingsScope(
              info: PtiloCardInformation.defaults,
              child: RepaintBoundary(
                key: boundaryKey,
                child: Container(
                  color: const Color(0xFF141218),
                  padding: const EdgeInsets.all(20),
                  child: Row(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      // 1. 瀑布流（Waterfall）
                      SizedBox(
                        width: 280,
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            const Text(
                              '瀑布流 Waterfall',
                              style: TextStyle(
                                color: Colors.white,
                                fontSize: 16,
                                fontWeight: FontWeight.bold,
                              ),
                            ),
                            const SizedBox(height: 10),
                            PtiloOverlayArtworkCard(
                              artwork: ugoira,
                              sourcePrefix: 'test_waterfall',
                              bookmarkCue: cue,
                              bookmarked: true,
                              favoriteTags: const {'JOJO'},
                              blockedTags: const {},
                              aspectRatio: 480 / 335,
                              onOpenDetail: () {},
                              onToggleBookmark: () {},
                              onOpenArtist: () {},
                            ),
                            const SizedBox(height: 12),
                            PtiloOverlayArtworkCard(
                              artwork: staticItem,
                              sourcePrefix: 'test_waterfall',
                              bookmarkCue: cue,
                              bookmarked: false,
                              favoriteTags: const {},
                              blockedTags: const {},
                              aspectRatio: 1.1,
                              onOpenDetail: () {},
                              onToggleBookmark: () {},
                              onOpenArtist: () {},
                            ),
                          ],
                        ),
                      ),
                      const SizedBox(width: 20),
                      // 2. 信息流（Social Feed 单帖）
                      SizedBox(
                        width: 390,
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            const Text(
                              '信息流 Social Feed',
                              style: TextStyle(
                                color: Colors.white,
                                fontSize: 16,
                                fontWeight: FontWeight.bold,
                              ),
                            ),
                            const SizedBox(height: 10),
                            PtiloSocialIllustPost(
                              artwork: ugoira,
                              sourcePrefix: 'test_social',
                              bookmarkCue: cue,
                              bookmarked: true,
                              favoriteTags: const {'JOJO'},
                              blockedTags: const {},
                              onOpenDetail: () {},
                              onToggleBookmark: () {},
                              onOpenArtist: () {},
                            ),
                          ],
                        ),
                      ),
                      const SizedBox(width: 20),
                      // 3. 信息流紧凑双拼（Compact Social Group）
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            const Text(
                              '信息流紧凑双拼 Compact Social',
                              style: TextStyle(
                                color: Colors.white,
                                fontSize: 16,
                                fontWeight: FontWeight.bold,
                              ),
                            ),
                            const SizedBox(height: 10),
                            PtiloCompactSocialPostGroup(
                              first: ugoira,
                              second: staticItem,
                              tileBuilder: (art, mediaHeight) =>
                                  PtiloCompactSocialPostTile(
                                    artwork: art,
                                    mediaHeight: mediaHeight,
                                    sourcePrefix: 'test_social_compact',
                                    bookmarkCue: cue,
                                    bookmarked: art.id == ugoira.id,
                                    favoriteTags: const {},
                                    blockedTags: const {},
                                    onOpenDetail: () {},
                                    onToggleBookmark: () {},
                                    onOpenArtist: () {},
                                  ),
                            ),
                          ],
                        ),
                      ),
                    ],
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    );

    await tester.runAsync(() async {
      for (var i = 0; i < 8; i++) {
        await Future<void>.delayed(const Duration(milliseconds: 40));
        await tester.pump(const Duration(milliseconds: 40));
      }
    });

    // Waterfall GIF badge on 85761382, absent on static illust.
    final waterfallBadge = find.byKey(
      const ValueKey('ptilo_waterfall_gif_badge_85761382'),
    );
    expect(waterfallBadge, findsOneWidget);
    expect(
      find.descendant(of: waterfallBadge, matching: find.text('GIF')),
      findsOneWidget,
    );
    expect(
      find.descendant(of: waterfallBadge, matching: find.byType(GlyphIcon)),
      findsOneWidget,
    );
    expect(
      find.byKey(const ValueKey('ptilo_waterfall_gif_badge_999001')),
      findsNothing,
    );

    // Social Feed GIF badges (both on media corner and footer badges).
    expect(
      find.byKey(const ValueKey('ptilo_social_media_gif_badge_85761382')),
      findsOneWidget,
    );
    expect(
      find.byKey(const ValueKey('ptilo_social_gif_badge_85761382')),
      findsNWidgets(2), // single post footer + compact tile footer
    );
    expect(
      find.byKey(const ValueKey('ptilo_social_compact_gif_badge_85761382')),
      findsOneWidget,
    );
    expect(
      find.byKey(const ValueKey('ptilo_social_compact_gif_badge_999001')),
      findsNothing,
    );

    // Capture real screenshot when preview artifact exists.
    if (hasPreview) {
      await tester.runAsync(() async {
        final boundary =
            boundaryKey.currentContext!.findRenderObject()!
                as RenderRepaintBoundary;
        final image = await boundary.toImage(pixelRatio: 1.5);
        final data = await image.toByteData(format: ui.ImageByteFormat.png);
        image.dispose();
        File('/tmp/ugoira_85761382/ptilo_waterfall_social_gif_85761382.png')
            .writeAsBytesSync(data!.buffer.asUint8List());
      });
    }
  });
}
