import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/discover/ptilo_recommend_view.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_design_system/venire_design_system.dart';

void main() {
  testWidgets('Pawchive round trip retains the Pixiv recommendation viewport', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(1440, 900);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    final transport = _SavedFeedTransport();
    await tester.pumpWidget(
      TranslationProvider(
        child: MaterialApp(
          theme: VenireTheme.build(
            brightness: Brightness.light,
            preset: VenirePalettePreset.ptiloSage,
          ),
          home: PtiloInteractiveWorkspace(
            dispatcher: _Dispatcher(),
            client: PtiloCoreClient(transport: transport),
          ),
        ),
      ),
    );
    await _pumpWorkspace(tester);
    tester
        .widget<PtiloNavigationShell>(find.byType(PtiloNavigationShell))
        .onTabSelect(PtiloTab.recommend);
    await _pumpWorkspace(tester);

    final recommendView = find.byType(PtiloRecommendView);
    final controller = tester
        .widget<PtiloRecommendView>(recommendView)
        .controller;
    const kind = PtiloRecommendationType.illust;
    final feed = controller.recommendHistory.feed(kind);
    expect(feed.batchId, 'saved-before-site-switch');
    final artwork = controller.visibleFeedArtworks.first;
    expect(artwork.title, 'Saved Pixiv work 1');
    expect(artwork.artistName, 'Saved Pixiv artist');
    expect(artwork.previewUrl, 'https://i.pximg.net/saved-1.jpg');

    final scroll = find
        .descendant(
          of: find.byKey(const ValueKey('ptilo_recommend_page')),
          matching: find.byType(Scrollable),
        )
        .first;
    final position = tester.state<ScrollableState>(scroll).position;
    position.jumpTo(150);
    await _pumpWorkspace(tester);
    final savedOffset = position.pixels;
    expect(savedOffset, greaterThan(0));
    transport.methods.clear();

    await tester.tap(
      find.byKey(const ValueKey('venire_sidebar_ws_quick_pawchive')),
    );
    await _pumpWorkspace(tester);
    expect(controller.activeSearchSourceId, 'pawchive');
    expect(recommendView.hitTestable(), findsNothing);

    await tester.tap(
      find.byKey(const ValueKey('venire_sidebar_ws_quick_ptilo')),
    );
    await _pumpWorkspace(tester);
    expect(controller.activeSearchSourceId, 'pixiv');
    expect(recommendView.hitTestable(), findsOneWidget);
    expect(controller.recommendHistory.feed(kind), same(feed));
    expect(controller.visibleFeedArtworks.first, same(artwork));
    expect(tester.state<ScrollableState>(scroll).position.pixels, savedOffset);
    expect(
      transport.methods.where(
        (method) =>
            method.startsWith('recommendation_history.') ||
            method.startsWith('feed.') ||
            method.startsWith('ranking.') ||
            method.startsWith('booru.') ||
            method.startsWith('spotlight.'),
      ),
      isEmpty,
    );
    expect(tester.takeException(), isNull);
    await tester.pumpWidget(const SizedBox.shrink());
  });
}

// Eagerly retained offscreen surfaces can have ongoing loading animations.
Future<void> _pumpWorkspace(WidgetTester tester) async {
  await tester.pump();
  await tester.pump(const Duration(milliseconds: 400));
  await tester.pump();
}

final class _Dispatcher implements CapabilityDispatcher {
  @override
  Future<CapabilityResult> dispatch(CapabilityRequest request) async =>
      const CapabilityResult.ok(handledByModuleId: 'rossi');
}

final class _SavedFeedTransport implements PtiloCoreTransport {
  final _loopback = LoopbackPtiloTransport();
  final methods = <String>[];

  @override
  String get transportName => 'rust-frb-saved-feed-fixture';
  @override
  bool get isConnected => _loopback.isConnected;
  @override
  Future<void> connect() => _loopback.connect();
  @override
  Future<void> disconnect() => _loopback.disconnect();

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    methods.add(method);
    if (method != 'recommendation_history.feed') {
      return _loopback.invoke(method, params);
    }
    return PtiloBridgeResponse(
      id: 'saved-feed',
      ok: true,
      result: {
        'ok': true,
        'data': {
          'batchId': 'saved-before-site-switch',
          'items': [
            for (var id = 1; id <= 30; id++)
              {
                'id': 900000 + id,
                'title': 'Saved Pixiv work $id',
                'authorId': 42,
                'authorName': 'Saved Pixiv artist',
                'width': 900,
                'height': 1200,
                'previewUrl': 'https://i.pximg.net/saved-$id.jpg',
              },
          ],
        },
      },
    );
  }
}
