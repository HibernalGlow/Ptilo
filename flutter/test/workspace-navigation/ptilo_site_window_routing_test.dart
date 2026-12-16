import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/shell/ptilo_direct_site_catalog.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher.dart'
    show openPtiloWorkspaceInSiteWindow;
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher_state.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

import 'ptilo_workspace_transport.dart';

void main() {
  test('site window targets use canonical site identity', () {
    expect(
      ptiloSiteWindowTarget('Booru.Danbooru'),
      const VenireWindowTarget(moduleId: 'ptilo', instanceId: 'danbooru'),
    );
    expect(
      ptiloSiteWindowTarget('pawarchive'),
      const VenireWindowTarget(moduleId: 'ptilo', instanceId: 'pawchive'),
    );
  });

  testWidgets(
    'opening a virtual site materializes without switching the active site and reuses its window',
    (tester) async {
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
      registry.pinActiveWorkspace('ptilo');
      final activeBeforeOpen = registry.activeWorkspaceId;
      final telegram = buildPtiloDirectSiteCatalog(
        registry: registry,
        workspaceController: workspaceController,
        includeHidden: true,
      ).firstWhere((entry) => entry.canonicalKey == 'telegram');
      expect(telegram.existingWorkspace, isNull);

      BuildContext? hostContext;
      await tester.pumpWidget(
        MaterialApp(
          home: Builder(
            builder: (context) {
              hostContext = context;
              return const SizedBox.shrink();
            },
          ),
        ),
      );

      final windows = VenireWindowTargetRegistry<Object>();
      final openedTargets = <VenireWindowTarget>[];
      var createdWindowCount = 0;
      final service = VenireWindowService(
        mode: VenireWindowMode.desktopMultiWindow,
        onOpenModuleWindow: (_) async {},
        onOpenWindow: (target) async {
          openedTargets.add(target);
          if (windows[target] == null) createdWindowCount++;
          windows.getOrCreate(target, Object.new);
          windows.focus(target);
        },
      );
      addTearDown(service.dispose);

      await tester.runAsync(
        () => openPtiloWorkspaceInSiteWindow(
          hostContext!,
          targetWorkspaceId: telegram.targetId,
          registry: registry,
          workspaceController: workspaceController,
          windowService: service,
        ),
      );
      await tester.runAsync(
        () => openPtiloWorkspaceInSiteWindow(
          hostContext!,
          targetWorkspaceId: telegram.targetId,
          registry: registry,
          workspaceController: workspaceController,
          windowService: service,
        ),
      );

      const expectedTarget = VenireWindowTarget(
        moduleId: 'ptilo',
        instanceId: 'telegram',
      );
      expect(openedTargets, [expectedTarget, expectedTarget]);
      expect(createdWindowCount, 1);
      expect(windows.focusedTarget, expectedTarget);
      expect(registry.activeWorkspaceId, activeBeforeOpen);
      expect(transport.activeWorkspaceId, activeBeforeOpen);
      expect(
        transport.calls.where((call) => call.$1 == 'workspace.switch'),
        isEmpty,
      );
      expect(
        registry.workspaces.any((workspace) => workspace.id == 'telegram'),
        isTrue,
      );
    },
  );
}
