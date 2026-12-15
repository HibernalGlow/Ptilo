import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_live_host.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_view.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:venire_contracts/venire_contracts.dart';

void main() {
  for (final width in [1280.0, 400.0, 360.0]) {
    testWidgets(
      'detail tag searches preserve the main search and nested results at $width',
      (tester) async {
        tester.view.physicalSize = Size(width, 890);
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
        final dynamic state = tester.state(
          find.byType(PtiloInteractiveWorkspace),
        );
        state.selectTabForTest(PtiloTab.search);
        await tester.pumpAndSettle();
        final main = tester.widget<PtiloSearchView>(
          find.byType(PtiloSearchView),
        );
        final root = main.controller;
        final original = PtiloWorkspaceController.catalog.first;
        final page = [original];
        root.setSearchQuery('original');
        root.remoteSearchItems = page;
        root.searchNextCursor = 'next';
        main.onOpenDetail(original);
        await tester.pumpAndSettle();
        PtiloLiveDetailHost detail() => tester
            .widgetList<PtiloLiveDetailHost>(find.byType(PtiloLiveDetailHost))
            .last;
        detail().onSearchTagFromMenu!(' ##ink ');
        await tester.pumpAndSettle();
        expect(root.searchQuery, 'original');
        final firstId = root.bubbles.selectedWorkspaceId;
        PtiloSearchView search(String query) => tester
            .widgetList<PtiloSearchView>(
              find.byType(PtiloSearchView, skipOffstage: false),
            )
            .singleWhere((v) => v.controller.searchQuery == query);
        final ink = search('ink');
        expect(ink.controller, isNot(same(root)));
        expect(ink.controller.bookmarkedIds, same(root.bookmarkedIds));
        final count = root.bubbles.workspaces.length;
        root.openDetailTagSearch('ink', original);
        await tester.pumpAndSettle();
        expect(root.bubbles.workspaces, hasLength(count));
        expect(search('ink').controller, same(ink.controller));
        ink.onOpenDetail(PtiloWorkspaceController.catalog[1]);
        await tester.pumpAndSettle();
        detail().onOpenTagSearch('rain');
        await tester.pumpAndSettle();
        expect(search('rain').controller, isNot(same(ink.controller)));
        expect(ink.controller.searchQuery, 'ink');
        root.bubbles.navigateBackInWorkspace();
        await tester.pumpAndSettle();
        expect(root.bubbles.selectedWorkspaceId, firstId);
        expect(search('ink').controller, same(ink.controller));
        root.bubbles.collapseToFeed();
        await tester.pumpAndSettle();
        expect(detail().artwork.id, original.id);
        expect(root.searchQuery, 'original');
        expect(root.remoteSearchItems, same(page));
        expect(root.searchNextCursor, 'next');
      },
    );
  }
}

final class _NoopDispatcher implements CapabilityDispatcher {
  @override
  Future<CapabilityResult> dispatch(CapabilityRequest request) async =>
      CapabilityResult.unhandled('No handler in tests');
}
