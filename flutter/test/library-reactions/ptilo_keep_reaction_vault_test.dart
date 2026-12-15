import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/library/ptilo_keep_view.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_active_site_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';

PtiloArtworkItem _keepWork(String id, {String sourceId = 'pixiv'}) =>
    PtiloArtworkItem(
      id: id,
      title: 'Keep $id',
      translatedTitle: 'Keep $id',
      artistId: 'artist:10',
      artistName: 'Tester',
      translatedArtistName: 'Tester',
      width: 900,
      height: 1200,
      pageCount: 1,
      bookmarkCount: 40,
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

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  testWidgets(
    'Emoji 留存仓支持快捷 Emoji 筛选、仅留存未贴组、保存动态视图自动纳入新作品及删除视图不伤及底层数据',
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

      final plainWork = _keepWork('201');
      final fireWork = _keepWork('202');
      final futureFireWork = _keepWork('203');

      controller.recommendItems = [plainWork, fireWork, futureFireWork];

      await controller.toggleKeep(plainWork);
      await reactionStore.toggleReaction(
        subject: PtiloReactionSubject.artwork,
        subjectKey: PtiloReactionStore.artworkSubjectKey(fireWork),
        emojiId: 'fire',
        artwork: fireWork,
      );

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
                    child: PtiloActiveSiteScope(
                      site: PtiloActiveSiteContext.pixivDefault,
                      child: SizedBox(
                        width: 480,
                        height: 820,
                        child: PtiloKeepView(
                          controller: controller,
                          settingsStore: settingsStore,
                          onOpenDetail: (_) {},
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

      // Both plainWork (201) and fireWork (202) appear initially
      expect(find.text('Keep 201'), findsOneWidget);
      expect(find.text('Keep 202'), findsOneWidget);

      // 1. Plain Keep filter -> shows only 201
      await tester.tap(
        find.byKey(const ValueKey('ptilo_keep_filter_plain_only')),
      );
      await tester.pumpAndSettle();
      expect(find.text('Keep 201'), findsOneWidget);
      expect(find.text('Keep 202'), findsNothing);

      // 2. Quick emoji 'fire' filter -> shows only 202
      final fireChip = find.byKey(
        const ValueKey('ptilo_keep_filter_emoji_fire'),
      );
      await tester.ensureVisible(fireChip);
      await tester.tap(fireChip);
      await tester.pumpAndSettle();
      expect(find.text('Keep 201'), findsNothing);
      expect(find.text('Keep 202'), findsOneWidget);

      // 3. Save current filter as a dynamic SavedReactionView with custom name
      await tester.tap(
        find.byKey(const ValueKey('ptilo_save_current_view_btn')),
      );
      await tester.pumpAndSettle();
      await tester.enterText(
        find.byKey(const ValueKey('ptilo_save_view_name_input')),
        '精选燃图',
      );
      await tester.tap(
        find.byKey(const ValueKey('ptilo_save_view_confirm_btn')),
      );
      await tester.pumpAndSettle();

      expect(reactionStore.savedViews.length, 1);
      final viewId = reactionStore.savedViews.single.viewId;
      expect(
        find.byKey(ValueKey('ptilo_saved_view_chip_$viewId')),
        findsOneWidget,
      );

      // Reset to All, then click saved view -> dynamically evaluates filter!
      final allChip = find.byKey(const ValueKey('ptilo_keep_filter_all'));
      await tester.ensureVisible(allChip);
      await tester.tap(allChip);
      await tester.pumpAndSettle();
      expect(find.text('Keep 201'), findsOneWidget);

      final savedViewChip = find.byKey(
        ValueKey('ptilo_saved_view_chip_$viewId'),
      );
      await tester.ensureVisible(savedViewChip);
      await tester.tap(savedViewChip);
      await tester.pumpAndSettle();
      expect(find.text('Keep 201'), findsNothing);
      expect(find.text('Keep 202'), findsOneWidget);

      // 4. React 'fire' on new work 203 -> dynamically appears in saved view without manual filing
      await reactionStore.toggleReaction(
        subject: PtiloReactionSubject.artwork,
        subjectKey: PtiloReactionStore.artworkSubjectKey(futureFireWork),
        emojiId: 'fire',
        artwork: futureFireWork,
      );
      await tester.pumpAndSettle();
      expect(find.text('Keep 203'), findsOneWidget);

      // 5. Manage & delete view -> leaves underlying reactions and keeps untouched
      final manageBtn = find.byKey(
        const ValueKey('ptilo_manage_saved_views_btn'),
      );
      await tester.ensureVisible(manageBtn);
      await tester.tap(manageBtn);
      await tester.pumpAndSettle();
      await tester.tap(
        find.byKey(ValueKey('ptilo_manage_view_delete_$viewId')),
      );
      await tester.pumpAndSettle();
      expect(reactionStore.savedViews, isEmpty);
      await tester.tap(find.text(t.ptilo.reaction_close));
      await tester.pumpAndSettle();
      expect(
        reactionStore
            .activeEmojisFor(
              PtiloReactionSubject.artwork,
              PtiloReactionStore.artworkSubjectKey(fireWork),
            )
            .map((e) => e.emojiId),
        ['fire'],
      );
      expect(
        reactionStore
            .activeEmojisFor(
              PtiloReactionSubject.artwork,
              PtiloReactionStore.artworkSubjectKey(futureFireWork),
            )
            .map((e) => e.emojiId),
        ['fire'],
      );
      expect(controller.isArtworkKept(plainWork), isTrue);
      expect(find.byType(PtiloOverlayArtworkCard), findsWidgets);
    },
  );
}
