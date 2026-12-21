import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/core/ptilo_workspace_models.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/reader/ptilo_reader_handoff.dart';

final class _RecordingTransport implements PtiloCoreTransport {
  final _loopback = LoopbackPtiloTransport();
  final invokedMethods = <String>[];

  @override
  bool get isConnected => _loopback.isConnected;

  @override
  String get transportName => _loopback.transportName;

  @override
  Future<void> connect() => _loopback.connect();

  @override
  Future<void> disconnect() => _loopback.disconnect();

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?>? params,
  ]) {
    invokedMethods.add(method);
    return _loopback.invoke(method, params ?? const {});
  }
}

File _writeCachedExternalImage(
  Directory cacheDir,
  String url,
  Map<String, String> headers, {
  String ext = '.jpg',
}) {
  final key = PtiloImageCacheCoordinator.externalKey(url, headers);
  final file = File('${cacheDir.path}${Platform.pathSeparator}$key$ext');
  file.writeAsBytesSync(<int>[0xFF, 0xD8, 0xFF, 0xD9]);
  return file;
}

PtiloArtworkItem _booruArtwork({
  String id = 'danbooru:123456',
  String previewUrl = 'https://example.invalid/360x360/ab/cd/123456.jpg',
  String sampleUrl = 'https://example.invalid/sample/ab/cd/sample-123456.jpg',
  String originalUrl = 'https://example.invalid/original/ab/cd/123456.png',
  Map<String, String> mediaHeaders = const {
    'Referer': 'https://example.invalid/',
  },
}) => PtiloArtworkItem(
  id: id,
  sourceId: 'danbooru',
  title: 'Danbooru post',
  translatedTitle: '',
  artistId: 'danbooru:artist_1',
  artistName: 'artist_1',
  translatedArtistName: '',
  width: 1200,
  height: 1600,
  pageCount: 1,
  bookmarkCount: 0,
  tags: const ['1girl'],
  topColor: Colors.black,
  bottomColor: Colors.black,
  artistStatus: const ArtistStatusSnapshot(
    state: ArtistRelationshipState.neutral,
  ),
  previewUrl: previewUrl,
  sampleUrl: sampleUrl,
  pageUrls: [originalUrl],
  mediaHeaders: mediaHeaders,
);

void main() {
  late Directory tempDir;

  setUp(() {
    tempDir = Directory.systemTemp.createTempSync('ptilo_thumb_sync_test_');
    PtiloImageCacheCoordinator.instance.resetForTest(directory: () => tempDir);
  });

  tearDown(() {
    PtiloImageCacheCoordinator.instance.resetForTest();
    if (tempDir.existsSync()) {
      tempDir.deleteSync(recursive: true);
    }
  });

  test('Danbooru 移交阅读器时同步命中磁盘 sample 预览图缓存', () {
    final art = _booruArtwork();
    final cachedSample = _writeCachedExternalImage(
      tempDir,
      art.sampleUrl,
      art.mediaHeaders,
    );

    final request = buildPtiloMediaRequest(art: art);
    expect(request, isNotNull);
    expect(request!.pageThumbnailPaths[0], cachedSample.path);
    expect(request.coverUrl, art.sampleUrl);
  });

  test('收藏页空 headers 缓存的缩略图在详情带 Referer 移交时仍能同步命中', () {
    final art = _booruArtwork(sampleUrl: '');
    final cachedPreview = _writeCachedExternalImage(
      tempDir,
      art.previewUrl,
      const {},
    );

    final request = buildPtiloMediaRequest(art: art);
    expect(request, isNotNull);
    expect(request!.pageThumbnailPaths[0], cachedPreview.path);
  });

  test('thumbnailFileResolver 仅查本地缓存，未命中时不触发 RPC 也不发网络请求', () async {
    final transport = _RecordingTransport();
    final client = PtiloCoreClient(transport: transport);
    final art = _booruArtwork();

    final request = buildPtiloMediaRequest(art: art, client: client);
    expect(request, isNotNull);
    expect(request!.pageThumbnailPaths, isEmpty);
    expect(request.thumbnailFileResolver, isNotNull);

    final miss = await request.thumbnailFileResolver!(art.sampleUrl);
    expect(miss, isNull);
    expect(transport.invokedMethods, isEmpty);

    final cachedSample = _writeCachedExternalImage(
      tempDir,
      art.sampleUrl,
      const {},
    );
    final hit = await request.thumbnailFileResolver!(art.pageUrls.first);
    expect(hit, cachedSample.path);
    expect(transport.invokedMethods, isEmpty);
  });
}
