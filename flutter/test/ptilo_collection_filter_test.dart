import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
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
      expect(call.params['workType'], 'illust');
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
}
