import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart' as app;
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/translation/ptilo_detail_translation_scope.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_board_widgets.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_grouping_widgets.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_translation_scope.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

void main() {
  test(
    'PtiloSearchDictionaryCache caches hits & misses, syncs incrementally, '
    'supports multi-token queries, and invalidates single tags cleanly',
    () async {
      final transport = _RecordingDictTransport({
        'アークナイツ': (
          displayName: '明日方舟',
          source: 'curated_community',
          categories: ['game'],
        ),
        'オリジナル': (
          displayName: '原创',
          source: 'user_manual_locked',
          categories: ['original'],
        ),
        '原神': (
          displayName: '原神',
          source: 'curated_community',
          categories: ['game'],
        ),
      });
      final client = PtiloCoreClient(transport: transport);

      // 1. Initial sync fetches both tags in one batch.
      await PtiloSearchDictionaryCache.syncTerms(
        client: client,
        siteNamespace: 'pixiv',
        terms: const ['アークナイツ', 'unknown_xyz'],
      );
      expect(transport.dictBatches, hasLength(1));
      expect(
        transport.dictBatches.single,
        unorderedEquals(['アークナイツ', 'unknown_xyz']),
      );

      // 2. Repeated sync with same terms (including negative miss) makes 0 calls.
      await PtiloSearchDictionaryCache.syncTerms(
        client: client,
        siteNamespace: 'pixiv',
        terms: const ['アークナイツ', 'unknown_xyz'],
      );
      expect(transport.dictBatches, hasLength(1));

      // 3. Adding a new term fetches ONLY the new tag incrementally.
      await PtiloSearchDictionaryCache.syncTerms(
        client: client,
        siteNamespace: 'pixiv',
        terms: const ['アークナイツ', 'unknown_xyz', 'オリジナル'],
      );
      expect(transport.dictBatches, hasLength(2));
      expect(transport.dictBatches.last, ['オリジナル']);

      // 4. Multi-token query reuses already cached sub-tokens and assembles display.
      await PtiloSearchDictionaryCache.syncTerms(
        client: client,
        siteNamespace: 'pixiv',
        terms: const ['アークナイツ オリジナル'],
      );
      // Only the combined string itself is missing; sub-tokens are already cached.
      expect(transport.dictBatches, hasLength(3));
      expect(transport.dictBatches.last, ['アークナイツ オリジナル']);

      final snap = PtiloSearchDictionaryCache.resolveSnapshot(
        client: client,
        siteNamespace: 'pixiv',
        terms: const ['アークナイツ', 'アークナイツ オリジナル', 'unknown_xyz'],
      );
      expect(snap.tagTranslations['アークナイツ'], '明日方舟');
      expect(snap.tagTranslations['アークナイツ オリジナル'], '明日方舟 原创');
      expect(snap.tagCategories['アークナイツ'], ['game']);
      expect(snap.tagCategories['アークナイツ オリジナル'], ['game', 'original']);
      expect(snap.fallbackTexts, ['unknown_xyz']);

      // 5. Targeted invalidation refreshes ONLY the mutated tag.
      transport.dict['アークナイツ'] = (
        displayName: '方舟(锁定)',
        source: 'user_manual_locked',
        categories: ['game'],
      );
      PtiloSearchDictionaryCache.invalidateTagForClient(
        client,
        siteNamespace: 'pixiv',
        rawTag: 'アークナイツ',
      );
      await Future<void>.delayed(Duration.zero);
      expect(transport.dictBatches, hasLength(4));
      expect(transport.dictBatches.last, ['アークナイツ']);
      final updated = PtiloSearchDictionaryCache.resolveSnapshot(
        client: client,
        siteNamespace: 'pixiv',
        terms: const ['アークナイツ'],
      );
      expect(updated.tagTranslations['アークナイツ'], '方舟(锁定)');

      // 6. clearCache resets cache completely.
      PtiloSearchDictionaryCache.clearCache(client);
      await PtiloSearchDictionaryCache.syncTerms(
        client: client,
        siteNamespace: 'pixiv',
        terms: const ['アークナイツ'],
      );
      expect(transport.dictBatches, hasLength(5));
    },
  );

  testWidgets(
    'Search history, presets, favorite tags & trending tags integrate '
    'dictionary + fallback translation while preserving raw search terms',
    (tester) async {
      final transport = _RecordingDictTransport(
        {
          'アークナイツ': (
            displayName: '明日方舟',
            source: 'curated_community',
            categories: ['game'],
          ),
          'ブルーアーカイブ': (
            displayName: '碧蓝档案',
            source: 'user_manual',
            categories: ['game'],
          ),
        },
        engineTranslations: const {'unmapped_jp': '未收录词译名'},
      );
      final client = PtiloCoreClient(transport: transport);
      final controller = PtiloWorkspaceController(client: client)
        ..searchHistory.clear()
        ..pinnedKeywords.clear()
        ..searchPresets.clear()
        ..favoriteTags.clear()
        ..searchHistory.addAll(['アークナイツ', 'unmapped_jp'])
        ..pinnedKeywords.addAll(['ブルーアーカイブ'])
        ..searchPresets.addAll([
          const PtiloSearchPreset(
            id: 'p1',
            name: 'アークナイツ',
            query: 'アークナイツ',
            sort: 'popular_desc',
            hideAi: false,
            hideR18: false,
            minBookmarks: 0,
            autoCheckEnabled: true,
            lastKnownCount: 10,
            unreadNewCount: 0,
          ),
        ]);

      String? searchedTerm;
      PtiloSearchPreset? appliedPreset;

      await tester.pumpWidget(
        MaterialApp(
          builder: (_, child) => app.TranslationProvider(child: child!),
          home: Scaffold(
            body: PtiloSearchTranslationHost(
              controller: controller,
              builder: (context) => SingleChildScrollView(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    const PtiloDetailTranslateAction(),
                    PtiloSearchPresetWidgetCard(
                      controller: controller,
                      isCompact: false,
                      canOverwrite: false,
                      onApplyPreset: (p) => appliedPreset = p,
                    ),
                    PtiloSearchHistoryWidgetCard(
                      controller: controller,
                      isCompact: false,
                      onSearchTerm: (t) => searchedTerm = t,
                      onOpenVisibilitySettings: () {},
                    ),
                    PtiloSearchFavoriteTagsWidgetCard(
                      tags: const ['#ブルーアーカイブ'],
                      onSearchTag: (t) => searchedTerm = t,
                    ),
                  ],
                ),
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      // Dictionary hits render immediately (zero engine compute) as bilingual.
      expect(find.text('アークナイツ / 明日方舟'), findsNWidgets(2));
      expect(find.text('ブルーアーカイブ / 碧蓝档案'), findsNWidgets(2));
      expect(find.text('unmapped_jp'), findsOneWidget);
      expect(
        find.byKey(
          const ValueKey('ptilo_tag_origin_dictionary_curated_community'),
        ),
        findsWidgets,
      );

      // Tapping a translated history pill still searches the ORIGINAL raw term.
      await tester.tap(find.text('アークナイツ / 明日方舟').last);
      await tester.pump();
      expect(searchedTerm, 'アークナイツ');

      // Tapping a translated preset chip still applies the original preset.
      await tester.tap(find.text('アークナイツ / 明日方舟').first);
      await tester.pump();
      expect(appliedPreset?.query, 'アークナイツ');

      // Triggering fallback translation translates ONLY terms missing from dict.
      await tester.tap(find.byKey(const ValueKey('ptilo_detail_translate')));
      await tester.pumpAndSettle();

      expect(transport.translateBatches, hasLength(1));
      expect(transport.translateBatches.single, ['unmapped_jp']);
      expect(find.text('未收录词译名'), findsOneWidget);
      expect(
        find.byKey(const ValueKey('ptilo_tag_origin_engine_google')),
        findsOneWidget,
      );
    },
  );

  test('ptiloGroupSearchItemsByTimeline buckets items chronologically', () {
    final now = DateTime(2026, 12, 15, 20, 30);
    final items = <({String label, int ts})>[
      (label: 'unknown', ts: 0),
      (label: 'earlier', ts: DateTime(2026, 10, 1, 9, 0).millisecondsSinceEpoch),
      (label: 'month', ts: DateTime(2026, 12, 2, 12, 0).millisecondsSinceEpoch),
      (label: 'week', ts: DateTime(2026, 12, 12, 18, 0).millisecondsSinceEpoch),
      (
        label: 'yesterday',
        ts: DateTime(2026, 12, 14, 14, 20).millisecondsSinceEpoch,
      ),
      (label: 'today', ts: DateTime(2026, 12, 15, 19, 35).millisecondsSinceEpoch),
    ];
    final buckets = ptiloGroupSearchItemsByTimeline(
      items,
      (e) => e.ts,
      now: now,
    );
    expect(buckets.map((b) => b.label).toList(), [
      '今天',
      '昨天',
      '近 7 天',
      '本月',
      '更早',
      '未记录时间',
    ]);
    expect(buckets.first.items.single.label, 'today');
    expect(
      ptiloFormatSearchTimelineTime(items.last.ts, now: now),
      '19:35',
    );
    expect(
      ptiloFormatSearchTimelineTime(items[4].ts, now: now),
      '昨天 14:20',
    );
  });

  testWidgets(
    'Category grouping defaults ON, presets isolate by active site, and timeline view toggles cleanly',
    (tester) async {
      final transport = _RecordingDictTransport({
        'アークナイツ': (
          displayName: '明日方舟',
          source: 'curated_community',
          categories: ['game'],
        ),
        'オリジナル': (
          displayName: '原创',
          source: 'curated_community',
          categories: ['original'],
        ),
      });
      final client = PtiloCoreClient(transport: transport);
      final nowMs = DateTime.now().millisecondsSinceEpoch;
      final yesterdayMs = nowMs - const Duration(days: 1).inMilliseconds;
      final controller = PtiloWorkspaceController(client: client)
        ..searchHistory.addAll(['アークナイツ', 'オリジナル'])
        ..searchHistoryTimestamps.addAll({
          'アークナイツ': nowMs,
          'オリジナル': yesterdayMs,
        })
        ..searchPresets.addAll([
          PtiloSearchPreset(
            id: 'pixiv_1',
            name: 'アークナイツ',
            query: 'アークナイツ',
            providerId: 'pixiv',
            updatedAt: nowMs,
          ),
          PtiloSearchPreset(
            id: 'danbooru_1',
            name: 'blue_archive',
            query: 'blue_archive',
            providerId: 'danbooru',
            updatedAt: yesterdayMs,
          ),
        ]);

      await tester.pumpWidget(
        MaterialApp(
          builder: (_, child) => app.TranslationProvider(child: child!),
          home: Scaffold(
            body: PtiloSearchTranslationHost(
              controller: controller,
              builder: (context) => SingleChildScrollView(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    PtiloSearchPresetWidgetCard(
                      controller: controller,
                      isCompact: false,
                      canOverwrite: false,
                      onApplyPreset: (_) {},
                    ),
                    PtiloSearchHistoryWidgetCard(
                      controller: controller,
                      isCompact: false,
                      onSearchTerm: (_) {},
                      onOpenVisibilitySettings: () {},
                    ),
                    PtiloSearchFavoriteTagsWidgetCard(
                      tags: const ['アークナイツ', 'オリジナル'],
                      onSearchTag: (_) {},
                    ),
                  ],
                ),
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      // 1. Category grouping is ON by default across presets, history, and favorite tags.
      expect(find.byType(PtiloSearchCategoryGroupHeader), findsWidgets);

      // 2. Presets default to isolating by active site (pixiv): danbooru preset hidden.
      expect(find.text('blue_archive'), findsNothing);
      await tester.tap(find.byKey(const ValueKey('search_preset_site_scope_toggle')));
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const ValueKey('ptilo_local_site_all_prisma')));
      await tester.pumpAndSettle();
      expect(find.text('blue_archive'), findsOneWidget);

      // 3. Toggling timeline mode on History renders chronological buckets.
      await tester.tap(find.byKey(const ValueKey('search_history_timeline_toggle')));
      await tester.pumpAndSettle();
      expect(find.text('今天'), findsOneWidget);
      expect(find.text('昨天'), findsOneWidget);
    },
  );
}

typedef _MockDictRow = ({
  String displayName,
  String source,
  List<String> categories,
});

final class _RecordingDictTransport implements PtiloCoreTransport {
  _RecordingDictTransport(
    this.dict, {
    this.engineTranslations = const {},
  });

  final Map<String, _MockDictRow> dict;
  final Map<String, String> engineTranslations;
  final dictBatches = <List<String>>[];
  final translateBatches = <List<String>>[];

  @override
  String get transportName => 'test-search-dict';

  @override
  bool get isConnected => true;

  @override
  Future<void> connect() async {}

  @override
  Future<void> disconnect() async {}

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    if (method == 'tags.translate_batch') {
      final tags = [for (final t in (params['tags'] as List? ?? const [])) '$t'];
      dictBatches.add(tags);
      final items = <Map<String, Object?>>[
        for (final tag in tags)
          if (dict[tag] case final row?)
            {
              'tag': tag,
              'found': true,
              'displayName': row.displayName,
              'card': {
                'siteNamespace': params['site'] ?? 'pixiv',
                'rawTag': tag,
                'normalizedTag': tag.toLowerCase(),
                'categories': row.categories,
                'preferredDisplay': {
                  'locale': 'zh_CN',
                  'displayName': row.displayName,
                  'source': row.source,
                  'isLocked': row.source == 'user_manual_locked',
                },
              },
            }
          else
            {'tag': tag, 'found': false, 'displayName': null, 'card': null},
      ];
      return _ok({
        'site': params['site'] ?? 'pixiv',
        'locale': 'zh_CN',
        'onlineLookupUsed': false,
        'llmFallbackUsed': false,
        'items': items,
      });
    }
    if (method == 'translation.translate') {
      final texts = [
        for (final t in (params['texts'] as List? ?? const [])) '$t',
      ];
      translateBatches.add(texts);
      return _ok({
        'texts': [for (final t in texts) engineTranslations[t] ?? t],
        'providers': [for (var i = 0; i < texts.length; i++) 0],
      });
    }
    return _ok({});
  }

  PtiloBridgeResponse _ok(Map<String, Object?> data) => PtiloBridgeResponse(
    id: 'test-search-dict',
    ok: true,
    result: {'ok': true, 'data': data},
  );
}
