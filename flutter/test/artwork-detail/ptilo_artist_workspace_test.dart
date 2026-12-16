import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_and_workspace_views.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_selection_bar.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_bento_sections.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_comments_pane.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

const _artist = 'artist:42';
const _artistNextCursor = 'https://app-api.pixiv.net/v1/user/illusts?offset=30';
const _bio =
    'Line one\nLine two\nLine three\nLine four\nLine five\n'
    'Line six\nLine seven\nLine eight';

Finder _key(String key) => find.byKey(ValueKey(key));
Finder _tab(String name) => _key('ptilo_artist_tab_$name');

Future<void> _tapTab(WidgetTester tester, String name) async {
  // The Expressive button group also builds an invisible measuring label.
  final tab = _tab(name).first;
  await tester.ensureVisible(tab);
  await tester.pumpAndSettle();
  await tester.tap(tab);
  await tester.pumpAndSettle();
}

PtiloWorkspaceController _controller(_ArtistTransport transport) {
  final controller = PtiloWorkspaceController(
    client: PtiloCoreClient(transport: transport),
  );
  addTearDown(controller.dispose);
  controller.openArtistBubble(_artist, 'Fallback artist');
  return controller;
}

Future<void> _mount(
  WidgetTester tester,
  PtiloWorkspaceController c, {
  required Size size,
}) async {
  tester.view.physicalSize = size;
  tester.view.devicePixelRatio = 1;
  addTearDown(tester.view.resetPhysicalSize);
  addTearDown(tester.view.resetDevicePixelRatio);
  await tester.pumpWidget(
    TranslationProvider(
      child: MaterialApp(
        theme: VenireTheme.build(brightness: Brightness.light),
        home: Scaffold(
          body: ListenableBuilder(
            listenable: Listenable.merge([c, c.bubbles]),
            builder: (_, _) =>
                PtiloBubbleWorkspaceHost(controller: c, onOpenDetail: (_) {}),
          ),
        ),
      ),
    ),
  );
  await tester.pumpAndSettle();
}

void main() {
  testWidgets(
    'opening the current artist from its work detail shows the profile and keeps Back destination',
    (tester) async {
      final c = _controller(_ArtistTransport());
      await _mount(tester, c, size: const Size(1280, 800));

      final sourceWorkspaceId = c.bubbles.selectedWorkspaceId!;
      final artwork = c.artistIllustsCache[_artist]!.first;
      c.openBubbleDetail(sourceWorkspaceId, artwork);
      await tester.pumpAndSettle();
      expect(c.bubbles.activeWorkspace?.localDetailStack, [artwork.id]);

      c.openArtistBubble(_artist, 'River Artist');
      await tester.pumpAndSettle();

      final profileWorkspace = c.bubbles.activeWorkspace!;
      expect(profileWorkspace.workspaceId, isNot(sourceWorkspaceId));
      expect(profileWorkspace.artistId, _artist);
      expect(profileWorkspace.localDetailStack, isEmpty);
      expect(
        c.bubbles.workspaces
            .singleWhere(
              (workspace) => workspace.workspaceId == sourceWorkspaceId,
            )
            .localDetailStack,
        [artwork.id],
      );
      expect(_key('ptilo_artist_hero_$_artist'), findsOneWidget);
      expect(tester.takeException(), isNull);

      c.bubbles.navigateBackInWorkspace();
      await tester.pumpAndSettle();
      expect(c.bubbles.selectedWorkspaceId, sourceWorkspaceId);
      expect(c.bubbles.activeWorkspace?.localDetailStack, [artwork.id]);
    },
  );

  for (final size in [
    const Size(360, 800),
    const Size(400, 890),
    const Size(1280, 800),
  ]) {
    testWidgets(
      'novel selection toggles and exits without opening reader at $size',
      (tester) async {
        final transport = _ArtistTransport(novelsOnly: true);
        final c = _controller(transport);
        await _mount(tester, c, size: size);
        await _tapTab(tester, 'novels');
        await tester.tap(_key('ptilo_artist_select_mode_btn'));
        await tester.pumpAndSettle();
        PtiloArtistSelectionBar selection() =>
            tester.widget(find.byType(PtiloArtistSelectionBar));
        expect(selection().totalCount, 2);
        expect(selection().selectedCount, 0);
        final novel = _key('ptilo_artist_select_novel:201');
        await tester.ensureVisible(novel);
        await tester.tap(novel);
        await tester.pumpAndSettle();
        expect(selection().selectedCount, 1);
        expect(c.bubbles.activeWorkspace?.kind, WorkspaceBubbleKind.artist);
        expect(transport.paramsFor('novel.read'), isEmpty);
        await tester.tap(novel);
        await tester.pumpAndSettle();
        expect(selection().selectedCount, 0);
        await tester.ensureVisible(find.text(t.ptilo.select_all));
        await tester.tap(find.text(t.ptilo.select_all));
        await tester.pumpAndSettle();
        expect(selection().selectedCount, 2);
        await tester.tap(find.text(t.ptilo.deselect_all));
        await tester.pumpAndSettle();
        expect(selection().selectedCount, 0);
        await tester.tap(
          find.byTooltip(t.ptilo.artist_workspace_finish_selection),
        );
        await tester.pumpAndSettle();
        expect(find.byType(PtiloArtistSelectionBar), findsNothing);
        await tester.ensureVisible(_key('ptilo_artist_novel_novel:201'));
        await tester.tap(_key('ptilo_artist_novel_novel:201'));
        await tester.pumpAndSettle();
        expect(c.bubbles.activeWorkspace?.kind, WorkspaceBubbleKind.novel);
        expect(tester.takeException(), isNull);
      },
    );
  }

  testWidgets(
    'novel selection download opens the merge studio for checked works',
    (tester) async {
      final transport = _ArtistTransport(novelsOnly: true);
      final c = _controller(transport);
      await _mount(tester, c, size: const Size(737, 510));
      await _tapTab(tester, 'novels');
      await tester.tap(_key('ptilo_artist_select_mode_btn'));
      await tester.pumpAndSettle();
      final novel = _key('ptilo_artist_select_novel:201');
      await tester.ensureVisible(novel);
      await tester.tap(novel);
      await tester.pumpAndSettle();
      final download = _key('artist_batch_download_btn');
      await tester.ensureVisible(download);
      await tester.tap(download);
      await tester.pumpAndSettle();
      expect(_key('ptilo_novel_merge_studio_sheet'), findsOneWidget);
      expect(transport.paramsFor('download.novel'), isEmpty);
      expect(transport.paramsFor('download.novels'), isEmpty);
      expect(
        (transport.paramsFor('novel.merge.sort').single['items'] as List)
            .single['id'],
        '201',
      );
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets(
    'all selects mixed works and routes batch actions by media type',
    (tester) async {
      final transport = _ArtistTransport();
      final c = _controller(transport);
      await _mount(tester, c, size: const Size(400, 890));
      await tester.tap(_key('ptilo_artist_select_mode_btn'));
      await tester.pumpAndSettle();
      await tester.tap(find.text(t.ptilo.select_all));
      await tester.pumpAndSettle();
      final selection = tester.widget<PtiloArtistSelectionBar>(
        find.byType(PtiloArtistSelectionBar),
      );
      expect(selection.totalCount, 4);
      expect(selection.selectedCount, 4);
      for (final key in [
        'artist_batch_bookmark_btn',
        'artist_batch_keep_btn',
      ]) {
        await tester.ensureVisible(_key(key));
        await tester.tap(_key(key));
        await tester.pumpAndSettle();
      }
      await tester.ensureVisible(_key('artist_batch_download_btn'));
      await tester.runAsync(() async {
        transport.expectedDownloads = 4;
        final downloadsDone = Completer<void>();
        transport.downloadsDone = downloadsDone;
        await tester.tap(_key('artist_batch_download_btn'));
        await downloadsDone.future;
      });
      await tester.pumpAndSettle();
      expect(transport.paramsFor('bookmark.add').map((p) => p['illustId']), [
        101,
        102,
      ]);
      expect(
        transport.paramsFor('novel.bookmarks.add').map((p) => p['novelId']),
        [201, 202],
      );
      expect(transport.paramsFor('keep.toggle').map((p) => p['nativeId']), [
        '101',
        '102',
        'novel:201',
        'novel:202',
      ]);
      expect(transport.paramsFor('download.illust').map((p) => p['illustId']), [
        101,
        102,
      ]);
      expect(transport.paramsFor('download.novel').map((p) => p['novelId']), [
        201,
        202,
      ]);
      expect(
        c.bookmarkedIds,
        containsAll(['101', '102', 'novel:201', 'novel:202']),
      );
      expect(
        c.keptKeys,
        containsAll([
          'pixiv:101',
          'pixiv:102',
          'pixiv:novel:201',
          'pixiv:novel:202',
        ]),
      );
      expect(c.keptIds, isNot(contains(201)));
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets('novel download retry preserves its original file path', (
    tester,
  ) async {
    final transport = _ArtistTransport(novelsOnly: true);
    final c = _controller(transport);
    await _mount(tester, c, size: const Size(400, 890));
    c.downloadTasks = const [
      PtiloDownloadTaskSummary(
        taskId: 'pixiv:novel:201',
        title: 'A short story',
        workId: 201,
        nativeId: 'novel:201',
        status: 'failed',
        outputPath: '/saved/artist/stories/201.txt',
      ),
    ];
    await tester.runAsync(() => c.retryDownloadTask('pixiv:novel:201'));
    await tester.pumpAndSettle();
    expect(
      transport.paramsFor('download.novel').single,
      containsPair('destPath', '/saved/artist/stories/201.txt'),
    );
    expect(
      transport.paramsFor('download.novel').single,
      containsPair('novelId', 201),
    );
    expect(transport.paramsFor('download.illust'), isEmpty);
    expect(c.lastBackendError, isNull);
    expect(tester.takeException(), isNull);
  });

  testWidgets(
    'filtered novel selection only acts on matching works and clears on tab change',
    (tester) async {
      final transport = _ArtistTransport(novelsOnly: true);
      final c = _controller(transport);
      await _mount(tester, c, size: const Size(400, 890));
      await _tapTab(tester, 'novels');
      transport.filteredIds = ['novel:201'];
      c.setCollectionFilter(
        'artist:$_artist',
        const PtiloUnifiedFilter(query: 'short'),
      );
      await tester.pumpAndSettle();
      await tester.tap(_key('ptilo_artist_select_mode_btn'));
      await tester.pumpAndSettle();
      await tester.tap(find.text(t.ptilo.select_all));
      await tester.pumpAndSettle();
      var selection = tester.widget<PtiloArtistSelectionBar>(
        find.byType(PtiloArtistSelectionBar),
      );
      expect(selection.totalCount, 1);
      expect(selection.selectedCount, 1);
      await tester.tap(_key('artist_batch_bookmark_btn'));
      await tester.pumpAndSettle();
      expect(transport.paramsFor('novel.bookmarks.add').single['novelId'], 201);
      expect(transport.paramsFor('bookmark.add'), isEmpty);
      c.keptIds.add(201);
      final novel = c.artistNovelsCache[_artist]!.first;
      expect(c.isArtworkKept(novel), isFalse);
      await c.toggleKeep(novel);
      expect(c.isArtworkKept(novel), isTrue);
      await c.toggleBookmark(novel);
      expect(
        transport.paramsFor('novel.bookmarks.remove').single['novelId'],
        201,
      );
      await _tapTab(tester, 'all');
      expect(find.byType(PtiloArtistSelectionBar), findsNothing);
      await tester.tap(_key('ptilo_artist_select_mode_btn'));
      await tester.pumpAndSettle();
      selection = tester.widget<PtiloArtistSelectionBar>(
        find.byType(PtiloArtistSelectionBar),
      );
      expect(selection.selectedCount, 0);
      expect(tester.takeException(), isNull);
    },
  );

  for (final size in [const Size(400, 890), const Size(1280, 800)]) {
    testWidgets('novel-only artist filters query and counts at $size', (
      tester,
    ) async {
      final transport = _ArtistTransport(novelsOnly: true);
      final c = _controller(transport);
      await _mount(tester, c, size: size);
      expect(_key('ptilo_artist_novel_novel:201'), findsOneWidget);
      expect(_key('ptilo_artist_novel_novel:202'), findsOneWidget);

      await tester.tap(_key('ptilo_artist_collection_filter_btn'));
      await tester.pumpAndSettle();
      await tester.enterText(
        _key('ptilo_collection_filter_query_input'),
        'short',
      );
      transport.filteredIds = ['novel:201'];
      await tester.tap(_key('ptilo_collection_filter_apply_btn'));
      await tester.pumpAndSettle();

      final call = transport.paramsFor('collection.filter').last;
      expect(call['scope'], 'artist');
      expect(call['query'], 'short');
      expect((call['items'] as List).map((e) => (e as Map)['id']), [
        'novel:201',
        'novel:202',
      ]);
      expect(_key('ptilo_artist_novel_novel:201'), findsOneWidget);
      expect(_key('ptilo_artist_novel_novel:202'), findsNothing);
      expect(find.text('1 / 2'), findsOneWidget);

      await _tapTab(tester, 'novels');
      expect(_key('ptilo_artist_collection_filter_btn'), findsOneWidget);
      expect(_key('ptilo_artist_novel_novel:201'), findsOneWidget);
      expect(find.text('1 / 2'), findsOneWidget);

      await tester.tap(_key('ptilo_artist_collection_filter_btn'));
      await tester.pumpAndSettle();
      await tester.enterText(
        _key('ptilo_collection_filter_query_input'),
        'missing',
      );
      transport.filteredIds = [];
      await tester.tap(_key('ptilo_collection_filter_apply_btn'));
      await tester.pumpAndSettle();
      expect(_key('ptilo_artist_novel_novel:201'), findsNothing);
      expect(_key('ptilo_artist_novel_novel:202'), findsNothing);
      expect(find.text('0 / 2'), findsOneWidget);
      expect(find.text(t.ptilo.artist_workspace_empty), findsOneWidget);

      c.clearCollectionFilter('artist:$_artist');
      await tester.pumpAndSettle();
      expect(_key('ptilo_artist_novel_novel:201'), findsOneWidget);
      expect(_key('ptilo_artist_novel_novel:202'), findsOneWidget);
      expect(tester.takeException(), isNull);
    });
  }

  testWidgets(
    'all artist works share one filter and include novel tag facets',
    (tester) async {
      final transport = _ArtistTransport();
      final c = _controller(transport);
      await _mount(tester, c, size: const Size(1280, 800));
      transport.filteredIds = ['101', 'novel:202'];
      c.updateCollectionFilter(
        'artist:$_artist',
        (f) => f.copyWith(tag: 'NovelTag'),
      );
      await tester.pumpAndSettle();
      final call = transport.paramsFor('collection.filter').last;
      expect((call['items'] as List).map((e) => (e as Map)['id']), [
        '101',
        '102',
        'novel:201',
        'novel:202',
      ]);
      expect(_key('ptilo_artist_work_101'), findsOneWidget);
      expect(_key('ptilo_artist_work_102'), findsNothing);
      expect(_key('ptilo_artist_novel_novel:201'), findsNothing);
      expect(_key('ptilo_artist_novel_novel:202'), findsOneWidget);
      expect(find.text('2 / 4'), findsOneWidget);

      await tester.tap(_key('ptilo_artist_collection_filter_btn'));
      await tester.pumpAndSettle();
      expect(_key('ptilo_collection_tag_filter_NovelTag'), findsOneWidget);
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets('narrow workspace: profile fields, expandable bio and mute RPC', (
    tester,
  ) async {
    final transport = _ArtistTransport();
    final c = _controller(transport);
    await _mount(tester, c, size: const Size(390, 844));

    expect(c.bubbles.activeWorkspace?.displayTitle, 'River Artist');
    await _tapTab(tester, 'info');
    expect(find.text('42'), findsOneWidget);
    expect(find.text('@river'), findsOneWidget);
    expect(find.text('https://example.test/river'), findsOneWidget);
    final bioText = find.text(_bio);
    expect(tester.widget<Text>(bioText).maxLines, 6);
    await tester.tap(find.text(t.ptilo.artist_workspace_bio_expand));
    await tester.pumpAndSettle();
    expect(tester.widget<Text>(bioText).maxLines, isNull);

    final mute = _key('ptilo_artist_mute_switch');
    await tester.ensureVisible(mute);
    await tester.pumpAndSettle();
    await tester.tap(mute);
    await tester.pumpAndSettle();
    expect(c.mutedUserIds, contains(42));
    expect(transport.paramsFor('mute.user.add').single['userId'], 42);
    expect(tester.takeException(), isNull);
  });

  testWidgets(
    'desktop tabs reuse loaded sections, refresh and return from novel',
    (tester) async {
      final transport = _ArtistTransport();
      final c = _controller(transport);
      await _mount(tester, c, size: const Size(1280, 800));

      final works = c.artistIllustsCache[_artist]!;
      final manga = c.artistMangaCache[_artist]!;
      expect(works.single.id, '101');
      expect(manga.single.id, '102');
      expect(_key('ptilo_artist_work_101'), findsOneWidget);
      expect(_key('ptilo_artist_work_102'), findsOneWidget);
      expect(transport.paramsFor('user.bookmarks'), isEmpty);

      await _tapTab(tester, 'illustrations');
      expect(_key('ptilo_artist_work_101'), findsOneWidget);
      expect(_key('ptilo_artist_work_102'), findsNothing);
      await _tapTab(tester, 'manga');
      expect(_key('ptilo_artist_work_102'), findsOneWidget);
      expect(transport.paramsFor('user.manga'), hasLength(1));
      await _tapTab(tester, 'bookmarks');
      expect(_key('ptilo_artist_work_103'), findsOneWidget);
      await tester.tap(find.byTooltip(t.ptilo.refresh_artist_artworks));
      await tester.pumpAndSettle();
      expect(
        transport.paramsFor('user.bookmarks').last['forceRefresh'],
        isTrue,
      );
      expect(
        transport.paramsFor('user.workspace_bundle').last['forceRefresh'],
        isTrue,
      );

      await _tapTab(tester, 'novels');
      final novel = _key('ptilo_artist_novel_novel:201');
      expect(novel, findsOneWidget);
      await tester.tap(novel);
      await tester.pumpAndSettle();
      expect(c.bubbles.activeWorkspace?.kind, WorkspaceBubbleKind.novel);
      expect(transport.paramsFor('novel.read').single['novelId'], 201);
      c.bubbles.selectWorkspace(_artist);
      await tester.pumpAndSettle();
      expect(novel, findsOneWidget);
      expect(transport.paramsFor('user.novels'), hasLength(1));
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets(
    'artist illustration page keeps its cursor and loads more works from the visible button',
    (tester) async {
      final transport = _ArtistTransport(hasMoreWorks: true);
      final c = _controller(transport);
      await _mount(tester, c, size: const Size(1280, 1400));

      expect(c.artistIllustsNextCursorCache[_artist], _artistNextCursor);
      expect(_key('ptilo_artist_work_101'), findsOneWidget);
      final loadMore = _key('ptilo_artist_load_more_illustrations');
      expect(loadMore, findsOneWidget);
      await tester.tap(loadMore);
      await tester.pumpAndSettle();

      expect(transport.paramsFor('user.illustrations').single, {
        'userId': 42,
        'limit': 30,
        'cursor': _artistNextCursor,
        'offset': 30,
      });
      expect(_key('ptilo_artist_work_101'), findsOneWidget);
      expect(_key('ptilo_artist_work_104'), findsOneWidget);
      expect(c.artistIllustsCache[_artist]!.map((work) => work.id), [
        '101',
        '104',
      ]);
      expect(c.artistIllustsNextCursorCache[_artist], isNull);
      expect(loadMore, findsNothing);
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets(
    'selection cannot open detail; layout and scoped search are wired',
    (tester) async {
      final transport = _ArtistTransport();
      final c = _controller(transport);
      await _mount(tester, c, size: const Size(390, 844));
      await _tapTab(tester, 'illustrations');

      await tester.tap(_key('ptilo_artist_select_mode_btn'));
      await tester.pumpAndSettle();
      await tester.tap(find.bySemanticsLabel('Drawing'));
      await tester.pumpAndSettle();
      expect(c.bubbles.activeWorkspace?.activeLocalDetailId, isNull);
      expect(find.bySemanticsLabel('Drawing'), findsOneWidget);
      final batchBookmark = tester.widget<Semantics>(
        find
            .descendant(
              of: _key('artist_batch_bookmark_btn'),
              matching: find.byWidgetPredicate(
                (w) => w is Semantics && w.properties.button == true,
              ),
            )
            .first,
      );
      expect(batchBookmark.properties.enabled, isTrue);
      await tester.tap(
        find.byTooltip(t.ptilo.artist_workspace_finish_selection),
      );
      await tester.pumpAndSettle();

      await tester.tap(_key('ptilo_artist_layout_btn'));
      await tester.pumpAndSettle();
      expect(c.layoutModeFor('artist'), PtiloFeedLayoutMode.stream);
      expect(c.layoutModeFor('discover'), PtiloFeedLayoutMode.masonry);
      expect(transport.paramsFor('feed.layout.set').single, {
        'destination': 'artist',
        'layoutMode': 'stream',
      });

      c.addSearchArtistFilter('artist:99', 'Other artist');
      await tester.ensureVisible(_key('ptilo_artist_scoped_search_btn'));
      await tester.tap(_key('ptilo_artist_scoped_search_btn'));
      await tester.pumpAndSettle();
      expect(
        c.bubbles.activeWorkspace?.specialPanelKind,
        SpecialPanelKind.search,
      );
      expect(c.searchArtistFilters, [(id: _artist, name: 'River Artist')]);
      expect(tester.takeException(), isNull);
    },
  );

  test(
    'late supplemental content cannot publish into a closed artist bubble',
    () async {
      final transport = _ArtistTransport()..delayedNovels = Completer();
      final c = _controller(transport);
      final pending = c.loadArtistContent(_artist, PtiloArtistContent.novels);
      expect(c.isArtistLoading(_artist, PtiloArtistContent.novels), isTrue);
      c.bubbles.dismissWorkspace(_artist);
      transport.delayedNovels!.complete(
        _ArtistTransport.ok({
          'items': [_ArtistTransport.novelSummary],
        }),
      );
      await pending;
      expect(c.artistNovelsCache, isEmpty);
    },
  );

  testWidgets(
    'non-artist user with zero works auto-redirects to bookmarks tab',
    (tester) async {
      final transport = _ArtistTransport(zeroWorks: true);
      final c = _controller(transport);
      await _mount(tester, c, size: const Size(1280, 800));

      expect(transport.paramsFor('user.bookmarks'), hasLength(1));
      expect(_key('ptilo_artist_work_103'), findsOneWidget);

      // User can still manually switch back to All without being forced back.
      await _tapTab(tester, 'all');
      expect(_key('ptilo_artist_work_103'), findsNothing);
      expect(find.text(t.ptilo.artist_workspace_empty), findsOneWidget);
      expect(tester.takeException(), isNull);
    },
  );

  testWidgets(
    'commenter click in bento card and full comments pane opens user workspace',
    (tester) async {
      final openedUsers = <(int, String)>[];
      var openedAll = 0;
      final comments = const [
        PtiloIllustComment(
          id: 901,
          comment: 'Great artwork!',
          date: '2026-12-09',
          userId: 777,
          userName: 'Reader Chan',
        ),
      ];
      final controller = TextEditingController();
      addTearDown(controller.dispose);

      await tester.pumpWidget(
        TranslationProvider(
          child: MaterialApp(
            theme: VenireTheme.build(brightness: Brightness.light),
            home: Scaffold(
              body: Column(
                children: [
                  PtiloDetailCommentsBentoCard(
                    comments: comments,
                    onOpenAll: () => openedAll++,
                    onOpenUser: (uid, name) => openedUsers.add((uid, name)),
                  ),
                  Expanded(
                    child: PtiloDetailFullCommentsPane(
                      comments: comments,
                      localComments: const [],
                      commentController: controller,
                      onBack: () {},
                      onSendComment: () {},
                      onOpenUser: (uid, name) => openedUsers.add((uid, name)),
                    ),
                  ),
                ],
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      await tester.tap(_key('ptilo_comment_user_901'));
      await tester.pumpAndSettle();
      expect(openedUsers, [(777, 'Reader Chan')]);
      expect(openedAll, 0);

      await tester.tap(_key('ptilo_full_comment_item_901'));
      await tester.pumpAndSettle();
      expect(openedUsers, [(777, 'Reader Chan'), (777, 'Reader Chan')]);

      await tester.tap(find.text('Great artwork!').first);
      await tester.pumpAndSettle();
      expect(openedAll, 1);
      expect(tester.takeException(), isNull);
    },
  );
}

class _ArtistTransport implements PtiloCoreTransport {
  _ArtistTransport({
    this.zeroWorks = false,
    this.novelsOnly = false,
    this.hasMoreWorks = false,
  });

  int expectedDownloads = 0;
  Completer<void>? downloadsDone;

  final bool zeroWorks;
  final bool novelsOnly;
  final bool hasMoreWorks;
  List<String> filteredIds = [];
  final calls = <(String, Map<String, Object?>)>[];
  Completer<PtiloBridgeResponse>? delayedNovels;

  @override
  String get transportName => 'rust-frb-artist-fixture';

  @override
  bool get isConnected => true;

  @override
  Future<void> connect() async {}

  @override
  Future<void> disconnect() async {}

  Iterable<Map<String, Object?>> paramsFor(String method) =>
      calls.where((call) => call.$1 == method).map((call) => call.$2);

  static PtiloBridgeResponse ok(Map<String, Object?> data) =>
      PtiloBridgeResponse(
        id: '1',
        ok: true,
        result: {'ok': true, 'data': data},
      );

  static const novelSummary = {
    'id': 201,
    'authorId': 42,
    'authorName': 'River Artist',
    'title': 'A short story',
  };

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    calls.add((method, params));
    if (expectedDownloads > 0 &&
        (method == 'download.illust' || method == 'download.novel') &&
        calls
                .where(
                  (call) =>
                      call.$1 == 'download.illust' ||
                      call.$1 == 'download.novel',
                )
                .length ==
            expectedDownloads) {
      downloadsDone?.complete();
    }
    if (method == 'user.novels' && delayedNovels != null) {
      return delayedNovels!.future;
    }
    return ok(switch (method) {
      'novel.merge.sort' => {'items': params['items']},
      'user.workspace_bundle' => {
        'profile': {
          'id': 42,
          'name': 'River Artist',
          'account': 'river',
          'comment': _bio,
          'totalIllusts': zeroWorks || novelsOnly ? 0 : (hasMoreWorks ? 2 : 1),
          'totalManga': zeroWorks || novelsOnly ? 0 : 1,
          'totalNovels': zeroWorks ? 0 : 2,
          'totalFollowUsers': 7,
          'totalIllustBookmarksPublic': 1,
          'webpage': 'https://example.test/river',
        },
        'illusts': {
          'items': zeroWorks || novelsOnly
              ? <Map<String, Object?>>[]
              : [_work(101, 'Drawing')],
          if (hasMoreWorks) 'nextCursor': _artistNextCursor,
        },
      },
      'user.illustrations' => {
        'items': [_work(104, 'Next page drawing')],
        'nextCursor': null,
      },
      'user.manga' => {
        'items': zeroWorks || novelsOnly
            ? <Map<String, Object?>>[]
            : [_work(102, 'Manga sample', type: 'manga')],
      },
      'user.bookmarks' => {
        'items': [_work(103, 'Public bookmark')],
      },
      'user.novels' => {
        'items': zeroWorks
            ? <Map<String, Object?>>[]
            : [
                novelSummary,
                {
                  ...novelSummary,
                  'id': 202,
                  'title': 'Another story',
                  'tags': ['NovelTag'],
                },
              ],
      },
      'collection.filter' => {
        'items': [
          for (final id in filteredIds) {'id': id},
        ],
      },
      'keep.toggle' => {'kept': true},
      'download.illust' || 'download.novel' => {
        'files': ['/downloads/work'],
        'outputPath': '/downloads/work',
      },
      'novel.read' => {...novelSummary, 'text': 'This is the story text.'},
      _ => {},
    });
  }

  Map<String, Object?> _work(int id, String title, {String type = 'illust'}) =>
      {
        'id': id,
        'title': title,
        'type': type,
        'authorId': 42,
        'authorName': 'River Artist',
        'tags': ['Tag'],
      };
}
