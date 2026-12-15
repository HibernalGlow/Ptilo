import 'dart:async';
import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/core/ptilo_workspace_models.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

final Uint8List _onePixelPng = base64Decode(
  'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk'
  'YPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==',
);

final class _FakeKotlinImageTransport implements PtiloCoreTransport {
  _FakeKotlinImageTransport({
    required this.onFetchImage,
    this.transportName = 'desktop-kotlin-ndjson-daemon',
  });

  final Future<PtiloBridgeResponse> Function(String url) onFetchImage;
  final List<String> fetchedUrls = [];

  @override
  final String transportName;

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
  _FakeHttpClientResponse({required this.statusCode, required Uint8List body})
    : _body = body;

  @override
  final int statusCode;
  final Uint8List _body;

  @override
  int get contentLength => statusCode == HttpStatus.ok ? _body.length : 0;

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
    final stream = statusCode == HttpStatus.ok
        ? Stream<List<int>>.value(_body)
        : const Stream<List<int>>.empty();
    return stream.listen(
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
  _FakeHttpClientRequest({
    required this.uri,
    required this.onClose,
    required this.statusCodeProvider,
  });

  @override
  final Uri uri;
  final void Function(_RecordedHttpRequest recorded) onClose;
  final int Function(Uri uri) statusCodeProvider;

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
    final code = statusCodeProvider(uri);
    return _FakeHttpClientResponse(statusCode: code, body: _onePixelPng);
  }

  @override
  dynamic noSuchMethod(Invocation invocation) => super.noSuchMethod(invocation);
}

final class _FakeHttpClient implements HttpClient {
  _FakeHttpClient({
    required this.requests,
    int Function(Uri uri)? statusCodeProvider,
  }) : _statusCodeProvider = statusCodeProvider ?? ((_) => HttpStatus.ok);

  final List<_RecordedHttpRequest> requests;
  final int Function(Uri uri) _statusCodeProvider;

  @override
  bool autoUncompress = true;

  @override
  Duration? connectionTimeout;

  @override
  Future<HttpClientRequest> getUrl(Uri url) async {
    return _FakeHttpClientRequest(
      uri: url,
      onClose: requests.add,
      statusCodeProvider: _statusCodeProvider,
    );
  }

  @override
  dynamic noSuchMethod(Invocation invocation) => super.noSuchMethod(invocation);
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
  );
}

void main() {
  setUp(() {
    // Exercise NetworkImage fallback when external disk storage is unavailable.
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

  group('PtiloArtworkItem cardThumbnailUrl vs resolvedMediaUrls', () {
    test('卡片优先返回 previewUrl，多图详情/阅读器继续返回 resolvedMediaUrls', () {
      final item = _makeArtwork(
        previewUrl: 'https://img.pawchive.pw/thumbnail/data/ab/cd/abcd1.png',
        pageUrls: const [
          'https://file.pawchive.pw/data/ab/cd/abcd1.png',
          'https://file.pawchive.pw/data/ef/12/ef122.png',
        ],
      );

      expect(
        item.cardThumbnailUrl,
        'https://img.pawchive.pw/thumbnail/data/ab/cd/abcd1.png',
      );
      expect(item.cardCarouselUrls, const [
        'https://img.pawchive.pw/thumbnail/data/ab/cd/abcd1.png',
        'https://file.pawchive.pw/data/ef/12/ef122.png',
      ]);
      expect(item.resolvedMediaUrls, const [
        'https://file.pawchive.pw/data/ab/cd/abcd1.png',
        'https://file.pawchive.pw/data/ef/12/ef122.png',
      ]);
    });

    test('previewUrl 为空或空白时，卡片缩略图回退到 resolvedMediaUrls 首项', () {
      final item = _makeArtwork(
        previewUrl: '   ',
        pageUrls: const [
          '',
          'https://i.pximg.net/img-original/9001_p0.jpg',
          'https://i.pximg.net/img-original/9001_p1.jpg',
        ],
      );

      expect(
        item.cardThumbnailUrl,
        'https://i.pximg.net/img-original/9001_p0.jpg',
      );
      expect(item.resolvedMediaUrls, const [
        'https://i.pximg.net/img-original/9001_p0.jpg',
        'https://i.pximg.net/img-original/9001_p1.jpg',
      ]);
    });

    test('无 pageUrls 时二者均回退 previewUrl；均为空时返回空串与空列表', () {
      final previewOnly = _makeArtwork(
        previewUrl: 'https://i.pximg.net/c/540x540_70/9001_p0_master1200.jpg',
      );
      expect(
        previewOnly.cardThumbnailUrl,
        'https://i.pximg.net/c/540x540_70/9001_p0_master1200.jpg',
      );
      expect(previewOnly.resolvedMediaUrls, const [
        'https://i.pximg.net/c/540x540_70/9001_p0_master1200.jpg',
      ]);

      final empty = _makeArtwork(previewUrl: '', pageUrls: const ['  ', '']);
      expect(empty.cardThumbnailUrl, isEmpty);
      expect(empty.resolvedMediaUrls, isEmpty);
    });

    test('fromSummary 保留缩略图供卡片优先选择，同时保留多图 pageUrls', () {
      const summary = PtiloIllustSummary(
        id: 1001,
        title: 'Summary Work',
        authorId: 77,
        authorName: 'Artist',
        width: 1200,
        height: 1600,
        pageCount: 2,
        totalBookmarks: 320,
        previewUrl: 'https://i.pximg.net/c/540x540_70/1001_p0_master1200.jpg',
        pageUrls: [
          'https://i.pximg.net/img-original/1001_p0.jpg',
          'https://i.pximg.net/img-original/1001_p1.jpg',
        ],
      );
      final item = PtiloArtworkItem.fromSummary(
        summary,
        followedArtistIds: const {},
        bookmarkedIds: const {},
        mutedTags: const {},
      );

      expect(
        item.cardThumbnailUrl,
        'https://i.pximg.net/c/540x540_70/1001_p0_master1200.jpg',
      );
      expect(item.resolvedMediaUrls, const [
        'https://i.pximg.net/img-original/1001_p0.jpg',
        'https://i.pximg.net/img-original/1001_p1.jpg',
      ]);
    });
  });

  group('PtiloAsyncImage cacheWidth, routing & fallback', () {
    test('computeCacheWidth 正确处理边界与 devicePixelRatio', () {
      expect(PtiloAsyncImage.computeCacheWidth(200, 2.0), 400);
      expect(PtiloAsyncImage.computeCacheWidth(180.1, 2.0), 361);
      expect(PtiloAsyncImage.computeCacheWidth(0.4, 1.0), 1);
      expect(PtiloAsyncImage.computeCacheWidth(double.infinity, 2.0), isNull);
      expect(PtiloAsyncImage.computeCacheWidth(double.nan, 2.0), isNull);
      expect(PtiloAsyncImage.computeCacheWidth(0, 2.0), isNull);
      expect(PtiloAsyncImage.computeCacheWidth(-50, 2.0), isNull);
      expect(PtiloAsyncImage.computeCacheWidth(200, 0), isNull);
    });

    testWidgets(
      'Pixiv + Kotlin media.fetch_image 成功时渲染 Image.file 并按布局宽度计算 cacheWidth',
      (tester) async {
        tester.view.devicePixelRatio = 2.5;
        tester.view.physicalSize = const Size(1200, 1800);
        addTearDown(tester.view.reset);

        final tempDir = Directory.systemTemp.createTempSync('ptilo_img_ok_');
        addTearDown(() => tempDir.deleteSync(recursive: true));
        final localFile = File('${tempDir.path}/pixiv_9001.png')
          ..writeAsBytesSync(_onePixelPng);

        const url = 'https://i.pximg.net/c/540x540_70/9001_p0_master1200.jpg';
        final transport = _FakeKotlinImageTransport(
          onFetchImage: (requestedUrl) async => PtiloBridgeResponse(
            id: '1',
            ok: true,
            result: {
              'url': requestedUrl,
              'path': localFile.path,
              'cached': true,
            },
          ),
        );
        final client = PtiloCoreClient(transport: transport);
        final httpRequests = <_RecordedHttpRequest>[];
        debugNetworkImageHttpClientProvider = () =>
            _FakeHttpClient(requests: httpRequests);
        addTearDown(() => debugNetworkImageHttpClientProvider = null);

        await tester.runAsync(() async {
          await tester.pumpWidget(
            _wrapBox(
              width: 240,
              height: 320,
              child: PtiloAsyncImage(url: url, client: client),
            ),
          );
          await PtiloImageCacheCoordinator.instance.resolveToLocalPath(
            client,
            url,
          );
        });
        await tester.pump();
        await tester.pump(const Duration(milliseconds: 220));

        expect(transport.fetchedUrls, [url]);
        expect(httpRequests, isEmpty);

        final image = tester.widget<Image>(find.byType(Image));
        expect(image.image, isA<ResizeImage>());
        final resized = image.image as ResizeImage;
        expect(resized.width, 600); // 240 * 2.5
        expect(resized.imageProvider, isA<FileImage>());
        expect((resized.imageProvider as FileImage).file.path, localFile.path);
      },
    );

    testWidgets('并发请求相同 Pixiv URL 时对 media.fetch_image 去重', (tester) async {
      tester.view.devicePixelRatio = 2.0;
      tester.view.physicalSize = const Size(1200, 1800);
      addTearDown(tester.view.reset);

      final tempDir = Directory.systemTemp.createTempSync('ptilo_img_dedup_');
      addTearDown(() => tempDir.deleteSync(recursive: true));
      final localFile = File('${tempDir.path}/dedup.png')
        ..writeAsBytesSync(_onePixelPng);

      const url = 'https://i.pximg.net/c/540x540_70/777_p0_master1200.jpg';
      late final Completer<PtiloBridgeResponse> gate;
      final transport = _FakeKotlinImageTransport(
        onFetchImage: (_) => gate.future,
      );
      final client = PtiloCoreClient(transport: transport);

      await tester.runAsync(() async {
        gate = Completer<PtiloBridgeResponse>();
        await tester.pumpWidget(
          MaterialApp(
            theme: _testTheme(),
            home: Scaffold(
              body: Row(
                children: [
                  SizedBox(
                    width: 120,
                    height: 160,
                    child: PtiloAsyncImage(url: url, client: client),
                  ),
                  SizedBox(
                    width: 200,
                    height: 160,
                    child: PtiloAsyncImage(url: ' $url ', client: client),
                  ),
                ],
              ),
            ),
          ),
        );
        await tester.pump();
        expect(transport.fetchedUrls, hasLength(1));

        gate.complete(
          PtiloBridgeResponse(
            id: '1',
            ok: true,
            result: {'url': url, 'path': localFile.path, 'cached': false},
          ),
        );
        await PtiloImageCacheCoordinator.instance.resolveToLocalPath(
          client,
          url,
        );
      });
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 220));

      expect(transport.fetchedUrls, hasLength(1));
      final images = tester.widgetList<Image>(find.byType(Image)).toList();
      expect(images, hasLength(2));
      expect((images[0].image as ResizeImage).width, 240);
      expect((images[1].image as ResizeImage).width, 400);
    });

    testWidgets(
      'Kotlin 缓存失败后，Pixiv 自动尝试带正确 headers 的 Image.network 与 cacheWidth',
      (tester) async {
        tester.view.devicePixelRatio = 2.0;
        tester.view.physicalSize = const Size(1200, 1800);
        addTearDown(tester.view.reset);

        const url = 'https://i.pximg.net/c/540x540_70/888_p0_master1200.jpg';
        final transport = _FakeKotlinImageTransport(
          onFetchImage: (_) async => const PtiloBridgeResponse(
            id: '1',
            ok: false,
            error: PtiloBridgeError(
              code: 'FETCH_FAILED',
              message: 'ECH download failed',
            ),
          ),
        );
        final client = PtiloCoreClient(transport: transport);
        final httpRequests = <_RecordedHttpRequest>[];
        debugNetworkImageHttpClientProvider = () =>
            _FakeHttpClient(requests: httpRequests);
        addTearDown(() => debugNetworkImageHttpClientProvider = null);

        await tester.pumpWidget(
          _wrapBox(
            width: 180,
            height: 240,
            child: PtiloAsyncImage(url: url, client: client, allowRetry: true),
          ),
        );
        await tester.pump();
        await tester.pump();

        expect(transport.fetchedUrls, [url]);
        expect(httpRequests, hasLength(1));
        expect(httpRequests.single.uri.toString(), url);
        expect(
          httpRequests.single.headers['referer'],
          'https://app-api.pixiv.net/',
        );
        expect(
          httpRequests.single.headers['user-agent'],
          'PixivAndroidApp/5.0.234 (Android 11; Pixel 5)',
        );

        final image = tester.widget<Image>(find.byType(Image));
        expect(image.image, isA<ResizeImage>());
        final resized = image.image as ResizeImage;
        expect(resized.width, 360); // 180 * 2.0
        expect(resized.imageProvider, isA<NetworkImage>());
        final net = resized.imageProvider as NetworkImage;
        expect(net.headers, PtiloAsyncImage.pixivHeaders);
        expect(find.byIcon(Icons.refresh_rounded), findsNothing);
      },
    );

    testWidgets('Kotlin 返回不存在的本地路径时同样自动回退到带 Pixiv headers 的 Image.network', (
      tester,
    ) async {
      tester.view.devicePixelRatio = 1.5;
      tester.view.physicalSize = const Size(1200, 1800);
      addTearDown(tester.view.reset);

      const url = 'https://i.pximg.net/c/540x540_70/889_p0_master1200.jpg';
      final transport = _FakeKotlinImageTransport(
        onFetchImage: (requestedUrl) async => PtiloBridgeResponse(
          id: '1',
          ok: true,
          result: {
            'url': requestedUrl,
            'path': '/nonexistent/path/889.png',
            'cached': false,
          },
        ),
      );
      final client = PtiloCoreClient(transport: transport);
      final httpRequests = <_RecordedHttpRequest>[];
      debugNetworkImageHttpClientProvider = () =>
          _FakeHttpClient(requests: httpRequests);
      addTearDown(() => debugNetworkImageHttpClientProvider = null);

      await tester.runAsync(() async {
        await tester.pumpWidget(
          _wrapBox(
            width: 201,
            height: 240,
            child: PtiloAsyncImage(url: url, client: client),
          ),
        );
        await PtiloImageCacheCoordinator.instance.resolveToLocalPath(
          client,
          url,
        );
      });
      await tester.pump();
      await tester.pump();

      expect(transport.fetchedUrls, [url]);
      expect(httpRequests, hasLength(1));
      expect(
        httpRequests.single.headers['referer'],
        'https://app-api.pixiv.net/',
      );
      final image = tester.widget<Image>(find.byType(Image));
      expect((image.image as ResizeImage).width, 302); // (201 * 1.5).ceil()
    });

    testWidgets(
      'Pawchive 与自定义 headers 保持直连 Flutter Image.network 路径且不走 Kotlin',
      (tester) async {
        tester.view.devicePixelRatio = 2.0;
        tester.view.physicalSize = const Size(1200, 1800);
        addTearDown(tester.view.reset);

        final transport = _FakeKotlinImageTransport(
          onFetchImage: (_) async =>
              throw StateError('should not invoke Kotlin'),
        );
        final client = PtiloCoreClient(transport: transport);
        final httpRequests = <_RecordedHttpRequest>[];
        debugNetworkImageHttpClientProvider = () =>
            _FakeHttpClient(requests: httpRequests);
        addTearDown(() => debugNetworkImageHttpClientProvider = null);

        const pawchiveUrl =
            'https://img.pawchive.pw/thumbnail/data/ab/cd/abcd1.png';
        const customUrl = 'https://i.pximg.net/img-original/999_p0.jpg';
        const customHeaders = {
          'Referer': 'https://custom.example/',
          'X-Custom-Auth': 'token-123',
        };

        await tester.pumpWidget(
          MaterialApp(
            theme: _testTheme(),
            home: Scaffold(
              body: Row(
                children: [
                  SizedBox(
                    width: 150,
                    height: 200,
                    child: PtiloAsyncImage(url: pawchiveUrl, client: client),
                  ),
                  SizedBox(
                    width: 160,
                    height: 200,
                    child: PtiloAsyncImage(
                      url: customUrl,
                      client: client,
                      headers: customHeaders,
                    ),
                  ),
                ],
              ),
            ),
          ),
        );
        await tester.pump();
        await tester.pump();

        expect(transport.fetchedUrls, isEmpty);
        expect(httpRequests, hasLength(2));

        final pawReq = httpRequests.firstWhere(
          (r) => r.uri.toString() == pawchiveUrl,
        );
        expect(pawReq.headers['referer'], 'https://pawchive.pw/');
        expect(
          pawReq.headers['user-agent'],
          'Prisma/4.2.4-beta.2 Flutter local booru browser',
        );

        final customReq = httpRequests.firstWhere(
          (r) => r.uri.toString() == customUrl,
        );
        expect(customReq.headers['referer'], 'https://custom.example/');
        expect(customReq.headers['x-custom-auth'], 'token-123');

        final images = tester.widgetList<Image>(find.byType(Image)).toList();
        expect(images, hasLength(2));
        expect((images[0].image as ResizeImage).width, 300);
        expect((images[1].image as ResizeImage).width, 320);
      },
    );

    testWidgets('Kotlin 与网络均失败时显示重试，点击重试后重新发起加载并成功', (tester) async {
      tester.view.devicePixelRatio = 2.0;
      tester.view.physicalSize = const Size(1200, 1800);
      addTearDown(tester.view.reset);

      const url = 'https://i.pximg.net/c/540x540_70/555_p0_master1200.jpg';
      final transport = _FakeKotlinImageTransport(
        onFetchImage: (_) async => const PtiloBridgeResponse(
          id: '1',
          ok: false,
          error: PtiloBridgeError(code: 'ERR', message: 'fail'),
        ),
      );
      final client = PtiloCoreClient(transport: transport);
      final httpRequests = <_RecordedHttpRequest>[];
      var statusCode = HttpStatus.internalServerError;
      debugNetworkImageHttpClientProvider = () => _FakeHttpClient(
        requests: httpRequests,
        statusCodeProvider: (_) => statusCode,
      );
      addTearDown(() => debugNetworkImageHttpClientProvider = null);

      await tester.pumpWidget(
        _wrapBox(
          width: 140,
          height: 200,
          child: PtiloAsyncImage(url: url, client: client, allowRetry: true),
        ),
      );
      await tester.pump();
      await tester.pump();
      await tester.pump();

      expect(transport.fetchedUrls, hasLength(1));
      expect(httpRequests, hasLength(1));
      final retry = find.byWidgetPredicate(
        (w) => w is IconButton && w.icon is GlyphIcon,
      );
      expect(retry, findsOneWidget);

      statusCode = HttpStatus.ok;
      await tester.tap(retry);
      await tester.pump();
      await tester.pump();
      await tester.pump();

      expect(transport.fetchedUrls, hasLength(2));
      expect(httpRequests, hasLength(2));
      expect(retry, findsNothing);
    });

    testWidgets('在途 Kotlin 请求完成前切换 URL，旧结果不会覆盖新图片', (tester) async {
      tester.view.devicePixelRatio = 2.0;
      tester.view.physicalSize = const Size(1200, 1800);
      addTearDown(tester.view.reset);

      final tempDir = Directory.systemTemp.createTempSync('ptilo_img_race_');
      addTearDown(() => tempDir.deleteSync(recursive: true));
      final staleFile = File('${tempDir.path}/stale.png')
        ..writeAsBytesSync(_onePixelPng);

      const oldUrl = 'https://i.pximg.net/c/540x540_70/111_p0_master1200.jpg';
      const newUrl = 'https://img.pawchive.pw/thumbnail/data/11/22/1122.png';
      final oldGate = Completer<PtiloBridgeResponse>();
      final transport = _FakeKotlinImageTransport(
        onFetchImage: (_) => oldGate.future,
      );
      final client = PtiloCoreClient(transport: transport);
      final httpRequests = <_RecordedHttpRequest>[];
      debugNetworkImageHttpClientProvider = () =>
          _FakeHttpClient(requests: httpRequests);
      addTearDown(() => debugNetworkImageHttpClientProvider = null);

      await tester.pumpWidget(
        _wrapBox(
          width: 180,
          height: 240,
          child: PtiloAsyncImage(url: oldUrl, client: client),
        ),
      );
      await tester.pump();

      await tester.pumpWidget(
        _wrapBox(
          width: 180,
          height: 240,
          child: PtiloAsyncImage(url: newUrl, client: client),
        ),
      );
      await tester.pump();

      oldGate.complete(
        PtiloBridgeResponse(
          id: '1',
          ok: true,
          result: {'url': oldUrl, 'path': staleFile.path, 'cached': false},
        ),
      );
      await tester.pump();

      final image = tester.widget<Image>(find.byType(Image));
      final resized = image.image as ResizeImage;
      expect(resized.imageProvider, isA<NetworkImage>());
      expect((resized.imageProvider as NetworkImage).url, newUrl);
      expect(httpRequests.single.uri.toString(), newUrl);
    });

    testWidgets(
      'android-kotlin-method-channel 同样走 Kotlin 缓存并在失败时回退 Pixiv Image.network',
      (tester) async {
        tester.view.devicePixelRatio = 2.0;
        tester.view.physicalSize = const Size(1200, 1800);
        addTearDown(tester.view.reset);

        const url = 'https://i.pximg.net/c/540x540_70/321_p0_master1200.jpg';
        final transport = _FakeKotlinImageTransport(
          transportName: 'android-kotlin-method-channel',
          onFetchImage: (_) async => throw StateError('channel unavailable'),
        );
        final client = PtiloCoreClient(transport: transport);
        final httpRequests = <_RecordedHttpRequest>[];
        debugNetworkImageHttpClientProvider = () =>
            _FakeHttpClient(requests: httpRequests);
        addTearDown(() => debugNetworkImageHttpClientProvider = null);

        await tester.pumpWidget(
          _wrapBox(
            width: 120,
            height: 120,
            child: Center(
              child: PtiloAvatarImage(
                url: url,
                name: 'Ptilopsis',
                client: client,
                size: 32,
              ),
            ),
          ),
        );
        await tester.pump();
        await tester.pump();

        expect(transport.fetchedUrls, [url]);
        expect(httpRequests, hasLength(1));
        expect(
          httpRequests.single.headers['referer'],
          'https://app-api.pixiv.net/',
        );
        final image = tester.widget<Image>(find.byType(Image));
        expect((image.image as ResizeImage).width, 64); // avatar 32 * 2.0
      },
    );

    testWidgets(
      '离线或无 Kotlin 守护进程时 Pixiv 直连带 headers 的 Image.network，且随布局宽度更新 cacheWidth',
      (tester) async {
        tester.view.devicePixelRatio = 2.0;
        tester.view.physicalSize = const Size(1200, 1800);
        addTearDown(tester.view.reset);

        const url = 'https://i.pximg.net/c/540x540_70/444_p0_master1200.jpg';
        final httpRequests = <_RecordedHttpRequest>[];
        debugNetworkImageHttpClientProvider = () =>
            _FakeHttpClient(requests: httpRequests);
        addTearDown(() => debugNetworkImageHttpClientProvider = null);

        await tester.pumpWidget(
          _wrapBox(
            width: 150,
            height: 220,
            child: const PtiloAsyncImage(url: url, client: null),
          ),
        );
        await tester.pump();

        expect(httpRequests, hasLength(1));
        expect(
          httpRequests.single.headers['referer'],
          'https://app-api.pixiv.net/',
        );
        expect(
          (tester.widget<Image>(find.byType(Image)).image as ResizeImage).width,
          300,
        );

        await tester.pumpWidget(
          _wrapBox(
            width: 250,
            height: 220,
            child: const PtiloAsyncImage(url: url, client: null),
          ),
        );
        await tester.pump();

        expect(
          (tester.widget<Image>(find.byType(Image)).image as ResizeImage).width,
          500,
        );
      },
    );

    testWidgets(
      'Kotlin 缓存失败冷却期内重建组件直接回退 Image.network 不重复打爆守护进程，evictUrl 后允许重试',
      (tester) async {
        tester.view.devicePixelRatio = 2.0;
        tester.view.physicalSize = const Size(1200, 1800);
        addTearDown(tester.view.reset);

        const url = 'https://i.pximg.net/c/540x540_70/919_p0_master1200.jpg';
        final transport = _FakeKotlinImageTransport(
          onFetchImage: (_) async => const PtiloBridgeResponse(
            id: '1',
            ok: false,
            error: PtiloBridgeError(code: 'ERR', message: 'fail'),
          ),
        );
        final client = PtiloCoreClient(transport: transport);
        final httpRequests = <_RecordedHttpRequest>[];
        debugNetworkImageHttpClientProvider = () =>
            _FakeHttpClient(requests: httpRequests);
        addTearDown(() => debugNetworkImageHttpClientProvider = null);

        await tester.pumpWidget(
          _wrapBox(
            width: 180,
            height: 240,
            child: PtiloAsyncImage(
              key: const ValueKey('first'),
              url: url,
              client: client,
            ),
          ),
        );
        await tester.pump();
        await tester.pump();
        expect(transport.fetchedUrls, hasLength(1));

        // 模拟 SliverMasonryGrid 滚动回收后重建同 URL 卡片
        await tester.pumpWidget(
          _wrapBox(
            width: 180,
            height: 240,
            child: PtiloAsyncImage(
              key: const ValueKey('second'),
              url: url,
              client: client,
            ),
          ),
        );
        await tester.pump();
        expect(transport.fetchedUrls, hasLength(1));
        expect(
          (tester.widget<Image>(find.byType(Image)).image as ResizeImage)
              .imageProvider,
          isA<NetworkImage>(),
        );

        // 显式驱逐冷却后重新尝试 Kotlin 缓存
        PtiloImageCacheCoordinator.instance.evictUrl(url);
        await tester.pumpWidget(
          _wrapBox(
            width: 180,
            height: 240,
            child: PtiloAsyncImage(
              key: const ValueKey('third'),
              url: url,
              client: client,
            ),
          ),
        );
        await tester.pump();
        expect(transport.fetchedUrls, hasLength(2));
      },
    );
  });
}
