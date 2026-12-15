import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_utility_views.dart';
import 'package:ptilo_flutter/features/discover/ptilo_discover_view.dart';
import 'package:ptilo_flutter/features/discover/ptilo_ranking_and_search_views.dart';
import 'package:ptilo_flutter/features/library/ptilo_keep_view.dart';
import 'package:ptilo_flutter/features/library/ptilo_watch_later_view.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_compact_and_results.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  Future<void> pump(WidgetTester tester, Widget page) async {
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = const Size(1040, 890);
    addTearDown(tester.view.resetDevicePixelRatio);
    addTearDown(tester.view.resetPhysicalSize);
    await tester.pumpWidget(
      TranslationProvider(
        child: MaterialApp(
          theme: VenireTheme.build(brightness: Brightness.dark),
          home: VenireExpressiveThemeBridge(child: Scaffold(body: page)),
        ),
      ),
    );
    await tester.pump();
  }

  for (final page in [
    'ranking',
    'stats',
    'keep',
    'watchLater',
    'downloads',
    'discover',
  ]) {
    testWidgets('$page header keeps actions aligned on resize', (tester) async {
      final c = PtiloWorkspaceController();
      addTearDown(c.dispose);
      var backs = 0;
      final widget = switch (page) {
        'ranking' => PtiloRankingView(
          controller: c,
          onOpenDetail: (_) {},
          onOpenArtist: (_, _) {},
        ),
        'stats' => PtiloStatsView(controller: c),
        'keep' => PtiloKeepView(controller: c, onOpenDetail: (_) {}),
        'watchLater' => PtiloWatchLaterView(
          controller: c,
          onOpenDetail: (_) {},
        ),
        'downloads' => PtiloDownloadsView(
          controller: c,
          showBackButton: true,
          onBack: () => backs++,
        ),
        _ => PtiloDiscoverView(
          controller: c,
          active: false,
          onOpenDetail: (_, {page = 0}) {},
          onOpenArtist: (_, _) {},
          onOpenTagSearch: (_) {},
          onOpenRecommend: () {},
          onOpenRanking: () {},
          onOpenSearch: () {},
          onOpenQuickReview: () {},
          onOpenSettings: () {},
          onOpenLayoutPopover: (_) {},
        ),
      };
      await pump(tester, widget);
      final bar = find.byType(VenireAdaptiveMergeBar).first;
      final layout = tester.widget<VenireAdaptiveMergeBar>(bar);
      final title = tester.getRect(find.byWidget(layout.leading!));
      final actions = tester.getRect(find.byWidget(layout.secondary!));
      expect(title.center.dy, closeTo(actions.center.dy, 0.5));
      expect(title.right, lessThanOrEqualTo(actions.left));
      if (page == 'downloads') {
        final back = find.byKey(const ValueKey('ptilo_top_bar_back_button'));
        expect(back, findsOneWidget);
        await tester.tap(back);
        expect(backs, 1);
      }
      for (final width in [600.0, 400.0, 360.0, 1040.0]) {
        tester.view.physicalSize = Size(width, 890);
        await tester.pump();
        await tester.pump(const Duration(milliseconds: 16));
      }
    });
  }

  testWidgets('Search moves the whole action group below expanded tabs', (
    tester,
  ) async {
    await pump(
      tester,
      PtiloSearchTopTabsRow(
        isLocalTab: false,
        isCompact: false,
        showResultsMode: true,
        isExternalSource: false,
        loadingSearch: false,
        onSelectLocalTab: (_) {},
        headerConfig: const PtiloTopBarZoneConfig(
          tabDisplayMode: PtiloTopBarTabMode.expanded,
        ),
        actionSpecs: [
          for (var i = 0; i < 5; i++)
            PtiloHeaderActionSpec(
              id: 'item$i',
              key: ValueKey('item$i'),
              label: 'Item $i',
              icon: const Icon(Icons.add),
              onPressed: () {},
            ),
        ],
      ),
    );
    Rect rect(String key) => tester.getRect(find.byKey(ValueKey(key)));
    expect(rect('item0').center.dy, rect('ptilo_search_top_tabs').center.dy);
    tester.view.physicalSize = const Size(360, 890);
    await tester.pump();
    expect(
      rect('item0').top,
      greaterThan(rect('ptilo_search_top_tabs').bottom),
    );
    expect(rect('item0').center.dy, rect('item4').center.dy);
    expect(rect('item4').right, lessThanOrEqualTo(360));
  });
}
