import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/discover/ptilo_local_ranking_board.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';

const _preset = PtiloSearchPreset(id: 'p', name: 'Test', query: 'test');
const _scope = 'local_ranking:p';

class _Pages implements PtiloCoreTransport {
  final requests = <Map<String, Object?>>[];
  final methods = <String>[];
  Completer<void>? delayNext;
  bool failNext = false;
  Map<String, Object?> rankingConfig = {'automatic': false, 'maxPages': 40};

  @override
  String get transportName => 'rust-frb-test';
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
    methods.add(method);
    final data = <String, Object?>{};
    if (method == 'sync.status') {
      data.addAll({
        'provider': 'WEBDAV',
        'autoEnabled': true,
        'intervalMinutes': 60,
      });
    }
    if (method == 'sync.now') {
      data.addAll({
        'ok': true,
        'direction': 'PUSH',
        'message': 'ok',
        'lastSummary': 'ok',
      });
    }
    if (method == 'local_ranking.config.get') {
      data.addAll({
        'presetId': params['presetId'],
        'config': Map<String, Object?>.from(rankingConfig),
      });
    }
    if (method == 'local_ranking.config.set') {
      final patch = params['config'];
      if (patch is Map) {
        for (final entry in patch.entries) {
          rankingConfig['${entry.key}'] = entry.value;
        }
      }
      data.addAll({
        'presetId': params['presetId'],
        'config': Map<String, Object?>.from(rankingConfig),
      });
    }
    if (method == 'local_ranking.collect') {
      data.addAll({
        'totalCount': 2000,
        'items': [],
        'run': {'status': 'COMPLETED'},
      });
    }
    if (method == 'local_ranking.list') {
      requests.add(params);
      final delay = delayNext;
      delayNext = null;
      if (delay != null) await delay.future;
      if (failNext) {
        failNext = false;
        throw StateError('interrupted');
      }
      final offset = params['offset'] as int;
      final limit = params['limit'] as int;
      final filtered = params['collectionFilter'] != null;
      final count = filtered ? 161 : 2000;
      final start = filtered ? 1840 : 1;
      data.addAll({
        'collectedCount': 2000,
        'totalCount': count,
        'items': [
          for (var i = offset; i < count && i < offset + limit; i++)
            {
              'id': start + i,
              'title': 'Work $i',
              'authorId': 7,
              'authorName': 'Tester',
              'width': 600,
              'height': 800,
              'totalBookmarks': 1,
              'tags': ['tail'],
            },
        ],
      });
    }
    return PtiloBridgeResponse(id: 'test', ok: true, result: {'data': data});
  }
}

void main() {
  late _Pages transport;
  late PtiloWorkspaceController c;

  setUp(() {
    transport = _Pages();
    c = PtiloWorkspaceController(client: PtiloCoreClient(transport: transport))
      ..searchPresets.add(_preset);
  });
  tearDown(() => c.dispose());

  test(
    'a changed filter discards an old page and survives collection',
    () async {
      await c.loadLocalRankingForPreset('p');
      final delay = transport.delayNext = Completer<void>();
      final oldPage = c.loadMoreLocalRanking();
      await c.loadMoreLocalRanking();
      expect(transport.requests, hasLength(2));
      c.setCollectionFilter(
        _scope,
        const PtiloUnifiedFilter(tag: 'tail', maxBookmarks: 10),
      );
      await Future<void>.delayed(Duration.zero);
      delay.complete();
      await oldPage;
      expect(transport.requests.last['offset'], 0);
      expect(
        transport.requests.last['collectionFilter'],
        containsPair('tag', 'tail'),
      );
      expect(
        transport.requests.last['collectionFilter'],
        containsPair('maxBookmarks', 10),
      );
      expect(c.localRankingItems.first.id, '1840');
      expect(c.localRankingItems, hasLength(80));
      await c.collectLocalRankingForPreset('p');
      expect(c.localRankingItems.first.id, '1840');
      expect(c.localRankingCollectedCount, 2000);
      expect(c.localRankingTotalCount, 161);
      transport.failNext = true;
      await c.loadMoreLocalRanking();
      expect(c.localRankingPageFailed, isTrue);
      expect(c.localRankingItems, hasLength(80));
      await c.loadMoreLocalRanking();
      await c.loadMoreLocalRanking();
      expect(c.localRankingItems.last.id, '2000');
      expect(c.localRankingItems.map((a) => a.id).toSet(), hasLength(161));
      expect(c.hasMoreLocalRanking, isFalse);
      c.clearCollectionFilter(_scope);
      await Future<void>.delayed(Duration.zero);
      expect(c.localRankingItems.first.id, '1');
      expect(c.localRankingTotalCount, 2000);
    },
  );

  test(
    'restoring and clearing a synced filter restarts from offset zero',
    () async {
      await c.loadLocalRankingForPreset('p');
      await c.loadMoreLocalRanking();
      c.hydrateCollectionFiltersFromJson('{"local_ranking:p":{"tag":"tail"}}');
      await Future<void>.delayed(Duration.zero);
      expect(transport.requests.last['offset'], 0);
      expect(c.localRankingItems.first.id, '1840');
      transport.failNext = true;
      await c.loadMoreLocalRanking();
      expect(c.localRankingPageFailed, isTrue);
      c.hydrateCollectionFiltersFromJson('{}');
      await Future<void>.delayed(Duration.zero);
      expect(c.lastLocalRankingError, isNull);
      expect(transport.requests.last['offset'], 0);
      expect(c.localRankingItems.first.id, '1');
    },
  );

  testWidgets(
    'a narrow ranking scroll appends pages through the final result',
    (tester) async {
      await tester.binding.setSurfaceSize(const Size(360, 890));
      addTearDown(() => tester.binding.setSurfaceSize(null));
      c.setCollectionFilter(_scope, const PtiloUnifiedFilter(tag: 'tail'));
      await c.loadLocalRankingForPreset('p');
      final scroll = ScrollController();
      addTearDown(scroll.dispose);
      await tester.pumpWidget(
        MaterialApp(
          theme: VenireTheme.build(
            brightness: Brightness.light,
            preset: VenirePalettePreset.ptiloSage,
          ),
          home: VenireExpressiveThemeBridge(
            child: Scaffold(
              body: CustomScrollView(
                controller: scroll,
                slivers: [
                  ListenableBuilder(
                    listenable: c,
                    builder: (_, _) => PtiloLocalRankingCollectedBoard(
                      controller: c,
                      preset: _preset,
                      asSliver: true,
                    ),
                  ),
                ],
              ),
            ),
          ),
        ),
      );
      await tester.pump();
      expect(c.localRankingItems, hasLength(80));
      for (var i = 0; i < 3; i++) {
        scroll.jumpTo(scroll.position.maxScrollExtent);
        await tester.pump();
        await tester.pump();
      }
      expect(transport.requests.map((p) => p['offset']), [0, 80, 160]);
      expect(c.localRankingItems.last.id, '2000');
      expect(c.hasMoreLocalRanking, isFalse);
      // Persisting the filter also queues the pending cloud-change count.
      await tester.pump(const Duration(milliseconds: 1500));
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets(
    'saveLocalRankingConfig schedules debounced cloud auto-sync',
    (tester) async {
      final controller = PtiloWorkspaceController(
        client: PtiloCoreClient(transport: transport),
      )..searchPresets.add(_preset);
      addTearDown(controller.dispose);
      await controller.refreshCloudSyncSchedule();
      await controller.loadLocalRankingConfig('p');
      expect(controller.localRankingConfig?['automatic'], isFalse);

      await controller.saveLocalRankingConfig('p', {
        'automatic': true,
        'maxPages': 80,
      });
      expect(controller.localRankingConfig?['automatic'], isTrue);
      expect(transport.methods, contains('local_ranking.config.set'));
      expect(transport.methods, isNot(contains('sync.now')));

      await tester.pump(const Duration(seconds: 6));
      await tester.pump();
      expect(transport.methods, contains('sync.now'));
    },
  );
}
