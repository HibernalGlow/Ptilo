import 'dart:async';
import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_and_workspace_views.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/reader/ptilo_manga_reader_view.dart';
import 'package:ptilo_flutter/features/reader/ptilo_reader_handoff.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart' show TranslationProvider;
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

final Uint8List _onePixelPng = base64Decode(
  'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk'
  'YPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==',
);

final class _FakeKotlinImageTransport implements PtiloCoreTransport {
  _FakeKotlinImageTransport({required this.onFetchImage});

  final Future<PtiloBridgeResponse> Function(String url) onFetchImage;
  final List<String> fetchedUrls = [];

  @override
  String get transportName => 'desktop-kotlin-ndjson-daemon';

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
    if (method == 'media.fetch_image') {
      final url = (params['url'] as String?) ?? '';
      fetchedUrls.add(url);
      return onFetchImage(url);
    }
    return const PtiloBridgeResponse(id: '1', ok: true, result: {});
  }
}

final class _RecordedHttpRequest {
  _RecordedHttpRequest({required this.uri, required this.headers});

  final Uri uri;
  final Map<String, String> headers;
}

final class _FakeHttpHeaders implements HttpHeaders {
  final Map<String, List<String>> _values = {};

  @override
  void add(String name, Object value, {bool preserveHeaderCase = false}) {
    final key = preserveHeaderCase ? name : name.toLowerCase();
    _values.putIfAbsent(key, () => []).add(value.toString());
  }

  @override
  void set(String name, Object value, {bool preserveHeaderCase = false}) {
    final key = preserveHeaderCase ? name : name.toLowerCase();
    _values[key] = [value.toString()];
  }

  @override
  void forEach(void Function(String name, List<String> values) action) {
    _values.forEach(action);
  }

  @override
  String? value(String name) {
    final list = _values[name.toLowerCase()];
    if (list == null || list.isEmpty) return null;
    return list.first;
  }

  @override
  List<String>? operator [](String name) => _values[name.toLowerCase()];

  Map<String, String> toFlatMap() => {
    for (final entry in _values.entries)
      if (entry.value.isNotEmpty) entry.key: entry.value.join(', '),
  };

  @override
  dynamic noSuchMethod(Invocation invocation) => super.noSuchMethod(invocation);
}

final class _FakeHttpClientResponse extends Stream<List<int>>
    implements HttpClientResponse {
  _FakeHttpClientResponse({required Uint8List body}) : _body = body;

  final Uint8List _body;

  @override
  int get statusCode => HttpStatus.ok;

  @override
  int get contentLength => _body.length;

  @override
  HttpClientResponseCompressionState get compressionState =>
      HttpClientResponseCompressionState.notCompressed;

  @override
  StreamSubscription<List<int>> listen(
    void Function(List<int> event)? onData, {
    Function? onError,
    void Function()? onDone,
    bool? cancelOnError,
  }) {
    return Stream<List<int>>.value(_body).listen(
      onData,
      onError: onError,
      onDone: onDone,
      cancelOnError: cancelOnError,
    );
  }

  @override
  dynamic noSuchMethod(Invocation invocation) => super.noSuchMethod(invocation);
}

final class _FakeHttpClientRequest implements HttpClientRequest {
  _FakeHttpClientRequest({required this.uri, required this.onClose});

  @override
  final Uri uri;
  final void Function(_RecordedHttpRequest recorded) onClose;

  @override
  final _FakeHttpHeaders headers = _FakeHttpHeaders();

  @override
  bool followRedirects = true;

  @override
  int maxRedirects = 5;

  @override
  int contentLength = -1;

  @override
  bool persistentConnection = true;

  @override
  Future<HttpClientResponse> close() async {
    onClose(_RecordedHttpRequest(uri: uri, headers: headers.toFlatMap()));
    return _FakeHttpClientResponse(body: _onePixelPng);
  }

  @override
  dynamic noSuchMethod(Invocation invocation) => super.noSuchMethod(invocation);
}

final class _FakeHttpClient implements HttpClient {
  _FakeHttpClient({required this.requests});

  final List<_RecordedHttpRequest> requests;

  @override
  bool autoUncompress = true;

  @override
  Duration? connectionTimeout;

  @override
  Future<HttpClientRequest> getUrl(Uri url) async {
    return _FakeHttpClientRequest(uri: url, onClose: requests.add);
  }

  @override
  dynamic noSuchMethod(Invocation invocation) => super.noSuchMethod(invocation);
}

final class _RecordingDispatcher implements CapabilityDispatcher {
  final List<CapabilityRequest> requests = [];

  @override
  Future<CapabilityResult> dispatch(CapabilityRequest request) async {
    requests.add(request);
    return const CapabilityResult.ok(handledByModuleId: 'rossi');
  }
}

ThemeData _testTheme() => VenireTheme.build(
  brightness: Brightness.light,
  preset: VenirePalettePreset.ptiloSage,
);

Widget _wrapBox({
  required double width,
  required double height,
  required Widget child,
}) {
  return MaterialApp(
    theme: _testTheme(),
    home: Scaffold(
      body: Center(
        child: SizedBox(width: width, height: height, child: child),
      ),
    ),
  );
}

PtiloArtworkItem _makeArtwork({
  String previewUrl = '',
  List<String> pageUrls = const [],
  String sourceId = 'pixiv',
  Map<String, String> mediaHeaders = const {},
}) {
  return PtiloArtworkItem(
    id: '42',
    title: 'Test Work',
    translatedTitle: 'Test Work',
    artistId: 'artist:7',
    artistName: 'Tester',
    translatedArtistName: 'Tester',
    width: 900,
    height: 1200,
    pageCount: pageUrls.isNotEmpty ? pageUrls.length : 1,
    bookmarkCount: 10,
    tags: const ['tag'],
    topColor: const Color(0xFF334455),
    bottomColor: const Color(0xFF112233),
    artistStatus: const ArtistStatusSnapshot(
      state: ArtistRelationshipState.neutral,
    ),
    previewUrl: previewUrl,
    pageUrls: pageUrls,
    sourceId: sourceId,
    mediaHeaders: mediaHeaders,
  );
}

void main() {
  setUp(() {
    // Exercise the existing HTTP fallback and source header assertions.
    PtiloImageCacheCoordinator.instance.resetForTest(
      directory: () => throw const FileSystemException('read-only'),
    );
    PaintingBinding.instance.imageCache.clear();
    PaintingBinding.instance.imageCache.clearLiveImages();
  });

  tearDown(() {
    PtiloImageCacheCoordinator.instance.resetForTest();
    PaintingBinding.instance.imageCache.clear();
    PaintingBinding.instance.imageCache.clearLiveImages();
  });

  group('Feed cards & reader pipeline integration', () {
    testWidgets(
      'PtiloOverlayArtworkCard 单卡优先使用 previewUrl、按卡片宽度计算 cacheWidth 且 Kotlin 失败回退带 Pixiv headers',
      (tester) async {
        tester.view.devicePixelRatio = 2.0;
        tester.view.physicalSize = const Size(1200, 1800);
        addTearDown(tester.view.reset);

        const preview = 'https://i.pximg.net/c/540x540_70/42_p0_master1200.jpg';
        const orig0 = 'https://i.pximg.net/img-original/42_p0.jpg';
        const orig1 = 'https://i.pximg.net/img-original/42_p1.jpg';
        final art = _makeArtwork(
          previewUrl: preview,
          pageUrls: const [orig0, orig1],
        );
        final transport = _FakeKotlinImageTransport(
          onFetchImage: (_) async => const PtiloBridgeResponse(
            id: '1',
            ok: false,
            error: PtiloBridgeError(code: 'ERR', message: 'cache miss'),
          ),
        );
        final client = PtiloCoreClient(transport: transport);
        final httpRequests = <_RecordedHttpRequest>[];
        debugNetworkImageHttpClientProvider = () =>
            _FakeHttpClient(requests: httpRequests);
        addTearDown(() => debugNetworkImageHttpClientProvider = null);

        final cue = BookmarkArtistCueStore();
        addTearDown(cue.dispose);

        await tester.pumpWidget(
          _wrapBox(
            width: 210,
            height: 280,
            child: PtiloOverlayArtworkCard(
              artwork: art,
              sourcePrefix: 'test',
              bookmarkCue: cue,
              bookmarked: false,
              favoriteTags: const {},
              blockedTags: const {},
              client: client,
              enableMultiCarousel: false,
              onOpenDetail: () {},
              onToggleBookmark: () {},
              onOpenArtist: () {},
            ),
          ),
        );
        await tester.pump();
        await tester.pump();

        expect(transport.fetchedUrls, [preview]);
        expect(httpRequests, hasLength(1));
        expect(httpRequests.single.uri.toString(), preview);
        expect(
          httpRequests.single.headers['referer'],
          'https://app-api.pixiv.net/',
        );
        final image = tester.widget<Image>(find.byType(Image));
        expect((image.image as ResizeImage).width, 420); // 210 * 2.0
      },
    );

    testWidgets('PtiloOverlayArtworkCard 启用多图轮播时首图优先 previewUrl，并保留多页标识', (
      tester,
    ) async {
      tester.view.devicePixelRatio = 2.0;
      tester.view.physicalSize = const Size(1200, 1800);
      addTearDown(tester.view.reset);

      const preview = 'https://img.pawchive.pw/thumbnail/data/ab/cd/abcd1.png';
      const orig0 = 'https://file.pawchive.pw/data/ab/cd/abcd1.png';
      const orig1 = 'https://file.pawchive.pw/data/ef/12/ef122.png';
      final art = _makeArtwork(
        previewUrl: preview,
        pageUrls: const [orig0, orig1],
        sourceId: 'pawchive',
        mediaHeaders: const {
          'Referer': 'https://pawchive.pw/',
          'User-Agent': 'Prisma/4.2.4-beta.2 Flutter local booru browser',
        },
      );
      final transport = _FakeKotlinImageTransport(
        onFetchImage: (_) async => throw StateError('should not invoke Kotlin'),
      );
      final client = PtiloCoreClient(transport: transport);
      final httpRequests = <_RecordedHttpRequest>[];
      debugNetworkImageHttpClientProvider = () =>
          _FakeHttpClient(requests: httpRequests);
      addTearDown(() => debugNetworkImageHttpClientProvider = null);

      final cue = BookmarkArtistCueStore();
      addTearDown(cue.dispose);

      await tester.pumpWidget(
        _wrapBox(
          width: 190,
          height: 260,
          child: PtiloOverlayArtworkCard(
            artwork: art,
            sourcePrefix: 'test',
            bookmarkCue: cue,
            bookmarked: false,
            favoriteTags: const {},
            blockedTags: const {},
            client: client,
            enableMultiCarousel: true,
            onOpenDetail: () {},
            onToggleBookmark: () {},
            onOpenArtist: () {},
          ),
        ),
      );
      await tester.pump();
      await tester.pump();

      expect(transport.fetchedUrls, isEmpty);
      expect(find.text('1/2P'), findsOneWidget);
      expect(httpRequests.any((r) => r.uri.toString() == preview), isTrue);
      expect(httpRequests.any((r) => r.uri.toString() == orig0), isFalse);
      for (final req in httpRequests) {
        expect(req.headers['referer'], 'https://pawchive.pw/');
        expect(
          req.headers['user-agent'],
          'Prisma/4.2.4-beta.2 Flutter local booru browser',
        );
      }
      final images = tester.widgetList<Image>(find.byType(Image)).toList();
      expect(images, isNotEmpty);
      expect((images.first.image as ResizeImage).width, 380); // 190 * 2.0
    });

    testWidgets(
      'handoffIllustToRossi 保留分页原图 pageUrls、传递有效 headers 并正确门控 Kotlin 缓存解析',
      (tester) async {
        final pixivArt = _makeArtwork(
          previewUrl: 'https://i.pximg.net/c/540x540_70/42_p0_master1200.jpg',
          pageUrls: const [
            'https://i.pximg.net/img-original/42_p0.jpg',
            'https://i.pximg.net/img-original/42_p1.jpg',
          ],
        );
        final pawchiveArt = _makeArtwork(
          previewUrl: 'https://img.pawchive.pw/thumbnail/data/ab/cd/abcd1.png',
          pageUrls: const [
            'https://file.pawchive.pw/data/ab/cd/abcd1.png',
            'https://file.pawchive.pw/data/ef/12/ef122.png',
          ],
          sourceId: 'pawchive',
          mediaHeaders: const {
            'Referer': 'https://pawchive.pw/',
            'User-Agent': 'Prisma/4.2.4-beta.2 Flutter local booru browser',
          },
        );

        final transport = _FakeKotlinImageTransport(
          onFetchImage: (_) async => const PtiloBridgeResponse(
            id: '1',
            ok: false,
            error: PtiloBridgeError(code: 'ERR', message: 'fail'),
          ),
        );
        final client = PtiloCoreClient(transport: transport);
        final dispatcher = _RecordingDispatcher();

        await tester.pumpWidget(
          MaterialApp(
            theme: _testTheme(),
            home: Scaffold(
              body: Builder(
                builder: (context) => Column(
                  children: [
                    TextButton(
                      onPressed: () => handoffIllustToRossi(
                        context: context,
                        dispatcher: dispatcher,
                        art: pixivArt,
                        client: client,
                        page: 1,
                      ),
                      child: const Text('handoff-pixiv'),
                    ),
                    TextButton(
                      onPressed: () => handoffIllustToRossi(
                        context: context,
                        dispatcher: dispatcher,
                        art: pawchiveArt,
                        client: client,
                        page: 0,
                      ),
                      child: const Text('handoff-pawchive'),
                    ),
                  ],
                ),
              ),
            ),
          ),
        );

        await tester.tap(find.text('handoff-pixiv'));
        await tester.pump();
        await tester.tap(find.text('handoff-pawchive'));
        await tester.pump();

        expect(dispatcher.requests, hasLength(2));
        final pixivReq = dispatcher.requests[0] as OpenMediaRequest;
        expect(pixivReq.pageUrls, pixivArt.resolvedMediaUrls);
        expect(pixivReq.initialPage, 1);
        expect(pixivReq.coverUrl, pixivArt.cardThumbnailUrl);
        expect(pixivReq.headers, PtiloAsyncImage.pixivHeaders);
        expect(
          await tester.runAsync(
            () => pixivReq.imageFileResolver!(pixivArt.resolvedMediaUrls.first),
          ),
          isNull,
        );
        expect(transport.fetchedUrls, [pixivArt.resolvedMediaUrls.first]);

        final pawReq = dispatcher.requests[1] as OpenMediaRequest;
        expect(pawReq.pageUrls, pawchiveArt.resolvedMediaUrls);
        expect(pawReq.coverUrl, pawchiveArt.cardThumbnailUrl);
        expect(pawReq.headers, pawchiveArt.mediaHeaders);
        expect(
          await tester.runAsync(
            () =>
                pawReq.imageFileResolver!(pawchiveArt.resolvedMediaUrls.first),
          ),
          isNull,
        );
        expect(transport.fetchedUrls, hasLength(1));
        // Drain the handoff toast timer so no timer outlives the test.
        await tester.pump(const Duration(seconds: 3));
      },
    );

    testWidgets('PtiloMangaReaderView 保留分页原图 URL、透传 headers 且按显示宽度解码', (
      tester,
    ) async {
      tester.view.devicePixelRatio = 2.0;
      tester.view.physicalSize = const Size(800, 1200);
      addTearDown(tester.view.reset);

      final transport = _FakeKotlinImageTransport(
        onFetchImage: (_) async => throw StateError('should not invoke Kotlin'),
      );
      final client = PtiloCoreClient(transport: transport);
      final store = PtiloSettingsStore(client: client);
      addTearDown(store.dispose);

      const customHeaders = {'Referer': 'https://custom.reader/'};
      const pages = [
        'https://example.com/page0.png',
        'https://example.com/page1.png',
      ];
      final httpRequests = <_RecordedHttpRequest>[];
      debugNetworkImageHttpClientProvider = () =>
          _FakeHttpClient(requests: httpRequests);
      addTearDown(() => debugNetworkImageHttpClientProvider = null);

      await tester.pumpWidget(
        MaterialApp(
          theme: _testTheme(),
          home: SizedBox(
            width: 400,
            height: 600,
            child: PtiloMangaReaderView(
              title: 'Reader',
              pageUrls: pages,
              client: client,
              settingsStore: store,
              headers: customHeaders,
            ),
          ),
        ),
      );
      await tester.pump();

      expect(transport.fetchedUrls, isEmpty);
      expect(httpRequests, isNotEmpty);
      expect(httpRequests.first.uri.toString(), pages.first);
      expect(httpRequests.first.headers['referer'], 'https://custom.reader/');
      final image = tester.widget<Image>(find.byType(Image).first);
      expect((image.image as ResizeImage).width, 800); // 400 * 2.0
    });

    testWidgets(
      'PtiloMobileRankMiniCard 优先缩略图并透传 Pawchive Referer 与 User-Agent',
      (tester) async {
        tester.view.devicePixelRatio = 2.0;
        tester.view.physicalSize = const Size(1200, 1800);
        addTearDown(tester.view.reset);

        const preview = 'https://img.pawchive.pw/thumbnail/data/rank/1.png';
        const orig = 'https://file.pawchive.pw/data/rank/1.png';
        final art = _makeArtwork(
          previewUrl: preview,
          pageUrls: const [orig],
          sourceId: 'pawchive',
          mediaHeaders: const {
            'Referer': 'https://pawchive.pw/',
            'User-Agent': 'Prisma/4.2.4-beta.2 Flutter local booru browser',
          },
        );
        final transport = _FakeKotlinImageTransport(
          onFetchImage: (_) async =>
              throw StateError('should not invoke Kotlin'),
        );
        final client = PtiloCoreClient(transport: transport);
        final httpRequests = <_RecordedHttpRequest>[];
        debugNetworkImageHttpClientProvider = () =>
            _FakeHttpClient(requests: httpRequests);
        addTearDown(() => debugNetworkImageHttpClientProvider = null);

        await tester.pumpWidget(
          _wrapBox(
            width: 118,
            height: 150,
            child: PtiloMobileRankMiniCard(
              rank: 1,
              artwork: art,
              client: client,
              onTap: () {},
            ),
          ),
        );
        await tester.pump();

        expect(transport.fetchedUrls, isEmpty);
        expect(httpRequests, hasLength(1));
        expect(httpRequests.single.uri.toString(), preview);
        expect(httpRequests.single.headers['referer'], 'https://pawchive.pw/');
        expect(
          httpRequests.single.headers['user-agent'],
          'Prisma/4.2.4-beta.2 Flutter local booru browser',
        );
        final image = tester.widget<Image>(find.byType(Image));
        expect(
          (image.image as ResizeImage).width,
          280,
        ); // decodeLogicalWidth 140 * 2.0
      },
    );

    testWidgets(
      'PtiloBentoDetailView 详情页保留原图 resolvedMediaUrls 并完整透传 Pawchive 请求头',
      (tester) async {
        tester.view.devicePixelRatio = 2.0;
        tester.view.physicalSize = const Size(1280, 900);
        addTearDown(tester.view.reset);

        const preview = 'https://img.pawchive.pw/thumbnail/data/detail/1.png';
        const orig0 = 'https://file.pawchive.pw/data/detail/1.png';
        const orig1 = 'https://file.pawchive.pw/data/detail/2.png';
        final art = _makeArtwork(
          previewUrl: preview,
          pageUrls: const [orig0, orig1],
          sourceId: 'pawchive',
          mediaHeaders: const {
            'Referer': 'https://pawchive.pw/',
            'User-Agent': 'Prisma/4.2.4-beta.2 Flutter local booru browser',
          },
        );
        final controller = PtiloWorkspaceController(
          client: PtiloCoreClient(transport: LoopbackPtiloTransport()),
          sourceRegistry: ContentSourceRegistry(),
        );
        addTearDown(controller.dispose);

        final httpRequests = <_RecordedHttpRequest>[];
        debugNetworkImageHttpClientProvider = () =>
            _FakeHttpClient(requests: httpRequests);
        addTearDown(() => debugNetworkImageHttpClientProvider = null);

        await tester.pumpWidget(
          TranslationProvider(
            child: MaterialApp(
              theme: _testTheme(),
              home: Scaffold(
                body: PtiloBentoDetailView(
                  artwork: art,
                  controller: controller,
                  initialPage: 0,
                  onClose: () {},
                  onOpenArtwork: (_, {int page = 0}) {},
                  onOpenTagSearch: (_) {},
                  onHandoffToRossi: (_, {int page = 0}) {},
                ),
              ),
            ),
          ),
        );
        await tester.pump();
        await tester.pump();

        expect(httpRequests.any((r) => r.uri.toString() == orig0), isTrue);
        expect(httpRequests.any((r) => r.uri.toString() == preview), isFalse);
        for (final req in httpRequests.where(
          (r) => r.uri.toString() == orig0,
        )) {
          expect(req.headers['referer'], 'https://pawchive.pw/');
          expect(
            req.headers['user-agent'],
            'Prisma/4.2.4-beta.2 Flutter local booru browser',
          );
        }
      },
    );
  });
}
