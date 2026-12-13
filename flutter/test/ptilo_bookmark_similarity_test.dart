import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/library/ptilo_bookmark_row.dart';
import 'package:ptilo_flutter/features/library/ptilo_library_and_following_views.dart';
import 'package:ptilo_flutter/features/library/ptilo_similarity_page.dart';
import 'package:ptilo_flutter/features/me/ptilo_me_page.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_site_strings.dart';
import 'package:ptilo_flutter/workspace/ptilo_bookmark_similarity.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

const sample =
    'iVBORw0KGgoAAAANSUhEUgAAAGAAAABgBAAAAAACA8XlAAAAWElEQVRYw+3TMQoAIRBDUU8r7IUEb7uFqQLBOvinShhembHPrXnuWgcA0AMUP72uFQAoAop5AFYBgCKgmAdgFQAoAop5AFYBgCKgmAdgFQAoAop5AFafBD8Vw/rZtqHlhgAAAABJRU5ErkJggg==';

final class _Transport implements PtiloCoreTransport {
  final calls = <(String, SimilarityRow)>[];
  String decision = 'pending';
  bool failWrite = false;
  List<int> cachedPages = [];
  @override
  bool get isConnected => true;
  @override
  String get transportName => 'rust-frb-similarity-test';
  @override
  Future<void> connect() async {}
  @override
  Future<void> disconnect() async {}
  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    SimilarityRow params = const {},
  ]) async {
    calls.add((method, params));
    if (failWrite && method == 'bookmark.add') {
      throw StateError('write failed');
    }
    if (method == 'bookmark_similarity.decide') {
      decision = params['decision'] as String;
    }
    if (method == 'mirror.sync' ||
        method == 'mirror.query' ||
        method == 'source_bookmark.list') {
      return PtiloBridgeResponse(
        id: '1',
        ok: true,
        result: {
          'ok': true,
          'data': {
            'shelves': [
              for (final shelf in ['illust_public', 'illust_private'])
                {'shelfKey': shelf, 'action': 'full_sweep'},
              {'shelfKey': 'partial', 'action': 'partial_no_delete'},
            ],
            'totalCount': 1,
            'items': [
              if (method == 'mirror.query')
                {
                  'targetId':
                      (params['filter'] as Map)['shelfKey'] == 'illust_public'
                      ? 1
                      : 2,
                  'coverUrl': 'https://example.org/p.png',
                }
              else
                {
                  'nativeId': 'x',
                  'sourceId': 'gelbooru',
                  'previewUrl': 'https://example.org/x.png',
                  'pageUrls': [
                    'https://example.org/first.png',
                    'https://example.org/second.png',
                  ],
                  'pageCount': 2,
                },
            ],
          },
        },
      );
    }
    final show =
        params['mode'] == (decision == 'pending' ? 'pending' : 'resolved');
    const image = {
      'title': 'test',
      'work': '17',
      'source': 'pixiv',
      'page': 1,
      'image': sample,
    };
    return PtiloBridgeResponse(
      id: '1',
      ok: true,
      result: {
        'ok': true,
        'data': {
          'matches': 1,
          if (method == 'bookmark_similarity.cached') 'pages': cachedPages,
          'indexed': 2,
          'pending': decision == 'pending' ? 1 : 0,
          'items': [
            if (params['mode'] == 'library' && decision == 'group')
              {
                ...image,
                'members': [1, 2],
              },
            if (params['mode'] == 'members') ...[image, image],
            if (show)
              {
                'left': image,
                'right': image,
                'a': 1,
                'b': 2,
                'decision': decision,
              },
          ],
        },
      },
    );
  }
}

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.enUs));
  test('failed bookmark write does not enqueue an image', () async {
    final t = _Transport()..failWrite = true;
    final controller = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: t),
    );
    addTearDown(controller.dispose);
    final art = ptiloBookmarkRowToArtwork({
      'sourceId': 'pixiv',
      'nativeId': '992317',
      'targetId': 992317,
      'title': 'test',
      'pageCount': 1,
    }, const ColorScheme.light());
    expect(controller.isLiveBackend, isTrue);
    var failures = 0;
    controller.similarity.onFailure = () => failures++;
    await controller.toggleBookmark(art);
    await controller.similarity.idle;
    expect(t.calls.map((e) => e.$1), contains('bookmark.add'));
    expect(
      t.calls.where((e) => e.$1.startsWith('bookmark_similarity.')),
      isEmpty,
    );
    expect(failures, 0);
  });
  test('leaving during a read stops a multi page scan', () async {
    final t = _Transport();
    var active = true;
    final reads = <String>[];
    final service = PtiloBookmarkSimilarity(
      PtiloCoreClient(transport: t),
      () => 0,
      readImage: (url) async {
        reads.add(url);
        active = false;
        return sample;
      },
    );
    await service.backfill(
      active: () => active,
      progress: (_) => fail('cancelled'),
    );
    expect(reads, ['https://example.org/x.png']);
    expect(t.calls.map((e) => e.$1), [
      'source_bookmark.list',
      'bookmark_similarity.cached',
    ]);
  });
  test('repeated backfill skips cached pages and only reads gaps', () async {
    final t = _Transport()..cachedPages = [0, 1];
    final reads = <String>[];
    final service = PtiloBookmarkSimilarity(
      PtiloCoreClient(transport: t),
      () => 0,
      readImage: (url) async {
        reads.add(url);
        return sample;
      },
    );
    expect(await service.backfill(active: () => true, progress: (_) {}), 0);
    expect(reads, isEmpty);
    expect(t.calls.last.$2['paths'], ['/x.png', '/second.png']);
    t.cachedPages = [0];
    expect(await service.backfill(active: () => true, progress: (_) {}), 0);
    expect(reads, ['https://example.org/second.png']);
    expect(t.calls.last.$2['page'], 1);
  });
  for (final width in [360.0, 400.0, 1280.0]) {
    for (final fromMe in [true, false]) {
      testWidgets(
        'opens full page from ${fromMe ? "Me" : "Library"} at $width',
        (tester) async {
          await tester.binding.setSurfaceSize(Size(width, 890));
          addTearDown(() => tester.binding.setSurfaceSize(null));
          final transport = _Transport();
          final controller = PtiloWorkspaceController(
            client: PtiloCoreClient(transport: transport),
          );
          final settings = PtiloSettingsStore(client: controller.client);
          addTearDown(controller.dispose);
          addTearDown(settings.dispose);
          final page = fromMe
              ? PtiloMePage(
                  controller: controller,
                  settingsStore: settings,
                  sidebarExpanded: false,
                  onToggleSidebarExpanded: () {},
                  onNavigateTab: (_) {},
                  onOpenDetail: (_) {},
                )
              : PtiloLibraryView(
                  controller: controller,
                  settingsStore: settings,
                  onOpenDetail: (_) {},
                );
          await tester.pumpWidget(
            MaterialApp(
              theme: VenireTheme.build(
                brightness: Brightness.light,
                preset: VenirePalettePreset.ptiloSage,
              ),
              home: VenireExpressiveThemeBridge(
                child: Scaffold(body: VenireResponsiveContainer(child: page)),
              ),
            ),
          );
          await tester.pumpAndSettle();
          final entry = find.byKey(
            ValueKey(
              fromMe
                  ? 'me_bookmark_similarity'
                  : 'ptilo_library_bookmark_similarity',
            ),
          );
          expect(entry.hitTestable(), findsOneWidget);
          await tester.tap(entry);
          await tester.pumpAndSettle();
          final target = find.byType(PtiloSimilarityPage);
          expect(target, findsOneWidget);
          expect(
            ModalRoute.of(tester.element(target))?.settings.name,
            PtiloSimilarityPage.routeName,
          );
          expect(tester.getSize(target), Size(width, 890));
          expect(
            find.byKey(const ValueKey('similarity-sync')).hitTestable(),
            findsOneWidget,
          );
          await tester.pageBack();
          await tester.pumpAndSettle();
          expect(target, findsNothing);
          expect(entry.hitTestable(), findsOneWidget);
        },
      );
    }
  }
  test('backfill reads completed public and private shelves and external local records only', () async {
    final t = _Transport();
    final s = PtiloBookmarkSimilarity(
      PtiloCoreClient(transport: t),
      () => 5,
      readImage: (_) async => sample,
    );
    final failures = await s.backfill(active: () => true, progress: (_) {});
    expect(failures, 1);
    expect(
      t.calls
          .where((x) => x.$1 == 'bookmark_similarity.index')
          .map((x) => x.$2['work']),
      ['1', '2', 'x', 'x'],
    );
    expect(t.calls.where((x) => x.$1 == 'mirror.query').length, 2);
  });
  for (final width in [360.0, 400.0]) {
    testWidgets('compare and undo at $width', (tester) async {
      await tester.binding.setSurfaceSize(Size(width, 750));
      addTearDown(() => tester.binding.setSurfaceSize(null));
      final t = _Transport();
      final s = siteStringsForLanguage('en');
      final service = PtiloBookmarkSimilarity(
        PtiloCoreClient(transport: t),
        () => 1,
      );
      await tester.pumpWidget(
        MaterialApp(home: PtiloSimilarityPage(service: service)),
      );
      await tester.pumpAndSettle();
      expect(find.byType(Image), findsNWidgets(2));
      await tester.tap(find.text(s.similarGroup));
      await tester.pumpAndSettle();
      expect(t.decision, 'group');
      await tester.tap(find.text(s.similarLibrary));
      await tester.pumpAndSettle();
      await tester.tap(find.text(s.similarMembers(count: 2)));
      await tester.pumpAndSettle();
      expect(t.calls.last.$2['ids'], [1, 2]);
      expect(find.byType(Image), findsNWidgets(2));
      await tester.binding.handlePopRoute();
      await tester.pumpAndSettle();
      expect(t.calls.last.$2['mode'], 'library');
      expect(find.byType(Image), findsOneWidget);
      await tester.ensureVisible(find.text(s.similarDone));
      await tester.pumpAndSettle();
      await tester.tap(find.text(s.similarDone));
      await tester.pumpAndSettle();
      await tester.tap(find.text(s.similarUndo));
      await tester.pumpAndSettle();
      expect(t.decision, 'pending');
      expect(tester.takeException(), isNull);
    });
  }
  test(
    'multi page add and remove stay ordered, stale account stops indexing',
    () async {
      final t = _Transport();
      var account = 5;
      final s = PtiloBookmarkSimilarity(
        PtiloCoreClient(transport: t),
        () => account,
        readImage: (_) async => sample,
      );
      var hits = 0;
      s.onMatch = () => hits++;
      final art = ptiloBookmarkRowToArtwork({
        'nativeId': '17',
        'title': 'sample',
        'sourceId': 'gelbooru',
        'pageCount': 2,
        'pageUrls': ['https://example.org/a.png', 'https://example.org/b.png'],
      }, const ColorScheme.light());
      s.change(art, remove: false);
      s.change(art, remove: true);
      await s.idle;
      expect(t.calls.map((x) => x.$1), [
        'bookmark_similarity.cached',
        'bookmark_similarity.index',
        'bookmark_similarity.index',
        'bookmark_similarity.remove',
      ]);
      expect(t.calls[2].$2['page'], 1);
      expect(hits, 1);
      s.change(art, remove: false);
      account++;
      await s.idle;
      expect(t.calls.length, 4);
    },
  );
}
