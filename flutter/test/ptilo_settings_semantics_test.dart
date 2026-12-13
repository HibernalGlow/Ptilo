import 'dart:ui' as ui;

import 'package:flutter/material.dart';
import 'package:flutter/semantics.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_view.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:venire_contracts/venire_contracts.dart';

void main() {
  testWidgets(
    'desktop sidebar keeps the feed semantics boundary when opening settings',
    (tester) async {
      final errorBuilder = ErrorWidget.builder;
      addTearDown(() => ErrorWidget.builder = errorBuilder);
      tester.view.devicePixelRatio = 1;
      tester.view.physicalSize = const Size(1500, 860);
      addTearDown(tester.view.resetDevicePixelRatio);
      addTearDown(tester.view.resetPhysicalSize);
      await tester.pumpWidget(
        TranslationProvider(
          child: MaterialApp(
            theme: ThemeData(platform: TargetPlatform.macOS),
            home: PtiloInteractiveWorkspace(
              dispatcher: _NoopDispatcher(),
              client: PtiloCoreClient(transport: LoopbackPtiloTransport()),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
      final feed = find.byKey(const ValueKey('main_feed'));
      bool hasTap(SemanticsNode node) =>
          node.getSemanticsData().hasAction(ui.SemanticsAction.tap) ||
          node
              .debugListChildrenInOrder(DebugSemanticsDumpOrder.traversalOrder)
              .any(hasTap);
      final original = tester.element(feed);
      final node = tester.getSemantics(feed);
      final parent = node.parent;
      void checkFeed() {
        expect(tester.element(feed), same(original));
        expect(tester.getSemantics(feed), same(node));
        expect(node.parent, same(parent));
      }

      PtiloNavigationShell shell() =>
          tester.widget(find.byType(PtiloNavigationShell));
      final mouse = await tester.createGesture(
        kind: ui.PointerDeviceKind.mouse,
      );
      await mouse.addPointer();
      addTearDown(mouse.removePointer);
      for (var i = 0; i < 3; i++) {
        final target = find.byKey(
          const ValueKey('venire_sidebar_item_settings'),
        );
        await tester.ensureVisible(target);
        await tester.pumpAndSettle();
        final point = tester.getCenter(target);
        await mouse.moveTo(point);
        await tester.pump();
        await tester.pump(const Duration(milliseconds: 800));
        await tester.pumpAndSettle();
        await mouse.down(point);
        await tester.pump(const Duration(milliseconds: 60));
        await mouse.up();
        await tester.pump();
        await tester.pumpAndSettle(const Duration(milliseconds: 16));
        expect(shell().activeTab, PtiloTab.settings);
        expect(find.byType(PtiloSettingsView), findsOneWidget);
        expect(hasTap(tester.getSemantics(target)), isTrue);
        checkFeed();
        await mouse.moveTo(const Offset(600, 500));
        shell().onTabSelect(PtiloTab.discover);
        await tester.pumpAndSettle();
        checkFeed();
      }
    },
  );
}

final class _NoopDispatcher implements CapabilityDispatcher {
  @override
  Future<CapabilityResult> dispatch(CapabilityRequest request) async =>
      CapabilityResult.unhandled('No handler in tests');
}
