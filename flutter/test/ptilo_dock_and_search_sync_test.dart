import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_sync_settings_pane.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

class _FakeLiveRustTransport implements PtiloCoreTransport {
  final List<(String, Map<String, Object?>)> calls = [];
  bool syncedDataAvailable = true;

  @override
  String get transportName => 'rust-frb-test';

  @override
  bool get isConnected => true;

  @override
  Future<void> connect() async {}

  @override
  Future<void> disconnect() async {}

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    calls.add((method, params));
    if (method == 'sync.now' || method == 'sync.import_zip') {
      syncedDataAvailable = true;
    }
    if (method == 'mute.list') {
      return PtiloBridgeResponse(
        id: '${calls.length}',
        ok: true,
        result: {
          'tags': {'data': <Object?>[]},
          'users': {'data': <Object?>[]},
          'works': {'data': <Object?>[]},
        },
      );
    }
    final Object data = switch (method) {
      'sync.status' || 'sync.config.save' => {
        'provider': 'WEBDAV',
        'webDavUrl': 'https://example.test/dav/',
        'hasWebDavPassword': true,
      },
      'sync.now' => {
        'ok': true,
        'direction': 'PULL',
        'message': 'synced',
        'lastTimestamp': 1000,
        'lastSummary': 'synced',
      },
      'sync.import_zip' => {'message': 'zip restored', 'widgetBoardCount': 0},
      'settings.export' => {'json': '{}'},
      'history.list' || 'watch_later.list' || 'pool.list' => <Object?>[],
      'search.history.list' =>
        syncedDataAvailable
            ? {
                'history': ['オリジナル', '風景'],
                'pinned': ['オリジナル'],
              }
            : {'history': <String>[], 'pinned': <String>[]},
      'search.presets.list' =>
        syncedDataAvailable
            ? {
                'items': [
                  {
                    'id': 'preset_real_1',
                    'name': '原创 5000+',
                    'query': 'オリジナル 5000users入り',
                    'autoCheckEnabled': true,
                    'unreadNewCount': 2,
                    'collectedCount': 12,
                    'hideAi': true,
                    'hideR18': true,
                    'sort': 'popular_desc',
                  },
                ],
                'lastLocalRankingPresetId': 'preset_real_1',
              }
            : {'items': <Object?>[], 'lastLocalRankingPresetId': null},
      'tags.favorites.list' => {
        'tags': syncedDataAvailable ? ['厚塗り'] : <String>[],
      },
      'local_ranking.list' =>
        syncedDataAvailable
            ? {
                'presetId': params['presetId'],
                'totalCount': 1,
                'items': [
                  {
                    'id': 90001,
                    'title': 'Synced Local Work',
                    'authorId': 55,
                    'authorName': 'Tester',
                    'width': 800,
                    'height': 1200,
                    'pageCount': 1,
                    'totalBookmarks': 4200,
                    'tags': ['オリジナル'],
                    'previewUrl': '',
                  },
                ],
              }
            : {
                'presetId': params['presetId'],
                'totalCount': 0,
                'items': <Object?>[],
              },
      _ => {'ok': true},
    };
    return PtiloBridgeResponse(
      id: '${calls.length}',
      ok: true,
      result: {'ok': true, 'data': data},
    );
  }
}

void main() {
  group('PtiloDockConfig & sidebar customization', () {
    test(
      'honors custom tab order, hidden tabs, style, expanded, and labelMode',
      () {
        final store = PtiloSettingsStore(client: PtiloCoreClient());
        store.setValue('navigation.dockTabOrder', [
          'search',
          'ranking',
          'discover',
        ]);
        store.setValue('navigation.dockHiddenTabs', ['ranking', 'me']);
        store.setValue('navigation.dock.style', 'DOCKED_BOTTOM');
        store.setValue('navigation.sidebarExpanded', false);
        store.setValue('navigation.labelDisplayMode', 'selected');

        final config = PtiloDockConfig.fromSettings(store);
        expect(config.hasCustomOrder, isTrue);
        expect(config.visibleTabs.first, PtiloTab.search);
        expect(config.visibleTabs.contains(PtiloTab.ranking), isFalse);
        expect(config.visibleTabs.contains(PtiloTab.me), isFalse);
        expect(config.visibleTabs.contains(PtiloTab.discover), isTrue);
        expect(config.dockStyle, PtiloDockStyle.dockedBottom);
        expect(config.sidebarExpanded, isFalse);
        expect(config.labelDisplayMode, 'selected');
      },
    );

    test('never hides all tabs when dockHiddenTabs lists every tab', () {
      final store = PtiloSettingsStore(client: PtiloCoreClient());
      store.setValue('navigation.dockHiddenTabs', [
        for (final tab in PtiloTab.values) tab.name,
      ]);
      final config = PtiloDockConfig.fromSettings(store);
      expect(config.visibleTabs, isNotEmpty);
    });

    testWidgets(
      'PtiloNavigationShell renders visible tabs and omits hidden ones',
      (tester) async {
        tester.view.physicalSize = const Size(1280, 800);
        tester.view.devicePixelRatio = 1.0;
        addTearDown(tester.view.resetPhysicalSize);
        addTearDown(tester.view.resetDevicePixelRatio);

        final bubbles = WorkspaceBubbleController();
        addTearDown(bubbles.dispose);

        await tester.pumpWidget(
          MaterialApp(
            home: VenireResponsiveContainer(
              child: PtiloNavigationShell(
                activeTab: PtiloTab.search,
                visibleTabs: const [PtiloTab.search, PtiloTab.settings],
                hasCustomTabOrder: true,
                sidebarExpanded: true,
                bubbleController: bubbles,
                onTabSelect: (_) {},
                onToggleSidebarExpand: () {},
                onCustomizeNavigation: () {},
                onSelectBubble: (_) {},
                onDismissBubble: (_) {},
                body: const SizedBox.shrink(),
              ),
            ),
          ),
        );
        await tester.pumpAndSettle();

        expect(find.text(PtiloTab.search.label), findsOneWidget);
        expect(find.text(PtiloTab.settings.label), findsOneWidget);
        expect(find.text(PtiloTab.ranking.label), findsNothing);
      },
    );
  });

  group('PtiloWorkspaceController live search & local ranking sync', () {
    test('live mode has zero hardcoded Arknights/Ptilopsis placeholders', () {
      final transport = _FakeLiveRustTransport();
      final controller = PtiloWorkspaceController(
        client: PtiloCoreClient(transport: transport),
      );
      addTearDown(controller.dispose);

      expect(controller.searchHistory, isEmpty);
      expect(controller.pinnedKeywords, isEmpty);
      expect(controller.searchPresets, isEmpty);
      expect(controller.favoriteTags, isEmpty);
    });

    test('hydrates search history, presets, favorites, and local ranking from backend', () async {
      final transport = _FakeLiveRustTransport();
      final controller = PtiloWorkspaceController(
        client: PtiloCoreClient(transport: transport),
      );
      addTearDown(controller.dispose);

      await controller.hydrateSearchAndPresetsFromBackend();

      expect(controller.searchHistory, ['オリジナル', '風景']);
      expect(controller.pinnedKeywords, ['オリジナル']);
      expect(controller.searchPresets.length, 1);
      expect(controller.searchPresets.first.id, 'preset_real_1');
      expect(controller.favoriteTags, contains('厚塗り'));
      expect(controller.localRankingTotalCount, 1);
      expect(controller.localRankingItems.first.id, '90001');
    });

    test('setSearchDraft does not pollute searchHistory while setSearchQuery persists it', () async {
      final transport = _FakeLiveRustTransport();
      final controller = PtiloWorkspaceController(
        client: PtiloCoreClient(transport: transport),
      );
      addTearDown(controller.dispose);

      controller.setSearchDraft('f');
      controller.setSearchDraft('fr');
      controller.setSearchDraft('frieren');
      expect(controller.searchHistory, isEmpty);
      expect(
        transport.calls.where((e) => e.$1 == 'search.history.record'),
        isEmpty,
      );

      controller.setSearchQuery('frieren');
      expect(controller.searchHistory, ['frieren']);
      expect(
        transport.calls.any(
          (e) => e.$1 == 'search.history.record' && e.$2['term'] == 'frieren',
        ),
        isTrue,
      );

      await controller.toggleFavoriteTag('frieren');
      expect(controller.favoriteTags, contains('frieren'));
      expect(
        transport.calls.any(
          (e) => e.$1 == 'tags.favorites.toggle' && e.$2['tag'] == 'frieren',
        ),
        isTrue,
      );
    });

    testWidgets(
      'PtiloSyncSettingsPane refreshes search history, presets, and local ranking after sync.now and sync.import_zip',
      (tester) async {
        await tester.binding.setSurfaceSize(const Size(1100, 900));
        addTearDown(() => tester.binding.setSurfaceSize(null));

        final transport = _FakeLiveRustTransport()..syncedDataAvailable = false;
        final client = PtiloCoreClient(transport: transport);
        final controller = PtiloWorkspaceController(client: client);
        final store = PtiloSettingsStore(client: client);
        addTearDown(() {
          controller.dispose();
          store.dispose();
        });

        await tester.pumpWidget(
          MaterialApp(
            home: Scaffold(
              body: PtiloSyncSettingsPane(
                controller: controller,
                settingsStore: store,
              ),
            ),
          ),
        );
        await tester.pumpAndSettle();
        expect(controller.searchHistory, isEmpty);
        expect(controller.searchPresets, isEmpty);
        expect(controller.localRankingItems, isEmpty);

        final pane = find.byKey(const ValueKey('settings_pane_backup'));
        final paneScrollable = find
            .descendant(of: pane, matching: find.byType(Scrollable))
            .first;

        final syncNow = find.byKey(const ValueKey('sync_now_btn'));
        await tester.scrollUntilVisible(
          syncNow,
          300,
          scrollable: paneScrollable,
        );
        await tester.ensureVisible(syncNow);
        await tester.pumpAndSettle();
        await tester.tap(syncNow);
        await tester.pumpAndSettle();

        expect(controller.searchHistory, ['オリジナル', '風景']);
        expect(controller.pinnedKeywords, ['オリジナル']);
        expect(controller.searchPresets.map((p) => p.id), ['preset_real_1']);
        expect(controller.localRankingTotalCount, 1);
        expect(controller.localRankingItems.first.id, '90001');

        // Reset flag and verify ZIP import also triggers refreshLocalStateAfterSync
        transport.syncedDataAvailable = false;
        await controller.refreshLocalStateAfterSync();
        expect(controller.searchPresets, isEmpty);

        final importZipTile = find.byKey(
          const ValueKey('ptilo_sync_import_zip_tile'),
        );
        await tester.scrollUntilVisible(
          importZipTile,
          -300,
          scrollable: paneScrollable,
        );
        await Scrollable.ensureVisible(
          tester.element(importZipTile),
          alignment: 0.5,
        );
        await tester.pumpAndSettle();
        await tester.tap(
          find.ancestor(
            of: importZipTile,
            matching: find.byType(PtiloSegmentedTile),
          ),
        );
        await tester.pumpAndSettle();
        await tester.enterText(
          find.byKey(const ValueKey('ptilo_sync_path_dialog_input')),
          '/tmp/fake_cmp_backup.zip',
        );
        await tester.tap(
          find.byKey(const ValueKey('ptilo_sync_path_dialog_confirm')),
        );
        await tester.pumpAndSettle();

        expect(controller.searchHistory, ['オリジナル', '風景']);
        expect(controller.pinnedKeywords, ['オリジナル']);
        expect(controller.searchPresets.map((p) => p.id), ['preset_real_1']);
        expect(controller.localRankingItems.first.id, '90001');
      },
    );
  });

  group('Bottom dock auto-hide policy (Ptilo parity)', () {
    test('shouldShowPtiloBottomDock hides on detail, settings, workspace, and non-dock tabs', () {
      const dockTabs = [
        PtiloTab.recommend,
        PtiloTab.discover,
        PtiloTab.following,
        PtiloTab.me,
      ];
      expect(
        shouldShowPtiloBottomDock(
          activeTab: PtiloTab.discover,
          bottomDockTabs: dockTabs,
          hasModalDetail: false,
          isWorkspaceFocused: false,
          isQuickHubOpen: false,
          hideForExpandedBubbles: false,
        ),
        isTrue,
      );
      expect(
        shouldShowPtiloBottomDock(
          activeTab: PtiloTab.discover,
          bottomDockTabs: dockTabs,
          hasModalDetail: true,
          isWorkspaceFocused: false,
          isQuickHubOpen: false,
          hideForExpandedBubbles: false,
        ),
        isFalse,
      );
      expect(
        shouldShowPtiloBottomDock(
          activeTab: PtiloTab.settings,
          bottomDockTabs: [...dockTabs, PtiloTab.settings],
          hasModalDetail: false,
          isWorkspaceFocused: false,
          isQuickHubOpen: false,
          hideForExpandedBubbles: false,
        ),
        isFalse,
      );
      expect(
        shouldShowPtiloBottomDock(
          activeTab: PtiloTab.downloads,
          bottomDockTabs: dockTabs,
          hasModalDetail: false,
          isWorkspaceFocused: false,
          isQuickHubOpen: false,
          hideForExpandedBubbles: false,
        ),
        isFalse,
      );
      expect(
        shouldShowPtiloBottomDock(
          activeTab: PtiloTab.me,
          bottomDockTabs: dockTabs,
          hasModalDetail: false,
          isWorkspaceFocused: true,
          isQuickHubOpen: false,
          hideForExpandedBubbles: false,
        ),
        isFalse,
      );
      expect(
        shouldShowPtiloBottomDock(
          activeTab: PtiloTab.me,
          bottomDockTabs: dockTabs,
          hasModalDetail: false,
          isWorkspaceFocused: false,
          isQuickHubOpen: true,
          hideForExpandedBubbles: false,
        ),
        isFalse,
      );
      expect(
        shouldShowPtiloBottomDock(
          activeTab: PtiloTab.me,
          bottomDockTabs: dockTabs,
          hasModalDetail: false,
          isWorkspaceFocused: false,
          isQuickHubOpen: false,
          hideForExpandedBubbles: true,
        ),
        isFalse,
      );
    });

    testWidgets(
      'PtiloNavigationShell hides bottom dock when bottomDockVisible is false',
      (tester) async {
        tester.view.physicalSize = const Size(390, 800);
        tester.view.devicePixelRatio = 1.0;
        addTearDown(tester.view.resetPhysicalSize);
        addTearDown(tester.view.resetDevicePixelRatio);

        final bubbles = WorkspaceBubbleController();
        addTearDown(bubbles.dispose);

        Widget buildPhoneShell({required bool dockVisible}) => MaterialApp(
          home: VenireResponsiveContainer(
            child: PtiloNavigationShell(
              activeTab: PtiloTab.discover,
              sidebarExpanded: false,
              bottomDockVisible: dockVisible,
              bubbleController: bubbles,
              onTabSelect: (_) {},
              onToggleSidebarExpand: () {},
              onCustomizeNavigation: () {},
              onSelectBubble: (_) {},
              onDismissBubble: (_) {},
              body: const SizedBox.expand(),
            ),
          ),
        );

        await tester.pumpWidget(buildPhoneShell(dockVisible: true));
        await tester.pumpAndSettle();
        expect(
          find.text(PtiloTab.discover.label).hitTestable(),
          findsOneWidget,
        );

        await tester.pumpWidget(buildPhoneShell(dockVisible: false));
        await tester.pumpAndSettle();
        expect(find.text(PtiloTab.discover.label).hitTestable(), findsNothing);
      },
    );
  });
}
