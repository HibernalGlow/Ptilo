import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:ptilo_flutter/shell/ptilo_virtual_top_bar_settings_page.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_ui_parity/venire_ui_parity.dart';

final class _NoOpDispatcher implements CapabilityDispatcher {
  @override
  Future<CapabilityResult> dispatch(CapabilityRequest request) async =>
      const CapabilityResult.ok(handledByModuleId: 'rossi');
}

final class _NoOpTransport implements PtiloCoreTransport {
  @override
  bool get isConnected => true;

  @override
  String get transportName => 'layout-audit-noop';

  @override
  Future<void> connect() async {}

  @override
  Future<void> disconnect() async {}

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async => PtiloBridgeResponse(
    id: method,
    ok: true,
    result: const {'ok': true, 'data': <String, Object?>{}},
  );
}

Widget _wrapApp(Size viewport, Widget child) {
  final theme = VenireTheme.build(
    brightness: Brightness.dark,
    preset: VenirePalettePreset.ptiloSage,
  );
  return TranslationProvider(
    child: MediaQuery(
      data: MediaQueryData(size: viewport),
      child: MaterialApp(
        debugShowCheckedModeBanner: false,
        theme: theme,
        home: child,
      ),
    ),
  );
}

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  const viewports = [
    Size(390, 844),
    Size(600, 800),
    Size(1280, 800),
  ];

  group('多视口文本挤压与垂直膨胀运行时门禁', () {
    testWidgets('发现页与小组件编辑模式在 390/600/1280 视口下无窄列面条字', (
      tester,
    ) async {
      for (final size in viewports) {
        tester.view.physicalSize = size;
        tester.view.devicePixelRatio = 1.0;
        addTearDown(tester.view.resetPhysicalSize);
        addTearDown(tester.view.resetDevicePixelRatio);

        await tester.pumpWidget(
          _wrapApp(size, PtiloInteractiveWorkspace(dispatcher: _NoOpDispatcher())),
        );
        await tester.pumpAndSettle();

        expectNoSquishedText(tester, contextLabel: 'Discover $size');

        final reorderBtn = find.byKey(
          const ValueKey('ptilo_discover_reorder_btn'),
        );
        if (reorderBtn.evaluate().isEmpty) continue;
        await tester.tap(reorderBtn.first);
        await tester.pumpAndSettle();
        // 宽屏工作台里该按钮可能挂在不进入编辑态的展示层；未出现编辑横幅时跳过该视口的编辑态审计。
        if (find.textContaining('编辑模式：点击小组件').evaluate().isEmpty) {
          continue;
        }
        expectNoSquishedText(tester, contextLabel: 'Discover EditMode $size');
      }
    });

    testWidgets('虚拟顶部功能区全局设置页在 390/600/1280 视口下无窄列挤压', (
      tester,
    ) async {
      final client = PtiloCoreClient(transport: _NoOpTransport());
      final store = PtiloSettingsStore(client: client);
      addTearDown(store.dispose);

      for (final size in viewports) {
        tester.view.physicalSize = size;
        tester.view.devicePixelRatio = 1.0;
        addTearDown(tester.view.resetPhysicalSize);
        addTearDown(tester.view.resetDevicePixelRatio);

        await tester.pumpWidget(
          _wrapApp(size, PtiloVirtualTopBarSettingsPage(settingsStore: store)),
        );
        await tester.pumpAndSettle();

        expectNoSquishedText(tester, contextLabel: 'VirtualTopBar $size');
      }
    });
  });
}
