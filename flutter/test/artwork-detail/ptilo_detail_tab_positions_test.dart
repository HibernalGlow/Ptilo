import 'dart:convert';

import 'package:flutter/gestures.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_and_workspace_views.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_illust_modes.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_live_host.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_toolbar_config.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_side_detail/venire_side_detail.dart';

void main() {
  test(
    'legacy settings, context overrides and hidden tab slot survive reload',
    () {
      for (final value in [null, 'unknown']) {
        expect(
          PtiloDetailZoneConfig.fromJson({'tabsMode': value}).tabsMode,
          PtiloDetailTabsMode.inline,
        );
      }
      const cfg = PtiloDetailZoneConfig(tabsMode: PtiloDetailTabsMode.module);
      final order = cfg.normalizedModuleOrder();
      order.insert(2, order.removeAt(0));
      final hidden = cfg
          .reorderModules(order)
          .copyWith(tabsMode: PtiloDetailTabsMode.hover);
      final edited = hidden.reorderModules(
        hidden.normalizedModuleOrder().reversed.toList(),
      );
      final saved = PtiloDetailCustomization.empty.withContextOverride(
        'artist',
        edited,
      );
      final restored = PtiloDetailCustomization.fromJson(
        jsonDecode(jsonEncode(saved.toJson())),
      );
      final artist = restored.resolveForContext('artist');
      expect(restored.defaultConfig.tabsMode, PtiloDetailTabsMode.inline);
      expect(artist.tabsMode, PtiloDetailTabsMode.hover);
      expect(
        artist.normalizedModuleOrder(),
        isNot(contains(PtiloDetailModuleIds.tabs)),
      );
      expect(
        artist
            .copyWith(tabsMode: PtiloDetailTabsMode.module)
            .normalizedModuleOrder()[2],
        PtiloDetailModuleIds.tabs,
      );
    },
  );

  test('tab style and width persist per scope with safe fallbacks', () {
    for (final value in [null, 'unknown']) {
      final cfg = PtiloDetailZoneConfig.fromJson({
        'tabsStyle': value,
        'tabsMaxWidth': value,
      });
      expect(cfg.tabsStyle, PtiloDetailTabsStyle.standard);
      expect(cfg.tabsMaxWidth, PtiloDetailZoneConfig.defaultTabsMaxWidth);
    }
    final saved = PtiloDetailCustomization.empty.withContextOverride(
      'artist',
      const PtiloDetailZoneConfig(
        tabsStyle: PtiloDetailTabsStyle.coverOnly,
        tabsMaxWidth: 240,
      ),
    );
    final restored = PtiloDetailCustomization.fromJson(
      jsonDecode(jsonEncode(saved.toJson())),
    );
    final artist = restored.resolveForContext('artist');
    expect(artist.tabsStyle, PtiloDetailTabsStyle.coverOnly);
    expect(artist.tabsMaxWidth, 240);
    expect(restored.defaultConfig.tabsStyle, PtiloDetailTabsStyle.standard);
    expect(
      artist.copyWith(tabsMaxWidth: 900).effectiveTabsMaxWidth,
      PtiloDetailZoneConfig.maxTabsMaxWidth,
    );
  });

  testWidgets('artist workspace detail tabs render artwork covers', (
    tester,
  ) async {
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = const Size(1280, 890);
    addTearDown(tester.view.reset);
    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final controller = PtiloWorkspaceController(client: client);
    final store = PtiloSettingsStore(client: client);
    addTearDown(controller.dispose);
    addTearDown(store.dispose);
    final art = PtiloWorkspaceController.catalog.first;
    controller.openArtistBubble(art.artistId, art.artistName);
    final wsId = controller.bubbles.activeWorkspace!.workspaceId;
    controller.openBubbleDetail(wsId, art);
    controller.openBubbleDetail(wsId, PtiloWorkspaceController.catalog[1]);
    await tester.pumpWidget(
      TranslationProvider(
        child: MaterialApp(
          home: Scaffold(
            body: PtiloBubbleWorkspaceHost(
              controller: controller,
              settingsStore: store,
              onOpenDetail: (_) {},
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.byType(VenireSideDetailTabStrip), findsOneWidget);
    expect(find.byType(VenireSideDetailTabCover), findsNWidgets(2));
  });

  testWidgets('single open artwork hides the detail tab strip on phone', (
    tester,
  ) async {
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = const Size(390, 844);
    addTearDown(tester.view.reset);
    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final controller = PtiloWorkspaceController(client: client);
    final store = PtiloSettingsStore(client: client);
    addTearDown(controller.dispose);
    addTearDown(store.dispose);
    final art = PtiloWorkspaceController.catalog.first;
    controller.openArtistBubble(art.artistId, art.artistName);
    final wsId = controller.bubbles.activeWorkspace!.workspaceId;
    controller.openBubbleDetail(wsId, art);
    await tester.pumpWidget(
      TranslationProvider(
        child: MaterialApp(
          home: Scaffold(
            body: PtiloBubbleWorkspaceHost(
              controller: controller,
              settingsStore: store,
              onOpenDetail: (_) {},
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('ptilo_artist_workspace_local_details')),
      findsNothing,
    );
    expect(find.byType(VenireSideDetailTabStrip), findsNothing);
  });

  for (final width in [360.0, 1280.0]) {
    testWidgets('artist tabs follow the active inspector at $width', (
      tester,
    ) async {
      tester.view.devicePixelRatio = 1;
      tester.view.physicalSize = Size(width, 890);
      addTearDown(tester.view.reset);
      final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
      final controller = PtiloWorkspaceController(client: client);
      final store = PtiloSettingsStore(client: client);
      addTearDown(controller.dispose);
      addTearDown(store.dispose);
      final art = PtiloWorkspaceController.catalog.first;
      controller.openArtistBubble(art.artistId, art.artistName);
      final wsId = controller.bubbles.activeWorkspace!.workspaceId;
      controller.openBubbleDetail(wsId, art);
      controller.openBubbleDetail(wsId, PtiloWorkspaceController.catalog[1]);
      await tester.pumpWidget(
        TranslationProvider(
          child: MaterialApp(
            home: Scaffold(
              body: PtiloBubbleWorkspaceHost(
                controller: controller,
                settingsStore: store,
                onOpenDetail: (_) {},
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
      final tabs = find.byType(VenireSideDetailTabStrip);
      final pane = find.byType(PtiloIllustInspectorPane);
      final panel = find.byKey(const ValueKey('ptilo_detail_bottom_panel'));
      expect(tabs, findsOneWidget);
      expect(
        tester.getBottomLeft(tabs).dy,
        lessThanOrEqualTo(tester.getTopLeft(pane).dy),
      );
      if (width > 1000) {
        expect(tester.getTopLeft(tabs).dx, greaterThan(width / 2));
      }
      final state = tester.state(pane);
      Future<void> select(PtiloDetailTabsMode mode) async {
        await savePtiloDetailCustomization(
          store,
          PtiloDetailCustomization(
            defaultConfig: PtiloDetailZoneConfig(tabsMode: mode),
          ),
        );
        await tester.pumpAndSettle();
        expect(tester.state(pane), same(state));
      }

      await select(PtiloDetailTabsMode.belowImage);
      expect(
        tester.getTopLeft(tabs).dy,
        closeTo(tester.getTopLeft(panel).dy, 2),
      );
      await select(PtiloDetailTabsMode.module);
      expect(
        tester.getTopLeft(tabs).dy,
        greaterThan(tester.getTopLeft(panel).dy + 20),
      );
      await select(PtiloDetailTabsMode.hover);
      final hover = find.byType(VenireHoverDetailTabs);
      final toggle = find.descendant(
        of: hover,
        matching: find.byIcon(Icons.tab_rounded),
      );
      expect(tabs, findsNothing);
      final mediaRect = tester.getRect(pane);
      await tester.tap(toggle);
      await tester.pumpAndSettle();
      expect(tabs, findsOneWidget);
      expect(tester.getRect(pane), mediaRect);
      await tester.tap(find.byIcon(Icons.keyboard_arrow_up_rounded).last);
      await tester.pumpAndSettle();
      expect(tabs, findsNothing);
      final mouse = await tester.createGesture(kind: PointerDeviceKind.mouse);
      await mouse.addPointer(location: const Offset(10, 400));
      await mouse.moveTo(tester.getCenter(toggle));
      await tester.pumpAndSettle();
      expect(tabs, findsOneWidget);
      await mouse.moveTo(const Offset(10, 400));
      await tester.pumpAndSettle();
      expect(tabs, findsNothing);
      await mouse.removePointer();
      await select(PtiloDetailTabsMode.inline);
      expect(tabs, findsOneWidget);
      expect(
        tester
            .widget<PtiloLiveDetailHost>(find.byType(PtiloLiveDetailHost))
            .detailTabs,
        hasLength(2),
      );
    });
  }
}
