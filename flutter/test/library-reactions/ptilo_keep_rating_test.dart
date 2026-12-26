import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/library/ptilo_keep_view.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_inline_row.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_picker_sheet.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_active_site_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';

PtiloArtworkItem _work(String id, {String sourceId = 'pixiv'}) =>
    PtiloArtworkItem(
      id: id,
      title: 'Work $id',
      translatedTitle: 'Work $id',
      artistId: 'artist:42',
      artistName: 'Artist',
      translatedArtistName: 'Artist',
      width: 900,
      height: 1200,
      pageCount: 1,
      bookmarkCount: 100,
      tags: const ['original'],
      topColor: const Color(0xFF334455),
      bottomColor: const Color(0xFF112233),
      artistStatus: const ArtistStatusSnapshot(
        state: ArtistRelationshipState.neutral,
      ),
      previewUrl: '',
      pageUrls: const [],
      sourceId: sourceId,
    );

Widget _wrapApp(
  Widget child, {
  required PtiloReactionStore reactionStore,
  required PtiloSettingsStore settingsStore,
}) => TranslationProvider(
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
            child: PtiloActiveSiteScope(
              site: PtiloActiveSiteContext.pixivDefault,
              child: child,
            ),
          ),
        ),
      ),
    ),
  ),
);

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  testWidgets(
    'narrow card Cookie12 badge replaces plain Keep without overflow and opens wheel dock',
    (tester) async {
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

      final cue = BookmarkArtistCueStore();
      addTearDown(cue.dispose);
      final art = _work('301');
      await reactionStore.setRating(
        subject: PtiloReactionSubject.artwork,
        subjectKey: PtiloReactionStore.artworkSubjectKey(art),
        rating: 8.8,
        artwork: art,
        showUndo: false,
      );

      await tester.pumpWidget(
        _wrapApp(
          SizedBox(
            width: 120,
            height: 180,
            child: PtiloOverlayArtworkCard(
              artwork: art,
              client: controller.client,
              sourcePrefix: 'keep',
              bookmarked: false,
              isKept: true,
              bookmarkCue: cue,
              favoriteTags: const {},
              blockedTags: const {},
              enableMultiCarousel: false,
              enableDragFollow: false,
              onOpenDetail: () {},
              onToggleBookmark: () {},
              onToggleKeep: () {},
              onOpenArtist: () {},
              onQuickDownload: () {},
            ),
          ),
          reactionStore: reactionStore,
          settingsStore: settingsStore,
        ),
      );
      await tester.pumpAndSettle();

      expect(tester.takeException(), isNull);
      expect(
        find.byKey(const ValueKey('ptilo_card_rating_badge_301')),
        findsOneWidget,
      );
      expect(find.text('8.8'), findsOneWidget);
      expect(
        find.byKey(const ValueKey('ptilo_card_plain_keep_badge')),
        findsNothing,
      );

      await tester.tap(
        find.byKey(const ValueKey('ptilo_card_rating_badge_301')),
      );
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('venire_vertical_rating_bar')),
        findsOneWidget,
      );
    },
  );

  testWidgets(
    'inline row score cookie opens anchored popover and picker shows horizontal bar',
    (tester) async {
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

      final art = _work('302');
      await tester.pumpWidget(
        _wrapApp(
          Center(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                PtiloReactionInlineRow.artwork(artwork: art),
                Builder(
                  builder: (ctx) => ElevatedButton(
                    key: const ValueKey('open_picker'),
                    onPressed: () => showPtiloReactionPickerSheet(
                      ctx,
                      store: reactionStore,
                      subject: PtiloReactionSubject.artwork,
                      subjectKey: PtiloReactionStore.artworkSubjectKey(art),
                      artwork: art,
                    ),
                    child: const Text('Picker'),
                  ),
                ),
              ],
            ),
          ),
          reactionStore: reactionStore,
          settingsStore: settingsStore,
        ),
      );
      await tester.pumpAndSettle();

      await tester.tap(
        find.byKey(const ValueKey('ptilo_score_cookie_artwork')),
      );
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('ptilo_score_popover_artwork')),
        findsOneWidget,
      );
      final popBar = tester.getRect(
        find.byKey(const ValueKey('venire_vertical_rating_bar')),
      );
      await tester.tapAt(
        Offset(popBar.center.dx, popBar.top + popBar.height * 0.1),
      );
      await tester.pumpAndSettle();
      expect(
        reactionStore.ratingFor(PtiloReactionSubject.artwork, 'pixiv:302'),
        9.0,
      );

      await tester.tap(find.byKey(const ValueKey('venire_rating_clear_badge')));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 350));
      expect(controller.isArtworkKept(art), isFalse);
      expect(
        reactionStore.ratingFor(PtiloReactionSubject.artwork, 'pixiv:302'),
        isNull,
      );
      await tester.tap(find.text(t.ptilo.reaction_undo));
      await tester.pumpAndSettle();
      expect(controller.isArtworkKept(art), isTrue);
      expect(
        reactionStore.ratingFor(PtiloReactionSubject.artwork, 'pixiv:302'),
        9.0,
      );
      await tester.pumpAndSettle();

      await tester.tap(find.byKey(const ValueKey('open_picker')));
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('ptilo_reaction_picker_rating_bar')),
        findsOneWidget,
      );
      final hRect = tester.getRect(
        find.byKey(const ValueKey('venire_horizontal_rating_bar')),
      );
      await tester.tapAt(
        Offset(hRect.left + hRect.width * 0.7, hRect.center.dy),
      );
      await tester.pumpAndSettle();
      expect(
        reactionStore.ratingFor(PtiloReactionSubject.artwork, 'pixiv:302'),
        7.0,
      );
    },
  );

  testWidgets(
    'Keep Vault quick rated filter and sort place unrated works last',
    (tester) async {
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

      final plain = _work('401');
      final mid = _work('402');
      final high = _work('403');
      controller.recommendItems = [plain, mid, high];
      await controller.toggleKeep(plain);
      await reactionStore.setRating(
        subject: PtiloReactionSubject.artwork,
        subjectKey: PtiloReactionStore.artworkSubjectKey(mid),
        rating: 6.5,
        artwork: mid,
        showUndo: false,
      );
      await reactionStore.setRating(
        subject: PtiloReactionSubject.artwork,
        subjectKey: PtiloReactionStore.artworkSubjectKey(high),
        rating: 9.5,
        artwork: high,
        showUndo: false,
      );

      await tester.pumpWidget(
        _wrapApp(
          SizedBox(
            width: 900,
            height: 820,
            child: PtiloKeepView(
              controller: controller,
              settingsStore: settingsStore,
              onOpenDetail: (_) {},
            ),
          ),
          reactionStore: reactionStore,
          settingsStore: settingsStore,
        ),
      );
      await tester.pumpAndSettle();

      // Sort by rating -> high (403) before mid (402) before unrated plain (401)
      await tester.tap(find.text(t.ptilo.reaction_sort_rating));
      await tester.pumpAndSettle();
      final grid = tester.widget<PtiloSliverMasonryGrid<PtiloArtworkItem>>(
        find.byType(PtiloSliverMasonryGrid<PtiloArtworkItem>),
      );
      expect(grid.items.take(2).map((item) => item.id), ['403', '402']);
      expect(grid.items.skip(2).map((item) => item.id), contains('401'));

      // Quick 'Rated' chip hides unrated plain keep (401)
      await tester.tap(
        find.byKey(const ValueKey('ptilo_keep_filter_rated_only')),
      );
      await tester.pumpAndSettle();
      expect(find.text('Work 403'), findsOneWidget);
      expect(find.text('Work 402'), findsOneWidget);
      expect(find.text('Work 401'), findsNothing);
    },
  );
}
