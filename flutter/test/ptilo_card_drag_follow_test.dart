import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/core/ptilo_theme_sync.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';

PtiloArtworkItem _makeArtwork() {
  return PtiloArtworkItem(
    id: '42',
    title: 'Test Work',
    translatedTitle: 'Test Work',
    artistId: 'artist:7',
    artistName: 'Tester',
    translatedArtistName: 'Tester',
    width: 900,
    height: 1200,
    pageCount: 1,
    bookmarkCount: 10,
    tags: const ['tag'],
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

Widget _wrapCard({required bool enableDragFollow}) {
  final cue = BookmarkArtistCueStore();
  addTearDown(cue.dispose);
  return MaterialApp(
    theme: VenireTheme.build(
      brightness: Brightness.light,
      preset: VenirePalettePreset.ptiloSage,
    ),
    home: Scaffold(
      body: Center(
        child: SizedBox(
          width: 210,
          height: 280,
          child: PtiloOverlayArtworkCard(
            artwork: _makeArtwork(),
            sourcePrefix: 'test',
            bookmarkCue: cue,
            bookmarked: false,
            favoriteTags: const {},
            blockedTags: const {},
            enableMultiCarousel: false,
            enableDragFollow: enableDragFollow,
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

  test('控制器默认开启拖动跟随，关闭后通知监听者', () {
    final controller = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: LoopbackPtiloTransport()),
    );
    addTearDown(controller.dispose);

    expect(controller.cardDragFollow, isTrue);

    var notified = 0;
    controller.addListener(() => notified++);

    controller.setCardDragFollow(false);
    expect(controller.cardDragFollow, isFalse);
    expect(notified, 1);

    // 重复设置同一值不再触发重建。
    controller.setCardDragFollow(false);
    expect(notified, 1);
  });

  test('水合时从 cards.cardDragFollow 恢复开关', () async {
    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final store = PtiloSettingsStore(client: client);
    final controller = PtiloWorkspaceController(client: client);
    addTearDown(() {
      controller.dispose();
      store.dispose();
    });

    await store.setValue('cards.cardDragFollow', false);
    applyHydratedSettingsToController(
      settingsStore: store,
      controller: controller,
    );

    expect(controller.cardDragFollow, isFalse);
  });

  testWidgets('关闭开关后卡片不再挂载弹性按压跟随动效', (tester) async {
    await tester.pumpWidget(_wrapCard(enableDragFollow: false));
    await tester.pump();

    final press = tester.widget<VenireElasticPress>(
      find.byType(VenireElasticPress),
    );
    expect(press.enabled, isFalse);
  });

  testWidgets('开启开关时卡片保留弹性按压跟随动效', (tester) async {
    await tester.pumpWidget(_wrapCard(enableDragFollow: true));
    await tester.pump();

    final press = tester.widget<VenireElasticPress>(
      find.byType(VenireElasticPress),
    );
    expect(press.enabled, isTrue);
  });
}
