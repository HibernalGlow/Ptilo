import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:ptilo_flutter/shell/ptilo_embedded_frame.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';

/// 门禁：Ptilo 必须能作为 Rossi 右泳道的嵌入式面板运行（ADR-0003 / ADR-0011）。
///
/// 这条链路有三段，任何一段断掉都会静默退化成占位提示：
/// 1. `PtiloModule` 实现 `VenireEmbeddedPanelModule`；
/// 2. 嵌入式形态不画原版侧栏，改用紧凑顶部标签条；
/// 3. 泳道宽度（360pt 起）下标签条不溢出。
Widget _wrap(Widget child, {required Size viewport}) {
  final theme = VenireTheme.build(
    brightness: Brightness.dark,
    preset: VenirePalettePreset.ptiloSage,
  );
  return MediaQuery(
    data: MediaQueryData(size: viewport),
    child: MaterialApp(
      debugShowCheckedModeBanner: false,
      theme: theme,
      home: Scaffold(body: child),
    ),
  );
}

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));
  test('PtiloModule 声明自己可作为嵌入式面板运行', () {
    final module = PtiloModule();
    expect(module, isA<VenireEmbeddedPanelModule>());
    expect(module.descriptor.id, 'ptilo');
  });

  testWidgets('嵌入式形态用紧凑标签条取代原版侧栏', (tester) async {
    const viewport = Size(360, 760);
    tester.view.physicalSize = viewport;
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.resetPhysicalSize);

    var selected = PtiloTab.recommend;
    await tester.pumpWidget(
      _wrap(
        StatefulBuilder(
          builder: (context, setState) => PtiloEmbeddedFrame(
            activeTab: selected,
            onTabSelect: (tab) => setState(() => selected = tab),
            body: const SizedBox.expand(),
          ),
        ),
        viewport: viewport,
      ),
    );
    await tester.pumpAndSettle();

    // 原版三形态侧栏一个都不该出现。
    expect(find.text('Fushi 侧栏'), findsNothing);

    // 标签条存在，且首屏能看到「推荐」。
    expect(find.byType(PtiloEmbeddedFrame), findsOneWidget);
    expect(find.text('推荐'), findsOneWidget);

    // 360pt 窄泳道下不允许横向溢出。
    expect(tester.takeException(), isNull);
  });

  testWidgets('嵌入式形态点标签能切换当前 Tab', (tester) async {
    const viewport = Size(420, 760);
    tester.view.physicalSize = viewport;
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.resetPhysicalSize);

    var selected = PtiloTab.recommend;
    await tester.pumpWidget(
      _wrap(
        StatefulBuilder(
          builder: (context, setState) => PtiloEmbeddedFrame(
            activeTab: selected,
            onTabSelect: (tab) => setState(() => selected = tab),
            body: const SizedBox.expand(),
          ),
        ),
        viewport: viewport,
      ),
    );
    await tester.pumpAndSettle();

    await tester.tap(find.text('搜索'));
    await tester.pumpAndSettle();
    expect(selected, PtiloTab.search);
  });
}
