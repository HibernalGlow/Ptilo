import 'dart:convert';
import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_dock_customization_dialog.dart';
import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher_state.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

const _quickHub = PtiloSidebarActionIds.quickHub;
const _customizeNav = PtiloSidebarActionIds.customizeNavigation;
final _navigation = <String, Object>{
  'dockTabOrder': const ['me', _quickHub, 'discover', 'recommend'],
  'dockHiddenTabs': [
    for (final tab in PtiloTab.values)
      if (!const {'me', 'discover', 'recommend'}.contains(tab.name)) tab.name,
  ],
  'desktopActionIds': const <String>[],
  'mobileDockTabOrder': const ['discover', _quickHub, 'recommend'],
  'mobileDockHiddenTabs': const ['me', 'following'],
  'mobileActionIds': const [_customizeNav],
  'sidebarExpanded': false,
};

void _expectRestored(PtiloSettingsStore store) {
  final config = PtiloDockConfig.fromSettings(store);
  expect(config.mainEntryIds, _navigation['dockTabOrder']);
  expect(config.desktopActionIds, isEmpty);
  expect(config.sidebarExpanded, isFalse);
  expect(config.mobileVisibleTabs, [PtiloTab.discover, PtiloTab.recommend]);
  expect(resolvePtiloMobileActionIds(store), [_customizeNav]);
}

void main() {
  testWidgets(
    'site background modes survive restart independently of the icon switch',
    (tester) async {
      tester.view.devicePixelRatio = 1;
      tester.view.physicalSize = const Size(360, 800);
      addTearDown(tester.view.resetDevicePixelRatio);
      addTearDown(tester.view.resetPhysicalSize);
      const site = PtiloWorkspaceDef(id: 'sample', name: 'Sample');
      final snapshot = <String, Object?>{
        'navigation': <String, Object>{
          'siteDockLayouts': {
            'sample': {'extra': 42},
            'other': {'extra': 17},
          },
        },
      };
      Future<PtiloSettingsStore> restart() async {
        final store = PtiloSettingsStore(
          client: PtiloCoreClient(transport: _SnapshotTransport(snapshot)),
        );
        addTearDown(store.dispose);
        await store.hydrate();
        return store;
      }

      Future<void> open(
        PtiloSettingsStore store, {
        PtiloWorkspaceDef? workspace,
      }) async {
        await tester.pumpWidget(
          MaterialApp(
            theme: VenireTheme.build(
              brightness: Brightness.light,
              preset: VenirePalettePreset.energy,
            ),
            home: const Scaffold(body: SizedBox.expand()),
          ),
        );
        showPtiloDockCustomizationDialog(
          tester.element(find.byType(Scaffold)),
          settingsStore: store,
          workspace: workspace,
        );
        await tester.pumpAndSettle();
      }

      Future<void> tap(String key) async {
        await tester.tap(find.byKey(ValueKey(key)));
        await tester.pumpAndSettle();
      }

      Future<void> save() async {
        await tester.tap(
          find.widgetWithText(FilledButton, t.ptilo.nav_customize_save),
        );
        await tester.pumpAndSettle();
        expect(find.byType(VenireNavigationCustomizationDialog), findsNothing);
      }

      final first = await restart();
      expect(PtiloDockConfig.fromSettings(first).layeredIcons, isFalse);
      expect(
        PtiloTab.values.every((tab) => !tab.defaultLayers.overlap),
        isTrue,
      );
      await open(first);
      await tap('desktop/layers/recommend');
      await tap('layers/shape/arch');
      await tap('layers/randomOnSelect');
      await tap('layers/done');
      await tap('navigation/layeredIcons');
      await save();
      final second = await restart();
      expect(PtiloDockConfig.fromSettings(second).layeredIcons, isTrue);
      expect(
        PtiloDockConfig.fromSettings(second).layers['recommend']!.overlap,
        isFalse,
      );
      final randomized = PtiloDockConfig.fromSettings(second)
          .layers['recommend']!;
      expect(randomized.randomOnSelect, isTrue);
      await open(second, workspace: site);
      await tester.tap(find.text(t.ptilo.nav_customize_mobile_tab));
      await tester.pumpAndSettle();
      await tap('mobile/layers/recommend');
      await tap('layers/double');
      await tap('layers/front');
      await tap('layers/shape/oval');
      await tap('layers/done');
      await tap('navigation/layeredIcons');
      await save();
      final third = await restart();
      final global = PtiloDockConfig.fromSettings(third);
      final scoped = PtiloDockConfig.fromSettings(third, workspace: site);
      expect(global.layeredIcons, isFalse);
      expect(scoped.layeredIcons, isFalse);
      expect(global.layers['recommend'], randomized);
      expect(global.layers['recommend']!.overlap, isFalse);
      expect(scoped.layers['recommend']!.front, M3EShapeKind.oval);
      expect(scoped.layers['recommend']!.overlap, isTrue);
      expect(scoped.layers['recommend']!.randomOnSelect, isFalse);
      final saved =
          jsonDecode(third.stringValue(kPtiloSiteDockLayoutsKey, '')) as Map;
      expect(saved['sample']['extra'], 42);
      expect(saved['other']['extra'], 17);
    },
  );

  test(
    'cold hydrate restores typed arrays and explicit empty shortcuts',
    () async {
      final transport = _SnapshotTransport({'navigation': Map.of(_navigation)});
      final store = PtiloSettingsStore(
        client: PtiloCoreClient(transport: transport),
      );
      addTearDown(store.dispose);
      await store.hydrate();
      _expectRestored(store);
    },
  );

  testWidgets(
    'failed save keeps the draft; successful retry restores the rendered sidebar',
    (tester) async {
      tester.view.devicePixelRatio = 1;
      tester.view.physicalSize = const Size(1280, 900);
      addTearDown(tester.view.resetDevicePixelRatio);
      addTearDown(tester.view.resetPhysicalSize);
      final snapshot = <String, Object?>{'navigation': Map.of(_navigation)};
      final transport = _SnapshotTransport(snapshot)..failWrite = true;
      final store = PtiloSettingsStore(
        client: PtiloCoreClient(transport: transport),
      );
      addTearDown(store.dispose);
      await store.hydrate();
      final bubbles = WorkspaceBubbleController();
      addTearDown(bubbles.dispose);

      Widget app(PtiloSettingsStore settings) {
        final config = PtiloDockConfig.fromSettings(settings);
        return TranslationProvider(
          child: MaterialApp(
            theme: VenireTheme.build(brightness: Brightness.light),
            home: VenireResponsiveContainer(
              child: Builder(
                builder: (context) => PtiloNavigationShell(
                  activeTab: PtiloTab.recommend,
                  sidebarExpanded: config.sidebarExpanded,
                  bubbleController: bubbles,
                  visibleTabs: config.visibleTabs,
                  hasCustomTabOrder: config.hasCustomOrder,
                  mainEntryIds: config.mainEntryIds,
                  bottomActionIds: config.desktopActionIds,
                  onTabSelect: (_) {},
                  onToggleSidebarExpand: () {},
                  onCustomizeNavigation: () => showPtiloDockCustomizationDialog(
                    context,
                    settingsStore: settings,
                  ),
                  onSelectBubble: (_) {},
                  onDismissBubble: (_) {},
                  body: const SizedBox.expand(),
                ),
              ),
            ),
          ),
        );
      }

      await tester.pumpWidget(app(store));
      await tester.pumpAndSettle();
      await tester.tap(find.byTooltip(t.ptilo.nav_action_customize));
      await tester.pumpAndSettle();
      final discover = find.byKey(const ValueKey('desktop/main/discover'));
      await tester.tap(
        find.descendant(
          of: discover,
          matching: find.byTooltip(t.ptilo.nav_customize_hide),
        ),
      );
      await tester.pumpAndSettle();
      expect(discover, findsNothing);
      final save = find.widgetWithText(
        FilledButton,
        t.ptilo.nav_customize_save,
      );
      await tester.tap(save);
      await tester.pumpAndSettle();
      final dialog = find.byType(VenireNavigationCustomizationDialog);
      expect(dialog, findsOneWidget);
      expect(discover, findsNothing);
      expect(find.text(t.ptilo.nav_customize_save_failed), findsOneWidget);
      _expectRestored(store);

      transport.failWrite = false;
      await tester.tap(save);
      await tester.pumpAndSettle();
      expect(dialog, findsNothing);
      final restarted = PtiloSettingsStore(
        client: PtiloCoreClient(transport: _SnapshotTransport(snapshot)),
      );
      addTearDown(restarted.dispose);
      await restarted.hydrate();
      await tester.pumpWidget(app(restarted));
      await tester.pumpAndSettle();
      final sidebar = tester.widget<VenireSidebar>(find.byType(VenireSidebar));
      expect(sidebar.destinations.map((entry) => entry.id), [
        'me',
        _quickHub,
        'recommend',
      ]);
      expect(sidebar.actions, isEmpty);
      expect(sidebar.expanded, isFalse);
      expect(resolvePtiloMobileActionIds(restarted), [_customizeNav]);
      await tester.tap(find.byTooltip(t.ptilo.nav_action_customize));
      await tester.pumpAndSettle();
      await tester.tap(find.text(t.ptilo.nav_customize_mobile_tab));
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('mobile/main/$_quickHub')),
        findsOneWidget,
      );
      expect(
        find.byKey(const ValueKey('mobile/actions/$_customizeNav')),
        findsOneWidget,
      );
    },
  );

  final daemon = Platform.environment['VENIRE_PTILO_TEST_DAEMON'];
  test(
    'navigation survives restarting the Kotlin Room compatibility daemon',
    () async {
      final home = await Directory.systemTemp.createTemp('ptilo-sidebar-room-');
      addTearDown(() => home.delete(recursive: true));
      PtiloSettingsStore launch() {
        final transport = PtiloNdjsonDaemonTransport(
          executable: daemon!,
          arguments: [],
          environment: {'JAVA_TOOL_OPTIONS': '-Duser.home=${home.path}'},
        );
        final store = PtiloSettingsStore(
          client: PtiloCoreClient(transport: transport),
        );
        addTearDown(transport.disconnect);
        addTearDown(store.dispose);
        return store;
      }

      final first = launch();
      await first.hydrate();
      expect(
        resolvePtiloDesktopActionIds(first),
        kDefaultPtiloDesktopActionIds,
      );
      final backup = jsonDecode(await first.exportFullJson()) as Map;
      final extensions = backup['ptiloExtensions'] as Map;
      extensions['sidebarExpanded'] = true;
      extensions['tabOrders'] = {
        'cmp-existing': ['a', 'b'],
      };
      expect(await first.importFullJson(jsonEncode(backup)), isTrue);
      expect(PtiloDockConfig.fromSettings(first).sidebarExpanded, isTrue);
      expect(
        await first.setValues({
          for (final entry in _navigation.entries)
            'navigation.${entry.key}': entry.value,
        }),
        isTrue,
        reason: first.lastError,
      );
      await first.client.disconnect();

      final restarted = launch();
      await restarted.hydrate();
      _expectRestored(restarted);
      final persisted = jsonDecode(await restarted.exportFullJson()) as Map;
      expect(persisted['ptiloExtensions']['tabOrders']['cmp-existing'], [
        'a',
        'b',
      ]);
    },
    skip: daemon == null
        ? 'Set VENIRE_PTILO_TEST_DAEMON to the installed JVM bridge'
        : false,
  );
}

/// Emulates settings.export's JSON shape; unlike flat Kv doubles, lists are
/// emitted as JSON arrays even though settings.set accepts a string payload.
final class _SnapshotTransport implements PtiloCoreTransport {
  _SnapshotTransport(this.snapshot);

  final Map<String, Object?> snapshot;
  bool failWrite = false;

  @override
  bool get isConnected => true;
  @override
  String get transportName => 'snapshot-test';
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
    if (method == 'settings.export') return ok({'json': jsonEncode(snapshot)});
    if (method == 'settings.set') {
      if (failWrite) {
        return PtiloBridgeResponse(
          id: method,
          ok: true,
          result: {
            'ok': false,
            'error': {'code': 'INTERNAL'},
          },
        );
      }
      final field = (params['key']! as String).split('.').last;
      (snapshot['navigation']! as Map<String, Object>)[field] =
          jsonDecode(params['value']! as String) as Object;
    }
    return ok();
  }
}
