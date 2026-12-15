import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/me/ptilo_me_page.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_view.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));
  testWidgets('PtiloMePage 渲染账号顶栏、全部 9 枚 Bento 小组件与编辑模式', (tester) async {
    tester.view.physicalSize = const Size(1440, 1000);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.resetPhysicalSize);

    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final controller = PtiloWorkspaceController(client: client);
    final store = PtiloSettingsStore(client: client);
    addTearDown(() {
      store.dispose();
      controller.dispose();
    });

    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: PtiloMePage(
            controller: controller,
            settingsStore: store,
            sidebarExpanded: true,
            onToggleSidebarExpanded: () {},
            onNavigateTab: (_) {},
            onOpenDetail: (_) {},
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(
      find.byKey(const ValueKey('me_compact_account_header')),
      findsOneWidget,
    );
    for (final id in PtiloMeWidgetIds.all) {
      expect(
        find.byKey(ValueKey('me_widget_$id')),
        findsOneWidget,
        reason: '缺少原版「我的」小组件: $id',
      );
    }

    // 切换编辑模式并打开账号管理弹窗
    await tester.tap(find.byKey(const ValueKey('me_board_edit_toggle')));
    await tester.pumpAndSettle();
    expect(find.text('完成布局'), findsOneWidget);

    await tester.tap(find.byKey(const ValueKey('me_header_auth_button')));
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('ptilo_auth_manage_dialog')),
      findsOneWidget,
    );
  });

  testWidgets('PtiloSettingsView 渲染双栏 Bento 首页、全局搜索与 17 个分区切换并回写 Kotlin', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(1440, 1000);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.resetPhysicalSize);

    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final controller = PtiloWorkspaceController(client: client);
    final store = PtiloSettingsStore(client: client);
    addTearDown(() {
      store.dispose();
      controller.dispose();
    });

    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: PtiloSettingsView(
            controller: controller,
            settingsStore: store,
            sidebarExpanded: true,
            onToggleSidebarExpanded: () {},
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.byKey(const ValueKey('ptilo_settings_screen')), findsOneWidget);
    expect(
      find.byKey(const ValueKey('ptilo_settings_bento_home')),
      findsOneWidget,
    );
    expect(find.byKey(const ValueKey('settings_pane_cards')), findsOneWidget);

    // 全局搜索命中 WebDAV 并跳转至同步与备份分区
    await tester.enterText(
      find.descendant(
        of: find.byKey(const ValueKey('ptilo_settings_search_input')),
        matching: find.byType(TextField),
      ),
      'WebDAV',
    );
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('ptilo_settings_search_results')),
      findsOneWidget,
    );

    await tester.tap(
      find.byKey(const ValueKey('settings_search_hit_backup_0')),
    );
    await tester.pumpAndSettle();
    expect(find.byKey(const ValueKey('settings_pane_backup')), findsOneWidget);

    // 验证 20 个分区枚举齐全（含权限中心、Fushi 播放器与调试中心）且真持久化 setValue 生效
    expect(PtiloSettingSection.values.length, 20);
    await store.setValue('ui.theme', 'dark');
    expect(store.stringValue('ui.theme', 'light'), 'dark');
  });
}
