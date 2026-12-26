import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_and_workspace_views.dart';
import 'package:ptilo_flutter/features/library/ptilo_keep_view.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_store.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_wheel_settings_section.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_active_site_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_unified_filter.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_notifications/venire_notifications.dart';

PtiloArtworkItem _art(
  String id, {
  String artistId = 'artist:123',
  List<String> tags = const ['original'],
}) => PtiloArtworkItem(
  id: id,
  title: 'Work $id',
  translatedTitle: 'Work $id',
  artistId: artistId,
  artistName: 'Tester',
  translatedArtistName: 'Tester',
  width: 900,
  height: 1200,
  pageCount: 1,
  bookmarkCount: 60,
  tags: tags,
  topColor: const Color(0xFF334455),
  bottomColor: const Color(0xFF112233),
  artistStatus: const ArtistStatusSnapshot(
    state: ArtistRelationshipState.neutral,
  ),
  previewUrl: '',
  pageUrls: const [],
);

Widget _wrapApp({
  required PtiloReactionStore reactionStore,
  required PtiloSettingsStore settingsStore,
  required Widget child,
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
              child: SizedBox(width: 600, height: 860, child: child),
            ),
          ),
        ),
      ),
    ),
  ),
);

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  testWidgets('自定义 Emoji 支持图片/名称校验/编辑/优先级排序/删除，内置项受保护', (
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

    await tester.pumpWidget(
      _wrapApp(
        reactionStore: reactionStore,
        settingsStore: settingsStore,
        child: SingleChildScrollView(
          child: PtiloReactionWheelSettingsSection(
            settingsStore: settingsStore,
            reactionStore: reactionStore,
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    // Built-in heart cannot be deleted.
    expect(
      find.byKey(const ValueKey('ptilo_catalog_emoji_delete_heart')),
      findsNothing,
    );

    final addBtn = find.byKey(const ValueKey('ptilo_catalog_add_custom_btn'));
    await tester.ensureVisible(addBtn);
    await tester.tap(addBtn);
    await tester.pumpAndSettle();

    // Required display name validation blocks empty save.
    await tester.tap(
      find.byKey(const ValueKey('ptilo_custom_emoji_save_btn')),
    );
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('ptilo_custom_emoji_error_text')),
      findsOneWidget,
    );

    // Switch to Local Image mode and save custom emoji.
    await tester.tap(
      find.byKey(const ValueKey('ptilo_custom_emoji_mode_image')),
    );
    await tester.pumpAndSettle();
    await tester.enterText(
      find.byKey(const ValueKey('ptilo_custom_emoji_image_ref_input')),
      '/tmp/stickers/neon.png',
    );
    await tester.enterText(
      find.byKey(const ValueKey('ptilo_custom_emoji_name_input')),
      '赛博霓虹',
    );
    await tester.enterText(
      find.byKey(const ValueKey('ptilo_custom_emoji_tag_input')),
      'neon_cyber',
    );
    await tester.tap(
      find.byKey(const ValueKey('ptilo_custom_emoji_save_btn')),
    );
    await tester.pumpAndSettle();

    final custom = reactionStore.catalog.firstWhere(
      (e) => e.label == '赛博霓虹',
    );
    expect(custom.builtin, isFalse);
    expect(custom.imageRef, '/tmp/stickers/neon.png');
    expect(custom.equivalentTag, 'neon_cyber');

    // Move custom emoji up -> sort order shifts higher.
    final beforeIdx = reactionStore.catalog.indexWhere(
      (e) => e.emojiId == custom.emojiId,
    );
    final upBtn = find.byKey(
      ValueKey('ptilo_catalog_emoji_up_${custom.emojiId}'),
    );
    await tester.ensureVisible(upBtn);
    await tester.tap(upBtn);
    await tester.pumpAndSettle();
    final afterIdx = reactionStore.catalog.indexWhere(
      (e) => e.emojiId == custom.emojiId,
    );
    expect(afterIdx, lessThan(beforeIdx));

    // Edit custom emoji display name.
    final editBtn = find.byKey(
      ValueKey('ptilo_catalog_emoji_edit_${custom.emojiId}'),
    );
    await tester.ensureVisible(editBtn);
    await tester.tap(editBtn);
    await tester.pumpAndSettle();
    await tester.enterText(
      find.byKey(const ValueKey('ptilo_custom_emoji_name_input')),
      '霓虹精修',
    );
    await tester.tap(
      find.byKey(const ValueKey('ptilo_custom_emoji_save_btn')),
    );
    await tester.pumpAndSettle();
    expect(
      reactionStore.emojiById(custom.emojiId)?.label,
      '霓虹精修',
    );

    // Delete custom emoji.
    final deleteBtn = find.byKey(
      ValueKey('ptilo_catalog_emoji_delete_${custom.emojiId}'),
    );
    await tester.ensureVisible(deleteBtn);
    await tester.tap(deleteBtn);
    await tester.pumpAndSettle();
    expect(reactionStore.emojiById(custom.emojiId), isNull);
  });

  testWidgets('自定义 Emoji equivalentTag 支持与 Keep 搜索及统一筛选标签互通检索', (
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

    final custom = await reactionStore.upsertCustomEmoji(
      glyph: '⚡',
      label: '赛博色',
      groupKey: 'style',
      equivalentTag: 'neon_cyber',
    );
    final work401 = _art('401', tags: const ['scenery']);
    final work402 = _art('402', tags: const ['nature']);
    controller.recommendItems = [work401, work402];

    await reactionStore.toggleReaction(
      subject: PtiloReactionSubject.artwork,
      subjectKey: PtiloReactionStore.artworkSubjectKey(work401),
      emojiId: custom.emojiId,
      artwork: work401,
    );
    await controller.toggleKeep(work402);

    await tester.pumpWidget(
      _wrapApp(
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

    expect(find.text('Work 401'), findsOneWidget);
    expect(find.text('Work 402'), findsOneWidget);

    // 1. Keep local search matches artwork via Emoji equivalentTag.
    await tester.enterText(
      find.byKey(const ValueKey('ptilo_keep_search_input')),
      'neon_cyber',
    );
    await tester.pumpAndSettle();
    expect(find.text('Work 401'), findsOneWidget);
    expect(find.text('Work 402'), findsNothing);

    // Clear local search, then verify Loopback unified collection.filter matches equivalentTag!
    await tester.enterText(
      find.byKey(const ValueKey('ptilo_keep_search_input')),
      '',
    );
    controller.setCollectionFilter(
      'library:keep',
      const PtiloUnifiedFilter(tag: 'neon_cyber'),
    );
    await tester.pumpAndSettle();
    expect(find.text('Work 401'), findsOneWidget);
    expect(find.text('Work 402'), findsNothing);
  });

  testWidgets('画师工作区「一键应用到该画师全部作品」需二次确认并支持 5 秒撤销', (
    tester,
  ) async {
    addTearDown(VenireToastOverlayController.instance.resetForTest);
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

    final work1 = _art('1', artistId: artistId);
    final work2 = _art('2', artistId: artistId);
    controller.artistIllustsCache[artistId] = [work1, work2];
    controller.bubbles.openArtist(artistId: artistId, artistName: 'Tester');

    // Work 1 starts with 'heart'; work 2 starts empty.
    await reactionStore.toggleReaction(
      subject: PtiloReactionSubject.artwork,
      subjectKey: PtiloReactionStore.artworkSubjectKey(work1),
      emojiId: 'heart',
      artwork: work1,
    );
    // Artist starts with 'style' -> must NOT auto-inherit to works.
    await reactionStore.toggleReaction(
      subject: PtiloReactionSubject.artist,
      subjectKey: PtiloReactionStore.artistSubjectKey(artistId),
      emojiId: 'style',
    );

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

    await tester.pumpWidget(
      _wrapApp(
        reactionStore: reactionStore,
        settingsStore: settingsStore,
        child: PtiloBubbleWorkspaceHost(
          controller: controller,
          onOpenDetail: (_) {},
        ),
      ),
    );
    await tester.pumpAndSettle();

    final applyAllBtn = find.byKey(
      const ValueKey('ptilo_artist_apply_all_reactions_btn'),
    );
    expect(applyAllBtn, findsOneWidget);
    await tester.tap(applyAllBtn);
    await tester.pumpAndSettle();

    // Confirmation dialog appears.
    expect(
      find.text(t.ptilo.reaction_artist_apply_all_title),
      findsOneWidget,
    );
    await tester.tap(
      find.byKey(const ValueKey('ptilo_artist_apply_all_confirm_btn')),
    );
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 300));

    expect(
      reactionStore
          .activeEmojisFor(
            PtiloReactionSubject.artwork,
            PtiloReactionStore.artworkSubjectKey(work1),
          )
          .map((e) => e.emojiId)
          .toSet(),
      {'heart', 'style'},
    );
    expect(
      reactionStore
          .activeEmojisFor(
            PtiloReactionSubject.artwork,
            PtiloReactionStore.artworkSubjectKey(work2),
          )
          .map((e) => e.emojiId)
          .toSet(),
      {'style'},
    );
    expect(controller.isArtworkKept(work2), isTrue);

    // 5s Undo reverts work1 to ['heart'] and work2 to unkept & empty via notification toast.
    expect(find.byType(VenireToastCard), findsOneWidget);
    await tester.tap(find.text(t.ptilo.reaction_undo));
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
    expect(controller.isArtworkKept(work2), isFalse);
  });
}
