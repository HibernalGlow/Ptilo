import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_booru_and_filter_dialogs.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_filter_policy.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_site_strings.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_bar_and_controls.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_view.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

class _FakeLiveSearchTransport implements PtiloCoreTransport {
  final List<({String method, Map<String, Object?> params})> calls = [];
  bool _connected = false;
  int _seq = 0;
  List<Map<String, Object?>>? overrideSearchItems;
  String? overrideEffectiveSort;
  String? overrideNoticeCode;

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
    switch (method) {
      case 'search.illustrations':
        final items =
            overrideSearchItems ??
            const [
              {
                'id': 90001,
                'title': '白面鸮夜曲',
                'authorId': 7001,
                'authorName': '画师A',
                'width': 1600,
                'height': 1000,
                'pageCount': 1,
                'totalBookmarks': 1520,
                'tags': ['白面鸮', '明日方舟'],
              },
              {
                'id': 90002,
                'title': '深海微光',
                'authorId': 7002,
                'authorName': '画师B',
                'width': 1000,
                'height': 1600,
                'pageCount': 1,
                'totalBookmarks': 640,
                'tags': ['白面鸮', '风景'],
              },
            ];
        return PtiloBridgeResponse(
          id: id,
          ok: true,
          result: {
            'ok': true,
            'data': {
              'items': items,
              'nextCursor': items.isEmpty ? null : 'cursor_illust_2',
              if (overrideEffectiveSort != null)
                'effectiveSort': overrideEffectiveSort,
              if (overrideNoticeCode != null) 'noticeCode': overrideNoticeCode,
            },
          },
        );
      case 'search.users':
        return PtiloBridgeResponse(
          id: id,
          ok: true,
          result: {
            'ok': true,
            'data': {
              'items': [
                {
                  'id': 7001,
                  'name': '画师A',
                  'account': 'artist_a',
                  'avatarUrl': '',
                },
                {
                  'id': 7002,
                  'name': '画师B',
                  'account': 'artist_b',
                  'avatarUrl': '',
                },
              ],
              'nextCursor': 'cursor_user_2',
            },
          },
        );
      case 'search.novels':
        return PtiloBridgeResponse(
          id: id,
          ok: true,
          result: {
            'ok': true,
            'data': {
              'items': [
                {
                  'id': 88001,
                  'title': '莱茵生命夜谈',
                  'authorId': 7001,
                  'authorName': '画师A',
                  'bookmarkCount': 430,
                  'tags': ['白面鸮', '小说'],
                },
              ],
              'nextCursor': null,
            },
          },
        );
      case 'search.autocomplete':
        return PtiloBridgeResponse(
          id: id,
          ok: true,
          result: {
            'ok': true,
            'data': [
              {'name': '庄方宜_同人', 'translatedName': '庄方宜 二创'},
              {'name': 'アークナイツ', 'translatedName': '明日方舟'},
            ],
          },
        );
      case 'search.smart_route':
        return PtiloBridgeResponse(
          id: id,
          ok: true,
          result: {
            'ok': true,
            'data': {'kind': '', 'id': ''},
          },
        );
      case 'search.provider_history.record':
        return PtiloBridgeResponse(id: id, ok: true, result: {'ok': true});
      default:
        return PtiloBridgeResponse(id: id, ok: true, result: {'ok': true});
    }
  }
}

Future<void> _sendBackGesture(
  WidgetTester tester,
  String method, [
  Map<String, Object?>? arguments,
]) async {
  await tester.binding.defaultBinaryMessenger.handlePlatformMessage(
    SystemChannels.backGesture.name,
    const StandardMethodCodec().encodeMethodCall(MethodCall(method, arguments)),
    (ByteData? _) {},
  );
}

Future<void> _pumpSearchApp(
  WidgetTester tester,
  PtiloWorkspaceController controller, {
  Size size = const Size(390, 844),
}) async {
  await tester.binding.setSurfaceSize(size);
  addTearDown(() => tester.binding.setSurfaceSize(null));
  await tester.pumpWidget(
    TranslationProvider(
      child: MaterialApp(
        supportedLocales: const [Locale('zh', 'CN')],
        localizationsDelegates: GlobalMaterialLocalizations.delegates,
        locale: const Locale('zh', 'CN'),
        theme: VenireTheme.build(brightness: Brightness.light),
        home: Scaffold(
          body: AnimatedBuilder(
            animation: controller,
            builder: (context, _) =>
                PtiloSearchView(controller: controller, onOpenDetail: (_) {}),
          ),
        ),
      ),
    ),
  );
  await tester.pumpAndSettle();
}

Finder _key(String id) => find.byKey(ValueKey(id));

Future<void> _tap(WidgetTester tester, String id) async {
  final target = _key(id);
  await tester.ensureVisible(target);
  await tester.pumpAndSettle();
  await tester.tap(target);
  await tester.pumpAndSettle();
}

Future<PtiloWorkspaceController> _pumpResults(
  WidgetTester tester,
  _FakeLiveSearchTransport transport,
  double width, {
  String query = 'sky',
  VoidCallback? handoff,
}) async {
  await tester.binding.setSurfaceSize(Size(width, 890));
  addTearDown(() => tester.binding.setSurfaceSize(null));
  final c = PtiloWorkspaceController(
    client: PtiloCoreClient(transport: transport),
  );
  addTearDown(c.dispose);
  c.setSearchDraft(query);
  await c.executeRemoteSearch();
  await tester.pumpWidget(
    MaterialApp(
      theme: VenireTheme.build(
        brightness: width == 400 ? Brightness.light : Brightness.dark,
      ),
      supportedLocales: const [Locale('zh', 'CN'), Locale('en', 'US')],
      localizationsDelegates: GlobalMaterialLocalizations.delegates,
      locale: width == 400
          ? const Locale('en', 'US')
          : const Locale('zh', 'CN'),
      home: Scaffold(
        body: ListenableBuilder(
          listenable: c,
          builder: (_, _) => PtiloSearchView(
            controller: c,
            onOpenDetail: (_) {},
            onHandoffWorks: (works) {
              expect(works.title, query);
              handoff?.call();
            },
          ),
        ),
      ),
    ),
  );
  await tester.pumpAndSettle();
  return c;
}

void main() {
  for (final width in [360.0, 400.0, 626.0, 640.0, 1080.0]) {
    testWidgets('Pixiv results keep a usable input and one toolbar at $width', (
      tester,
    ) async {
      var handoffs = 0;
      await _pumpResults(
        tester,
        _FakeLiveSearchTransport(),
        width,
        handoff: () => handoffs++,
      );
      expect(tester.takeException(), isNull);
      for (final key in [
        'ptilo_search_input',
        'ptilo_source_selector_dropdown',
        'ptilo_pixiv_filters',
        'ptilo_pixiv_sort',
        'ptilo_search_layout_toggle_btn',
        'ptilo_search_results_title',
        'ptilo_search_results_more_btn',
      ]) {
        expect(_key(key).hitTestable(), findsOneWidget, reason: key);
      }
      if (width >= 760) {
        expect(
          _key('ptilo_search_filter_header_action_btn').hitTestable(),
          findsOneWidget,
        );
      }
      if (width < 760) {
        expect(_key('ptilo_search_top_tabs'), findsNothing);
        expect(
          _key('ptilo_search_back_to_board_btn').hitTestable(),
          findsOneWidget,
        );
        await _tap(tester, 'ptilo_search_input');
        expect(_key('ptilo_search_submit_btn').hitTestable(), findsOneWidget);
        FocusManager.instance.primaryFocus?.unfocus();
        await tester.pumpAndSettle();
      } else {
        expect(_key('ptilo_search_submit_btn').hitTestable(), findsOneWidget);
      }
      final input = tester.getRect(_key('ptilo_search_input'));
      expect(input.width, greaterThan(width - 250));
      expect(
        tester.getTopLeft(find.byType(PtiloSearchModeTabs)).dy,
        greaterThan(input.bottom),
      );
      expect(find.byType(PtiloSearchSourceScopeStrip), findsNothing);
      expect(find.byType(InputChip), findsNothing);
      expect(_key('ptilo_search_media_novel'), findsNothing);
      expect(
        tester.getTopLeft(find.byType(PtiloOverlayArtworkCard).first).dy,
        lessThan(280),
      );
      await _tap(tester, 'ptilo_search_results_more_btn');
      expect(_key('ptilo_search_save_preset_chip'), findsOneWidget);
      expect(_key('ptilo_search_quick_review_btn'), findsOneWidget);
      expect(_key('ptilo_search_handoff_rossi'), findsOneWidget);
      await _tap(tester, 'ptilo_search_handoff_rossi');
      expect(handoffs, 1);
      await _tap(tester, 'ptilo_source_selector_dropdown');
      expect(_key('ptilo_src_pixiv'), findsOneWidget);
      expect(tester.takeException(), isNull);
    });
  }

  testWidgets('Pixiv scopes separate local operations from remote requests', (
    tester,
  ) async {
    final transport = _FakeLiveSearchTransport();
    final c = await _pumpResults(tester, transport, 626, query: 'sky night');
    final calls = transport.calls.where(
      (call) => call.method == 'search.illustrations',
    );
    expect(calls, hasLength(1));
    expect(find.byType(InputChip), findsNWidgets(2));
    await _tap(tester, 'ptilo_remove_term_night');
    expect(calls.last.params['query'], 'sky');
    expect(calls, hasLength(2));
    expect(find.byType(InputChip), findsNothing);
    await _tap(tester, 'ptilo_pixiv_sort');
    await _tap(tester, 'ptilo_collection_sort_search_refine_views_desc');
    expect(c.searchRefineFilter.effectiveSortRules.single.field, 'views');
    expect(_key('ptilo_collection_chip_search_refine_sort'), findsNothing);
    await _tap(tester, 'ptilo_pixiv_filters');
    expect(_key('ptilo_search_filter_sheet_btn'), findsOneWidget);
    expect(_key('ptilo_search_media_novel'), findsNothing);
    final strings = siteStrings(tester.element(_key('ptilo_pixiv_filters')));
    await _tap(tester, 'ptilo_collection_filter_btn_search_refine');
    expect(find.text(strings.filterResults), findsWidgets);
    expect(calls, hasLength(2));
    Navigator.of(tester.element(_key('ptilo_pixiv_filters'))).pop();
    await tester.pumpAndSettle();
    await _tap(tester, 'ptilo_pixiv_filters');
    await _tap(tester, 'ptilo_search_media_manga');
    expect(c.searchMediaType, PtiloMediaLens.manga);
    expect(calls, hasLength(3));
    expect(_key('ptilo_pixiv_active_media'), findsOneWidget);
    await _tap(tester, 'ptilo_pixiv_filters');
    await _tap(tester, 'ptilo_search_media_all');
    expect(c.searchMediaType, PtiloMediaLens.all);
    expect(calls, hasLength(4));
    expect(tester.takeException(), isNull);
  });

  test(
    'reader continuation uses the original Pixiv query and filters',
    () async {
      final transport = _FakeLiveSearchTransport();
      final c = PtiloWorkspaceController(
        client: PtiloCoreClient(transport: transport),
      );
      addTearDown(c.dispose);
      c.setSearchQuery('first');
      c.searchSort = 'date_asc';
      c.searchMinBookmarks = 1000;
      await c.executeRemoteSearch();
      final load = c.captureReaderSearchPages()!;
      final cursor = c.searchNextCursor!;
      c.setSearchQuery('second');
      c.searchSort = 'date_desc';
      c.searchMinBookmarks = 0;
      final page = await load(cursor);
      final request = transport.calls.lastWhere(
        (call) => call.method == 'search.illustrations',
      );
      expect(request.params, containsPair('query', 'first'));
      expect(request.params, containsPair('sort', 'date_asc'));
      expect(request.params, containsPair('cursor', cursor));
      expect(page.items.map((work) => work.id), ['90001']);
    },
  );

  testWidgets('手机端搜索结果态收拢为单行紧凑上下文条并隐藏两行图源作用域条', (tester) async {
    final transport = _FakeLiveSearchTransport();
    final controller = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: transport),
    );
    addTearDown(controller.dispose);

    await _pumpSearchApp(tester, controller, size: const Size(390, 844));

    // 初始看板态可见两行图源条，不可见结果态单行紧凑上下文条
    expect(find.byType(PtiloSearchSourceScopeStrip), findsOneWidget);
    expect(
      find.byKey(const ValueKey('ptilo_search_compact_context_strip')),
      findsNothing,
    );

    // 输入带 # 前缀的标签关键词并提交搜索
    await _openSearchField(tester);
    await tester.enterText(
      find.byKey(const ValueKey('ptilo_search_input')),
      '#白面鸮 风景',
    );
    await tester.tap(find.byKey(const ValueKey('ptilo_search_submit_btn')));
    await tester.pumpAndSettle();

    // 验证 # 前缀已剥离并调用了真实的 search.illustrations
    final illustCall = transport.calls.lastWhere(
      (c) => c.method == 'search.illustrations',
    );
    expect(illustCall.params['query'], '白面鸮 风景');

    // 手机端结果态：隐藏两行图源条，展示单行紧凑上下文条
    expect(find.byType(PtiloSearchSourceScopeStrip), findsNothing);
    expect(
      find.byKey(const ValueKey('ptilo_search_compact_context_strip')),
      findsOneWidget,
    );
    expect(find.text('白面鸮夜曲'), findsOneWidget);
  });

  testWidgets('画师搜索、限定画师筛选与小说搜索真实对接对应 RPC', (tester) async {
    final transport = _FakeLiveSearchTransport();
    final controller = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: transport),
    );
    addTearDown(controller.dispose);

    await _pumpSearchApp(tester, controller, size: const Size(1024, 800));

    await _openSearchField(tester);
    await tester.enterText(
      find.byKey(const ValueKey('ptilo_search_input')),
      '白面鸮',
    );
    await tester.tap(find.byKey(const ValueKey('ptilo_search_submit_btn')));
    await tester.pumpAndSettle();

    // 切换到「画师」模式 -> 触发 search.users
    await tester.tap(
      find
          .descendant(
            of: find.byType(PtiloSearchModeTabs),
            matching: find.text('画师'),
          )
          .first,
    );
    await tester.pumpAndSettle();
    expect(transport.calls.any((c) => c.method == 'search.users'), isTrue);
    expect(find.text('画师A'), findsOneWidget);
    expect(find.text('画师B'), findsOneWidget);

    // 点击「限定作品」-> 添加画师限定并切回插画模式，仅保留画师A的作品
    await tester.tap(find.text('限定作品').first);
    await tester.pumpAndSettle();
    expect(controller.searchArtistFilters.length, 1);
    expect(controller.searchArtistFilters.first.name, '画师A');
    expect(find.text('白面鸮夜曲'), findsOneWidget);
    expect(find.text('深海微光'), findsNothing);

    // 切换到「小说」模式 -> 触发 search.novels 并渲染小说卡片
    await tester.tap(
      find
          .descendant(
            of: find.byType(PtiloSearchModeTabs),
            matching: find.text('小说'),
          )
          .first,
    );
    await tester.pumpAndSettle();
    expect(transport.calls.any((c) => c.method == 'search.novels'), isTrue);
    expect(find.text('莱茵生命夜谈'), findsOneWidget);
  });

  testWidgets('V3 全维度筛选摘要胶囊与单项清除生效', (tester) async {
    final transport = _FakeLiveSearchTransport();
    final controller = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: transport),
    );
    addTearDown(controller.dispose);

    controller.searchUsersThreshold = '1000';
    controller.searchMinBookmarks = 500;
    controller.searchTimeRange = '7d';
    controller.searchRatioPattern = 'landscape';
    controller.searchHideBookmarked = true;
    controller.setSearchQuery('白面鸮');
    await controller.executeRemoteSearch(refresh: true);

    final illustCall = transport.calls.lastWhere(
      (c) => c.method == 'search.illustrations',
    );
    expect(illustCall.params['query'], '白面鸮 1000users入り');
    expect(illustCall.params['minBookmarks'], 500);
    expect(illustCall.params['ratioPattern'], 'landscape');
    expect(illustCall.params['hideBookmarked'], isTrue);
    expect(illustCall.params['startDate'], isNotNull);

    expect(
      controller.activeSearchFilterSummaryChips.map((e) => e.$2),
      containsAll(['1000users入り', '收藏≥500', '1周内', '横图', '隐藏已收藏']),
    );

    controller.clearSearchFilterDimension('users');
    expect(controller.searchUsersThreshold, 'none');
    controller.clearSearchFilterDimension('bookmarks');
    expect(controller.searchMinBookmarks, isNull);
  });

  testWidgets('预测性返回在搜索结果态可将页面平滑退回至搜索小组件看板', (tester) async {
    final transport = _FakeLiveSearchTransport();
    final controller = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: transport),
    );
    addTearDown(controller.dispose);

    await _pumpSearchApp(tester, controller, size: const Size(390, 844));

    await _openSearchField(tester);
    await tester.enterText(
      find.byKey(const ValueKey('ptilo_search_input')),
      '白面鸮',
    );
    await tester.tap(find.byKey(const ValueKey('ptilo_search_submit_btn')));
    await tester.pumpAndSettle();

    expect(find.text('搜索小组件看板'), findsNothing);
    expect(
      find.byKey(const ValueKey('ptilo_search_back_to_board_btn')),
      findsOneWidget,
    );

    // 派发 Android 预测性返回手势（start -> progress -> commit）
    await _sendBackGesture(tester, 'startBackGesture', {
      'touchOffset': <Object?>[12.0, 420.0],
      'progress': 0.15,
      'swipeEdge': 0,
    });
    await tester.pump();
    await _sendBackGesture(tester, 'updateBackGestureProgress', {
      'touchOffset': <Object?>[96.0, 420.0],
      'progress': 0.55,
      'swipeEdge': 0,
    });
    await tester.pump();
    await _sendBackGesture(tester, 'commitBackGesture');
    await tester.pumpAndSettle();

    // 已平滑退回小组件看板
    expect(find.text('搜索小组件看板'), findsOneWidget);
    expect(
      find.byKey(const ValueKey('ptilo_search_back_to_board_btn')),
      findsNothing,
    );
  });

  testWidgets('搜索框常驻可见，输入关键词显示悬浮标签联想并支持点击直达搜索', (tester) async {
    final transport = _FakeLiveSearchTransport();
    final controller = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: transport),
    );
    addTearDown(controller.dispose);

    await _pumpSearchApp(tester, controller, size: const Size(1024, 800));

    // 搜索框常驻可见，无需再点击任何展开按钮
    expect(find.byKey(const ValueKey('ptilo_search_input')), findsOneWidget);
    expect(
      find.byKey(const ValueKey('ptilo_search_field_toggle_btn')),
      findsNothing,
    );

    // 聚焦输入「庄方宜」，等待 300ms 防抖触发标签联想
    await tester.tap(find.byKey(const ValueKey('ptilo_search_input')));
    await tester.enterText(
      find.byKey(const ValueKey('ptilo_search_input')),
      '庄方宜',
    );
    await tester.pump(const Duration(milliseconds: 350));
    await tester.pumpAndSettle();

    expect(
      find.byKey(const ValueKey('ptilo_search_autocomplete_dropdown')),
      findsOneWidget,
    );
    expect(
      find.byKey(const ValueKey('ptilo_search_direct_query_row')),
      findsOneWidget,
    );
    expect(find.text('搜索 “庄方宜”'), findsOneWidget);
    expect(find.text('译：庄方宜 二创'), findsOneWidget);

    // 点击直达搜索行，立即触发检索
    await tester.tap(
      find.byKey(const ValueKey('ptilo_search_direct_query_row')),
    );
    await tester.pumpAndSettle();

    final illustCall = transport.calls.lastWhere(
      (c) => c.method == 'search.illustrations',
    );
    expect(illustCall.params['query'], '庄方宜');
    expect(find.text('白面鸮夜曲'), findsOneWidget);
  });

  testWidgets('非会员启用投稿时间时，搜索筛选弹窗自动禁用预览与热度排序并提示', (tester) async {
    await tester.binding.setSurfaceSize(const Size(1080, 890));
    addTearDown(() => tester.binding.setSurfaceSize(null));
    final transport = _FakeLiveSearchTransport();
    final store = PtiloSettingsStore(
      client: PtiloCoreClient(transport: transport),
    );
    addTearDown(store.dispose);
    await store.setValue('search.sort', 'preview');
    await store.setValue('search.timeRange', 'all');

    late BuildContext hostCtx;
    await tester.pumpWidget(
      MaterialApp(
        theme: VenireTheme.build(brightness: Brightness.dark),
        supportedLocales: const [Locale('zh', 'CN'), Locale('en', 'US')],
        localizationsDelegates: GlobalMaterialLocalizations.delegates,
        locale: const Locale('zh', 'CN'),
        home: Scaffold(
          body: Builder(
            builder: (ctx) {
              hostCtx = ctx;
              return const SizedBox.shrink();
            },
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    showPtiloSearchFilterSheet(
      hostCtx,
      store,
      query: '阿慈谷ヒフミ',
      isPremium: false,
    );
    await tester.pumpAndSettle();

    expect(_key('ptilo_search_filter_date_preview_hint'), findsNothing);

    await _tap(tester, 'ptilo_search_time_7d');
    expect(_key('ptilo_search_filter_date_preview_hint'), findsOneWidget);
    expect(store.stringValue('search.sort', ''), 'date_desc');

    // 点击被禁用的「预览」和「按热度」不能切走排序
    await _tap(tester, 'ptilo_search_sort_preview');
    expect(store.stringValue('search.sort', ''), 'date_desc');
    expect(find.textContaining('不支持「预览」'), findsOneWidget);
    await _tap(tester, 'ptilo_search_sort_popular_desc');
    expect(store.stringValue('search.sort', ''), 'date_desc');
    expect(find.textContaining('非会员账户不支持该热度排序'), findsOneWidget);

    // 切回「不限」后恢复可选
    await _tap(tester, 'ptilo_search_time_all');
    expect(_key('ptilo_search_filter_date_preview_hint'), findsNothing);
    await _tap(tester, 'ptilo_search_sort_popular_desc');
    expect(store.stringValue('search.sort', ''), 'popular_desc');

    Navigator.of(tester.element(_key('ptilo_search_filter_sheet'))).pop();
    await tester.pump(const Duration(seconds: 3));
    await tester.pumpAndSettle();
  });

  testWidgets('会员启用投稿时间时，搜索筛选弹窗仅禁用预览而保留按热度与男女向', (tester) async {
    await tester.binding.setSurfaceSize(const Size(1080, 890));
    addTearDown(() => tester.binding.setSurfaceSize(null));
    final transport = _FakeLiveSearchTransport();
    final store = PtiloSettingsStore(
      client: PtiloCoreClient(transport: transport),
    );
    addTearDown(store.dispose);
    await store.setValue('search.sort', 'popular_desc');
    await store.setValue('search.timeRange', 'all');

    late BuildContext hostCtx;
    await tester.pumpWidget(
      MaterialApp(
        theme: VenireTheme.build(brightness: Brightness.dark),
        supportedLocales: const [Locale('zh', 'CN'), Locale('en', 'US')],
        localizationsDelegates: GlobalMaterialLocalizations.delegates,
        locale: const Locale('zh', 'CN'),
        home: Scaffold(
          body: Builder(
            builder: (ctx) {
              hostCtx = ctx;
              return const SizedBox.shrink();
            },
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    showPtiloSearchFilterSheet(hostCtx, store, query: 'test', isPremium: true);
    await tester.pumpAndSettle();

    await _tap(tester, 'ptilo_search_time_7d');
    expect(_key('ptilo_search_filter_date_preview_hint'), findsOneWidget);
    expect(store.stringValue('search.sort', ''), 'popular_desc');

    await _tap(tester, 'ptilo_search_sort_preview');
    expect(store.stringValue('search.sort', ''), 'popular_desc');
    expect(find.textContaining('不支持「预览」'), findsOneWidget);

    await _tap(tester, 'ptilo_search_sort_popular_male');
    expect(store.stringValue('search.sort', ''), 'popular_male');

    Navigator.of(tester.element(_key('ptilo_search_filter_sheet'))).pop();
    await tester.pump(const Duration(seconds: 3));
    await tester.pumpAndSettle();
  });

  testWidgets('自定义日期区间无效时显示内联错误并禁用应用按钮', (tester) async {
    await tester.binding.setSurfaceSize(const Size(1080, 890));
    addTearDown(() => tester.binding.setSurfaceSize(null));
    final transport = _FakeLiveSearchTransport();
    final store = PtiloSettingsStore(
      client: PtiloCoreClient(transport: transport),
    );
    addTearDown(store.dispose);

    late BuildContext hostCtx;
    await tester.pumpWidget(
      MaterialApp(
        theme: VenireTheme.build(brightness: Brightness.dark),
        supportedLocales: const [Locale('zh', 'CN'), Locale('en', 'US')],
        localizationsDelegates: GlobalMaterialLocalizations.delegates,
        locale: const Locale('zh', 'CN'),
        home: Scaffold(
          body: Builder(
            builder: (ctx) {
              hostCtx = ctx;
              return const SizedBox.shrink();
            },
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    showPtiloSearchFilterSheet(hostCtx, store, query: 'test', isPremium: false);
    await tester.pumpAndSettle();

    await _tap(tester, 'ptilo_search_time_custom');
    await tester.ensureVisible(_key('ptilo_filter_start_date_input'));
    await tester.enterText(_key('ptilo_filter_start_date_input'), '2026-12-15');
    await tester.enterText(_key('ptilo_filter_end_date_input'), '2026-10-01');
    await tester.pumpAndSettle();

    expect(_key('ptilo_search_filter_date_validation_hint'), findsOneWidget);
    expect(
      tester.widget<M3EButton>(_key('ptilo_search_filter_apply_btn')).onPressed,
      isNull,
    );

    // 超过 1 年
    await tester.enterText(_key('ptilo_filter_start_date_input'), '2025-01-01');
    await tester.enterText(_key('ptilo_filter_end_date_input'), '2026-06-01');
    await tester.pumpAndSettle();
    expect(_key('ptilo_search_filter_date_validation_hint'), findsOneWidget);
    expect(
      tester.widget<M3EButton>(_key('ptilo_search_filter_apply_btn')).onPressed,
      isNull,
    );

    // 无效日历日期
    await tester.enterText(_key('ptilo_filter_start_date_input'), '2026-02-30');
    await tester.enterText(_key('ptilo_filter_end_date_input'), '');
    await tester.pumpAndSettle();
    expect(_key('ptilo_search_filter_date_validation_hint'), findsOneWidget);
    expect(
      tester.widget<M3EButton>(_key('ptilo_search_filter_apply_btn')).onPressed,
      isNull,
    );

    // 修正为合法区间后恢复应用按钮
    await tester.enterText(_key('ptilo_filter_start_date_input'), '2026-10-01');
    await tester.enterText(_key('ptilo_filter_end_date_input'), '2026-12-15');
    await tester.pumpAndSettle();
    expect(_key('ptilo_search_filter_date_validation_hint'), findsNothing);
    expect(
      tester.widget<M3EButton>(_key('ptilo_search_filter_apply_btn')).onPressed,
      isNotNull,
    );

    Navigator.of(tester.element(_key('ptilo_search_filter_sheet'))).pop();
    await tester.pumpAndSettle();
  });

  testWidgets('端到端自定义日期+预览筛选转发 startDate/endDate 并显示结果页横幅与摘要', (tester) async {
    await tester.binding.setSurfaceSize(const Size(1080, 890));
    addTearDown(() => tester.binding.setSurfaceSize(null));
    final transport = _FakeLiveSearchTransport();
    final c = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: transport),
    );
    addTearDown(c.dispose);
    final store = PtiloSettingsStore(
      client: PtiloCoreClient(transport: transport),
    );
    addTearDown(store.dispose);
    await store.setValue('search.sort', 'preview');

    await tester.pumpWidget(
      MaterialApp(
        builder: (_, child) => TranslationProvider(child: child!),
        theme: VenireTheme.build(brightness: Brightness.dark),
        supportedLocales: const [Locale('zh', 'CN'), Locale('en', 'US')],
        localizationsDelegates: GlobalMaterialLocalizations.delegates,
        locale: const Locale('zh', 'CN'),
        home: Scaffold(
          body: ListenableBuilder(
            listenable: c,
            builder: (_, _) => PtiloSearchView(
              controller: c,
              settingsStore: store,
              onOpenDetail: (_) {},
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    await tester.enterText(_key('ptilo_search_input'), '阿慈谷ヒフミ');
    await _tap(tester, 'ptilo_search_filter_header_action_btn');

    await _tap(tester, 'ptilo_search_time_custom');
    await tester.ensureVisible(_key('ptilo_filter_start_date_input'));
    await tester.enterText(_key('ptilo_filter_start_date_input'), '2026-10-01');
    await tester.enterText(_key('ptilo_filter_end_date_input'), '2026-12-15');
    await tester.pumpAndSettle();

    expect(_key('ptilo_search_filter_date_preview_hint'), findsOneWidget);
    await _tap(tester, 'ptilo_search_filter_apply_btn');

    final req = transport.calls.lastWhere(
      (call) => call.method == 'search.illustrations',
    );
    expect(req.params['query'], '阿慈谷ヒフミ');
    expect(req.params['sort'], 'date_desc');
    expect(req.params['startDate'], '2026-10-01');
    expect(req.params['endDate'], '2026-12-15');

    expect(find.text('2026-10-01 ~ 2026-12-15'), findsOneWidget);
    expect(find.text('custom'), findsNothing);
    expect(_key('ptilo_pixiv_search_notice_banner'), findsOneWidget);
  });

  testWidgets('后端返回 noticeCode 与 effectiveSort 时同步状态并在结果页展示可关闭提示横幅', (
    tester,
  ) async {
    final transport = _FakeLiveSearchTransport()
      ..overrideEffectiveSort = 'date_desc'
      ..overrideNoticeCode = kPtiloNoticeNonPremiumPopularFallbackForDate;
    final c = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: transport),
    );
    addTearDown(c.dispose);
    c.setSearchQuery('sky');
    c.searchSort = 'popular_desc';
    c.searchTimeRange = '7d';
    await c.executeRemoteSearch(refresh: true);

    expect(c.searchSort, 'date_desc');
    expect(c.searchNoticeCode, kPtiloNoticeNonPremiumPopularFallbackForDate);

    await tester.binding.setSurfaceSize(const Size(1080, 890));
    addTearDown(() => tester.binding.setSurfaceSize(null));
    await tester.pumpWidget(
      MaterialApp(
        theme: VenireTheme.build(brightness: Brightness.dark),
        supportedLocales: const [Locale('zh', 'CN'), Locale('en', 'US')],
        localizationsDelegates: GlobalMaterialLocalizations.delegates,
        locale: const Locale('zh', 'CN'),
        home: Scaffold(
          body: ListenableBuilder(
            listenable: c,
            builder: (_, _) =>
                PtiloSearchView(controller: c, onOpenDetail: (_) {}),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(_key('ptilo_pixiv_search_notice_banner'), findsOneWidget);
    await tester.tap(
      find.descendant(
        of: _key('ptilo_pixiv_search_notice_banner'),
        matching: find.byType(IconButton),
      ),
    );
    await tester.pumpAndSettle();
    expect(_key('ptilo_pixiv_search_notice_banner'), findsNothing);
  });

  testWidgets('日期筛选无结果时展示快捷清除投稿时间按钮并可一键重搜', (tester) async {
    final transport = _FakeLiveSearchTransport()..overrideSearchItems = [];
    final c = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: transport),
    );
    addTearDown(c.dispose);
    final store = PtiloSettingsStore(
      client: PtiloCoreClient(transport: transport),
    );
    addTearDown(store.dispose);
    await store.setValue('search.timeRange', 'custom');
    await store.setValue('search.startDate', '2026-10-01');
    await store.setValue('search.endDate', '2026-12-15');

    c.setSearchDraft('阿慈谷ヒフミ');
    c.searchTimeRange = 'custom';
    c.searchStartDate = '2026-10-01';
    c.searchEndDate = '2026-12-15';
    await c.executeRemoteSearch(refresh: true);

    await tester.binding.setSurfaceSize(const Size(1080, 890));
    addTearDown(() => tester.binding.setSurfaceSize(null));
    await tester.pumpWidget(
      MaterialApp(
        theme: VenireTheme.build(brightness: Brightness.dark),
        supportedLocales: const [Locale('zh', 'CN'), Locale('en', 'US')],
        localizationsDelegates: GlobalMaterialLocalizations.delegates,
        locale: const Locale('zh', 'CN'),
        home: Scaffold(
          body: ListenableBuilder(
            listenable: c,
            builder: (_, _) => PtiloSearchView(
              controller: c,
              settingsStore: store,
              onOpenDetail: (_) {},
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(_key('ptilo_search_empty_card'), findsOneWidget);
    expect(_key('ptilo_search_empty_clear_date_btn'), findsOneWidget);
    expect(find.textContaining('2026-10-01 ~ 2026-12-15'), findsWidgets);

    transport.overrideSearchItems = null;
    await _tap(tester, 'ptilo_search_empty_clear_date_btn');

    expect(c.searchTimeRange, 'all');
    expect(c.searchStartDate, isNull);
    expect(c.searchEndDate, isNull);
    expect(store.stringValue('search.timeRange', ''), 'all');
    final latestReq = transport.calls.lastWhere(
      (call) => call.method == 'search.illustrations',
    );
    expect(latestReq.params.containsKey('startDate'), isFalse);
    expect(latestReq.params.containsKey('endDate'), isFalse);
    expect(find.text('白面鸮夜曲'), findsOneWidget);
  });
}

Future<void> _openSearchField(WidgetTester tester) async {
  expect(find.byKey(const ValueKey('ptilo_search_input')), findsOneWidget);
}
