import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/core/ptilo_theme_sync.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_view.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_design_system/energy.dart';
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

final class _SettingsHostModule implements VenireUiModule {
  _SettingsHostModule({
    required this.controller,
    required this.settingsStore,
  });

  final PtiloWorkspaceController controller;
  final PtiloSettingsStore settingsStore;

  @override
  ModuleDescriptor get descriptor => const ModuleDescriptor(
    id: 'ptilo',
    displayName: 'Ptilo',
    summary: 'E2E Theme Switch Host',
    capabilities: {},
  );

  @override
  IconData get icon => Icons.photo_library_outlined;

  @override
  Future<void> initialize(CapabilityDispatcher dispatcher) async {}

  @override
  Future<CapabilityResult> handleCapability(CapabilityRequest request) async =>
      const CapabilityResult.unhandled('noop');

  @override
  Future<void> dispose() async {}

  @override
  Widget buildWorkspace(BuildContext context, CapabilityDispatcher dispatcher) {
    final baseTheme = Theme.of(context);
    final fontThemed = baseTheme.copyWith(
      splashFactory: InkRipple.splashFactory,
      textTheme: baseTheme.textTheme.apply(fontFamily: _goldenFontFamily),
      primaryTextTheme: baseTheme.primaryTextTheme.apply(
        fontFamily: _goldenFontFamily,
      ),
    );
    return Theme(
      data: fontThemed,
      child: VenireViewportScope(
        width: MediaQuery.sizeOf(context).width,
        viewportClass: VenireViewportClass.expanded,
        inSwimlane: false,
        child: PtiloSettingsView(
          controller: controller,
          settingsStore: settingsStore,
          sidebarExpanded: true,
          onToggleSidebarExpanded: () {},
          initialSection: PtiloSettingSection.theme,
        ),
      ),
    );
  }
}

Future<void> _settle(WidgetTester tester, {int frames = 12}) async {
  for (var i = 0; i < frames; i++) {
    await tester.pump(const Duration(milliseconds: 60));
  }
}

void main() {
  setUpAll(() async {
    LocaleSettings.setLocale(AppLocale.zhCn);
    await _ensureGoldenFontsLoaded();
  });

  testWidgets(
    'Real VenireApp E2E: Expressive <-> EnergyUI live switch + built-in Playground',
    (tester) async {
      const size = Size(1280, 900);
      tester.view.physicalSize = size;
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.reset);

      final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
      final controller = PtiloWorkspaceController(client: client);
      final settingsStore = PtiloSettingsStore(client: client);
      addTearDown(() {
        controller.dispose();
        settingsStore.dispose();
      });

      final module = _SettingsHostModule(
        controller: controller,
        settingsStore: settingsStore,
      );

      await tester.pumpWidget(
        MediaQuery(
          data: const MediaQueryData(size: size),
          child: VenireApp(
            title: 'Venire E2E',
            modules: [module],
            preferredEntryModuleId: 'ptilo',
            initialPreset: VenirePalettePreset.ptiloSage,
            initialThemePackId: ExpressiveThemePack.packId,
            initialThemeMode: ThemeMode.dark,
            initialMotionTier: VenireMotionTier.reduced,
            enablePlatformMenuBar: false,
            onPresetChanged: settingsStore.persistShellPreset,
            onThemePackIdChanged: settingsStore.persistShellThemePackId,
            onThemeModeChanged: settingsStore.persistShellThemeMode,
            onAmoledBlackChanged: settingsStore.persistShellAmoledBlack,
            onMotionTierChanged: settingsStore.persistShellMotionTier,
          ),
        ),
      );
      await _settle(tester);

      // Step 1: Verify real default Material 3 Expressive is active & untouched
      BuildContext settingsCtx = tester.element(find.byType(PtiloSettingsView));
      final shell = VenireShellScope.of(settingsCtx);
      expect(shell.themePackId, ExpressiveThemePack.packId);
      expect(Theme.of(settingsCtx).extension<VenireEnergyTheme>(), isNull);
      expect(settingsCtx.venireTokens.styleId, 'material_3_expressive');

      await expectLater(
        find.byType(VenireApp),
        matchesGoldenFile('goldens/ptilo_e2e_01_expressive_settings.png'),
      );

      // Step 2: Tap「Venire EnergyUI」in Settings -> verify live switch + persistence
      final energyBtn = find.byKey(
        const ValueKey('theme_style_engine_venire_energy'),
      );
      expect(energyBtn, findsOneWidget);
      await tester.tap(energyBtn);
      await _settle(tester);

      settingsCtx = tester.element(find.byType(PtiloSettingsView));
      expect(shell.themePackId, EnergyThemePack.packId);
      expect(
        settingsStore.stringValue('appearance.themePackId', ''),
        EnergyThemePack.packId,
      );
      expect(Theme.of(settingsCtx).extension<VenireEnergyTheme>(), isNotNull);
      expect(settingsCtx.venireTokens.styleId, 'venire_energy');

      await expectLater(
        find.byType(VenireApp),
        matchesGoldenFile('goldens/ptilo_e2e_02_energy_settings.png'),
      );

      // Step 3: Tap「打开内置 EnergyUI 光学实验台 (Playground)」
      final openPlaygroundBtn = find.byKey(
        const ValueKey('ptilo_settings_open_energy_playground'),
      );
      await tester.ensureVisible(openPlaygroundBtn);
      await _settle(tester, frames: 4);
      await tester.tap(openPlaygroundBtn);
      await _settle(tester);

      expect(find.byType(VenireEnergyPlaygroundView), findsOneWidget);
      expect(find.byType(VenireEnergyThinkingMorph), findsWidgets);
      expect(find.byType(VenireEnergyVoiceBeacon), findsOneWidget);
      expect(find.byType(VenireEnergyRegionScan), findsOneWidget);

      await expectLater(
        find.byType(VenireApp),
        matchesGoldenFile('goldens/ptilo_e2e_03_builtin_playground.png'),
      );

      // Step 4: Switch style BACK to Expressive + toggle Light Mode directly inside Playground
      await tester.tap(
        find.byKey(const ValueKey('energy_playground_toggle_style')),
      );
      await _settle(tester);
      expect(shell.themePackId, ExpressiveThemePack.packId);
      expect(
        settingsStore.stringValue('appearance.themePackId', ''),
        ExpressiveThemePack.packId,
      );

      await tester.tap(
        find.byKey(const ValueKey('energy_playground_toggle_brightness')),
      );
      await _settle(tester);
      expect(shell.isDarkMode, isFalse);

      // Step 5: Pop back to Settings and confirm real Expressive + Light is active
      Navigator.of(
        tester.element(find.byType(VenireEnergyPlaygroundView)),
      ).pop();
      await _settle(tester);
      expect(find.byType(PtiloSettingsView), findsOneWidget);
      settingsCtx = tester.element(find.byType(PtiloSettingsView));
      expect(Theme.of(settingsCtx).extension<VenireEnergyTheme>(), isNull);
      expect(Theme.of(settingsCtx).brightness, Brightness.light);
    },
  );
}
