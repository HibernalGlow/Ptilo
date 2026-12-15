import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

final class _NoOpDispatcher implements CapabilityDispatcher {
  @override
  Future<CapabilityResult> dispatch(CapabilityRequest request) async =>
      const CapabilityResult.ok(handledByModuleId: 'rossi');
}

final class _LiveRecordingPtiloTransport implements PtiloCoreTransport {
  _LiveRecordingPtiloTransport(this._inner);

  final PtiloCoreTransport _inner;
  final List<String> methods = [];

  @override
  String get transportName => 'rust-frb-recording';

  @override
  bool get isConnected => _inner.isConnected;

  @override
  Future<void> connect() => _inner.connect();

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) {
    methods.add(method);
    return _inner.invoke(method, params);
  }

  @override
  Future<void> disconnect() => _inner.disconnect();
}

void main() {
  group('CMP Workspace Domain & Registry Parity', () {
    test('default presets, FeatureId tab gating, session isolation, reorder, duplicate, and instance removal', () async {
      final registry = PtiloWorkspaceRegistryController(
        client: PtiloCoreClient(transport: LoopbackPtiloTransport()),
      );
      addTearDown(registry.dispose);

      // 1. Default 4 Site-First presets exist immediately offline (Pixiv + Pawchive + Danbooru + Yande.re)
      expect(registry.workspaces.map((w) => w.id), [
        'ptilo',
        'pawchive',
        'danbooru',
        'yandere',
      ]);
      expect(registry.activeWorkspaceId, 'ptilo');

      // 2. Site Archetypes gate tabs declaratively without hardcoded site if-else
      final pawchiveWs = registry.workspaces.firstWhere((w) => w.id == 'pawchive');
      expect(pawchiveWs.archetype, PtiloSiteArchetype.creatorArchive);
      expect(pawchiveWs.allowsTabName('recommend'), isFalse);
      expect(pawchiveWs.allowsTabName('ranking'), isFalse);
      expect(pawchiveWs.allowsTabName('following'), isTrue);
      expect(pawchiveWs.allowsTabName('search'), isTrue);
      expect(pawchiveWs.allowsTabName('library'), isTrue);

      final danbooruWs = registry.workspaces.firstWhere((w) => w.id == 'danbooru');
      expect(danbooruWs.archetype, PtiloSiteArchetype.booru);
      expect(danbooruWs.allowsTabName('following'), isFalse);
      expect(danbooruWs.allowsTabName('ranking'), isFalse);
      expect(danbooruWs.allowsTabName('search'), isTrue);
      expect(danbooruWs.allowsTabName('library'), isTrue);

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
      expect(registry.workspaces.length, 5);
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
      expect(registry.workspaces.length, 6);
      await registry.move(5, 1);
      expect(registry.workspaces[1].name, '壁纸精选 副本');
      await registry.togglePin('pawchive');
      expect(
        registry.workspaces.firstWhere((w) => w.id == 'pawchive').pinned,
        isTrue,
      );
      await registry.delete('ws_wallpaper');
      expect(registry.workspaces.any((w) => w.id == 'ws_wallpaper'), isFalse);
    });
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

        // Quick-switch via Rossi sidebar quick strip to Pawchive
        await tester.tap(
          find.byKey(const ValueKey('venire_sidebar_ws_quick_pawchive')),
        );
        await tester.pumpAndSettle();
        expect(registry.activeWorkspaceId, 'pawchive');
        expect(find.text('Pawchive'), findsOneWidget);

        // Open workspace manager dialog from Rossi sidebar quick strip '+'
        await tester.tap(
          find.byKey(const ValueKey('venire_sidebar_ws_quick_manage')),
        );
        await tester.pumpAndSettle();
        expect(
          find.byKey(const ValueKey('ptilo_workspace_manager_dialog')),
          findsOneWidget,
        );

        // Duplicate Pawchive right inside manager dialog
        await tester.tap(
          find.byKey(const ValueKey('ptilo_ws_duplicate_pawchive')),
        );
        await tester.pumpAndSettle();
        expect(registry.workspaces.length, 5);
      },
    );

    testWidgets(
      'PtiloWorkspaceTitleAnchor switches workspace from any page title and PtiloMobileBrandTopBar',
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

        await registry.switchTo('pawchive');
        expect(registry.activeWorkspaceId, 'pawchive');

        await tester.pumpWidget(
          MaterialApp(
            home: PtiloWorkspaceSwitcherScope(
              registry: registry,
              workspaceController: controller,
              onSwitchWorkspace: (id) async {
                await registry.switchTo(id);
              },
              onWorkspaceSwitched: (_) async {},
              child: Scaffold(
                body: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    PtiloMobileBrandTopBar(
                      config: const PtiloTopBarZoneConfig(),
                      actionSpecs: const [],
                      leading: const Text('发现标题'),
                    ),
                    const PtiloWorkspaceTitleAnchor(
                      child: Text('设置标题'),
                    ),
                  ],
                ),
              ),
            ),
          ),
        );

        // Tap mobile top bar title to switch to Danbooru
        await tester.tap(find.text('发现标题'));
        await tester.pumpAndSettle();
        expect(find.text('Danbooru'), findsOneWidget);
        await tester.tap(find.text('Danbooru'));
        await tester.pumpAndSettle();
        expect(registry.activeWorkspaceId, 'danbooru');

        // Tap desktop page title to switch back to ptilo
        await tester.tap(find.text('设置标题'));
        await tester.pumpAndSettle();
        expect(find.text('Ptilo ★'), findsOneWidget);
        await tester.tap(find.text('Ptilo ★'));
        await tester.pumpAndSettle();
        expect(registry.activeWorkspaceId, 'ptilo');
      },
    );

    testWidgets(
      'PtiloSettingsWorkspaceCard switches workspace and restores default presets',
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
            home: PtiloWorkspaceSwitcherScope(
              registry: registry,
              workspaceController: controller,
              onSwitchWorkspace: (id) async {
                await registry.switchTo(id);
              },
              onWorkspaceSwitched: (_) async {},
              child: const Scaffold(
                body: SingleChildScrollView(
                  child: PtiloSettingsWorkspaceCard(),
                ),
              ),
            ),
          ),
        );

        // Switch to Pawchive via Settings card tile
        await tester.tap(
          find.byKey(const ValueKey('settings_ws_tile_pawchive')),
        );
        await tester.pumpAndSettle();
        expect(registry.activeWorkspaceId, 'pawchive');

        // Restore default presets via Settings card button -> switches back to ptilo
        await tester.tap(
          find.byKey(const ValueKey('settings_ws_reset_presets_btn')),
        );
        await tester.pumpAndSettle();
        // Let the success toast expire before the overlay is disposed.
        await tester.pump(const Duration(seconds: 3));
        await tester.pumpAndSettle();
        expect(registry.activeWorkspaceId, 'ptilo');
        expect(registry.workspaces.map((w) => w.id), contains('ptilo'));
      },
    );

    test(
      'selectSearchSource(refresh: false) switches source without triggering site fetches',
      () async {
        final transport = _LiveRecordingPtiloTransport(
          LoopbackPtiloTransport(),
        );
        final client = PtiloCoreClient(transport: transport);
        final controller = PtiloWorkspaceController(
          client: client,
          sourceRegistry: ContentSourceRegistry(),
        );
        addTearDown(controller.dispose);

        await controller.selectSearchSource(
          'danbooru',
          refresh: false,
          feedMode: 2,
        );
        expect(controller.activeSearchSourceId, 'danbooru');
        expect(controller.activeExternalFeedMode, 2);
        expect(
          transport.methods.where((m) => m.startsWith('booru.')),
          isEmpty,
        );
      },
    );

    testWidgets(
      'switching workspaces in PtiloInteractiveWorkspace never triggers website auto-refresh',
      (tester) async {
        tester.view.physicalSize = const Size(1280, 800);
        tester.view.devicePixelRatio = 1.0;
        addTearDown(tester.view.reset);

        final transport = _LiveRecordingPtiloTransport(
          LoopbackPtiloTransport(),
        );
        final client = PtiloCoreClient(transport: transport);
        final dispatcher = _NoOpDispatcher();

        await tester.pumpWidget(
          MaterialApp(
            theme: VenireTheme.build(
              brightness: Brightness.light,
              preset: VenirePalettePreset.ptiloSage,
            ),
            home: PtiloInteractiveWorkspace(
              dispatcher: dispatcher,
              client: client,
            ),
          ),
        );
        await tester.pumpAndSettle();

        // Clear initial bootstrap calls; only inspect calls triggered by switching workspaces.
        transport.methods.clear();

        bool isSiteRefreshRpc(String method) =>
            method.startsWith('feed.') ||
            method.startsWith('ranking.') ||
            method.startsWith('spotlight.') ||
            method.startsWith('booru.') ||
            method.startsWith('novel.') ||
            method.startsWith('recommendation.') ||
            method == 'bookmark.list' ||
            method == 'search.trending_tags' ||
            method == 'search.illustrations' ||
            method == 'search.users' ||
            method == 'search.novels';

        // Switch ptilo -> pawchive -> danbooru -> yandere -> ptilo via sidebar quick strip.
        for (final targetId in const ['pawchive', 'danbooru', 'yandere', 'ptilo']) {
          await tester.tap(
            find.byKey(ValueKey('venire_sidebar_ws_quick_$targetId')),
          );
          await tester.pumpAndSettle();
        }

        expect(
          transport.methods.where(isSiteRefreshRpc).toList(),
          isEmpty,
          reason:
              'Workspace switching must not trigger any Pixiv/Booru/external website refresh RPCs',
        );
      },
    );
  });
}
