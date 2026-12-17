import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_live_host.dart';
import 'package:ptilo_flutter/features/discover/ptilo_discover_view.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_view.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:venire_contracts/venire_contracts.dart';

void main() {
  testWidgets('discover detail menu retains separate tag bubbles', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(400, 890);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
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
    final PtiloWorkspaceController root = state.controllerForTest;
    root.setSearchQuery('original');
    tester
        .widget<PtiloDiscoverView>(find.byType(PtiloDiscoverView))
        .onOpenDetail(PtiloWorkspaceController.catalog.first);
    await tester.pumpAndSettle();
    Future<void> searchTag(String tag) async {
      tester
          .widget<PtiloLiveDetailHost>(find.byType(PtiloLiveDetailHost))
          .onSearchTagFromMenu!(tag);
      await tester.pumpAndSettle();
    }

    await searchTag('#ink');
    final first = root.bubbles.selectedWorkspaceId!;
    root.bubbles.collapseToFeed();
    await tester.pumpAndSettle();
    await searchTag('rain');
    expect(root.bubbles.selectedWorkspaceId, isNot(first));
    expect(root.searchQuery, 'original');
    expect(
      root.bubbles.workspaces.map((w) => w.metadata['query']),
      containsAll(['ink', 'rain']),
    );
    root.bubbles.selectWorkspace(first);
    await tester.pumpAndSettle();
    expect(
      tester
          .widget<PtiloSearchView>(find.byType(PtiloSearchView))
          .controller
          .searchQuery,
      'ink',
    );
  });
}

final class _NoopDispatcher implements CapabilityDispatcher {
  @override
  Future<CapabilityResult> dispatch(CapabilityRequest request) async =>
      CapabilityResult.unhandled('No handler in tests');
}
