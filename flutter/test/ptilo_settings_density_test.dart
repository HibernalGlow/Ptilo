import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/settings/ptilo_performance_settings.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_panes_system.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_panes_visual.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';

void main() {
  for (final section in <PtiloSettingSection?>[
    PtiloSettingSection.reader,
    PtiloSettingSection.network,
    PtiloSettingSection.gestureCommands,
    PtiloSettingSection.download,
    PtiloSettingSection.permissions,
    PtiloSettingSection.booruSources,
    PtiloSettingSection.backup,
    null,
  ]) {
    testWidgets('${section?.name ?? 'performance'} has a responsive stage', (
      tester,
    ) async {
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.reset);
      final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
      final controller = PtiloWorkspaceController(client: client);
      final store = PtiloSettingsStore(client: client);
      addTearDown(controller.dispose);
      addTearDown(store.dispose);
      for (final width in [974.0, 400.0, 360.0]) {
        tester.view.physicalSize = Size(width, 890);
        await tester.pumpWidget(
          MaterialApp(
            theme: VenireTheme.build(
              brightness: Brightness.dark,
              preset: VenirePalettePreset.ptiloSage,
            ).copyWith(splashFactory: InkRipple.splashFactory),
            home: Scaffold(
              body: switch (section) {
                null => SingleChildScrollView(
                  child: PtiloPerformanceSettings(store: store),
                ),
                PtiloSettingSection.reader => PtiloVisualSettingsDetailPane(
                  section: section,
                  controller: controller,
                  settingsStore: store,
                  sidebarExpanded: false,
                  onToggleSidebarExpanded: () {},
                ),
                _ => PtiloSystemSettingsDetailPane(
                  section: section,
                  controller: controller,
                  settingsStore: store,
                ),
              },
            ),
          ),
        );
        await tester.pump();
        await tester.pump(const Duration(milliseconds: 450));
        expect(find.byType(VenireSettingsLivePreview), findsOneWidget);
        if (section == PtiloSettingSection.booruSources &&
            controller.inheritedExternalSources.isEmpty)
          continue;
        expect(
          find.byKey(
            ValueKey(
              width > 680
                  ? 'venire-preview-stage-grid-item'
                  : 'venire-preview-narrow-list',
            ),
          ),
          findsOneWidget,
        );
        if (width > 680 && section == PtiloSettingSection.network) {
          final chip = find.byKey(const ValueKey('network_stage_doh'));
          final original = tester.widget<FilterChip>(chip).selected;
          await tester.ensureVisible(chip);
          await tester.tap(chip);
          await tester.pumpAndSettle();
          expect(store.boolValue('network.useSecureDns', original), !original);
        }
        if (width > 680 && section == PtiloSettingSection.download) {
          final plus = find.descendant(
            of: find.byKey(const ValueKey('download_stage_concurrent')),
            matching: find.byIcon(Icons.add_rounded),
          );
          await tester.ensureVisible(plus);
          await tester.tap(plus);
          await tester.pumpAndSettle();
          expect(store.intValue('download.concurrent', 3), 4);
        }
        if (section == PtiloSettingSection.reader && width > 680) {
          Rect card(String id) => tester.getRect(
            find.byKey(ValueKey('venire-preview-grid-item-$id')),
          );
          expect(card('comic_flow').top - card('default_viewer').bottom, 8);
          final stage = tester.getRect(
            find.byKey(const ValueKey('venire-preview-stage-grid-item')),
          );
          expect(stage.height, lessThan(340));
        }
      }
      await tester.pumpWidget(const SizedBox.shrink());
      await tester.pump(const Duration(seconds: 3));
    });
  }
}
