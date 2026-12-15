import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_artwork_transition.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_illust_modes.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_live_host.dart';
import 'package:ptilo_flutter/features/discover/ptilo_discover_view.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_design_system/venire_design_system.dart';

void main() {
  testWidgets(
    'switching artworks mid-flight is interruptible and settles cleanly on final artwork',
    (tester) async {
      await _startWorkspace(tester, tier: VenireMotionTier.standard);
      final artA = PtiloWorkspaceController.catalog[0];
      final artB = PtiloWorkspaceController.catalog[1];
      final artC = PtiloWorkspaceController.catalog[2];

      tester
          .widget<PtiloDiscoverView>(find.byType(PtiloDiscoverView))
          .onOpenDetail(artA);
      await tester.pumpAndSettle();

      // Open B -> start transition, interrupt mid-flight (50ms) with C.
      tester
          .widget<PtiloIllustInspectorPane>(
            find.byType(PtiloIllustInspectorPane),
          )
          .onOpenArtwork(artB);
      await tester.pump(const Duration(milliseconds: 50));

      tester
          .widget<PtiloIllustInspectorPane>(
            find.byType(PtiloIllustInspectorPane),
          )
          .onOpenArtwork(artC);
      await tester.pump(const Duration(milliseconds: 40));

      // Switch back to A mid-flight via tab strip to verify reverse direction.
      await tester.tap(
        find.byKey(ValueKey('ptilo_detail_tab_${artA.sourceId}_${artA.id}')),
      );
      await tester.pumpAndSettle();

      final host = tester.widget<PtiloLiveDetailHost>(
        find.byType(PtiloLiveDetailHost),
      );
      expect(host.artwork.id, artA.id);
      expect(
        find.byKey(const ValueKey('ptilo_detail_artwork_transition_canvas')),
        findsOneWidget,
      );
      expect(
        find.byKey(ValueKey('ptilo_detail_artwork_stage_${artA.sourceId}_${artA.id}')),
        findsOneWidget,
      );
    },
  );

  testWidgets(
    'keyboard arrowLeft/arrowRight switches artworks in multi-tab detail view',
    (tester) async {
      await _startWorkspace(tester, tier: VenireMotionTier.standard);
      final artA = PtiloWorkspaceController.catalog[0];
      final artB = PtiloWorkspaceController.catalog[1];

      tester
          .widget<PtiloDiscoverView>(find.byType(PtiloDiscoverView))
          .onOpenDetail(artA);
      await tester.pumpAndSettle();

      tester
          .widget<PtiloIllustInspectorPane>(
            find.byType(PtiloIllustInspectorPane),
          )
          .onOpenArtwork(artB);
      await tester.pumpAndSettle();

      expect(
        tester.widget<PtiloLiveDetailHost>(find.byType(PtiloLiveDetailHost)).artwork.id,
        artB.id,
      );

      // Press arrowLeft -> switches back to artA with direction -1.
      await tester.sendKeyEvent(LogicalKeyboardKey.arrowLeft);
      await tester.pumpAndSettle();
      expect(
        tester.widget<PtiloLiveDetailHost>(find.byType(PtiloLiveDetailHost)).artwork.id,
        artA.id,
      );

      // Press arrowRight -> switches forward to artB with direction +1.
      await tester.sendKeyEvent(LogicalKeyboardKey.arrowRight);
      await tester.pumpAndSettle();
      expect(
        tester.widget<PtiloLiveDetailHost>(find.byType(PtiloLiveDetailHost)).artwork.id,
        artB.id,
      );
    },
  );

  testWidgets(
    'single-page canvas supports horizontal drag artwork switching and respects tier degradation',
    (tester) async {
      final artA = PtiloWorkspaceController.catalog.firstWhere(
        (item) => item.pageCount <= 1,
      );
      final artB = PtiloWorkspaceController.catalog.firstWhere(
        (item) => item.pageCount <= 1 && item.id != artA.id,
      );

      var active = artA;
      var nextCount = 0;
      var prevCount = 0;

      Future<void> pumpHarness(VenireMotionTier tier) async {
        await tester.pumpWidget(
          VenireMotionScope(
            tier: tier,
            child: VenireSharedOriginScope(
              child: MaterialApp(
                home: Scaffold(
                  body: StatefulBuilder(
                    builder: (context, setState) => Row(
                      children: [
                        SizedBox(
                          width: 120,
                          height: 160,
                          child: VenireSharedOriginAnchor(
                            tag: ptiloArtworkOriginTag(artB),
                            borderRadius: BorderRadius.circular(18),
                            child: ColoredBox(color: artB.topColor),
                          ),
                        ),
                        Expanded(
                          child: PtiloDetailArtworkTransitionCanvas(
                            artwork: active,
                            direction: 1,
                            canSwipePrevious: active.id == artB.id,
                            canSwipeNext: active.id == artA.id,
                            onSwipeNext: () {
                              nextCount++;
                              setState(() => active = artB);
                            },
                            onSwipePrevious: () {
                              prevCount++;
                              setState(() => active = artA);
                            },
                            shuttleBuilder: (_) =>
                                ColoredBox(color: active.topColor),
                            child: Center(child: Text(active.title)),
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
              ),
            ),
          ),
        );
      }

      // 1. Rich tier: swipe left switches to artB cleanly.
      await pumpHarness(VenireMotionTier.rich);
      expect(find.text(artA.title), findsOneWidget);

      await tester.drag(
        find.byKey(const ValueKey('ptilo_detail_artwork_swipe_zone')),
        const Offset(-240, 0),
      );
      await tester.pumpAndSettle();
      expect(nextCount, 1);
      expect(find.text(artB.title), findsOneWidget);

      // 2. Reduced tier: swipe right switches back to artA cleanly.
      await pumpHarness(VenireMotionTier.reduced);
      await tester.drag(
        find.byKey(const ValueKey('ptilo_detail_artwork_swipe_zone')),
        const Offset(240, 0),
      );
      await tester.pumpAndSettle();
      expect(prevCount, 1);
      expect(find.text(artA.title), findsOneWidget);

      // 3. Off tier: switches instantaneously on first frame after drag.
      await pumpHarness(VenireMotionTier.off);
      await tester.drag(
        find.byKey(const ValueKey('ptilo_detail_artwork_swipe_zone')),
        const Offset(-240, 0),
      );
      await tester.pump();
      expect(nextCount, 2);
      expect(find.text(artB.title), findsOneWidget);
    },
  );
}

Future<void> _startWorkspace(
  WidgetTester tester, {
  double width = 1280.0,
  VenireMotionTier tier = VenireMotionTier.standard,
}) async {
  tester.view.physicalSize = Size(width, 900);
  tester.view.devicePixelRatio = 1.0;
  addTearDown(() {
    tester.view.resetPhysicalSize();
    tester.view.resetDevicePixelRatio();
  });
  final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
  final store = PtiloSettingsStore(client: client);
  addTearDown(store.dispose);
  LocaleSettings.setLocale(AppLocale.zhCn);
  await tester.pumpWidget(
    VenireMotionScope(
      tier: tier,
      child: TranslationProvider(
        child: MaterialApp(
          home: Scaffold(
            body: PtiloInteractiveWorkspace(
              dispatcher: _NoopDispatcher(),
              client: client,
              settingsStore: store,
            ),
          ),
        ),
      ),
    ),
  );
  await tester.pumpAndSettle();
}

final class _NoopDispatcher implements CapabilityDispatcher {
  @override
  Future<CapabilityResult> dispatch(CapabilityRequest request) async =>
      CapabilityResult.unhandled('No handler in tests');
}
