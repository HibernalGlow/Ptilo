import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_sync_settings_pane.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  testWidgets(
    'PtiloSyncSettingsPane 默认启用 syncIncludeEmojiReactions 并通过 sync.config.save 持久化开关状态',
    (tester) async {
      await tester.binding.setSurfaceSize(const Size(1280, 900));
      addTearDown(() => tester.binding.setSurfaceSize(null));

      final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
      final controller = PtiloWorkspaceController(client: client);
      final store = PtiloSettingsStore(client: client);
      addTearDown(() {
        controller.dispose();
        store.dispose();
      });

      await tester.pumpWidget(
        TranslationProvider(
          child: MaterialApp(
            theme: VenireTheme.build(
              brightness: Brightness.light,
              preset: VenirePalettePreset.ptiloSage,
            ),
            home: VenireExpressiveThemeBridge(
              child: Scaffold(
                body: PtiloSyncSettingsPane(
                  controller: controller,
                  settingsStore: store,
                ),
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      final syncNode = find.byKey(
        const ValueKey('ptilo_stage_node_backup.sync'),
      );
      await tester.ensureVisible(syncNode);
      await tester.tap(syncNode);
      await tester.pumpAndSettle();

      final chipFinder = find.byKey(
        const ValueKey('sync_include_emoji_reactions_switch'),
      );
      await tester.ensureVisible(chipFinder);
      await tester.pumpAndSettle();

      final chipBefore = tester.widget<FilterChip>(chipFinder);
      expect(chipBefore.selected, isTrue);
      expect(
        (await client.getSyncStatus())['syncIncludeEmojiReactions'],
        isTrue,
      );

      // Toggle off -> persists false.
      await tester.tap(chipFinder);
      await tester.pumpAndSettle();
      expect(tester.widget<FilterChip>(chipFinder).selected, isFalse);
      expect(
        (await client.getSyncStatus())['syncIncludeEmojiReactions'],
        isFalse,
      );

      // Toggle back on -> persists true.
      await tester.tap(chipFinder);
      await tester.pumpAndSettle();
      expect(tester.widget<FilterChip>(chipFinder).selected, isTrue);
      expect(
        (await client.getSyncStatus())['syncIncludeEmojiReactions'],
        isTrue,
      );
    },
  );
}
