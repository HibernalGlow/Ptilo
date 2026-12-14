import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_filter_section.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_store.dart';
import 'package:ptilo_flutter/features/search/ptilo_collection_filter_bar.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';

PtiloArtworkItem _work({
  required String id,
  String artistId = 'artist:1',
  String sourceId = 'pixiv',
}) => PtiloArtworkItem(
  id: id,
  title: 'Work $id',
  translatedTitle: 'Work $id',
  artistId: artistId,
  artistName: 'Artist',
  translatedArtistName: 'Artist',
  width: 800,
  height: 1000,
  pageCount: 1,
  bookmarkCount: 50,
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

  test('PtiloReactionFilter 序列化、summaryChips 与单维度清除一致', () {
    const filter = PtiloUnifiedFilter(
      reactionFilter: PtiloReactionFilter(
        artworkEmojiIds: ['heart', 'fire'],
        artworkMatchMode: 'all',
        artistEmojiIds: ['style'],
        artistMatchMode: 'any',
        keepScope: 'plain_keep_only',
      ),
    );
    expect(filter.isActive, isTrue);
    final decoded = PtiloUnifiedFilter.fromJson(filter.toJson());
    expect(decoded, filter);

    final chips = filter.summaryChips.map((c) => c.$1).toList();
    expect(chips, ['reaction_artwork', 'reaction_artist', 'reaction_keep_scope']);

    final clearedArtist = filter.clearDimension('reaction_artist');
    expect(clearedArtist.reactionFilter.artistEmojiIds, isEmpty);
    expect(clearedArtist.reactionFilter.artworkEmojiIds, ['heart', 'fire']);
    expect(clearedArtist.reactionFilter.keepScope, 'plain_keep_only');
  });

  testWidgets('统一筛选器支持作品 any/all/exclude、跨作用域画师+作品组合、纯留存分组与胶囊移除', (
    tester,
  ) async {
    final transport = LoopbackPtiloTransport();
    final controller = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: transport),
    );
    addTearDown(controller.dispose);
    final store = PtiloReactionStore(
      client: controller.client,
      controller: controller,
    );
    addTearDown(store.dispose);
    await store.hydrate();

    final a = _work(id: '101', artistId: 'artist:10');
    final b = _work(id: '102', artistId: 'artist:10');
    final c = _work(id: '103', artistId: 'artist:20');
    final items = [a, b, c];

    await store.toggleReaction(
      subject: PtiloReactionSubject.artwork,
      subjectKey: PtiloReactionStore.artworkSubjectKey(a),
      emojiId: 'heart',
      artwork: a,
    );
    await store.toggleReaction(
      subject: PtiloReactionSubject.artwork,
      subjectKey: PtiloReactionStore.artworkSubjectKey(a),
      emojiId: 'fire',
      artwork: a,
    );
    await store.toggleReaction(
      subject: PtiloReactionSubject.artwork,
      subjectKey: PtiloReactionStore.artworkSubjectKey(b),
      emojiId: 'style',
      artwork: b,
    );
    await store.toggleReaction(
      subject: PtiloReactionSubject.artist,
      subjectKey: PtiloReactionStore.artistSubjectKey('artist:10'),
      emojiId: 'style',
    );
    await controller.toggleKeep(c); // plain keep only

    // Cross-scope: artist 'style' AND artwork 'fire' -> [a]
    controller.setCollectionFilter(
      'test_scope',
      const PtiloUnifiedFilter(
        reactionFilter: PtiloReactionFilter(
          artistEmojiIds: ['style'],
          artworkEmojiIds: ['fire'],
        ),
      ),
    );
    controller.filterCollectionWithUnified(
      scope: 'library',
      scopeKey: 'test_scope',
      items: items,
    );
    await tester.pumpAndSettle();
    var result = controller.filterCollectionWithUnified(
      scope: 'library',
      scopeKey: 'test_scope',
      items: items,
    );
    expect(result.map((e) => e.id).toList(), ['101']);

    await tester.pumpWidget(
      TranslationProvider(
        child: MaterialApp(
          theme: VenireTheme.build(
            brightness: Brightness.light,
            preset: VenirePalettePreset.ptiloSage,
          ),
          home: Scaffold(
            body: PtiloReactionScope(
              store: store,
              child: ListenableBuilder(
                listenable: controller,
                builder: (ctx, _) => SingleChildScrollView(
                  child: Column(
                    children: [
                      PtiloCollectionActiveFilterChips(
                        controller: controller,
                        scopeKey: 'test_scope',
                        totalCount: items.length,
                        filteredCount: result.length,
                      ),
                      PtiloReactionFilterSection(
                        value: controller
                            .collectionFilterFor('test_scope')
                            .reactionFilter,
                        onChanged: (next) => controller.setCollectionFilter(
                          'test_scope',
                          PtiloUnifiedFilter(reactionFilter: next),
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

    expect(
      find.byKey(const ValueKey('ptilo_collection_chip_test_scope_reaction_artwork')),
      findsOneWidget,
    );
    expect(
      find.byKey(const ValueKey('ptilo_collection_chip_test_scope_reaction_artist')),
      findsOneWidget,
    );

    // Tap active artwork chip removes ONLY artwork reaction filter
    await tester.tap(
      find.byKey(const ValueKey('ptilo_collection_chip_test_scope_reaction_artwork')),
    );
    await tester.pumpAndSettle();
    expect(
      controller.collectionFilterFor('test_scope').reactionFilter.artworkEmojiIds,
      isEmpty,
    );
    expect(
      controller.collectionFilterFor('test_scope').reactionFilter.artistEmojiIds,
      ['style'],
    );

    // Artist 'style' alone matches both [a, b]
    controller.filterCollectionWithUnified(
      scope: 'library',
      scopeKey: 'test_scope',
      items: items,
    );
    await tester.pumpAndSettle();
    result = controller.filterCollectionWithUnified(
      scope: 'library',
      scopeKey: 'test_scope',
      items: items,
    );
    expect(result.map((e) => e.id).toList(), ['101', '102']);

    // Clear artist 'style' via UI chip, test plain_keep_only -> [c], then switch to artwork exclude 'fire' -> [b, c]
    await tester.tap(
      find.byKey(const ValueKey('ptilo_reaction_filter_artist_style')),
    );
    await tester.pumpAndSettle();
    await tester.tap(
      find.byKey(const ValueKey('ptilo_reaction_filter_keep_plain_keep_only')),
    );
    await tester.pumpAndSettle();
    controller.filterCollectionWithUnified(
      scope: 'library',
      scopeKey: 'test_scope',
      items: items,
    );
    await tester.pumpAndSettle();
    result = controller.filterCollectionWithUnified(
      scope: 'library',
      scopeKey: 'test_scope',
      items: items,
    );
    expect(result.map((e) => e.id).toList(), ['103']);

    // Switch keep scope back to all and set artwork exclude fire -> [b, c]
    await tester.tap(
      find.byKey(const ValueKey('ptilo_reaction_filter_keep_all')),
    );
    await tester.pumpAndSettle();
    await tester.tap(
      find.byKey(const ValueKey('ptilo_reaction_filter_artwork_mode_exclude')),
    );
    await tester.pumpAndSettle();
    await tester.tap(
      find.byKey(const ValueKey('ptilo_reaction_filter_artwork_fire')),
    );
    await tester.pumpAndSettle();
    controller.filterCollectionWithUnified(
      scope: 'library',
      scopeKey: 'test_scope',
      items: items,
    );
    await tester.pumpAndSettle();
    result = controller.filterCollectionWithUnified(
      scope: 'library',
      scopeKey: 'test_scope',
      items: items,
    );
    expect(result.map((e) => e.id).toList(), ['102', '103']);
  });
}
