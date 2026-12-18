import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/search/ptilo_local_ranking_preset_selector.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_bar_and_controls.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_board_widgets.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_preset_edit_dialog.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_active_site_scope.dart';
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
}) async {
  await tester.binding.setSurfaceSize(Size(width, 890));
  addTearDown(() => tester.binding.setSurfaceSize(null));
  await tester.pumpWidget(
    TranslationProvider(
      child: MaterialApp(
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
    expect(find.text('1 个'), findsOneWidget);
    await _choose(tester, 'local_ranking_site_menu', 'all_prisma');
    expect(find.text('2 个'), findsOneWidget);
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
    await tester.enterText(find.byType(TextField), 'Renamed');
    await tester.tap(find.text('更新预设'));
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
    expect(c.activeSearchSourceId, 'pixiv');
    expect(tester.takeException(), isNull);
  });
}
