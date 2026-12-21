import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_dock_customization_dialog.dart';
import 'package:ptilo_flutter/features/web_media/ptilo_browser_tab_view.dart';
import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/shell/ptilo_site_archetype.dart';
import 'package:venire_browser/venire_browser.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher_state.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

class _RecordingTransport implements PtiloCoreTransport {
  _RecordingTransport(this.kv);

  final Map<String, String> kv;

  @override
  String get transportName => 'recording';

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
    if (method == 'settings.set') {
      kv[params['key'] as String] = params['value'].toString();
      return const PtiloBridgeResponse(id: '1', ok: true, result: {'ok': true});
    }
    if (method == 'settings.export') {
      return PtiloBridgeResponse(
        id: '1',
        ok: true,
        result: {
          'data': {'json': jsonEncode(kv)},
        },
      );
    }
    return const PtiloBridgeResponse(id: '1', ok: true, result: {});
  }
}

Widget _wrapShellApp({
  required Widget child,
  Size size = const Size(1280, 840),
  bool embedded = false,
}) {
  return MediaQuery(
    data: MediaQueryData(size: size),
    child: MaterialApp(
      theme: VenireTheme.build(
        brightness: Brightness.dark,
        preset: VenirePalettePreset.ptiloSage,
      ),
      home: Localizations(
        locale: const Locale('zh', 'CN'),
        delegates: GlobalMaterialLocalizations.delegates,
        child: VenireExpressiveThemeBridge(
          child: VenireResponsiveContainer(inSwimlane: embedded, child: child),
        ),
      ),
    ),
  );
}

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  group('Ptilo 共享侧栏与双平台双分段定制集成', () {
    testWidgets('PtiloNavigationShell 以唯一 Rossi 侧栏渲染分组、气泡、快捷动作与自定义导航入口', (
      tester,
    ) async {
      final bubbles = WorkspaceBubbleController()
        ..openArtist(artistId: '11', artistName: '街子まき');
      addTearDown(bubbles.dispose);

      var expanded = true;
      var activeTab = PtiloTab.discover;
      var longPressed = false;
      String? invokedAction;

      await tester.pumpWidget(
        _wrapShellApp(
          child: StatefulBuilder(
            builder: (context, setState) => PtiloNavigationShell(
              activeTab: activeTab,
              sidebarExpanded: expanded,
              bubbleController: bubbles,
              mainEntryIds: [for (final t in PtiloTab.values) t.name],
              bottomActionIds: kDefaultPtiloDesktopActionIds,
              onTabSelect: (t) => setState(() => activeTab = t),
              onToggleSidebarExpand: () => setState(() => expanded = !expanded),
              onCustomizeNavigation: () => longPressed = true,
              onInvokeAction: (id) => invokedAction = id,
              onSelectBubble: (_) {},
              onDismissBubble: (_) {},
              body: Center(child: Text('ACTIVE:${activeTab.name}')),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      expect(find.byType(VenireSidebar), findsOneWidget);
      expect(find.byType(VenireActionGroup), findsOneWidget);
      expect(find.byType(SidebarWorkspaceBubbles), findsOneWidget);
      expect(find.text('探索'), findsOneWidget);
      expect(find.text('个人资产'), findsOneWidget);
      expect(find.text('收起'), findsOneWidget);
      expect(find.text('ACTIVE:discover'), findsOneWidget);

      // 触发底部快捷动作
      await tester.tap(
        find.byKey(
          const ValueKey(
            'venire_sidebar_action_${PtiloSidebarActionIds.quickHub}',
          ),
        ),
      );
      expect(invokedAction, PtiloSidebarActionIds.quickHub);

      // 折叠（64dp 窄栏下气泡零溢出）
      await tester.tap(find.byKey(const ValueKey('ptilo_sidebar_toggle')));
      await tester.pumpAndSettle();
      expect(tester.takeException(), isNull);
      expect(tester.getSize(find.byType(VenireSidebar)).width, 64.0);

      // 再次展开；长按切换按钮不再切换形态
      await tester.tap(find.byKey(const ValueKey('ptilo_sidebar_toggle')));
      await tester.pumpAndSettle();
      await tester.longPress(
        find.byKey(const ValueKey('ptilo_sidebar_toggle')),
      );
      await tester.pumpAndSettle();
      expect(longPressed, isFalse);

      // Rossi 底部「定制」行打开定制弹窗
      await tester.tap(find.text(t.ptilo.nav_action_customize));
      await tester.pumpAndSettle();
      expect(longPressed, isTrue);
      expect(tester.takeException(), isNull);
    });

    for (final platform in [TargetPlatform.macOS, TargetPlatform.windows]) {
      testWidgets('侧栏材质设置变更会即时更新 $platform 的共享侧栏', (tester) async {
        debugDefaultTargetPlatformOverride = platform;
        addTearDown(() => debugDefaultTargetPlatformOverride = null);
        final store = PtiloSettingsStore(
          client: PtiloCoreClient(transport: _RecordingTransport({})),
        );
        addTearDown(store.dispose);
        await store.hydrate();
        final bubbles = WorkspaceBubbleController();
        addTearDown(bubbles.dispose);

        await tester.pumpWidget(
          _wrapShellApp(
            child: PtiloNavigationShell(
              activeTab: PtiloTab.discover,
              sidebarExpanded: true,
              bubbleController: bubbles,
              settingsStore: store,
              onTabSelect: (_) {},
              onToggleSidebarExpand: () {},
              onCustomizeNavigation: () {},
              onSelectBubble: (_) {},
              onDismissBubble: (_) {},
              body: const SizedBox.expand(),
            ),
          ),
        );
        await tester.pumpAndSettle();

        final surfaceContainer = Theme.of(
          tester.element(find.byType(PtiloNavigationShell)),
        ).colorScheme.surfaceContainer;
        var windowScaffold = tester.widget<Scaffold>(find.byType(Scaffold));
        expect(windowScaffold.backgroundColor, surfaceContainer);

        var sidebar = tester.widget<VenireSidebar>(find.byType(VenireSidebar));
        expect(sidebar.materialTranslucent, isFalse);
        await store.setValues({
          'appearance.sidebarMaterial': true,
          'appearance.sidebarMaterialOpacity': 31,
        });
        await tester.pumpAndSettle();
        sidebar = tester.widget<VenireSidebar>(find.byType(VenireSidebar));
        expect(sidebar.materialTranslucent, isTrue);
        expect(sidebar.materialOpacity, 0.31);
        windowScaffold = tester.widget<Scaffold>(find.byType(Scaffold));
        expect(windowScaffold.backgroundColor, Colors.transparent);
        final themeSurface = Theme.of(
          tester.element(find.byType(PtiloNavigationShell)),
        ).colorScheme.surface;
        final rightPaneMaterial = find.byWidgetPredicate(
          (widget) =>
              widget is Material &&
              widget.color == themeSurface &&
              widget.borderRadius == BorderRadius.zero,
        );
        expect(rightPaneMaterial, findsOneWidget);
        expect(
          find.byWidgetPredicate(
            (widget) =>
                widget is Padding &&
                widget.padding == const EdgeInsets.only(right: 10, bottom: 10),
          ),
          findsNothing,
        );

        await store.setValues({'appearance.sidebarMaterial': false});
        await tester.pumpAndSettle();
        sidebar = tester.widget<VenireSidebar>(find.byType(VenireSidebar));
        expect(sidebar.materialTranslucent, isFalse);
        expect(sidebar.materialOpacity, 0.31);
        windowScaffold = tester.widget<Scaffold>(find.byType(Scaffold));
        expect(windowScaffold.backgroundColor, surfaceContainer);
        expect(
          find.byWidgetPredicate(
            (widget) =>
                widget is Material &&
                widget.color == themeSurface &&
                widget.borderRadius == BorderRadius.circular(24),
          ),
          findsOneWidget,
        );
      });
    }

    testWidgets('不支持平台即使偏好开启仍保留不透明窗口背景', (tester) async {
      debugDefaultTargetPlatformOverride = TargetPlatform.linux;
      addTearDown(() => debugDefaultTargetPlatformOverride = null);
      final store = PtiloSettingsStore(
        client: PtiloCoreClient(transport: _RecordingTransport({})),
      );
      addTearDown(store.dispose);
      await store.hydrate();
      await store.setValue('appearance.sidebarMaterial', true);
      final bubbles = WorkspaceBubbleController();
      addTearDown(bubbles.dispose);

      await tester.pumpWidget(
        _wrapShellApp(
          child: PtiloNavigationShell(
            activeTab: PtiloTab.discover,
            sidebarExpanded: true,
            bubbleController: bubbles,
            settingsStore: store,
            onTabSelect: (_) {},
            onToggleSidebarExpand: () {},
            onCustomizeNavigation: () {},
            onSelectBubble: (_) {},
            onDismissBubble: (_) {},
            body: const SizedBox.expand(),
          ),
        ),
      );
      await tester.pumpAndSettle();

      final shellContext = tester.element(find.byType(PtiloNavigationShell));
      expect(
        tester.widget<Scaffold>(find.byType(Scaffold)).backgroundColor,
        Theme.of(shellContext).colorScheme.surfaceContainer,
      );
    });

    testWidgets('embedded 平板视口走 FlClash 浮层展开并在选页后自动收起', (tester) async {
      final bubbles = WorkspaceBubbleController();
      addTearDown(bubbles.dispose);
      var activeTab = PtiloTab.discover;

      await tester.pumpWidget(
        _wrapShellApp(
          size: const Size(820, 800),
          embedded: true,
          child: StatefulBuilder(
            builder: (context, setState) => PtiloNavigationShell(
              activeTab: activeTab,
              sidebarExpanded: true,
              embedded: true,
              bubbleController: bubbles,
              onTabSelect: (t) => setState(() => activeTab = t),
              onToggleSidebarExpand: () {},
              onCustomizeNavigation: () {},
              onSelectBubble: (_) {},
              onDismissBubble: (_) {},
              body: Center(child: Text('TAB:${activeTab.name}')),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      expect(tester.getSize(find.byType(VenireSidebar)).width, 64.0);
      await tester.tap(find.byKey(const ValueKey('ptilo_sidebar_toggle')));
      await tester.pumpAndSettle();
      expect(find.text('榜单'), findsNWidgets(2));

      await tester.tap(find.text('榜单').last);
      await tester.pumpAndSettle();
      expect(find.text('TAB:ranking'), findsOneWidget);
      expect(find.text('榜单'), findsOneWidget);
    });

    testWidgets('showPtiloDockCustomizationDialog 复用共享弹窗并双向持久化桌面与移动端设置', (
      tester,
    ) async {
      final kv = <String, String>{};
      final store = PtiloSettingsStore(
        client: PtiloCoreClient(transport: _RecordingTransport(kv)),
      );
      addTearDown(store.dispose);
      await store.hydrate();

      // 未设置 desktopActionIds 返回默认两条；写入空数组 '[]' 返回空
      expect(
        resolvePtiloDesktopActionIds(store),
        kDefaultPtiloDesktopActionIds,
      );
      await store.setValue('navigation.desktopActionIds', '[]');
      expect(resolvePtiloDesktopActionIds(store), isEmpty);

      await tester.pumpWidget(
        _wrapShellApp(
          child: Builder(
            builder: (context) => Center(
              child: FilledButton(
                onPressed: () => showPtiloDockCustomizationDialog(
                  context,
                  settingsStore: store,
                ),
                child: const Text('打开定制弹窗'),
              ),
            ),
          ),
        ),
      );

      await tester.tap(find.text('打开定制弹窗'));
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('ptilo_dock_customization_dialog')),
        findsOneWidget,
      );
      expect(find.byType(VenireNavigationCustomizationDialog), findsOneWidget);
      expect(find.text('桌面侧栏'), findsOneWidget);
      expect(find.text('移动端 Dock'), findsOneWidget);
      expect(find.text('主导航区'), findsOneWidget);
      // 弹窗内容是懒加载的 CustomScrollView，主区条目较多时底部快捷区在视口外，需先滚动。
      await tester.scrollUntilVisible(
        find.text('底部快捷区'),
        200,
        scrollable: find
            .descendant(
              of: find.byType(VenireNavigationCustomizationDialog),
              matching: find.byType(Scrollable),
            )
            .first,
      );
      expect(find.text('底部快捷区'), findsOneWidget);

      // 取消不写入
      await tester.tap(find.text('取消'));
      await tester.pumpAndSettle();
      expect(kv.containsKey('navigation.dockTabOrder'), isFalse);
      expect(store.boolValue('appearance.sidebarMaterial', false), isFalse);

      // 重开后重置并保存
      await tester.tap(find.text('打开定制弹窗'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('重置默认'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('保存'));
      await tester.pumpAndSettle();

      final expectedDefaultIds = defaultPtiloPageIdsForWorkspace(null);
      expect(expectedDefaultIds, isNot(contains(PtiloTab.browser.name)));
      expect(jsonDecode(kv['navigation.dockTabOrder']!), expectedDefaultIds);
      expect(jsonDecode(kv['navigation.dockHiddenTabs']!), [
        PtiloTab.browser.name,
      ]);
      expect(
        jsonDecode(kv['navigation.desktopActionIds']!),
        kDefaultPtiloDesktopActionIds,
      );
      expect(jsonDecode(kv['navigation.mobileDockTabOrder']!), const [
        'recommend',
        'discover',
        'following',
        'me',
      ]);
      expect(jsonDecode(kv['navigation.mobileActionIds']!), isEmpty);

      final cfg = PtiloDockConfig.fromSettings(store);
      expect(cfg.mainEntryIds, expectedDefaultIds);
      expect(cfg.visibleTabs, isNot(contains(PtiloTab.browser)));
      expect(cfg.desktopActionIds, kDefaultPtiloDesktopActionIds);
      expect(cfg.mobileVisibleTabs, const [
        PtiloTab.recommend,
        PtiloTab.discover,
        PtiloTab.following,
        PtiloTab.me,
      ]);
    });

    testWidgets('侧栏系统材质开关立即写入外观设置', (tester) async {
      debugDefaultTargetPlatformOverride = TargetPlatform.macOS;
      addTearDown(() => debugDefaultTargetPlatformOverride = null);
      final kv = <String, String>{};
      final store = PtiloSettingsStore(
        client: PtiloCoreClient(transport: _RecordingTransport(kv)),
      );
      addTearDown(store.dispose);
      await store.hydrate();
      await tester.pumpWidget(
        _wrapShellApp(
          child: Builder(
            builder: (context) => Center(
              child: FilledButton(
                onPressed: () => showPtiloDockCustomizationDialog(
                  context,
                  settingsStore: store,
                ),
                child: const Text('打开定制弹窗'),
              ),
            ),
          ),
        ),
      );
      await tester.tap(find.text('打开定制弹窗'));
      await tester.pumpAndSettle();
      final toggle = find.byKey(const ValueKey('appearance/sidebarMaterial'));
      expect(toggle, findsOneWidget);
      expect(tester.widget<VenireSwitchListTile>(toggle).value, isFalse);
      await tester.tap(toggle);
      await tester.pumpAndSettle();
      expect(tester.widget<VenireSwitchListTile>(toggle).value, isTrue);
      expect(store.boolValue('appearance.sidebarMaterial', false), isTrue);
      final opacitySlider = find.byKey(
        const ValueKey('appearance/sidebarMaterialOpacity'),
      );
      expect(opacitySlider, findsOneWidget);
      expect(tester.widget<VenireSlider>(opacitySlider).value, 50);
      await tester.drag(opacitySlider, const Offset(100, 0));
      await tester.pumpAndSettle();
      final opacityPercent = store.intValue(
        'appearance.sidebarMaterialOpacity',
        50,
      );
      expect(opacityPercent, greaterThan(50));
      expect(
        tester.widget<VenireSlider>(opacitySlider).value,
        opacityPercent.toDouble(),
      );
      expect(kv['appearance.sidebarMaterialOpacity'], '$opacityPercent');
      await tester.tap(toggle);
      await tester.pumpAndSettle();
      expect(tester.widget<VenireSwitchListTile>(toggle).value, isFalse);
      expect(store.boolValue('appearance.sidebarMaterial', false), isFalse);
      expect(
        store.intValue('appearance.sidebarMaterialOpacity', 50),
        opacityPercent,
      );
    });

    testWidgets('showPtiloDockCustomizationDialog 跟随站点筛选条目、文案并按站点独立持久化', (
      tester,
    ) async {
      final kv = <String, String>{};
      final store = PtiloSettingsStore(
        client: PtiloCoreClient(transport: _RecordingTransport(kv)),
      );
      addTearDown(store.dispose);
      await store.hydrate();

      final pawchive = PtiloWorkspaceDef.defaultPresets().firstWhere(
        (w) => w.id == 'pawchive',
      );
      final pixiv = PtiloWorkspaceDef.defaultPresets().firstWhere(
        (w) => w.id == 'ptilo',
      );

      await tester.pumpWidget(
        _wrapShellApp(
          child: Builder(
            builder: (context) => Center(
              child: FilledButton(
                onPressed: () => showPtiloDockCustomizationDialog(
                  context,
                  settingsStore: store,
                  workspace: pawchive,
                ),
                child: const Text('定制 Pawchive'),
              ),
            ),
          ),
        ),
      );

      await tester.tap(find.text('定制 Pawchive'));
      await tester.pumpAndSettle();

      expect(
        find.text('Pawchive · ${t.ptilo.nav_customize_title}'),
        findsOneWidget,
      );
      expect(find.text('首页'), findsOneWidget);
      expect(find.text('关注创作者'), findsOneWidget);
      expect(find.text('搜索'), findsOneWidget);
      expect(find.text('发现'), findsNothing);
      expect(find.text('榜单'), findsNothing);
      expect(find.text('本地留存'), findsNothing);
      expect(find.text('稍后再看'), findsNothing);

      // 隐藏 Pawchive 的「关注创作者」并保存
      final followingRow = find.byKey(const ValueKey('desktop/main/following'));
      await tester.tap(
        find.descendant(
          of: followingRow,
          matching: find.byTooltip(t.ptilo.nav_customize_hide),
        ),
      );
      await tester.pumpAndSettle();
      await tester.tap(find.text('保存'));
      await tester.pumpAndSettle();

      // 只写入按站点布局键，不污染 Pixiv 全局键
      expect(kv.containsKey(kPtiloSiteDockLayoutsKey), isTrue);
      expect(kv.containsKey('navigation.dockTabOrder'), isFalse);
      expect(kv.containsKey('navigation.dockHiddenTabs'), isFalse);

      final pawchiveCfg = PtiloDockConfig.fromSettings(
        store,
        workspace: pawchive,
      );
      expect(pawchiveCfg.visibleTabs, isNot(contains(PtiloTab.following)));
      expect(pawchiveCfg.visibleTabs, contains(PtiloTab.recommend));
      expect(pawchiveCfg.visibleTabs, contains(PtiloTab.search));

      final pixivCfg = PtiloDockConfig.fromSettings(store, workspace: pixiv);
      expect(pixivCfg.visibleTabs, contains(PtiloTab.following));
      expect(pixivCfg.visibleTabs, contains(PtiloTab.discover));
    });

    testWidgets('浏览器 Tab 默认位于待添加区，并支持在 Pixiv、Pawchive、X 与 Telegram 中添加并持久化', (
      tester,
    ) async {
      final kv = <String, String>{};
      final store = PtiloSettingsStore(
        client: PtiloCoreClient(transport: _RecordingTransport(kv)),
      );
      addTearDown(store.dispose);
      await store.hydrate();

      final presets = PtiloWorkspaceDef.defaultPresets();
      final pixiv = presets.firstWhere((w) => w.id == 'ptilo');
      final pawchive = presets.firstWhere((w) => w.id == 'pawchive');
      final xSite = PtiloWorkspaceDef.fromSiteTemplate(
        kPtiloQuickSiteTemplates.firstWhere((tpl) => tpl.id == 'x'),
      );
      final telegram = PtiloWorkspaceDef.fromSiteTemplate(
        kPtiloQuickSiteTemplates.firstWhere((tpl) => tpl.id == 'telegram'),
      );

      // 默认隐藏（待添加），不出现在初始侧栏主导航区
      expect(
        resolvePtiloDesktopMainEntryIds(store, workspace: pixiv),
        isNot(contains(PtiloTab.browser.name)),
      );
      expect(
        resolvePtiloDesktopMainEntryIds(store, workspace: pawchive),
        isNot(contains(PtiloTab.browser.name)),
      );
      expect(
        resolvePtiloDesktopMainEntryIds(store, workspace: xSite),
        isNot(contains(PtiloTab.browser.name)),
      );
      expect(
        resolvePtiloDesktopMainEntryIds(store, workspace: telegram),
        isNot(contains(PtiloTab.browser.name)),
      );

      // 在 Pixiv 与 Telegram 中通过定制弹窗添加「浏览器」
      for (final workspace in [pixiv, telegram]) {
        await tester.pumpWidget(
          _wrapShellApp(
            child: Builder(
              builder: (context) => Center(
                child: FilledButton(
                  onPressed: () => showPtiloDockCustomizationDialog(
                    context,
                    settingsStore: store,
                    workspace: workspace,
                  ),
                  child: Text('定制 ${workspace.id}'),
                ),
              ),
            ),
          ),
        );

        await tester.tap(find.text('定制 ${workspace.id}'));
        await tester.pumpAndSettle();

        final browserChip = find.byKey(
          const ValueKey('desktop/available/browser'),
        );
        await tester.scrollUntilVisible(
          browserChip,
          200,
          scrollable: find
              .descendant(
                of: find.byType(CustomScrollView),
                matching: find.byType(Scrollable),
              )
              .first,
        );
        expect(browserChip, findsOneWidget);
        await tester.ensureVisible(browserChip);
        await tester.pumpAndSettle();
        await tester.tap(browserChip);
        await tester.pumpAndSettle();
        await tester.tap(find.text('保存'));
        await tester.pumpAndSettle();
      }

      expect(
        resolvePtiloDesktopMainEntryIds(store, workspace: pixiv),
        contains(PtiloTab.browser.name),
      );
      expect(
        PtiloDockConfig.fromSettings(store, workspace: pixiv).visibleTabs,
        contains(PtiloTab.browser),
      );
      expect(
        resolvePtiloDesktopMainEntryIds(store, workspace: telegram),
        contains(PtiloTab.browser.name),
      );
      // X 未添加时依然保持默认隐藏
      expect(
        resolvePtiloDesktopMainEntryIds(store, workspace: xSite),
        isNot(contains(PtiloTab.browser.name)),
      );
    });

    testWidgets('PtiloBrowserTabView 首次激活前不挂载 VenireBrowser，激活后保留实例', (
      tester,
    ) async {
      var active = false;
      var exited = false;
      late StateSetter setHostState;

      await tester.pumpWidget(
        _wrapShellApp(
          child: StatefulBuilder(
            builder: (context, setState) {
              setHostState = setState;
              return PtiloBrowserTabView(
                active: active,
                onOpenArtwork: (_) {},
                onExitBrowser: () => exited = true,
                webViewBuilder: (context, controller, tab) =>
                    const ColoredBox(color: Colors.black),
              );
            },
          ),
        ),
      );
      await tester.pumpAndSettle();
      expect(find.byType(VenireBrowser), findsNothing);

      setHostState(() => active = true);
      await tester.pumpAndSettle();
      expect(find.byType(VenireBrowser), findsOneWidget);

      // 切走后仍保留实例，不销毁重来
      setHostState(() => active = false);
      await tester.pumpAndSettle();
      expect(find.byType(VenireBrowser), findsOneWidget);
      expect(exited, isFalse);
    });
  });
}
