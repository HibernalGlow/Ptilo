import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/detail/ptilo_site_detail.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_bento_sections.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_external_controls_bar.dart';
import 'package:ptilo_flutter/features/discover/ptilo_site_home.dart';
import 'package:ptilo_flutter/shell/ptilo_site_strings.dart';
import 'package:ptilo_flutter/workspace/ptilo_site_protocol.dart';
import 'package:ptilo_flutter/workspace/ptilo_external_sources_mixin.dart';
import 'package:ptilo_flutter/workspace/ptilo_external_work_mapper.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

import './ptilo_pawchive_qjs_test.dart' show FixtureSiteHost;

typedef _Data = Map<String, Object?>;

_Data _page(List<String> ids, {bool more = false}) => {
  'items': [
    for (final id in ids)
      {
        'nativeId': id,
        'sourceId': 'gelbooru',
        'title': 'post$id',
        'width': 400,
        'height': 300,
      },
  ],
  'hasNextPage': more,
};

class _Host extends FixtureSiteHost {
  final requests = <(String, String, _Data)>[];
  FutureOr<_Data> Function(_Data args) reply = (_) => _page([]);

  @override
  Future<_Data> callJson({
    required String runtimeName,
    required String sourceId,
    required String fnPath,
    required _Data args,
    _Data extern = const {},
    _Data? siteNetworkProfile,
    String taskGroupKey = '',
  }) async {
    requests.add((sourceId, fnPath, args));
    return reply(args);
  }
}

final class _Rust implements PtiloCoreTransport {
  final searches = <_Data>[];
  final collected = <_Data>[];
  final downloads = <_Data>[];
  final stateEvents = <_Data>[];
  final follows = <String, _Data>{};
  bool fail = false;
  @override
  String get transportName => 'rust-frb-home-test';
  @override
  bool get isConnected => true;
  @override
  Future<void> connect() async {}
  @override
  Future<void> disconnect() async {}
  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    _Data params = const {},
  ]) async {
    if (method == 'state.dispatch') stateEvents.add(params);
    if (method == 'booru.search') {
      searches.add(params);
      if (fail) throw StateError('offline');
    }
    if (method == 'pool.collect') collected.add(params);
    if (method == 'source_follow.add' || method == 'source_follow.remove') {
      if (fail) throw StateError('write failed');
      final key = params['canonicalKey'] as String;
      if (method == 'source_follow.add') {
        follows[key] = params;
      } else {
        follows.remove(key);
      }
    }
    if (method == 'booru_download.execute_one') downloads.add(params);
    return PtiloBridgeResponse(
      id: method,
      ok: true,
      result: {
        'data': switch (method) {
          'state.view' => {'revision': 1},
          'state.dispatch' => {
            'snapshot': {'revision': 2},
          },
          'booru.search' => _page(['77']),
          'source_follow.add' || 'source_follow.remove' => {
            'canonicalKey': params['canonicalKey'],
            'following': method == 'source_follow.add',
          },
          'source_follow.list' => {
            'items': follows.values
                .where(
                  (e) =>
                      params['sourceId'] == null ||
                      params['sourceId'] == e['sourceId'],
                )
                .toList(),
          },
          'pool.list' => {'items': []},
          'pool.create' => {'poolId': 'fixture'},
          'pool.collect' => {'collectedCount': 1, 'artworkCount': 2},
          'booru_download.enqueue' => {
            'task': {
              'canonicalKey': params['canonicalKey'],
              'destFilePath': '/tmp/test.webm',
            },
          },
          'booru_download.execute_one' => {'destFilePath': '/tmp/test.webm'},
          _ => <String, Object?>{},
        },
      },
    );
  }
}

void main() {
  const mirror = 'https://mirror.example';
  final hosts = VenireQjsPluginHostRegistry.instance;
  late _Rust rust;
  late _Host host;
  late PtiloWorkspaceController controller;
  late ContentSourceRegistry sources;

  setUp(() {
    final previous = hosts.activeHost;
    host = _Host();
    hosts.registerHost(host);
    addTearDown(() {
      hosts.unregisterHost(host);
      if (previous != null) hosts.registerHost(previous);
    });
    rust = _Rust();
    sources = ContentSourceRegistry();
    controller = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: rust),
      sourceRegistry: sources,
    );
    addTearDown(controller.dispose);
  });

  Future<void> showHome(
    WidgetTester tester, {
    String source = 'gelbooru',
    bool active = true,
    double width = 400,
  }) async {
    await tester.binding.setSurfaceSize(Size(width, 890));
    addTearDown(() => tester.binding.setSurfaceSize(null));
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: PtiloSiteHome(
            controller: controller,
            workspaceId: source,
            sourceId: source,
            feeds: PtiloSiteProtocol.forSource(source).home,
            active: active,
            onOpenDetail: (art, {int page = 0}) {},
          ),
        ),
      ),
    );
    await tester.pump();
  }

  final cards = find.byType(PtiloOverlayArtworkCard);
  List<String> titles(WidgetTester tester) => tester
      .widgetList<PtiloOverlayArtworkCard>(cards)
      .map((card) => card.artwork.title)
      .toList();

  for (final width in [360.0, 400.0]) {
    testWidgets(
      'Danbooru uses the shared layouts for latest and weekly at $width',
      (tester) async {
        host.reply = (_) => _page(['11', '12']);
        await showHome(tester, source: 'danbooru', width: width);
        await tester.pumpAndSettle();
        expect(cards, findsWidgets);
        final strings = siteStrings(tester.element(find.byType(PtiloSiteHome)));
        Future<void> tapLayout() async {
          final direct = find.byKey(const ValueKey('site_home_layout'));
          if (direct.evaluate().isNotEmpty) {
            await tester.tap(direct);
          } else {
            await tester.tap(find.byTooltip('更多').last);
            await tester.pumpAndSettle();
            await tester.tap(find.text(strings.layout).last);
          }
          await tester.pumpAndSettle();
        }
        await tapLayout();
        expect(controller.layoutMode, PtiloFeedLayoutMode.stream);
        expect(cards, findsNothing);
        final weekly = find.byKey(const ValueKey('site_home_week'));
        await tester.ensureVisible(weekly);
        await tester.tap(weekly);
        await tester.pumpAndSettle();
        expect(host.requests.last.$3['range'], 'week');
        await tapLayout();
        expect(cards, findsWidgets);
        expect(host.requests, hasLength(2));
        expect(tester.takeException(), isNull);
      },
    );

    testWidgets('ordering from the menu refreshes page one at $width', (
      tester,
    ) async {
      final site = width == 360 ? 'gelbooru' : 'danbooru';
      controller.activeSearchSourceId = site;
      controller.activeExternalPage = 4;
      await tester.binding.setSurfaceSize(Size(width, 890));
      addTearDown(() => tester.binding.setSurfaceSize(null));
      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: PtiloExternalCapabilityControlBar(
              controller: controller,
              onCycleLayout: () {},
              onRefresh: () {},
            ),
          ),
        ),
      );
      final menu = find.byKey(const ValueKey('ptilo_ext_sort_dropdown'));
      await tester.ensureVisible(menu);
      final strings = siteStrings(tester.element(menu));
      await tester.tap(menu);
      await tester.pumpAndSettle();
      await tester.tap(find.text(strings.highest).last);
      await tester.pumpAndSettle();
      expect(host.requests.single.$3['sort'], 'score_desc');
      expect(host.requests.single.$3['page'], 1);
      expect(controller.activeExternalSort, 'score_desc');
      expect(tester.takeException(), isNull);
    });

    testWidgets('Gelbooru single feed, alias mirror and visibility at $width', (
      tester,
    ) async {
      const alias = 'booru.gelbooru';
      expect(PtiloSiteProtocol.forSource(alias).home, [PtiloHomeFeed.latest]);
      expect(PtiloSiteProtocol.forSource('gelbooru').home, [
        PtiloHomeFeed.latest,
      ]);
      sources.updateCredentials(
        alias,
        const SourceSiteCredentials(customBaseUrl: mirror),
      );
      await showHome(tester, source: alias, active: false, width: width);
      expect(host.requests, isEmpty);
      expect(rust.searches, isEmpty);
      await showHome(tester, source: alias, width: width);
      await tester.pumpAndSettle();
      final request = host.requests.single;
      expect(request.$2, 'search');
      expect(request.$3['baseUrl'], mirror);
      expect(request.$3['page'], 1);
      expect(find.byKey(const ValueKey('site_home_latest')), findsOneWidget);
      expect(find.byKey(const ValueKey('site_home_score')), findsOneWidget);
      expect(find.byKey(const ValueKey('site_home_random')), findsOneWidget);
      expect(
        find.text(
          siteStrings(tester.element(find.byType(PtiloSiteHome))).empty,
        ),
        findsOneWidget,
      );
      expect(rust.searches, isEmpty);
      expect(tester.takeException(), isNull);
    });

    testWidgets('Pawchive switches four cached feeds at $width', (
      tester,
    ) async {
      expect(
        PtiloSiteProtocol.forSource('pawchive').home,
        PtiloHomeFeed.values,
      );
      await showHome(tester, source: 'pawchive', width: width);
      await tester.pumpAndSettle();
      for (final feed in ['day', 'week', 'month', 'latest']) {
        final option = find.byKey(ValueKey('site_home_$feed'));
        await tester.ensureVisible(option);
        await tester.pumpAndSettle();
        await tester.tap(option);
        await tester.pumpAndSettle();
      }
      expect(
        host.requests.map((request) => (request.$2, request.$3['range'])),
        [
          ('search', null),
          ('popular', 'day'),
          ('popular', 'week'),
          ('popular', 'month'),
        ],
      );
      expect(tester.takeException(), isNull);
    });
  }

  testWidgets('week date resets paging and is sent to the plugin', (
    tester,
  ) async {
    await showHome(tester, source: 'pawchive', width: 360);
    await tester.pumpAndSettle();
    final week = find.byKey(const ValueKey('site_home_week'));
    await tester.ensureVisible(week);
    await tester.tap(week);
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('site_home_date')));
    await tester.pumpAndSettle();
    final strings = MaterialLocalizations.of(
      tester.element(find.byType(DatePickerDialog)),
    );
    await tester.tap(find.text(strings.okButtonLabel));
    await tester.pumpAndSettle();
    expect(
      host.requests.last.$3['date'],
      matches(RegExp(r'^\d{4}-\d\d-\d\d$')),
    );
    expect(host.requests.last.$3['range'], 'week');
    expect(host.requests.last.$3['page'], 1);
    expect(tester.takeException(), isNull);
  });

  testWidgets('session change discards old response and deduplicates pages', (
    tester,
  ) async {
    final old = Completer<_Data>();
    host.reply = (args) {
      if (args['cookie'] == null) return old.future;
      return args['page'] == 1 ? _page(['2'], more: true) : _page(['2', '3']);
    };
    await showHome(tester);
    expect(host.requests, hasLength(1));
    sources.updateCredentials(
      'gelbooru',
      const SourceSiteCredentials(cookie: 'session=fixture'),
    );
    await showHome(tester);
    await tester.pumpAndSettle();
    expect(titles(tester), ['post2']);
    old.complete(_page(['1']));
    await tester.pumpAndSettle();
    expect(titles(tester), ['post2']);
    final strings = siteStrings(tester.element(find.byType(PtiloSiteHome)));
    await tester.tap(find.text(strings.more));
    await tester.pumpAndSettle();
    expect(titles(tester), unorderedEquals(['post2', 'post3']));
    expect(host.requests.map((request) => request.$3['page']), [1, 1, 2]);
    expect(find.text(strings.more), findsNothing);
  });

  testWidgets('failed read offers retry and successful empty stays empty', (
    tester,
  ) async {
    rust.fail = true;
    host.reply = (_) => throw StateError('offline');
    await showHome(tester);
    await tester.pumpAndSettle();
    final strings = siteStrings(tester.element(find.byType(PtiloSiteHome)));
    expect(find.text(strings.error), findsOneWidget);
    host.reply = (_) => _page([]);
    await tester.tap(find.text(strings.retry));
    await tester.pumpAndSettle();
    expect(find.text(strings.empty), findsOneWidget);
    expect(host.requests.map((request) => request.$3['page']), [1, 1]);
    expect(rust.searches, hasLength(1));
  });

  PtiloArtworkItem preview() => controller.externalWorkToArtworkItem(
    mapPtiloRustExternalItems(
      sources,
      [
        {'nativeId': '77', 'previewUrl': 'https://example.test/thumb.jpg'},
      ],
      fallbackSourceId: 'gelbooru',
      fallbackDisplayName: 'Gelbooru',
    ).single,
  );

  test(
    'collection and bulk download share original, artist and public headers',
    () async {
      host.reply = (args) => {
        'id': '77',
        'nativeId': '77',
        'authorName': 'demo',
        'authorNativeId': 'demo',
        'tagGroups': {
          'artist': ['demo'],
          'character': ['c'],
        },
        'width': 1920,
        'height': 1080,
        'primaryFileType': 'video',
        'originalUrl': 'https://example.test/movie.webm',
        'mediaHeaders': {
          'Referer': 'https://example.test/post/77',
          'Cookie': 'fixture',
        },
      };
      final card = preview();
      final result = await controller.collectSiteWorks('gelbooru', 'demo', [
        card,
        card,
      ]);
      expect(result, (count: 1, total: 2));
      final data = (rust.collected.single['items'] as List).single as Map;
      expect(data['tagGroups']['artist'], ['demo']);
      expect(data['originalUrl'], 'https://example.test/movie.webm');
      final row = (await controller.externalDownloadItems([card])).single;
      expect(row['mediaUrl'], 'https://example.test/movie.webm');
      expect(row['mediaHeaders'], {'Referer': 'https://example.test/'});
      expect(controller.detailedArtwork(card).width, 1920);
      expect(host.requests.single.$2, 'getDetail');
    },
  );

  test(
    'a restricted post remains collectible with its original query',
    () async {
      host.reply = (_) => {
        'nativeId': '77',
        'previewUrl': 'https://example.test/thumb.jpg',
      };
      controller.activeExternalSort = 'score_desc';
      controller.activeExternalRating = 'general';
      await controller.collectSiteWorks('gelbooru', 'sky', [preview()]);
      final params = rust.collected.single;
      final snapshot = params['snapshot'] as Map;
      final scope = snapshot['scope'] as Map;
      expect(scope['sort'], 'score_desc');
      expect(scope['rating'], 'general');
      expect(snapshot['query'], 'sky');
      expect((params['items'] as List).single['originalUrl'], '');
    },
  );

  test(
    'single download resolves a preview before enqueueing the original',
    () async {
      await controller.stateStore.hydrate();
      host.reply = (_) => {
        'id': '77',
        'nativeId': '77',
        'originalUrl': 'https://example.test/file.webm',
        'sampleUrl': 'https://example.test/sample.jpg',
        'primaryFileType': 'video',
        'mediaHeaders': {
          'Referer': 'https://gelbooru.com/',
          'Cookie': 'excluded',
        },
      };
      await controller.enqueueDownload(preview());
      expect(host.requests.single.$2, 'getDetail');
      expect(
        rust.downloads.single['mediaUrl'],
        'https://example.test/file.webm',
      );
      expect(rust.downloads.single['referer'], 'https://gelbooru.com/');
      expect(rust.downloads.single.containsKey('cookieHeader'), isFalse);
      expect(rust.stateEvents, isEmpty);
    },
  );

  test(
    'post lookup preserves the composite Pawchive ID and artist handle',
    () async {
      const id = 'fanbox:123:77';
      final card = controller.externalWorkToArtworkItem(
        mapPtiloRustExternalItems(
          sources,
          [
            {'nativeId': id, 'previewUrl': 'https://example.test/thumb.jpg'},
          ],
          fallbackSourceId: 'pawchive',
          fallbackDisplayName: 'Pawchive',
        ).single,
      );
      host.reply = (_) => {
        'id': id,
        'nativeId': id,
        'authorId': '123',
        'authorNativeId': '123',
        'creatorService': 'fanbox',
        'authorName': 'demo',
        'originalUrl': 'https://example.test/post.jpg',
      };
      final work = await controller.resolveSiteOriginal(card);
      expect(host.requests.single.$3['postId'], id);
      expect(work.id, id);
      expect(work.artistId, 'booru:pawchive:fanbox:123');
      expect(work.artistName, 'demo');
    },
  );

  testWidgets(
    'grouped tags and metadata preserve original artist and uploader',
    (tester) async {
      await tester.binding.setSurfaceSize(const Size(360, 890));
      addTearDown(() => tester.binding.setSurfaceSize(null));
      final work = mapPtiloRustExternalItems(
        sources,
        [
          {
            'nativeId': '77',
            'authorName': 'artist_one',
            'authorNativeId': 'artist_one',
            'tagGroups': {
              'artist': ['artist_one', 'artist_two'],
              'copyright': ['series'],
              'character': ['lead'],
              'general': ['sky'],
              'meta': ['highres'],
            },
            'width': 1234,
            'height': 996,
            'originUrl': 'https://source.example/post',
            'uploaderName': 'uploader_name',
            'rating': 'sensitive',
            'fileSize': 123456,
          },
        ],
        fallbackSourceId: 'booru.gelbooru',
        fallbackDisplayName: 'Gelbooru',
      ).single;
      expect(work.artistId, 'booru:gelbooru:artist_one');
      final art = controller.externalWorkToArtworkItem(work);
      await tester.pumpWidget(
        TranslationProvider(
          child: MaterialApp(
            home: Scaffold(
              body: SingleChildScrollView(
                child: Builder(
                  builder: (context) => Column(
                    children: [
                      withSiteMetadata(
                        context,
                        art,
                        const SizedBox.shrink(),
                        controller,
                      ),
                      buildSiteTags(context, art, controller, (_) {}, (_) {}),
                    ],
                  ),
                ),
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
      final sections = tester.widgetList<PtiloDetailTagsBentoCard>(
        find.byType(PtiloDetailTagsBentoCard),
      );
      expect(sections.map((card) => card.tags), work.tagGroups.values);
      final meta = tester
          .widget<SelectableText>(find.byType(SelectableText).first)
          .data!;
      expect(find.textContaining('uploader_name'), findsOneWidget);
      await tester.tap(find.byKey(const ValueKey('site_uploader_follow')));
      await tester.pumpAndSettle();
      expect(rust.follows.keys, ['uploader:gelbooru:uploader_name']);
      expect(controller.followedArtistIds, isEmpty);
      expect(meta, contains('1234 × 996'));
      expect(meta, contains('123456 B'));
      expect(find.textContaining('source.example'), findsOneWidget);
      expect(tester.takeException(), isNull);
    },
  );

  test('uploader follows survive reload and isolate sites, artists and failed writes', () async {
    const artist = 'booru:gelbooru:demo';
    expect(controller.uploaderSite('booru.safebooru'), isNull);
    expect(controller.uploaderSite('aibooru'), isNull);
    rust.follows[artist] = {'canonicalKey': artist, 'sourceId': 'gelbooru'};
    expect(
      await controller.toggleUploaderFollow('booru.gelbooru', 'Demo'),
      isTrue,
    );
    expect(await controller.toggleUploaderFollow('danbooru', 'Demo'), isTrue);
    controller.followedUploaders.clear();
    await controller.hydrateExternalFollowsAndBookmarks();
    expect(controller.followedArtistIds, {artist});
    expect(controller.followedUploaders, {
      ('gelbooru', 'demo'): 'Demo',
      ('danbooru', 'demo'): 'Demo',
    });
    rust.fail = true;
    expect(await controller.toggleUploaderFollow('gelbooru', 'demo'), isFalse);
    expect(controller.followedUploaders, hasLength(2));
    rust.fail = false;
    expect(await controller.toggleUploaderFollow('gelbooru', 'demo'), isTrue);
    expect(controller.followedUploaders, {('danbooru', 'demo'): 'Demo'});
    expect(controller.followedArtistIds, {artist});
    expect(
      rust.follows.keys,
      unorderedEquals([artist, 'uploader:danbooru:demo']),
    );
  });

  testWidgets(
    'unsigned work opens uploader posts from detail and search menu',
    (tester) async {
      await tester.binding.setSurfaceSize(const Size(360, 890));
      addTearDown(() => tester.binding.setSurfaceSize(null));
      final card = preview();
      expect(card.artistName, isEmpty);
      host.reply = (_) => {
        'id': '77',
        'nativeId': '77',
        'uploaderName': 'danbooru',
        'authorNativeId': '',
        'authorName': '',
        'width': 1978,
        'height': 2048,
        'originalUrl': 'https://example.test/file.jpg',
        'tags': ['artist_request'],
      };
      await controller.loadExternalArtworkDetailExtras(card);
      final art = controller.detailedArtwork(card);
      expect(art.artistId, isEmpty);
      expect(art.artistName, isEmpty);
      expect((art.width, art.height), (1978, 2048));
      expect(controller.detailCache[art.detailCacheKey]!.summary.id, 77);
      controller.activeSearchSourceId = 'gelbooru';
      host.reply = (_) => _page([]);
      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: Builder(
              builder: (context) => Column(
                children: [
                  PtiloExternalCapabilityControlBar(
                    controller: controller,
                    onCycleLayout: () {},
                    onRefresh: () {},
                  ),
                  withSiteMetadata(
                    context,
                    art,
                    const SizedBox.shrink(),
                    controller,
                  ),
                ],
              ),
            ),
          ),
        ),
      );
      await tester.tap(find.byKey(const ValueKey('site_uploader_follow')));
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const ValueKey('site_uploader_posts')));
      await tester.pumpAndSettle();
      expect(host.requests.last.$3['query'], 'user:danbooru');
      final menu = find.byKey(const ValueKey('ptilo_external_more'));
      final s = siteStrings(tester.element(menu));
      await tester.ensureVisible(menu);
      await tester.tap(menu);
      await tester.pumpAndSettle();
      await tester.tap(find.text(s.followedUploaders).last);
      await tester.pumpAndSettle();
      expect(find.text('danbooru'), findsOneWidget);
      await tester.tap(
        find.byKey(const ValueKey('site_followed_uploader_unfollow_danbooru')),
      );
      await tester.pumpAndSettle();
      expect(find.text(s.noUploaders), findsOneWidget);
      expect(rust.follows, isEmpty);
      expect(tester.takeException(), isNull);
    },
  );

  test('preview alone cannot become a download', () async {
    host.reply = (args) => {
      'nativeId': '77',
      'previewUrl': 'https://example.test/thumb.jpg',
    };
    await expectLater(
      controller.externalDownloadItems([preview()]),
      throwsStateError,
    );
    expect(rust.collected, isEmpty);
    await controller.enqueueDownload(preview());
    expect(rust.downloads, isEmpty);
  });

  test(
    'safe search excludes restricted posts even when a site ignores the filter',
    () async {
      host.reply = (_) => {
        'items': [
          for (final rating in [
            'general',
            'sensitive',
            'questionable',
            'explicit',
          ])
            {'nativeId': rating, 'rating': rating},
        ],
      };
      final result = await controller.readExternalPage(
        sourceId: 'danbooru',
        page: 1,
        isCurrent: () => true,
        ratings: const ['safe'],
        popularRange: 'week',
      );
      expect(result!.items.single.id, 'general');
      expect(result.items.single.artistId, isEmpty);
      expect(result.items.single.artistName, isEmpty);
    },
  );

  testWidgets('missing QJS host routes through Rust transport', (tester) async {
    hosts.unregisterHost(host);
    await showHome(tester);
    await tester.pumpAndSettle();
    expect(host.requests, isEmpty);
    expect(rust.searches.single['engine'], 'gelbooru');
    expect(rust.searches.single['page'], 1);
    expect(titles(tester), ['post77']);
  });

  testWidgets('HTTP 429 skips Rust fallback and surfaces status detail', (
    tester,
  ) async {
    host.reply = (_) => throw StateError(
      'RossiQjsPluginHost(ptilo_site_gelbooru/search) [gelbooru] HTTP 429',
    );
    await showHome(tester);
    await tester.pumpAndSettle();
    final strings = siteStrings(tester.element(find.byType(PtiloSiteHome)));
    expect(find.text(strings.error), findsOneWidget);
    expect(find.text('HTTP 429 (Too Many Requests)'), findsOneWidget);
    expect(host.requests, hasLength(1));
    expect(rust.searches, isEmpty);
  });

  testWidgets('upstream HTTP status from fallback surfaces without leaking', (
    tester,
  ) async {
    host.reply = (_) => throw StateError('Gelbooru HTTP 503');
    rust.fail = true;
    await showHome(tester);
    await tester.pumpAndSettle();
    final strings = siteStrings(tester.element(find.byType(PtiloSiteHome)));
    expect(find.text(strings.error), findsOneWidget);
    expect(rust.searches, hasLength(1));
    expect(find.textContaining('503'), findsNothing);
    expect(ptiloDescribeExternalLoadError(StateError('booru HTTP 403')), 'HTTP 403 (Forbidden)');
    expect(ptiloDescribeExternalLoadError(StateError('secret=abc123')), isNull);
  });
}
