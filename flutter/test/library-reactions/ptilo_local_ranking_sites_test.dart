import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/discover/ptilo_local_ranking_board.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/search/ptilo_local_ranking_preset_selector.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_bar_and_controls.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_board_widgets.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_preset_edit_dialog.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_active_site_scope.dart';
import 'package:ptilo_flutter/shell/ptilo_site_strings.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';

const _pixiv = PtiloSearchPreset(
  id: 'p',
  name: 'Pixiv test',
  query: 'same',
  hideR18: false,
  collectedCount: 7,
);
const _dan = PtiloSearchPreset(
  id: 'd',
  name: 'Dan test',
  query: 'same',
  providerId: 'danbooru',
  hideR18: false,
);
Finder _key(String name) => find.byKey(ValueKey(name));
Future<void> _choose(WidgetTester tester, String menu, String site) async {
  await tester.tap(_key(menu));
  await tester.pumpAndSettle();
  final item = _key('ptilo_local_site_$site');
  await tester.ensureVisible(item);
  await tester.tap(item);
  await tester.pumpAndSettle();
}

Future<void> _mount(
  WidgetTester tester,
  Widget child, {
  double width = 360,
  Locale? locale,
}) async {
  await tester.binding.setSurfaceSize(Size(width, 890));
  addTearDown(() => tester.binding.setSurfaceSize(null));
  await tester.pumpWidget(
    TranslationProvider(
      child: MaterialApp(
        locale: locale,
        supportedLocales: const [Locale('en', 'US'), Locale('zh', 'CN')],
        localizationsDelegates: GlobalMaterialLocalizations.delegates,
        home: VenireExpressiveThemeBridge(
          child: Scaffold(
            body: PtiloActiveSiteScope(
              site: PtiloActiveSiteContext.pixivDefault,
              child: SingleChildScrollView(child: child),
            ),
          ),
        ),
      ),
    ),
  );
  await tester.pumpAndSettle();
}

final class _MixedSiteTransport implements PtiloCoreTransport {
  @override
  String get transportName => 'rust-frb-test';
  @override
  bool get isConnected => true;
  @override
  Future<void> connect() async {}
  @override
  Future<void> disconnect() async {}
  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    if (method == 'local_ranking.list') {
      final source = params['sourceId'] as String? ?? 'pixiv';
      final items = switch (source) {
        'danbooru' => [
          {
            'nativeId': '1',
            'sourceId': 'danbooru',
            'title': 'Dan equal id',
            'authorNativeId': 'a2',
            'authorName': 'DanArtist',
            'width': 900,
            'height': 1200,
            'totalBookmarks': 42,
            'tags': ['sky'],
          },
        ],
        'all_prisma' => [
          {
            'id': 1,
            'sourceId': 'pixiv',
            'title': 'Pixiv equal id',
            'authorId': 10,
            'authorName': 'PixArtist',
            'width': 900,
            'height': 1200,
            'totalBookmarks': 99,
            'totalViews': 500,
            'tags': ['sky'],
          },
          {
            'nativeId': '1',
            'sourceId': 'danbooru',
            'title': 'Dan equal id',
            'authorNativeId': 'a2',
            'authorName': 'DanArtist',
            'width': 900,
            'height': 1200,
            'totalBookmarks': 42,
            'tags': ['sky'],
          },
        ],
        _ => [
          {
            'id': 1,
            'sourceId': 'pixiv',
            'title': 'Pixiv equal id',
            'authorId': 10,
            'authorName': 'PixArtist',
            'width': 900,
            'height': 1200,
            'totalBookmarks': 99,
            'totalViews': 500,
            'tags': ['sky'],
          },
        ],
      };
      return PtiloBridgeResponse(
        id: 't',
        ok: true,
        result: {
          'data': {
            'collectedCount': items.length,
            'totalCount': items.length,
            'items': items,
          },
        },
      );
    }
    return const PtiloBridgeResponse(id: 't', ok: true, result: {'data': {}});
  }
}

void main() {
  late PtiloWorkspaceController c;
  setUp(() {
    c = PtiloWorkspaceController();
    c.searchPresets
      ..clear()
      ..addAll([_pixiv, _dan]);
    c.activeSearchPresetId = 'p';
  });
  tearDown(() => c.dispose());

  testWidgets(
    'two preset lists keep independent site scopes on a narrow screen',
    (tester) async {
      await _mount(
        tester,
        Column(
          children: [
            PtiloSearchPresetWidgetCard(
              controller: c,
              isCompact: true,
              canOverwrite: false,
              onApplyPreset: (_) {},
            ),
            PtiloLocalRankingPresetSelector(controller: c, heroPreset: _pixiv),
          ],
        ),
      );
      final pix = _key('local_ranking_preset_item_p');
      final dan = _key('local_ranking_preset_item_d');
      expect(pix, findsOneWidget);
      expect(dan, findsNothing);
      await _choose(tester, 'local_ranking_site_menu', 'danbooru');
      expect(pix, findsNothing);
      expect(dan, findsOneWidget);
      expect(_key('local_ranking_continue_last_card'), findsNothing);
      PtiloActiveSiteContext scope(Finder f) =>
          PtiloActiveSiteScope.of(tester.element(f));
      expect(scope(dan).sourceId, 'danbooru');
      expect(scope(_key('search_preset_site_scope_toggle')).isPixiv, isTrue);
      expect(
        scope(find.byType(PtiloLocalRankingPresetSelector)).isPixiv,
        isTrue,
      );
      await _choose(tester, 'local_ranking_site_menu', 'all_prisma');
      expect(scope(pix).isMultiSource, isTrue);
      expect(dan, findsOneWidget);
      expect(c.activeSearchSourceId, 'pixiv');
      expect(c.activeSearchPresetId, 'p');
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets('ranking uses the preset site and returns to the combined list', (
    tester,
  ) async {
    await _mount(
      tester,
      PtiloSearchLocalTabContent(
        controller: c,
        onGoToSearch: () {},
        onApplyPreset: (_) {},
      ),
      width: 640,
    );
    expect(find.text('1 presets'), findsOneWidget);
    await _choose(tester, 'local_ranking_site_menu', 'all_prisma');
    expect(find.text('2 presets'), findsOneWidget);
    await tester.tap(_key('local_ranking_preset_item_d'));
    await tester.pumpAndSettle();
    final actions = _key('ptilo_local_ranking_actions');
    expect(
      PtiloActiveSiteScope.of(tester.element(actions)).sourceId,
      'danbooru',
    );
    await tester.tap(actions);
    await tester.pumpAndSettle();
    await tester.tap(_key('ptilo_local_ranking_all_presets'));
    await tester.pumpAndSettle();
    expect(_key('local_ranking_preset_item_d'), findsOneWidget);
    expect(_key('local_ranking_preset_item_p'), findsOneWidget);
    expect(c.activeSearchSourceId, 'pixiv');
    expect(tester.takeException(), isNull);
  });

  testWidgets('same query updates only the chosen site and edit can rebind', (
    tester,
  ) async {
    await _mount(
      tester,
      Builder(
        builder: (context) => Column(
          children: [
            TextButton(
              onPressed: () => showSaveOrUpdatePresetDialog(
                context,
                controller: c,
                currentQuery: 'same',
              ),
              child: const Text('Open'),
            ),
            TextButton(
              onPressed: () =>
                  showPtiloSearchPresetEditDialog(context, c, _pixiv),
              child: const Text('Edit'),
            ),
          ],
        ),
      ),
      width: 400,
    );
    await tester.tap(find.text('Open'));
    await tester.pumpAndSettle();
    await _choose(tester, 'preset_save_site', 'danbooru');
    expect(find.text('Pixiv test'), findsNothing);
    await tester.enterText(_key('preset_edit_name'), 'Renamed');
    await tester.tap(_key('preset_edit_save'));
    await tester.pumpAndSettle();
    expect(c.presetsForSite('booru.danbooru').single.name, 'Renamed');
    expect(c.presetsForSite('pixiv').single.name, 'Pixiv test');
    await tester.tap(find.text('Edit'));
    await tester.pumpAndSettle();
    await _choose(tester, 'preset_edit_site', 'danbooru');
    await tester.tap(_key('preset_edit_save'));
    await tester.pumpAndSettle();
    expect(c.presetsForSite('pixiv'), isEmpty);
    expect(c.presetsForSite('danbooru'), hasLength(2));
    expect(c.searchPresets.first.collectedCount, 0);
    expect(tester.takeException(), isNull);
    expect(c.activeSearchSourceId, 'pixiv');
  });

  testWidgets(
    'create multi-tag multi-site preset from selector, quick tags, remove chip, reopen persists filters',
    (tester) async {
      c.favoriteTags.add('sky');
      await _mount(
        tester,
        ListenableBuilder(
          listenable: c,
          builder: (_, _) => PtiloLocalRankingPresetSelector(
            controller: c,
            heroPreset: c.searchPresets.first,
          ),
        ),
        width: 390,
      );
      await tester.tap(_key('preset_selector_new_btn'));
      await tester.pumpAndSettle();

      await tester.enterText(_key('preset_edit_query'), 'aurora, "night sky"');
      await tester.pumpAndSettle();
      expect(_key('preset_tag_0'), findsOneWidget);
      expect(_key('preset_tag_1'), findsOneWidget);

      await tester.tap(_key('preset_tag_0'));
      await tester.pumpAndSettle();
      expect(
        tester.widget<TextField>(_key('preset_edit_query')).controller!.text,
        '"night sky"',
      );

      final quickSky = _key('preset_quick_tag_sky');
      await tester.ensureVisible(quickSky);
      await tester.tap(quickSky);
      await tester.pumpAndSettle();
      expect(
        tester.widget<TextField>(_key('preset_edit_query')).controller!.text,
        '"night sky" sky',
      );

      final addDan = _key('preset_include_danbooru');
      await tester.ensureVisible(addDan);
      await tester.tap(addDan);
      await tester.pumpAndSettle();
      expect(_key('preset_extra_danbooru'), findsOneWidget);

      await tester.ensureVisible(_key('preset_edit_hide_ai'));
      await tester.tap(_key('preset_edit_hide_ai'));
      await tester.tap(_key('preset_edit_hide_r18'));
      await tester.pumpAndSettle();

      await tester.ensureVisible(_key('preset_edit_name'));
      await tester.enterText(_key('preset_edit_name'), 'Night mix');
      await tester.tap(_key('preset_edit_save'));
      await tester.pumpAndSettle();

      final saved = c.searchPresets.singleWhere((p) => p.name == 'Night mix');
      expect(saved.query, '"night sky" sky');
      expect(saved.providerIds, ['pixiv', 'danbooru']);
      expect(saved.hideAi, isTrue);
      expect(saved.hideR18, isTrue);

      await tester.tap(_key('preset_menu_${saved.id}'));
      await tester.pumpAndSettle();
      await tester.tap(_key('preset_edit_${saved.id}'));
      await tester.pumpAndSettle();
      expect(_key('preset_tag_0'), findsOneWidget);
      expect(_key('preset_tag_1'), findsOneWidget);
      expect(_key('preset_extra_danbooru'), findsOneWidget);
      expect(
        tester
            .widget<VenireSelectablePill>(_key('preset_edit_hide_ai'))
            .selected,
        isTrue,
      );
      expect(
        tester
            .widget<VenireSelectablePill>(_key('preset_edit_hide_r18'))
            .selected,
        isTrue,
      );
      await tester.tap(_key('preset_edit_save'));
      await tester.pumpAndSettle();

      await tester.enterText(
        _key('local_ranking_preset_filter_box'),
        'night danbooru',
      );
      await tester.pumpAndSettle();
      expect(_key('local_ranking_preset_item_${saved.id}'), findsOneWidget);
      expect(_key('local_ranking_preset_item_p'), findsNothing);

      await tester.tap(_key('preset_menu_${saved.id}'));
      await tester.pumpAndSettle();
      await tester.tap(_key('preset_delete_${saved.id}'));
      await tester.pumpAndSettle();
      expect(c.searchPresets.any((p) => p.id == saved.id), isFalse);
      expect(tester.takeException(), isNull);
    },
  );

  for (final locale in [const Locale('zh', 'CN'), const Locale('en', 'US')]) {
    testWidgets(
      'multi-site board switches sites, shows origin badges, and handles equal IDs (${locale.languageCode})',
      (tester) async {
        final live = PtiloWorkspaceController(
          client: PtiloCoreClient(transport: _MixedSiteTransport()),
        );
        addTearDown(live.dispose);
        const mixed = PtiloSearchPreset(
          id: 'mix',
          name: 'Mixed Sky',
          query: 'sky',
          providerId: 'pixiv',
          providerIds: ['pixiv', 'danbooru'],
          collectedCount: 2,
        );
        live.searchPresets
          ..clear()
          ..add(mixed);
        await live.loadLocalRankingForPreset('mix', sourceId: 'pixiv');

        await _mount(
          tester,
          ListenableBuilder(
            listenable: live,
            builder: (_, _) => PtiloLocalRankingCollectedBoard(
              controller: live,
              preset: mixed,
              onOpenDetail: (_) {},
            ),
          ),
          width: 360,
          locale: locale,
        );
        expect(live.rankingSiteFor('mix'), 'pixiv');
        expect(_key('ptilo_local_ranking_collect_btn'), findsOneWidget);
        expect(find.text('Pixiv equal id'), findsWidgets);

        await _choose(tester, 'preset_ranking_site', 'danbooru');
        expect(live.rankingSiteFor('mix'), 'danbooru');
        expect(_key('ptilo_local_ranking_collect_btn'), findsOneWidget);
        expect(find.text('Dan equal id'), findsWidgets);

        await _choose(tester, 'preset_ranking_site', 'all_prisma');
        final s = siteStrings(
          tester.element(find.byType(PtiloLocalRankingCollectedBoard)),
        );
        expect(live.rankingSiteFor('mix'), 'all_prisma');
        expect(_key('ptilo_local_ranking_collect_btn'), findsNothing);
        expect(find.textContaining(s.presetMixHint), findsOneWidget);
        expect(find.text('Danbooru'), findsWidgets);
        expect(find.text('Pixiv'), findsWidgets);

        await live.setLayoutModeFor('ranking', PtiloFeedLayoutMode.stream);
        await tester.pumpAndSettle();
        expect(_key('local_ranking_stream_pixiv_1'), findsOneWidget);
        expect(_key('local_ranking_stream_danbooru_1'), findsOneWidget);
        expect(tester.takeException(), isNull);
      },
    );
  }

  testWidgets(
    'preset composer uses reused translation system (dictionary and engine) for default name while preserving manual edits',
    (tester) async {
      final transport = _PresetTranslationTransport();
      final live = PtiloWorkspaceController(
        client: PtiloCoreClient(transport: transport),
      );
      addTearDown(live.dispose);
      live.searchPresets.clear();

      await _mount(
        tester,
        Builder(
          builder: (context) => Column(
            children: [
              TextButton(
                onPressed: () => showSaveOrUpdatePresetDialog(
                  context,
                  controller: live,
                  currentQuery: 'blue_archive',
                ),
                child: const Text('SaveDict'),
              ),
              TextButton(
                onPressed: () => showSaveOrUpdatePresetDialog(
                  context,
                  controller: live,
                  currentQuery: 'starry_sky',
                ),
                child: const Text('SaveEngine'),
              ),
            ],
          ),
        ),
        width: 400,
      );

      // 1. Dictionary translation hit -> default preset name is '蔚蓝档案'.
      await tester.tap(find.text('SaveDict'));
      await tester.pumpAndSettle();
      expect(
        tester.widget<TextField>(_key('preset_edit_name')).controller!.text,
        '蔚蓝档案',
      );
      await tester.tap(_key('preset_edit_save'));
      await tester.pumpAndSettle();
      expect(
        live.searchPresets
            .singleWhere((p) => p.query == 'blue_archive')
            .name,
        '蔚蓝档案',
      );

      // 2. Dictionary miss -> falls back to shared translation engine -> '星空'.
      await tester.tap(find.text('SaveEngine'));
      await tester.pumpAndSettle();
      expect(
        tester.widget<TextField>(_key('preset_edit_name')).controller!.text,
        '星空',
      );
      // Manual edit is preserved even if query changes afterwards.
      await tester.enterText(_key('preset_edit_name'), '我的自定义星空');
      await tester.enterText(_key('preset_edit_query'), 'blue_archive');
      await tester.pump(const Duration(milliseconds: 350));
      await tester.pumpAndSettle();
      expect(
        tester.widget<TextField>(_key('preset_edit_name')).controller!.text,
        '我的自定义星空',
      );
      await tester.tap(_key('preset_edit_save'));
      await tester.pumpAndSettle();
      expect(
        live.searchPresets.any((p) => p.name == '我的自定义星空'),
        isTrue,
      );
      expect(tester.takeException(), isNull);
    },
  );
}

final class _PresetTranslationTransport implements PtiloCoreTransport {
  @override
  String get transportName => 'rust-frb-test';
  @override
  bool get isConnected => true;
  @override
  Future<void> connect() async {}
  @override
  Future<void> disconnect() async {}

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    if (method == 'tags.translate_batch') {
      final tags = (params['tags'] as List? ?? const []).cast<String>();
      return PtiloBridgeResponse(
        id: 't',
        ok: true,
        result: {
          'data': {
            'items': [
              for (final tag in tags)
                {
                  'tag': tag,
                  'found': tag == 'blue_archive',
                  'displayName': tag == 'blue_archive' ? '蔚蓝档案' : null,
                },
            ],
          },
        },
      );
    }
    if (method == 'translation.translate') {
      final texts = (params['texts'] as List? ?? const []).cast<String>();
      return PtiloBridgeResponse(
        id: 't',
        ok: true,
        result: {
          'data': {
            'texts': [
              for (final text in texts) text == 'starry_sky' ? '星空' : null,
            ],
            'providers': [for (final _ in texts) 0],
          },
        },
      );
    }
    if (method == 'search_presets.save') {
      return PtiloBridgeResponse(
        id: 't',
        ok: true,
        result: {'data': params['preset'] ?? params},
      );
    }
    return const PtiloBridgeResponse(id: 't', ok: true, result: {'data': {}});
  }
}
