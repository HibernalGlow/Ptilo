import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_ai_translate_live_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_tag_dictionary_settings_section.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';

Widget _harness({required Widget child, required Size size}) {
  final pack = VenireThemeRegistry.I.resolve(ExpressiveThemePack.packId);
  final theme = pack.buildTheme(
    brightness: Brightness.light,
    preset: VenirePalettePreset.ptiloSage,
  );
  return TranslationProvider(
    child: MaterialApp(
      theme: theme,
      home: MediaQuery(
        data: MediaQueryData(size: size),
        child: VenireExpressiveThemeBridge(
          child: Scaffold(
            body: SingleChildScrollView(
              padding: const EdgeInsets.all(16),
              child: child,
            ),
          ),
        ),
      ),
    ),
  );
}

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  for (final size in const [Size(1200, 900), Size(390, 844)]) {
    testWidgets(
      'PtiloAiTranslateLiveStage connects offline_models & tag_dictionary at ${size.width.toInt()}x${size.height.toInt()}',
      (tester) async {
        await tester.binding.setSurfaceSize(size);
        addTearDown(() => tester.binding.setSurfaceSize(null));

        final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
        final controller = PtiloWorkspaceController(client: client);
        final store = PtiloSettingsStore(client: client);
        await store.hydrate();
        addTearDown(() {
          controller.dispose();
          store.dispose();
        });

        await tester.pumpWidget(
          _harness(
            size: size,
            child: PtiloAiTranslateLiveStage(
              controller: controller,
              settingsStore: store,
            ),
          ),
        );
        await tester.pumpAndSettle();

        expect(tester.takeException(), isNull);
        expect(find.byType(VenireSwitchListTile), findsNothing);
        expect(find.byType(VenireSwitch), findsNothing);
        expect(
          find.byKey(const ValueKey('settings_open_ai_compare_preview')),
          findsOneWidget,
        );
        expect(
          find.byKey(const ValueKey('ptilo_dict_stage_check_updates_btn')),
          findsOneWidget,
        );
        expect(
          find.byKey(const ValueKey('ptilo_dict_stage_open_workbench_btn')),
          findsOneWidget,
        );

        final checkBtn = find.byKey(
          const ValueKey('ptilo_dict_stage_check_updates_btn'),
        );
        await tester.ensureVisible(checkBtn);
        await tester.tap(checkBtn);
        await tester.pumpAndSettle();
        expect(find.textContaining('有 1 项更新'), findsOneWidget);

        final openBtn = find.byKey(
          const ValueKey('ptilo_dict_stage_open_workbench_btn'),
        );
        await tester.ensureVisible(openBtn);
        await tester.tap(openBtn);
        await tester.pumpAndSettle();
        expect(
          find.byKey(const ValueKey('ptilo_tag_dictionary_settings_section')),
          findsOneWidget,
        );
        // Allow the update toast to dismiss before the test tears down.
        await tester.pump(const Duration(seconds: 3));
        await tester.pumpAndSettle();
        expect(tester.takeException(), isNull);
      },
    );
  }

  testWidgets(
    'PtiloTagDictionarySettingsSection shows downloaded badges, upstream update check, and sync progress',
    (tester) async {
      await tester.binding.setSurfaceSize(const Size(900, 1100));
      addTearDown(() => tester.binding.setSurfaceSize(null));

      final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
      final store = PtiloSettingsStore(client: client);
      await store.hydrate();
      addTearDown(store.dispose);

      await tester.pumpWidget(
        _harness(
          size: const Size(900, 1100),
          child: PtiloTagDictionarySettingsSection(
            client: client,
            settingsStore: store,
          ),
        ),
      );
      await tester.pumpAndSettle();

      expect(find.byType(VenireSwitchListTile), findsNothing);
      expect(find.byType(VenireSwitch), findsNothing);
      expect(
        find.byKey(const ValueKey('ptilo_dict_status_badge_ffdkj_pixiv')),
        findsOneWidget,
      );
      expect(
        find.byKey(
          const ValueKey('ptilo_dict_status_badge_deepghs_danbooru_wiki'),
        ),
        findsOneWidget,
      );

      final checkBtn = find.byKey(
        const ValueKey('ptilo_dict_check_updates_btn'),
      );
      await tester.ensureVisible(checkBtn);
      await tester.tap(checkBtn);
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('ptilo_dict_update_all_btn')),
        findsOneWidget,
      );
      expect(find.textContaining('有上游更新'), findsWidgets);

      final syncBtn = find.byKey(
        const ValueKey('ptilo_dict_sync_preset_ffdkj_pixiv'),
      );
      await tester.ensureVisible(syncBtn);
      await tester.tap(syncBtn);
      await tester.pumpAndSettle();
      expect(find.textContaining('已下载 · 最新'), findsWidgets);

      final progress = await client.dictionarySyncProgress(
        preset: 'ffdkj_pixiv',
      );
      expect(progress, isNotEmpty);
      expect(progress.first.phase, 'completed');
      expect(progress.first.progress, 1.0);
    },
  );
}
