import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_design_system/venire_design_system.dart';

final class _NoopDispatcher implements CapabilityDispatcher {
  @override
  Future<CapabilityResult> dispatch(CapabilityRequest request) async =>
      const CapabilityResult.ok(handledByModuleId: 'rossi');
}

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

Widget _wrapEnergyPtiloApp({
  required Size viewport,
  required Widget child,
  required Brightness brightness,
  required String keyTag,
}) {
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
  return MediaQuery(
    data: MediaQueryData(size: viewport),
    child: MaterialApp(
      key: ValueKey(keyTag),
      debugShowCheckedModeBanner: false,
      theme: themed,
      home: VenireExpressiveThemeBridge(child: child),
    ),
  );
}

Future<void> _settle(WidgetTester tester, {int frames = 10}) async {
  for (var i = 0; i < frames; i++) {
    await tester.pump(const Duration(milliseconds: 60));
  }
}

void main() {
  setUpAll(() async {
    LocaleSettings.setLocale(AppLocale.zhCn);
    await _ensureGoldenFontsLoaded();
  });

  for (final brightness in [Brightness.dark, Brightness.light]) {
    final tag = brightness == Brightness.dark ? 'dark' : 'light';
    testWidgets('Ptilo Discover & Search under EnergyUI [$tag]', (
      tester,
    ) async {
      const desktopSize = Size(1280, 860);
      tester.view.physicalSize = desktopSize;
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);

      await tester.pumpWidget(
        _wrapEnergyPtiloApp(
          viewport: desktopSize,
          brightness: brightness,
          keyTag: 'ptilo_energy_discover_search_$tag',
          child: PtiloInteractiveWorkspace(dispatcher: _NoopDispatcher()),
        ),
      );
      await _settle(tester);

      // 1. Ptilo Discover Shelf under EnergyUI
      await expectLater(
        find.byType(MaterialApp),
        matchesGoldenFile('goldens/ptilo_energy_discover_$tag.png'),
      );

      // 2. Switch to Ptilo Search Dashboard & Smart Search Bar under EnergyUI
      await tester.tap(find.text('搜索').first);
      await _settle(tester);
      await expectLater(
        find.byType(MaterialApp),
        matchesGoldenFile('goldens/ptilo_energy_search_$tag.png'),
      );
    });
  }
}
