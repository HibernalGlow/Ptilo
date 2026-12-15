import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_bento_sections.dart';
import 'package:ptilo_flutter/features/detail/ptilo_side_detail_settings.dart';
import 'package:ptilo_flutter/features/detail/ptilo_tag_category_badges.dart';
import 'package:ptilo_flutter/features/detail/ptilo_tag_meaning_sheet.dart';
import 'package:ptilo_flutter/features/detail/translation/i18n/detail_strings.g.dart'
    as detail;
import 'package:ptilo_flutter/features/detail/translation/ptilo_detail_translation_scope.dart';
import 'package:ptilo_flutter/features/library/ptilo_bookmark_organize_sheet.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_sync_settings_pane.dart';
import 'package:ptilo_flutter/features/settings/ptilo_tag_dictionary_dialogs.dart';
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
              client: client,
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
        // Wiki + alias mirrors are backend-driven presets and must be
        // downloadable from the same panel.
        for (final presetId in [
          'deepghs_danbooru_wiki',
          'deepghs_danbooru_alias',
        ]) {
          expect(
            find.byKey(ValueKey('ptilo_dict_sync_preset_$presetId')),
            findsOneWidget,
          );
        }

        // Sync preset updates revision
        final syncBtn = find.byKey(
          const ValueKey('ptilo_dict_sync_preset_ffdkj_pixiv'),
        );
        await tester.ensureVisible(syncBtn);
        await tester.tap(syncBtn);
        await tester.pumpAndSettle();

        // Derive cross-site mapping from the settings panel
        final crossBtn = find.byKey(
          const ValueKey('ptilo_dict_crosslink_build_btn'),
        );
        await tester.ensureVisible(crossBtn);
        await tester.tap(crossBtn);
        await tester.pumpAndSettle();
        expect(
          find.text(
            t.ptilo.tag_dict_crosslink_success(
              links: 62140,
              names: 10722,
              aliases: 2912,
              other: 48506,
            ),
          ),
          findsOneWidget,
        );
        expect(
          find.text(t.ptilo.tag_dict_crosslink_current(count: 62140)),
          findsOneWidget,
        );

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
        // Category comes from the dictionary tokens, not the raw upstream text.
        expect(
          find.byKey(const ValueKey('ptilo_tag_category_chip_character')),
          findsOneWidget,
        );
        expect(
          find.byKey(const ValueKey('ptilo_tag_category_posts_chip')),
          findsOneWidget,
        );
        // Cross-site mapping: Pixiv 初音ミク -> Danbooru hatsune_miku (character).
        expect(
          find.byKey(
            const ValueKey('ptilo_cross_site_link_danbooru_hatsune_miku'),
          ),
          findsOneWidget,
        );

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

  testWidgets(
    'detail translation settings links to tag dictionary status and management',
    (tester) async {
      await tester.binding.setSurfaceSize(const Size(1280, 1200));
      addTearDown(() => tester.binding.setSurfaceSize(null));

      final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
      final store = PtiloSettingsStore(client: client);
      await store.hydrate();
      addTearDown(store.dispose);

      final strings = detail.DetailTranslationLocale.zhCn.translations.ptilo;

      await tester.pumpWidget(
        TranslationProvider(
          child: MaterialApp(
            theme: VenireTheme.build(
              brightness: Brightness.light,
              preset: VenirePalettePreset.ptiloSage,
            ),
            home: Scaffold(
              body: PtiloDetailTranslationScope(
                workKey: 'work-1',
                texts: const ['テキスト'],
                target: 'zh-CN',
                bilingual: false,
                client: client,
                settingsStore: store,
                child: const Center(child: PtiloDetailTranslateAction()),
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      await tester.tap(
        find.byKey(const ValueKey('ptilo_detail_translation_engine')),
      );
      await tester.pumpAndSettle();
      await tester.tap(find.text(strings.settings));
      await tester.pumpAndSettle();

      expect(find.text(strings.tagDictionaryTitle), findsOneWidget);
      final manage = find.byKey(
        const ValueKey('ptilo_translation_manage_dictionary'),
      );
      expect(manage, findsOneWidget);

      // 窄屏下入口不应溢出
      await tester.binding.setSurfaceSize(const Size(390, 844));
      await tester.pumpAndSettle();
      expect(tester.takeException(), isNull);

      await tester.tap(manage);
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('ptilo_tag_dictionary_settings_section')),
        findsOneWidget,
      );
    },
  );

  testWidgets('local import dialog offers wiki and alias CSV formats', (
    tester,
  ) async {
    await tester.binding.setSurfaceSize(const Size(1000, 900));
    addTearDown(() => tester.binding.setSurfaceSize(null));

    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    await client.connect();

    await tester.pumpWidget(
      _themedHarness(
        packId: ExpressiveThemePack.packId,
        brightness: Brightness.light,
        child: Builder(
          builder: (context) => ElevatedButton(
            key: const ValueKey('open_import_btn'),
            onPressed: () => showPtiloDictImportDialog(
              context,
              client: client,
              initialSite: 'danbooru',
              initialFormat: 'danbooru_wiki_pages_csv',
            ),
            child: const Text('open'),
          ),
        ),
      ),
    );
    await tester.tap(find.byKey(const ValueKey('open_import_btn')));
    await tester.pumpAndSettle();

    // The dialog opens on the wiki CSV format and can switch to the alias CSV.
    expect(find.text('danbooru_wiki_pages_csv'), findsWidgets);
    await tester.tap(
      find.byKey(const ValueKey('ptilo_dict_import_format_field')),
    );
    await tester.pumpAndSettle();
    expect(find.text('danbooru_tag_aliases_csv'), findsWidgets);
    expect(find.text('tag_metadata_jsonl'), findsWidgets);
  });

  testWidgets(
    'tag category badges dedupe, order by priority, and render compact marks',
    (tester) async {
      expect(
        ptiloSortTagCategories([
          'general',
          'game',
          'Character',
          'anime',
          'game',
          ' ',
        ]),
        ['character', 'anime', 'game', 'general'],
      );

      await tester.pumpWidget(
        _themedHarness(
          packId: ExpressiveThemePack.packId,
          brightness: Brightness.light,
          scrollable: false,
          child: Builder(
            builder: (context) => Padding(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: const [
                  PtiloTagCategoryChips(
                    tokens: ['general', 'game', 'character'],
                    postCount: 12345,
                  ),
                  SizedBox(height: 12),
                  PtiloTagCategoryMark(
                    tokens: ['general', 'character'],
                    color: Colors.black,
                    debugKeySuffix: 'miku',
                  ),
                ],
              ),
            ),
          ),
        ),
      );

      final character = find.byKey(
        const ValueKey('ptilo_tag_category_chip_character'),
      );
      final game = find.byKey(const ValueKey('ptilo_tag_category_chip_game'));
      expect(character, findsOneWidget);
      expect(game, findsOneWidget);
      expect(
        find.byKey(const ValueKey('ptilo_tag_category_chip_general')),
        findsOneWidget,
      );
      // Priority sort puts character before game even though upstream listed it last.
      expect(
        tester.getTopLeft(character).dx,
        lessThan(tester.getTopLeft(game).dx),
      );
      expect(
        find.byKey(const ValueKey('ptilo_tag_category_mark_miku')),
        findsOneWidget,
      );
    },
  );

  testWidgets('detail tags card follows the detail grouping preference live', (
    tester,
  ) async {
    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    await client.connect();
    final store = PtiloSettingsStore(client: client);
    await store.hydrate();
    await store.setValue(kPtiloDetailTagsGroupByCategoryKey, true);
    addTearDown(store.dispose);

    // Start with the preference off, then flip it while the card is mounted:
    // this is exactly what the detail-settings switch does.
    await store.setValue(kPtiloDetailTagsGroupByCategoryKey, false);
    await tester.pumpWidget(
      _themedHarness(
        packId: ExpressiveThemePack.packId,
        brightness: Brightness.light,
        scrollable: false,
        child: PtiloDetailTranslationScope(
          workKey: 'shot',
          texts: const [],
          target: 'zh-CN',
          bilingual: false,
          client: client,
          tagCategories: const {
            '初音ミク': ['character', 'music'],
            '風景': ['general'],
          },
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: PtiloDetailTagsBentoCard(
              tags: const ['初音ミク', '風景'],
              onTapTag: (_) {},
              client: client,
              settingsStore: store,
            ),
          ),
        ),
      ),
    );
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 250));
    expect(
      find.byKey(const ValueKey('ptilo_detail_tags_group_character')),
      findsNothing,
    );

    await store.setValue(kPtiloDetailTagsGroupByCategoryKey, true);
    await tester.pump(const Duration(milliseconds: 250));
    expect(
      find.byKey(const ValueKey('ptilo_detail_tags_group_character')),
      findsOneWidget,
    );
    expect(
      find.byKey(const ValueKey('ptilo_detail_tags_group_general')),
      findsOneWidget,
    );
    // Manual toggle still wins for the current card.
    await tester.tap(
      find.byKey(const ValueKey('ptilo_detail_tags_group_pill')),
    );
    await tester.pump(const Duration(milliseconds: 250));
    expect(
      find.byKey(const ValueKey('ptilo_detail_tags_group_character')),
      findsNothing,
    );

    await tester.pumpWidget(const SizedBox.shrink());
  });

  testWidgets(
    'detail tags card groups by dictionary category and wraps labels by default',
    (tester) async {
      final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
      await client.connect();

      await tester.pumpWidget(
        _themedHarness(
          packId: ExpressiveThemePack.packId,
          brightness: Brightness.light,
          scrollable: false,
          child: PtiloDetailTranslationScope(
            workKey: 'shot',
            texts: const [],
            target: 'zh-CN',
            bilingual: false,
            client: client,
            tagTranslations: const {'初音ミク': '初音未来（VOCALOID）'},
            tagCategories: const {
              '初音ミク': ['character', 'music'],
              '風景': ['general'],
            },
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: PtiloDetailTagsBentoCard(
                tags: const ['初音ミク', '風景', '未收录标签'],
                onTapTag: (_) {},
                client: client,
              ),
            ),
          ),
        ),
      );
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 250));

      // Wrapping is the default: label text is not ellipsized to one line.
      final label = tester.widget<Text>(
        find.textContaining('初音未来（VOCALOID）').first,
      );
      expect(label.maxLines, isNull);
      expect(label.softWrap, isTrue);

      // Grouping is on by default; the section header owns the category icon.
      expect(
        find.byKey(const ValueKey('ptilo_detail_tags_group_character')),
        findsOneWidget,
      );
      expect(
        find.byKey(const ValueKey('ptilo_detail_tags_group_general')),
        findsOneWidget,
      );
      expect(
        find.byKey(const ValueKey('ptilo_detail_tags_group_uncategorized')),
        findsOneWidget,
      );
      expect(
        find.byKey(const ValueKey('ptilo_tag_category_mark_初音ミク')),
        findsNothing,
      );

      // Manual toggle still flattens the card and restores per-chip marks.
      await tester.tap(
        find.byKey(const ValueKey('ptilo_detail_tags_group_pill')),
      );
      await tester.pump(const Duration(milliseconds: 250));
      expect(
        find.byKey(const ValueKey('ptilo_detail_tags_group_character')),
        findsNothing,
      );
      expect(
        find.byKey(const ValueKey('ptilo_tag_category_mark_初音ミク')),
        findsOneWidget,
      );

      await tester.pumpWidget(const SizedBox.shrink());
    },
  );
}
