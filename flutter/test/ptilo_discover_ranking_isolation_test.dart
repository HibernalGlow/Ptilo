import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/features/discover/ptilo_discover_view.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';

void main() {
  testWidgets(
    '发现页排行榜子频道点击「加载更多作品」走 ranking.feed 而非推荐流 feed.home',
    (tester) async {
      final transport = _RankingIsolationTransport();
      final client = PtiloCoreClient(transport: transport);
      final controller = PtiloWorkspaceController(client: client);
      addTearDown(controller.dispose);

      await controller.loadRankingFeed(PtiloRankingDimension.day, refresh: true);
      expect(controller.rankingItems.map((e) => e.title), ['日榜作品-1']);

      await tester.pumpWidget(
        TranslationProvider(
          child: MaterialApp(
            home: Scaffold(
              body: PtiloDiscoverView(
                controller: controller,
                initialSubChannel: PtiloDiscoverChannel.ranking,
                onOpenDetail: (_, {int page = 0}) {},
                onOpenArtist: (_, _) {},
                onOpenTagSearch: (_) {},
                onOpenRecommend: () {},
                onOpenRanking: () {},
                onOpenSearch: () {},
                onOpenQuickReview: () {},
                onOpenSettings: () {},
                onOpenLayoutPopover: () {},
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      final loadMore = find.byKey(
        const ValueKey('ptilo_discover_subchannel_load_more'),
      );
      await tester.ensureVisible(loadMore);
      await tester.tap(loadMore);
      await tester.pumpAndSettle();

      expect(transport.homeFeedCalls, 0);
      expect(transport.rankingCalls, 2);
      expect(
        controller.rankingItems.map((e) => e.title),
        ['日榜作品-1', '日榜作品-2'],
      );
    },
  );

  test('快速切换榜单维度时旧响应不会覆盖新维度排行榜数据', () async {
    final dayGate = Completer<void>();
    final transport = _RankingIsolationTransport(dayCompleter: dayGate);
    final client = PtiloCoreClient(transport: transport);
    final controller = PtiloWorkspaceController(client: client);
    addTearDown(controller.dispose);

    final dayFuture = controller.loadRankingFeed(
      PtiloRankingDimension.day,
      refresh: true,
    );
    final monthFuture = controller.loadRankingFeed(
      PtiloRankingDimension.month,
      refresh: true,
    );
    await monthFuture;
    expect(controller.rankingItems.map((e) => e.title), ['月榜作品-1']);

    // 旧的日榜请求随后返回，不应覆盖月榜
    dayGate.complete();
    await dayFuture;
    expect(controller.activeRanking, PtiloRankingDimension.month);
    expect(controller.rankingItems.map((e) => e.title), ['月榜作品-1']);
  });
}

final class _RankingIsolationTransport implements PtiloCoreTransport {
  _RankingIsolationTransport({this.dayCompleter});

  final Completer<void>? dayCompleter;
  int rankingCalls = 0;
  int homeFeedCalls = 0;

  @override
  bool get isConnected => true;

  @override
  String get transportName => 'rust-frb-test';

  @override
  Future<void> connect() async {}

  @override
  Future<void> disconnect() async {}

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    if (method == 'feed.home') {
      homeFeedCalls++;
      return PtiloBridgeResponse(
        id: method,
        ok: true,
        result: {
          'ok': true,
          'data': {'items': const [], 'nextCursor': null},
        },
      );
    }
    if (method == 'ranking.feed') {
      rankingCalls++;
      final mode = params['mode'] as String? ?? 'day';
      final cursor = params['cursor'] as String?;
      if (mode == 'day' && dayCompleter != null) {
        await dayCompleter!.future;
      }
      final title = mode == 'month'
          ? '月榜作品-1'
          : (cursor == null ? '日榜作品-1' : '日榜作品-2');
      final id = mode == 'month' ? 9001 : (cursor == null ? 8001 : 8002);
      return PtiloBridgeResponse(
        id: method,
        ok: true,
        result: {
          'ok': true,
          'data': {
            'items': [
              {
                'id': id,
                'title': title,
                'authorId': 10,
                'authorName': '测试画师',
                'type': 'illust',
                'pageCount': 1,
                'bookmarkCount': 100,
                'viewCount': 500,
                'width': 800,
                'height': 1000,
                'previewUrl': '',
                'tags': const <String>[],
                'isBookmarked': false,
                'isAi': false,
                'isR18': false,
              },
            ],
            'nextCursor': cursor == null ? 'cursor_page_2' : null,
          },
        },
      );
    }
    return PtiloBridgeResponse(
      id: method,
      ok: true,
      result: {'ok': true, 'data': const {}},
    );
  }
}
