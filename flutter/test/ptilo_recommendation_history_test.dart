import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/features/discover/ptilo_recommend_history_controller.dart';
import 'package:ptilo_flutter/features/discover/ptilo_recommendation_history_page.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';

void main() {
  test('restores once, forwards local offset and projects in-place related entries', () async {
    final transport = _HistoryTransport();
    final controller = PtiloRecommendHistoryController(
      PtiloCoreClient(transport: transport),
    );
    const type = PtiloRecommendationType.illust;
    controller.setAccount(42);
    await controller.load(type);
    await controller.load(type);
    expect(transport.calls.map((call) => call.$1), [
      'recommendation_history.feed',
    ]);
    expect(transport.calls.first.$2['refresh'], isFalse);
    expect(await controller.insertRelated(1), 1);
    expect(await controller.insertRelated(1), 0);
    expect(controller.feed(type).items.map((item) => item['id']), [1, 8, 2]);
    await controller.load(type, more: true);
    expect(transport.calls.last.$2['offset'], 3);
    expect(transport.calls.last.$2['batchId'], 'abcde123');
    expect(controller.feed(type).items.map((item) => item['id']), [1, 8, 2, 3]);
  });

  test('ignores account-switch races even after switching back', () async {
    final response = Completer<void>();
    final transport = _HistoryTransport(gate: response);
    final controller = PtiloRecommendHistoryController(
      PtiloCoreClient(transport: transport),
    );
    const type = PtiloRecommendationType.novel;
    controller.setAccount(42);
    final pending = controller.load(type);
    controller.setAccount(7);
    controller.setAccount(42);
    response.complete();
    await pending;
    expect(controller.feed(type).items, isEmpty);
  });

  testWidgets('WebDAV sync reloads the visible history after merging', (
    tester,
  ) async {
    final transport = _HistoryTransport();
    final controller = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: transport),
    );
    addTearDown(controller.dispose);
    controller.resetRecommendationAccount(42);
    await tester.pumpWidget(
      TranslationProvider(
        child: MaterialApp(
          home: Scaffold(
            body: PtiloRecommendationHistoryView(
              controller: controller,
              onOpenDetail: (_) {},
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.byKey(const ValueKey('abcde123')), findsOneWidget);
    expect(find.byKey(const ValueKey('def12345')), findsNothing);

    await tester.tap(find.byTooltip(t.ptilo.recommend_history_sync));
    await tester.pumpAndSettle();

    expect(transport.calls.map((call) => call.$1), [
      'recommendation_history.open',
      'recommendation_history.sync_webdav',
      'recommendation_history.list',
    ]);
    expect(transport.calls[1].$2['accountId'], 42);
    expect(find.byKey(const ValueKey('abcde123')), findsOneWidget);
    expect(find.byKey(const ValueKey('def12345')), findsOneWidget);
    expect(tester.takeException(), isNull);
    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets(
    'narrow history list locates a unique batch and opens saved detail',
    (tester) async {
      tester.view.physicalSize = const Size(360, 800);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);
      final transport = _HistoryTransport();
      final controller = PtiloWorkspaceController(
        client: PtiloCoreClient(transport: transport),
      );
      addTearDown(controller.dispose);
      controller.resetRecommendationAccount(42);
      await tester.pumpWidget(
        TranslationProvider(
          child: MaterialApp(
            home: Scaffold(
              body: PtiloRecommendationHistoryView(
                controller: controller,
                onOpenDetail: (_) {},
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('ptilo_recommendation_history_page')),
        findsOneWidget,
      );
      await tester.tap(find.byTooltip(t.ptilo.recommend_history_locate));
      await tester.pumpAndSettle();
      await tester.enterText(find.byType(TextFormField), 'abcd');
      await tester.pump();
      await tester.tap(find.text(t.ptilo.recommend_history_locate_submit));
      await tester.pumpAndSettle();
      expect(transport.calls.any((call) => call.$2['query'] == 'abcd'), isTrue);
      expect(find.byKey(const ValueKey((42, 'abcde123'))), findsOneWidget);
      expect(
        find.text(t.ptilo.recommend_history_count(count: 1)),
        findsOneWidget,
      );
      expect(find.text('Saved work'), findsOneWidget);
      expect(tester.takeException(), isNull);
      await tester.pumpWidget(const SizedBox.shrink());
    },
  );
}

final class _HistoryTransport implements PtiloCoreTransport {
  _HistoryTransport({this.gate});
  final Completer<void>? gate;
  bool _synced = false;
  final calls = <(String, Map<String, Object?>)>[];

  static const batch = {
    'id': 'abcde123',
    'recommendationType': 'illust',
    'createdAt': 1800000000000,
    'itemCount': 1,
    'status': 'COMPLETE',
  };

  @override
  String get transportName => 'rust-frb-recommendation-history-test';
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
    calls.add((method, params));
    await gate?.future;
    if (method == 'recommendation_history.sync_webdav') _synced = true;
    final data = switch (method) {
      'recommendation_history.feed' when params['offset'] == 3 => {
        'batchId': 'abcde123',
        'items': [
          {'id': 3},
        ],
      },
      'recommendation_history.feed' => {
        'batchId': 'abcde123',
        'items': [
          {'id': 1},
          {'id': 2},
        ],
        'nextOffset': 2,
      },
      'recommendation_history.bookmark_related' => {
        'items': [
          {'id': 8, 'recommendedFromIllustId': 1},
        ],
      },
      'recommendation_history.open' || 'recommendation_history.list' => {
        'entries': [
          {'batch': batch, 'preview': <Object?>[]},
          if (_synced)
            {
              'batch': {...batch, 'id': 'def12345'},
              'preview': <Object?>[],
            },
        ],
      },
      'recommendation_history.sync_webdav' => {'changed': true},
      'recommendation_history.detail' => {
        'batch': batch,
        'items': [
          {'id': 1, 'title': 'Saved work'},
        ],
      },
      _ => throw StateError('Unexpected method $method'),
    };
    return PtiloBridgeResponse(
      id: '${calls.length}',
      ok: true,
      result: {'ok': true, 'data': data},
    );
  }
}
