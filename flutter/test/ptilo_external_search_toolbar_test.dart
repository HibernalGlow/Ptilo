import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_view.dart';
import 'package:ptilo_flutter/shell/ptilo_site_strings.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

const _scope = 'ext_search:gelbooru';
const _term = 'si_(arknights)';
Finder _key(String id) => find.byKey(ValueKey(id));

class _Transport implements PtiloCoreTransport {
  final requests = <Map<String, Object?>>[];
  @override
  String get transportName => 'rust-frb-search-toolbar';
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
    if (method == 'booru.search') requests.add(params);
    return PtiloBridgeResponse(
      id: method,
      ok: true,
      result: {
        'data': {
          'items': [
            for (var i = 1; i <= 6; i++)
              {
                'id': i,
                'nativeId': '$i',
                'sourceId': 'gelbooru',
                'title': 'Sky $i',
                'rating': 'general',
                'tags': [_term],
                'width': 900,
                'height': 1200,
              },
          ],
          'hasNextPage': false,
        },
      },
    );
  }
}

Future<void> _pump(
  WidgetTester tester,
  PtiloWorkspaceController c,
  double width, {
  String term = _term,
}) async {
  await tester.binding.setSurfaceSize(Size(width, 890));
  addTearDown(() => tester.binding.setSurfaceSize(null));
  addTearDown(c.dispose);
  c.setSearchDraft(term);
  await c.selectSearchSource('gelbooru');
  await tester.pumpWidget(
    MaterialApp(
      theme: ThemeData(
        brightness: width == 400 ? Brightness.light : Brightness.dark,
      ),
      supportedLocales: const [Locale('en', 'US'), Locale('zh', 'CN')],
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
            onHandoffWorks: (_) {},
          ),
        ),
      ),
    ),
  );
  await tester.pumpAndSettle();
}

Future<void> _tap(WidgetTester tester, String key) async {
  final target = _key(key);
  await tester.ensureVisible(target);
  await tester.pumpAndSettle();
  await tester.tap(target);
  await tester.pumpAndSettle();
}

void main() {
  for (final width in [360.0, 400.0, 640.0, 1080.0]) {
    testWidgets(
      'external toolbar keeps one visible control per action at $width',
      (tester) async {
        final c = PtiloWorkspaceController(
          client: PtiloCoreClient(transport: _Transport()),
          sourceRegistry: ContentSourceRegistry(),
        );
        await _pump(tester, c, width);
        expect(tester.takeException(), isNull);
        for (final key in [
          'ptilo_search_input',
          'ptilo_source_selector_dropdown',
          'ptilo_ext_sort_dropdown',
          'ptilo_ext_rating_dropdown',
          'ptilo_collection_filter_btn_$_scope',
          'ptilo_search_layout_toggle_btn',
          'ptilo_external_more',
          'ptilo_external_bulk_download_btn',
          'ptilo_external_search_handoff_rossi',
          'ptilo_prisma_to_pool_btn',
          'ptilo_external_search_quick_review_btn',
        ]) {
          expect(_key(key).hitTestable(), findsOneWidget, reason: key);
        }
        expect(_key('ptilo_collection_filter_btn_search_refine'), findsNothing);
        expect(_key('ptilo_collection_sort_btn_$_scope'), findsNothing);
        expect(_key('ptilo_ext_range_latest'), findsNothing);
        expect(find.byType(InputChip), findsNothing);
        final first = find.byType(PtiloOverlayArtworkCard).first;
        expect(tester.getTopLeft(first).dy, lessThan(300));
        await _tap(tester, 'ptilo_external_more');
        expect(_key('ptilo_external_web_challenge_btn'), findsOneWidget);
        expect(_key('ptilo_ext_open_browser_btn'), findsOneWidget);
        expect(tester.takeException(), isNull);
      },
    );
  }

  testWidgets(
    'site order clears only local ordering, with no extra search for local changes',
    (tester) async {
      final transport = _Transport();
      final c = PtiloWorkspaceController(
        client: PtiloCoreClient(transport: transport),
        sourceRegistry: ContentSourceRegistry(),
      );
      await _pump(tester, c, 360);
      final strings = siteStrings(
        tester.element(_key('ptilo_ext_sort_dropdown')),
      );
      expect(transport.requests, hasLength(1));
      c.setCollectionFilter(_scope, const PtiloUnifiedFilter(query: 'Sky'));
      await tester.pumpAndSettle();
      await _tap(tester, 'ptilo_ext_sort_dropdown');
      await _tap(tester, 'ptilo_collection_sort_${_scope}_views_desc');
      expect(transport.requests, hasLength(1));
      expect(
        c.collectionFilterFor(_scope).effectiveSortRules.single.field,
        'views',
      );
      expect(_key('ptilo_collection_chip_${_scope}_sort'), findsNothing);
      expect(
        find.text(strings.localSort(order: '${strings.byViews}↓')),
        findsOneWidget,
      );
      await _tap(tester, 'ptilo_ext_sort_dropdown');
      await _tap(tester, 'ptilo_ext_sort_score_desc');
      expect(c.collectionFilterFor(_scope).effectiveSortRules, isEmpty);
      expect(c.collectionFilterFor(_scope).query, 'Sky');
      expect(transport.requests, hasLength(2));
      expect(transport.requests.last['sort'], 'score_desc');
      expect(transport.requests.last['page'], 1);
      expect(find.text(strings.highest), findsOneWidget);
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets('removing one term searches with the remaining term', (
    tester,
  ) async {
    final c = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: _Transport()),
    );
    await _pump(tester, c, 400, term: '$_term sky');
    expect(find.byType(InputChip), findsNWidgets(2));
    await _tap(tester, 'ptilo_remove_term_sky');
    await tester.pumpAndSettle();
    expect(c.searchQuery, _term);
    expect(find.byType(InputChip), findsNothing);
    expect(tester.takeException(), isNull);
  });
}
