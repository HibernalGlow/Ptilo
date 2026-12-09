import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';

PtiloArtworkItem _artwork({int pageCount = 1, int tagCount = 3}) {
  return PtiloArtworkItem(
    id: '42',
    title: 'A fairly long artwork title that wraps onto several lines',
    translatedTitle:
        'A fairly long artwork title that wraps onto several lines',
    artistId: 'artist:7',
    artistName: 'A rather long artist display name',
    translatedArtistName: 'A rather long artist display name',
    width: 900,
    height: 1200,
    pageCount: pageCount,
    bookmarkCount: 12345,
    tags: [for (var i = 0; i < tagCount; i++) 'tag_number_$i'],
    topColor: const Color(0xFF334455),
    bottomColor: const Color(0xFF112233),
    artistStatus: const ArtistStatusSnapshot(
      state: ArtistRelationshipState.neutral,
    ),
    previewUrl: '',
    pageUrls: const [],
    sourceId: 'pixiv',
  );
}

Widget _wrapCard({
  required double width,
  required double height,
  int pageCount = 1,
  int tagCount = 3,
  bool showQuickDownload = true,
}) {
  final cue = BookmarkArtistCueStore();
  addTearDown(cue.dispose);
  final store = PtiloSettingsStore(
    client: PtiloCoreClient(transport: LoopbackPtiloTransport()),
  );
  addTearDown(store.dispose);
  return MaterialApp(
    theme: VenireTheme.build(
      brightness: Brightness.light,
      preset: VenirePalettePreset.ptiloSage,
    ),
    home: Scaffold(
      body: Center(
        child: PtiloCardSettingsScope(
          store: store,
          child: SizedBox(
            width: width,
            height: height,
            child: PtiloOverlayArtworkCard(
              artwork: _artwork(pageCount: pageCount, tagCount: tagCount),
              sourcePrefix: 'newest',
              bookmarkCue: cue,
              bookmarked: false,
              favoriteTags: const {},
              blockedTags: const {},
              enableMultiCarousel: pageCount > 1,
              showQuickDownload: showQuickDownload,
              onOpenDetail: () {},
              onToggleBookmark: () {},
              onOpenArtist: () {},
              onQuickDownload: () {},
            ),
          ),
        ),
      ),
    ),
  );
}

/// 发现页横向货架（`_DiscoverHorizontalShelfList`）按容器高度推导卡片宽度：
/// `cardWidth = (boundedH * 0.78).clamp(116, 192)`，默认货架高度 230。
/// 卡片 OVERLAY 浮层必须在这些紧凑尺寸下都不产生 RenderFlex 溢出。
void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  const shelfHeights = <double>[230, 200, 176, 168, 150, 132];

  for (final shelfHeight in shelfHeights) {
    final cardWidth = (shelfHeight * 0.78).clamp(116.0, 192.0);

    testWidgets('货架高度 ${shelfHeight.toInt()}dp 下卡片浮层不溢出', (tester) async {
      await tester.pumpWidget(_wrapCard(width: cardWidth, height: shelfHeight));
      await tester.pump();

      expect(tester.takeException(), isNull);
    });
  }

  testWidgets('多图 + 多标签 + 快捷下载同时开启时浮层不溢出', (tester) async {
    await tester.pumpWidget(
      _wrapCard(
        width: 179,
        height: 230,
        pageCount: 4,
        tagCount: 8,
        showQuickDownload: true,
      ),
    );
    await tester.pump();

    expect(tester.takeException(), isNull);
  });

  testWidgets('窄卡片（116dp）浮层不溢出', (tester) async {
    await tester.pumpWidget(
      _wrapCard(width: 116, height: 150, pageCount: 3, tagCount: 6),
    );
    await tester.pump();

    expect(tester.takeException(), isNull);
  });
}
