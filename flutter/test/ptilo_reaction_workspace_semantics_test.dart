import 'dart:ui' as ui;

// ignore: deprecated_member_use
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_live_host.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_view.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_design_system/venire_design_system.dart';

void main() {
  testWidgets('macOS search to detail and reaction wheel preserves semantics', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(1500, 900);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(
      TranslationProvider(
        child: MaterialApp(
          theme: VenireTheme.build(
            brightness: Brightness.light,
            preset: VenirePalettePreset.ptiloSage,
          ),
          home: PtiloInteractiveWorkspace(
            dispatcher: _NoopDispatcher(),
            client: PtiloCoreClient(transport: LoopbackPtiloTransport()),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    final mouse = await tester.createGesture(kind: ui.PointerDeviceKind.mouse);
    await mouse.addPointer();
    addTearDown(mouse.removePointer);
    final dynamic state = tester.state(find.byType(PtiloInteractiveWorkspace));
    state.selectTabForTest(PtiloTab.search);
    await tester.pumpAndSettle();
    final search = tester.widget<PtiloSearchView>(find.byType(PtiloSearchView));
    final art = PtiloWorkspaceController.catalog.first;
    final input = find.byKey(const ValueKey('ptilo_search_input')).first;
    await tester.enterText(input, 'ink');
    await tester.pumpAndSettle();
    final dropdown = find.byKey(
      const ValueKey('ptilo_search_autocomplete_dropdown'),
    );
    expect(dropdown, findsOneWidget);
    final submit = tester.getCenter(
      find.byKey(const ValueKey('ptilo_search_submit_btn')).first,
    );
    await mouse.moveTo(submit);
    await tester.pump(const Duration(milliseconds: 600));
    await mouse.down(submit);
    await mouse.up();
    await tester.pumpAndSettle();
    expect(dropdown, findsNothing);
    final feed = find.byKey(const ValueKey('main_feed'));
    final boundary = tester.getSemantics(feed);
    search.controller.remoteSearchItems = [art];
    await tester.pumpAndSettle();
    for (var i = 0; i < 2; i++) {
      await mouse.moveTo(
        tester.getCenter(
          find.byKey(const ValueKey('ptilo_search_input')).first,
        ),
      );
      await tester.pump(const Duration(milliseconds: 500));
      search.onOpenDetail(art);
      await tester.pumpAndSettle(const Duration(milliseconds: 16));
      expect(tester.getSemantics(feed), same(boundary));
      final trigger = find.byKey(
        const ValueKey('ptilo_inline_reaction_add_artwork'),
      );
      await tester.ensureVisible(trigger.first);
      await tester.pumpAndSettle(const Duration(milliseconds: 16));
      for (final target in [
        trigger.first,
        find.byKey(const ValueKey('venire_reaction_slot_0_heart')),
      ]) {
        final point = tester.getCenter(target);
        await mouse.moveTo(point);
        await tester.pump(const Duration(milliseconds: 600));
        await tester.pumpAndSettle();
        await mouse.down(point);
        await mouse.up();
        await tester.pumpAndSettle();
      }
      expect(
        find.byKey(const ValueKey('venire_reaction_wheel_scrim')),
        findsOneWidget,
      );
      expect(
        find.byKey(const ValueKey('ptilo_inline_reaction_artwork_heart')),
        i == 0 ? findsOneWidget : findsNothing,
      );
      tester
          .widget<PtiloLiveDetailHost>(find.byType(PtiloLiveDetailHost))
          .onClose();
      await tester.pumpAndSettle();
      expect(tester.getSemantics(feed), same(boundary));
      await mouse.moveTo(Offset.zero);
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('venire_reaction_wheel_scrim')),
        findsNothing,
      );
    }
  }, variant: const TargetPlatformVariant({TargetPlatform.macOS}));
}

final class _NoopDispatcher implements CapabilityDispatcher {
  @override
  Future<CapabilityResult> dispatch(CapabilityRequest request) async =>
      CapabilityResult.unhandled('No handler in tests');
}
