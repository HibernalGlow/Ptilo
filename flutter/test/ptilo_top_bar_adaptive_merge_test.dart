import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_host.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_ui_parity/venire_ui_parity.dart';

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  Widget buildPawchiveBar(double width) {
    return TranslationProvider(
      child: MaterialApp(
        theme: VenireTheme.build(brightness: Brightness.dark),
        home: Scaffold(
          body: Align(
            alignment: Alignment.topLeft,
            child: SizedBox(
              width: width,
              child: Padding(
                padding: const EdgeInsets.fromLTRB(16, 12, 16, 6),
                child: PtiloTopBarPageHost<int>(
                  pageId: PtiloTopBarPageIds.archiveHome,
                  brandTitle: 'Pawchive',
                  showBrandBar: false,
                  desktopLeading: const Padding(
                    padding: EdgeInsets.only(right: 12),
                    child: Text(
                      'Pawchive',
                      key: ValueKey('pawchive_title'),
                      style: TextStyle(
                        fontSize: 22,
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                  ),
                  desktopTrailing: VenireMoreMenuButton(
                    key: const ValueKey('ptilo_desktop_more_menu'),
                    tooltip: '更多操作',
                    itemsBuilder: (_) => [
                      VenireMoreMenuItem(
                        key: const ValueKey('ptilo_more_menu_toggle_ui_mode'),
                        label: '切换移动端 UI',
                        onPressed: () {},
                      ),
                    ],
                  ),
                  tabs: [
                    for (var i = 0; i < 4; i++)
                      PtiloHeaderTabOption<int>(
                        key: ValueKey('feed_tab_$i'),
                        value: i,
                        label: 'Tab $i',
                        iconBuilder: (_) => const GlyphIcon(
                          AppGlyphs.calendar,
                          size: 17,
                        ),
                      ),
                  ],
                  selectedTab: 0,
                  onTabChanged: (_) {},
                  pageActionSpecs: [
                    PtiloHeaderActionSpec(
                      id: 'layout',
                      key: const ValueKey('site_home_layout'),
                      label: '布局',
                      icon: const GlyphIcon(AppGlyphs.apps, size: 18),
                      onPressed: () {},
                    ),
                    PtiloHeaderActionSpec(
                      id: 'collect',
                      key: const ValueKey('site_home_collect'),
                      label: '采集',
                      icon: const GlyphIcon(AppGlyphs.add, size: 18),
                      onPressed: () {},
                    ),
                    PtiloHeaderActionSpec(
                      id: 'refresh',
                      key: const ValueKey('site_home_refresh'),
                      label: '刷新',
                      icon: const GlyphIcon(AppGlyphs.refresh, size: 18),
                      onPressed: () {},
                    ),
                  ],
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }

  testWidgets(
    'Pawchive 顶栏在 520dp 宽度自动单行合并、去重「更多操作」菜单并通过布局健康门禁',
    (tester) async {
      await tester.pumpWidget(buildPawchiveBar(520));
      await tester.pumpAndSettle();

      final titleRect = tester.getRect(find.byKey(const ValueKey('pawchive_title')));
      final tab0Rect = tester.getRect(find.byKey(const ValueKey('feed_tab_0')));
      final moreRect = tester.getRect(
        find.byKey(const ValueKey('ptilo_desktop_more_menu')),
      );

      // 标题、Tab 与右侧动作组合并到同一水平行，无不必要折行。
      expect((titleRect.center.dy - tab0Rect.center.dy).abs(), lessThanOrEqualTo(2.0));
      expect((tab0Rect.center.dy - moreRect.center.dy).abs(), lessThanOrEqualTo(2.0));

      // 仅存在一个「更多操作」按钮，且点击可打开合并后的桌面菜单项。
      expect(find.byTooltip('更多操作'), findsOneWidget);
      expectNoToolbarLayoutIssues(tester, contextLabel: 'Pawchive 520dp');

      await tester.tap(find.byKey(const ValueKey('ptilo_desktop_more_menu')));
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('ptilo_more_menu_toggle_ui_mode')),
        findsOneWidget,
      );
    },
  );

  testWidgets(
    'Pawchive 顶栏在 320dp 极窄宽度自动对齐拆行且无跨行悬空错位',
    (tester) async {
      await tester.pumpWidget(buildPawchiveBar(320));
      await tester.pumpAndSettle();

      final titleRect = tester.getRect(find.byKey(const ValueKey('pawchive_title')));
      final layoutRect = tester.getRect(
        find.byKey(const ValueKey('site_home_layout')),
      );
      final tab0Rect = tester.getRect(find.byKey(const ValueKey('feed_tab_0')));

      // 行 1：标题与动作按钮组水平对齐；行 2：Tab 位于下方。
      expect((titleRect.center.dy - layoutRect.center.dy).abs(), lessThanOrEqualTo(2.0));
      expect(tab0Rect.top, greaterThan(layoutRect.bottom));
      expect(find.byTooltip('更多操作'), findsOneWidget);
      expectNoToolbarLayoutIssues(tester, contextLabel: 'Pawchive 320dp');
    },
  );
}
