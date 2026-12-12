import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:module_prisma/module_prisma.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_pawchive_catalog.dart';
import 'package:ptilo_flutter/features/settings/ptilo_pawchive_account_controller.dart';
import 'package:ptilo_flutter/core/ptilo_workspace_models.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_pawchive_strings.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:venire_secure_store/venire_secure_store.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

class _Backend implements PtiloCoreTransport {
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
  Future<void> connect() async {}
  @override
  Future<void> disconnect() async {}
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
    expect(method, 'settings.set');
    values[params['key'] as String] = params['value'];
    return const PtiloBridgeResponse(id: '1', ok: true);
  }
}

class _Site implements PawchiveAccountTransport, PrismaHttpTransport {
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

  @override
  Future<PawchiveRawResponse> send(
    String method,
    Uri uri, {
    Map<String, String> headers = const {},
    Map<String, String>? form,
  }) async {
    expect(method, 'GET');
    expect(uri.path, '/api/v1/account/favorites');
    expect(headers['Cookie'], 'session=fixture');
    return PawchiveRawResponse(statusCode: 200, body: jsonEncode(favorites));
  }
}

void main() {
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
            service: PawchiveAccountService(transport: site),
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
            home: Scaffold(
              body: Builder(
                builder: (context) {
                  return TextButton(
                    onPressed: () => openPtiloSearchPawchiveCatalog(
                      context,
                      client: client,
                      registry: registry,
                      settingsStore: store,
                      accountController: catalogAccount,
                      onOpenCreator: (_, _) {},
                      onOpenWork: (_, work) => openedWork = work,
                    ),
                    child: const Text('Open catalog'),
                  );
                },
              ),
            ),
          ),
        ),
      );
      await tester.tap(find.text('Open catalog'));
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
