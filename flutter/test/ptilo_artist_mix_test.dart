import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

const _artist = 'artist:42';
const _pixiv = '42';
const _booru = 'booru:danbooru:river';

PtiloWorkspaceController _controller(_MixTransport t) {
  final c = PtiloWorkspaceController(client: PtiloCoreClient(transport: t));
  addTearDown(c.dispose);
  return c;
}

Future<void> _settle() => Future<void>.delayed(Duration.zero);

void main() {
  test(
    'resolve keeps confident handles and auto-loads the first page',
    () async {
      final t = _MixTransport();
      final c = _controller(t);
      await c.resolveArtistIdentity(_artist, name: 'River');
      await _settle();
      final mix = c.artistMix(_artist);
      expect(mix.handles, [_pixiv, _booru]);
      expect(mix.selected, {_pixiv, _booru});
      final works = t.paramsFor('artist.works').single;
      expect(works['handles'], containsAll([_pixiv, _booru]));
      expect(works['limit'], 30);
      expect(works.containsKey('cursor'), isFalse);
      expect(mix.items.map((a) => a.title), contains('Booru one'));
      expect(mix.alsoOn.values.single, ['e621']);
      expect(mix.cursor, 'c1');
      expect(mix.sourceStates[_booru], 'ok');
    },
  );

  test('load more sends the cursor and appends', () async {
    final t = _MixTransport();
    final c = _controller(t);
    await c.resolveArtistIdentity(_artist);
    await _settle();
    final before = c.artistMix(_artist).items.length;
    await c.loadArtistMix(_artist, more: true);
    expect(t.paramsFor('artist.works').last['cursor'], 'c1');
    final mix = c.artistMix(_artist);
    expect(mix.items.length, greaterThan(before));
    expect(mix.cursor, isNull);
    // Exhausted: no further request.
    await c.loadArtistMix(_artist, more: true);
    expect(t.paramsFor('artist.works'), hasLength(2));
  });

  test('long-press focus narrows to one source and restores', () async {
    final t = _MixTransport();
    final c = _controller(t);
    await c.resolveArtistIdentity(_artist);
    await _settle();
    c.toggleArtistMixFocus(_artist, _booru);
    await _settle();
    expect(c.artistMix(_artist).focused, _booru);
    expect(t.paramsFor('artist.works').last['handles'], [_booru]);
    c.toggleArtistMixFocus(_artist, _booru);
    await _settle();
    expect(c.artistMix(_artist).focused, isNull);
    expect(c.artistMix(_artist).selected, {_pixiv, _booru});
  });

  test('sort and query reload; favorites-only filters locally', () async {
    final t = _MixTransport();
    final c = _controller(t);
    await c.resolveArtistIdentity(_artist);
    await _settle();
    c.setArtistMixOptions(_artist, sort: 'popular', query: ' owl ');
    await _settle();
    final last = t.paramsFor('artist.works').last;
    expect(last['sort'], 'popular');
    expect(last['query'], 'owl');
    final calls = t.paramsFor('artist.works').length;
    c.setArtistMixOptions(_artist, favoritesOnly: true);
    await _settle();
    expect(c.artistMixVisible(_artist), isEmpty);
    // Page changes never hit the backend.
    c.setArtistMixOptions(_artist, page: 2);
    expect(t.paramsFor('artist.works').length, calls + 1);
  });
}

class _MixTransport implements PtiloCoreTransport {
  final calls = <(String, Map<String, Object?>)>[];

  @override
  String get transportName => 'rust-frb-artist-mix-fixture';
  @override
  bool get isConnected => true;
  @override
  Future<void> connect() async {}
  @override
  Future<void> disconnect() async {}

  Iterable<Map<String, Object?>> paramsFor(String m) =>
      calls.where((c) => c.$1 == m).map((c) => c.$2);

  static Map<String, Object?> _post(
    String id,
    String title, {
    List<String>? also,
  }) => {
    'sourceId': 'danbooru',
    'nativeId': id,
    'title': title,
    'authorNativeId': 'river',
    'authorName': 'River',
    'tags': ['owl'],
    'pageUrls': ['https://example.test/$id.jpg'],
    'previewUrl': 'https://example.test/$id.jpg',
    'alsoOn': also ?? <String>[],
  };

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    calls.add((method, params));
    final data = switch (method) {
      'artist.resolve' => {
        'handles': [
          {'workspaceId': _pixiv, 'engine': 'pixiv', 'confidence': 1.0},
          {'workspaceId': _booru, 'engine': 'danbooru', 'confidence': 0.9},
          {
            'workspaceId': 'booru:e621:maybe',
            'engine': 'e621',
            'confidence': 0.3,
          },
        ],
      },
      'artist.works' =>
        params['cursor'] == null
            ? {
                'items': [
                  _post('1', 'Booru one', also: ['e621']),
                ],
                'cursor': 'c1',
                'sources': [
                  {'handle': _booru, 'state': 'ok'},
                ],
              }
            : {
                'items': [_post('2', 'Booru two')],
                'cursor': null,
                'sources': [
                  {'handle': _booru, 'state': 'ok'},
                ],
              },
      _ => <String, Object?>{},
    };
    return PtiloBridgeResponse(
      id: '1',
      ok: true,
      result: {'ok': true, 'data': data},
    );
  }
}
