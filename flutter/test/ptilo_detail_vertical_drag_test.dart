import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_illust_modes.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_presentation.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

const _canvasKey = ValueKey('ptilo_detail_canvas_gesture_zone');
const _collapseKey = ValueKey('ptilo_detail_unified_collapse_pill');
PtiloArtworkItem _artwork(List<String> tags) => PtiloArtworkItem(
  id: '202',
  title: 'Vertical gesture artwork',
  translatedTitle: 'Vertical gesture artwork',
  artistId: 'artist:123',
  artistName: 'Artist',
  translatedArtistName: 'Artist',
  width: 1000,
  height: 1480,
  pageCount: 1,
  bookmarkCount: 10,
  tags: tags,
  topColor: Colors.teal,
  bottomColor: Colors.green,
  artistStatus: ArtistStatusSnapshot(state: ArtistRelationshipState.neutral),
  previewUrl: 'https://example.invalid/drag-test.jpg',
);

Future<void> _mountDetail(
  WidgetTester tester, {
  VoidCallback? onRead,
  List<String> tags = const ['Illustration'],
}) async {
  tester.view.devicePixelRatio = 2;
  tester.view.physicalSize = const Size(840, 1640);
  addTearDown(tester.view.reset);
  final controller = PtiloWorkspaceController(
    client: PtiloCoreClient(transport: LoopbackPtiloTransport()),
  );
  addTearDown(controller.dispose);
  await tester.pumpWidget(
    TranslationProvider(
      child: MaterialApp(
        theme: VenireTheme.build(brightness: Brightness.light),
        home: Scaffold(
          body: PtiloIllustInspectorPane(
            artwork: _artwork(tags),
            controller: controller,
            presentationStyle: PtiloDetailPresentationStyle.floatingCenter,
            sidebarSide: PtiloDetailSidebarSide.right,
            sidebarPinned: false,
            isPhone: true,
            onChangeStyle: (_, _) {},
            onTogglePinned: () {},
            onClose: () {},
            onOpenArtwork: (_) {},
            onOpenArtist: () {},
            onOpenTagSearch: (_) {},
            onOpenReader: (_) => onRead?.call(),
          ),
        ),
      ),
    ),
  );
  await tester.pumpAndSettle();
}

void main() {
  testWidgets(
    'detail image decode width is stable across vertical drag frames',
    (tester) async {
      await _mountDetail(tester);
      final canvas = find.byKey(_canvasKey);
      final image = find.descendant(of: canvas, matching: find.byType(Image));
      int? decodeWidth() =>
          (tester.widget<Image>(image).image as ResizeImage).width;
      final originalWidth = tester.getSize(canvas).width;
      final originalDecodeWidth = decodeWidth();
      expect(originalDecodeWidth, isNotNull);
      final originalImage = tester.widget<Image>(image);

      final drag = await tester.startGesture(tester.getCenter(canvas));
      for (var i = 0; i < 5; i++) {
        await drag.moveBy(const Offset(0, -18));
        await tester.pump(const Duration(milliseconds: 16));
        expect(decodeWidth(), originalDecodeWidth);
        expect(tester.widget<Image>(image), same(originalImage));
      }
      expect(tester.getSize(canvas).width, lessThan(originalWidth));
      await drag.cancel();
      await tester.pumpAndSettle();
      expect(tester.getSize(canvas).width, originalWidth);
    },
  );

  testWidgets('main image can reverse a vertical drag after fading out', (
    tester,
  ) async {
    var reads = 0;
    await _mountDetail(tester, onRead: () => reads++);
    final canvas = find.byKey(_canvasKey);
    final originalRect = tester.getRect(canvas);
    final drag = await tester.startGesture(originalRect.center);
    for (var i = 0; i < 16; i++) {
      await drag.moveBy(const Offset(0, -20));
      await tester.pump(const Duration(milliseconds: 16));
    }
    expect(find.byKey(_collapseKey), findsOneWidget);
    expect(canvas, findsNothing);
    // Reverse without lifting. Layout changes must not dispose the gesture
    // recognizer when the image is temporarily invisible.
    for (var i = 0; i < 12; i++) {
      await drag.moveBy(const Offset(0, 20));
      await tester.pump(const Duration(milliseconds: 16));
      if (i == 1) expect(canvas, findsOneWidget);
    }
    expect(tester.getRect(canvas), originalRect);
    expect(find.byKey(_collapseKey), findsNothing);
    await drag.up();
    await tester.pumpAndSettle();
    expect(reads, 0);
    await tester.tap(canvas);
    expect(reads, 1);
  });

  testWidgets('open panel scrolls before handing a top-edge pull to canvas', (
    tester,
  ) async {
    await _mountDetail(
      tester,
      tags: List.generate(24, (i) => 'Illustration technique tag $i'),
    );
    final canvas = find.byKey(_canvasKey);
    await tester.drag(canvas, const Offset(0, -220));
    await tester.pumpAndSettle();
    expect(find.byKey(_collapseKey), findsOneWidget);
    expect(canvas, findsNothing);

    final scrollable = find
        .byWidgetPredicate(
          (w) => w is Scrollable && w.axisDirection == AxisDirection.down,
        )
        .first;
    final position = tester.state<ScrollableState>(scrollable).position;
    expect(position.maxScrollExtent, greaterThan(0));
    final start = tester.getTopLeft(scrollable) + const Offset(125, 45);
    await tester.dragFrom(start + const Offset(0, 185), const Offset(0, -130));
    await tester.pumpAndSettle();
    expect(position.pixels, greaterThan(position.minScrollExtent));
    expect(canvas, findsNothing);

    await tester.dragFrom(start, const Offset(0, 400));
    await tester.pumpAndSettle();
    expect(position.pixels, position.minScrollExtent);
    expect(canvas, findsNothing);

    Future<TestGesture> pullFromTop() async {
      final pull = await tester.startGesture(start);
      for (var i = 0; i < 5; i++) {
        await pull.moveBy(const Offset(0, 20));
        await tester.pump(const Duration(milliseconds: 16));
      }
      expect(canvas, findsOneWidget);
      expect(position.pixels, position.minScrollExtent);
      return pull;
    }

    final cancelledPull = await pullFromTop();
    await cancelledPull.cancel();
    await tester.pumpAndSettle();
    expect(canvas, findsNothing);

    final pull = await pullFromTop();
    for (var i = 0; i < 7; i++) {
      await pull.moveBy(const Offset(0, 20));
      await tester.pump(const Duration(milliseconds: 16));
    }
    await pull.up();
    await tester.pumpAndSettle();
    expect(find.byKey(_collapseKey), findsNothing);
  });
}
