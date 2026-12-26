import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_local_ranking_board.dart';
import 'package:ptilo_flutter/shell/ptilo_site_strings.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';

const _scope = 'local_ranking:sky';
const _preset = PtiloSearchPreset(
  id: 'sky',
  name: 'Sky and a very long preset name for narrow displays',
  query: 'sky',
  collectedCount: 510,
);

const _art = PtiloArtworkItem(
  id: '42',
  title: 'Sky',
  translatedTitle: 'Sky',
  artistId: 'artist:7',
  artistName: 'Tester',
  translatedArtistName: 'Tester',
  width: 900,
  height: 1200,
  pageCount: 104,
  bookmarkCount: 5500,
  totalViews: 55000,
  isR18: true,
  isAi: true,
  tags: ['sky'],
  topColor: Color(0xFF334455),
  bottomColor: Color(0xFF112233),
  artistStatus: ArtistStatusSnapshot(state: ArtistRelationshipState.neutral),
);

Finder _key(String id) => find.byKey(ValueKey(id));

Future<void> _tap(WidgetTester tester, String id) async {
  await tester.ensureVisible(_key(id));
  await tester.pumpAndSettle();
  await tester.tap(_key(id));
  await tester.pumpAndSettle();
}

Future<void> _mount(
  WidgetTester tester,
  PtiloWorkspaceController controller,
  double width,
) async {
  await tester.binding.setSurfaceSize(Size(width, 890));
  addTearDown(() => tester.binding.setSurfaceSize(null));
  addTearDown(controller.dispose);
  controller.localRankingTotalCount = 510;
  controller.localRankingItems = [_art];
  await tester.pumpWidget(
    MaterialApp(
      theme: VenireTheme.build(
        brightness: width == 400 ? Brightness.light : Brightness.dark,
        preset: VenirePalettePreset.ptiloSage,
      ),
      locale: width == 400
          ? const Locale('en', 'US')
          : const Locale('zh', 'CN'),
      supportedLocales: const [Locale('en', 'US'), Locale('zh', 'CN')],
      localizationsDelegates: GlobalMaterialLocalizations.delegates,
      home: VenireExpressiveThemeBridge(
        child: Scaffold(
          body: SingleChildScrollView(
            padding: const EdgeInsets.all(8),
            child: ListenableBuilder(
              listenable: controller,
              builder: (_, _) => PtiloLocalRankingCollectedBoard(
                controller: controller,
                preset: _preset,
                onOpenDetail: (_) {},
              ),
            ),
          ),
        ),
      ),
    ),
  );
  await tester.pumpAndSettle();
}

void main() {
  testWidgets('reset in the filter sheet preserves inline criteria', (
    tester,
  ) async {
    final c = PtiloWorkspaceController();
    c.setCollectionFilter(
      _scope,
      const PtiloUnifiedFilter(
        query: 'sky',
        timeRange: '7d',
        minBookmarks: 100,
        sort: 'views',
      ),
    );
    await _mount(tester, c, 360);
    await _tap(tester, 'ptilo_collection_filter_btn_$_scope');
    expect(_key('ptilo_collection_filter_query_input'), findsNothing);
    expect(_key('ptilo_sort_candidate_views'), findsNothing);
    await _tap(tester, 'ptilo_collection_filter_reset_btn');
    await _tap(tester, 'ptilo_collection_filter_apply_btn');
    final f = c.collectionFilterFor(_scope);
    expect(f.query, 'sky');
    expect(f.timeRange, '7d');
    expect(f.minBookmarks, isNull);
    expect(f.effectiveSortRules.single.field, 'views');
    expect(tester.takeException(), isNull);
  });

  for (final width in [360.0, 400.0, 640.0, 1080.0]) {
    testWidgets('compact header and non-overlapping card badges at $width', (
      tester,
    ) async {
      final c = PtiloWorkspaceController();
      await _mount(tester, c, width);
      expect(tester.takeException(), isNull);
      expect(find.text(_preset.name), findsOneWidget);
      final card = find.byType(PtiloOverlayArtworkCard);
      final hero = find.byKey(const ValueKey('ptilo_local_ranking_hero_bento'));
      final firstContent = hero.evaluate().isNotEmpty ? hero : card;
      expect(
        tester.getTopLeft(firstContent).dy,
        lessThan(width < 530 ? 190 : 145),
      );
      for (final id in [
        'local_ranking_preset_strip_switch',
        'ptilo_local_ranking_collect_btn',
        'ptilo_local_ranking_actions',
        'ptilo_local_ranking_sort',
        'ptilo_local_ranking_period',
        'ptilo_collection_filter_btn_$_scope',
        'ptilo_local_rank_1',
      ]) {
        expect(_key(id).hitTestable(), findsOneWidget, reason: id);
      }
      final badges = [
        _key('ptilo_local_rank_1'),
        for (final text in ['104P', 'AI', 'R-18'])
          find.descendant(of: card, matching: find.text(text)).first,
      ];
      final area = tester.getRect(card);
      for (var i = 0; i < badges.length; i++) {
        final rect = tester.getRect(badges[i]);
        expect(
          area.contains(rect.topLeft) && area.contains(rect.bottomRight),
          isTrue,
        );
        for (final other in badges.skip(i + 1)) {
          expect(rect.overlaps(tester.getRect(other)), isFalse);
        }
      }
      await _tap(tester, 'ptilo_local_rank_1');
      expect(find.text('55000'), findsOneWidget);
      expect(tester.takeException(), isNull);
    });
  }

  testWidgets(
    'ranking order preserves secondary rules and offers advanced editing',
    (tester) async {
      final c = PtiloWorkspaceController();
      c.setCollectionFilter(
        _scope,
        const PtiloUnifiedFilter(
          sortRules: [
            PtiloSortRule(field: 'bookmarks', descending: true),
            PtiloSortRule(field: 'rate', descending: false),
          ],
        ),
      );
      await _mount(tester, c, 400);
      await _tap(tester, 'ptilo_local_ranking_sort');
      await _tap(tester, 'ptilo_collection_sort_${_scope}_formula_desc');
      final rules = c.collectionFilterFor(_scope).effectiveSortRules;
      expect(rules.map((rule) => rule.field), ['formula', 'bookmarks', 'rate']);
      expect(rules.last.descending, isFalse);
      expect(_key('ptilo_collection_chip_${_scope}_sort'), findsNothing);
      await _tap(tester, 'ptilo_local_ranking_sort');
      await _tap(tester, 'ptilo_collection_sort_advanced_$_scope');
      expect(_key('ptilo_sort_candidate_views'), findsOneWidget);
      await _tap(tester, 'ptilo_local_ranking_apply_sort');
      expect(c.collectionFilterFor(_scope).effectiveSortRules, rules);
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets(
    'date shortcuts discard old dates and reset clears the search field',
    (tester) async {
      final c = PtiloWorkspaceController();
      c.setCollectionFilter(
        _scope,
        const PtiloUnifiedFilter(
          timeRange: 'custom',
          startDate: '2025-12-01',
          endDate: '2026-01-01',
          tag: 'sky',
        ),
      );
      await _mount(tester, c, 360);
      final input = find.descendant(
        of: _key('ptilo_local_ranking_keyword_input'),
        matching: find.byType(TextField),
      );
      await tester.enterText(input, 'sky');
      await tester.pumpAndSettle();
      expect(c.collectionFilterFor(_scope).query, 'sky');
      await _tap(tester, 'ptilo_local_ranking_period');
      await _tap(tester, 'ptilo_timeline_milestone_7d');
      final f = c.collectionFilterFor(_scope);
      expect(f.timeRange, '7d');
      expect(f.startDate, isNull);
      expect(f.endDate, isNull);
      expect(f.query, 'sky');
      expect(_key('ptilo_collection_chip_${_scope}_time'), findsNothing);
      expect(_key('ptilo_collection_chip_${_scope}_query'), findsNothing);
      expect(_key('ptilo_collection_chip_${_scope}_tag'), findsOneWidget);
      await _tap(tester, 'ptilo_collection_reset_$_scope');
      expect(c.collectionFilterFor(_scope).isActive, isFalse);
      expect(tester.widget<TextField>(input).controller!.text, isEmpty);
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets(
    'paused runs keep one resume action and move cancel into the menu',
    (tester) async {
      final c = PtiloWorkspaceController()
        ..localRankingRun = {'status': 'PAUSED', 'pages': 17, 'newWorks': 510};
      await _mount(tester, c, 640);
      final s = siteStrings(
        tester.element(find.byType(PtiloLocalRankingCollectedBoard)),
      );
      expect(find.text(s.rankResume), findsOneWidget);
      expect(find.textContaining(s.rankScanned(pages: 17)), findsOneWidget);
      expect(_key('ptilo_local_ranking_pause_btn'), findsNothing);
      expect(_key('ptilo_local_ranking_cancel_btn'), findsNothing);
      await _tap(tester, 'ptilo_local_ranking_actions');
      expect(
        _key('ptilo_local_ranking_cancel_btn').hitTestable(),
        findsOneWidget,
      );
      await _tap(tester, 'ptilo_local_ranking_stats');
      expect(find.text(s.median), findsOneWidget);
      expect(tester.takeException(), isNull);
    },
  );
}
