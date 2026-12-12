import 'package:flutter/gestures.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/discover/ptilo_discover_view.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_widget_grid/venire_widget_grid.dart';

final _discoverPage = find.byKey(const ValueKey('ptilo_discover_page'));

void main() {
  testWidgets('one drag cannot scroll back to the top and refresh', (
    tester,
  ) async {
    final transport = await _pumpDiscover(tester);
    final position = _discoverPosition(tester);
    expect(position.maxScrollExtent, greaterThan(80));
    position.jumpTo(80);
    await tester.pump();

    final gesture = await _pullDown(tester, 540);
    await gesture.up();
    await tester.pumpAndSettle();
    expect(position.pixels, position.minScrollExtent);
    expect(transport.refreshRequests, 0);

    // Now a new gesture can deliberately refresh.
    final newGesture = await _pullDown(tester, 540);
    expect(transport.refreshRequests, 0);
    await newGesture.up();
    await tester.pumpAndSettle();
    expect(transport.refreshRequests, 1);
  }, variant: _platforms);

  testWidgets('normal scrolling and short pulls do not refresh', (
    tester,
  ) async {
    final transport = await _pumpDiscover(tester);
    final position = _discoverPosition(tester);
    await tester.drag(_discoverPage, const Offset(0, -180));
    await tester.pumpAndSettle();
    expect(position.pixels, greaterThan(position.minScrollExtent));

    position.jumpTo(position.minScrollExtent);
    await tester.pump();
    final gesture = await _pullDown(tester, 152);
    await gesture.up();
    await tester.pumpAndSettle();
    expect(transport.refreshRequests, 0);
  }, variant: _platforms);

  testWidgets('reversing a long pull before release cancels refresh', (
    tester,
  ) async {
    final transport = await _pumpDiscover(tester);
    final gesture = await _pullDown(tester, 540);
    await gesture.moveBy(const Offset(0, -450));
    await tester.pump();
    await gesture.up();
    await tester.pumpAndSettle();
    expect(transport.refreshRequests, 0);
  }, variant: _platforms);

  testWidgets('Discover derives medium layout from its local content width', (
    tester,
  ) async {
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = const Size(1600, 900);
    addTearDown(tester.view.resetDevicePixelRatio);
    addTearDown(tester.view.resetPhysicalSize);
    final controller = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: _RefreshTransport()),
    );
    addTearDown(controller.dispose);

    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: Align(
            alignment: Alignment.topLeft,
            child: SizedBox(
              width: 760,
              child: PtiloDiscoverView(
                controller: controller,
                onOpenDetail: (_, {page = 0}) {},
                onOpenArtist: (_, _) {},
                onOpenTagSearch: (_) {},
                onOpenRecommend: () {},
                onOpenRanking: () {},
                onOpenSearch: () {},
                onOpenQuickReview: () {},
                onOpenSettings: () {},
                onOpenLayoutPopover: (_) {},
              ),
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(
      tester
          .widget<SuperGrid>(
            find.byKey(const ValueKey('ptilo_discover_super_grid')),
          )
          .crossAxisCount,
      3,
    );
    // The same 1600dp window is deliberately hosting a 760dp content pane.
    // Medium mode must not render the expanded text label for the feed action.
    expect(find.text(t.ptilo.feed), findsNothing);
  }, variant: _platforms);

  testWidgets('desktop wheel scrolling back to the top does not refresh', (
    tester,
  ) async {
    final transport = await _pumpDiscover(tester);
    final position = _discoverPosition(tester);
    position.jumpTo(80);
    await tester.pump();

    for (var i = 0; i < 4; i++) {
      tester.binding.handlePointerEvent(
        PointerScrollEvent(
          position: tester.getCenter(_discoverPage),
          scrollDelta: const Offset(0, -160),
        ),
      );
      await tester.pump();
    }
    await tester.pumpAndSettle();
    expect(position.pixels, position.minScrollExtent);
    expect(transport.refreshRequests, 0);
  }, variant: const TargetPlatformVariant({TargetPlatform.macOS}));
}

const _platforms = TargetPlatformVariant({
  TargetPlatform.android,
  TargetPlatform.iOS,
  TargetPlatform.macOS,
});

Future<_RefreshTransport> _pumpDiscover(WidgetTester tester) async {
  tester.view.devicePixelRatio = 1;
  tester.view.physicalSize = const Size(400, 640);
  addTearDown(tester.view.resetDevicePixelRatio);
  addTearDown(tester.view.resetPhysicalSize);
  final transport = _RefreshTransport();
  final controller = PtiloWorkspaceController(
    client: PtiloCoreClient(transport: transport),
  );
  addTearDown(controller.dispose);
  await tester.pumpWidget(
    MaterialApp(
      home: Scaffold(
        body: PtiloDiscoverView(
          controller: controller,
          onOpenDetail: (_, {page = 0}) {},
          onOpenArtist: (_, _) {},
          onOpenTagSearch: (_) {},
          onOpenRecommend: () {},
          onOpenRanking: () {},
          onOpenSearch: () {},
          onOpenQuickReview: () {},
          onOpenSettings: () {},
          onOpenLayoutPopover: (_) {},
        ),
      ),
    ),
  );
  await tester.pumpAndSettle();
  return transport;
}

ScrollPosition _discoverPosition(WidgetTester tester) => tester
    .state<ScrollableState>(
      find
          .descendant(of: _discoverPage, matching: find.byType(Scrollable))
          .first,
    )
    .position;

Future<TestGesture> _pullDown(WidgetTester tester, int distance) async {
  final gesture = await tester.startGesture(
    tester.getCenter(_discoverPage),
    kind:
        Theme.of(tester.element(_discoverPage)).platform == TargetPlatform.macOS
        ? PointerDeviceKind.trackpad
        : PointerDeviceKind.touch,
  );
  for (var pulled = 0; pulled < distance; pulled += 8) {
    final step = (distance - pulled).clamp(0, 8).toDouble();
    await gesture.moveBy(Offset(0, step));
    await tester.pump(const Duration(milliseconds: 16));
  }
  return gesture;
}

final class _RefreshTransport implements PtiloCoreTransport {
  int refreshRequests = 0;

  @override
  bool get isConnected => true;

  @override
  String get transportName => 'refresh-test';

  @override
  Future<void> connect() async {}

  @override
  Future<void> disconnect() async {}

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    if (method == 'system.capabilities') {
      throw StateError(
        'Discover refresh cannot bootstrap the entire workspace',
      );
    }
    if (method == 'search.trending_tags') refreshRequests++;
    return PtiloBridgeResponse(id: method, ok: false);
  }
}
