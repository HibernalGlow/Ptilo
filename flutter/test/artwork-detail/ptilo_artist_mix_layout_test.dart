import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_and_workspace_views.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';

const _artist = 'artist:42';
const _booru = 'booru:danbooru:river';

final transport = _LayoutTransport();

Future<PtiloWorkspaceController> _mount(WidgetTester tester, Size size) async {
  transport.calls.clear();
  tester.view.physicalSize = size;
  tester.view.devicePixelRatio = 1;
  addTearDown(tester.view.resetPhysicalSize);
  addTearDown(tester.view.resetDevicePixelRatio);
  final c = PtiloWorkspaceController(
    client: PtiloCoreClient(transport: transport),
  );
  addTearDown(c.dispose);
  c.openArtistBubble(_artist, 'River');
  await tester.pumpWidget(
    TranslationProvider(
      child: MaterialApp(
        theme: VenireTheme.build(brightness: Brightness.light),
        home: Scaffold(
          body: ListenableBuilder(
            listenable: Listenable.merge([c, c.bubbles]),
            builder: (_, _) =>
                PtiloBubbleWorkspaceHost(controller: c, onOpenDetail: (_) {}),
          ),
        ),
      ),
    ),
  );
  await tester.pumpAndSettle();
  return c;
}

void main() {
  for (final size in const [Size(360, 780), Size(400, 890)]) {
    testWidgets('mixed feed controls fit at ${size.width.toInt()}dp', (
      tester,
    ) async {
      final c = await _mount(tester, size);
      expect(tester.takeException(), isNull);
      expect(c.artistMix(_artist).handles, hasLength(2));
      expect(c.artistMix(_artist).selected, {'42'});
      expect(c.isArtistMixActive(_artist), isFalse);
      Finder key(String k) => find.byKey(ValueKey(k));
      expect(key('ptilo_artist_mix_sources_$_artist'), findsOneWidget);
      expect(key('ptilo_artist_mix_search_$_artist'), findsNothing);
      // Opt into multi-site by tapping the external source toggle.
      await tester.tap(key('ptilo_artist_mix_source_$_booru'));
      await tester.pumpAndSettle();
      expect(c.isArtistMixActive(_artist), isTrue);
      expect(key('ptilo_artist_mix_search_$_artist'), findsOneWidget);
      final fav = key('ptilo_artist_mix_fav_$_artist');
      expect(fav, findsOneWidget);
      final rect = tester.getRect(fav);
      expect(rect.right, lessThanOrEqualTo(size.width));
      expect(rect.left, greaterThanOrEqualTo(0));
      // Resolve the feed's ScrollableState once: the search box that anchors
      // the lookup is disposed when it scrolls off screen.
      final feedState = tester.state<ScrollableState>(
        find
            .ancestor(
              of: key('ptilo_artist_mix_search_$_artist'),
              matching: find.byType(Scrollable),
            )
            .last,
      );
      expect(feedState.mounted, isTrue);
      final feedScrollable = find
          .descendant(
            of: find.byWidgetPredicate(
              (w) =>
                  w is CustomScrollView &&
                  w.key is PageStorageKey &&
                  '${(w.key! as PageStorageKey).value}'.startsWith(
                    'ptilo_artist_',
                  ),
            ),
            matching: find.byType(Scrollable),
          )
          .first;
      // Scrolling near the end auto-loads the next page with the cursor.
      for (var i = 0; i < 6; i++) {
        await tester.drag(feedScrollable, const Offset(0, -600));
        await tester.pumpAndSettle();
      }
      expect(
        transport.calls.where(
          (call) => call.$1 == 'artist.works' && call.$2['cursor'] == 'c1',
        ),
        isNotEmpty,
      );
      expect(tester.takeException(), isNull);
    });
  }
}

class _LayoutTransport implements PtiloCoreTransport {
  final calls = <(String, Map<String, Object?>)>[];
  @override
  String get transportName => 'rust-frb-artist-mix-layout';
  @override
  bool get isConnected => true;
  @override
  Future<void> connect() async {}
  @override
  Future<void> disconnect() async {}

  Map<String, Object?> _post(int i) => {
    'sourceId': 'danbooru',
    'nativeId': '$i',
    'title': 'Booru work $i with a fairly long title',
    'authorNativeId': 'river',
    'authorName': 'River',
    'tags': ['owl'],
    'width': 600,
    'height': 800,
    'alsoOn': i.isEven ? ['e621', 'gelbooru'] : <String>[],
  };

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    calls.add((method, params));
    final data = switch (method) {
      'user.workspace_bundle' => {
        'profile': {'id': 42, 'name': 'River', 'account': 'river'},
        'illusts': {'items': <Object?>[]},
      },
      'artist.resolve' => {
        'handles': [
          {'workspaceId': '42', 'engine': 'pixiv', 'confidence': 1.0},
          {'workspaceId': _booru, 'engine': 'danbooru', 'confidence': 0.9},
        ],
      },
      'artist.works' => {
        'items': [for (var i = 1; i <= 6; i++) _post(i)],
        'cursor': 'c1',
        'sources': [
          {'handle': _booru, 'state': 'ok'},
        ],
      },
      _ => <String, Object?>{'items': <Object?>[]},
    };
    return PtiloBridgeResponse(
      id: '1',
      ok: true,
      result: {'ok': true, 'data': data},
    );
  }
}
