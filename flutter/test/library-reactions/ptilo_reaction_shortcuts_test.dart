import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_inline_row.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_shortcuts.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';

void main() {
  const work = PtiloReactionSubject.artwork;
  const artist = PtiloReactionSubject.artist;
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  testWidgets('new custom and per-scope recents survive store recreation', (
    tester,
  ) async {
    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final original = PtiloReactionStore(client: client);
    await original.hydrate();
    expect(original.wheelShortcuts(work, {}), isEmpty);
    for (var i = 0; i < 7; i++) {
      await original.upsertCustomEmoji(glyph: '🍏', label: 'Apple $i');
    }
    await original.toggleReaction(
      subject: work,
      subjectKey: 'pixiv:42',
      emojiId: 'color',
    );
    await original.toggleReaction(
      subject: artist,
      subjectKey: 'pixiv:7',
      emojiId: 'story',
    );
    final latest = await original.upsertCustomEmoji(
      glyph: '🍒',
      label: 'Cherry',
    );
    original.dispose();

    final store = PtiloReactionStore(client: client);
    addTearDown(store.dispose);
    await store.hydrate();
    final artworkItems = store.wheelShortcuts(work, {'color'});
    expect(artworkItems, hasLength(6));
    expect(artworkItems.first.id, latest.emojiId);
    expect(artworkItems[1].id, 'color');
    expect(artworkItems[1].selected, isTrue);
    expect(artworkItems.map((e) => e.id), isNot(contains('story')));
    final artistItems = store.wheelShortcuts(artist, {});
    expect(artistItems[1].id, 'story');
    expect(artistItems.map((e) => e.id), isNot(contains('color')));
    await store.updateWheelConfig(
      store.wheelConfig.copyWith(
        secondRingEnabled: true,
        innerSlotIds: ['heart', 'fire', 'style', latest.emojiId],
      ),
    );
    final extras = store.wheelShortcuts(work, {}).map((e) => e.id);
    expect(extras, isNot(contains('color')));
    expect(extras, isNot(contains(latest.emojiId)));
    expect(extras.toSet(), hasLength(6));
    await store.deleteCustomEmoji(extras.first);
    expect(
      store.wheelShortcuts(work, {}).map((e) => e.id),
      isNot(contains(extras.first)),
    );
  });

  testWidgets('artist touch opens sectors and keeps visible shortcuts stable', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(1200, 2670);
    tester.view.devicePixelRatio = 3;
    addTearDown(tester.view.reset);
    final store = PtiloReactionStore(
      client: PtiloCoreClient(transport: LoopbackPtiloTransport()),
    );
    addTearDown(store.dispose);
    await store.hydrate();
    await tester.pumpWidget(
      TranslationProvider(
        child: MaterialApp(
          home: Scaffold(
            body: PtiloReactionScope(
              store: store,
              child: const Center(
                child: PtiloReactionInlineRow.artist(artistId: '7'),
              ),
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    final add = find.byKey(const ValueKey('ptilo_inline_reaction_add_artist'));
    await tester.tap(add);
    await tester.pumpAndSettle();
    await tester.tap(
      find.byKey(const ValueKey('venire_reaction_wheel_more_btn')),
    );
    await tester.pumpAndSettle();
    await tester.tap(
      find.byKey(const ValueKey('ptilo_reaction_picker_create_custom')),
    );
    await tester.pumpAndSettle();
    await tester.enterText(
      find.byKey(const ValueKey('ptilo_custom_emoji_glyph_input')),
      '🍒',
    );
    await tester.enterText(
      find.byKey(const ValueKey('ptilo_custom_emoji_name_input')),
      'Cherry',
    );
    await tester.tap(find.byKey(const ValueKey('ptilo_custom_emoji_save_btn')));
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('ptilo_reaction_picker_done')));
    await tester.pumpAndSettle();
    final latest = store.catalog.singleWhere(
      (emoji) => emoji.label == 'Cherry',
    );
    expect(store.recentEmojisFor(artist), isEmpty);
    final shortcut = find.byKey(
      ValueKey('venire_reaction_slot_2_${latest.emojiId}'),
    );
    await tester.tap(add);
    await tester.pumpAndSettle();
    final position = tester.getCenter(shortcut);
    await tester.tap(shortcut);
    await tester.pumpAndSettle();
    expect(tester.getCenter(shortcut), position);
    expect(store.stateFor(artist, 'pixiv:7')?.emojiIds, [latest.emojiId]);
    expect(store.stateFor(work, 'pixiv:7'), isNull);
    await tester.tapAt(const Offset(8, 8));
    await tester.pumpAndSettle();
    await tester.tap(add);
    await tester.pumpAndSettle();
    expect(shortcut, findsOneWidget);
    await tester.tap(
      find.byKey(const ValueKey('venire_reaction_wheel_more_btn')),
    );
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('ptilo_reaction_picker_search')),
      findsOneWidget,
    );
  });
}
