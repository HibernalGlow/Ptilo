import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_expressive_datetime_range_dialog.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_multi_priority_sort_editor.dart';
import 'package:ptilo_flutter/features/discover/ptilo_local_ranking_board.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_local_and_trending_widgets.dart';
import 'package:ptilo_flutter/features/search/ptilo_local_ranking_preset_strip.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';

Widget _wrapApp(Widget child) {
  return MaterialApp(
    theme: ThemeData(useMaterial3: true, colorSchemeSeed: Colors.indigo),
    home: VenireExpressiveThemeBridge(
      child: Scaffold(body: SingleChildScrollView(child: child)),
    ),
  );
}

void main() {
  testWidgets('多条件优先级排序编辑器支持叠加、方向切换与公式权重展开', (tester) async {
    var rules = <PtiloSortRule>[];
    var weights = PtiloFormulaWeights.balanced;

    await tester.pumpWidget(
      _wrapApp(
        StatefulBuilder(
          builder: (context, setState) => PtiloMultiPrioritySortEditor(
            rules: rules,
            formulaWeights: weights,
            onRulesChanged: (next) => setState(() => rules = next),
            onFormulaWeightsChanged: (w) => setState(() => weights = w),
          ),
        ),
      ),
    );

    await tester.tap(
      find.byKey(const ValueKey('ptilo_sort_candidate_bookmarks')),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('ptilo_sort_candidate_rate')));
    await tester.pumpAndSettle();

    expect(rules.length, 2);
    expect(rules[0].field, 'bookmarks');
    expect(rules[1].field, 'rate');
    expect(find.text('按 1 → 2 依次排序'), findsOneWidget);

    await tester.tap(
      find.byKey(const ValueKey('ptilo_sort_candidate_formula')),
    );
    await tester.pumpAndSettle();
    expect(find.text('综合公式权重'), findsOneWidget);
  });

  testWidgets('Expressive 日期范围弹窗支持快捷区间与不限时间切换', (tester) async {
    PtiloDateRangeResult? picked;

    await tester.pumpWidget(
      MaterialApp(
        home: VenireExpressiveThemeBridge(
          child: Scaffold(
            body: Builder(
              builder: (context) => ElevatedButton(
                onPressed: () async {
                  picked = await showPtiloExpressiveDateTimeRangeDialog(
                    context,
                    title: '自定义采集范围',
                    allowUnrestricted: true,
                    confirmLabel: '开始补采',
                  );
                },
                child: const Text('打开'),
              ),
            ),
          ),
        ),
      ),
    );

    await tester.tap(find.text('打开'));
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('ptilo_expressive_datetime_range_dialog')),
      findsOneWidget,
    );

    await tester.tap(find.text('不限时间'));
    await tester.pumpAndSettle();
    expect(find.text('已选择「不限时间」'), findsOneWidget);

    await tester.tap(
      find.byKey(const ValueKey('ptilo_datetime_range_confirm_btn')),
    );
    await tester.pumpAndSettle();
    expect(picked?.unrestricted, isTrue);
  });

  testWidgets('local preset picker and ranking omit the pool editor', (
    tester,
  ) async {
    final controller = PtiloWorkspaceController();
    addTearDown(controller.dispose);
    controller.searchPresets.add(
      const PtiloSearchPreset(
        id: 'local',
        name: 'Sky',
        query: 'sky',
        collectedCount: 0,
      ),
    );
    await tester.pumpWidget(
      _wrapApp(
        PtiloSearchLocalTabContent(
          controller: controller,
          onGoToSearch: () {},
          onApplyPreset: (_) {},
        ),
      ),
    );
    await tester.pumpAndSettle();
    void expectNoEditor() {
      expect(find.byKey(const ValueKey('local_tag_pools_card')), findsNothing);
      expect(find.byKey(const ValueKey('ptilo_pool_seed_input')), findsNothing);
      expect(find.byKey(const ValueKey('ptilo_pool_create_btn')), findsNothing);
    }

    expectNoEditor();
    await tester.tap(
      find.byKey(const ValueKey('local_ranking_continue_last_card')),
    );
    await tester.pumpAndSettle();
    expectNoEditor();
    expect(find.byType(PtiloLocalRankingPresetStrip), findsOneWidget);
    expect(find.byType(PtiloLocalRankingCollectedBoard), findsOneWidget);
  });

  testWidgets(
    'ranking keeps one primary action, one sort and one date selector',
    (tester) async {
      final controller = PtiloWorkspaceController();
      addTearDown(controller.dispose);
      const preset = PtiloSearchPreset(
        id: 'preset_test_1',
        name: '测试热度榜',
        query: 'オリジナル',
        collectedCount: 0,
      );

      await tester.pumpWidget(
        _wrapApp(
          PtiloLocalRankingCollectedBoard(
            controller: controller,
            preset: preset,
          ),
        ),
      );
      await tester.pumpAndSettle();

      expect(
        find.byKey(const ValueKey('ptilo_local_ranking_collect_btn')),
        findsOneWidget,
      );
      Finder key(String name) => find.byKey(ValueKey(name));
      expect(key('ptilo_local_ranking_sort'), findsOneWidget);
      expect(
        key('ptilo_collection_sort_btn_local_ranking:preset_test_1'),
        findsNothing,
      );
      expect(key('ptilo_local_ranking_multi_sort_btn'), findsNothing);
      expect(key('ptilo_local_ranking_settings_btn'), findsNothing);
      await tester.tap(key('ptilo_local_ranking_actions'));
      await tester.pumpAndSettle();
      expect(key('ptilo_local_ranking_settings_btn'), findsOneWidget);
      await tester.tap(key('ptilo_local_ranking_backfill_btn'));
      await tester.pumpAndSettle();
      expect(key('ptilo_expressive_datetime_range_dialog'), findsOneWidget);
      Navigator.of(
        tester.element(key('ptilo_expressive_datetime_range_dialog')),
      ).pop();
      await tester.pumpAndSettle();
      await tester.tap(key('ptilo_local_ranking_period'));
      await tester.pumpAndSettle();
      await tester.tap(key('ptilo_timeline_milestone_7d'));
      await tester.pumpAndSettle();
      expect(
        controller.collectionFilterFor('local_ranking:preset_test_1').timeRange,
        '7d',
      );
    },
  );
}
