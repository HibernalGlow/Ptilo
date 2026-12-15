import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/core/ptilo_native_drag.dart';
import 'package:ptilo_flutter/core/ptilo_workspace_models.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:venire_native_drag_drop/venire_native_drag_drop.dart';

class _StubTransport implements PtiloCoreTransport {
  @override
  String get transportName => 'stub';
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
  ]) async => throw UnimplementedError();
}

PtiloCoreClient _client() => PtiloCoreClient(transport: _StubTransport());

PtiloArtworkItem _artwork({
  String id = '42',
  String sourceId = 'pixiv',
  PtiloMediaLens media = PtiloMediaLens.illust,
  List<String> pageUrls = const [],
}) {
  return PtiloArtworkItem(
    id: id,
    title: 'Test Work',
    translatedTitle: 'Test Work',
    artistId: 'artist:7',
    artistName: 'Tester',
    translatedArtistName: 'Tester',
    width: 900,
    height: 1200,
    pageCount: 1,
    bookmarkCount: 10,
    tags: const ['tag'],
    topColor: const Color(0xFF334455),
    bottomColor: const Color(0xFF112233),
    artistStatus: const ArtistStatusSnapshot(
      state: ArtistRelationshipState.neutral,
    ),
    pageUrls: pageUrls,
    sourceId: sourceId,
    mediaType: media,
  );
}

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  setUp(() => debugDefaultTargetPlatformOverride = TargetPlatform.macOS);
  tearDown(() => debugDefaultTargetPlatformOverride = null);

  const original =
      'https://i.pximg.net/img-original/img/2024/01/01/00/00/00/42_p0.png';

  test('valid pixiv original is delivered as a link plus lazy file', () {
    final payload = artworkDragPayload(
      _artwork(pageUrls: const [original]),
      _client(),
    );
    expect(payload, isNotNull);
    expect(payload!.url.toString(), 'https://www.pixiv.net/artworks/42');
    expect(payload.name, '42_p0.png');
    expect(payload.provideFile, isNotNull);
    expect(payload.text, isNull);
  });

  test('thumbnail or unknown host only exports the public link', () {
    final thumb = artworkDragPayload(
      _artwork(
        pageUrls: const [
          'https://i.pximg.net/c/540x540_70/img-master/img/2024/42_p0_master1200.jpg',
        ],
      ),
      _client(),
    );
    expect(thumb!.url.toString(), 'https://www.pixiv.net/artworks/42');
    expect(thumb.provideFile, isNull);
    expect(thumb.name, isNull);
    expect(thumb.image, isNull);
  });

  test('novel and non pixiv sources are not draggable', () {
    expect(
      artworkDragPayload(
        _artwork(pageUrls: const [original], media: PtiloMediaLens.novel),
        _client(),
      ),
      isNull,
    );
    expect(
      artworkDragPayload(
        _artwork(sourceId: 'danbooru', pageUrls: const [original]),
        _client(),
      ),
      isNull,
    );
    expect(artworkDragPayload(_artwork(id: 'not-a-number'), null), isNull);
  });

  test('without a client the link remains available', () {
    final payload = artworkDragPayload(
      _artwork(pageUrls: const [original]),
      null,
    );
    expect(payload!.url, isNotNull);
    expect(payload.provideFile, isNull);
  });

  test('completed downloads expose the local file, others do not', () {
    final child = const SizedBox.shrink();
    final completed = wrapDownloadDrag('completed', '/tmp/a.png', child);
    expect(completed, isA<NativeDragSource>());
    expect((completed as NativeDragSource).payload.file?.path, '/tmp/a.png');
    expect(wrapDownloadDrag('running', '/tmp/a.png', child), same(child));
    expect(wrapDownloadDrag('completed', ' ', child), same(child));
  });

  test('unsupported platforms return the original widget', () {
    debugDefaultTargetPlatformOverride = TargetPlatform.linux;
    final child = const SizedBox.shrink();
    expect(
      wrapArtworkDrag(_artwork(pageUrls: const [original]), null, child),
      same(child),
    );
  });
}
