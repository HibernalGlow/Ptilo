import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/core/ptilo_workspace_models.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 多站点适配回归：作品 / 画师屏蔽仅作用于 Pixiv，外部同号作品不被误伤（审计第 12 项）。
const _mutedId = 123456;

final class _FakeMuteTransport implements PtiloCoreTransport {
  final List<List<Map<String, Object?>>> sentPayloads = [];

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
    if (method == 'mute.filter_works') {
      final items = [
        for (final e in (params['items'] as List? ?? const []))
          Map<String, Object?>.from(e as Map),
      ];
      sentPayloads.add(items);
      // 模拟 Rust is_work_muted：按裸数字 id 匹配屏蔽集合。
      final kept = [
        for (final e in items)
          if (e['id'] != _mutedId) e,
      ];
      return PtiloBridgeResponse(
        id: '1',
        ok: true,
        result: {
          'data': {'items': kept},
        },
      );
    }
    return const PtiloBridgeResponse(id: '1', ok: true, result: {});
  }
}

PtiloArtworkItem _art(String id, String sourceId) => PtiloArtworkItem(
  id: id,
  title: '$sourceId-$id',
  translatedTitle: '$sourceId-$id',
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
  sourceId: sourceId,
);

void main() {
  test('Rust 屏蔽过滤：Pixiv 同号被隐藏，外部同号与非数字 id 作品各自保留', () async {
    final transport = _FakeMuteTransport();
    final controller = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: transport),
    );
    addTearDown(controller.dispose);

    final items = [
      _art('$_mutedId', 'pixiv'),
      _art('$_mutedId', 'danbooru'),
      _art('svc:1:abc', 'pawchive'),
      _art('svc:2:def', 'pawchive'),
    ];
    final kept = await controller.filterArtworksWithRustMute('discover', items);

    expect(
      kept.map((a) => a.title).toList(),
      ['danbooru-$_mutedId', 'pawchive-svc:1:abc', 'pawchive-svc:2:def'],
    );
    final sent = transport.sentPayloads.single;
    expect(sent[0]['id'], _mutedId, reason: 'Pixiv 传真实作品号');
    expect(sent[1]['id'], 0, reason: '外部来源作品号传 0');
    expect(sent[1]['authorId'], 0, reason: '外部来源画师号传 0');
    expect(sent.map((e) => e['idx']).toList(), [0, 1, 2, 3]);
  });

  test('Flutter 侧 isArtworkMuted 仅对 Pixiv 生效', () {
    final controller = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: _FakeMuteTransport()),
    );
    addTearDown(controller.dispose);
    controller.mutedWorkIds.add(_mutedId);

    expect(controller.isArtworkMuted(_art('$_mutedId', 'pixiv')), isTrue);
    expect(controller.isArtworkMuted(_art('$_mutedId', 'danbooru')), isFalse);
  });
}
