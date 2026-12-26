import 'dart:io';
import 'dart:ui' as ui;

import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_and_workspace_views.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_view.dart';
import 'package:ptilo_flutter/features/settings/ptilo_cards_setting_controls.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_navigation_live_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_view.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

import 'ptilo_workspace_transport.dart';

const _frames = String.fromEnvironment('ISLAND_FRAMES');
const _font = String.fromEnvironment('ISLAND_FONT');
const _icons = String.fromEnvironment('ISLAND_ICONS');

Future<void> _capture(WidgetTester tester, GlobalKey key, int frame) async {
  if (_frames.isEmpty) return;
  await tester.runAsync(() async {
    final boundary =
        key.currentContext!.findRenderObject()! as RenderRepaintBoundary;
    final image = await boundary.toImage(pixelRatio: 2);
    try {
      final bytes = await image.toByteData(format: ui.ImageByteFormat.png);
      final file = File('$_frames/${frame.toString().padLeft(3, '0')}.png');
      await file.parent.create(recursive: true);
      await file.writeAsBytes(bytes!.buffer.asUint8List());
    } finally {
      image.dispose();
    }
  });
}

void main() {
  testWidgets('bubble editor defaults to the handle and saves both choices', (
    tester,
  ) async {
    await tester.binding.setSurfaceSize(const Size(390, 844));
    addTearDown(() => tester.binding.setSurfaceSize(null));
    final transport = PtiloWorkspaceTransport();
    final store = PtiloSettingsStore(
      client: PtiloCoreClient(transport: transport),
    );
    addTearDown(store.dispose);
    await tester.pumpWidget(
      TranslationProvider(
        child: MaterialApp(
          theme: VenireTheme.build(brightness: Brightness.dark),
          home: VenireExpressiveThemeBridge(
            child: Scaffold(
              body: SingleChildScrollView(
                child: PtiloNavigationLiveStage(
                  settingsStore: store,
                  sidebarExpanded: false,
                  onToggleSidebarExpanded: () {},
                ),
              ),
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    Finder tile(String mode) =>
        find.byKey(ValueKey('workspace_island_option_$mode'));
    bool selected(String mode) =>
        tester.widget<PtiloVisualOptionTile>(tile(mode)).selected;
    expect(selected('pill'), isTrue);
    for (final mode in ['full', 'pill']) {
      await tester.ensureVisible(tile(mode));
      await tester.pumpAndSettle();
      await tester.tap(tile(mode));
      await tester.pumpAndSettle();
      expect(selected(mode), isTrue);
      const key = 'navigation.workspaceIslandPresentation';
      expect(store.stringValue(key, ''), mode);
      final write = transport.calls.lastWhere(
        (call) => call.$1 == 'settings.set',
      );
      expect(write.$2, {'key': key, 'value': mode});
    }
    expect(tester.takeException(), isNull);
  });

  testWidgets(
    'phone workspace shows only the segmented handle and jumps directly between retained panels',
    (tester) async {
      tester.view.physicalSize = const Size(1200, 2670);
      tester.view.devicePixelRatio = 3;
      addTearDown(tester.view.resetPhysicalSize);
      addTearDown(tester.view.resetDevicePixelRatio);
      final c = PtiloWorkspaceController();
      addTearDown(c.dispose);
      c.bubbles.dismissAllWorkspaces();
      final store = PtiloSettingsStore(client: c.client);
      addTearDown(store.dispose);
      final search = c.openSpecialPanelBubble(SpecialPanelKind.search);
      final local = c.openSpecialPanelBubble(SpecialPanelKind.localRanking);
      final settings = c.openSpecialPanelBubble(SpecialPanelKind.settings);
      final key = GlobalKey();
      var theme = VenireTheme.build(
        brightness: Brightness.dark,
        preset: VenirePalettePreset.ptiloSage,
      );
      if (_font.isNotEmpty) {
        await tester.runAsync(() async {
          final data = ByteData.sublistView(await File(_font).readAsBytes());
          await (FontLoader('Preview')..addFont(Future.value(data))).load();
          if (_icons.isNotEmpty) {
            final icons = ByteData.sublistView(
              await File(_icons).readAsBytes(),
            );
            await (FontLoader(
              'MaterialIcons',
            )..addFont(Future.value(icons))).load();
          }
        });
        theme = theme.copyWith(
          textTheme: theme.textTheme.apply(fontFamily: 'Preview'),
        );
      }

      await tester.pumpWidget(
        TranslationProvider(
          child: MaterialApp(
            debugShowCheckedModeBanner: false,
            theme: theme,
            locale: const Locale('zh', 'CN'),
            supportedLocales: const [Locale('zh', 'CN'), Locale('en', 'US')],
            localizationsDelegates: GlobalMaterialLocalizations.delegates,
            home: RepaintBoundary(
              key: key,
              child: Scaffold(
                body: ListenableBuilder(
                  listenable: Listenable.merge([c, c.bubbles]),
                  builder: (_, _) => WorkspaceFloatingStage(
                    controller: c.bubbles,
                    isPhone: true,
                    child: PtiloBubbleWorkspaceHost(
                      controller: c,
                      settingsStore: store,
                      onOpenDetail: (_) {},
                    ),
                  ),
                ),
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
      expect(find.byType(PtiloSettingsView), findsOneWidget);
      expect(
        tester.getRect(find.byType(PtiloBubbleWorkspaceHost)),
        const Rect.fromLTWH(0, 0, 400, 890),
      );
      Finder mark(WorkspaceBubbleItem w) =>
          find.byKey(ValueKey('workspace_mark_${w.workspaceId}'));
      void check(WorkspaceBubbleItem active) {
        expect(c.bubbles.windowMode, WorkspaceWindowMode.fullscreen);
        expect(c.bubbles.selectedWorkspaceId, active.workspaceId);
        expect(find.byType(WorkspaceDynamicIsland), findsNothing);
        expect(
          find.byKey(const ValueKey('workspace_floating_window')),
          findsNothing,
        );
        expect(
          find.byKey(const ValueKey('workspace_fullscreen_island_expanded')),
          findsNothing,
        );
        expect(
          find.byKey(const ValueKey('special_panel_minimize_bubble')),
          findsNothing,
        );
        expect(c.bubbles.workspaces, hasLength(3));
        for (final w in [search, local, settings]) {
          expect(mark(w).hitTestable(), findsOneWidget);
        }
      }

      check(settings);
      final originalSettings = tester.element(find.byType(PtiloSettingsView));
      var frame = 0;
      await _capture(tester, key, frame++);
      for (final next in [search, local, settings]) {
        await tester.tap(mark(next));
        await tester.pump();
        check(next);
        if (next == settings) {
          expect(find.byType(PtiloSettingsView), findsOneWidget);
        } else {
          expect(find.byType(PtiloSearchView), findsOneWidget);
        }
        for (var i = 0; i < 14; i++) {
          await _capture(tester, key, frame++);
          await tester.pump(const Duration(milliseconds: 20));
        }
        await tester.pumpAndSettle();
        expect(tester.getSize(mark(next)), const Size(40, 8));
        await _capture(tester, key, frame++);
        if (next == search) {
          expect(
            find.byKey(const ValueKey('ptilo_search_input')).hitTestable(),
            findsOneWidget,
          );
        }
        if (next != settings) {
          final tabs = find.byKey(const ValueKey('ptilo_search_top_tabs'));
          expect(
            tester.getBottomLeft(mark(next)).dy,
            lessThanOrEqualTo(tester.getTopLeft(tabs).dy),
          );
        }
      }
      expect(
        tester.element(find.byType(PtiloSettingsView)),
        same(originalSettings),
      );
      expect(tester.takeException(), isNull);
    },
  );
}
