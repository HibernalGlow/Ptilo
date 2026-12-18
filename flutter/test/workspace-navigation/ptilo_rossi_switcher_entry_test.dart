import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher_state.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

import 'ptilo_workspace_transport.dart';

final class _FakeUiModule implements VenireUiModule {
  const _FakeUiModule({
    required this.id,
    required this.displayName,
    required this.summary,
    required this.icon,
  });

  final String id;
  final String displayName;
  final String summary;

  @override
  final IconData icon;

  @override
  ModuleDescriptor get descriptor => ModuleDescriptor(
    id: id,
    displayName: displayName,
    summary: summary,
    capabilities: const {},
  );

  @override
  Widget buildWorkspace(BuildContext context, CapabilityDispatcher dispatcher) {
    return const SizedBox.shrink();
  }

  @override
  Future<void> dispose() async {}

  @override
  Future<CapabilityResult> handleCapability(CapabilityRequest request) async {
    return const CapabilityResult.unhandled('fake');
  }

  @override
  Future<void> initialize(CapabilityDispatcher dispatcher) async {}
}

void main() {
  const rossiModule = _FakeUiModule(
    id: 'rossi',
    displayName: 'Rossi',
    summary: '漫画阅读器 · 泳道工作区',
    icon: Icons.collections_bookmark_rounded,
  );
  const ptiloModule = _FakeUiModule(
    id: 'ptilo',
    displayName: 'Ptilo',
    summary: '图站浏览',
    icon: Icons.palette_outlined,
  );

  Future<
    ({
      PtiloWorkspaceRegistryController registry,
      PtiloWorkspaceController workspaceController,
      PtiloCoreClient client,
      PtiloWorkspaceTransport transport,
    })
  >
  createHarness(WidgetTester tester) async {
    final transport = PtiloWorkspaceTransport();
    final client = PtiloCoreClient(transport: transport);
    final registry = PtiloWorkspaceRegistryController(client: client);
    final workspaceController = PtiloWorkspaceController(
      client: client,
      sourceRegistry: ContentSourceRegistry(),
    );
    addTearDown(() {
      registry.dispose();
      workspaceController.dispose();
      client.disconnect();
    });
    await tester.runAsync(client.connect);
    await tester.runAsync(registry.refresh);
    return (
      registry: registry,
      workspaceController: workspaceController,
      client: client,
      transport: transport,
    );
  }

  testWidgets(
    'switcher lists Rossi with open-in-new-window and direct switch actions',
    (tester) async {
      tester.view.physicalSize = const Size(1280, 800);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.reset);

      final harness = await createHarness(tester);
      final switchedModules = <String>[];
      final openedWindows = <String>[];
      final switchedPtiloWorkspaces = <String>[];

      final windowService = VenireWindowService(
        mode: VenireWindowMode.desktopMultiWindow,
        onOpenModuleWindow: (moduleId) async => openedWindows.add(moduleId),
      );
      final shellController = VenireShellController(
        modules: const [rossiModule, ptiloModule],
        activeModuleId: 'ptilo',
        statusOf: (_) => ModuleStatus.ready,
        switchToModule: (moduleId) async => switchedModules.add(moduleId),
        themeMode: ThemeMode.dark,
        preset: VenirePalettePreset.ptiloSage,
        setThemeMode: (_) {},
        setPreset: (_) {},
        windowService: windowService,
      );
      addTearDown(() {
        shellController.dispose();
        windowService.dispose();
      });

      await tester.pumpWidget(
        VenireShellScope(
          controller: shellController,
          child: MaterialApp(
            theme: VenireTheme.build(
              brightness: Brightness.dark,
              preset: VenirePalettePreset.ptiloSage,
            ),
            home: PtiloWorkspaceSwitcherScope(
              registry: harness.registry,
              workspaceController: harness.workspaceController,
              onSwitchWorkspace: (id) async => switchedPtiloWorkspaces.add(id),
              onWorkspaceSwitched: (_) async {},
              child: Scaffold(
                body: Center(
                  child: PtiloWorkspaceSwitcherAnchor(
                    registry: harness.registry,
                    workspaceController: harness.workspaceController,
                    child: const Text('打开站点切换'),
                  ),
                ),
              ),
            ),
          ),
        ),
      );

      await tester.tap(find.text('打开站点切换'));
      await tester.pumpAndSettle();

      final rossiCard = find.byKey(
        const ValueKey('venire_sidebar_ws_menu_module:rossi'),
      );
      final rossiOpenWindowBtn = find.byKey(
        const ValueKey('venire_sidebar_ws_open_window_module:rossi'),
      );
      expect(rossiCard, findsOneWidget);
      expect(rossiOpenWindowBtn, findsOneWidget);

      await tester.tap(rossiOpenWindowBtn);
      await tester.pump();
      expect(openedWindows, ['rossi']);
      expect(switchedModules, isEmpty);
      expect(switchedPtiloWorkspaces, isEmpty);

      await tester.tap(rossiCard);
      await tester.pumpAndSettle();
      expect(switchedModules, ['rossi']);
      expect(switchedPtiloWorkspaces, isEmpty);
    },
  );

  testWidgets(
    'single-window host keeps Rossi direct switch and omits new-window button',
    (tester) async {
      tester.view.physicalSize = const Size(1280, 800);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.reset);

      final harness = await createHarness(tester);
      final switchedModules = <String>[];

      final shellController = VenireShellController(
        modules: const [rossiModule, ptiloModule],
        activeModuleId: 'ptilo',
        statusOf: (_) => ModuleStatus.ready,
        switchToModule: (moduleId) async => switchedModules.add(moduleId),
        themeMode: ThemeMode.dark,
        preset: VenirePalettePreset.ptiloSage,
        setThemeMode: (_) {},
        setPreset: (_) {},
      );
      addTearDown(shellController.dispose);

      await tester.pumpWidget(
        VenireShellScope(
          controller: shellController,
          child: MaterialApp(
            theme: VenireTheme.build(
              brightness: Brightness.dark,
              preset: VenirePalettePreset.ptiloSage,
            ),
            home: Scaffold(
              body: Center(
                child: PtiloWorkspaceSwitcherAnchor(
                  registry: harness.registry,
                  workspaceController: harness.workspaceController,
                  child: const Text('打开站点切换'),
                ),
              ),
            ),
          ),
        ),
      );

      await tester.tap(find.text('打开站点切换'));
      await tester.pumpAndSettle();

      final rossiCard = find.byKey(
        const ValueKey('venire_sidebar_ws_menu_module:rossi'),
      );
      expect(rossiCard, findsOneWidget);
      expect(
        find.byKey(
          const ValueKey('venire_sidebar_ws_open_window_module:rossi'),
        ),
        findsNothing,
      );

      await tester.tap(rossiCard);
      await tester.pumpAndSettle();
      expect(switchedModules, ['rossi']);
    },
  );
}
