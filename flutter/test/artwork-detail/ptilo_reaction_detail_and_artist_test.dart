import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_and_workspace_views.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_bento_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';

PtiloArtworkItem _work({
  String id = '42',
  String artistId = 'artist:123',
}) => PtiloArtworkItem(
  id: id,
  title: 'Work $id',
  translatedTitle: 'Work $id',
  artistId: artistId,
  artistName: 'Artist',
  translatedArtistName: 'Artist',
  width: 900,
  height: 1200,
  pageCount: 1,
  bookmarkCount: 100,
  tags: const ['Illustration'],
  topColor: const Color(0xFF334455),
  bottomColor: const Color(0xFF112233),
  artistStatus: const ArtistStatusSnapshot(
    state: ArtistRelationshipState.neutral,
  ),
  previewUrl: '',
  pageUrls: const [],
  sourceId: 'pixiv',
);

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  testWidgets('详情页展示常驻不折叠 Reaction 行、联动 Keep 与长按 Keep 唤轮盘', (
    tester,
  ) async {
    final controller = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: LoopbackPtiloTransport()),
    );
    addTearDown(controller.dispose);
    final settingsStore = PtiloSettingsStore(client: controller.client);
    addTearDown(settingsStore.dispose);
    await settingsStore.hydrate();
    final reactionStore = PtiloReactionStore(
      client: controller.client,
      controller: controller,
      settingsStore: settingsStore,
    );
    addTearDown(reactionStore.dispose);
    await reactionStore.hydrate();

    final art = _work(id: '88');
    final key = PtiloReactionStore.artworkSubjectKey(art);

    await tester.pumpWidget(
      TranslationProvider(
        child: MaterialApp(
          theme: VenireTheme.build(
            brightness: Brightness.light,
            preset: VenirePalettePreset.ptiloSage,
          ),
          home: VenireExpressiveThemeBridge(
            child: Scaffold(
              body: PtiloReactionScope(
                store: reactionStore,
                child: PtiloCardSettingsScope(
                  store: settingsStore,
                  child: SingleChildScrollView(
                    child: SizedBox(
                      width: 400,
                      child: ListenableBuilder(
                        listenable: controller,
                        builder: (context, _) => PtiloDetailIdentityActionCard(
                          artwork: art,
                          controller: controller,
                          isBookmarked: false,
                          isKept: controller.isArtworkKept(art),
                          isFollowed: false,
                          onOpenArtist: () {},
                          onToggleFollow: () {},
                          onDownload: () {},
                          onToggleBookmark: () {},
                          onToggleKeep: () => controller.toggleKeep(art),
                          onOpenReader: () {},
                        ),
                      ),
                    ),
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    // 1. Empty state shows only lightweight add chip
    expect(
      find.byKey(const ValueKey('ptilo_inline_reaction_add_artwork')),
      findsOneWidget,
    );
    expect(find.text('添加评价'), findsOneWidget);
    expect(controller.isArtworkKept(art), isFalse);

    // 2. Adding 5 emojis wraps without collapsing into +N and syncs Keep button
    for (final id in ['heart', 'fire', 'style', 'comp', 'color']) {
      await reactionStore.toggleReaction(
        subject: PtiloReactionSubject.artwork,
        subjectKey: key,
        emojiId: id,
        artwork: art,
      );
    }
    await tester.pumpAndSettle();
    for (final id in ['heart', 'fire', 'style', 'comp', 'color']) {
      expect(
        find.byKey(ValueKey('ptilo_inline_reaction_artwork_$id')),
        findsOneWidget,
      );
    }
    expect(
      find.byKey(const ValueKey('venire_reaction_pill_overflow')),
      findsNothing,
    );
    expect(controller.isArtworkKept(art), isTrue);

    // 3. Tap inline pill removes it & shows 5s Undo snackbar; Undo restores it
    await tester.tap(
      find.byKey(const ValueKey('ptilo_inline_reaction_artwork_heart')),
    );
    // The toast animates its countdown for the whole undo window.
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 350));
    expect(
      find.byKey(const ValueKey('ptilo_inline_reaction_artwork_heart')),
      findsNothing,
    );
    expect(find.text(t.ptilo.reaction_undo), findsOneWidget);
    await tester.tap(find.text(t.ptilo.reaction_undo));
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('ptilo_inline_reaction_artwork_heart')),
      findsOneWidget,
    );

    // 4. Long-pressing Keep button opens radial wheel
    await tester.longPress(find.byKey(const ValueKey('ptilo_detail_keep_btn')));
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('venire_reaction_wheel_scrim')),
      findsOneWidget,
    );
  });

  testWidgets('画师工作区独立我的评价行与下方作品网格严格隔离，并支持跨站身份键', (
    tester,
  ) async {
    const artistId = 'artist:123';
    final controller = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: LoopbackPtiloTransport()),
    );
    addTearDown(controller.dispose);
    final settingsStore = PtiloSettingsStore(client: controller.client);
    addTearDown(settingsStore.dispose);
    await settingsStore.hydrate();
    final reactionStore = PtiloReactionStore(
      client: controller.client,
      controller: controller,
      settingsStore: settingsStore,
    );
    addTearDown(reactionStore.dispose);
    await reactionStore.hydrate();

    controller.bubbles.openArtist(artistId: artistId, artistName: 'Artist');
    controller.artistIllustsCache[artistId] = [
      for (var i = 1; i <= 6; i++) _work(id: '$i', artistId: artistId),
    ];

    Widget buildHost() => TranslationProvider(
      child: MaterialApp(
        theme: VenireTheme.build(
          brightness: Brightness.light,
          preset: VenirePalettePreset.ptiloSage,
        ),
        home: VenireExpressiveThemeBridge(
          child: Scaffold(
            body: PtiloReactionScope(
              store: reactionStore,
              child: PtiloCardSettingsScope(
                store: settingsStore,
                child: SizedBox(
                  width: 420,
                  height: 760,
                  child: PtiloBubbleWorkspaceHost(
                    controller: controller,
                    onOpenDetail: (_) {},
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    );

    await tester.pumpWidget(buildHost());
    await tester.pumpAndSettle();

    expect(
      find.byKey(const ValueKey('ptilo_artist_reaction_row_artist:123')),
      findsOneWidget,
    );
    expect(find.text('我的评价'), findsOneWidget);

    // Open wheel via artist add chip and toggle style + heart on artist scope
    await tester.tap(
      find.byKey(const ValueKey('ptilo_inline_reaction_add_artist')),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('venire_reaction_slot_0_style')));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('venire_reaction_slot_0_heart')));
    await tester.pumpAndSettle();
    await tester.tapAt(const Offset(6, 6));
    await tester.pumpAndSettle();

    expect(
      find.byKey(const ValueKey('ptilo_inline_reaction_artist_style')),
      findsOneWidget,
    );
    expect(
      find.byKey(const ValueKey('ptilo_inline_reaction_artist_heart')),
      findsOneWidget,
    );

    // Unlinked pixiv artist uses pixiv:123 and does NOT pollute any artwork cards
    expect(
      reactionStore.stateFor(PtiloReactionSubject.artist, 'pixiv:123')?.emojiIds,
      containsAll(['style', 'heart']),
    );
    expect(find.byType(PtiloOverlayArtworkCard), findsWidgets);
    expect(
      find.byKey(const ValueKey('venire_reaction_pill_style')),
      findsNothing,
    );
    expect(
      find.byKey(const ValueKey('venire_reaction_pill_heart')),
      findsNothing,
    );
    for (var i = 1; i <= 6; i++) {
      final workKey = 'pixiv:$i';
      expect(
        reactionStore.stateFor(PtiloReactionSubject.artwork, workKey)?.emojiIds ??
            const [],
        isEmpty,
      );
    }

    // Linked cross-site ArtistIdentity binds artist reactions to identity:<id>
    controller.externalArtistCaches.identities[artistId] =
        const PtiloArtistIdentitySnapshot(
          identityId: 'id_42',
          displayName: 'Artist',
        );
    final linkedKey = PtiloReactionStore.artistSubjectKey(
      artistId,
      identity: controller.artistIdentity(artistId),
    );
    expect(linkedKey, 'identity:id_42');

    await tester.pumpWidget(buildHost());
    await tester.pumpAndSettle();
    await tester.tap(
      find.byKey(const ValueKey('ptilo_inline_reaction_add_artist')),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('venire_reaction_slot_0_fire')));
    await tester.pumpAndSettle();
    await tester.tapAt(const Offset(6, 6));
    await tester.pumpAndSettle();

    expect(
      reactionStore
          .stateFor(PtiloReactionSubject.artist, 'identity:id_42')
          ?.emojiIds,
      ['fire'],
    );
    expect(
      find.byKey(const ValueKey('venire_reaction_pill_fire')),
      findsNothing,
    );
  });
}
