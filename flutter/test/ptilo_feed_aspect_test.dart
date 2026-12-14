import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/core/ptilo_workspace_models.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';

PtiloArtworkItem _artwork({int width = 0, int height = 0}) {
  return PtiloArtworkItem(
    id: '${width}x$height',
    title: 'Aspect',
    translatedTitle: 'Aspect',
    artistId: 'artist:1',
    artistName: 'Tester',
    translatedArtistName: 'Tester',
    width: width,
    height: height,
    pageCount: 1,
    bookmarkCount: 0,
    tags: const [],
    topColor: const Color(0xFF334455),
    bottomColor: const Color(0xFF112233),
    artistStatus: const ArtistStatusSnapshot(
      state: ArtistRelationshipState.neutral,
    ),
    sourceId: 'pixiv',
  );
}

Widget _card({required PtiloArtworkItem artwork, double? aspectRatio}) {
  final cue = BookmarkArtistCueStore();
  addTearDown(cue.dispose);
  return MaterialApp(
    theme: VenireTheme.build(
      brightness: Brightness.light,
      preset: VenirePalettePreset.ptiloSage,
    ),
    home: Scaffold(
      body: SingleChildScrollView(
        child: SizedBox(
          width: 180,
          child: PtiloOverlayArtworkCard(
            artwork: artwork,
            sourcePrefix: 'aspect_test',
            bookmarkCue: cue,
            bookmarked: false,
            favoriteTags: const {},
            blockedTags: const {},
            enableMultiCarousel: false,
            enableDragFollow: false,
            aspectRatio: aspectRatio,
            onOpenDetail: () {},
            onToggleBookmark: () {},
            onOpenArtist: () {},
          ),
        ),
      ),
    ),
  );
}

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  test('未知画幅在瀑布流返回 null，显式画框保持固定比例', () {
    expect(
      computePtiloAspectRatioOrNull(
        width: 0,
        height: 0,
        mode: PtiloCardAspectMode.masonry,
      ),
      isNull,
    );
    expect(
      computePtiloAspectRatioOrNull(
        width: 0,
        height: 0,
        mode: PtiloCardAspectMode.square,
      ),
      1.0,
    );
    expect(
      computePtiloAspectRatioOrNull(
        width: 900,
        height: 1200,
        mode: PtiloCardAspectMode.masonry,
      ),
      closeTo(0.75, 0.001),
    );
  });

  test('PtiloArtworkItem 不再伪造已知尺寸', () {
    final unknown = _artwork();
    expect(unknown.hasKnownDimensions, isFalse);
    expect(unknown.intrinsicAspectRatio, isNull);

    final known = _artwork(width: 1600, height: 900);
    expect(known.hasKnownDimensions, isTrue);
    expect(known.intrinsicAspectRatio, closeTo(16 / 9, 0.001));
  });

  testWidgets('瀑布流卡片按传入画幅呈现不同高度', (tester) async {
    Future<double> heightFor(double ratio) async {
      await tester.pumpWidget(
        _card(artwork: _artwork(width: 900, height: 1200), aspectRatio: ratio),
      );
      await tester.pump();
      return tester.getSize(find.byType(PtiloOverlayArtworkCard)).height;
    }

    final portrait = await heightFor(0.6);
    final nearSquare = await heightFor(0.9);
    final landscape = await heightFor(1.25);

    expect(portrait, greaterThan(nearSquare));
    expect(nearSquare, greaterThan(landscape));
  });
}
