import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_appearance_live_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_settings_kit/src/venire_settings_live_preview_painters.dart';

void main() {
  for (final width in [634.0, 360.0]) {
    testWidgets('appearance traces stay outside cards at $width', (
      tester,
    ) async {
      tester.view.devicePixelRatio = 1;
      tester.view.physicalSize = Size(width, 1250);
      addTearDown(tester.view.reset);
      final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
      final controller = PtiloWorkspaceController(client: client);
      final store = PtiloSettingsStore(client: client);
      addTearDown(controller.dispose);
      addTearDown(store.dispose);
      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: SingleChildScrollView(
              child: PtiloAppearanceLiveStage(
                controller: controller,
                settingsStore: store,
              ),
            ),
          ),
        ),
      );
      Future<void> settle() async {
        for (var i = 0; i < 6; i++) {
          await tester.pump(const Duration(milliseconds: 100));
        }
      }

      await settle();
      Finder key(String id) => find.byKey(ValueKey(id));
      final paint = key('venire-preview-leads');
      final painter =
          tester.widget<CustomPaint>(paint).painter!
              as VenirePreviewLeadPainter;
      final origin = tester.getTopLeft(paint);
      const ids = ['language', 'detail_layout', 'motion', 'danmaku'];
      final cards = {
        for (final id in ids)
          id: tester
              .getRect(key('venire-preview-grid-item-$id'))
              .shift(-origin),
      };
      expect(painter.leads.map((l) => l.id), unorderedEquals(ids));
      expect(painter.leads.map((l) => l.railX).toSet(), hasLength(4));
      for (final lead in painter.leads) {
        final rail = lead.railX!;
        expect(
          rail < cards[lead.id]!.left || rail > cards[lead.id]!.right,
          isTrue,
        );
        expect(rail, inInclusiveRange(0, width));
        final metric = lead.path().computeMetrics().single;
        for (var d = 0.0; d < metric.length; d += 1) {
          final point = metric.getTangentForOffset(d)!.position;
          for (final entry in cards.entries) {
            expect(
              entry.value.deflate(0.5).contains(point),
              isFalse,
              reason: '${lead.id} enters ${entry.key} at $point',
            );
          }
        }
      }
      await tester.tap(key('venire-preview-mode-list'));
      await settle();
      expect(paint, findsNothing);
      await tester.tap(key('venire-preview-mode-callout'));
      await settle();
      expect(paint, findsOneWidget);
      await tester.pumpWidget(const SizedBox.shrink());
      await tester.pump(const Duration(seconds: 3));
    });
  }
}
