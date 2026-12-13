import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';
import 'package:venire_window_chrome/venire_window_chrome.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

Widget _buildShellHost({
  required VenireTitleBarStyle style,
  required Size viewport,
  bool sidebarExpanded = true,
  VoidCallback? onAction,
  void Function(BuildContext)? onBuildContext,
}) {
  final bubbleController = WorkspaceBubbleController();
  return VenireWindowChromeHost(
    style: style,
    applyToWindow: false,
    child: MaterialApp(
      home: MediaQuery(
        data: MediaQueryData(size: viewport),
        child: VenireViewportScope(
          width: viewport.width,
          viewportClass: VenireViewportClass.fromWidth(viewport.width),
          inSwimlane: false,
          child: Builder(
            builder: (context) {
              onBuildContext?.call(context);
              return PtiloNavigationShell(
                activeTab: PtiloTab.settings,
                sidebarExpanded: sidebarExpanded,
                bubbleController: bubbleController,
                onTabSelect: (_) {},
                onToggleSidebarExpand: () {},
                onCustomizeNavigation: () {},
                onSelectBubble: (_) {},
                onDismissBubble: (_) {},
                body: SizedBox.expand(
                  key: const ValueKey('shell_body_probe'),
                  child: onAction == null ? null : Align(
                    alignment: Alignment.topCenter,
                    child: IconButton(
                      key: const ValueKey('shell_action_probe'),
                      onPressed: onAction,
                      icon: const GlyphIcon(AppGlyphs.refresh),
                    ),
                  ),
                ),
              );
            },
          ),
        ),
      ),
    ),
  );
}

void main() {
  testWidgets('桌面端透明标题栏保留 32pt 满宽拖拽条并让侧栏与内容整体让位', (
    tester,
  ) async {
    debugDefaultTargetPlatformOverride = TargetPlatform.macOS;
    addTearDown(() => debugDefaultTargetPlatformOverride = null);

    await tester.binding.setSurfaceSize(const Size(1280, 800));
    addTearDown(() => tester.binding.setSurfaceSize(null));

    await tester.pumpWidget(
      _buildShellHost(
        style: VenireTitleBarStyle.transparent,
        viewport: const Size(1280, 800),
      ),
    );
    await tester.pumpAndSettle();

    final spacerFinder = find.byType(VenireTrafficLightsSpacer);
    expect(spacerFinder, findsOneWidget);
    final spacerRect = tester.getRect(spacerFinder);
    expect(spacerRect.top, 0);
    expect(spacerRect.height, VenireWindowChromeMetrics.titleBarHeight);
    expect(spacerRect.width, 1280);

    final sidebarRect = tester.getRect(find.byType(VenireSidebar));
    expect(sidebarRect.top, greaterThanOrEqualTo(32));

    final bodyRect = tester.getRect(find.byKey(const ValueKey('shell_body_probe')));
    expect(bodyRect.top, spacerRect.bottom);
  });

  testWidgets('桌面端内嵌标题栏参考 FlClash：侧栏自行避让红绿灯、收起扩至 78pt、顶部可拖拽', (
    tester,
  ) async {
    debugDefaultTargetPlatformOverride = TargetPlatform.macOS;
    addTearDown(() => debugDefaultTargetPlatformOverride = null);

    await tester.binding.setSurfaceSize(const Size(1280, 800));
    addTearDown(() => tester.binding.setSurfaceSize(null));

    var taps = 0;
    await tester.pumpWidget(
      _buildShellHost(
        style: VenireTitleBarStyle.fused,
        onAction: () => taps++,
        viewport: const Size(1280, 800),
        sidebarExpanded: false,
      ),
    );
    await tester.pumpAndSettle();

    // 侧栏收起态宽度自动从 64 扩到 78（macOS 红绿灯宽度），避免图标与红绿灯重叠。
    final sidebarRect = tester.getRect(find.byType(VenireSidebar));
    expect(sidebarRect.top, 0);
    expect(sidebarRect.width, VenireWindowChromeMetrics.trafficLightsWidth);

    // 侧栏顶部有红绿灯拖拽占位条，右侧内容区顶部也有透传拖拽区。
    expect(find.byType(VenireTrafficLightsSpacer), findsOneWidget);
    expect(find.byType(VenireTitleBarDragArea), findsNWidgets(2));

    // 内嵌标题栏不额外占高，拖动区域下的按钮仍可点击。
    final bodyRect = tester.getRect(find.byKey(const ValueKey('shell_body_probe')));
    expect(bodyRect.top, 0);
    await tester.tap(find.byKey(const ValueKey('shell_action_probe')));
    expect(taps, 1);
  });

  testWidgets('桌面窄屏（移动端 UI）在透明与内嵌档位下都会自动让位并提供顶部拖拽条', (
    tester,
  ) async {
    debugDefaultTargetPlatformOverride = TargetPlatform.macOS;
    addTearDown(() => debugDefaultTargetPlatformOverride = null);

    await tester.binding.setSurfaceSize(const Size(480, 800));
    addTearDown(() => tester.binding.setSurfaceSize(null));

    for (final style in const [
      VenireTitleBarStyle.transparent,
      VenireTitleBarStyle.fused,
    ]) {
      await tester.pumpWidget(
        _buildShellHost(
          style: style,
          viewport: const Size(480, 800),
        ),
      );
      await tester.pumpAndSettle();

      final spacerFinder = find.byType(VenireTrafficLightsSpacer);
      expect(spacerFinder, findsOneWidget);
      final spacerRect = tester.getRect(spacerFinder);
      expect(spacerRect.top, 0);
      expect(spacerRect.height, VenireWindowChromeMetrics.titleBarHeight);
      expect(spacerRect.width, 480);

      final bodyRect = tester.getRect(find.byKey(const ValueKey('shell_body_probe')));
      expect(bodyRect.top, greaterThanOrEqualTo(32));
    }
  });

  testWidgets('运行时通过 VenireWindowChromeScope.setStyleOf 切换后侧栏立即让位', (
    tester,
  ) async {
    debugDefaultTargetPlatformOverride = TargetPlatform.macOS;
    addTearDown(() => debugDefaultTargetPlatformOverride = null);

    await tester.binding.setSurfaceSize(const Size(1280, 800));
    addTearDown(() => tester.binding.setSurfaceSize(null));

    BuildContext? captured;
    await tester.pumpWidget(
      _buildShellHost(
        style: VenireTitleBarStyle.native,
        viewport: const Size(1280, 800),
        onBuildContext: (ctx) => captured = ctx,
      ),
    );
    await tester.pumpAndSettle();

    expect(find.byType(VenireTrafficLightsSpacer), findsNothing);
    expect(tester.getRect(find.byType(VenireSidebar)).top, 0);

    await VenireWindowChromeScope.setStyleOf(
      captured!,
      VenireTitleBarStyle.transparent,
    );
    await tester.pumpAndSettle();

    expect(find.byType(VenireTrafficLightsSpacer), findsOneWidget);
    expect(tester.getRect(find.byType(VenireSidebar)).top, greaterThanOrEqualTo(32));
  });
}
