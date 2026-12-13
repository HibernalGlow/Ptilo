import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';

PtiloArtworkItem artwork(int id, {bool previews = true}) {
  final dto = PtiloIllustSummary.fromJson({
    'id': id,
    'title': 'Work $id',
    'authorName': 'Illustrator',
    'pageCount': 3,
    'previewUrl': 'https://i.pximg.net/cover/$id.jpg',
    'pageUrls': [
      for (var i = 0; i < 3; i++) 'https://i.pximg.net/original/${id}_$i.png',
    ],
    if (previews)
      'pagePreviewUrls': [
        for (var i = 0; i < 3; i++) 'https://i.pximg.net/thumb/${id}_$i.jpg',
      ],
  });
  return PtiloArtworkItem.fromSummary(
    dto,
    followedArtistIds: const {},
    bookmarkedIds: const {},
    mutedTags: const {},
  );
}

void main() {
  test('card previews keep page order, originals and old summaries', () {
    final item = artwork(1);
    expect(item.cardCarouselUrls, [
      'https://i.pximg.net/cover/1.jpg',
      'https://i.pximg.net/thumb/1_1.jpg',
      'https://i.pximg.net/thumb/1_2.jpg',
    ]);
    expect(item.resolvedMediaUrls, everyElement(contains('/original/')));
    expect(
      artwork(1, previews: false).cardCarouselUrls.skip(1),
      item.resolvedMediaUrls.skip(1),
    );
  });

  testWidgets(
    'desktop masonry scroll only mounts previews for multi-page cards',
    (tester) async {
      tester.view.physicalSize = const Size(1280, 800);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.reset);
      final cue = BookmarkArtistCueStore();
      addTearDown(cue.dispose);
      final scroll = ScrollController();
      addTearDown(scroll.dispose);
      await tester.pumpWidget(
        MaterialApp(
          theme: VenireTheme.build(
            brightness: Brightness.light,
            preset: VenirePalettePreset.ptiloSage,
          ),
          home: Scaffold(
            body: CustomScrollView(
              controller: scroll,
              slivers: [
                PtiloSliverMasonryGrid<PtiloArtworkItem>(
                  items: List.generate(60, artwork),
                  columnCount: 5,
                  itemBuilder: (context, art, i) => PtiloOverlayArtworkCard(
                    artwork: art,
                    aspectRatio: art.aspectRatio,
                    sourcePrefix: 'feed',
                    bookmarkCue: cue,
                    bookmarked: false,
                    favoriteTags: const {},
                    blockedTags: const {},
                    enableMultiCarousel: true,
                    rankBadge: i + 1,
                    onOpenDetail: () {},
                    onToggleBookmark: () {},
                    onOpenArtist: () {},
                  ),
                ),
              ],
            ),
          ),
        ),
      );
      for (final offset in [0.0, 400.0, 1300.0, 1800.0, 0.0]) {
        scroll.jumpTo(offset);
        await tester.pump(const Duration(milliseconds: 80));
        expect(tester.takeException(), isNull);
        final urls = tester
            .widgetList<PtiloAsyncImage>(find.byType(PtiloAsyncImage))
            .map((it) => it.url);
        expect(urls, contains(contains('/thumb/')));
        expect(urls, isNot(contains(contains('/original/'))));
      }
      await tester.pumpWidget(const SizedBox.shrink());
    },
  );
}
