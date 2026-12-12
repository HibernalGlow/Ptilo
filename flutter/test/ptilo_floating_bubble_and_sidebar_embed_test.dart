import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

Widget _wrap(Widget child, {Size size = const Size(1180, 820)}) {
  return TranslationProvider(
    child: MediaQuery(
      data: MediaQueryData(size: size),
      child: MaterialApp(
        theme: VenireTheme.build(brightness: Brightness.light),
        home: VenireResponsiveContainer(child: child),
      ),
    ),
  );
}

void main() {
  test('悬浮态打开另一位画师或切换气泡时，保持悬浮态不被顶成全屏', () {
    final c = PtiloWorkspaceController();
    addTearDown(c.dispose);

    // 1. 先打开画师 A 并切换为悬浮态
    c.openArtistBubble(
      'artist:mojo',
      'mojo',
      initialWindowMode: WorkspaceWindowMode.floating,
    );
    expect(c.bubbles.windowMode, WorkspaceWindowMode.floating);
    expect(c.bubbles.selectedWorkspaceId, 'artist:mojo');

    // 2. 在悬浮态下直接打开另一位画师 B（未显式传 initialWindowMode）
    c.openArtistBubble('artist:beta', 'beta');
    expect(c.bubbles.selectedWorkspaceId, 'artist:beta');
    expect(c.bubbles.windowMode, WorkspaceWindowMode.floating);

    // 3. 在悬浮态下切回已有全屏偏好的旧画师气泡，也应保持悬浮态
    c.bubbles.selectWorkspace('artist:ptilopsis');
    expect(c.bubbles.selectedWorkspaceId, 'artist:ptilopsis');
    expect(c.bubbles.windowMode, WorkspaceWindowMode.floating);

    // 4. 从悬浮态收起回主信息流后，再打开新画师 C，延续悬浮态
    c.bubbles.collapseToFeed();
    expect(c.bubbles.windowMode, WorkspaceWindowMode.collapsed);
    c.openArtistBubble('artist:gamma', 'gamma');
    expect(c.bubbles.selectedWorkspaceId, 'artist:gamma');
    expect(c.bubbles.windowMode, WorkspaceWindowMode.floating);

    // 5. 主动切换为全屏后再打开画师 D，保持全屏态
    c.bubbles.setWindowMode(WorkspaceWindowMode.fullscreen);
    c.openArtistBubble('artist:delta', 'delta');
    expect(c.bubbles.windowMode, WorkspaceWindowMode.fullscreen);
  });

  testWidgets('悬浮气泡条嵌入左侧栏时：侧栏展示全部气泡与窗口操作，悬浮舞台不重复渲染竖条', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(1180, 820);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(() {
      tester.view.resetPhysicalSize();
      tester.view.resetDevicePixelRatio();
    });

    final bubbles = WorkspaceBubbleController();
    addTearDown(bubbles.dispose);
    for (var i = 1; i <= 6; i++) {
      bubbles.openArtist(
        artistId: '$i',
        artistName: '画师$i',
        initialWindowMode: WorkspaceWindowMode.floating,
      );
    }

    await tester.pumpWidget(
      _wrap(
        PtiloNavigationShell(
          activeTab: PtiloTab.discover,
          sidebarExpanded: false,
          embedBubblesInSidebar: true,
          bubbleController: bubbles,
          onTabSelect: (_) {},
          onToggleSidebarExpand: () {},
          onCustomizeNavigation: () {},
          onSelectBubble: bubbles.selectWorkspace,
          onDismissBubble: bubbles.dismissWorkspace,
          body: WorkspaceFloatingStage(
            controller: bubbles,
            isPhone: false,
            stageStyle: FloatingStageStyle.sidebar,
            child: const Center(child: Text('Bubble Content')),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    // 左侧栏渲染嵌入气泡条与四个窗口操作按钮，悬浮舞台内部不再重复渲染竖排气泡条
    expect(
      find.byKey(const ValueKey('sidebar_embedded_bubble_strip')),
      findsOneWidget,
    );
    expect(
      find.byKey(const ValueKey('workspace_floating_bubble_strip')),
      findsNothing,
    );
    expect(
      find.byKey(const ValueKey('workspace_floating_window')),
      findsOneWidget,
    );
    expect(find.byKey(const ValueKey('sidebar_strip_add_feed')), findsOneWidget);
    expect(
      find.byKey(const ValueKey('sidebar_strip_toggle_floating')),
      findsOneWidget,
    );
    expect(
      find.byKey(const ValueKey('sidebar_strip_collapse')),
      findsOneWidget,
    );
    expect(find.byKey(const ValueKey('sidebar_strip_close')), findsOneWidget);

    // 点击侧栏中的切换全屏按钮，应切换窗口模式为 fullscreen
    await tester.tap(
      find.byKey(const ValueKey('sidebar_strip_toggle_floating')),
    );
    await tester.pumpAndSettle();
    expect(bubbles.windowMode, WorkspaceWindowMode.fullscreen);
  });

  testWidgets(
    'expanded sidebar switches top nav to 2-row compact grid when autoCompactNav is enabled and vertical space is tight',
    (tester) async {
      tester.view.physicalSize = const Size(1280, 760);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(() {
        tester.view.resetPhysicalSize();
        tester.view.resetDevicePixelRatio();
      });

      final bubbles = WorkspaceBubbleController();
      addTearDown(bubbles.dispose);
      for (var i = 1; i <= 10; i++) {
        bubbles.openArtist(
          artistId: '$i',
          artistName: '画师 $i',
          initialWindowMode: WorkspaceWindowMode.floating,
        );
      }

      var autoCompact = false;
      var activeTab = PtiloTab.discover;
      await tester.pumpWidget(
        _wrap(
          StatefulBuilder(
            builder: (context, setState) {
              return PtiloNavigationShell(
                activeTab: activeTab,
                sidebarExpanded: true,
                bubbleController: bubbles,
                embedBubblesInSidebar: true,
                autoCompactNav: autoCompact,
                onToggleAutoCompactNav: () =>
                    setState(() => autoCompact = !autoCompact),
                onTabSelect: (tab) => setState(() => activeTab = tab),
                onToggleSidebarExpand: () {},
                onCustomizeNavigation: () {},
                onSelectBubble: bubbles.selectWorkspace,
                onDismissBubble: bubbles.dismissWorkspace,
                body: const SizedBox.expand(),
              );
            },
          ),
        ),
      );
      await tester.pumpAndSettle();

      // 默认关闭：顶部导航保持竖排，不渲染紧凑横排网格
      expect(
        find.byKey(const ValueKey('venire_sidebar_compact_grid')),
        findsNothing,
      );
      expect(
        find.byKey(const ValueKey('sidebar_toggle_auto_compact_nav')),
        findsOneWidget,
      );

      // 点击气泡区标题栏快捷开关开启自动横排压缩
      await tester.tap(
        find.byKey(const ValueKey('sidebar_toggle_auto_compact_nav')),
      );
      await tester.pumpAndSettle();

      expect(
        find.byKey(const ValueKey('venire_sidebar_compact_grid')),
        findsOneWidget,
      );

      // 压缩为横排 2 排网格后，导航项仍可点击切换
      await tester.tap(
        find.byKey(const ValueKey('venire_sidebar_item_search')),
      );
      await tester.pumpAndSettle();
      expect(activeTab, PtiloTab.search);
    },
  );
}
