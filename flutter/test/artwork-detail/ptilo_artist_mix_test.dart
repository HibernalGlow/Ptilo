import 'dart:async';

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
    'resolve keeps confident handles and defaults Pixiv workspace to Pixiv-only',
    () async {
      final t = _MixTransport();
      final c = _controller(t);
      await c.resolveArtistIdentity(_artist, name: 'River');
      await _settle();
      final mix = c.artistMix(_artist);
      expect(mix.handles, [_pixiv, _booru]);
      expect(mix.selected, {_pixiv});
      expect(c.isArtistMixActive(_artist), isFalse);
      expect(t.paramsFor('artist.works'), isEmpty);

      // Opting into multi-site loads external works and merges Pixiv cache even
      // when handle is bare numeric `42` while cache key is `artist:42`.
      c.setArtistMixSelection(_artist, {_pixiv, _booru});
      await _settle();
      await _settle();
      expect(c.isArtistMixActive(_artist), isTrue);
      final works = t.paramsFor('artist.works').single;
      expect(works['handles'], containsAll([_pixiv, _booru]));
      expect(works['limit'], 30);
      expect(works.containsKey('cursor'), isFalse);
      expect(
        mix.items.map((a) => a.title),
        containsAll(['Pixiv one', 'Booru one']),
      );
      expect(mix.alsoOn.values.single, ['e621']);
      expect(mix.cursor, 'c1');
      expect(mix.sourceStates[_booru], 'ok');
    },
  );

  test(
    'unchecking external sites restores Pixiv-only immediately and drops stale in-flight mix replies',
    () async {
      final gate = Completer<void>();
      final t = _MixTransport(worksGate: gate);
      final c = _controller(t);
      await c.resolveArtistIdentity(_artist, name: 'River');
      await _settle();

      // Enable multi-site; artist.works stays in flight behind `gate`.
      c.setArtistMixSelection(_artist, {_pixiv, _booru});
      await _settle();
      expect(c.isArtistMixActive(_artist), isTrue);
      expect(c.artistMix(_artist).loading, isTrue);

      // User immediately unchecks the external site while the mix call is still pending.
      c.setArtistMixSelection(_artist, {_pixiv});
      expect(c.isArtistMixActive(_artist), isFalse);
      expect(c.artistMix(_artist).loading, isFalse);
      expect(c.artistMix(_artist).items, isEmpty);

      // Completing the stale in-flight reply must NOT re-populate external works.
      gate.complete();
      await _settle();
      await _settle();
      expect(c.isArtistMixActive(_artist), isFalse);
      expect(c.artistMix(_artist).items, isEmpty);
      expect(c.artistIllustsCache[_artist], isNotEmpty);
    },
  );

  test(
    'jumping from an external artist to Pixiv resets prior multi-site selection to Pixiv-only',
    () async {
      final t = _MixTransport();
      final c = _controller(t);
      await c.resolveArtistIdentity(_artist, name: 'River');
      c.setArtistMixSelection(_artist, {_pixiv, _booru});
      await _settle();
      expect(c.isArtistMixActive(_artist), isTrue);

      c.openPixivForExternalArtist(
        _booru,
        displayName: 'River',
        explicitPixivUserId: _pixiv,
      );
      await _settle();
      expect(c.artistMix(_artist).selected, {_pixiv});
      expect(c.isArtistMixActive(_artist), isFalse);
      expect(c.artistMix(_artist).items, isEmpty);
    },
  );

  test('load more sends the cursor and appends', () async {
    final t = _MixTransport();
    final c = _controller(t);
    await c.resolveArtistIdentity(_artist);
    c.setArtistMixSelection(_artist, {_pixiv, _booru});
    await _settle();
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
    c.setArtistMixSelection(_artist, {_pixiv, _booru});
    await _settle();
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
    c.setArtistMixSelection(_artist, {_pixiv, _booru});
    await _settle();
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
  _MixTransport({this.worksGate});

  final Completer<void>? worksGate;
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
    if (method == 'artist.works' && worksGate != null) {
      await worksGate!.future;
    }
    final data = switch (method) {
      'user.workspace_bundle' => {
        'profile': {'id': 42, 'name': 'River', 'account': 'river'},
        'illusts': {
          'items': [
            {
              'id': 9001,
              'title': 'Pixiv one',
              'userId': 42,
              'userName': 'River',
              'width': 800,
              'height': 1000,
              'pageCount': 1,
              'totalBookmarks': 10,
              'tags': ['owl'],
              'previewUrl': 'https://example.test/p1.jpg',
            },
          ],
        },
      },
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
