import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_illust_modes.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_live_host.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_presentation.dart';
import 'package:ptilo_flutter/features/discover/ptilo_discover_view.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:venire_contracts/venire_contracts.dart';

void main() {
  testWidgets(
    'opening recommended artwork from a detail page preserves and reuses multi-detail tabs',
    (tester) async {
      await _start(tester, width: 1280.0);

      final artA = PtiloWorkspaceController.catalog[0];
      final artB = PtiloWorkspaceController.catalog[1];
      final artC = PtiloWorkspaceController.catalog[2];

      // 1. Open artwork A from feed -> single detail, no multi-detail tab strip yet.
      tester
          .widget<PtiloDiscoverView>(find.byType(PtiloDiscoverView))
          .onOpenDetail(artA);
      await tester.pumpAndSettle();

      expect(find.byType(PtiloLiveDetailHost), findsOneWidget);
      expect(
        tester
            .widget<PtiloLiveDetailHost>(find.byType(PtiloLiveDetailHost))
            .artwork
            .id,
        artA.id,
      );
      expect(
        find.byKey(const ValueKey('ptilo_detail_multi_tab_strip')),
        findsNothing,
      );

      // 2. From A's detail page, open recommended artwork B -> preserves A and shows multi-detail tab strip.
      tester
          .widget<PtiloIllustInspectorPane>(
            find.byType(PtiloIllustInspectorPane),
          )
          .onOpenArtwork(artB);
      await tester.pumpAndSettle();

      expect(
        tester
            .widget<PtiloLiveDetailHost>(find.byType(PtiloLiveDetailHost))
            .artwork
            .id,
        artB.id,
      );
      expect(
        find.byKey(const ValueKey('ptilo_detail_multi_tab_strip')),
        findsOneWidget,
      );
      expect(
        find.byKey(ValueKey('ptilo_detail_tab_${artA.sourceId}_${artA.id}')),
        findsOneWidget,
      );
      expect(
        find.byKey(ValueKey('ptilo_detail_tab_${artB.sourceId}_${artB.id}')),
        findsOneWidget,
      );

      // 3. From B's detail page, open recommended artwork C -> 3 tabs [A, B, C], auto-scrolled into view.
      tester
          .widget<PtiloIllustInspectorPane>(
            find.byType(PtiloIllustInspectorPane),
          )
          .onOpenArtwork(artC);
      await tester.pumpAndSettle();

      expect(
        tester
            .widget<PtiloLiveDetailHost>(find.byType(PtiloLiveDetailHost))
            .artwork
            .id,
        artC.id,
      );
      expect(
        find.byKey(ValueKey('ptilo_detail_tab_${artC.sourceId}_${artC.id}')),
        findsOneWidget,
      );

      // 4. From C's detail page, open recommended artwork A again -> reuses existing tab A without duplicating.
      tester
          .widget<PtiloIllustInspectorPane>(
            find.byType(PtiloIllustInspectorPane),
          )
          .onOpenArtwork(artA);
      await tester.pumpAndSettle();

      final hostAfterReuse = tester.widget<PtiloLiveDetailHost>(
        find.byType(PtiloLiveDetailHost),
      );
      expect(hostAfterReuse.artwork.id, artA.id);
      expect(hostAfterReuse.detailTabs.length, 3);

      // 5. Tapping tab B switches back to B.
      final tabB = find.byKey(
        ValueKey('ptilo_detail_tab_${artB.sourceId}_${artB.id}'),
      );
      await tester.ensureVisible(tabB);
      await tester.pumpAndSettle();
      await tester.tap(tabB);
      await tester.pumpAndSettle();
      expect(
        tester
            .widget<PtiloLiveDetailHost>(find.byType(PtiloLiveDetailHost))
            .artwork
            .id,
        artB.id,
      );

      // 6. Closing tab C via its integrated tab close button leaves [A, B] with B still active.
      final closeTabC = find.byKey(
        ValueKey('venire_side_detail_tab_close_${artC.sourceId}:${artC.id}'),
      );
      await tester.ensureVisible(closeTabC);
      await tester.pumpAndSettle();
      await tester.tap(closeTabC);
      await tester.pumpAndSettle();
      final hostAfterCloseC = tester.widget<PtiloLiveDetailHost>(
        find.byType(PtiloLiveDetailHost),
      );
      expect(hostAfterCloseC.detailTabs.length, 2);
      expect(hostAfterCloseC.artwork.id, artB.id);

      // 7. Closing active detail B pops back to A and hides the multi-tab strip (1 tab left).
      tester
          .widget<PtiloLiveDetailHost>(find.byType(PtiloLiveDetailHost))
          .onClose();
      await tester.pumpAndSettle();
      expect(
        tester
            .widget<PtiloLiveDetailHost>(find.byType(PtiloLiveDetailHost))
            .artwork
            .id,
        artA.id,
      );
      expect(
        find.byKey(const ValueKey('ptilo_detail_multi_tab_strip')),
        findsNothing,
      );

      // 8. Re-open B then tap close-all pill -> returns directly to docked placeholder.
      tester
          .widget<PtiloIllustInspectorPane>(
            find.byType(PtiloIllustInspectorPane),
          )
          .onOpenArtwork(artB);
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('ptilo_detail_close_all_tabs')),
        findsOneWidget,
      );
      await tester.tap(
        find.byKey(const ValueKey('ptilo_detail_close_all_tabs')),
      );
      await tester.pumpAndSettle();
      expect(find.byType(PtiloLiveDetailHost), findsNothing);
      expect(find.byType(PtiloIllustInspectorPlaceholder), findsOneWidget);
    },
  );
}

Future<void> _start(WidgetTester tester, {double width = 1280.0}) async {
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
    TranslationProvider(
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
  );
  await tester.pumpAndSettle();
  final dynamic state = tester.state(find.byType(PtiloInteractiveWorkspace));
  state.selectTabForTest(PtiloTab.discover);
  await tester.pumpAndSettle();
}

final class _NoopDispatcher implements CapabilityDispatcher {
  @override
  Future<CapabilityResult> dispatch(CapabilityRequest request) async =>
      CapabilityResult.unhandled('No handler in tests');
}
