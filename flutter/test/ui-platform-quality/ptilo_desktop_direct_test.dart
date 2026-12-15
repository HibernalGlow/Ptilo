import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/settings/ptilo_network_settings_pane.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';

void main() {
  testWidgets('desktop direct and proxy bypass settings persist independently', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(1280, 800);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final controller = PtiloWorkspaceController(client: client);
    final store = PtiloSettingsStore(client: client);
    addTearDown(controller.dispose);
    addTearDown(store.dispose);
    await tester.pumpWidget(
      MaterialApp(
        theme: VenireTheme.build(
          brightness: Brightness.light,
          preset: VenirePalettePreset.ptiloSage,
        ),
        home: Scaffold(
          body: ListenableBuilder(
            listenable: store,
            builder: (context, _) => PtiloNetworkSettingsPane(
              controller: controller,
              settingsStore: store,
              onBack: () {},
              onOpenBooruSources: () {},
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    final node = find.byKey(const ValueKey('ptilo_stage_node_network.doh'));
    final heading = find.descendant(of: node, matching: find.byType(ListTile));
    await tester.ensureVisible(heading);
    await tester.tap(heading);
    await tester.pumpAndSettle();

    Future<void> toggle(String id) async {
      final tile = find.byKey(ValueKey(id));
      await tester.ensureVisible(tile);
      await tester.pumpAndSettle();
      await tester.tap(tile);
      await tester.pumpAndSettle();
    }

    for (final enabled in ['false', 'true']) {
      await toggle('net_direct_connect');
      expect(await client.getSetting('network.directConnect'), enabled);
      await toggle('net_bypass_system_proxy');
      expect(await client.getSetting('network.bypassSystemProxy'), enabled);
      expect(await client.getSetting('network.directConnect'), enabled);
    }
  });
}
