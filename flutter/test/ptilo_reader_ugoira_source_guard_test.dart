import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/core/ptilo_workspace_models.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/reader/ptilo_reader_handoff.dart';

/// 多站点适配回归：外部作品的数字 nativeId 不得被改写为 Pixiv 动图地址（审计第 13 项）。
final class _FakeLiveDaemonTransport implements PtiloCoreTransport {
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
  ]) async => const PtiloBridgeResponse(id: '1', ok: true, result: {});
}

PtiloArtworkItem _ugoira({required String sourceId}) => PtiloArtworkItem(
  id: '123456',
  title: 't',
  translatedTitle: 't',
  artistId: 'artist:1',
  artistName: 'a',
  translatedArtistName: 'a',
  width: 600,
  height: 800,
  pageCount: 1,
  bookmarkCount: 0,
  tags: const [],
  topColor: Colors.black,
  bottomColor: Colors.black,
  artistStatus: const ArtistStatusSnapshot(
    state: ArtistRelationshipState.neutral,
  ),
  pageUrls: const ['https://cdn.example.org/123456.gif'],
  mediaType: PtiloMediaLens.ugoira,
  sourceId: sourceId,
);

void main() {
  final client = PtiloCoreClient(transport: _FakeLiveDaemonTransport());

  test('前置条件：假 transport 被识别为在线守护进程', () {
    expect(client.isLiveKotlinDaemon, isTrue);
  });

  test('Pixiv 动图经 Rust 解析为动图地址', () {
    final req = buildPtiloMediaRequest(
      art: _ugoira(sourceId: 'pixiv'),
      client: client,
    );
    expect(req, isNotNull);
    expect(req!.pageUrls, [ptiloUgoiraPageUrl(123456)]);
  });

  test('同号外部作品不被改写为 Pixiv 动图地址', () {
    final req = buildPtiloMediaRequest(
      art: _ugoira(sourceId: 'danbooru'),
      client: client,
    );
    expect(req, isNotNull);
    expect(req!.pageUrls, ['https://cdn.example.org/123456.gif']);
  });
}
