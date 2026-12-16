import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_view.dart';
import 'package:ptilo_flutter/features/telegram/ptilo_telegram_page.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:ptilo_flutter/shell/ptilo_active_site_scope.dart';
import 'package:ptilo_flutter/shell/ptilo_direct_site_catalog.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_design_system/venire_design_system.dart';

import '../telegram_fixture.dart';

class _Dispatcher implements CapabilityDispatcher {
  @override
  Future<CapabilityResult> dispatch(CapabilityRequest request) async =>
      const CapabilityResult.ok(handledByModuleId: 'ptilo');
}

Future<void> settle(WidgetTester tester) async {
  await tester.pump();
  for (var i = 0; i < 10; i++) {
    await tester.pump(const Duration(milliseconds: 160));
  }
}

Future<TelegramFixture> open(
  WidgetTester tester,
  double width, {
  bool restore = false,
  bool signedIn = false,
}) async {
  tester.view.devicePixelRatio = 1;
  tester.view.physicalSize = Size(width, 890);
  addTearDown(tester.view.reset);
  final rpc = TelegramFixture();
  rpc.handlers['auth.status'] = (_) => {
    'authenticated': signedIn,
    'step': null,
  };
  rpc.handlers['chats.list'] = (_) => {
    'items': [
      {'id': -95, 'title': 'Tulip', 'kind': 'group'},
    ],
  };
  if (restore) {
    rpc.initialWorkspaces = {
      'activeWorkspaceId': 'telegram',
      'workspaces': [
        for (final w in PtiloWorkspaceDef.defaultPresets()) w.toJson(),
        PtiloWorkspaceDef.fromSiteTemplate(
          kPtiloQuickSiteTemplates.singleWhere((t) => t.id == 'telegram'),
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
  await settle(tester);
  return rpc;
}

Finder key(String name) => find.byKey(ValueKey(name));

void expectNoArtwork(TelegramFixture rpc) {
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
    testWidgets('Telegram switches as an independent site at $width', (
      tester,
    ) async {
      final mobile = width < 600;
      final rpc = await open(tester, width);
      final gallery = tester.element(find.byType(PtiloNavigationShell));
      final scope = PtiloWorkspaceSwitcherScope.maybeOf(gallery)!;
      final registry = scope.registry;
      final controller = scope.workspaceController;
      final entries = buildPtiloDirectSiteCatalog(
        registry: registry,
        workspaceController: controller,
      );
      expect(entries.take(5).map((e) => e.canonicalKey), [
        'pixiv',
        'pawchive',
        'danbooru',
        'yandere',
        'telegram',
      ]);
      expect(rpc.calls, isEmpty);
      controller.setSearchDraft('gallery');
      rpc.requests.clear();
      Future<void> select(String target) async {
        if (mobile) {
          await tester.tap(key('ptilo_workspace_switcher_anchor').first);
          await settle(tester);
          expect(key('venire_mobile_workspace_sheet'), findsOneWidget);
        }
        final entry = key(
          '${mobile ? 'venire_mobile_ws_card' : 'venire_sidebar_ws_quick'}_$target',
        );
        await tester.ensureVisible(entry);
        await settle(tester);
        await tester.tap(entry);
        await settle(tester);
      }

      if (!mobile) {
        expect(
          key('venire_sidebar_ws_quick_pawchive').hitTestable(),
          findsOneWidget,
        );
      }
      await select('site:telegram');
      final page = find.byType(PtiloTelegramPage);
      expect(page, findsOneWidget);
      expect(registry.activeWorkspaceId, 'telegram');
      expect(registry.activeWorkspace!.providers, isEmpty);
      expect(registry.activeWorkspace!.homeTabName, 'CHATS');
      expect(registry.activeWorkspace!.hasPluginHome, isFalse);
      expect(registry.activeWorkspace!.allowsTabName('recommend'), isFalse);
      expect(
        PtiloActiveSiteScope.of(tester.element(page)).sourceId,
        'telegram',
      );
      expect(rpc.calls.single.$1, 'auth.status');
      expectNoArtwork(rpc);
      if (!mobile) {
        final config = tester
            .widget<VenireSidebar>(find.byType(VenireSidebar))
            .workspaceConfig!;
        expect(config.activeWorkspaceId, 'telegram');
      }
      await tester.enterText(
        find.descendant(of: page, matching: find.byType(TextField)),
        'private',
      );
      await select('ptilo');
      expect(
        find.byType(PtiloTelegramPage, skipOffstage: false),
        findsOneWidget,
      );
      expect(find.byType(PtiloTelegramPage), findsNothing);
      expect(registry.activeWorkspaceId, 'ptilo');
      expect(tester.element(find.byType(PtiloNavigationShell)), same(gallery));
      expect(controller.searchQuery, 'gallery');
      expect(await registry.getSession('telegram'), {'home': 'CHATS'});
      await select('telegram');
      expect(
        rpc.requests.where((r) => r.$1 == 'workspace.upsert'),
        hasLength(1),
      );
      expect(find.text('private'), findsOneWidget);
      expect(rpc.calls, hasLength(1));
      await select('pawchive');
      expect(registry.activeWorkspaceId, 'pawchive');
      expect(tester.takeException(), isNull);
      await tester.pumpWidget(const SizedBox.shrink());
    });
  }

  testWidgets(
    'cold start restores chats without mounting gallery or refreshing artwork',
    (tester) async {
      final rpc = await open(tester, 400, restore: true);
      expect(find.byType(PtiloTelegramPage), findsOneWidget);
      expect(
        find.byType(PtiloNavigationShell, skipOffstage: false),
        findsNothing,
      );
      expect(rpc.calls.single.$1, 'auth.status');
      expectNoArtwork(rpc);
      await tester.pumpWidget(const SizedBox.shrink());
    },
  );

  testWidgets('restored desktop site has working chat and message navigation', (
    tester,
  ) async {
    final rpc = await open(tester, 1280, restore: true, signedIn: true);
    expect(find.text('Tulip'), findsOneWidget);
    final initialSidebar = tester.widget<VenireSidebar>(
      find.byType(VenireSidebar),
    );
    expect(
      initialSidebar.togglePlacement,
      VenireSidebarTogglePlacement.bottom,
    );
    expect(initialSidebar.showToggleLabelWhenExpanded, isTrue);
    expect(initialSidebar.onCustomize, isNotNull);
    await tester.tap(key('venire_sidebar_item_messages'));
    await settle(tester);
    expect(
      tester.widget<VenireSidebar>(find.byType(VenireSidebar)).selectedIndex,
      1,
    );
    expect(find.text('Tulip'), findsNothing);
    await tester.tap(key('venire_sidebar_item_settings'));
    await settle(tester);
    expect(
      tester.widget<VenireSidebar>(find.byType(VenireSidebar)).selectedIndex,
      3,
    );
    expect(find.byType(PtiloSettingsView), findsOneWidget);
    await tester.tap(key('venire_sidebar_item_chats'));
    await settle(tester);
    expect(find.text('Tulip'), findsOneWidget);
    expectNoArtwork(rpc);
    await tester.tap(key('venire_sidebar_ws_quick_pawchive'));
    await settle(tester);
    expect(find.byType(PtiloTelegramPage), findsNothing);
    final shell = tester.element(find.byType(PtiloNavigationShell));
    expect(PtiloActiveSiteScope.of(shell).workspaceId, 'pawchive');
    await tester.pumpWidget(const SizedBox.shrink());
  });
}
