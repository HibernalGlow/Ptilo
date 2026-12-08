import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

void main() {
  group('CMP Workspace Domain & Registry Parity', () {
    test(
      'default presets, FeatureId tab gating, session isolation, reorder, duplicate, and instance removal',
      () async {
        final registry = PtiloWorkspaceRegistryController(
          client: PtiloCoreClient(transport: LoopbackPtiloTransport()),
        );
        addTearDown(registry.dispose);

        // 1. Default 3 CMP presets exist immediately offline
        expect(registry.workspaces.map((w) => w.id), [
          'ptilo',
          'booruflow',
          'unified',
        ]);
        expect(registry.activeWorkspaceId, 'ptilo');

        // 2. BooruFlow gates Pixiv-only tabs (following & ranking), allows discover/search/library
        final booruWs = registry.workspaces.firstWhere(
          (w) => w.id == 'booruflow',
        );
        expect(booruWs.allowsTabName('following'), isFalse);
        expect(booruWs.allowsTabName('ranking'), isFalse);
        expect(booruWs.allowsTabName('discover'), isTrue);
        expect(booruWs.allowsTabName('search'), isTrue);
        expect(booruWs.allowsTabName('library'), isTrue);

        // 3. Explicit visibleTabNames whitelist overrides feature gating
        final customWs = PtiloWorkspaceDef(
          id: 'ws_wallpaper',
          name: '壁纸精选',
          icon: 'WP',
          subtitle: 'Danbooru + Wallhaven',
          providers: const [
            {
              'providerId': 'danbooru_v2',
              'instanceId': 'danbooru',
              'enabled': true,
            },
            {
              'providerId': 'wallhaven',
              'instanceId': 'wallhaven',
              'enabled': true,
            },
          ],
          visibleTabNames: const ['DISCOVER', 'SEARCH', 'DOWNLOADS'],
          homeTabName: 'SEARCH',
          defaultGalleryScope: PtiloWorkspaceGalleryScopes.multiple,
          defaultSearchInstanceId: 'wallhaven',
          accentColorArgb: 0xFF2B6CB0,
        );
        await registry.upsert(customWs);
        expect(registry.workspaces.length, 4);
        expect(customWs.allowsTabName('search'), isTrue);
        expect(customWs.allowsTabName('recommend'), isFalse);
        expect(customWs.resolvedAccentColor, const Color(0xFF2B6CB0));

        // 4. Switch saves & restores per-workspace session snapshots losslessly
        await registry.switchTo(
          'ws_wallpaper',
          currentSessionSnapshot: {
            'activeTab': 'recommend',
            'searchQuery': 'ptilopsis',
            'activeSearchSourceId': 'pixiv',
          },
        );
        expect(registry.activeWorkspaceId, 'ws_wallpaper');

        final restoredPtiloSession = await registry.switchTo(
          'ptilo',
          currentSessionSnapshot: {
            'activeTab': 'search',
            'searchQuery': 'landscape',
            'activeSearchSourceId': 'wallhaven',
          },
        );
        expect(restoredPtiloSession?['activeTab'], 'recommend');
        expect(restoredPtiloSession?['searchQuery'], 'ptilopsis');

        final restoredWpSession = await registry.switchTo('ws_wallpaper');
        expect(restoredWpSession?['activeTab'], 'search');
        expect(restoredWpSession?['searchQuery'], 'landscape');
        expect(restoredWpSession?['activeSearchSourceId'], 'wallhaven');

        // 5. Removing a provider instance everywhere repairs defaultSearchInstanceId
        await registry.removeProviderInstanceEverywhere('wallhaven');
        final repaired = registry.workspaces.firstWhere(
          (w) => w.id == 'ws_wallpaper',
        );
        expect(repaired.enabledInstanceIds, ['danbooru']);
        expect(repaired.resolveDefaultSearchInstanceId(), 'danbooru');

        // 6. Duplicate, move, togglePin, delete, resetPresets
        await registry.duplicateWorkspace('ws_wallpaper');
        expect(registry.workspaces.length, 5);
        await registry.move(4, 1);
        expect(registry.workspaces[1].name, '壁纸精选 副本');
        await registry.togglePin('booruflow');
        expect(
          registry.workspaces.firstWhere((w) => w.id == 'booruflow').pinned,
          isTrue,
        );
        await registry.delete('ws_wallpaper');
        expect(registry.workspaces.any((w) => w.id == 'ws_wallpaper'), isFalse);
      },
    );
  });

  group('CMP Workspace × Rossi VenireSidebar Integration', () {
    testWidgets(
      'buildPtiloSidebarWorkspaceConfig wires Rossi VenireSidebar switching and manager dialog',
      (tester) async {
        final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
        final registry = PtiloWorkspaceRegistryController(client: client);
        final controller = PtiloWorkspaceController(
          client: client,
          sourceRegistry: ContentSourceRegistry(),
        );
        addTearDown(() {
          registry.dispose();
          controller.dispose();
        });

        await tester.pumpWidget(
          MaterialApp(
            home: ListenableBuilder(
              listenable: registry,
              builder: (context, _) {
                final config = buildPtiloSidebarWorkspaceConfig(
                  context: context,
                  registry: registry,
                  workspaceController: controller,
                  onSwitchWorkspace: (id) async {
                    await registry.switchTo(id);
                  },
                );
                return Scaffold(
                  body: Row(
                    children: [
                      VenireSidebar(
                        destinations: const [
                          VenireSidebarDestination(
                            id: 'discover',
                            label: '发现',
                            icon: Icon(Icons.explore_outlined),
                          ),
                        ],
                        selectedIndex: 0,
                        expanded: true,
                        onSelected: (_) {},
                        workspaceConfig: config,
                      ),
                      const Expanded(child: SizedBox.shrink()),
                    ],
                  ),
                );
              },
            ),
          ),
        );

        expect(find.text('Ptilo ★'), findsOneWidget);

        // Quick-switch via Rossi sidebar quick strip to BooruFlow
        await tester.tap(
          find.byKey(const ValueKey('venire_sidebar_ws_quick_booruflow')),
        );
        await tester.pumpAndSettle();
        expect(registry.activeWorkspaceId, 'booruflow');
        expect(find.text('BooruFlow'), findsOneWidget);

        // Open workspace manager dialog from Rossi sidebar quick strip '+'
        await tester.tap(
          find.byKey(const ValueKey('venire_sidebar_ws_quick_manage')),
        );
        await tester.pumpAndSettle();
        expect(
          find.byKey(const ValueKey('ptilo_workspace_manager_dialog')),
          findsOneWidget,
        );

        // Duplicate BooruFlow right inside manager dialog
        await tester.tap(
          find.byKey(const ValueKey('ptilo_ws_duplicate_booruflow')),
        );
        await tester.pumpAndSettle();
        expect(registry.workspaces.length, 4);
      },
    );
  });
}
