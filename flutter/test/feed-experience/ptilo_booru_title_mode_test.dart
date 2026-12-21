import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/core/ptilo_workspace_models.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';

PtiloArtworkItem _artwork({
  required String id,
  required String title,
  required String sourceId,
}) {
  return PtiloArtworkItem(
    id: id,
    title: title,
    translatedTitle: title,
    artistId: 'artist:1',
    artistName: 'Tester',
    translatedArtistName: 'Tester',
    width: 900,
    height: 1200,
    pageCount: 1,
    bookmarkCount: 42,
    tags: const ['kaltsit', 'arknights'],
    topColor: const Color(0xFF334455),
    bottomColor: const Color(0xFF112233),
    artistStatus: const ArtistStatusSnapshot(
      state: ArtistRelationshipState.neutral,
    ),
    sourceId: sourceId,
  );
}

Widget _wrapCard({
  required PtiloSettingsStore store,
  required PtiloArtworkItem artwork,
}) {
  final cue = BookmarkArtistCueStore();
  addTearDown(cue.dispose);
  return MaterialApp(
    theme: VenireTheme.build(
      brightness: Brightness.light,
      preset: VenirePalettePreset.ptiloSage,
    ),
    home: PtiloCardSettingsScope(
      store: store,
      translateContent: false,
      child: Scaffold(
        body: SizedBox(
          width: 180,
          child: PtiloOverlayArtworkCard(
            artwork: artwork,
            sourcePrefix: 'booru_title_test',
            bookmarkCue: cue,
            bookmarked: false,
            favoriteTags: const {},
            blockedTags: const {},
            enableMultiCarousel: false,
            enableDragFollow: false,
            aspectRatio: 0.75,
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

  test('PtiloBooruTitleMode 正确解析存储值并默认回落到 semantic', () {
    expect(PtiloBooruTitleMode.fromStorage(null), PtiloBooruTitleMode.semantic);
    expect(PtiloBooruTitleMode.fromStorage(''), PtiloBooruTitleMode.semantic);
    expect(
      PtiloBooruTitleMode.fromStorage('SEMANTIC'),
      PtiloBooruTitleMode.semantic,
    );
    expect(
      PtiloBooruTitleMode.fromStorage('hidden'),
      PtiloBooruTitleMode.hidden,
    );
  });

  test('shouldShowTitleForArtwork 按方案 B 默认与方案 A 隐藏规则生效', () {
    final danbooruWithTitle = _artwork(
      id: 'dan:1',
      title: "kal'tsit · arknights",
      sourceId: 'danbooru',
    );
    final danbooruEmptyTitle = _artwork(
      id: 'dan:2',
      title: '   ',
      sourceId: 'danbooru',
    );
    final pixivWork = _artwork(
      id: 'pix:1',
      title: 'Pixiv Original Title',
      sourceId: 'pixiv',
    );

    const semanticInfo = PtiloCardInformation(
      showTitle: true,
      booruTitleMode: PtiloBooruTitleMode.semantic,
    );
    expect(semanticInfo.shouldShowTitleForArtwork(danbooruWithTitle), isTrue);
    expect(semanticInfo.shouldShowTitleForArtwork(danbooruEmptyTitle), isFalse);
    expect(semanticInfo.shouldShowTitleForArtwork(pixivWork), isTrue);

    const hiddenBooruInfo = PtiloCardInformation(
      showTitle: true,
      booruTitleMode: PtiloBooruTitleMode.hidden,
    );
    expect(hiddenBooruInfo.shouldShowTitleForArtwork(danbooruWithTitle), isFalse);
    expect(hiddenBooruInfo.shouldShowTitleForArtwork(danbooruEmptyTitle), isFalse);
    expect(hiddenBooruInfo.shouldShowTitleForArtwork(pixivWork), isTrue);

    const allHiddenInfo = PtiloCardInformation(
      showTitle: false,
      booruTitleMode: PtiloBooruTitleMode.semantic,
    );
    expect(allHiddenInfo.shouldShowTitleForArtwork(danbooruWithTitle), isFalse);
    expect(allHiddenInfo.shouldShowTitleForArtwork(pixivWork), isFalse);
  });

  testWidgets('Overlay 卡片在 Booru 隐藏标题模式下不渲染标题且不影响 Pixiv', (
    tester,
  ) async {
    final store = PtiloSettingsStore();
    addTearDown(store.dispose);

    final danbooruWork = _artwork(
      id: 'dan:10',
      title: "kal'tsit · arknights",
      sourceId: 'danbooru',
    );

    await tester.pumpWidget(_wrapCard(store: store, artwork: danbooruWork));
    await tester.pump();
    expect(find.text("kal'tsit · arknights"), findsOneWidget);

    await store.setValue(
      'cards.booruTitleMode',
      PtiloBooruTitleMode.hidden.storageValue,
    );
    await tester.pump();
    expect(find.text("kal'tsit · arknights"), findsNothing);

    final pixivWork = _artwork(
      id: 'pix:10',
      title: 'Arknights Fanart',
      sourceId: 'pixiv',
    );
    await tester.pumpWidget(_wrapCard(store: store, artwork: pixivWork));
    await tester.pump();
    expect(find.text('Arknights Fanart'), findsOneWidget);
  });
}
