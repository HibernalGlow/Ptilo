import 'dart:async';
import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_panes_visual.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/core/ptilo_theme_sync.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_contracts/venire_contracts.dart';

import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

void main() {
  test('a delayed first write cannot overwrite a newer appearance', () async {
    final transport = _SettingsTransport();
    final firstWrite = transport.pauseNextWrite = Completer<void>();
    final client = PtiloCoreClient(transport: transport);
    final settings = PtiloSettingsStore(client: client);
    addTearDown(settings.dispose);

    final first = settings.updateAppearance(
      preset: VenirePalettePreset.sakuraClay,
    );
    final last = settings.updateAppearance(preset: VenirePalettePreset.system);
    await Future<void>.delayed(Duration.zero);
    expect(transport.writes, [
      ('appearance.activeThemePresetId', 'sakuraClay'),
    ]);
    firstWrite.complete();
    expect(await first, isTrue);
    expect(await last, isTrue);
    expect(
      (await loadSavedPtiloAppearance(client: client)).preset,
      VenirePalettePreset.system,
    );
  });

  test('a stale hydrate snapshot does not replace an in-flight edit', () async {
    final transport = _SettingsTransport();
    transport.kv['appearance.activeThemePresetId'] = 'lavender';
    final settings = PtiloSettingsStore(
      client: PtiloCoreClient(transport: transport),
    );
    addTearDown(settings.dispose);
    final releaseExport = transport.pauseNextExport = Completer<void>();
    final hydrate = settings.hydrate();
    await transport.exportStarted.future;
    final releaseWrite = transport.pauseNextWrite = Completer<void>();
    final write = settings.updateAppearance(
      preset: VenirePalettePreset.sakuraClay,
    );
    releaseExport.complete();
    await hydrate;
    expect(
      settings.stringValue('appearance.activeThemePresetId', ''),
      'sakuraClay',
    );
    releaseWrite.complete();
    expect(await write, isTrue);
  });

  test(
    'Room uses its latest extension snapshot when KV rejects appearance keys',
    () async {
      final transport = _SettingsTransport(room: true);
      final client = PtiloCoreClient(transport: transport);
      final settings = PtiloSettingsStore(client: client);
      addTearDown(settings.dispose);
      expect(
        await settings.updateAppearance(
          preset: VenirePalettePreset.sakuraClay,
          mode: ThemeMode.system,
          amoledBlack: true,
        ),
        isTrue,
      );
      expect(transport.imports, 1);
      expect(transport.extensions['novelFontSize'], 19);
      expect(await loadSavedPtiloAppearance(client: client), (
        preset: VenirePalettePreset.sakuraClay,
        themeMode: ThemeMode.system,
        amoledBlack: true,
        themePackId: ExpressiveThemePack.packId,
        useDynamicColor: true,
        motionTier: VenireMotionTier.rich,
        refreshStyle: VenireRefreshStyle.auto,
      ));
    },
  );

  testWidgets(
    'save current appearance writes the selected palette, not a placeholder',
    (tester) async {
      tester.view.physicalSize = const Size(1440, 1000);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);
      final transport = _SettingsTransport();
      final client = PtiloCoreClient(transport: transport);
      final settings = PtiloSettingsStore(client: client);
      addTearDown(settings.dispose);
      final controller = PtiloWorkspaceController(client: client);
      addTearDown(controller.dispose);
      final pane = PtiloVisualSettingsDetailPane(
        section: PtiloSettingSection.theme,
        controller: controller,
        settingsStore: settings,
        sidebarExpanded: true,
        onToggleSidebarExpanded: () {},
      );
      Widget app(PtiloSavedAppearance initial, {bool withSettings = true}) =>
          TranslationProvider(
            child: VenireApp(
              title: 'Ptilo test',
              modules: [
                _AppearanceTestModule(withSettings ? pane : const SizedBox()),
              ],
              initialPreset: initial.preset,
              initialThemeMode: initial.themeMode,
              amoledBlack: initial.amoledBlack,
              initialMotionTier: initial.motionTier,
              initialRefreshStyle: initial.refreshStyle,
              enablePlatformMenuBar: false,
              onPresetChanged: settings.persistShellPreset,
              onThemeModeChanged: settings.persistShellThemeMode,
              onAmoledBlackChanged: settings.persistShellAmoledBlack,
              onMotionTierChanged: settings.persistShellMotionTier,
              onRefreshStyleChanged: settings.persistShellRefreshStyle,
            ),
          );
      await tester.pumpWidget(
        app(await loadSavedPtiloAppearance(client: client)),
      );
      await tester.pumpAndSettle();
      final midnight = find.byKey(
        const ValueKey('ptilo_settings_preset_indigoNight_midnight'),
      );
      await tester.ensureVisible(midnight);
      await tester.tap(midnight);
      await tester.pumpAndSettle();
      // The settings pane and shell callbacks share one write of the preset.
      expect(
        transport.writes.where(
          (write) => write.$1 == 'appearance.activeThemePresetId',
        ),
        [('appearance.activeThemePresetId', 'midnight')],
      );
      final button = find.byKey(const ValueKey('ptilo_theme_save_preset_btn'));
      await tester.scrollUntilVisible(
        button,
        -300,
        scrollable: find
            .descendant(
              of: find.byKey(const ValueKey('settings_pane_theme')),
              matching: find.byType(Scrollable),
            )
            .first,
      );
      await tester.tap(button);
      await tester.pumpAndSettle();
      expect(find.text(t.ptilo.current_appearance_saved), findsOneWidget);
      final saved = await loadSavedPtiloAppearance(client: client);
      expect(saved, (
        preset: VenirePalettePreset.indigoNight,
        themeMode: ThemeMode.dark,
        amoledBlack: true,
        themePackId: ExpressiveThemePack.packId,
        useDynamicColor: true,
        motionTier: VenireMotionTier.rich,
        refreshStyle: VenireRefreshStyle.auto,
      ));

      transport.failWrite = true;
      ScaffoldMessenger.of(tester.element(button)).removeCurrentSnackBar();
      await tester.tap(button);
      await tester.pumpAndSettle();
      expect(find.text(t.ptilo.current_appearance_save_failed), findsOneWidget);
      expect(
        transport.imports,
        0,
        reason: 'Do not retry a disk failure as a full settings import',
      );
      await tester.pumpWidget(const SizedBox());
      await tester.pumpAndSettle();
      await tester.pumpWidget(app(saved, withSettings: false));
      await tester.pumpAndSettle();
      final restored = tester.widget<MaterialApp>(find.byType(MaterialApp));
      expect(restored.themeMode, ThemeMode.dark);
      expect(restored.darkTheme!.colorScheme.surface, Colors.black);
      expect(
        restored.darkTheme!.colorScheme.primary,
        VenireTheme.build(
          brightness: Brightness.dark,
          preset: VenirePalettePreset.indigoNight,
        ).colorScheme.primary,
      );
    },
  );

  test('motionTier persistence round-trips and falls back cleanly from reducedMotion', () async {
    final transport = _SettingsTransport();
    final client = PtiloCoreClient(transport: transport);
    final settings = PtiloSettingsStore(client: client);
    addTearDown(settings.dispose);

    expect(
      (await loadSavedPtiloAppearance(client: client)).motionTier,
      VenireMotionTier.rich,
    );

    transport.kv['appearance.reducedMotion'] = 'true';
    expect(
      (await loadSavedPtiloAppearance(client: client)).motionTier,
      VenireMotionTier.reduced,
    );

    expect(
      await settings.updateAppearance(motionTier: VenireMotionTier.standard),
      isTrue,
    );
    expect(transport.kv['appearance.motionTier'], 'standard');
    expect(transport.kv['appearance.reducedMotion'], 'false');
    expect(
      (await loadSavedPtiloAppearance(client: client)).motionTier,
      VenireMotionTier.standard,
    );

    expect(
      await settings.updateAppearance(motionTier: VenireMotionTier.off),
      isTrue,
    );
    expect(transport.kv['appearance.motionTier'], 'off');
    expect(transport.kv['appearance.reducedMotion'], 'true');
    expect(
      (await loadSavedPtiloAppearance(client: client)).motionTier,
      VenireMotionTier.off,
    );
  });

  test('refreshStyle persistence round-trips across all styles', () async {
    final transport = _SettingsTransport();
    final client = PtiloCoreClient(transport: transport);
    final settings = PtiloSettingsStore(client: client);
    addTearDown(settings.dispose);

    expect(
      (await loadSavedPtiloAppearance(client: client)).refreshStyle,
      VenireRefreshStyle.auto,
    );

    for (final style in VenireRefreshStyle.values) {
      expect(await settings.updateAppearance(refreshStyle: style), isTrue);
      expect(transport.kv['appearance.refreshStyle'], style.name);
      expect(
        (await loadSavedPtiloAppearance(client: client)).refreshStyle,
        style,
      );
    }
  });

  testWidgets(
    'selecting motion tier pill in appearance pane updates store, reducedMotion, and shell live',
    (tester) async {
      tester.view.physicalSize = const Size(1440, 1000);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);

      final transport = _SettingsTransport();
      final client = PtiloCoreClient(transport: transport);
      final settings = PtiloSettingsStore(client: client);
      addTearDown(settings.dispose);
      final controller = PtiloWorkspaceController(client: client);
      addTearDown(controller.dispose);

      final pane = PtiloVisualSettingsDetailPane(
        section: PtiloSettingSection.appearance,
        controller: controller,
        settingsStore: settings,
        sidebarExpanded: true,
        onToggleSidebarExpanded: () {},
      );
      await tester.pumpWidget(
        TranslationProvider(
          child: VenireApp(
            title: 'Ptilo motion tier test',
            modules: [_AppearanceTestModule(pane)],
            enablePlatformMenuBar: false,
            onMotionTierChanged: settings.persistShellMotionTier,
          ),
        ),
      );
      await tester.pumpAndSettle();

      final offPill = find.byKey(
        const ValueKey('appearance_motion_tier_VenireMotionTier.off'),
      );
      await tester.scrollUntilVisible(
        offPill,
        300,
        scrollable: find
            .descendant(
              of: find.byType(PtiloVisualSettingsDetailPane),
              matching: find.byType(Scrollable),
            )
            .first,
      );
      await tester.tap(offPill);
      await tester.pumpAndSettle();

      expect(settings.stringValue('appearance.motionTier', ''), 'off');
      expect(settings.boolValue('appearance.reducedMotion', false), isTrue);
      expect(transport.kv['appearance.motionTier'], 'off');
      expect(transport.kv['appearance.reducedMotion'], 'true');

      final shell = VenireShellScope.of(tester.element(offPill));
      expect(shell.motionTier, VenireMotionTier.off);
      expect(find.byType(ThemeCrossFade), findsNothing);
    },
  );
}

final class _AppearanceTestModule implements VenireUiModule {
  _AppearanceTestModule(this.child);

  final Widget child;

  @override
  ModuleDescriptor get descriptor => const ModuleDescriptor(
    id: 'ptilo',
    displayName: 'Ptilo',
    summary: '',
    capabilities: {},
  );

  @override
  IconData get icon => Icons.palette;

  @override
  Future<void> initialize(CapabilityDispatcher dispatcher) async {}

  @override
  Future<void> dispose() async {}

  @override
  Future<CapabilityResult> handleCapability(CapabilityRequest request) async =>
      CapabilityResult.unhandled('Not used');

  @override
  Widget buildWorkspace(
    BuildContext context,
    CapabilityDispatcher dispatcher,
  ) => child;
}

final class _SettingsTransport implements PtiloCoreTransport {
  _SettingsTransport({this.room = false});

  final bool room;
  final kv = <String, String>{};
  final extensions = <String, Object?>{
    'activeThemePresetId': 'preset_lavender',
    'appTheme': 'dark',
    'blackTheme': false,
    'novelFontSize': 19,
  };
  final writes = <(String, String)>[];
  final exportStarted = Completer<void>();
  Completer<void>? pauseNextWrite;
  Completer<void>? pauseNextExport;
  bool failWrite = false;
  int imports = 0;

  @override
  bool get isConnected => true;
  @override
  String get transportName => 'test-settings';
  @override
  Future<void> connect() async {}
  @override
  Future<void> disconnect() async {}

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    PtiloBridgeResponse ok([Map<String, Object?> data = const {}]) =>
        PtiloBridgeResponse(
          id: method,
          ok: true,
          result: {'ok': true, 'data': data},
        );
    PtiloBridgeResponse failure(String code) => PtiloBridgeResponse(
      id: method,
      ok: true,
      result: {
        'ok': false,
        'error': {'code': code},
      },
    );

    final key = params['key'] as String?;
    switch (method) {
      case 'settings.get':
        if (room && key != null && key.startsWith('appearance.')) {
          return failure('NOT_FOUND');
        }
        return ok({
          'value': room && key == 'ui.theme' ? extensions['appTheme'] : kv[key],
        });
      case 'settings.set':
        final value = params['value']! as String;
        final writeKey = key!;
        writes.add((writeKey, value));
        final delay = pauseNextWrite;
        pauseNextWrite = null;
        if (delay != null) await delay.future;
        if (failWrite) return failure('STORAGE_ERROR');
        if (room && writeKey.startsWith('appearance.')) {
          return failure('INVALID_ARGUMENT');
        }
        if (room && key == 'ui.theme') extensions['appTheme'] = value;
        kv[writeKey] = value;
        return ok();
      case 'settings.export':
        final raw = jsonEncode(room ? {'ptiloExtensions': extensions} : kv);
        final delay = pauseNextExport;
        pauseNextExport = null;
        if (!exportStarted.isCompleted) exportStarted.complete();
        if (delay != null) await delay.future;
        return ok({'json': raw});
      case 'settings.import':
        imports++;
        final imported = jsonDecode(params['json']! as String) as Map;
        extensions.addAll((imported['ptiloExtensions'] as Map).cast());
        return ok();
      default:
        return ok();
    }
  }
}
