import 'dart:io';
import 'dart:ui' as ui;

import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_ai_translate_live_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_appearance_live_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_browse_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_cards_live_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_mute_live_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_navigation_live_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_pulse_hub_live_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_quick_review_live_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_reader_live_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_stack_review_live_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_theme_live_stage.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';

import '../ptilo_settings_live_stage_golden_helper.dart';

Future<void> _capturePng(
  WidgetTester tester,
  GlobalKey boundaryKey,
  String outPath,
) async {
  await tester.runAsync(() async {
    final file = File(outPath);
    await file.parent.create(recursive: true);
    final boundary =
        boundaryKey.currentContext!.findRenderObject()!
            as RenderRepaintBoundary;
    final image = await boundary.toImage(pixelRatio: 1.5);
    final byteData = await image.toByteData(format: ui.ImageByteFormat.png);
    if (byteData != null) {
      await file.writeAsBytes(byteData.buffer.asUint8List());
    }
    image.dispose();
  });
}

void main() {
  setUpAll(setupPtiloStageGoldenEnv);

  final stages = <({
    String name,
    Widget Function(dynamic h) builder,
    bool captureScreenshot,
  })>[
    (
      name: 'cards',
      builder: (h) => PtiloCardsLiveStage(
        controller: h.controller,
        settingsStore: h.store,
      ),
      captureScreenshot: true,
    ),
    (
      name: 'theme',
      builder: (h) => PtiloThemeLiveStage(
        settingsStore: h.store,
      ),
      captureScreenshot: true,
    ),
    (
      name: 'appearance',
      builder: (h) => PtiloAppearanceLiveStage(
        controller: h.controller,
        settingsStore: h.store,
      ),
      captureScreenshot: true,
    ),
    (
      name: 'navigation',
      builder: (h) => PtiloNavigationLiveStage(
        settingsStore: h.store,
        sidebarExpanded: true,
        onToggleSidebarExpanded: () {},
      ),
      captureScreenshot: true,
    ),
    (
      name: 'pulse_hub',
      builder: (h) => PtiloPulseHubLiveStage(
        settingsStore: h.store,
      ),
      captureScreenshot: true,
    ),
    (
      name: 'reader',
      builder: (h) => PtiloReaderLiveStage(
        settingsStore: h.store,
      ),
      captureScreenshot: true,
    ),
    (
      name: 'browse',
      builder: (h) => PtiloBrowseSandboxStage(
        settingsStore: h.store,
      ),
      captureScreenshot: true,
    ),
    (
      name: 'quick_review',
      builder: (h) => PtiloQuickReviewLiveStage(
        controller: h.controller,
        settingsStore: h.store,
      ),
      captureScreenshot: false,
    ),
    (
      name: 'stack_review',
      builder: (h) => PtiloStackReviewLiveStage(
        controller: h.controller,
        settingsStore: h.store,
      ),
      captureScreenshot: false,
    ),
    (
      name: 'ai_translate',
      builder: (h) => PtiloAiTranslateLiveStage(
        controller: h.controller,
        settingsStore: h.store,
      ),
      captureScreenshot: false,
    ),
    (
      name: 'mute',
      builder: (h) => PtiloMuteLiveStage(
        controller: h.controller,
        settingsStore: h.store,
      ),
      captureScreenshot: true,
    ),
  ];

  // 覆盖 4 列最窄边界 (760dp)、标准带侧栏桌面 (900dp)、6 列最窄边界 (1040dp) 与宽屏 (1200dp)
  const desktopWidths = <double>[760, 900, 1040, 1200];

  for (final entry in stages) {
    testWidgets(
      '${entry.name} 多宽屏断点严格门禁：零截断 / 零 VenireSwitch / 零溢出',
      (tester) async {
        debugDisableShadows = false;
        addTearDown(() => debugDisableShadows = true);
        addTearDown(tester.view.reset);

        for (final width in desktopWidths) {
          tester.view.physicalSize = Size(width + 40, 860);
          tester.view.devicePixelRatio = 1.0;

          final h = createOfflinePtiloStageHarness();
          addTearDown(h.controller.dispose);
          addTearDown(h.store.dispose);

          final boundaryKey = GlobalKey();
          final stageWidget = entry.builder(h);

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
                          child: SizedBox(width: width, child: stageWidget),
                        ),
                      ),
                    ),
                  ),
                ),
              ),
            ),
          );
          await tester.pumpAndSettle();

          expect(
            tester.takeException(),
            isNull,
            reason: '${entry.name} @${width.round()}dp 存在布局异常或溢出',
          );
          expect(
            find.byType(VenireSwitch),
            findsNothing,
            reason: '${entry.name} 禁止使用传统 VenireSwitch，必须使用 Expressive 胶囊控件',
          );
          expect(
            find.byType(VenireSwitchListTile),
            findsNothing,
            reason: '${entry.name} 禁止使用传统 VenireSwitchListTile',
          );
          expectNoBentoCellClipping(
            tester,
            stageName: entry.name,
            width: width,
          );

          if (width == 900) {
            final box = tester.getSize(find.byWidget(stageWidget));
            debugPrint(
              '[stage-expressive] ${entry.name} @900dp => '
              '${box.width.toStringAsFixed(1)} x ${box.height.toStringAsFixed(1)}',
            );
            if (entry.captureScreenshot) {
              await _capturePng(
                tester,
                boundaryKey,
                '/tmp/ptilo_stage_verify/${entry.name}_desktop.png',
              );
            }
          }
        }
      },
    );

    testWidgets(
      '${entry.name} 窄屏（360dp）零溢出且零 VenireSwitch',
      (tester) async {
        tester.view.physicalSize = const Size(392, 1100);
        tester.view.devicePixelRatio = 1.0;
        addTearDown(tester.view.reset);

        final h = createOfflinePtiloStageHarness();
        addTearDown(h.controller.dispose);
        addTearDown(h.store.dispose);

        await tester.pumpWidget(
          buildPtiloStageGoldenHost(
            width: 360,
            child: entry.builder(h),
          ),
        );
        await tester.pumpAndSettle();

        expect(
          tester.takeException(),
          isNull,
          reason: '${entry.name} 360dp 窄屏存在布局溢出',
        );
        expect(find.byType(VenireSwitch), findsNothing);
        expect(find.byType(VenireSwitchListTile), findsNothing);
      },
    );
  }
}
