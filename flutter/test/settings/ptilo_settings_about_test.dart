import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:package_info_plus/package_info_plus.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/core/ptilo_ui_strings_scope.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_outline_catalog.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_panes_system.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_panes_visual.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher_state.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_settings_kit/src/venire_settings_live_preview_painters.dart';
import 'package:venire_settings_kit/venire_settings_kit.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

class _Module implements VenireUiModule {
  _Module(String name)
    : descriptor = ModuleDescriptor(
        id: name.toLowerCase(),
        displayName: name,
        summary: name,
        capabilities: const {},
      );
  @override
  final ModuleDescriptor descriptor;
  @override
  IconData get icon => Icons.apps;
  @override
  dynamic noSuchMethod(Invocation invocation) => super.noSuchMethod(invocation);
}

Finder _key(String name) => find.byKey(ValueKey(name));

Future<List<String>> _pump(
  WidgetTester tester,
  PtiloSettingSection section,
  double width, {
  bool unified = true,
}) async {
  tester.view.physicalSize = Size(width, 890);
  tester.view.devicePixelRatio = 1;
  addTearDown(tester.view.reset);
  final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
  final controller = PtiloWorkspaceController(client: client);
  final registry = PtiloWorkspaceRegistryController(client: client);
  final store = PtiloSettingsStore(client: client);
  final switches = <String>[];
  final shell = VenireShellController(
    modules: [if (unified) _Module('Rossi'), _Module('Ptilo')],
    activeModuleId: 'ptilo',
    statusOf: (_) => ModuleStatus.ready,
    switchToModule: (id) async => switches.add('module.$id'),
    themeMode: ThemeMode.light,
    preset: VenirePalettePreset.values.first,
    setThemeMode: (_) {},
    setPreset: (_) {},
  );
  addTearDown(shell.dispose);
  addTearDown(controller.dispose);
  addTearDown(registry.dispose);
  addTearDown(store.dispose);
  Widget page = section == PtiloSettingSection.about
      ? PtiloSystemSettingsDetailPane(
          controller: controller,
          settingsStore: store,
          section: section,
        )
      : PtiloVisualSettingsDetailPane(
          controller: controller,
          settingsStore: store,
          section: section,
          sidebarExpanded: false,
          onToggleSidebarExpanded: () {},
        );
  if (unified) {
    page = VenireHostSettings(
      builder: (_) => const Text('Startup', key: ValueKey('host_startup')),
      child: page,
    );
  }
  await tester.pumpWidget(
    TranslationProvider(
      child: MaterialApp(
        theme: VenireTheme.build(brightness: Brightness.light),
        home: PtiloUiStringsScope(
          child: VenireShellScope(
            controller: shell,
            child: PtiloWorkspaceSwitcherScope(
              registry: registry,
              workspaceController: controller,
              onSwitchWorkspace: (id) async {
                switches.add('workspace.$id');
                await registry.switchTo(id);
              },
              onWorkspaceSwitched: (_) async {},
              child: Scaffold(body: page),
            ),
          ),
        ),
      ),
    ),
  );
  await tester.pumpAndSettle();
  return switches;
}

void main() {
  setUp(() {
    PackageInfo.setMockInitialValues(
      appName: 'Ptilo',
      packageName: 'org.ptilo',
      version: '2.3.4',
      buildNumber: '321',
      buildSignature: '',
    );
  });

  for (final width in [360.0, 634.0, 974.0]) {
    testWidgets(
      'About shows the installed version, credits and license at $width',
      (tester) async {
        await _pump(tester, PtiloSettingSection.about, width);
        expect(find.text('v2.3.4 · #321'), findsOneWidget);
        expect(_key('ptilo_about_runtime'), findsOneWidget);
        expect(_key('host_startup'), findsNothing);
        expect(_key('ptilo_navigation_workspaces'), findsNothing);
        expect(_key('ptilo_settings_workspace_card'), findsNothing);
        expect(_key('ptilo_settings_switch_rossi'), findsNothing);
        final tomato = tester.getTopLeft(_key('ptilo_about_nsh07/Tomato'));
        final shaft = tester.getTopLeft(
          _key('ptilo_about_CeuiLiSA/Pixiv-Shaft'),
        );
        expect(
          shaft.dy,
          width < 600 ? greaterThan(tomato.dy) : equals(tomato.dy),
        );
        expect(tester.takeException(), isNull);
        await tester.tap(_key('about_open_license_sheet'));
        await tester.pumpAndSettle();
        expect(_key('ptilo_license_bottom_sheet'), findsOneWidget);
        expect(tester.takeException(), isNull);
      },
    );

    testWidgets(
      'Navigation links live workspace and module controls at $width',
      (tester) async {
        final switches = await _pump(
          tester,
          PtiloSettingSection.navigation,
          width,
        );
        final workspace = _key('ptilo_navigation_workspaces');
        final venire = _key('ptilo_navigation_venire');
        final stage = _key('navigation_live_stage');
        final pill = find.descendant(
          of: stage,
          matching: find.byType(PtiloMobileWorkspacePill),
        );
        final strip = find.descendant(
          of: stage,
          matching: find.byType(VenireWorkspaceSwitcherWidget),
        );
        expect(pill, findsOneWidget);
        expect(strip, findsOneWidget);
        expect(
          tester.getBottomLeft(strip).dy,
          lessThan(tester.getTopLeft(pill).dy),
        );
        final paint = _key('venire-preview-leads');
        final painter =
            tester.widget<CustomPaint>(paint).painter!
                as VenirePreviewLeadPainter;
        final origin = tester.getTopLeft(paint);
        final cards = tester
            .renderObjectList<RenderBox>(
              find.byWidgetPredicate(
                (w) =>
                    w.key is ValueKey<String> &&
                    (w.key! as ValueKey<String>).value.startsWith(
                      'venire-preview-grid-item-',
                    ),
              ),
            )
            .map(
              (box) => (box.localToGlobal(Offset.zero) - origin & box.size)
                  .deflate(0.5),
            )
            .toList();
        for (final entry in PtiloNavigationEntry.values) {
          final target = find.byWidgetPredicate(
            (w) => w is VenirePreviewTarget && w.id == entry.id,
          );
          final card = _key('venire-preview-grid-item-${entry.id}');
          final isWorkspace = entry == PtiloNavigationEntry.workspaces;
          expect(
            find.descendant(of: target, matching: isWorkspace ? pill : strip),
            findsOneWidget,
          );
          expect(
            find.descendant(
              of: card,
              matching: isWorkspace ? workspace : venire,
            ),
            findsOneWidget,
          );
          final lead = painter.leads.singleWhere((lead) => lead.id == entry.id);
          expect(lead.isOrphan, isFalse);
          expect(
            tester.getRect(target).inflate(1).contains(origin + lead.from),
            isTrue,
          );
          expect(
            tester.getRect(card).inflate(1).contains(origin + lead.to),
            isTrue,
          );
          if (width <= 634) {
            expect(lead.railX, isNotNull);
            final metric = lead.path().computeMetrics().single;
            for (var d = 0.0; d < metric.length; d += 1) {
              final point = metric.getTangentForOffset(d)!.position;
              expect(
                cards.any((rect) => rect.contains(point)),
                isFalse,
                reason: '${entry.id} crossed a settings card at $point',
              );
            }
          }
        }
        Future<void> tapVisible(Finder finder) async {
          await tester.ensureVisible(finder);
          await tester.pumpAndSettle();
          await tester.tap(finder);
          await tester.pumpAndSettle();
        }

        expect(_key('host_startup'), findsNothing);
        await tapVisible(workspace);
        expect(_key('settings_ws_manage_btn'), findsOneWidget);
        expect(_key('settings_ws_open_portal_btn'), findsOneWidget);
        await tapVisible(_key('settings_ws_tile_pawchive'));
        expect(switches, ['workspace.pawchive']);
        final registry = tester.widget<PtiloMobileWorkspacePill>(pill).registry;
        expect(registry.activeWorkspaceId, 'pawchive');
        final name = registry.activeWorkspace!.name;
        expect(
          find.descendant(of: pill, matching: find.text(name)),
          findsOneWidget,
        );
        expect(
          find.descendant(of: workspace, matching: find.text(name)),
          findsOneWidget,
        );
        await tapVisible(venire);
        expect(_key('ptilo_settings_workspace_card'), findsNothing);
        expect(_key('host_startup'), findsOneWidget);
        await tapVisible(_key('ptilo_settings_switch_rossi'));
        expect(switches, ['workspace.pawchive', 'module.rossi']);
        expect(tester.takeException(), isNull);
      },
    );
  }
  testWidgets('Both preview controls switch directly on mobile', (
    tester,
  ) async {
    final switches = await _pump(tester, PtiloSettingSection.navigation, 400);
    final pill = find.byType(PtiloMobileWorkspacePill);
    await tester.tap(pill);
    await tester.pumpAndSettle();
    expect(_key('venire_mobile_workspace_sheet'), findsOneWidget);
    final site = _key('venire_mobile_ws_card_pawchive');
    await tester.ensureVisible(site);
    await tester.pumpAndSettle();
    await tester.tap(site);
    await tester.pumpAndSettle();
    expect(switches, ['workspace.pawchive']);
    expect(_key('ptilo_settings_workspace_card'), findsNothing);
    expect(
      tester.widget<PtiloMobileWorkspacePill>(pill).registry.activeWorkspaceId,
      'pawchive',
    );
    final strip = find.byType(VenireWorkspaceSwitcherWidget);
    expect(
      tester.widget<VenireWorkspaceSwitcherWidget>(strip).activeWorkspaceId,
      'ptilo',
    );
    await tester.tap(_key('venire_ws_widget_pill_rossi'));
    await tester.pumpAndSettle();
    expect(switches, ['workspace.pawchive', 'module.rossi']);
    expect(_key('host_startup'), findsNothing);
    expect(tester.takeException(), isNull);
  });

  testWidgets(
    'Search directs workspace and startup hits to their navigation entries',
    (tester) async {
      await _pump(tester, PtiloSettingSection.navigation, 634);
      for (final query in ['workspace', 'Venire', 'Rossi', 'startup']) {
        final hits = ptiloSearchSettings(
          tester.element(_key('ptilo_navigation_workspaces')),
          query,
        );
        expect(
          hits.map((e) => e.categoryId),
          isNot(contains(PtiloSettingSection.about)),
        );
        final hit = hits.firstWhere(
          (e) =>
              e.categoryId == PtiloSettingSection.navigation &&
              e.sectionId != null,
        );
        requestVenireSettingSectionJump(
          pageId: hit.categoryId.name,
          sectionId: hit.sectionId!,
        );
        await tester.pumpAndSettle();
        expect(
          _key(
            query == 'workspace'
                ? 'ptilo_settings_workspace_card'
                : 'host_startup',
          ),
          findsOneWidget,
        );
      }
      expect(tester.takeException(), isNull);
    },
  );
  testWidgets('Standalone hides the Venire module and startup controls', (
    tester,
  ) async {
    await _pump(tester, PtiloSettingSection.navigation, 360, unified: false);
    expect(_key('ptilo_navigation_workspaces'), findsOneWidget);
    expect(_key('ptilo_navigation_venire'), findsNothing);
    expect(find.byType(VenireWorkspaceSwitcherWidget), findsNothing);
    expect(find.byType(PtiloMobileWorkspacePill), findsOneWidget);
    expect(_key('host_startup'), findsNothing);
    expect(tester.takeException(), isNull);
  });
}
