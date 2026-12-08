import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_and_workspace_views.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:venire_design_system/venire_design_system.dart';

const _artist = 'artist:123';
const _workCount = 120;

PtiloWorkspaceController _artistController() {
  final controller = PtiloWorkspaceController(
    client: PtiloCoreClient(transport: LoopbackPtiloTransport()),
  );
  addTearDown(controller.dispose);
  controller.bubbles.openArtist(artistId: _artist, artistName: 'Artist');
  controller.artistIllustsCache[_artist] = List.generate(
    _workCount,
    (index) => PtiloArtworkItem(
      id: '${index + 1}',
      title: 'Work $index',
      translatedTitle: 'Work $index',
      artistId: _artist,
      artistName: 'Artist',
      translatedArtistName: 'Artist',
      width: 900,
      height: 1200,
      pageCount: 1,
      bookmarkCount: 1,
      tags: const ['Illustration'],
      topColor: Colors.blue,
      bottomColor: Colors.indigo,
      artistStatus: const ArtistStatusSnapshot(
        state: ArtistRelationshipState.neutral,
      ),
    ),
  );
  return controller;
}

Widget _host(PtiloWorkspaceController controller, {required double width}) {
  return TranslationProvider(
    child: MaterialApp(
      theme: VenireTheme.build(brightness: Brightness.light),
      home: Scaffold(
        body: Center(
          child: SizedBox(
            width: width,
            child: PtiloBubbleWorkspaceHost(
              controller: controller,
              onOpenDetail: (_) {},
            ),
          ),
        ),
      ),
    ),
  );
}

Finder _card(int index) => find.byWidgetPredicate(
  (widget) =>
      widget is PtiloOverlayArtworkCard && widget.artwork.id == '${index + 1}',
);

void main() {
  testWidgets('artist scroll keeps mounted cards and only builds a window', (
    tester,
  ) async {
    final controller = _artistController();
    await tester.pumpWidget(_host(controller, width: 400));
    await tester.pumpAndSettle();

    final scrollView = find.byType(CustomScrollView);
    final position = tester
        .state<ScrollableState>(
          find
              .descendant(of: scrollView, matching: find.byType(Scrollable))
              .first,
        )
        .position;
    final allCards = find.byType(PtiloOverlayArtworkCard);
    final retainedCard = tester.widget(_card(2));
    final widgetsPerFrame = <Widget>[];

    // Only the offset changes. Keep the same card in the cache window across
    // multiple frames and check widget identity (element reuse is not enough).
    for (var offset = 8.0; offset <= 96; offset += 8) {
      position.jumpTo(offset);
      await tester.pump();
      widgetsPerFrame.add(tester.widget(_card(2)));
    }
    expect(
      widgetsPerFrame.where((card) => identical(card, retainedCard)),
      hasLength(widgetsPerFrame.length),
    );
    expect(allCards.evaluate().length, lessThan(_workCount ~/ 2));

    // A longer scroll must still recycle the old cards and build later ones.
    position.jumpTo(2400);
    await tester.pumpAndSettle();
    expect(_card(2), findsNothing);
    expect(
      tester
          .widgetList<PtiloOverlayArtworkCard>(allCards)
          .any((card) => card.artwork.numericId > 12),
      isTrue,
    );
    expect(allCards.evaluate().length, lessThan(_workCount ~/ 2));
  });

  testWidgets(
    'artist columns use pane width and density, and tap opens detail',
    (tester) async {
      final controller = _artistController();
      // The pane is narrower than the desktop viewport; only its own width
      // (minus sliver padding) should determine the number of columns.
      await tester.pumpWidget(_host(controller, width: 400));
      await tester.pumpAndSettle();
      expect(tester.getTopLeft(_card(0)).dy, tester.getTopLeft(_card(1)).dy);
      expect(
        tester.getTopLeft(_card(2)).dy,
        greaterThan(tester.getTopLeft(_card(0)).dy),
      );

      await tester.pumpWidget(_host(controller, width: 560));
      await tester.pumpAndSettle();
      expect(tester.getTopLeft(_card(2)).dy, tester.getTopLeft(_card(0)).dy);

      controller.densityOffset = -1;
      await tester.pumpWidget(_host(controller, width: 560));
      await tester.pumpAndSettle();
      expect(
        tester.getTopLeft(_card(2)).dy,
        greaterThan(tester.getTopLeft(_card(0)).dy),
      );

      await tester.tap(_card(0));
      expect(controller.bubbles.activeWorkspace?.activeLocalDetailId, '1');
    },
  );
}
