import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/workspace/ptilo_external_work_mapper.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

class _RecordingTransport implements PtiloCoreTransport {
  final List<(String, Map<String, Object?>)> calls = [];
  final Map<String, Object?> Function(String method, Map<String, Object?> params)
  onInvoke;

  _RecordingTransport(this.onInvoke);

  @override
  String get transportName => 'rust-frb-booru-artist-fixture';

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
    calls.add((method, Map<String, Object?>.from(params)));
    return PtiloBridgeResponse(
      id: '1',
      ok: true,
      result: {'ok': true, 'data': onInvoke(method, params)},
    );
  }
}

void main() {
  group('mapPtiloRustExternalItems artist scoping', () {
    final registry = ContentSourceRegistry();

    test('never fabricates site or engine name as a fake artist', () {
      final works = mapPtiloRustExternalItems(
        registry,
        [
          {
            'id': '1001',
            'sourceId': 'gelbooru',
            'authorId': 'gelbooru',
            'authorName': 'gelbooru',
            'previewUrl': 'https://example.test/1001.jpg',
          },
          {
            'id': '1002',
            'sourceId': 'safebooru',
            'authorId': 'safebooru',
            'authorName': 'safebooru',
            'previewUrl': 'https://example.test/1002.jpg',
          },
          {
            'id': '1003',
            'sourceId': 'yandere',
            'authorId': 'moebooru',
            'authorName': 'unknown_artist',
            'previewUrl': 'https://example.test/1003.jpg',
          },
        ],
        fallbackSourceId: 'gelbooru',
        fallbackDisplayName: 'Gelbooru',
      );

      expect(works, hasLength(3));
      for (final w in works) {
        expect(
          w.artistId,
          isEmpty,
          reason: '${w.sourceId} should not fabricate artistId',
        );
        expect(
          w.artistName,
          isEmpty,
          reason: '${w.sourceId} should not fabricate artistName',
        );
      }
    });

    test(
      'preserves canonical site key instead of collapsing onto shared engine',
      () {
        final works = mapPtiloRustExternalItems(
          registry,
          [
            {
              'id': '2001',
              'sourceId': 'gelbooru',
              'authorNativeId': 'wlop',
              'authorName': 'wlop',
              'previewUrl': 'https://example.test/2001.jpg',
            },
            {
              'id': '2002',
              'sourceId': 'safebooru',
              'authorNativeId': 'wlop',
              'authorName': 'wlop',
              'previewUrl': 'https://example.test/2002.jpg',
            },
            {
              'id': '2003',
              'sourceId': 'rule34',
              'authorNativeId': 'wlop',
              'authorName': 'wlop',
              'previewUrl': 'https://example.test/2003.jpg',
            },
            {
              'id': '2004',
              'sourceId': 'yandere',
              'authorNativeId': 'kantoku',
              'authorName': 'kantoku',
              'previewUrl': 'https://example.test/2004.jpg',
            },
            {
              'id': '2005',
              'sourceId': 'konachan',
              'authorNativeId': 'kantoku',
              'authorName': 'kantoku',
              'previewUrl': 'https://example.test/2005.jpg',
            },
            {
              'id': '2006',
              'sourceId': 'kemono',
              'creatorService': 'fanbox',
              'authorNativeId': '9988',
              'authorName': 'creator9988',
              'previewUrl': 'https://example.test/2006.jpg',
            },
          ],
          fallbackSourceId: 'gelbooru',
          fallbackDisplayName: 'Gelbooru',
        );

        expect(works.map((w) => w.artistId).toList(), [
          'booru:gelbooru:wlop',
          'booru:safebooru:wlop',
          'booru:rule34:wlop',
          'booru:yandere:kantoku',
          'booru:konachan:kantoku',
          'booru:kemono:fanbox:9988',
        ]);
      },
    );
  });

  group('loadArtistWorkspace for external Booru sites', () {
    test(
      'loads non-Danbooru artist works preserving sourceId, mediaHeaders, and pagination',
      () async {
        final transport = _RecordingTransport((method, params) {
          if (method == 'booru.search') {
            final page = params['page'] as int? ?? 1;
            return {
              'items': [
                {
                  'id': page == 1 ? '5001' : '5002',
                  'nativeId': page == 1 ? '5001' : '5002',
                  'sourceId': params['sourceId'],
                  'title': '#${page == 1 ? 5001 : 5002}',
                  'authorNativeId': 'kantoku',
                  'authorName': 'kantoku',
                  'previewUrl': 'https://example.test/p$page.jpg',
                  'sampleUrl': 'https://example.test/s$page.jpg',
                  'originalUrl': 'https://example.test/o$page.png',
                  'mediaHeaders': {'Referer': 'https://example.test/'},
                  'tags': ['kantoku', '1girl'],
                },
              ],
              'hasNextPage': page == 1,
            };
          }
          return {};
        });
        final controller = PtiloWorkspaceController(
          client: PtiloCoreClient(transport: transport),
        );
        addTearDown(controller.dispose);

        await controller.loadArtistWorkspace('booru:yandere:kantoku');

        final page1 =
            controller.artistIllustsCache['booru:yandere:kantoku'] ?? const [];
        expect(page1, hasLength(1));
        expect(page1.first.id, '5001');
        expect(page1.first.sourceId, 'yandere');
        expect(page1.first.artistId, 'booru:yandere:kantoku');
        expect(page1.first.mediaHeaders['Referer'], 'https://example.test/');
        expect(page1.first.sampleUrl, 'https://example.test/s1.jpg');
        expect(
          controller.artistIllustsNextCursorCache['booru:yandere:kantoku'],
          '2',
        );

        await controller.loadMoreArtistIllustrations('booru:yandere:kantoku');

        final combined =
            controller.artistIllustsCache['booru:yandere:kantoku'] ?? const [];
        expect(combined.map((e) => e.id).toList(), ['5001', '5002']);
        expect(
          controller.artistIllustsNextCursorCache['booru:yandere:kantoku'],
          isNull,
        );
      },
    );
  });
}
