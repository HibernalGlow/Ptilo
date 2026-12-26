import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_live_host.dart';
import 'package:ptilo_flutter/features/discover/ptilo_discover_view.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_view.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_bento_home.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_view.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

void main() {
  for (final width in [550.0, 1250.0]) {
    testWidgets('main feed survives detail, tab and bubble focus at $width', (
      tester,
    ) async {
      final controller = await _start(tester, width: width);
      final discover = find.byType(PtiloDiscoverView);
      final original = tester.state(discover);
      final scrollable = _discoverScrollable(tester);
      final position = scrollable.position;
      expect(position.maxScrollExtent, greaterThan(0));
      final offset = position.maxScrollExtent * .5;
      position.jumpTo(offset);
      await tester.pumpAndSettle();
      final discoverView = tester.widget<PtiloDiscoverView>(discover);
      discoverView.onOpenDetail(PtiloWorkspaceController.catalog.first);
      await tester.pumpAndSettle();
      final detail = find.byType(PtiloLiveDetailHost);
      expect(detail, findsOneWidget);
      expect(tester.state(discover), same(original));
      final inspector = tester.state(detail);
      _shell(tester).onTabSelect(PtiloTab.me);
      await tester.pumpAndSettle();
      expect(detail, findsNothing);
      _shell(tester).onTabSelect(PtiloTab.discover);
      await tester.pumpAndSettle();
      expect(tester.state(detail), same(inspector));
      tester.widget<PtiloLiveDetailHost>(detail).onClose();
      await tester.pumpAndSettle();
      expect(_discoverScrollable(tester), same(scrollable));
      expect(scrollable.position.pixels, closeTo(offset, .01));

      _shell(tester).onTabSelect(PtiloTab.me);
      await tester.pumpAndSettle();
      _shell(tester).onTabSelect(PtiloTab.discover);
      await tester.pumpAndSettle();
      expect(_discoverScrollable(tester), same(scrollable));
      expect(scrollable.position.pixels, closeTo(offset, .01));

      controller.bubbles.openSpecialPanel(SpecialPanelKind.settings);
      await tester.pumpAndSettle();
      expect(discover, findsNothing);
      controller.bubbles.collapseToFeed();
      await tester.pumpAndSettle();
      expect(tester.state(discover), same(original));
      expect(_discoverScrollable(tester), same(scrollable));
      expect(scrollable.position.pixels, closeTo(offset, .01));
    });
  }

  for (final (width, tagSearch, swipeBack) in [
    (400.0, false, false),
    (550.0, false, true),
    (1250.0, true, false),
  ]) {
    testWidgets('search bubble keeps its viewport behind an artist at $width', (
      tester,
    ) async {
      final controller = await _start(tester, width: width);
      final bubbles = controller.bubbles;
      if (tagSearch) {
        controller.openDetailTagSearch(
          'result',
          PtiloWorkspaceController.catalog.first,
        );
      } else {
        bubbles.openSpecialPanel(SpecialPanelKind.search);
      }
      await tester.pumpAndSettle();
      final searchId = bubbles.selectedWorkspaceId!;
      final search = tester
          .widget<PtiloSearchView>(find.byType(PtiloSearchView))
          .controller;
      search.recommendItems = List.generate(80, _searchResult);
      search.setSearchQuery('result');
      await tester.pumpAndSettle();
      final page = find.byKey(const ValueKey('ptilo_search_page'));
      final scrollable = _scrollableInside(tester, page);
      final position = scrollable.position;
      position.jumpTo(position.maxScrollExtent * .5);
      await tester.pumpAndSettle();
      final offset = position.pixels;
      expect(offset, greaterThan(0));
      final cards = find.descendant(
        of: page,
        matching: find.byType(PtiloOverlayArtworkCard),
      );
      final author = find
          .descendant(of: cards, matching: find.byType(PtiloArtistIdentityRow))
          .hitTestable()
          .first;
      final card = tester.widget<PtiloOverlayArtworkCard>(
        find.ancestor(
          of: author,
          matching: find.byType(PtiloOverlayArtworkCard),
        ),
      );
      final anchor = find.byWidgetPredicate(
        (w) =>
            w is PtiloOverlayArtworkCard &&
            w.sourcePrefix == 'search' &&
            w.artwork.id == card.artwork.id,
      );
      final originalY = tester.getTopLeft(anchor).dy;

      if (swipeBack) {
        final left = tester.getTopLeft(page).dx;
        await _sendBackGesture(tester, 'startBackGesture', progress: .5);
        await tester.pump();
        expect(tester.getTopLeft(page).dx, greaterThan(left));
        expect(_scrollableInside(tester, page), same(scrollable));
        expect(scrollable.position.pixels, closeTo(offset, .01));
        await _sendBackGesture(tester, 'cancelBackGesture');
        await tester.pumpAndSettle();
        expect(bubbles.selectedWorkspaceId, searchId);
        expect(scrollable.position, same(position));
        expect(tester.getTopLeft(anchor).dy, closeTo(originalY, .01));
      }

      await tester.tap(author);
      await tester.pumpAndSettle();
      expect(bubbles.activeWorkspace?.kind, WorkspaceBubbleKind.artist);
      expect(scrollable.mounted, isTrue);
      expect(scrollable.position, same(position));
      expect(position.pixels, closeTo(offset, .01));

      if (tagSearch) {
        bubbles.selectWorkspace(searchId);
      } else if (swipeBack) {
        await _sendBackGesture(tester, 'startBackGesture', progress: .5);
        await tester.pump();
        expect(scrollable.mounted, isTrue);
        expect(scrollable.position, same(position));
        expect(position.pixels, closeTo(offset, .01));
        await _sendBackGesture(tester, 'cancelBackGesture');
        await tester.pumpAndSettle();
        expect(bubbles.activeWorkspace?.kind, WorkspaceBubbleKind.artist);
        await _sendBackGesture(tester, 'startBackGesture', progress: .5);
        await tester.pump();
        await _sendBackGesture(tester, 'commitBackGesture');
      } else {
        await tester.binding.handlePopRoute();
      }
      // 首帧就应在原位，不能依赖后续的进度恢复。
      await tester.pump(const Duration(milliseconds: 16));
      expect(bubbles.selectedWorkspaceId, searchId);
      expect(page, findsOneWidget);
      expect(_scrollableInside(tester, page), same(scrollable));
      expect(position.pixels, closeTo(offset, .01));
      expect(tester.getTopLeft(anchor).dy, closeTo(originalY, .01));
      await tester.pumpAndSettle();
      expect(position.pixels, closeTo(offset, .01));
      expect(tester.getTopLeft(anchor).dy, closeTo(originalY, .01));
    });
  }

  testWidgets('bubble state is keyed by workspace and survives mode changes', (
    tester,
  ) async {
    final controller = await _start(tester);
    final bubbles = controller.bubbles;
    bubbles.openSpecialPanel(SpecialPanelKind.search);
    await tester.pumpAndSettle();
    final searchId = bubbles.selectedWorkspaceId!;
    final search = find.byType(PtiloSearchView);
    final session = tester.widget<PtiloSearchView>(search).controller;
    session.recommendItems = List.generate(80, _searchResult);
    session.setSearchQuery('result');
    await tester.pumpAndSettle();
    final scrollable = _scrollableInside(tester, search);
    final offset = scrollable.position.maxScrollExtent * .4;
    expect(offset, greaterThan(0));
    scrollable.position.jumpTo(offset);
    await tester.pumpAndSettle();
    void expectRetained() {
      expect(scrollable.mounted, isTrue);
      expect(scrollable.position.pixels, closeTo(offset, .01));
    }

    final searchState = tester.state(search);
    final art = session.recommendItems.first;
    controller.openBubbleDetail(searchId, art, page: 0);
    await tester.pumpAndSettle();
    final detail = find.byType(PtiloLiveDetailHost);
    final detailState = tester.state(detail);

    bubbles.openSpecialPanel(SpecialPanelKind.settings);
    await tester.pumpAndSettle();
    final settings = find.byType(PtiloSettingsView);
    final settingsState = tester.state(settings);
    expect(detail, findsNothing);
    expectRetained();
    bubbles.selectWorkspace(searchId);
    await tester.pumpAndSettle();
    expect(tester.state(detail), same(detailState));
    bubbles.popOneLevel();
    await tester.pumpAndSettle();
    expect(detail, findsNothing);
    expect(tester.state(search), same(searchState));
    expect(_scrollableInside(tester, search), same(scrollable));
    expectRetained();

    bubbles.setWindowMode(WorkspaceWindowMode.floating);
    await tester.pumpAndSettle();
    expect(tester.state(search), same(searchState));
    bubbles.setWindowMode(WorkspaceWindowMode.fullscreen);
    await tester.pumpAndSettle();
    expect(tester.state(search), same(searchState));
    expectRetained();
    bubbles.collapseToFeed();
    await tester.pumpAndSettle();
    expect(search, findsNothing);
    bubbles.selectWorkspace(searchId);
    await tester.pumpAndSettle();
    expect(tester.state(search), same(searchState));
    expectRetained();
    bubbles.openSpecialPanel(SpecialPanelKind.settings);
    await tester.pumpAndSettle();
    expect(tester.state(settings), same(settingsState));
  });

  testWidgets('crossing the mobile breakpoint does not remount main pages', (
    tester,
  ) async {
    await _start(tester);
    final discover = find.byType(PtiloDiscoverView);
    final original = tester.state(discover);
    final scrollable = _discoverScrollable(tester);
    final offset = scrollable.position.maxScrollExtent * .4;
    scrollable.position.jumpTo(offset);
    await tester.pumpAndSettle();
    tester.view.physicalSize = const Size(550, 780);
    await tester.pumpAndSettle();
    expect(tester.state(discover), same(original));
    expect(_discoverScrollable(tester), same(scrollable));
    tester.view.physicalSize = const Size(1500, 780);
    await tester.pumpAndSettle();
    expect(tester.state(discover), same(original));
    expect(_discoverScrollable(tester), same(scrollable));
    expect(scrollable.position.pixels, closeTo(offset, .01));
  });

  testWidgets(
    'shelf checkpoint survives a new app without a restoration bundle',
    (tester) async {
      final storage = <String, Map<String, Object?>>{};
      await _start(
        tester,
        width: 550,
        transport: _CheckpointTransport(storage),
      );
      final page = find.byKey(const ValueKey('ptilo_discover_page'));
      await tester.drag(page, const Offset(0, -290));
      await tester.pumpAndSettle();
      final oldScrollable = _discoverScrollable(tester);
      final offset = oldScrollable.position.pixels;
      expect(offset, greaterThan(0));
      final key = storage.keys.singleWhere(
        (key) => key.endsWith('discover.shelf'),
      );
      expect(storage[key]?['pixels'], closeTo(offset, .01));

      // A programmatic correction is not an explicit refresh or return to top.
      oldScrollable.position.jumpTo(0);
      await tester.pumpAndSettle();
      _shell(tester).onTabSelect(PtiloTab.me);
      await tester.pumpAndSettle();
      await tester.pumpWidget(const SizedBox.shrink());
      await tester.pumpAndSettle();
      expect(storage[key]?['pixels'], closeTo(offset, .01));

      await _start(
        tester,
        width: 550,
        transport: _CheckpointTransport(storage),
      );
      final current = _discoverScrollable(tester);
      expect(current, isNot(same(oldScrollable)));
      expect(current.position.pixels, closeTo(offset, .01));
      await tester.drag(page, Offset(0, offset + 250));
      await tester.pumpAndSettle();
      expect(current.position.pixels, 0);
      expect(storage[key]?['pixels'], 0);
    },
  );

  testWidgets('only a committed refresh clears the shelf checkpoint at top', (
    tester,
  ) async {
    final storage = <String, Map<String, Object?>>{};
    final transport = _CheckpointTransport(storage);
    await _start(tester, width: 550, transport: transport);
    final page = find.byKey(const ValueKey('ptilo_discover_page'));
    await tester.drag(page, const Offset(0, -290));
    await tester.pumpAndSettle();
    final position = _discoverScrollable(tester).position;
    final savedOffset = position.pixels;
    expect(savedOffset, greaterThan(0));
    final key = storage.keys.singleWhere(
      (key) => key.endsWith('discover.shelf'),
    );
    expect(storage[key]?['pixels'], savedOffset);

    // Simulate a layout correction: it is not an intentional return to top.
    position.jumpTo(0);
    await tester.pumpAndSettle();
    await tester.drag(page, const Offset(0, 70));
    await tester.pumpAndSettle();
    expect(storage[key]?['pixels'], savedOffset);

    final refreshes = transport.trendingRequests;
    final gesture = await tester.startGesture(tester.getCenter(page));
    for (var step = 0; step < 68; step++) {
      await gesture.moveBy(const Offset(0, 8));
      await tester.pump(const Duration(milliseconds: 16));
    }
    expect(transport.trendingRequests, refreshes);
    expect(storage[key]?['pixels'], savedOffset);
    await gesture.up();
    await tester.pumpAndSettle();
    expect(transport.trendingRequests, refreshes + 1);
    expect(position.pixels, 0);
    expect(storage[key]?['pixels'], 0);
  });

  testWidgets('Discover shelf and child channel survive a round trip', (
    tester,
  ) async {
    await _start(tester);
    final shelf = _discoverScrollable(tester);
    final openChannel = find
        .byTooltip('${t.ptilo.feed}（长按调整密度）')
        .hitTestable();
    await tester.tap(openChannel);
    await tester.pumpAndSettle();
    final back = find.byKey(const ValueKey('ptilo_discover_subchannel_back'));
    final channel = _scrollableInside(tester, find.byType(PtiloDiscoverView));
    await tester.tap(back);
    await tester.pumpAndSettle();
    expect(_discoverScrollable(tester), same(shelf));
    await tester.tap(openChannel);
    await tester.pumpAndSettle();
    expect(
      _scrollableInside(tester, find.byType(PtiloDiscoverView)),
      same(channel),
    );
  });

  testWidgets('Settings home and visited section retain their viewports', (
    tester,
  ) async {
    await _start(tester, width: 550);
    _shell(tester).onTabSelect(PtiloTab.settings);
    await tester.pumpAndSettle();
    final home = find.byType(PtiloSettingsBentoHome);
    final homeScroll = _scrollableInside(tester, home);
    final offset = homeScroll.position.maxScrollExtent * .5;
    expect(offset, greaterThan(0));
    homeScroll.position.jumpTo(offset);
    await tester.pumpAndSettle();
    void openCards() => tester
        .widget<PtiloSettingsBentoHome>(home)
        .onSelectSection(PtiloSettingSection.cards);
    // Use the tile callback without scrolling the home viewport back to the top.
    openCards();
    await tester.pumpAndSettle();
    final details = find.byKey(const ValueKey('visual_cards'));
    final detailsScroll = _scrollableInside(tester, details);
    final detailsOffset = detailsScroll.position.maxScrollExtent * .5;
    expect(detailsOffset, greaterThan(0));
    detailsScroll.position.jumpTo(detailsOffset);
    await tester.pumpAndSettle();
    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();
    expect(_scrollableInside(tester, home), same(homeScroll));
    expect(homeScroll.position.pixels, closeTo(offset, .01));
    openCards();
    await tester.pumpAndSettle();
    expect(_scrollableInside(tester, details), same(detailsScroll));
    expect(detailsScroll.position.pixels, closeTo(detailsOffset, .01));
  });

  testWidgets('restoration recreates the tab and its saved viewport', (
    tester,
  ) async {
    await _start(tester, restore: true);
    final scrollable = _discoverScrollable(tester);
    final offset = scrollable.position.maxScrollExtent * .5;
    expect(offset, greaterThan(0));
    scrollable.position.jumpTo(offset);
    await tester.pumpAndSettle();
    _shell(tester).onTabSelect(PtiloTab.me);
    await tester.pumpAndSettle();
    await tester.restartAndRestore();
    await tester.pumpAndSettle();
    expect(_shell(tester).activeTab, PtiloTab.me);
    _shell(tester).onTabSelect(PtiloTab.discover);
    await tester.pumpAndSettle();
    expect(_discoverScrollable(tester), isNot(same(scrollable)));
    expect(_discoverScrollable(tester).position.pixels, closeTo(offset, .01));
  });

  testWidgets('bubble local detail consumes system back before search landing', (
    tester,
  ) async {
    final controller = await _start(tester, width: 550);
    final bubbles = controller.bubbles;
    bubbles.openSpecialPanel(SpecialPanelKind.search);
    await tester.pumpAndSettle();
    await tester.enterText(
      find.byKey(const ValueKey('ptilo_search_input')).first,
      '白面鸮',
    );
    await tester.tap(
      find.byKey(const ValueKey('ptilo_search_submit_btn')).first,
    );
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('ptilo_search_results_title')),
      findsOneWidget,
    );
    expect(
      find.byKey(const ValueKey('ptilo_search_results_more_btn')),
      findsOneWidget,
    );

    final searchId = bubbles.selectedWorkspaceId!;
    final art = PtiloWorkspaceController.catalog.first;
    controller.openBubbleDetail(searchId, art);
    await tester.pumpAndSettle();
    expect(find.byType(PtiloLiveDetailHost), findsOneWidget);

    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();

    expect(bubbles.activeWorkspace?.localDetailStack, isEmpty);
    expect(find.byType(PtiloLiveDetailHost), findsNothing);
    expect(find.byType(PtiloSearchView), findsOneWidget);
    expect(
      find.byKey(const ValueKey('ptilo_search_results_title')),
      findsOneWidget,
    );
    expect(bubbles.isWorkspaceFocused, isTrue);
  });
}

Future<void> _sendBackGesture(
  WidgetTester tester,
  String method, {
  double? progress,
}) async {
  final event = progress == null
      ? null
      : {
          'touchOffset': [12.0, 420.0],
          'progress': progress,
          'swipeEdge': 0,
        };
  await tester.binding.defaultBinaryMessenger.handlePlatformMessage(
    SystemChannels.backGesture.name,
    const StandardMethodCodec().encodeMethodCall(MethodCall(method, event)),
    (ByteData? _) {},
  );
}

PtiloArtworkItem _searchResult(int index) => PtiloArtworkItem(
  id: '${index + 1}',
  title: 'Result $index',
  translatedTitle: 'Result $index',
  artistId: 'artist:$index',
  artistName: 'Artist $index',
  translatedArtistName: 'Artist $index',
  width: 900,
  height: 1200,
  pageCount: 1,
  bookmarkCount: 1,
  tags: const ['result'],
  topColor: Colors.blue,
  bottomColor: Colors.indigo,
  artistStatus: PtiloWorkspaceController.catalog.first.artistStatus,
);

ScrollableState _discoverScrollable(WidgetTester tester) => _scrollableInside(
  tester,
  find.byKey(const ValueKey('ptilo_discover_page')),
);

ScrollableState _scrollableInside(WidgetTester tester, Finder page) =>
    tester.state<ScrollableState>(
      find.descendant(of: page, matching: find.byType(Scrollable)).first,
    );

PtiloNavigationShell _shell(WidgetTester tester) =>
    tester.widget(find.byType(PtiloNavigationShell));

Future<PtiloWorkspaceController> _start(
  WidgetTester tester, {
  double width = 1250,
  bool restore = false,
  PtiloCoreTransport? transport,
}) async {
  const secureStorage = MethodChannel(
    'plugins.it_nomads.com/flutter_secure_storage',
  );
  final messenger =
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;
  messenger.setMockMethodCallHandler(secureStorage, (_) async => null);
  addTearDown(() => messenger.setMockMethodCallHandler(secureStorage, null));
  tester.view.devicePixelRatio = 1;
  tester.view.physicalSize = Size(width, 780);
  addTearDown(tester.view.resetDevicePixelRatio);
  addTearDown(tester.view.resetPhysicalSize);
  await tester.pumpWidget(
    TranslationProvider(
      child: MaterialApp(
        restorationScopeId: restore ? 'surface_test' : null,
        theme: ThemeData(splashFactory: InkRipple.splashFactory),
        home: PtiloInteractiveWorkspace(
          dispatcher: _NoopDispatcher(),
          client: PtiloCoreClient(
            transport: transport ?? LoopbackPtiloTransport(),
          ),
        ),
      ),
    ),
  );
  await tester.pumpAndSettle();
  if (_shell(tester).activeTab != PtiloTab.discover) {
    _shell(tester).onTabSelect(PtiloTab.discover);
    await tester.pumpAndSettle();
  }
  final dynamic state = tester.state(find.byType(PtiloInteractiveWorkspace));
  return state.controllerForTest as PtiloWorkspaceController;
}

final class _NoopDispatcher implements CapabilityDispatcher {
  @override
  Future<CapabilityResult> dispatch(CapabilityRequest request) async =>
      CapabilityResult.unhandled('No handler in tests');
}

final class _CheckpointTransport implements PtiloCoreTransport {
  _CheckpointTransport(this.storage);

  final Map<String, Map<String, Object?>> storage;
  final _base = LoopbackPtiloTransport();
  int trendingRequests = 0;

  @override
  bool get isConnected => _base.isConnected;
  @override
  String get transportName => _base.transportName;
  @override
  Future<void> connect() => _base.connect();
  @override
  Future<void> disconnect() => _base.disconnect();

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    if (method == 'search.trending_tags') trendingRequests++;
    final key = params['workspaceId'];
    if (key is String && key.startsWith('flutter.viewport.')) {
      if (method == 'workspace.session.save') {
        storage[key] = Map<String, Object?>.from(params['snapshot'] as Map);
      }
      if (method == 'workspace.session.get' ||
          method == 'workspace.session.save') {
        return PtiloBridgeResponse(
          id: method,
          ok: true,
          result: storage[key] ?? <String, Object?>{},
        );
      }
    }
    return _base.invoke(method, params);
  }
}
