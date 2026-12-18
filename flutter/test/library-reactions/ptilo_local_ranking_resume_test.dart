import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/discover/ptilo_local_ranking_run_controls.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_site_strings.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';

const _preset = PtiloSearchPreset(id: 'p', name: 'Test', query: 'test');

class _RankingTransport implements PtiloCoreTransport {
  Map<String, Object?>? run;
  final batches = <Map<String, Object?>>[];
  int budgetRounds = 0;
  List<Map<String, Object?>> rows = const [];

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
    if (method == 'local_ranking.collect') {
      batches.add(params);
      final more = batches.length <= budgetRounds;
      run = {
        'id': 'old',
        'status': more ? 'PARTIAL' : 'COMPLETED',
        'reason': more ? 'page_budget' : null,
        'autoResume': more,
        'pages': 150 + batches.length,
      };
    }
    if (method == 'local_ranking.run.control') {
      run = {
        'id': 'old',
        'status': params['action'] == 'pause' ? 'PAUSED' : 'CANCELLED',
      };
    }
    return PtiloBridgeResponse(
      id: 'test',
      ok: true,
      result: {
        'data': {
          'run': run,
          'changed': true,
          'items': rows,
          'totalCount': 1500 + batches.length,
        },
      },
    );
  }
}

void main() {
  late _RankingTransport transport;
  late PtiloWorkspaceController controller;
  setUp(() {
    transport = _RankingTransport();
    controller = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: transport),
    )..searchPresets.add(_preset);
  });
  tearDown(() => controller.dispose());

  test(
    'external preset uses its own site on every batch and maps native media',
    () async {
      controller.searchPresets.add(
        const PtiloSearchPreset(
          id: 'ext',
          name: 'Dan',
          query: 'sky',
          providerId: 'booru.danbooru',
        ),
      );
      transport.budgetRounds = 1;
      transport.rows = [
        {
          'nativeId': '00123',
          'sourceId': 'danbooru',
          'title': 'Sky',
          'originalUrl': 'https://example.org/original.jpg',
          'previewUrl': 'https://example.org/thumb.jpg',
          'authorNativeId': 'artist',
        },
      ];
      await controller.collectLocalRankingForPreset('ext');
      expect(controller.lastLocalRankingError, isNull);
      expect(transport.batches, hasLength(2));
      for (final params in transport.batches) {
        expect(params['sourceId'], 'danbooru');
        expect(params['query'], 'sky');
        expect(params['credentials'], contains('allowNsfw'));
      }
      final artwork = controller.localRankingItems.single;
      expect(artwork.sourceId, 'danbooru');
      expect(artwork.id, '00123');
      expect(artwork.previewUrl, endsWith('/thumb.jpg'));
      expect(artwork.pageUrls, contains('https://example.org/original.jpg'));
      expect(controller.activeSearchSourceId, 'pixiv');
    },
  );

  testWidgets('open recovers legacy coverage and keeps going after batch 50', (
    tester,
  ) async {
    transport.run = {
      'id': 'old',
      'status': 'PARTIAL',
      'reason': 'coverage_incomplete',
      'autoResume': true,
    };
    transport.budgetRounds = 50;
    await controller.loadLocalRankingForPreset('p');
    await tester.pump();
    expect(controller.lastLocalRankingError, isNull);
    expect(transport.batches, hasLength(51));
    expect(
      transport.batches.map((b) => b['autoResumeRunId']),
      everyElement('old'),
    );
    expect(controller.localRankingTotalCount, 1551);
    expect(controller.localRankingRunStatus, 'COMPLETED');
    expect(controller.collectingLocalRanking, isFalse);
  });

  testWidgets('waiting retry can be paused immediately on a narrow screen', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(1080, 2670);
    tester.view.devicePixelRatio = 3;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    transport.run = {
      'id': 'old',
      'status': 'PAUSED',
      'reason': 'rate_limit',
      'retryAt': DateTime.now().millisecondsSinceEpoch + 60000,
      'autoResume': true,
    };
    await controller.loadLocalRankingForPreset('p');
    await tester.pumpWidget(
      TranslationProvider(
        child: MaterialApp(
          home: VenireExpressiveThemeBridge(
            child: Scaffold(
              body: SingleChildScrollView(
                child: PtiloLocalRankingRunControls(
                  controller: controller,
                  preset: _preset,
                  total: 1500,
                ),
              ),
            ),
          ),
        ),
      ),
    );
    expect(controller.collectingLocalRanking, isTrue);
    final context = tester.element(find.byType(PtiloLocalRankingRunControls));
    final retryAt = DateTime.fromMillisecondsSinceEpoch(
      transport.run!['retryAt'] as int,
    );
    final time = TimeOfDay.fromDateTime(retryAt).format(context);
    expect(
      find.textContaining('${siteStrings(context).retry} · $time'),
      findsOneWidget,
    );
    await tester.tap(
      find.byKey(const ValueKey('ptilo_local_ranking_pause_btn')),
    );
    await tester.pump();
    expect(controller.collectingLocalRanking, isFalse);
    await tester.pump(const Duration(minutes: 2));
    expect(transport.batches, isEmpty);
    expect(controller.localRankingRunStatus, 'PAUSED');
    expect(tester.takeException(), isNull);
  });

  testWidgets('retry wakes once, manual and terminal states stay stopped', (
    tester,
  ) async {
    transport.run = {
      'id': 'old',
      'status': 'PAUSED',
      'reason': 'network',
      'retryAt': DateTime.now().millisecondsSinceEpoch + 30000,
      'autoResume': true,
    };
    await controller.loadLocalRankingForPreset('p');
    await tester.pump();
    await controller.loadLocalRankingForPreset('p');
    await tester.pump();
    expect(transport.batches, isEmpty);
    await tester.pump(const Duration(seconds: 31));
    expect(transport.batches.single['autoResumeRunId'], 'old');
    for (final status in [
      'PAUSED',
      'CANCELLED',
      'PARTIAL',
      'FAILED',
      'COMPLETED',
    ]) {
      transport.run = {'id': 'old', 'status': status, 'autoResume': false};
      await controller.loadLocalRankingForPreset('p');
      await tester.pump();
    }
    expect(transport.batches, hasLength(1));
  });
}
