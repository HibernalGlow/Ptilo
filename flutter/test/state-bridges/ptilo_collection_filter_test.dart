import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_unified_collection_filter_sheet.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_filter_policy.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/ptilo_app.dart';

class _FakeCollectionTransport implements PtiloCoreTransport {
  final List<({String method, Map<String, Object?> params})> calls = [];
  String? keepId;
  bool _connected = false;
  int _seq = 0;

  @override
  String get transportName => 'rust-frb-test';

  @override
  bool get isConnected => _connected;

  @override
  Future<void> connect() async => _connected = true;

  @override
  Future<void> disconnect() async => _connected = false;

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    _connected = true;
    calls.add((method: method, params: Map<String, Object?>.from(params)));
    final id = 'fake_${++_seq}';
    if (method == 'collection.filter') {
      return PtiloBridgeResponse(
        id: id,
        ok: true,
        result: {
          'ok': true,
          'data': {
            'items': [
              {'id': keepId},
            ],
          },
        },
      );
    }
    return PtiloBridgeResponse(id: id, ok: true, result: {'ok': true});
  }
}

void main() {
  test(
    'artist page tag filter routes through Rust collection.filter',
    () async {
      final transport = _FakeCollectionTransport();
      final c = PtiloWorkspaceController(
        client: PtiloCoreClient(transport: transport),
      );
      addTearDown(c.dispose);
      final works = PtiloWorkspaceController.catalog.take(3).toList();
      transport.keepId = works[1].id;

      expect(c.filterArtistWorksLocally('a1', works), works, reason: '无条件不调用');
      expect(
        transport.calls.where((e) => e.method == 'collection.filter'),
        isEmpty,
      );

      c.setArtistTagFilter('a1', 'ptilopsis');
      c.filterArtistWorksLocally('a1', works);
      await pumpEventQueue();
      final call = transport.calls.lastWhere(
        (e) => e.method == 'collection.filter',
      );
      expect(call.params['scope'], 'artist');
      expect(call.params['tag'], 'ptilopsis');
      expect(c.filterArtistWorksLocally('a1', works).map((w) => w.id), [
        works[1].id,
      ]);
    },
  );

  test('artist query sends novels with their media type to Rust', () async {
    final transport = _FakeCollectionTransport()..keepId = 'novel:201';
    final c = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: transport),
    );
    addTearDown(c.dispose);
    final novel = PtiloArtworkItem.fromNovelSummary(
      const PtiloNovelSummary(
        id: 201,
        title: 'A short story',
        authorId: 42,
        authorName: 'River Artist',
        tags: ['NovelTag'],
      ),
      followedArtistIds: {},
      bookmarkedIds: {},
      mutedTags: {},
    );
    final items = [PtiloWorkspaceController.catalog.first, novel];
    c.setCollectionFilter(
      'artist:artist:42',
      const PtiloUnifiedFilter(query: 'short'),
    );
    c.filterArtistWorksLocally('artist:42', items);
    await pumpEventQueue();
    final call = transport.calls.lastWhere(
      (e) => e.method == 'collection.filter',
    );
    expect(call.params['scope'], 'artist');
    expect(call.params['query'], 'short');
    final sent = (call.params['items'] as List).cast<Map<String, Object?>>();
    expect(sent.last['id'], 'novel:201');
    expect(sent.last['type'], 'novel');
    expect(sent.last['tags'], ['NovelTag']);
    expect(c.filterArtistWorksLocally('artist:42', items), [novel]);
    c.clearCollectionFilter('artist:artist:42');
    expect(c.filterArtistWorksLocally('artist:42', items), items);
  });

  test('search refine query routes through search_refine scope', () async {
    final transport = _FakeCollectionTransport();
    final c = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: transport),
    );
    addTearDown(c.dispose);
    final items = PtiloWorkspaceController.catalog.take(3).toList();
    transport.keepId = items[0].id;

    expect(c.refineSearchResults(items), items);
    c.setSearchRefineQuery('ptilopsis -solo');
    c.refineSearchResults(items);
    await pumpEventQueue();
    final call = transport.calls.lastWhere(
      (e) => e.method == 'collection.filter',
    );
    expect(call.params['scope'], 'search_refine');
    expect(call.params['query'], 'ptilopsis -solo');
    expect(c.refineSearchResults(items).map((w) => w.id), [items[0].id]);
  });

  test(
    'PtiloUnifiedFilter tracks activeCount, summaryChips, and clearDimension',
    () {
      const empty = PtiloUnifiedFilter();
      expect(empty.isActive, isFalse);
      expect(empty.activeCount, 0);
      expect(empty.summaryChips, isEmpty);

      const full = PtiloUnifiedFilter(
        query: 'arknights -chibi',
        tag: 'ptilopsis',
        workType: 'illust',
        sort: 'views_desc',
        usersThreshold: '1000',
        timeRange: '7d',
        ratioPattern: 'landscape',
        resolutionBucket: 'gt3000',
        aiMode: 'hide_ai',
        r18Mode: 'safe',
        hideBookmarked: true,
        applyMutes: true,
      );
      expect(full.isActive, isTrue);
      expect(full.activeCount, 12);
      final keys = full.summaryChips.map((e) => e.$1).toSet();
      expect(
        keys,
        containsAll([
          'query',
          'tag',
          'workType',
          'sort',
          'users',
          'time',
          'ratio',
          'resolution',
          'ai',
          'r18',
          'bookmarked',
          'mutes',
        ]),
      );

      final cleared = full
          .clearDimension('ratio')
          .clearDimension('resolution')
          .clearDimension('ai')
          .clearDimension('sort');
      expect(cleared.ratioPattern, 'all');
      expect(cleared.resolutionBucket, 'all');
      expect(cleared.aiMode, 'all');
      expect(cleared.sort, 'default');
      expect(cleared.activeCount, 8);
    },
  );

  test(
    'unified collection filter forwards all search-filter dimensions across scopes',
    () async {
      final transport = _FakeCollectionTransport();
      final c = PtiloWorkspaceController(
        client: PtiloCoreClient(transport: transport),
      );
      addTearDown(c.dispose);
      final items = PtiloWorkspaceController.catalog.take(3).toList();
      transport.keepId = items[2].id;

      c.setCollectionFilter(
        'following',
        const PtiloUnifiedFilter(
          query: 'landscape',
          workType: 'illust',
          sort: 'popular_desc',
          usersThreshold: '5000',
          minBookmarks: 300,
          timeRange: '1m',
          ratioPattern: 'portrait',
          resolutionBucket: '1k_3k',
          aiMode: 'hide_ai',
          r18Mode: 'safe',
          hideBookmarked: true,
          applyMutes: true,
        ),
      );
      c.filterCollectionWithUnified(
        scope: 'following',
        scopeKey: 'following',
        items: items,
      );
      await pumpEventQueue();

      final call = transport.calls.lastWhere(
        (e) => e.method == 'collection.filter',
      );
      expect(call.params['scope'], 'following');
      expect(call.params['query'], 'landscape');
      expect(call.params['mediaType'], 'illust');
      expect(call.params['sort'], 'popular_desc');
      expect(call.params['usersThreshold'], '5000');
      expect(call.params['minBookmarks'], 300);
      expect(call.params['timeRange'], '1m');
      expect(call.params['ratioPattern'], 'portrait');
      expect(call.params['resolutionBucket'], '1k_3k');
      expect(call.params['aiMode'], 'hide_ai');
      expect(call.params['r18Mode'], 'safe');
      expect(call.params['hideBookmarked'], isTrue);
      expect(call.params['applyMutes'], isTrue);
      expect(
        c
            .filterCollectionWithUnified(
              scope: 'following',
              scopeKey: 'following',
              items: items,
            )
            .map((w) => w.id),
        [items[2].id],
      );

      // Independent scopeKey stays unaffected.
      expect(c.collectionFilterFor('recommend').isActive, isFalse);
      expect(
        c.filterCollectionWithUnified(
          scope: 'recommend',
          scopeKey: 'recommend',
          items: items,
        ),
        items,
      );
    },
  );

  test(
    'search filter settings store roundtrips losslessly with PtiloUnifiedFilter',
    () {
      final transport = _FakeCollectionTransport();
      final store = PtiloSettingsStore(
        client: PtiloCoreClient(transport: transport),
      );
      addTearDown(store.dispose);

      const input = PtiloUnifiedFilter(
        sort: 'date_desc',
        usersThreshold: '10000',
        minBookmarks: 250,
        maxBookmarks: 5000,
        timeRange: 'custom',
        startDate: '2026-01-01',
        endDate: '2026-12-01',
        ratioPattern: 'landscape',
        resolutionBucket: 'gt3000',
        workType: 'manga',
        aiMode: 'hide_ai',
        r18Mode: 'safe',
        hideBookmarked: true,
        applyMutes: false,
      );

      syncUnifiedFilterToSearchStore(store, input);
      expect(store.stringValue('search.aiMode', ''), 'EXCLUDE_AI');
      expect(store.stringValue('search.r18Mode', ''), 'SAFE');
      expect(store.stringValue('search.minBookmarks', ''), '250');
      expect(store.stringValue('search.maxBookmarks', ''), '5000');
      expect(store.stringValue('search.startDate', ''), '2026-01-01');
      expect(store.stringValue('search.endDate', ''), '2026-12-01');

      final restored = ptiloUnifiedFilterFromSearchStore(store);
      expect(restored, input);
    },
  );

  test(
    'unified filter forwards custom bookmark & date ranges across newly wired scopes',
    () async {
      final transport = _FakeCollectionTransport();
      final c = PtiloWorkspaceController(
        client: PtiloCoreClient(transport: transport),
      );
      addTearDown(c.dispose);
      final items = PtiloWorkspaceController.catalog.take(3).toList();
      transport.keepId = items[1].id;

      const customFilter = PtiloUnifiedFilter(
        query: 'ptilopsis',
        minBookmarks: 100,
        maxBookmarks: 2000,
        timeRange: 'custom',
        startDate: '2026-06-01',
        endDate: '2026-12-09',
        workType: 'novel',
      );

      for (final (scope, scopeKey) in const [
        ('external_search', 'ext_search:danbooru'),
        ('r18', 'r18'),
        ('profile', 'profile:3'),
        ('related', 'related:101'),
        ('mirror', 'mirror:pixiv'),
        ('discover_latest', 'discover_ch:latest'),
      ]) {
        c.setCollectionFilter(scopeKey, customFilter);
        c.filterCollectionWithUnified(
          scope: scope,
          scopeKey: scopeKey,
          items: items,
        );
        await pumpEventQueue();
        final call = transport.calls.lastWhere(
          (e) => e.method == 'collection.filter',
        );
        expect(call.params['scope'], scope);
        expect(call.params['minBookmarks'], 100);
        expect(call.params['maxBookmarks'], 2000);
        expect(call.params['startDate'], '2026-06-01');
        expect(call.params['endDate'], '2026-12-09');
        expect(call.params['mediaType'], 'novel');
      }
    },
  );

  test(
    'search filter policy disables preview and non-premium popular sorts when dated',
    () {
      expect(
        disabledSearchSortsForDateFilter(isPremium: false, hasDateFilter: false),
        isEmpty,
      );
      expect(
        disabledSearchSortsForDateFilter(isPremium: false, hasDateFilter: true),
        {'preview', 'popular_desc', 'popular_male', 'popular_female'},
      );
      expect(
        disabledSearchSortsForDateFilter(isPremium: true, hasDateFilter: true),
        {'preview'},
      );

      final previewFree = sanitizeSearchFilterForDateConflict(
        const PtiloUnifiedFilter(sort: 'popular_preview', timeRange: '7d'),
        isPremium: false,
      );
      expect(previewFree.filter.sort, 'date_desc');
      expect(previewFree.noticeCode, kPtiloNoticePopularPreviewDisabledForDate);

      final previewPrem = sanitizeSearchFilterForDateConflict(
        const PtiloUnifiedFilter(sort: 'preview', timeRange: 'custom'),
        isPremium: true,
      );
      expect(previewPrem.filter.sort, 'date_desc');
      expect(previewPrem.noticeCode, kPtiloNoticePopularPreviewDisabledForDate);

      final popularFree = sanitizeSearchFilterForDateConflict(
        const PtiloUnifiedFilter(sort: 'popular_male_desc', timeRange: '1m'),
        isPremium: false,
      );
      expect(popularFree.filter.sort, 'date_desc');
      expect(
        popularFree.noticeCode,
        kPtiloNoticeNonPremiumPopularFallbackForDate,
      );

      final popularPrem = sanitizeSearchFilterForDateConflict(
        const PtiloUnifiedFilter(sort: 'popular_desc', timeRange: '1m'),
        isPremium: true,
      );
      expect(popularPrem.filter.sort, 'popular_desc');
      expect(popularPrem.noticeCode, isNull);
    },
  );

  test(
    'validateSearchDateRange checks format, calendar validity, order, and 1-year limit',
    () {
      expect(validateSearchDateRange('2026-10-01', '2026-12-15'), isNull);
      expect(validateSearchDateRange('2026-01-01', '2027-01-01'), isNull);
      expect(
        validateSearchDateRange('2026-10-1', null),
        PtiloSearchDateValidationIssue.invalidFormat,
      );
      expect(
        validateSearchDateRange('2026-02-30', null),
        PtiloSearchDateValidationIssue.invalidFormat,
      );
      expect(
        validateSearchDateRange('2026-12-15', '2026-10-01'),
        PtiloSearchDateValidationIssue.startAfterEnd,
      );
      expect(
        validateSearchDateRange('2025-01-01', '2026-01-03'),
        PtiloSearchDateValidationIssue.exceedsOneYear,
      );
    },
  );

  test(
    'resolveSearchDateRangeBounds and formatSearchDateRangeLabel handle custom ranges',
    () {
      expect(
        resolveSearchDateRangeBounds(
          timeRange: 'custom',
          startDate: '2026-10-01',
          endDate: '2026-12-15',
        ),
        ('2026-10-01', '2026-12-15'),
      );
      expect(
        formatSearchDateRangeLabel(
          timeRange: 'custom',
          startDate: '2026-10-01',
          endDate: '2026-12-15',
        ),
        '2026-10-01 ~ 2026-12-15',
      );
      expect(formatSearchDateRangeLabel(timeRange: 'custom'), isNull);
    },
  );
}
