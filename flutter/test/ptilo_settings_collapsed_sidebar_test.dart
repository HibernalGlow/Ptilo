import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_view.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

Widget _settingsApp({
  required PtiloWorkspaceController controller,
  required PtiloSettingsStore store,
  PtiloSettingSection initialSection = PtiloSettingSection.cards,
  List<PtiloSettingSection> collapsedSidebarOrder =
      ptiloSettingsBentoSectionOrder,
}) {
  return TranslationProvider(
    child: MaterialApp(
      theme: VenireTheme.build(brightness: Brightness.light),
      home: Scaffold(
        body: VenireViewportScope(
          width: 1280,
          viewportClass: VenireViewportClass.expanded,
          inSwimlane: false,
          child: PtiloSettingsView(
            controller: controller,
            settingsStore: store,
            sidebarExpanded: false,
            onToggleSidebarExpanded: () {},
            initialSection: initialSection,
            collapsedSidebarOrder: collapsedSidebarOrder,
          ),
        ),
      ),
    ),
  );
}

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  testWidgets('桌面收起侧栏使用 Bento 顺序、Glyph 图标并可切换分区', (tester) async {
    tester.view.physicalSize = const Size(1280, 900);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);

    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final controller = PtiloWorkspaceController(client: client);
    final store = PtiloSettingsStore(client: client);
    addTearDown(controller.dispose);
    addTearDown(store.dispose);

    await tester.pumpWidget(_settingsApp(controller: controller, store: store));
    await tester.pumpAndSettle();

    await tester.tap(find.byKey(const ValueKey('ptilo_settings_bento_toggle')));
    await tester.pumpAndSettle();

    final sidebarFinder = find.byKey(
      const ValueKey('ptilo_settings_collapsed_rail'),
    );
    final sidebar = tester.widget<VenireSidebar>(sidebarFinder);
    expect(sidebar.expanded, isFalse);
    expect(sidebar.destinations.map((destination) => destination.id), const [
      'cards',
      'theme',
      'reader',
      'navigation',
      'appearance',
      'quickReview',
      'stackReview',
      'pulseHub',
      'gestureCommands',
      'browse',
      'aiTranslate',
      'mute',
      'network',
      'download',
      'booruSources',
      'permissions',
      'diagnostics',
      'fushiMedia',
      'backup',
      'about',
    ]);
    expect(
      sidebar.destinations.every(
        (destination) => destination.glyph != null && destination.icon == null,
      ),
      isTrue,
    );
    expect(sidebar.selectedIndex, 0);

    await tester.tap(find.byKey(const ValueKey('venire_sidebar_item_theme')));
    await tester.pumpAndSettle();

    expect(
      tester.widget<VenireSidebar>(sidebarFinder).selectedIndex,
      ptiloSettingsBentoSectionOrder.indexOf(PtiloSettingSection.theme),
    );
    expect(tester.takeException(), isNull);
  });

  testWidgets('桌面收起侧栏接受自定义顺序并追加遗漏分区', (tester) async {
    tester.view.physicalSize = const Size(1280, 900);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);

    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final controller = PtiloWorkspaceController(client: client);
    final store = PtiloSettingsStore(client: client);
    addTearDown(controller.dispose);
    addTearDown(store.dispose);

    const customOrder = [
      PtiloSettingSection.theme,
      PtiloSettingSection.cards,
      PtiloSettingSection.theme,
    ];
    final expectedOrder = [
      PtiloSettingSection.theme,
      PtiloSettingSection.cards,
      for (final section in ptiloSettingsBentoSectionOrder.skip(2)) section,
    ];

    await tester.pumpWidget(
      _settingsApp(
        controller: controller,
        store: store,
        initialSection: PtiloSettingSection.theme,
        collapsedSidebarOrder: customOrder,
      ),
    );
    await tester.pumpAndSettle();

    await tester.tap(find.byKey(const ValueKey('ptilo_settings_bento_toggle')));
    await tester.pumpAndSettle();

    final sidebarFinder = find.byKey(
      const ValueKey('ptilo_settings_collapsed_rail'),
    );
    final sidebar = tester.widget<VenireSidebar>(sidebarFinder);
    expect(
      sidebar.destinations.map((destination) => destination.id),
      expectedOrder.map((section) => section.name),
    );
    expect(sidebar.selectedIndex, 0);

    await tester.tap(find.byKey(const ValueKey('venire_sidebar_item_cards')));
    await tester.pumpAndSettle();
    expect(tester.widget<VenireSidebar>(sidebarFinder).selectedIndex, 1);
    expect(tester.takeException(), isNull);
  });

  testWidgets('设置侧栏拖动排序可保存、重新载入并重置为 Bento 顺序', (tester) async {
    tester.view.physicalSize = const Size(1280, 900);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);

    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final controller = PtiloWorkspaceController(client: client);
    final store = PtiloSettingsStore(client: client);
    addTearDown(controller.dispose);
    addTearDown(store.dispose);
    await store.hydrate();
    await store.setValue('settings.bentoCollapsed', true);

    await tester.pumpWidget(_settingsApp(controller: controller, store: store));
    await tester.pumpAndSettle();
    await tester.tap(find.byTooltip(t.ptilo.settings_sidebar_order_title));
    await tester.pumpAndSettle();

    final dialog = find.byKey(
      const ValueKey('ptilo_settings_sidebar_order_dialog'),
    );
    expect(dialog, findsOneWidget);
    final firstRow = find.byKey(const ValueKey('desktop/main/cards'));
    final secondRow = find.byKey(const ValueKey('desktop/main/theme'));
    final handle = find.descendant(
      of: firstRow,
      matching: find.byType(ReorderableDragStartListener),
    );
    final distance = tester.getSize(secondRow).height * 1.5;
    await tester.drag(handle, Offset(0, distance));
    await tester.pumpAndSettle();
    await tester.tap(find.text(t.ptilo.nav_customize_save));
    await tester.pumpAndSettle();
    expect(dialog, findsNothing);

    final saved = jsonDecode(
      (await client.getSetting('settings.sidebarOrder'))!,
    );
    expect((saved as List).take(2), ['theme', 'cards']);
    final reloadedStore = PtiloSettingsStore(client: client);
    addTearDown(reloadedStore.dispose);
    await reloadedStore.hydrate();
    await tester.pumpWidget(const SizedBox.shrink());
    await tester.pumpWidget(
      _settingsApp(controller: controller, store: reloadedStore),
    );
    await tester.pumpAndSettle();
    final sidebarFinder = find.byKey(
      const ValueKey('ptilo_settings_collapsed_rail'),
    );
    final sidebar = tester.widget<VenireSidebar>(sidebarFinder);
    expect(sidebar.destinations.take(2).map((item) => item.id), [
      'theme',
      'cards',
    ]);
    expect(sidebar.selectedIndex, 1);

    await tester.tap(find.byTooltip(t.ptilo.settings_sidebar_order_title));
    await tester.pumpAndSettle();
    await tester.tap(find.text(t.ptilo.nav_customize_reset));
    await tester.pumpAndSettle();
    await tester.tap(find.text(t.ptilo.nav_customize_save));
    await tester.pumpAndSettle();
    expect(
      tester
          .widget<VenireSidebar>(sidebarFinder)
          .destinations
          .map((item) => item.id),
      ptiloSettingsBentoSectionOrder.map((section) => section.name),
    );
    expect(tester.takeException(), isNull);
  });

  testWidgets('已存顺序忽略未知项和重复项并为旧数据补齐新增分区', (tester) async {
    tester.view.physicalSize = const Size(1280, 900);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final controller = PtiloWorkspaceController(client: client);
    final store = PtiloSettingsStore(client: client);
    addTearDown(controller.dispose);
    addTearDown(store.dispose);
    await store.hydrate();
    await store.setValues({
      'settings.bentoCollapsed': true,
      'settings.sidebarOrder': ['theme', 'unknown', 'cards', 'theme'],
    });
    await tester.pumpWidget(_settingsApp(controller: controller, store: store));
    await tester.pumpAndSettle();
    final sidebar = tester.widget<VenireSidebar>(
      find.byKey(const ValueKey('ptilo_settings_collapsed_rail')),
    );
    expect(sidebar.destinations.take(3).map((item) => item.id), [
      'theme',
      'cards',
      'reader',
    ]);
    expect(sidebar.destinations.length, PtiloSettingSection.values.length);
    expect(tester.takeException(), isNull);
  });
}
