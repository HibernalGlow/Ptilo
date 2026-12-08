import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_view.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

const _goldenFontFamily = 'VenireGoldenCJK';
bool _fontsLoaded = false;

Future<void> _ensureGoldenFontsLoaded() async {
  if (_fontsLoaded) return;
  _fontsLoaded = true;

  final cjkFile = File('/System/Library/Fonts/Hiragino Sans GB.ttc');
  if (cjkFile.existsSync()) {
    final loader = FontLoader(_goldenFontFamily);
    final bytes = await cjkFile.readAsBytes();
    loader.addFont(Future.value(ByteData.sublistView(bytes)));
    await loader.load();
  }

  final iconsFile = File(
    '/Users/glow/.local/share/mise/installs/flutter/3.50.0/bin/cache/artifacts/material_fonts/MaterialIcons-Regular.otf',
  );
  if (iconsFile.existsSync()) {
    final iconLoader = FontLoader('MaterialIcons');
    final bytes = await iconsFile.readAsBytes();
    iconLoader.addFont(Future.value(ByteData.sublistView(bytes)));
    await iconLoader.load();
  }
}

void main() {
  setUpAll(() async {
    LocaleSettings.setLocale(AppLocale.zhCn);
    await _ensureGoldenFontsLoaded();
  });

  for (final brightness in [Brightness.dark, Brightness.light]) {
    final tag = brightness == Brightness.dark ? 'dark' : 'light';
    testWidgets('Ptilo under EnergyUI Theme [$tag]', (tester) async {
      const size = Size(1280, 860);
      tester.view.physicalSize = size;
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.reset);

      final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
      final controller = PtiloWorkspaceController(client: client);
      final store = PtiloSettingsStore(client: client);
      await store.setValue('appearance.activeThemePresetId', 'energy');
      addTearDown(() {
        controller.dispose();
        store.dispose();
      });

      final baseTheme = VenireTheme.build(
        brightness: brightness,
        preset: VenirePalettePreset.energy,
      );
      final themed = baseTheme.copyWith(
        splashFactory: InkRipple.splashFactory,
        textTheme: baseTheme.textTheme.apply(fontFamily: _goldenFontFamily),
        primaryTextTheme: baseTheme.primaryTextTheme.apply(
          fontFamily: _goldenFontFamily,
        ),
      );

      await tester.pumpWidget(
        MediaQuery(
          data: const MediaQueryData(size: size),
          child: MaterialApp(
            key: ValueKey('ptilo_energy_$tag'),
            debugShowCheckedModeBanner: false,
            theme: themed,
            home: VenireViewportScope(
              width: size.width,
              viewportClass: VenireViewportClass.expanded,
              inSwimlane: false,
              child: PtiloSettingsView(
                controller: controller,
                settingsStore: store,
                sidebarExpanded: true,
                onToggleSidebarExpanded: () {},
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      // 1. Settings Bento Home under EnergyUI (capture dark)
      if (brightness == Brightness.dark) {
        await expectLater(
          find.byType(MaterialApp),
          matchesGoldenFile('goldens/ptilo_energy_bento_dark.png'),
        );
      }

      // 2. Tap into「主题与色彩」pane to inspect EnergyUI preset & Live Preview
      final themeTile = find.byKey(const ValueKey('bento_tile_theme'));
      expect(themeTile, findsOneWidget);
      await tester.ensureVisible(themeTile);
      await tester.pumpAndSettle();
      await tester.tap(themeTile);
      await tester.pumpAndSettle();

      await expectLater(
        find.byType(MaterialApp),
        matchesGoldenFile('goldens/ptilo_energy_theme_$tag.png'),
      );
    });
  }
}
