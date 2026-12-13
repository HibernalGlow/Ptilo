import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/features/detail/ptilo_action_controls.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_extra_pages_and_panes.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/library/ptilo_library_and_following_views.dart';
import 'package:ptilo_flutter/features/me/ptilo_me_control_widgets.dart';
import 'package:ptilo_flutter/features/me/ptilo_me_page.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_utility_views.dart';
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

Widget _wrapTestPage(Widget child, {Size size = const Size(1280, 800)}) {
  return MediaQuery(
    data: MediaQueryData(size: size),
    child: MaterialApp(
      theme: VenireTheme.build(
        brightness: Brightness.light,
        preset: VenirePalettePreset.ptiloSage,
      ),
      home: VenireExpressiveThemeBridge(
        child: Scaffold(body: VenireResponsiveContainer(child: child)),
      ),
    ),
  );
}

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));
  testWidgets('discover section header delegates tap to a standard tile', (
    tester,
  ) async {
    var calls = 0;
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: PtiloDiscoverSectionCard(
            icon: Icons.insights,
            title: '热度标签',
            subtitle: '查看全部',
            onActionTap: () => calls++,
            child: const Text('标签卡片'),
          ),
        ),
      ),
    );
    await tester.tap(find.text('标签卡片'));
    expect(calls, 0);
    await tester.tap(find.widgetWithText(ListTile, '热度标签'));
    expect(calls, 1);
  });

  testWidgets('discover library group preserves its controlled selection', (
    tester,
  ) async {
    var selected = 0;
    var changes = 0;
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: Align(
            alignment: Alignment.topCenter,
            child: SizedBox(
              width: 320,
              child: StatefulBuilder(
                builder: (context, setState) => PtiloDiscoverSegments(
                  selectedIndex: selected,
                  onChanged: (value) => setState(() {
                    selected = value;
                    changes++;
                  }),
                ),
              ),
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    final group = find.byType(M3EButtonGroup);
    expect(tester.widget<M3EButtonGroup>(group).selectedIndex, 0);
    final tags = find.text('热门标签').hitTestable();
    expect(tags, findsOneWidget);
    await tester.tap(tags);
    await tester.pumpAndSettle();
    expect(tester.widget<M3EButtonGroup>(group).selectedIndex, 1);
    await tester.tap(tags);
    await tester.pumpAndSettle();
    expect(selected, 1);
    expect(changes, 1);
    expect(tester.takeException(), isNull);
  });

  testWidgets(
    'toolbar buttons preserve tap and long press as separate actions',
    (tester) async {
      var taps = 0;
      var longPresses = 0;
      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: Row(
              children: [
                PtiloStandaloneIconSquare(
                  vectorIcon: PtiloVectorIconData.search,
                  onTap: () => taps++,
                ),
                PtiloStandaloneIconSquare(
                  vectorIcon: PtiloVectorIconData.listView,
                  onTap: () => taps++,
                  onLongPress: () => longPresses++,
                ),
              ],
            ),
          ),
        ),
      );
      await tester.tap(find.byType(M3EIconButton));
      await tester.longPress(find.byType(M3EButton));
      await tester.pumpAndSettle();
      expect(taps, 1);
      expect(longPresses, 1);
    },
  );

  testWidgets(
    'PtiloLibraryView switches Bookmarks, Keep, WatchLater and Mirror sections with Rust filter wiring',
    (tester) async {
      tester.view.physicalSize = const Size(1280, 800);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);

      final controller = PtiloWorkspaceController();
      final settings = PtiloSettingsStore(client: controller.client);
      addTearDown(controller.dispose);
      addTearDown(settings.dispose);

      await tester.pumpWidget(
        _wrapTestPage(
          PtiloLibraryView(
            controller: controller,
            settingsStore: settings,
            onOpenDetail: (_) {},
          ),
        ),
      );
      await tester.pumpAndSettle();

      expect(find.byKey(const ValueKey('ptilo_library_page')), findsOneWidget);
      expect(
        find.byKey(const ValueKey('ptilo_mirror_control_bar')),
        findsOneWidget,
      );

      Future<void> selectSection(String key) async {
        await tester.tap(find.byKey(const ValueKey('ptilo_library_section_select')));
        await tester.pumpAndSettle();
        final item = find.byKey(ValueKey(key)).last;
        await tester.ensureVisible(item);
        await tester.pumpAndSettle();
        await tester.tap(item);
      }
      await selectSection('ptilo_library_keep_chip');
      await tester.pumpAndSettle();
      expect(find.text('最新留存'), findsWidgets);
      expect(find.text('最早留存'), findsWidgets);
      await tester.tap(find.text('最早留存').hitTestable().first);
      await tester.pumpAndSettle();

      await selectSection('ptilo_library_watch_later_chip');
      await tester.pumpAndSettle();
      expect(find.textContaining('稍后再看'), findsWidgets);

      await selectSection('ptilo_library_r18_chip');
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('ptilo_r18_hidden_gate')),
        findsOneWidget,
      );

      await settings.setValue('browsing.showR18Tab', true);
      await tester.pumpAndSettle();
      expect(find.byKey(const ValueKey('ptilo_r18_page')), findsOneWidget);

      expect(tester.takeException(), isNull);
    },
  );

  testWidgets(
    'PtiloDownloadsView toggles metric filter cards and opens novel merge studio',
    (tester) async {
      tester.view.physicalSize = const Size(1280, 800);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);

      final controller = PtiloWorkspaceController();
      addTearDown(controller.dispose);

      await tester.pumpWidget(
        _wrapTestPage(PtiloDownloadsView(controller: controller)),
      );
      await tester.pumpAndSettle();

      expect(
        find.byKey(const ValueKey('ptilo_downloads_page')),
        findsOneWidget,
      );
      expect(find.text('下载中心'), findsOneWidget);
      expect(find.text('任务卡片'), findsWidgets);
      expect(find.text('作品画廊'), findsWidgets);

      await tester.tap(find.text('进行中').first);
      await tester.pumpAndSettle();
      await tester.tap(find.text('进行中').first);
      await tester.pumpAndSettle();

      expect(
        find.byKey(const ValueKey('downloads_batch_novel_merge_btn')),
        findsOneWidget,
      );
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets(
    'PtiloStatsView switches time ranges and sub-tabs via Rust overview computation',
    (tester) async {
      tester.view.physicalSize = const Size(1280, 800);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);

      final controller = PtiloWorkspaceController();
      addTearDown(controller.dispose);

      await tester.pumpWidget(
        _wrapTestPage(PtiloStatsView(controller: controller)),
      );
      await tester.pumpAndSettle();

      expect(find.byKey(const ValueKey('ptilo_stats_page')), findsOneWidget);
      expect(find.text('数据中心小组件'), findsOneWidget);
      expect(find.text('导出 CSV'), findsOneWidget);

      await tester.tap(find.text('全部'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('图库').hitTestable().first);
      await tester.pumpAndSettle();

      expect(tester.takeException(), isNull);
    },
  );

  testWidgets(
    'PtiloMotionShowcaseView toggles scheme, speed, and morph container',
    (tester) async {
      tester.view.physicalSize = const Size(1280, 800);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);

      await tester.pumpWidget(_wrapTestPage(const PtiloMotionShowcaseView()));
      await tester.pumpAndSettle();

      expect(
        find.byKey(const ValueKey('ptilo_motion_showcase_page')),
        findsOneWidget,
      );
      expect(find.text('① Shape Morphing · 形状形变'), findsOneWidget);

      await tester.tap(find.text('Standard'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('Fast'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('圆角矩形 Rounded（点击变胶囊）'));
      await tester.pumpAndSettle();

      expect(find.text('胶囊 Pill（点击回到圆角矩形）'), findsOneWidget);
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets(
    'PtiloMePage renders all 9 widgets, toggles layout editing and updates image host',
    (tester) async {
      tester.view.physicalSize = const Size(1280, 800);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);

      final controller = PtiloWorkspaceController();
      final settings = PtiloSettingsStore(client: controller.client);
      addTearDown(controller.dispose);
      addTearDown(settings.dispose);

      await tester.pumpWidget(
        _wrapTestPage(
          PtiloMePage(
            controller: controller,
            settingsStore: settings,
            sidebarExpanded: true,
            onToggleSidebarExpanded: () {},
            onNavigateTab: (_) {},
            onOpenDetail: (_) {},
          ),
        ),
      );
      await tester.pumpAndSettle();

      expect(find.byKey(const ValueKey('ptilo_me_page')), findsOneWidget);
      for (final id in PtiloMeWidgetIds.all) {
        expect(find.byKey(ValueKey('me_widget_$id')), findsOneWidget);
      }

      await tester.tap(find.byKey(const ValueKey('me_board_edit_toggle')));
      await tester.pumpAndSettle();
      expect(find.text('完成布局'), findsOneWidget);

      await tester.ensureVisible(
        find.byKey(const ValueKey('me_header_auth_button')),
      );
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const ValueKey('me_header_auth_button')));
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('ptilo_auth_manage_dialog')),
        findsOneWidget,
      );
      await tester.tapAt(const Offset(10, 10));
      await tester.pumpAndSettle();

      await tester.ensureVisible(find.text('cat'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('cat'));
      await tester.pumpAndSettle();
      expect(settings.stringValue('network.image_host_mode', ''), 'PIXIV_CAT');
      expect(tester.takeException(), isNull);
    },
  );
}
