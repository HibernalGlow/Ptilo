import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/library/ptilo_keep_view.dart';
import 'package:ptilo_flutter/features/library/ptilo_library_and_following_views.dart';
import 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_control_dial.dart';
import 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_page.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_active_site_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_notifications/venire_notifications.dart';
import 'package:venire_quick_review/venire_quick_review.dart';

PtiloArtworkItem _testWork(String id, {String sourceId = 'pixiv'}) =>
    PtiloArtworkItem(
      id: id,
      title: 'Batch $id',
      translatedTitle: 'Batch $id',
      artistId: 'artist:20',
      artistName: 'Tester',
      translatedArtistName: 'Tester',
      width: 900,
      height: 1200,
      pageCount: 1,
      bookmarkCount: 80,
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

Widget _wrapTestApp({
  required PtiloReactionStore reactionStore,
  required PtiloSettingsStore settingsStore,
  required Widget child,
}) {
  return TranslationProvider(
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
                child: SizedBox(width: 600, height: 860, child: child),
              ),
            ),
          ),
        ),
      ),
    ),
  );
}

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  testWidgets('a reaction undo cannot cross accounts or outlive its bar', (
    tester,
  ) async {
    addTearDown(VenireToastOverlayController.instance.resetForTest);
    final controller = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: LoopbackPtiloTransport()),
    );
    addTearDown(controller.dispose);
    final settings = PtiloSettingsStore(client: controller.client);
    addTearDown(settings.dispose);
    final store = PtiloReactionStore(
      client: controller.client,
      controller: controller,
    );
    addTearDown(store.dispose);
    const target = ValueKey('reaction_target');
    await tester.pumpWidget(
      _wrapTestApp(
        reactionStore: store,
        settingsStore: settings,
        child: const SizedBox(key: target),
      ),
    );
    final art = _testWork('222');
    final key = PtiloReactionStore.artworkSubjectKey(art);
    const subject = PtiloReactionSubject.artwork;
    for (var i = 0; i < 2; i++) {
      await store.toggleReaction(
        subject: subject,
        subjectKey: key,
        emojiId: 'heart',
        artwork: art,
        showUndoOnRemove: true,
        snackbarContext: tester.element(find.byKey(target)),
      );
    }
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 300));
    expect(find.byType(SnackBar), findsNothing);
    final toastCard = tester.widget<VenireToastCard>(
      find.byType(VenireToastCard),
    );
    final original = controller.accounts;
    controller.accounts = const [
      PtiloAccountSummary(
        userId: 22,
        userName: '22',
        userAccount: '22',
        isActive: true,
      ),
    ];
    await tester.tap(find.text(t.ptilo.reaction_undo));
    await tester.pumpAndSettle();
    expect(store.activeEmojisFor(subject, key), isEmpty);
    controller.accounts = original;
    toastCard.onAction?.call();
    await tester.pumpAndSettle();
    expect(store.activeEmojisFor(subject, key), isEmpty);
  });

  testWidgets(
    'Keep 留存仓多选批量追加 Emoji（不覆盖已有）、批量移除（仅展示选中并集）与 5 秒撤销',
    (tester) async {
      addTearDown(VenireToastOverlayController.instance.resetForTest);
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

      final workA = _testWork('301');
      final workB = _testWork('302');
      controller.recommendItems = [workA, workB];

      await reactionStore.toggleReaction(
        subject: PtiloReactionSubject.artwork,
        subjectKey: PtiloReactionStore.artworkSubjectKey(workA),
        emojiId: 'heart',
        artwork: workA,
      );
      await reactionStore.toggleReaction(
        subject: PtiloReactionSubject.artwork,
        subjectKey: PtiloReactionStore.artworkSubjectKey(workB),
        emojiId: 'style',
        artwork: workB,
      );

      await tester.pumpWidget(
        _wrapTestApp(
          reactionStore: reactionStore,
          settingsStore: settingsStore,
          child: PtiloKeepView(
            controller: controller,
            settingsStore: settingsStore,
            onOpenDetail: (_) {},
          ),
        ),
      );
      await tester.pumpAndSettle();

      // Enter multi-select and select both kept works.
      await tester.tap(
        find.byKey(const ValueKey('ptilo_keep_select_mode_btn')),
      );
      await tester.pumpAndSettle();

      await tester.tap(find.byKey(const ValueKey('ptilo_select_tile_301')));
      await tester.tap(find.byKey(const ValueKey('ptilo_select_tile_302')));
      await tester.pumpAndSettle();

      // 1. Batch add 'fire' -> appends without overwriting existing emojis.
      await tester.tap(
        find.byKey(const ValueKey('artist_batch_add_reactions_btn')),
      );
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const ValueKey('ptilo_batch_add_emoji_fire')));
      await tester.pumpAndSettle();
      await tester.tap(
        find.byKey(const ValueKey('ptilo_batch_add_confirm_btn')),
      );
      await tester.pumpAndSettle();

      expect(
        reactionStore
            .activeEmojisFor(
              PtiloReactionSubject.artwork,
              PtiloReactionStore.artworkSubjectKey(workA),
            )
            .map((e) => e.emojiId)
            .toSet(),
        {'heart', 'fire'},
      );
      expect(
        reactionStore
            .activeEmojisFor(
              PtiloReactionSubject.artwork,
              PtiloReactionStore.artworkSubjectKey(workB),
            )
            .map((e) => e.emojiId)
            .toSet(),
        {'style', 'fire'},
      );

      // 2. Batch remove -> dialog shows ONLY union {heart, fire, style}.
      await tester.tap(
        find.byKey(const ValueKey('artist_batch_remove_reactions_btn')),
      );
      await tester.pumpAndSettle();

      expect(
        find.byKey(const ValueKey('ptilo_batch_remove_emoji_heart')),
        findsOneWidget,
      );
      expect(
        find.byKey(const ValueKey('ptilo_batch_remove_emoji_fire')),
        findsOneWidget,
      );
      expect(
        find.byKey(const ValueKey('ptilo_batch_remove_emoji_style')),
        findsOneWidget,
      );
      expect(
        find.byKey(const ValueKey('ptilo_batch_remove_emoji_dark')),
        findsNothing,
      );
      expect(
        find.byKey(const ValueKey('ptilo_batch_remove_emoji_later')),
        findsNothing,
      );

      await tester.tap(
        find.byKey(const ValueKey('ptilo_batch_remove_emoji_fire')),
      );
      await tester.pumpAndSettle();
      await tester.tap(
        find.byKey(const ValueKey('ptilo_batch_remove_confirm_btn')),
      );
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 300));

      expect(
        reactionStore
            .activeEmojisFor(
              PtiloReactionSubject.artwork,
              PtiloReactionStore.artworkSubjectKey(workA),
            )
            .map((e) => e.emojiId),
        ['heart'],
      );
      expect(
        reactionStore
            .activeEmojisFor(
              PtiloReactionSubject.artwork,
              PtiloReactionStore.artworkSubjectKey(workB),
            )
            .map((e) => e.emojiId),
        ['style'],
      );

      // 3. 5s Undo restores 'fire' on both artworks via notification toast.
      expect(find.byType(VenireToastCard), findsOneWidget);
      final undoBtn = find.text(t.ptilo.reaction_undo);
      expect(undoBtn, findsOneWidget);
      await tester.tap(undoBtn);
      await tester.pumpAndSettle();

      expect(
        reactionStore
            .activeEmojisFor(
              PtiloReactionSubject.artwork,
              PtiloReactionStore.artworkSubjectKey(workA),
            )
            .map((e) => e.emojiId)
            .toSet(),
        {'heart', 'fire'},
      );
      expect(
        reactionStore
            .activeEmojisFor(
              PtiloReactionSubject.artwork,
              PtiloReactionStore.artworkSubjectKey(workB),
            )
            .map((e) => e.emojiId)
            .toSet(),
        {'style', 'fire'},
      );
    },
  );

  testWidgets('Library 收藏库分区同样提供多选批量 Emoji 评价与移除栏', (tester) async {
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

    final work = _testWork('310');
    controller.recommendItems = [work];
    await controller.toggleKeep(work);

    await tester.pumpWidget(
      _wrapTestApp(
        reactionStore: reactionStore,
        settingsStore: settingsStore,
        child: PtiloLibraryView(
          controller: controller,
          settingsStore: settingsStore,
          initialSectionIndex: 1,
          onOpenDetail: (_) {},
        ),
      ),
    );
    await tester.pumpAndSettle();

    final toggleBtn = find.byKey(
      const ValueKey('ptilo_library_select_mode_btn'),
    );
    expect(toggleBtn, findsOneWidget);
    await tester.tap(toggleBtn);
    await tester.pumpAndSettle();

    expect(
      find.byKey(const ValueKey('ptilo_artist_selection_bar')),
      findsOneWidget,
    );
    expect(
      find.byKey(const ValueKey('artist_batch_add_reactions_btn')),
      findsOneWidget,
    );
    expect(
      find.byKey(const ValueKey('artist_batch_remove_reactions_btn')),
      findsOneWidget,
    );
  });

  testWidgets('QuickReviewDialAction.openEmojiReaction 持久化并从轮盘触发当前作品评价', (
    tester,
  ) async {
    // 1. Storage & JSON round-trip
    expect(
      QuickReviewDialAction.fromStorage(
        'open_emoji_reaction',
        QuickReviewDialAction.none,
      ),
      QuickReviewDialAction.openEmojiReaction,
    );
    const dialConfig = PtiloQuickReviewControlConfig(
      placement: VenireControlDialPlacement.dialBottomRight,
      tapAction: QuickReviewDialAction.openEmojiReaction,
    );
    final decoded = PtiloQuickReviewControlConfig.fromJson(dialConfig.toJson());
    expect(decoded.tapAction, QuickReviewDialAction.openEmojiReaction);

    final controlStore = PtiloQuickReviewControlConfigStore.instance;

    final controller = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: LoopbackPtiloTransport()),
    );
    addTearDown(controller.dispose);
    final settingsStore = PtiloSettingsStore(client: controller.client);
    addTearDown(settingsStore.dispose);
    await settingsStore.hydrate();
    await settingsStore.setValue(
      PtiloQuickReviewControlConfigStore.controlConfigSettingKey,
      jsonEncode(dialConfig.toJson()),
    );
    controlStore.attachSettingsStore(settingsStore);
    addTearDown(() {
      controlStore.detachSettingsStore(settingsStore);
      controlStore.update(PtiloQuickReviewControlConfig.defaults);
    });

    final reactionStore = PtiloReactionStore(
      client: controller.client,
      controller: controller,
      settingsStore: settingsStore,
    );
    addTearDown(reactionStore.dispose);
    await reactionStore.hydrate();

    final work1 = _testWork('320');
    final work2 = _testWork('321');
    final qr = QuickReviewController();
    addTearDown(qr.dispose);
    qr.startBatch([work1.id, work2.id]);

    await tester.pumpWidget(
      _wrapTestApp(
        reactionStore: reactionStore,
        settingsStore: settingsStore,
        child: PtiloQuickReviewPage(
          controller: qr,
          artworks: [work1, work2],
          currentIndex: 0,
          onAdvanceIndex: (_) {},
          workspaceController: controller,
          settingsStore: settingsStore,
          client: controller.client,
        ),
      ),
    );
    await tester.pumpAndSettle();

    // Tap the radial dial whose tapAction is bound to openEmojiReaction.
    final dial = find.byKey(const ValueKey('quick_review_control_dial'));
    expect(dial, findsOneWidget);
    await tester.tap(dial);
    await tester.pumpAndSettle();

    // Reaction wheel should open targeting the active artwork (work1).
    expect(
      find.byKey(const ValueKey('venire_reaction_wheel_scrim')),
      findsOneWidget,
    );
    await tester.tap(find.byKey(const ValueKey('venire_reaction_slot_0_heart')));
    await tester.pumpAndSettle();

    expect(
      reactionStore
          .activeEmojisFor(
            PtiloReactionSubject.artwork,
            PtiloReactionStore.artworkSubjectKey(work1),
          )
          .map((e) => e.emojiId),
      ['heart'],
    );
    expect(
      reactionStore.activeEmojisFor(
        PtiloReactionSubject.artwork,
        PtiloReactionStore.artworkSubjectKey(work2),
      ),
      isEmpty,
    );
  });
}
