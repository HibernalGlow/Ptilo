import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_image_load_frame_settings_card.dart';
import 'package:ptilo_flutter/features/detail/ptilo_side_detail_settings.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';

void main() {
  test('load settings decode old styles and default to a wavy ring', () async {
    final store = PtiloSettingsStore(
      client: PtiloCoreClient(transport: LoopbackPtiloTransport()),
    );
    addTearDown(store.dispose);
    expect(
      loadPtiloImageLoadFrameConfig(store),
      const VenireImageLoadFrameConfig(),
    );
    for (final style in VenireImageLoadIndicatorStyle.values) {
      await store.setValue(
        kPtiloDetailImageLoadFrameIndicatorStyleKey,
        encodePtiloImageLoadIndicatorStyle(style),
      );
      expect(loadPtiloImageLoadFrameConfig(store).indicatorStyle, style);
    }
    await store.setValue(
      kPtiloDetailImageLoadFrameIndicatorStyleKey,
      'wavy_ring',
    );
    expect(
      loadPtiloImageLoadFrameConfig(store).indicatorStyle,
      VenireImageLoadIndicatorStyle.wavyAndCircularPercent,
    );
    await store.setValue(
      kPtiloDetailImageLoadFrameIndicatorStyleKey,
      'unknown',
    );
    expect(
      loadPtiloImageLoadFrameConfig(store).indicatorStyle,
      VenireImageLoadIndicatorStyle.wavyRing,
    );
  });

  for (final width in [360.0, 400.0]) {
    testWidgets('edit the corner badge and reload at ${width}dp', (
      tester,
    ) async {
      tester.view.devicePixelRatio = 3;
      tester.view.physicalSize = Size(width * 3, 2670);
      addTearDown(tester.view.reset);
      final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
      final store = PtiloSettingsStore(client: client);
      addTearDown(store.dispose);
      await store.hydrate();
      await tester.runAsync(
        () => LocaleSettings.setLocale(
          width == 360 ? AppLocale.enUs : AppLocale.zhCn,
        ),
      );
      await tester.pumpWidget(
        TranslationProvider(
          child: MaterialApp(
            home: Scaffold(
              body: SingleChildScrollView(
                padding: const EdgeInsets.symmetric(horizontal: 16),
                child: PtiloImageLoadFrameSettingsCard(store: store),
              ),
            ),
          ),
        ),
      );
      final preview = find.byKey(
        const ValueKey('detail_image_load_frame_preview'),
      );
      final toggle = find.byKey(
        const ValueKey('detail_image_load_frame_toggle'),
      );
      final percent = find.byKey(
        const ValueKey('detail_image_load_frame_percent_switch'),
      );
      Finder inPreview(Finder child) =>
          find.descendant(of: preview, matching: child);
      Finder choice(VenireImageLoadIndicatorStyle style) =>
          find.byKey(ValueKey('detail_image_load_indicator_style_$style'));
      Future<void> tap(Finder item) async {
        await tester.ensureVisible(item);
        await tester.tap(item);
        await tester.pump();
        await tester.pump(const Duration(milliseconds: 350));
        expect(tester.takeException(), isNull);
      }

      expect(inPreview(find.text('68%')), findsOneWidget);
      expect(
        inPreview(find.byType(VenireImageLoadProgressBadge)),
        findsNothing,
      );
      await tap(toggle);
      expect(
        inPreview(find.byType(VenireImageLoadProgressBadge)),
        findsOneWidget,
      );
      for (final style in VenireImageLoadIndicatorStyle.values) {
        await tap(choice(style));
        final badge = tester.widget<VenireImageLoadProgressBadge>(
          inPreview(find.byType(VenireImageLoadProgressBadge)),
        );
        expect(badge.indicatorStyle, style);
        expect(inPreview(find.text('68%')), findsOneWidget);
        if (style == VenireImageLoadIndicatorStyle.percentOnly) {
          expect(percent, findsNothing);
        }
      }
      await tap(choice(VenireImageLoadIndicatorStyle.circularRing));
      await tap(percent);
      expect(inPreview(find.text('68%')), findsNothing);
      await store.flushSettingsWrites();
      expect(
        await client.getSetting(kPtiloDetailImageLoadFrameIndicatorStyleKey),
        'circular',
      );
      final restored = PtiloSettingsStore(client: client);
      addTearDown(restored.dispose);
      await restored.hydrate();
      expect(
        loadPtiloSideDetailConfig(restored, tabsMinWidth: 400).imageLoadFrame,
        const VenireImageLoadFrameConfig(
          enabled: false,
          showPercentage: false,
          indicatorStyle: VenireImageLoadIndicatorStyle.circularRing,
        ),
      );
    });
  }
}
