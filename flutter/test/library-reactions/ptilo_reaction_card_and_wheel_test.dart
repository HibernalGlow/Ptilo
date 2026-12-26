import 'dart:async';
import 'dart:ui' show PointerDeviceKind;

import 'package:flutter/gestures.dart' show kSecondaryButton;
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_picker_sheet.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_store.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_wheel_settings_section.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_card_settings_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';

PtiloArtworkItem _artwork({String id = '42'}) => PtiloArtworkItem(
  id: id,
  title: 'Test Artwork $id',
  translatedTitle: 'Test Artwork $id',
  artistId: 'artist:7',
  artistName: 'Tester',
  translatedArtistName: 'Tester',
  width: 900,
  height: 1200,
  pageCount: 1,
  bookmarkCount: 123,
  tags: const ['original', 'landscape'],
  topColor: const Color(0xFF334455),
  bottomColor: const Color(0xFF112233),
  artistStatus: const ArtistStatusSnapshot(
    state: ArtistRelationshipState.neutral,
  ),
  previewUrl: '',
  pageUrls: const [],
  sourceId: 'pixiv',
);

class _TestHarness {
  _TestHarness({this.onBookmark}) {
    transport = LoopbackPtiloTransport();
    client = PtiloCoreClient(transport: transport);
    settingsStore = PtiloSettingsStore(client: client);
    cueStore = BookmarkArtistCueStore();
    reactionStore = PtiloReactionStore(
      client: client,
      settingsStore: settingsStore,
      onAutoBookmarkArtwork: onBookmark,
    );
  }

  final Future<void> Function(PtiloArtworkItem art)? onBookmark;
  late final LoopbackPtiloTransport transport;
  late final PtiloCoreClient client;
  late final PtiloSettingsStore settingsStore;
  late final BookmarkArtistCueStore cueStore;
  late final PtiloReactionStore reactionStore;

  Future<void> init() async {
    await settingsStore.hydrate();
    await reactionStore.hydrate();
  }

  void dispose() {
    reactionStore.dispose();
    cueStore.dispose();
    settingsStore.dispose();
  }
}

Widget _wrapCardApp({
  required _TestHarness harness,
  required PtiloArtworkItem artwork,
  required ThemeData theme,
  PtiloCardInfoStyle infoStyle = PtiloCardInfoStyle.overlay,
  bool isKept = false,
  bool bookmarked = false,
  double cardWidth = 210,
  VoidCallback? onToggleBookmark,
}) {
  return TranslationProvider(
    child: MaterialApp(
      theme: theme,
      home: VenireExpressiveThemeBridge(
        child: Scaffold(
          body: Center(
            child: PtiloReactionScope(
              store: harness.reactionStore,
              child: PtiloCardSettingsScope(
                store: harness.settingsStore,
                child: SizedBox(
                  width: cardWidth,
                  child: PtiloOverlayArtworkCard(
                    artwork: artwork,
                    sourcePrefix: 'test',
                    bookmarkCue: harness.cueStore,
                    bookmarked: bookmarked,
                    isKept: isKept,
                    infoStyle: infoStyle,
                    favoriteTags: const {},
                    blockedTags: const {},
                    enableMultiCarousel: false,
                    enableHoverMagnifier: false,
                    aspectRatio: 0.75,
                    onOpenDetail: () {},
                    onToggleBookmark: onToggleBookmark ?? () {},
                    onOpenArtist: () {},
                    onToggleKeep: () {},
                  ),
                ),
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

  testWidgets('三样式 x Expressive/EnergyUI 零溢出且卡片高度零增加，支持窄卡折叠', (
    tester,
  ) async {
    final themes = [
      VenireTheme.build(
        brightness: Brightness.light,
        preset: VenirePalettePreset.ptiloSage,
      ),
      VenireTheme.build(
        brightness: Brightness.light,
        preset: VenirePalettePreset.energy,
      ),
    ];

    for (final theme in themes) {
      for (final style in PtiloCardInfoStyle.values) {
        final harness = _TestHarness();
        await harness.init();
        addTearDown(harness.dispose);
        final art = _artwork(id: '${style.name}_${theme.hashCode}');

        // 1. Empty resting state -> 0 chrome
        await tester.pumpWidget(
          _wrapCardApp(
            harness: harness,
            artwork: art,
            theme: theme,
            infoStyle: style,
          ),
        );
        await tester.pumpAndSettle();
        expect(tester.takeException(), isNull);
        final emptyHeight = tester
            .getSize(find.byType(PtiloOverlayArtworkCard))
            .height;
        expect(find.byKey(const ValueKey('ptilo_card_plain_keep_badge')), findsNothing);
        expect(find.byKey(const ValueKey('venire_reaction_pill_heart')), findsNothing);

        // 2. Plain Keep -> shows [📦] with identical height
        await tester.pumpWidget(
          _wrapCardApp(
            harness: harness,
            artwork: art,
            theme: theme,
            infoStyle: style,
            isKept: true,
          ),
        );
        await tester.pumpAndSettle();
        expect(tester.takeException(), isNull);
        expect(
          find.byKey(const ValueKey('ptilo_card_plain_keep_badge')),
          findsOneWidget,
        );
        expect(
          tester.getSize(find.byType(PtiloOverlayArtworkCard)).height,
          moreOrLessEquals(emptyHeight, epsilon: 0.01),
        );

        // 3. 4 reactions -> up to 3 pills + "+1" (no numeric counts), identical height
        final key = PtiloReactionStore.artworkSubjectKey(art);
        for (final id in ['heart', 'fire', 'style', 'comp']) {
          await harness.reactionStore.toggleReaction(
            subject: PtiloReactionSubject.artwork,
            subjectKey: key,
            emojiId: id,
            artwork: art,
          );
        }
        await tester.pumpAndSettle();
        expect(tester.takeException(), isNull);
        expect(
          find.byKey(const ValueKey('venire_reaction_pill_heart')),
          findsOneWidget,
        );
        expect(
          find.byKey(const ValueKey('venire_reaction_pill_fire')),
          findsOneWidget,
        );
        expect(
          find.byKey(const ValueKey('venire_reaction_pill_style')),
          findsOneWidget,
        );
        expect(
          find.byKey(const ValueKey('venire_reaction_pill_comp')),
          findsNothing,
        );
        expect(
          find.byKey(const ValueKey('venire_reaction_pill_overflow')),
          findsOneWidget,
        );
        expect(
          tester.getSize(find.byType(PtiloOverlayArtworkCard)).height,
          moreOrLessEquals(emptyHeight, epsilon: 0.01),
        );

        // 4. Narrow card (100px) -> collapses to single summary pill without overflow
        await tester.pumpWidget(
          _wrapCardApp(
            harness: harness,
            artwork: art,
            theme: theme,
            infoStyle: style,
            cardWidth: 100,
          ),
        );
        await tester.pumpAndSettle();
        expect(tester.takeException(), isNull);
        expect(
          find.byKey(const ValueKey('venire_reaction_pill_overflow')),
          findsOneWidget,
        );
        expect(
          find.byKey(const ValueKey('venire_reaction_pill_fire')),
          findsNothing,
        );
      }
    }
  });

  testWidgets('点击右上角胶囊立即移除并弹出 5 秒撤销条，点击 +N 打开完整选择器', (
    tester,
  ) async {
    final harness = _TestHarness();
    await harness.init();
    addTearDown(harness.dispose);
    final art = _artwork();
    final key = PtiloReactionStore.artworkSubjectKey(art);

    for (final id in ['heart', 'fire', 'style', 'comp']) {
      await harness.reactionStore.toggleReaction(
        subject: PtiloReactionSubject.artwork,
        subjectKey: key,
        emojiId: id,
        artwork: art,
      );
    }

    await tester.pumpWidget(
      _wrapCardApp(
        harness: harness,
        artwork: art,
        theme: VenireTheme.build(
          brightness: Brightness.light,
          preset: VenirePalettePreset.ptiloSage,
        ),
      ),
    );
    await tester.pumpAndSettle();

    // Tap heart pill -> removes heart and shows 5s undo snackbar
    await tester.tap(find.byKey(const ValueKey('venire_reaction_pill_heart')));
    // The toast animates its countdown for the whole undo window.
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 350));
    expect(
      harness.reactionStore
          .activeEmojisFor(PtiloReactionSubject.artwork, key)
          .map((e) => e.emojiId)
          .toList(),
      ['fire', 'style', 'comp'],
    );
    expect(find.text(t.ptilo.reaction_undo), findsOneWidget);

    // Undo restores heart
    await tester.tap(find.text(t.ptilo.reaction_undo));
    await tester.pumpAndSettle();
    expect(
      harness.reactionStore
          .activeEmojisFor(PtiloReactionSubject.artwork, key)
          .map((e) => e.emojiId),
      contains('heart'),
    );

    // Tap +1 overflow pill -> opens Full Picker
    await tester.tap(
      find.byKey(const ValueKey('venire_reaction_pill_overflow')),
    );
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('ptilo_reaction_picker_search')),
      findsOneWidget,
    );
  });

  testWidgets('[♥] 短按保持原收藏+快跳，按住拖甩触发轮盘且抑制快跳、不触发远端收藏', (
    tester,
  ) async {
    var bookmarkTaps = 0;
    final harness = _TestHarness(
      onBookmark: (_) async => bookmarkTaps++,
    );
    await harness.init();
    addTearDown(harness.dispose);
    final art = _artwork();
    final key = PtiloReactionStore.artworkSubjectKey(art);

    await tester.pumpWidget(
      _wrapCardApp(
        harness: harness,
        artwork: art,
        theme: VenireTheme.build(
          brightness: Brightness.light,
          preset: VenirePalettePreset.ptiloSage,
        ),
        infoStyle: PtiloCardInfoStyle.minimal,
        onToggleBookmark: () => bookmarkTaps++,
      ),
    );
    await tester.pumpAndSettle();

    final heartAnchor = find.byType(BookmarkArtistAnchor);
    expect(heartAnchor, findsOneWidget);

    // 1. Short tap keeps bookmark + 3.2s Artist Quick-Jump cue
    await tester.tap(heartAnchor);
    await tester.pump(const Duration(milliseconds: 50));
    expect(bookmarkTaps, 1);

    // Clear cue timer window cleanly before hold-drag check
    await tester.pump(const Duration(seconds: 4));

    // 2. Press-hold-drag upward onto slot 0 ('heart') -> opens wheel,
    // suppresses artist quick-jump cue, toggles 'heart', auto-enters Keep,
    // and does NOT increment bookmarkTaps (autoBookmarkOnReact defaults false).
    final center = tester.getCenter(heartAnchor);
    final gesture = await tester.startGesture(center);
    await tester.pump(const Duration(milliseconds: 220));
    expect(
      find.byKey(const ValueKey('venire_reaction_wheel_scrim')),
      findsOneWidget,
    );

    await gesture.moveBy(const Offset(0, -80));
    await tester.pump();
    await gesture.up();
    await tester.pumpAndSettle();

    expect(bookmarkTaps, 1);
    final state = harness.reactionStore.stateFor(
      PtiloReactionSubject.artwork,
      key,
    );
    expect(state?.emojiIds, ['heart']);
    expect(state?.isKept, isTrue);
  });

  testWidgets('touch context action opens wheel with the newest custom emoji', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(360, 780);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    final harness = _TestHarness();
    await harness.init();
    addTearDown(harness.dispose);
    final art = _artwork();
    final latest = await harness.reactionStore.upsertCustomEmoji(
      glyph: '🍒',
      label: 'Cherry',
    );
    await tester.pumpWidget(
      _wrapCardApp(
        harness: harness,
        artwork: art,
        theme: VenireTheme.build(
          brightness: Brightness.dark,
          preset: VenirePalettePreset.ptiloSage,
        ),
      ),
    );
    await tester.pumpAndSettle();
    await tester.longPress(find.byType(PtiloOverlayArtworkCard));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('ptilo_ctx_emoji_reaction')));
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('ptilo_reaction_picker_search')),
      findsNothing,
    );
    final shortcut = find.byKey(
      ValueKey('venire_reaction_slot_2_${latest.emojiId}'),
    );
    await tester.tap(shortcut);
    await tester.pumpAndSettle();
    expect(
      harness.reactionStore
          .stateFor(
            PtiloReactionSubject.artwork,
            PtiloReactionStore.artworkSubjectKey(art),
          )
          ?.emojiIds,
      [latest.emojiId],
    );
  });

  testWidgets('桌面悬停显现轻量 [＋] 连续多选与右键菜单 Emoji 兜底入口', (tester) async {
    final harness = _TestHarness();
    await harness.init();
    addTearDown(harness.dispose);
    final art = _artwork();
    final key = PtiloReactionStore.artworkSubjectKey(art);

    await tester.pumpWidget(
      _wrapCardApp(
        harness: harness,
        artwork: art,
        theme: VenireTheme.build(
          brightness: Brightness.light,
          preset: VenirePalettePreset.ptiloSage,
        ),
      ),
    );
    await tester.pumpAndSettle();

    final addKey = ValueKey('ptilo_card_reaction_add_${art.id}');
    expect(find.byKey(addKey), findsNothing);

    // Desktop hover reveals ghost [+]
    final mouse = await tester.createGesture(kind: PointerDeviceKind.mouse);
    await mouse.addPointer(location: Offset.zero);
    addTearDown(mouse.removePointer);
    await mouse.moveTo(tester.getCenter(find.byType(PtiloOverlayArtworkCard)));
    await tester.pumpAndSettle();
    expect(find.byKey(addKey), findsOneWidget);

    // Tap ghost [+] -> opens sticky wheel; tapping 2 slots keeps wheel open
    await tester.tap(find.byKey(addKey));
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('venire_reaction_wheel_scrim')),
      findsOneWidget,
    );

    await tester.tap(find.byKey(const ValueKey('venire_reaction_slot_0_fire')));
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('venire_reaction_wheel_scrim')),
      findsOneWidget,
    );
    await tester.tap(
      find.byKey(const ValueKey('venire_reaction_slot_0_style')),
    );
    await tester.pumpAndSettle();
    expect(
      harness.reactionStore
          .activeEmojisFor(PtiloReactionSubject.artwork, key)
          .map((e) => e.emojiId)
          .toList(),
      ['fire', 'style'],
    );

    // Dismiss sticky wheel via scrim
    await tester.tapAt(const Offset(6, 6));
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('venire_reaction_wheel_scrim')),
      findsNothing,
    );

    // Secondary click context menu has fallback 'Emoji 评价' opening Full Picker
    await tester.tapAt(
      tester.getCenter(find.byType(PtiloOverlayArtworkCard)),
      buttons: kSecondaryButton,
    );
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('ptilo_ctx_emoji_reaction')),
      findsOneWidget,
    );
    await tester.tap(find.byKey(const ValueKey('ptilo_ctx_emoji_reaction')));
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('ptilo_reaction_picker_search')),
      findsOneWidget,
    );
  });

  testWidgets('完整选择器按等价标签搜索、近期行不影响轮盘固定顺序，及设置面板开关与第二环', (
    tester,
  ) async {
    final harness = _TestHarness();
    await harness.init();
    addTearDown(harness.dispose);
    final art = _artwork();
    final key = PtiloReactionStore.artworkSubjectKey(art);

    final customEmoji = await harness.reactionStore.upsertCustomEmoji(
      glyph: '🦾',
      label: '机能美学',
      groupKey: 'style',
      equivalentTag: 'cyberpunk',
    );
    await harness.reactionStore.toggleReaction(
      subject: PtiloReactionSubject.artwork,
      subjectKey: key,
      emojiId: 'story',
      artwork: art,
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
                store: harness.reactionStore,
                child: Builder(
                  builder: (ctx) => Column(
                    children: [
                      TextButton(
                        key: const ValueKey('open_picker_btn'),
                        onPressed: () => unawaited(
                          showPtiloReactionPickerSheet(
                            ctx,
                            store: harness.reactionStore,
                            subject: PtiloReactionSubject.artwork,
                            subjectKey: key,
                            artwork: art,
                          ),
                        ),
                        child: const Text('open'),
                      ),
                      Expanded(
                        child: SingleChildScrollView(
                          child: PtiloReactionWheelSettingsSection(
                            settingsStore: harness.settingsStore,
                            reactionStore: harness.reactionStore,
                          ),
                        ),
                      ),
                    ],
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    // 1. Settings defaults & toggles
    expect(harness.reactionStore.autoBookmarkOnReact, isFalse);
    expect(harness.reactionStore.wheelConfig.secondRingEnabled, isFalse);
    expect(
      find.byKey(const ValueKey('ptilo_wheel_outer_slot_0')),
      findsNothing,
    );

    await tester.tap(
      find.byKey(const ValueKey('ptilo_reaction_auto_bookmark_switch')),
    );
    await tester.pumpAndSettle();
    expect(harness.reactionStore.autoBookmarkOnReact, isTrue);

    await tester.tap(
      find.byKey(const ValueKey('ptilo_reaction_second_ring_switch')),
    );
    await tester.pumpAndSettle();
    expect(harness.reactionStore.wheelConfig.secondRingEnabled, isTrue);
    expect(
      find.byKey(const ValueKey('ptilo_wheel_outer_slot_0')),
      findsOneWidget,
    );

    // 2. Open Full Picker -> recent row shows 'story', wheel order unchanged
    await tester.tap(find.byKey(const ValueKey('open_picker_btn')));
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('ptilo_reaction_picker_recent_row')),
      findsOneWidget,
    );
    expect(
      harness.reactionStore.wheelConfig.innerSlotIds,
      VenireReactionWheelConfig.defaultInnerSlotIds,
    );

    // Search by equivalentTag 'cyberpunk' -> finds custom emoji '机能美学'
    await tester.enterText(
      find.byKey(const ValueKey('ptilo_reaction_picker_search')),
      'cyberpunk',
    );
    await tester.pumpAndSettle();
    final customChip = find.byKey(
      ValueKey('ptilo_picker_emoji_${customEmoji.emojiId}'),
    );
    expect(customChip, findsOneWidget);
    expect(
      find.descendant(of: customChip, matching: find.text('机能美学')),
      findsOneWidget,
    );
    expect(find.byKey(const ValueKey('ptilo_picker_emoji_heart')), findsNothing);
  });
}
