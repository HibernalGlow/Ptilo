import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_view.dart';
import 'package:ptilo_flutter/features/x/ptilo_x_page.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:ptilo_flutter/shell/ptilo_active_site_scope.dart';
import 'package:ptilo_flutter/shell/ptilo_direct_site_catalog.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_design_system/venire_design_system.dart';

import '../x_fixture.dart';

class _Dispatcher implements CapabilityDispatcher {
  @override
  Future<CapabilityResult> dispatch(CapabilityRequest request) async =>
      const CapabilityResult.ok(handledByModuleId: 'ptilo');
}

Future<void> _settle(WidgetTester tester) async {
  await tester.pump();
  for (var i = 0; i < 10; i++) {
    await tester.pump(const Duration(milliseconds: 160));
  }
}

Future<XFixture> _open(
  WidgetTester tester,
  double width, {
  bool restore = false,
  bool authenticated = false,
  bool available = false,
}) async {
  const secureChannel = MethodChannel(
    'plugins.it_nomads.com/flutter_secure_storage',
  );
  TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
      .setMockMethodCallHandler(secureChannel, (_) async => null);
  addTearDown(() {
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .setMockMethodCallHandler(secureChannel, null);
  });
  tester.view.devicePixelRatio = 1;
  tester.view.physicalSize = Size(width, 890);
  addTearDown(tester.view.reset);
  final rpc = XFixture(authenticated: authenticated, available: available);
  if (restore) {
    rpc.initialWorkspaces = {
      'activeWorkspaceId': 'x',
      'workspaces': [
        for (final w in PtiloWorkspaceDef.defaultPresets()) w.toJson(),
        PtiloWorkspaceDef.fromSiteTemplate(
          kPtiloQuickSiteTemplates.singleWhere((t) => t.id == 'x'),
        ).toJson(),
      ],
    };
  }
  await tester.pumpWidget(
    TranslationProvider(
      child: MaterialApp(
        theme: VenireTheme.build(
          brightness: Brightness.light,
          preset: VenirePalettePreset.ptiloSage,
        ),
        home: PtiloInteractiveWorkspace(
          dispatcher: _Dispatcher(),
          client: rpc.client,
          embedded: width == 400,
        ),
      ),
    ),
  );
  await _settle(tester);
  return rpc;
}

Finder _key(String name) => find.byKey(ValueKey(name));

Finder _xSidebar() => find.byWidgetPredicate(
  (widget) =>
      widget is VenireSidebar &&
      widget.destinations.any((destination) => destination.id == 'home') &&
      widget.destinations.any((destination) => destination.id == 'following'),
);

Finder _xSidebarItem(String id) =>
    find.descendant(of: _xSidebar(), matching: _key('venire_sidebar_item_$id'));

void _expectNoArtwork(XFixture rpc) {
  expect(
    rpc.requests
        .map((r) => r.$1)
        .where(
          (m) => RegExp(
            r'^(feed|booru|ranking|recommendation|spotlight|novel|pawchive)\.|^search\.(illustrations|users|novels)',
          ).hasMatch(m),
        ),
    isEmpty,
  );
}

void main() {
  for (final width in [360.0, 400.0, 1280.0]) {
    testWidgets('X switches as an independent site at $width', (tester) async {
      final mobile = width < 600;
      final rpc = await _open(tester, width);
      final gallery = tester.element(find.byType(PtiloNavigationShell));
      final scope = PtiloWorkspaceSwitcherScope.maybeOf(gallery)!;
      final registry = scope.registry;
      final controller = scope.workspaceController;
      final entries = buildPtiloDirectSiteCatalog(
        registry: registry,
        workspaceController: controller,
      );
      expect(entries.take(6).map((e) => e.canonicalKey), [
        'pixiv',
        'pawchive',
        'danbooru',
        'yandere',
        'telegram',
        'x',
      ]);
      expect(rpc.calls, isEmpty);
      controller.setSearchDraft('gallery');
      rpc.requests.clear();

      Future<void> select(String target) async {
        if (mobile) {
          await tester.tap(_key('ptilo_workspace_switcher_anchor').first);
          await _settle(tester);
          expect(_key('venire_mobile_workspace_sheet'), findsOneWidget);
        }
        final entry = _key(
          '${mobile ? 'venire_mobile_ws_card' : 'venire_sidebar_ws_quick'}_$target',
        );
        await tester.ensureVisible(entry);
        await _settle(tester);
        await tester.tap(entry);
        await _settle(tester);
      }

      await select('site:x');
      final page = find.byType(PtiloXPage);
      expect(page, findsOneWidget);
      expect(registry.activeWorkspaceId, 'x');
      expect(registry.activeWorkspace!.providers, isEmpty);
      expect(registry.activeWorkspace!.homeTabName, 'FEED');
      expect(registry.activeWorkspace!.hasPluginHome, isFalse);
      expect(registry.activeWorkspace!.allowsTabName('recommend'), isFalse);
      expect(PtiloActiveSiteScope.of(tester.element(page)).sourceId, 'x');
      expect(rpc.calls.map((c) => c.$1), ['capabilities']);
      expect(_key('x_degraded_banner'), findsOneWidget);
      _expectNoArtwork(rpc);

      if (!mobile) {
        final config = tester
            .widget<VenireSidebar>(find.byType(VenireSidebar))
            .workspaceConfig!;
        expect(config.activeWorkspaceId, 'x');
      }

      await tester.dragUntilVisible(
        _key('x_cookie_json_input'),
        find.byType(ListView).last,
        const Offset(0, -240),
      );
      await _settle(tester);
      await tester.enterText(_key('x_cookie_json_input'), 'private-cookie');
      await select('ptilo');
      expect(find.byType(PtiloXPage, skipOffstage: false), findsOneWidget);
      expect(find.byType(PtiloXPage), findsNothing);
      expect(registry.activeWorkspaceId, 'ptilo');
      expect(tester.element(find.byType(PtiloNavigationShell)), same(gallery));
      expect(controller.searchQuery, 'gallery');
      expect(await registry.getSession('x'), {'home': 'FEED'});

      await select('x');
      expect(
        rpc.requests.where((r) => r.$1 == 'workspace.upsert'),
        hasLength(1),
      );
      expect(find.text('private-cookie'), findsOneWidget);
      expect(rpc.calls.map((c) => c.$1), ['capabilities']);

      await select('pawchive');
      expect(registry.activeWorkspaceId, 'pawchive');
      expect(tester.takeException(), isNull);
      await tester.pumpWidget(const SizedBox.shrink());
    });
  }

  testWidgets(
    'cold start restores X without mounting gallery or refreshing artwork',
    (tester) async {
      final rpc = await _open(tester, 400, restore: true);
      expect(find.byType(PtiloXPage), findsOneWidget);
      expect(
        find.byType(PtiloNavigationShell, skipOffstage: false),
        findsNothing,
      );
      expect(rpc.calls.map((c) => c.$1), ['capabilities']);
      _expectNoArtwork(rpc);
      await tester.pumpWidget(const SizedBox.shrink());
    },
  );

  testWidgets('restored desktop X site switches sidebar sections and sites', (
    tester,
  ) async {
    final rpc = await _open(
      tester,
      1280,
      restore: true,
      authenticated: true,
      available: false,
    );
    expect(_key('x_degraded_banner'), findsOneWidget);
    final initialSidebar = tester.widget<VenireSidebar>(_xSidebar());
    expect(
      initialSidebar.togglePlacement,
      VenireSidebarTogglePlacement.bottom,
    );
    expect(initialSidebar.showToggleLabelWhenExpanded, isTrue);
    expect(initialSidebar.onCustomize, isNotNull);
    await tester.tap(_xSidebarItem('search'));
    await _settle(tester);
    expect(tester.widget<VenireSidebar>(_xSidebar()).selectedIndex, 2);
    expect(_key('x_search_query_input'), findsOneWidget);
    await tester.tap(_xSidebarItem('overview'));
    await _settle(tester);
    expect(tester.widget<VenireSidebar>(_xSidebar()).selectedIndex, 6);
    await tester.tap(_xSidebarItem('settings'));
    await _settle(tester);
    expect(tester.widget<VenireSidebar>(_xSidebar()).selectedIndex, 7);
    expect(find.byType(PtiloSettingsView), findsOneWidget);
    _expectNoArtwork(rpc);
    await tester.tap(_key('venire_sidebar_ws_quick_pawchive'));
    await _settle(tester);
    expect(find.byType(PtiloXPage), findsNothing);
    final shell = tester.element(find.byType(PtiloNavigationShell));
    expect(PtiloActiveSiteScope.of(shell).workspaceId, 'pawchive');
    await tester.pumpWidget(const SizedBox.shrink());
  });
}
