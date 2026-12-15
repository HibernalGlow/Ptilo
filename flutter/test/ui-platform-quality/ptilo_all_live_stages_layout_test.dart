import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_ai_translate_live_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_appearance_live_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_browse_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_mute_live_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_navigation_live_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_pulse_hub_live_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_quick_review_live_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_reader_live_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_stack_review_live_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_theme_live_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_widget_grid/venire_widget_grid.dart';

import '../ptilo_settings_live_stage_golden_helper.dart';

typedef _StageHarness = ({
  PtiloSettingsStore store,
  PtiloWorkspaceController controller,
});
typedef _StageBuilder = Widget Function(_StageHarness h);

final _stages = <({String name, _StageBuilder build})>[
  (
    name: 'PtiloThemeLiveStage',
    build: (h) => PtiloThemeLiveStage(settingsStore: h.store),
  ),
  (
    name: 'PtiloAppearanceLiveStage',
    build: (h) => PtiloAppearanceLiveStage(
      controller: h.controller,
      settingsStore: h.store,
    ),
  ),
  (
    name: 'PtiloNavigationLiveStage',
    build: (h) => PtiloNavigationLiveStage(
      settingsStore: h.store,
      sidebarExpanded: false,
      onToggleSidebarExpanded: () {},
    ),
  ),
  (
    name: 'PtiloQuickReviewLiveStage',
    build: (h) => PtiloQuickReviewLiveStage(
      controller: h.controller,
      settingsStore: h.store,
    ),
  ),
  (
    name: 'PtiloStackReviewLiveStage',
    build: (h) => PtiloStackReviewLiveStage(
      controller: h.controller,
      settingsStore: h.store,
    ),
  ),
  (
    name: 'PtiloPulseHubLiveStage',
    build: (h) => PtiloPulseHubLiveStage(settingsStore: h.store),
  ),
  (
    name: 'PtiloReaderLiveStage',
    build: (h) => PtiloReaderLiveStage(settingsStore: h.store),
  ),
  (
    name: 'PtiloBrowseSandboxStage',
    build: (h) => PtiloBrowseSandboxStage(settingsStore: h.store),
  ),
  (
    name: 'PtiloMuteLiveStage',
    build: (h) => PtiloMuteLiveStage(
      controller: h.controller,
      settingsStore: h.store,
    ),
  ),
  (
    name: 'PtiloAiTranslateLiveStage',
    build: (h) => PtiloAiTranslateLiveStage(
      controller: h.controller,
      settingsStore: h.store,
    ),
  ),
];

Future<void> _verifyStage(
  WidgetTester tester, {
  required String name,
  required _StageBuilder build,
  required Size viewport,
  required double width,
}) async {
  tester.view.physicalSize = viewport;
  tester.view.devicePixelRatio = 1.0;
  addTearDown(tester.view.reset);

  final h = createOfflinePtiloStageHarness();
  addTearDown(h.controller.dispose);
  addTearDown(h.store.dispose);

  await tester.pumpWidget(
    TranslationProvider(
      child: MaterialApp(
        debugShowCheckedModeBanner: false,
        theme: VenireTheme.build(brightness: Brightness.dark)
            .copyWith(splashFactory: InkRipple.splashFactory),
        home: VenireExpressiveThemeBridge(
          child: Scaffold(
            body: SingleChildScrollView(
              padding: const EdgeInsets.all(12),
              child: Center(
                child: SizedBox(width: width, child: build(h)),
              ),
            ),
          ),
        ),
      ),
    ),
  );
  await tester.pumpAndSettle();

  expect(tester.takeException(), isNull, reason: '$name @${width.round()}dp 抛出异常');
  expect(
    find.byType(VenireSwitchListTile),
    findsNothing,
    reason: '$name 禁止使用 VenireSwitchListTile',
  );
  expect(
    find.byType(VenireSwitch),
    findsNothing,
    reason: '$name 禁止堆砌传统 VenireSwitch',
  );
  expect(
    find.byType(VenireWidgetBoard),
    findsOneWidget,
    reason: '$name 必须通过 VenireWidgetBoard 打包排布',
  );
}

void main() {
  setUpAll(setupPtiloStageGoldenEnv);

  for (final stage in _stages) {
    testWidgets('${stage.name} 1200dp 桌面宽屏符合设置 UI 规范门禁', (tester) async {
      await _verifyStage(
        tester,
        name: stage.name,
        build: stage.build,
        viewport: const Size(1280, 900),
        width: 1200,
      );
    });

    testWidgets('${stage.name} 360dp 移动端窄屏无溢出且符合规范门禁', (tester) async {
      await _verifyStage(
        tester,
        name: stage.name,
        build: stage.build,
        viewport: const Size(392, 1000),
        width: 360,
      );
    });
  }
}
