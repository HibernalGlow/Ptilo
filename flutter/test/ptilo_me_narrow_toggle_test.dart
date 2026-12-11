import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/me/ptilo_me_widgets.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';

void main() {
  for (final width in [64.0, 144.0]) {
    testWidgets('Me toggle lays out and stays interactive at $width dp', (
      tester,
    ) async {
      var checked = false;
      final label = t.ptilo.amoled_pure_black;
      final semantics = tester.ensureSemantics();

      try {
        await tester.pumpWidget(
          MaterialApp(
            home: Scaffold(
              body: Center(
                child: SizedBox(
                  width: width,
                  child: CustomScrollView(
                    slivers: [
                      SliverList.list(
                        children: [
                          StatefulBuilder(
                            builder: (context, setState) => MeMiniToggle(
                              label: label,
                              checked: checked,
                              onToggle: (value) =>
                                  setState(() => checked = value),
                            ),
                          ),
                        ],
                      ),
                    ],
                  ),
                ),
              ),
            ),
          ),
        );
        expect(tester.takeException(), isNull);
        expect(find.text(label), findsOneWidget);

        await tester.tap(find.byType(VenireSwitch));
        await tester.pumpAndSettle();
        expect(checked, isTrue);
        expect(tester.takeException(), isNull);

        await tester.tap(find.text(label));
        await tester.pumpAndSettle();
        expect(checked, isFalse);
        expect(tester.takeException(), isNull);
      } finally {
        semantics.dispose();
      }
    });
  }
}
