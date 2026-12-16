import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:module_prisma/module_prisma.dart'
    show PawchiveSourceAdapter, PrismaHttpTransport, PrismaHttpResponse;
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/settings/ptilo_pawchive_account_service.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_pawchive_catalog.dart';
import 'package:ptilo_flutter/features/settings/ptilo_pawchive_account_controller.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_pawchive_strings.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:venire_secure_store/venire_secure_store.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

class _Backend implements PtiloCoreTransport {
  _Backend({this.fallback});

  final PtiloCoreTransport? fallback;
  final values = <String, Object?>{};
  int workImports = 0;
  final works = <Map<String, Object?>>[
    {'sourceId': 'pixiv', 'nativeId': '999', 'title': 'Pixiv work'},
  ];

  @override
  String get transportName => 'settings-fixture';
  @override
  bool get isConnected => true;
  @override
  Future<void> connect() async => fallback?.connect();
  @override
  Future<void> disconnect() async => fallback?.disconnect();
  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    if (method == 'source_bookmark.list') {
      expect(params, {'sourceId': 'pawchive'});
      return PtiloBridgeResponse(
        id: '1',
        ok: true,
        result: {
          'ok': true,
          'data': {'items': works.toList()},
        },
      );
    }
    if (method == 'pawchive.import_post_favorites') {
      expect(params, {'session': 'fixture'});
      final firstImport = ++workImports == 1;
      if (firstImport) {
        works.add({
          'sourceId': 'pawchive',
          'nativeId': 'patreon:11:42',
          'title': 'Saved Pawchive work',
          'authorName': 'River',
          'pageUrls': ['https://file.pawchive.pw/work.jpg'],
        });
      }
      return PtiloBridgeResponse(
        id: '1',
        ok: true,
        result: {
          'ok': true,
          'data': {
            'added': firstImport ? 1 : 0,
            'existing': firstImport ? 0 : 1,
            'skipped': 0,
          },
        },
      );
    }
    if (fallback != null) return fallback!.invoke(method, params);
    expect(method, 'settings.set');
    values[params['key'] as String] = params['value'];
    return const PtiloBridgeResponse(id: '1', ok: true);
  }
}

class _Site implements PawchiveAccountApi, PrismaHttpTransport {
  final favorites = [
    {'id': '11', 'service': 'patreon', 'name': 'River'},
  ];

  @override
  Future<PrismaHttpResponse> get(
    Uri uri, {
    Map<String, String> headers = const {},
    Duration? timeout,
  }) async => const PrismaHttpResponse(
    statusCode: 200,
    body: '[]',
    decodedJson: <Object?>[],
  );

  List<PawchiveFavoriteCreator> get _creators => [
    for (final row in favorites)
      PawchiveFavoriteCreator(
        service: '${row['service']}',
        id: '${row['id']}',
        name: '${row['name']}',
      ),
  ];
  @override
  Future<PawchiveSession> loginWithCredentials({
    required String username,
    required String password,
    String baseUrl = PawchiveAccountService.defaultBaseUrl,
  }) async => PawchiveSession(
    username: username,
    cookie: 'fixture',
    favorites: _creators,
  );
  @override
  Future<PawchiveSession> loginWithCookie({
    required String cookie,
    String username = '',
    String baseUrl = PawchiveAccountService.defaultBaseUrl,
  }) async => PawchiveSession(
    username: username.isEmpty ? 'Pawchive' : username,
    cookie: PawchiveAccountService.normalizeCookie(cookie),
    favorites: _creators,
  );
  @override
  Future<List<PawchiveFavoriteCreator>> fetchFavorites({
    required String cookie,
    String baseUrl = PawchiveAccountService.defaultBaseUrl,
  }) async => _creators;
  @override
  Future<bool> setFavorite({
    required String cookie,
    required String service,
    required String creatorId,
    required bool favorite,
  }) async {
    if (favorite) {
      favorites.add({'id': creatorId, 'service': service, 'name': creatorId});
    } else {
      favorites.removeWhere((row) => row['id'] == creatorId);
    }
    return true;
  }

  @override
  Future<int> pushMissing({
    required String cookie,
    required Iterable<({String service, String id})> local,
  }) async => 0;
}

void main() {
  testWidgets('creator directory collapses on back and tab switches', (
    tester,
  ) async {
    SharedPreferences.setMockInitialValues({});
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = const Size(1280, 850);
    addTearDown(tester.view.resetDevicePixelRatio);
    addTearDown(tester.view.resetPhysicalSize);
    final registry = ContentSourceRegistry.instance;
    final previous = registry.byId('pawchive');
    registry.register(PawchiveSourceAdapter(transport: _Site()));
    addTearDown(() {
      if (previous == null) {
        registry.unregister('pawchive');
      } else {
        registry.register(previous);
      }
    });
    final client = PtiloCoreClient(
      transport: _Backend(fallback: LoopbackPtiloTransport()),
    );
    final store = PtiloSettingsStore(client: client);
    addTearDown(store.dispose);
    try {
      await tester.pumpWidget(
        TranslationProvider(
          child: MaterialApp(
            home: PtiloInteractiveWorkspace(
              dispatcher: _NoopDispatcher(),
              client: client,
              settingsStore: store,
              embedded: true,
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
      PtiloNavigationShell shell() => tester.widget<PtiloNavigationShell>(
        find.byType(PtiloNavigationShell),
      );
      final bubbles = shell().bubbleController;
      int catalogBubbleCount() => bubbles.workspaces
          .where((item) => item.workspaceId == ptiloPawchiveCatalogWorkspaceId)
          .length;
      void selectTab(PtiloTab tab) => shell().onTabSelect(tab);
      final entry = find.byKey(const ValueKey('ptilo_search_artists_btn'));
      final catalog = find.byType(PtiloSearchPawchiveCatalog);
      final favoriteTab = find.byKey(
        const ValueKey('creator_list_tab_favorites'),
      );

      selectTab(PtiloTab.search);
      await tester.pumpAndSettle();
      await tester.tap(entry);
      await tester.pumpAndSettle();
      expect(catalog, findsOneWidget);
      expect(Navigator.of(tester.element(catalog)).canPop(), isFalse);
      final originalCatalog = tester.state(catalog);
      expect(
        bubbles.activeWorkspace?.workspaceId,
        ptiloPawchiveCatalogWorkspaceId,
      );
      expect(bubbles.activeWorkspace?.pinnedAsBubble, isTrue);
      expect(
        bubbles.activeWorkspace?.subtitle,
        tester.element(catalog).pawchiveStrings.creatorDirectory,
      );
      await tester.tap(favoriteTab);
      await tester.pumpAndSettle();
      final works = find.text(
        tester.element(catalog).pawchiveStrings.favoriteWorks,
      );
      await tester.tap(works);
      await tester.pumpAndSettle();
      final emptyWorks = find.text(
        tester.element(catalog).pawchiveStrings.noSavedWorks,
      );
      expect(emptyWorks, findsOneWidget);

      await tester.binding.handlePopRoute();
      await tester.pumpAndSettle();
      expect(catalog, findsNothing);
      expect(bubbles.isWorkspaceFocused, isFalse);
      expect(catalogBubbleCount(), 1);

      await tester.tap(entry);
      await tester.pumpAndSettle();
      expect(tester.state(catalog), same(originalCatalog));
      expect(emptyWorks, findsOneWidget);
      expect(catalogBubbleCount(), 1);

      selectTab(PtiloTab.discover);
      await tester.pumpAndSettle();
      expect(catalog, findsNothing);
      expect(bubbles.isWorkspaceFocused, isFalse);
      bubbles.selectWorkspace(ptiloPawchiveCatalogWorkspaceId);
      await tester.pumpAndSettle();
      expect(tester.state(catalog), same(originalCatalog));
      expect(emptyWorks, findsOneWidget);

      final back = find.descendant(
        of: catalog,
        matching: find.byTooltip(t.ptilo.back_one_level),
      );
      await tester.tap(back);
      await tester.pumpAndSettle();
      expect(catalog, findsNothing);
      expect(catalogBubbleCount(), 1);
    } finally {
      await tester.pumpWidget(const SizedBox.shrink());
    }
  });

  testWidgets(
    'saved work opens inside the catalog bubble and back keeps favorites',
    (tester) async {
      SharedPreferences.setMockInitialValues({});
      tester.view.devicePixelRatio = 1;
      tester.view.physicalSize = const Size(1280, 850);
      addTearDown(tester.view.resetDevicePixelRatio);
      addTearDown(tester.view.resetPhysicalSize);
      final registry = ContentSourceRegistry.instance;
      final previous = registry.byId('pawchive');
      registry.register(PawchiveSourceAdapter(transport: _Site()));
      addTearDown(() {
        if (previous == null) {
          registry.unregister('pawchive');
        } else {
          registry.register(previous);
        }
      });
      final backend = _Backend(fallback: LoopbackPtiloTransport());
      backend.works.add({
        'sourceId': 'pawchive',
        'nativeId': 'patreon:11:42',
        'title': 'Saved Pawchive work',
        'authorName': 'River',
        'pageUrls': ['https://file.pawchive.pw/work.jpg'],
      });
      final client = PtiloCoreClient(transport: backend);
      final store = PtiloSettingsStore(client: client);
      addTearDown(store.dispose);
      try {
        await tester.pumpWidget(
          TranslationProvider(
            child: MaterialApp(
              home: PtiloInteractiveWorkspace(
                dispatcher: _NoopDispatcher(),
                client: client,
                settingsStore: store,
                embedded: true,
              ),
            ),
          ),
        );
        await tester.pumpAndSettle();
        final shell = tester.widget<PtiloNavigationShell>(
          find.byType(PtiloNavigationShell),
        );
        final bubbles = shell.bubbleController;
        shell.onTabSelect(PtiloTab.search);
        await tester.pumpAndSettle();
        await tester.tap(
          find.byKey(const ValueKey('ptilo_search_artists_btn')),
        );
        await tester.pumpAndSettle();
        final catalog = find.byType(PtiloSearchPawchiveCatalog);
        final strings = tester.element(catalog).pawchiveStrings;
        await tester.tap(
          find.byKey(const ValueKey('creator_list_tab_favorites')),
        );
        await tester.pumpAndSettle();
        await tester.tap(find.text(strings.favoriteWorks));
        await tester.pumpAndSettle();
        final workTile = find.byKey(const ValueKey('pawchive:patreon:11:42'));
        expect(workTile, findsOneWidget);

        await tester.tap(workTile);
        await tester.pump();
        await tester.pump(const Duration(milliseconds: 400));
        expect(
          bubbles.activeWorkspace?.workspaceId,
          ptiloPawchiveCatalogWorkspaceId,
        );
        expect(bubbles.activeWorkspace?.localDetailStack, ['patreon:11:42']);
        expect(
          bubbles.workspaces.where(
            (item) => item.workspaceId == 'booru:pawchive:patreon:11',
          ),
          isEmpty,
        );

        await tester.binding.handlePopRoute();
        await tester.pump();
        await tester.pump(const Duration(milliseconds: 400));
        expect(workTile, findsOneWidget);
        expect(bubbles.activeWorkspace?.localDetailStack, isEmpty);
        expect(bubbles.isWorkspaceFocused, isTrue);
        expect(find.text('推荐画师'), findsNothing);
      } finally {
        await tester.pumpWidget(const SizedBox.shrink());
      }
    },
  );

  testWidgets(
    'creator catalog restores the settings account and shares favorites',
    (tester) async {
      SharedPreferences.setMockInitialValues({});
      final site = _Site();
      final registry = ContentSourceRegistry()
        ..register(PawchiveSourceAdapter(transport: site));
      final backend = _Backend();
      final client = PtiloCoreClient(transport: backend);
      final store = PtiloSettingsStore(client: client);
      final keychain = MemoryVenireSecureStore();
      PtiloPawchiveAccountController accountController() =>
          PtiloPawchiveAccountController(
            settingsStore: store,
            secureStore: keychain,
            service: site,
          );
      final settingsAccount = accountController();
      final catalogAccount = accountController();
      addTearDown(settingsAccount.dispose);
      addTearDown(catalogAccount.dispose);
      addTearDown(store.dispose);
      expect(
        await settingsAccount.loginWithCookie('fixture', user: 'RiverUser'),
        isTrue,
      );
      expect(catalogAccount.loggedIn, isFalse);

      PtiloArtworkItem? openedWork;
      await tester.pumpWidget(
        TranslationProvider(
          child: MaterialApp(
            home: PtiloSearchPawchiveCatalog(
              client: client,
              registry: registry,
              settingsStore: store,
              accountController: catalogAccount,
              onOpenCreator: (_, _) {},
              onOpenWork: (_, work) => openedWork = work,
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
      await tester.tap(
        find.byKey(const ValueKey('creator_list_tab_favorites')),
      );
      await tester.pumpAndSettle();
      expect(find.text('River'), findsOneWidget);

      await tester.tap(find.byKey(const ValueKey('creator_list_accounts_btn')));
      await tester.pumpAndSettle();
      expect(
        find.text(t.ptilo.pawchive_logged_in(user: 'RiverUser', count: 1)),
        findsOneWidget,
      );
      expect(find.byKey(const ValueKey('ptilo_pawchive_login')), findsNothing);

      site.favorites.add({'id': '22', 'service': 'fanbox', 'name': 'Pond'});
      await tester.tap(find.byKey(const ValueKey('ptilo_pawchive_import')));
      await tester.pumpAndSettle();
      await tester.tap(find.byTooltip(t.ptilo.close));
      await tester.pumpAndSettle();
      expect(find.text('Pond'), findsOneWidget);

      final pond = find
          .ancestor(of: find.text('Pond'), matching: find.byType(Row))
          .last;
      await tester.tap(
        find.descendant(of: pond, matching: find.byTooltip('取消收藏')),
      );
      await tester.pumpAndSettle();
      expect(find.text('Pond'), findsNothing);
      expect(site.favorites.map((row) => row['id']), ['11']);
      expect(settingsAccount.creatorHandles, ['booru:pawchive:patreon:11']);
      expect(backend.values[ptiloPawchiveCreatorsKey], isNot(contains('Pond')));

      final strings = tester
          .element(find.byKey(const ValueKey('creator_list_tab_favorites')))
          .pawchiveStrings;
      await tester.tap(find.text(strings.favoriteWorks));
      await tester.pumpAndSettle();
      expect(find.text(strings.noSavedWorks), findsOneWidget);
      expect(find.text('Pixiv work'), findsNothing);

      final importSync = find.byKey(
        const ValueKey('ptilo_favorite_works_import_sync'),
      );
      expect(find.text(strings.importWorks), findsOneWidget);
      await tester.tap(importSync);
      await tester.pumpAndSettle();
      expect(backend.workImports, 1);
      expect(
        find.byKey(const ValueKey('ptilo_site_login_pawchive')),
        findsNothing,
      );
      expect(find.text(strings.syncWorks), findsOneWidget);
      expect(
        find.text(strings.worksImported(added: 1, existing: 0)),
        findsOneWidget,
      );

      await tester.tap(importSync);
      await tester.pumpAndSettle();
      expect(backend.workImports, 2);
      expect(
        find.text(strings.worksImported(added: 0, existing: 1)),
        findsOneWidget,
      );

      await catalogAccount.logout();
      await tester.pumpAndSettle();
      await tester.tap(importSync);
      await tester.pumpAndSettle();
      expect(backend.workImports, 2);
      await tester.enterText(
        find.byKey(const ValueKey('ptilo_pawchive_secret')),
        'session=fixture',
      );
      await tester.tap(find.byKey(const ValueKey('ptilo_pawchive_login')));
      await tester.pumpAndSettle();
      await tester.tap(find.byTooltip(t.ptilo.close));
      await tester.pumpAndSettle();
      expect(backend.workImports, 3);

      expect(find.text(strings.noSavedWorks), findsNothing);
      final work = find.byKey(const ValueKey('pawchive:patreon:11:42'));
      expect(work, findsOneWidget);
      await tester.tap(work);
      expect(openedWork?.id, 'patreon:11:42');
      expect(openedWork?.artistId, 'booru:pawchive:patreon:11');
      expect(openedWork?.pageUrls, ['https://file.pawchive.pw/work.jpg']);
      await tester.tap(find.text(strings.favoriteCreators));
      await tester.pumpAndSettle();
      expect(find.text('River'), findsOneWidget);
    },
  );
}

class _NoopDispatcher implements CapabilityDispatcher {
  @override
  Future<CapabilityResult> dispatch(CapabilityRequest request) async =>
      CapabilityResult.unhandled('Not used by this fixture');
}
