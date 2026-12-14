import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_tag_meaning_sheet.dart';
import 'package:ptilo_flutter/features/library/ptilo_bookmark_organize_sheet.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_sync_settings_pane.dart';
import 'package:ptilo_flutter/features/settings/ptilo_tag_dictionary_settings_section.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';

Widget _themedHarness({
  required String packId,
  required Brightness brightness,
  required Widget child,
  Size size = const Size(1280, 900),
  bool scrollable = true,
}) {
  final pack = VenireThemeRegistry.I.resolve(packId);
  final theme = pack.buildTheme(
    brightness: brightness,
    preset: VenirePalettePreset.ptiloSage,
  );
  final body = scrollable
      ? SingleChildScrollView(padding: const EdgeInsets.all(16), child: child)
      : child;
  return TranslationProvider(
    child: MaterialApp(
      theme: theme,
      home: MediaQuery(
        data: MediaQueryData(size: size),
        child: VenireExpressiveThemeBridge(child: Scaffold(body: body)),
      ),
    ),
  );
}

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  for (final spec in [
    (
      label: 'Expressive Light Desktop',
      packId: ExpressiveThemePack.packId,
      brightness: Brightness.light,
      size: const Size(1280, 900),
      expectEnergy: false,
    ),
    (
      label: 'Expressive Dark Desktop',
      packId: ExpressiveThemePack.packId,
      brightness: Brightness.dark,
      size: const Size(1280, 900),
      expectEnergy: false,
    ),
    (
      label: 'EnergyUI Light Phone',
      packId: EnergyThemePack.packId,
      brightness: Brightness.light,
      size: const Size(390, 844),
      expectEnergy: true,
    ),
    (
      label: 'EnergyUI Dark Phone',
      packId: EnergyThemePack.packId,
      brightness: Brightness.dark,
      size: const Size(390, 844),
      expectEnergy: true,
    ),
  ]) {
    testWidgets(
      'Tag dictionary settings section works in ${spec.label} without overflow',
      (tester) async {
        await tester.binding.setSurfaceSize(spec.size);
        addTearDown(() => tester.binding.setSurfaceSize(null));

        final transport = LoopbackPtiloTransport();
        final client = PtiloCoreClient(transport: transport);
        final controller = PtiloWorkspaceController(client: client);
        final store = PtiloSettingsStore(client: client);
        await store.hydrate();
        addTearDown(() {
          controller.dispose();
          store.dispose();
        });

        await tester.pumpWidget(
          _themedHarness(
            packId: spec.packId,
            brightness: spec.brightness,
            size: spec.size,
            child: PtiloTagDictionarySettingsSection(
              controller: controller,
              settingsStore: store,
            ),
          ),
        );
        await tester.pumpAndSettle();

        expect(tester.takeException(), isNull);
        expect(
          find.byType(VenireEnergyOverlapBadge),
          spec.expectEnergy ? findsWidgets : findsNothing,
        );
        expect(
          find.byKey(const ValueKey('ptilo_dict_sync_preset_ffdkj_pixiv')),
          findsOneWidget,
        );

        // Sync preset updates revision
        final syncBtn = find.byKey(
          const ValueKey('ptilo_dict_sync_preset_ffdkj_pixiv'),
        );
        await tester.ensureVisible(syncBtn);
        await tester.tap(syncBtn);
        await tester.pumpAndSettle();

        // Opt-in toggles persist to PtiloSettingsStore
        final onlineSwitch = find.byKey(
          const ValueKey('ptilo_dict_online_lookup_switch'),
        );
        await tester.ensureVisible(onlineSwitch);
        await tester.tap(onlineSwitch);
        await tester.pumpAndSettle();
        expect(
          store.boolValue('tagDictionary.enableOnlineLookup', false),
          isTrue,
        );

        // Search lookup tab
        final searchField = find.byKey(
          const ValueKey('ptilo_dict_search_field'),
        );
        await tester.ensureVisible(searchField);
        await tester.enterText(searchField, 'miku');
        await tester.tap(find.byKey(const ValueKey('ptilo_dict_search_btn')));
        await tester.pumpAndSettle();
        expect(find.textContaining('初音未来'), findsWidgets);

        // Switch to Overrides & Aliases tab -> add override & delete
        final l10n = t.ptilo;
        final userTab = find.text(l10n.tag_dict_tab_user_layer);
        await tester.ensureVisible(userTab);
        await tester.tap(userTab);
        await tester.pumpAndSettle();

        final addOvBtn = find.byKey(
          const ValueKey('ptilo_dict_add_override_btn'),
        );
        await tester.ensureVisible(addOvBtn);
        await tester.tap(addOvBtn);
        await tester.pumpAndSettle();

        await tester.enterText(
          find.byKey(const ValueKey('ptilo_dict_override_raw_field')),
          'blue_eyes',
        );
        await tester.enterText(
          find.byKey(const ValueKey('ptilo_dict_override_display_field')),
          '碧眼定制',
        );
        await tester.tap(
          find.byKey(const ValueKey('ptilo_dict_override_save_btn')),
        );
        await tester.pumpAndSettle();
        expect(find.textContaining('碧眼定制'), findsOneWidget);

        // Switch to Archive Observed tab -> select patreon service
        final obsTab = find.text(l10n.tag_dict_tab_observed);
        await tester.ensureVisible(obsTab);
        await tester.tap(obsTab);
        await tester.pumpAndSettle();
        await tester.tap(
          find.byKey(const ValueKey('ptilo_dict_observed_svc_patreon')),
        );
        await tester.pumpAndSettle();
        expect(find.text('sketchbook'), findsOneWidget);

        // Versions & Rollback dialog
        final verBtn = find.byKey(const ValueKey('ptilo_dict_versions_btn'));
        await tester.ensureVisible(verBtn);
        await tester.tap(verBtn);
        await tester.pumpAndSettle();
        expect(find.textContaining('20261215-r1'), findsWidgets);
        final closeBtn = find.text(l10n.tag_dict_close);
        await tester.ensureVisible(closeBtn);
        await tester.tap(closeBtn);
        await tester.pumpAndSettle();
      },
    );
  }

  testWidgets(
    'PtiloSyncSettingsPane renders and persists sync_include_tag_dictionary_switch',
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
        _themedHarness(
          packId: EnergyThemePack.packId,
          brightness: Brightness.light,
          child: PtiloSyncSettingsPane(
            controller: controller,
            settingsStore: store,
          ),
          scrollable: false,
        ),
      );
      await tester.pumpAndSettle();

      final chipFinder = find.byKey(
        const ValueKey('sync_include_tag_dictionary_switch'),
      );
      final syncNode = find.byKey(
        const ValueKey('ptilo_stage_node_backup.sync'),
      );
      await tester.ensureVisible(syncNode);
      await tester.tap(syncNode);
      await tester.pumpAndSettle();
      await tester.ensureVisible(chipFinder);
      await tester.pumpAndSettle();
      final chipBefore = tester.widget<FilterChip>(chipFinder);
      expect(chipBefore.selected, isTrue);

      await tester.tap(chipFinder);
      await tester.pumpAndSettle();
      expect(
        (await client.getSyncStatus())['syncIncludeTagDictionary'],
        isFalse,
      );
    },
  );

  for (final themeSpec in [
    (
      label: 'Expressive Light',
      packId: ExpressiveThemePack.packId,
      brightness: Brightness.light,
    ),
    (
      label: 'EnergyUI Dark',
      packId: EnergyThemePack.packId,
      brightness: Brightness.dark,
    ),
  ]) {
    testWidgets(
      'showPtiloTagMeaningSheet renders 5 concepts, saves locked override, and supports opt-in online lookup under ${themeSpec.label}',
      (tester) async {
        await tester.binding.setSurfaceSize(const Size(1000, 1100));
        addTearDown(() => tester.binding.setSurfaceSize(null));

        final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
        await client.connect();

        await tester.pumpWidget(
          _themedHarness(
            packId: themeSpec.packId,
            brightness: themeSpec.brightness,
            child: Builder(
              builder: (context) => ElevatedButton(
                key: const ValueKey('open_meaning_btn'),
                onPressed: () => showPtiloTagMeaningSheet(
                  context,
                  client: client,
                  siteNamespace: 'pixiv',
                  rawTag: '初音ミク',
                ),
                child: const Text('open'),
              ),
            ),
          ),
        );

        await tester.tap(find.byKey(const ValueKey('open_meaning_btn')));
        await tester.pumpAndSettle();

        // 5 concepts + inline override
        expect(find.text('初音ミク'), findsWidgets);
        expect(find.text('miku'), findsOneWidget);
        expect(find.textContaining('Crypton Future Media'), findsOneWidget);

        await tester.enterText(
          find.byKey(const ValueKey('ptilo_tag_meaning_display_field')),
          '初音SAMA',
        );
        final saveBtn = find.byKey(
          const ValueKey('ptilo_tag_meaning_save_btn'),
        );
        await tester.ensureVisible(saveBtn);
        await tester.tap(saveBtn);
        await tester.pumpAndSettle();
        final updated = await client.lookupTag(site: 'pixiv', tag: '初音ミク');
        expect(updated?.preferredDisplay?.displayName, '初音SAMA');
        expect(updated?.preferredDisplay?.isLocked, isTrue);

        // Opt-in online lookup trigger
        final onlineBtn = find.byKey(
          const ValueKey('ptilo_tag_meaning_online_btn'),
        );
        await tester.ensureVisible(onlineBtn);
        await tester.tap(onlineBtn);
        await tester.pumpAndSettle();
        expect(tester.takeException(), isNull);
      },
    );
  }

  for (final themeSpec in [
    (
      label: 'Expressive Light',
      packId: ExpressiveThemePack.packId,
      brightness: Brightness.light,
    ),
    (
      label: 'EnergyUI Dark',
      packId: EnergyThemePack.packId,
      brightness: Brightness.dark,
    ),
  ]) {
    testWidgets(
      'showPtiloBookmarkOrganizeSheet handles local tags, Remote Tag Guard block, apply, and rollback under ${themeSpec.label}',
      (tester) async {
        await tester.binding.setSurfaceSize(const Size(1400, 1200));
        addTearDown(() => tester.binding.setSurfaceSize(null));

        final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
        await client.connect();

        await tester.pumpWidget(
          _themedHarness(
            packId: themeSpec.packId,
            brightness: themeSpec.brightness,
            child: Builder(
              builder: (context) => ElevatedButton(
                key: const ValueKey('open_org_btn'),
                onPressed: () => showPtiloBookmarkOrganizeSheet(
                  context,
                  client: client,
                  sourceId: 'pixiv',
                  workIds: const ['120001'],
                  initialWorkTitle: 'Test Artwork',
                ),
                child: const Text('organize'),
              ),
            ),
          ),
        );

        await tester.tap(find.byKey(const ValueKey('open_org_btn')));
        await tester.pumpAndSettle();

        // Tab 0: Local Tags CRUD
        expect(
          find.byKey(const ValueKey('ptilo_org_local_chip_精选')),
          findsOneWidget,
        );
        await tester.enterText(
          find.byKey(const ValueKey('ptilo_org_local_tag_field')),
          '深夜草稿',
        );
        await tester.tap(find.byKey(const ValueKey('ptilo_org_add_local_btn')));
        await tester.pumpAndSettle();
        expect(
          find.byKey(const ValueKey('ptilo_org_local_chip_深夜草稿')),
          findsOneWidget,
        );

        // Tab 1: Display-only Chinese tag triggers Remote Tag Guard banner & disables apply
        await tester.tap(find.text(t.ptilo.bookmark_org_tab_agent));
        await tester.pumpAndSettle();

        await tester.enterText(
          find.byKey(const ValueKey('ptilo_org_agent_add_field')),
          '初音未来',
        );
        await tester.tap(
          find.byKey(const ValueKey('ptilo_org_preview_plan_btn')),
        );
        await tester.pumpAndSettle();

        expect(
          find.byKey(const ValueKey('ptilo_org_guard_blocked_banner')),
          findsOneWidget,
        );
        final blockedApply = tester.widget<FilledButton>(
          find.byKey(const ValueKey('ptilo_org_apply_btn')),
        );
        expect(blockedApply.onPressed, isNull);

        // Valid raw tag clears guard -> Confirm & Apply -> Audit Rollback
        await tester.enterText(
          find.byKey(const ValueKey('ptilo_org_agent_add_field')),
          '星空背景',
        );
        await tester.tap(
          find.byKey(const ValueKey('ptilo_org_preview_plan_btn')),
        );
        await tester.pumpAndSettle();
        expect(
          find.byKey(const ValueKey('ptilo_org_guard_blocked_banner')),
          findsNothing,
        );

        final confirmBox = find.byKey(
          const ValueKey('ptilo_org_confirm_checkbox'),
        );
        await tester.ensureVisible(confirmBox);
        await tester.tap(confirmBox);
        await tester.pumpAndSettle();

        final applyBtn = find.byKey(const ValueKey('ptilo_org_apply_btn'));
        await tester.ensureVisible(applyBtn);
        await tester.tap(applyBtn);
        await tester.pumpAndSettle();
        expect(
          (await client.inspectUnifiedBookmark(
            source: 'pixiv',
            workId: '120001',
          )).remoteTags,
          contains('星空背景'),
        );

        // Tab 2: Audit Log & Rollback
        await tester.tap(find.text(t.ptilo.bookmark_org_tab_audit));
        await tester.pumpAndSettle();
        final rollbackFinder = find
            .text(t.ptilo.bookmark_org_rollback_btn)
            .first;
        await tester.ensureVisible(rollbackFinder);
        await tester.tap(rollbackFinder);
        await tester.pumpAndSettle();
        expect(
          (await client.inspectUnifiedBookmark(
            source: 'pixiv',
            workId: '120001',
          )).remoteTags,
          isNot(contains('星空背景')),
        );
      },
    );
  }
}
