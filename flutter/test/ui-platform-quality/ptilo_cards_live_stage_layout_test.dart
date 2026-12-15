import 'dart:io';
import 'dart:ui' as ui;

import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_cards_live_stage.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_widget_grid/venire_widget_grid.dart';

import '../ptilo_settings_live_stage_golden_helper.dart';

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

Future<Size> _pumpAndVerifyDesktop(
  WidgetTester tester, {
  required Size viewport,
  required double stageWidth,
  required double maxHeightBudget,
  required String outPngPath,
}) async {
  tester.view.physicalSize = viewport;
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
        theme: buildPtiloStageTestTheme(brightness: Brightness.dark),
        home: VenireExpressiveThemeBridge(
          child: RepaintBoundary(
            key: boundaryKey,
            child: Scaffold(
              body: SingleChildScrollView(
                padding: const EdgeInsets.all(12),
                child: Center(
                  child: SizedBox(
                    width: stageWidth,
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

  expect(tester.takeException(), isNull);
  expect(
    find.byType(VenireSwitchListTile),
    findsNothing,
    reason: '所有设置卡片必须使用 Expressive 可视化微组件，禁止堆叠 VenireSwitchListTile',
  );
  expect(
    find.byType(VenireSwitch),
    findsNothing,
    reason: '所有主开关必须融入 Expressive 视觉胶囊栏，禁止右上角堆砌传统 VenireSwitch',
  );
  expect(find.byType(VenireWidgetBoard), findsOneWidget);
  expectNoBentoCellClipping(
    tester,
    stageName: 'PtiloCardsLiveStage',
    width: stageWidth,
  );

  final stageSize = tester.getSize(find.byType(PtiloCardsLiveStage));
  debugPrint(
    'PtiloCardsLiveStage rendered size @${stageWidth.round()}dp: '
    '${stageSize.width.toStringAsFixed(1)} x ${stageSize.height.toStringAsFixed(1)}',
  );

  await _captureBoundaryPng(tester, boundaryKey, outPngPath);

  expect(
    stageSize.height,
    lessThanOrEqualTo(maxHeightBudget),
    reason:
        'PtiloCardsLiveStage 高度 ${stageSize.height.toStringAsFixed(1)}dp '
        '超出桌面首屏免滚预算 ${maxHeightBudget.toStringAsFixed(0)}dp',
  );
  return stageSize;
}

void main() {
  setUpAll(setupPtiloStageGoldenEnv);

  testWidgets('PtiloCardsLiveStage 宽屏（1200dp）Expressive 严格门禁与首屏免滚', (
    tester,
  ) async {
    debugDisableShadows = false;
    addTearDown(() => debugDisableShadows = true);
    await _pumpAndVerifyDesktop(
      tester,
      viewport: const Size(1280, 760),
      stageWidth: 1200,
      maxHeightBudget: 620,
      outPngPath: '/tmp/ptilo_cards_stage_desktop.png',
    );
  });

  testWidgets('PtiloCardsLiveStage 带侧栏桌面窗（900dp 内容区）Expressive 严格门禁与首屏免滚', (
    tester,
  ) async {
    debugDisableShadows = false;
    addTearDown(() => debugDisableShadows = true);
    await _pumpAndVerifyDesktop(
      tester,
      viewport: const Size(940, 780),
      stageWidth: 900,
      maxHeightBudget: 620,
      outPngPath: '/tmp/ptilo_cards_stage_900.png',
    );
  });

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
    expect(find.byType(VenireWidgetBoard), findsOneWidget);
  });
}
