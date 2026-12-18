import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/shell/ptilo_page_badge.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_host.dart';
import 'package:venire_design_system/venire_design_system.dart';

void main() {
  setUpAll(() async {
    await LocaleSettings.setLocale(AppLocale.zhCn);
    final root = Platform.environment['FLUTTER_ROOT'];
    for (final (family, path) in [
      ('VenireGoldenCJK', '/System/Library/Fonts/Hiragino Sans GB.ttc'),
      ('MaterialIcons', '$root/bin/cache/artifacts/material_fonts/MaterialIcons-Regular.otf'),
    ]) {
      final file = File(path);
      if (!file.existsSync()) continue;
      final loader = FontLoader(family);
      loader.addFont(file.readAsBytes().then(ByteData.sublistView));
      await loader.load();
    }
  });

  for (final preset in [VenirePalettePreset.energy, VenirePalettePreset.ptiloSage]) {
    final energy = preset == VenirePalettePreset.energy;
    final name = energy ? 'energy' : 'expressive';
    testWidgets('All page titles use distinct $name badges in light and dark', (tester) async {
      tester.view.physicalSize = const Size(800, 700);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);
      const capture = ValueKey('titles');
      Widget panel(Brightness brightness) {
        final theme = VenireTheme.build(brightness: brightness, preset: preset);
        return Theme(
          data: theme,
          child: VenireExpressiveThemeBridge(
            child: Material(
              color: theme.colorScheme.surface,
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  for (final tab in PtiloTab.values)
                    SizedBox(
                      height: 44,
                      width: 168,
                      child: Row(
                        children: [
                          const SizedBox(width: 18),
                          PtiloPageBadge(tab.name),
                          const SizedBox(width: 8),
                          Text(tab.labelT, style: theme.textTheme.titleMedium?.copyWith(
                            fontFamily: 'VenireGoldenCJK',
                            fontWeight: FontWeight.w800,
                          )),
                        ],
                      ),
                    ),
                ],
              ),
            ),
          ),
        );
      }
      await tester.pumpWidget(MaterialApp(home: Center(child: RepaintBoundary(
        key: capture,
        child: Row(mainAxisSize: MainAxisSize.min, children: [
          panel(Brightness.light),
          panel(Brightness.dark),
        ]),
      ))));
      await tester.pumpAndSettle();
      final badges = tester.widgetList<VenirePageBadge>(find.byType(VenirePageBadge));
      final tabs = PtiloTab.values;
      expect(badges.map((badge) => badge.family), [
        for (var i = 0; i < 2; i++) ...tabs.map((tab) => tab.energyFamily),
      ]);
      expect(badges.map((b) => b.icon).toSet(), hasLength(tabs.length));
      expect(badges.map((b) => b.shape).toSet(), hasLength(tabs.length));
      expect(find.byType(PtiloBrandLogo), findsNothing);
      expect(find.byType(VenireEnergyOverlapBadge), findsNWidgets(energy ? tabs.length * 2 : 0));
      expect(find.byType(M3EShapeContainer), findsNWidgets(energy ? 0 : tabs.length * 4));
      await expectLater(find.byKey(capture), matchesGoldenFile('goldens/page_badges/$name.png'));
    });
  }

  testWidgets('Mobile top bar prioritizes back and keeps one page badge', (tester) async {
    tester.view.physicalSize = const Size(360, 800);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    var backed = false;
    Future<void> show(String pageId, {bool back = false, bool secondRow = false}) async {
      await tester.pumpWidget(MaterialApp(
        theme: VenireTheme.build(brightness: Brightness.light, preset: VenirePalettePreset.energy),
        home: Scaffold(body: PtiloTopBarPageHost<void>(
          pageId: pageId,
          settingsStore: null,
          showBrandBar: true,
          desktopLeading: secondRow ? PtiloPageBadge(pageId) : null,
          showBackButton: back,
          onBack: () => backed = true,
        )),
      ));
      await tester.pumpAndSettle();
    }
    for (final id in [PtiloTopBarPageIds.search, PtiloTopBarPageIds.me, PtiloTopBarPageIds.archiveHome, PtiloTopBarPageIds.booruHome, PtiloTopBarPageIds.archiveFollowing]) {
      await show(id);
      expect(find.byType(VenirePageBadge), findsOneWidget);
    }
    await show(PtiloTopBarPageIds.discover, secondRow: true);
    expect(find.byType(VenirePageBadge), findsOneWidget);
    await show(PtiloTopBarPageIds.search, back: true);
    await tester.tap(find.byKey(const ValueKey('ptilo_top_bar_back_button')));
    expect(backed, isTrue);
    await show('unknown');
    expect(find.byType(PtiloBrandLogo), findsOneWidget);
  });
}
