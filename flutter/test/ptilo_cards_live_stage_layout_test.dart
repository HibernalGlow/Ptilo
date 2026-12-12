import 'dart:io';
import 'dart:ui' as ui;

import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_cards_live_stage.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_widget_grid/venire_widget_grid.dart';

import 'ptilo_settings_live_stage_golden_helper.dart';

Future<void> _captureBoundaryPng(
  WidgetTester tester,
  GlobalKey boundaryKey,
  String outPath,
) async {
  await tester.runAsync(() async {
    final boundary =
        boundaryKey.currentContext!.findRenderObject()!
            as RenderRepaintBoundary;
    final image = await boundary.toImage(pixelRatio: 1.5);
    final byteData = await image.toByteData(format: ui.ImageByteFormat.png);
    if (byteData != null) {
      await File(outPath).writeAsBytes(byteData.buffer.asUint8List());
    }
    image.dispose();
  });
}

void main() {
  setUpAll(setupPtiloStageGoldenEnv);

  testWidgets(
    'PtiloCardsLiveStage Expressive 严格门禁：零 VenireSwitchListTile、共享 Grid、桌面首屏免滚',
    (tester) async {
      debugDisableShadows = false;
      addTearDown(() => debugDisableShadows = true);

      tester.view.physicalSize = const Size(1280, 820);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.reset);

      final h = createOfflinePtiloStageHarness();
      addTearDown(h.controller.dispose);
      addTearDown(h.store.dispose);

      final boundaryKey = GlobalKey();

      await tester.pumpWidget(
        TranslationProvider(
          child: MaterialApp(
            debugShowCheckedModeBanner: false,
            theme: VenireTheme.build(
              brightness: Brightness.dark,
            ).copyWith(splashFactory: InkRipple.splashFactory),
            home: VenireExpressiveThemeBridge(
              child: Scaffold(
                body: RepaintBoundary(
                  key: boundaryKey,
                  child: SingleChildScrollView(
                    padding: const EdgeInsets.all(12),
                    child: Center(
                      child: SizedBox(
                        width: 1200,
                        child: PtiloCardsLiveStage(
                          controller: h.controller,
                          settingsStore: h.store,
                        ),
                      ),
                    ),
                  ),
                ),
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      // 1) 无任何渲染异常或溢出
      expect(tester.takeException(), isNull);

      // 2) 严格禁止堆叠传统开关列表
      expect(
        find.byType(VenireSwitchListTile),
        findsNothing,
        reason: '所有设置卡片必须使用 Expressive 可视化微组件，禁止堆叠 VenireSwitchListTile',
      );

      // 3) 必须复用 venire_widget_grid 共享二维网格
      expect(find.byType(Grid), findsOneWidget);

      // 4) 记录并截图，用于视觉与高度预算审核
      final stageSize = tester.getSize(find.byType(PtiloCardsLiveStage));
      debugPrint(
        'PtiloCardsLiveStage rendered size @1200dp: '
        '${stageSize.width.toStringAsFixed(1)} x ${stageSize.height.toStringAsFixed(1)}',
      );

      await _captureBoundaryPng(
        tester,
        boundaryKey,
        '/tmp/ptilo_cards_stage_desktop.png',
      );

      // 5) 桌面首屏免滚预算（1280x820 减去标题栏与边距，目标 <= 740dp）
      expect(
        stageSize.height,
        lessThanOrEqualTo(740),
        reason:
            'PtiloCardsLiveStage 高度 ${stageSize.height.toStringAsFixed(1)}dp '
            '超出桌面首屏免滚预算 740dp',
      );
    },
  );

  testWidgets('PtiloCardsLiveStage 360dp 窄屏无溢出且零 VenireSwitchListTile', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(392, 1000);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.reset);

    final h = createOfflinePtiloStageHarness();
    addTearDown(h.controller.dispose);
    addTearDown(h.store.dispose);

    await tester.pumpWidget(
      buildPtiloStageGoldenHost(
        width: 360,
        child: PtiloCardsLiveStage(
          controller: h.controller,
          settingsStore: h.store,
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(tester.takeException(), isNull);
    expect(find.byType(VenireSwitchListTile), findsNothing);
    expect(find.byType(Grid), findsOneWidget);
  });
}
