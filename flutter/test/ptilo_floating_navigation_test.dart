import 'dart:ui' show SemanticsAction;

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';

const _labels = ['推荐', '发现', '动态', '我的'];

Finder _label(String text) => find.descendant(
  of: find.byType(VenireFloatingNavigation),
  matching: find.text(text),
);

Future<void> _mount(
  WidgetTester tester, {
  required double width,
  required ValueNotifier<PtiloTab> route,
  required List<PtiloTab> taps,
  bool reduceMotion = false,
  double textScale = 1,
  ColorScheme? system,
}) async {
  final bubbles = WorkspaceBubbleController();
  addTearDown(bubbles.dispose);
  tester.view.physicalSize = Size(width, 780);
  tester.view.devicePixelRatio = 1;
  addTearDown(tester.view.resetPhysicalSize);
  addTearDown(tester.view.resetDevicePixelRatio);
  await tester.pumpWidget(
    MaterialApp(
      theme: VenireTheme.build(
        brightness: Brightness.light,
        preset: VenirePalettePreset.system,
        systemScheme: system,
      ),
      builder: (context, child) => MediaQuery(
        data: MediaQuery.of(context).copyWith(
          padding: const EdgeInsets.only(bottom: 28),
          disableAnimations: reduceMotion,
          textScaler: TextScaler.linear(textScale),
        ),
        child: child!,
      ),
      home: ValueListenableBuilder(
        valueListenable: route,
        builder: (context, tab, _) => PtiloNavigationShell(
          activeTab: tab,
          onTabSelect: (next) {
            taps.add(next);
            route.value = next;
          },
          sidebarExpanded: false,
          bubbleController: bubbles,
          onToggleSidebarExpand: () {},
          onCustomizeNavigation: () {},
          onSelectBubble: (_) {},
          onDismissBubble: (_) {},
          body: const SizedBox.expand(),
        ),
      ),
    ),
  );
  await tester.pumpAndSettle();
}

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));
  for (final width in [360.0, 390.0]) {
    testWidgets('dock hands off width mid-flight at ${width.toInt()}dp', (
      tester,
    ) async {
      final route = ValueNotifier(PtiloTab.recommend);
      addTearDown(route.dispose);
      final taps = <PtiloTab>[];
      await _mount(tester, width: width, route: route, taps: taps);
      final dock = find.byType(VenireFloatingNavigation);
      Finder item(int index) =>
          find.descendant(of: dock, matching: find.byType(InkWell)).at(index);
      final sizesBefore = [
        for (var i = 0; i < 4; i++) tester.getSize(item(i)).width,
      ];
      expect(sizesBefore[0], greaterThan(sizesBefore[1]));
      expect(sizesBefore[1], greaterThanOrEqualTo(48));
      expect(tester.getRect(item(0)).bottom, lessThanOrEqualTo(752));
      await tester.tap(item(1));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 45));
      final closing = tester.getSize(item(0)).width;
      final opening = tester.getSize(item(1)).width;
      expect(closing, inExclusiveRange(sizesBefore[1], sizesBefore[0]));
      expect(opening, inExclusiveRange(sizesBefore[1], sizesBefore[0]));
      expect(
        tester.getRect(item(1)).right,
        closeTo(tester.getRect(item(2)).left, .01),
      );
      await tester.tap(
        item(0),
      ); // Retarget before settling, not after a tap lock.
      await tester.pumpAndSettle();
      expect(taps, [PtiloTab.discover, PtiloTab.recommend]);
      expect(tester.getSize(item(0)).width, sizesBefore[0]);
      expect(tester.getSize(item(1)).width, sizesBefore[1]);
      expect(_label('推荐').hitTestable(), findsOneWidget);
      expect(_label('发现').hitTestable(), findsNothing);
      route.value = PtiloTab.settings;
      await tester.pumpAndSettle();
      for (var i = 0; i < 4; i++) {
        expect(tester.getSize(item(i)).width, sizesBefore[1]);
      }
      expect(tester.takeException(), isNull);
    });
  }

  testWidgets('dock supports keyboard selection and reduced motion', (
    tester,
  ) async {
    final route = ValueNotifier(PtiloTab.recommend);
    addTearDown(route.dispose);
    final taps = <PtiloTab>[];
    await _mount(
      tester,
      width: 360,
      route: route,
      taps: taps,
      reduceMotion: true,
    );
    for (final label in _labels) {
      final target = find.bySemanticsLabel(label);
      expect(target, findsOneWidget);
      final node = tester.getSemantics(target).getSemanticsData();
      expect(node.flagsCollection.isSelected.toBoolOrNull(), label == '推荐');
      expect(node.hasAction(SemanticsAction.tap), isTrue);
    }
    await tester.sendKeyEvent(LogicalKeyboardKey.tab);
    await tester.sendKeyEvent(LogicalKeyboardKey.tab);
    await tester.sendKeyEvent(LogicalKeyboardKey.enter);
    await tester.pump();
    expect(taps, [PtiloTab.discover]);
    expect(_label('发现').hitTestable(), findsOneWidget);
    expect(_label('推荐').hitTestable(), findsNothing);
  });

  testWidgets('island surface follows the resolved system palette', (
    tester,
  ) async {
    final route = ValueNotifier(PtiloTab.recommend);
    addTearDown(route.dispose);
    final system = ColorScheme.fromSeed(seedColor: Colors.deepOrange);
    await _mount(tester, width: 390, route: route, taps: [], system: system);
    final materials = find.descendant(
      of: find.byType(VenireFloatingNavigation),
      matching: find.byType(Material),
    );
    final island = tester
        .widgetList<Material>(materials)
        .firstWhere(
          (material) =>
              material.shape is StadiumBorder &&
              material.shadowColor == Colors.transparent,
        );
    expect(island.color, system.primaryContainer);
  });

  testWidgets('large text gets the accessible SDK navigation fallback', (
    tester,
  ) async {
    final route = ValueNotifier(PtiloTab.following);
    addTearDown(route.dispose);
    final taps = <PtiloTab>[];
    await _mount(tester, width: 360, route: route, taps: taps, textScale: 2);
    expect(find.byType(NavigationBar), findsOneWidget);
    await tester.tap(find.byType(NavigationDestination).last);
    await tester.pumpAndSettle();
    expect(taps, [PtiloTab.me]);
    expect(tester.takeException(), isNull);
  });
}
