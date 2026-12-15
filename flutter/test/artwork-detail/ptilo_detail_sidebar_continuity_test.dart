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
    'docked sidebar shows placeholder when empty and preserves detail across artist bubble navigation',
    (tester) async {
      final controller = await _start(tester, width: 1250.0);

      // 1. No artwork selected on discover tab -> docked sidebar placeholder is shown.
      expect(find.byType(PtiloIllustInspectorPlaceholder), findsOneWidget);
      expect(find.byType(PtiloLiveDetailHost), findsNothing);

      // 2. Open an artwork -> placeholder replaced by detail host.
      final art = PtiloWorkspaceController.catalog.first;
      tester
          .widget<PtiloDiscoverView>(find.byType(PtiloDiscoverView))
          .onOpenDetail(art);
      await tester.pumpAndSettle();

      expect(find.byType(PtiloLiveDetailHost), findsOneWidget);
      expect(find.byType(PtiloIllustInspectorPlaceholder), findsNothing);
      final mainDetailState = tester.state(find.byType(PtiloLiveDetailHost));

      // 3. Open artist from detail inspector -> artist bubble focuses,
      //    and its empty docked sidebar shows placeholder.
      tester
          .widget<PtiloIllustInspectorPane>(
            find.byType(PtiloIllustInspectorPane),
          )
          .onOpenArtist();
      await tester.pumpAndSettle();

      expect(controller.bubbles.isWorkspaceFocused, isTrue);
      final artistAId = controller.bubbles.selectedWorkspaceId!;
      expect(find.byType(PtiloIllustInspectorPlaceholder), findsOneWidget);

      // 4. Open an artwork inside Artist A bubble, then open Artist B bubble.
      final secondArt = PtiloWorkspaceController.catalog[1];
      controller.openBubbleDetail(artistAId, secondArt);
      await tester.pumpAndSettle();
      expect(find.byType(PtiloLiveDetailHost), findsOneWidget);
      final artistADetailState = tester.state(find.byType(PtiloLiveDetailHost));

      controller.openArtistBubble('artist:999999', 'Other Artist');
      await tester.pumpAndSettle();
      expect(controller.bubbles.selectedWorkspaceId, 'artist:999999');
      expect(find.byType(PtiloIllustInspectorPlaceholder), findsOneWidget);

      // 5. Return to Artist A bubble -> Artist A detail sidebar is preserved.
      controller.bubbles.selectWorkspace(artistAId);
      await tester.pumpAndSettle();
      expect(
        tester.state(find.byType(PtiloLiveDetailHost)),
        same(artistADetailState),
      );

      // 6. Collapse back to main feed -> main tab detail sidebar is preserved.
      controller.bubbles.collapseToFeed();
      await tester.pumpAndSettle();
      expect(controller.bubbles.isWorkspaceFocused, isFalse);
      expect(
        tester.state(find.byType(PtiloLiveDetailHost)),
        same(mainDetailState),
      );
    },
  );

  testWidgets(
    'narrow width suppresses sidebar placeholder on both main tab and artist bubble',
    (tester) async {
      final controller = await _start(tester, width: 860.0);

      // 1. Main tab at narrow width (above phone breakpoint, below side-by-side threshold)
      //    must not render the sidebar placeholder or pop it as an overlay.
      expect(find.byType(PtiloIllustInspectorPlaceholder), findsNothing);
      expect(find.byType(PtiloDetailOverlayHost), findsNothing);

      // 2. Artist bubble at narrow width must also suppress the sidebar placeholder.
      controller.openArtistBubble('artist:999999', 'Other Artist');
      await tester.pumpAndSettle();
      expect(controller.bubbles.isWorkspaceFocused, isTrue);
      expect(find.byType(PtiloIllustInspectorPlaceholder), findsNothing);
      expect(find.byType(PtiloDockedDetailRow), findsNothing);
    },
  );

  testWidgets(
    'switching between desktop and mobile viewports with placeholder and detail never triggers GlobalKey or InheritedElement assertions',
    (tester) async {
      await _start(tester, width: 1250.0);
      expect(find.byType(PtiloIllustInspectorPlaceholder), findsOneWidget);

      // Desktop -> Mobile (placeholder disappears, shell switches to bottom dock).
      tester.view.physicalSize = const Size(420, 900);
      await tester.pumpAndSettle();
      expect(tester.takeException(), isNull);
      expect(find.byType(PtiloIllustInspectorPlaceholder), findsNothing);

      // Mobile -> Desktop (placeholder returns, shell switches back to sidebar).
      tester.view.physicalSize = const Size(1250, 900);
      await tester.pumpAndSettle();
      expect(tester.takeException(), isNull);
      expect(find.byType(PtiloIllustInspectorPlaceholder), findsOneWidget);

      // Open detail on active tab, switch to another tab, then toggle Desktop <-> Mobile.
      final art = PtiloWorkspaceController.catalog.first;
      tester
          .widget<PtiloDiscoverView>(find.byType(PtiloDiscoverView))
          .onOpenDetail(art);
      await tester.pumpAndSettle();
      expect(find.byType(PtiloLiveDetailHost), findsOneWidget);

      final dynamic state = tester.state(
        find.byType(PtiloInteractiveWorkspace),
      );
      state.selectTabForTest(PtiloTab.recommend);
      await tester.pumpAndSettle();

      tester.view.physicalSize = const Size(420, 900);
      await tester.pumpAndSettle();
      expect(tester.takeException(), isNull);

      tester.view.physicalSize = const Size(1250, 900);
      await tester.pumpAndSettle();
      expect(tester.takeException(), isNull);
    },
  );
}

Future<PtiloWorkspaceController> _start(
  WidgetTester tester, {
  double width = 1250.0,
}) async {
  tester.view.physicalSize = Size(width, 900);
  tester.view.devicePixelRatio = 1.0;
  addTearDown(tester.view.resetPhysicalSize);
  addTearDown(tester.view.resetDevicePixelRatio);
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
  return state.controllerForTest as PtiloWorkspaceController;
}

final class _NoopDispatcher implements CapabilityDispatcher {
  @override
  Future<CapabilityResult> dispatch(CapabilityRequest request) async =>
      CapabilityResult.unhandled('No handler in tests');
}
