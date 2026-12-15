import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_external_slivers.dart';
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

const _gelPost = <String, Object?>{
  'id': 41,
  'nativeId': '41',
  'sourceId': 'gelbooru',
  'title': 'Gelbooru result',
  'authorName': 'fixture artist',
  'rating': 'general',
  'width': 1200,
  'height': 800,
  'tags': ['sky'],
};

final class _SearchTransport implements PtiloCoreTransport {
  final calls = <(String, Map<String, Object?>)>[];
  Completer<void>? delayGelbooru;

  @override
  String get transportName => 'rust-frb-classic-booru-fixture';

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
    if (method == 'booru.search' && params['sourceId'] == 'gelbooru') {
      await delayGelbooru?.future;
    }
    final data = switch (method) {
      'booru.capabilities' => {'supportsPopular': false, 'popularRanges': []},
      'booru.search' when params['sourceId'] == 'danbooru' => {
        'items': [
          {
            ..._gelPost,
            'title': 'Danbooru result',
            'sourceId': 'danbooru',
            'rating': 'sensitive',
          },
        ],
        'hasNextPage': false,
      },
      'booru.search' when params['page'] == 2 => {
        'items': [_gelPost],
        'hasNextPage': false,
      },
      'booru.search' => {'items': [], 'hasNextPage': true},
      'booru.post_detail' => {
        ..._gelPost,
        'title': 'Fresh post detail',
        'sourceUrl':
            'https://gelbooru.example/index.php?page=post&s=view&id=41',
        'pageUrls': ['https://gelbooru.example/original/41.jpg'],
      },
      _ => const <String, Object?>{},
    };
    return PtiloBridgeResponse(id: 'test', ok: true, result: {'data': data});
  }
}

PtiloWorkspaceController _controller(_SearchTransport transport) =>
    PtiloWorkspaceController(
      client: PtiloCoreClient(transport: transport),
      sourceRegistry: ContentSourceRegistry(),
    );

void main() {
  testWidgets('Gelbooru can load the next filtered page and open Rust detail', (
    tester,
  ) async {
    final transport = _SearchTransport();
    final controller = _controller(transport)..searchHideR18 = true;
    addTearDown(controller.dispose);
    expect(controller.sourceRegistry.byId('gelbooru'), isNotNull);
    expect(controller.sourceRegistry.byId('danbooru'), isNotNull);
    expect(controller.sourceRegistry.byId('safebooru'), isNotNull);
    expect(controller.sourceRegistry.byId('yandere'), isNotNull);
    await controller.selectSearchSource('gelbooru');
    final first = transport.calls.firstWhere((c) => c.$1 == 'booru.search').$2;
    expect(first['ratings'], ['safe']);
    expect(first['sort'], 'date_desc');
    expect(controller.activeExternalWorks, isEmpty);
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: AnimatedBuilder(
            animation: controller,
            builder: (context, _) => CustomScrollView(
              slivers: buildPtiloSearchExternalSlivers(
                context: context,
                controller: controller,
                horizontalPad: 16,
                booruFeedMode: controller.activeExternalFeedMode,
                onSelectBooruFeedMode: controller.setExternalFeedMode,
                onOpenDetail: controller.loadArtworkDetailExtras,
              ),
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    const more = ValueKey('ptilo_external_load_more_btn');
    expect(find.byKey(more), findsOneWidget);
    await tester.tap(find.byKey(more));
    await tester.pumpAndSettle();
    expect(find.text('Gelbooru result'), findsOneWidget);
    expect(find.byKey(more), findsNothing);
    expect(
      transport.calls.lastWhere((c) => c.$1 == 'booru.search').$2['page'],
      2,
    );

    await tester.tap(find.text('Gelbooru result'));
    await tester.pumpAndSettle();
    expect(
      transport.calls
          .lastWhere((c) => c.$1 == 'booru.post_detail')
          .$2['postId'],
      '41',
    );
    expect(
      controller.detailCache['gelbooru:41']?.summary.title,
      'Fresh post detail',
    );
    expect(controller.detailCache['gelbooru:41']?.pageUrls, [
      'https://gelbooru.example/original/41.jpg',
    ]);
  });

  test(
    'older Gelbooru responses cannot overwrite the selected Danbooru feed',
    () async {
      final transport = _SearchTransport()..delayGelbooru = Completer<void>();
      final controller = _controller(transport);
      addTearDown(controller.dispose);
      controller.sourceRegistry.updateCredentials(
        'danbooru',
        controller.sourceRegistry
            .credentialsFor('danbooru')
            .copyWith(allowNsfw: true),
      );
      final first = controller.selectSearchSource('gelbooru');
      await Future<void>.delayed(Duration.zero);
      expect(
        transport.calls.any(
          (c) => c.$1 == 'booru.search' && c.$2['sourceId'] == 'gelbooru',
        ),
        isTrue,
      );
      await controller.selectSearchSource('danbooru');
      transport.delayGelbooru!.complete();
      await first;
      final result = controller.activeExternalWorks.single;
      expect(result.sourceId, 'danbooru');
      expect(result.rating, ContentRating.sensitive);
    },
  );
}
