import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/core/ptilo_retained_surface.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_and_workspace_views.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_live_host.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart' show TranslationProvider;
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_request_scheduler/venire_request_scheduler.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

const _original = 'https://i.pximg.net/img-original/42_p0.jpg';
const _miss = PtiloBridgeResponse(
  id: '1',
  ok: false,
  error: PtiloBridgeError(code: 'test', message: 'no file'),
);

final class _BlockedTransport implements PtiloCoreTransport {
  final images = <String>[];
  final methods = <String>[];
  late final grid = Completer<PtiloBridgeResponse>();
  late final image = Completer<PtiloBridgeResponse>();
  late final detail = Completer<PtiloBridgeResponse>();

  @override
  String get transportName => 'rust-frb-test';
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
    if (method == 'media.fetch_image') {
      final url = params['url']! as String;
      images.add(url);
      return url == _original ? image.future : grid.future;
    }
    methods.add(method);
    if (method == 'illustration.detail') return detail.future;
    return _miss;
  }
}

final class _SlowComments implements ContentSource, WorkCommentProvider {
  final comments = Completer<List<SourceWorkComment>>();
  final started = Completer<void>();
  @override
  ContentSourceDescriptor get descriptor => const ContentSourceDescriptor(
    id: 'pawchive',
    displayName: 'Pawchive',
    category: ContentSourceCategory.creatorArchive,
    baseUrl: 'https://example.test',
    originProvider: 'prisma',
    description: '',
    capabilities: ProviderCapabilities(),
  );

  @override
  Future<MediaWork?> fetchWorkDetail(String workId) async => const MediaWork(
    id: '42',
    sourceId: 'pawchive',
    sourceDisplayName: 'Pawchive',
    category: ContentSourceCategory.creatorArchive,
    kind: MediaWorkKind.imageGallery,
    title: 'Detail',
    description: 'ready',
    artistId: '7',
    artistName: 'Author',
    tags: [],
    pageUrls: [_original],
  );

  @override
  Future<List<SourceWorkComment>> fetchWorkComments(
    String workId, {
    SourceSiteCredentials? credentials,
  }) {
    started.complete();
    return comments.future;
  }

  @override
  dynamic noSuchMethod(Invocation invocation) => super.noSuchMethod(invocation);
}

void main() {
  final cache = PtiloImageCacheCoordinator.instance;
  final scheduler = VenireRequestScheduler.shared;
  late _BlockedTransport transport;
  late PtiloCoreClient client;

  List<Future<String?>> blockGrid() => [
    for (var i = 0; i < 8; i++)
      cache.resolveToLocalPath(client, 'https://i.pximg.net/grid/$i.jpg'),
  ];

  setUp(() {
    cache.resetForTest();
    transport = _BlockedTransport();
    client = PtiloCoreClient(transport: transport);
  });
  tearDown(() {
    cache.resetForTest();
    expect(scheduler.queuedCount, 0);
    expect(scheduler.activeCount, 0);
  });

  for (final live in [true, false]) {
    testWidgets(
      '${live ? 'Live' : 'Bento'} detail promotes metadata and queued original past eight thumbnails',
      (tester) async {
        tester.view.physicalSize = const Size(1280, 900);
        tester.view.devicePixelRatio = 1;
        addTearDown(tester.view.reset);
        final controller = PtiloWorkspaceController(
          client: client,
          sourceRegistry: ContentSourceRegistry(),
        );
        addTearDown(controller.dispose);
        final artwork = PtiloArtworkItem.fromSummary(
          PtiloIllustSummary.fromJson(const {
            'id': 42,
            'authorId': 7,
            'width': 900,
            'height': 1200,
            'pageUrls': [_original],
          }),
          followedArtistIds: const {},
          bookmarkedIds: const {},
          mutedTags: const {},
        );
        final grid = blockGrid();
        final tile = cache.resolveToLocalPath(client, _original);
        Widget view(bool visible) => TranslationProvider(
          child: MaterialApp(
            theme: VenireTheme.build(
              brightness: Brightness.light,
              preset: VenirePalettePreset.ptiloSage,
            ),
            home: Scaffold(
              body: PtiloRetainedSurface(
                visible: visible,
                child: live
                    ? PtiloLiveDetailHost(
                        artwork: artwork,
                        controller: controller,
                        isPhone: false,
                        initialPage: 0,
                        background: const SizedBox.expand(),
                        onClose: () {},
                        onOpenArtwork: (_, {int page = 0}) {},
                        onOpenTagSearch: (_) {},
                        onHandoffNovel: ({
                          required novelId,
                          required title,
                          required contentText,
                          authorName,
                          seriesId,
                          seriesTitle,
                        }) async {},
                      )
                    : PtiloBentoDetailView(
                        artwork: artwork,
                        controller: controller,
                        initialPage: 0,
                        onClose: () {},
                        onOpenArtwork: (_, {int page = 0}) {},
                        onOpenTagSearch: (_) {},
                        onHandoffToRossi: (_, {int page = 0}) {},
                      ),
              ),
            ),
          ),
        );
        await tester.pumpWidget(view(false));
        expect(transport.images, hasLength(8));
        expect(transport.methods, isNot(contains('illustration.detail')));
        await tester.pumpWidget(view(true));
        await tester.pump();
        expect(transport.methods, ['illustration.detail']);
        expect(transport.images.where((url) => url == _original), hasLength(1));
        expect(scheduler.activeCount, 10);
        transport.detail.complete(
          const PtiloBridgeResponse(
            id: '1',
            ok: true,
            result: {
              'data': {'caption': 'published'},
            },
          ),
        );
        await tester.pump();
        expect(
          controller.detailCache[artwork.detailCacheKey]?.caption,
          'published',
        );
        expect(transport.methods, ['illustration.detail']);
        await tester.pumpWidget(const SizedBox.shrink());
        transport.image.complete(_miss);
        transport.grid.complete(_miss);
        await tester.pump();
        await Future.wait([...grid, tile]);
        expect(transport.methods, ['illustration.detail']);
      },
    );
  }

  test('withdrawal allows immediate rejoin without losing progress or setting cooldown', () async {
    final grid = blockGrid();
    final scope = VenireRequestScope();
    final old = cache.resolveToLocalPath(client, _original, scope: scope);
    scope.dispose();
    final retry = cache.resolveToLocalPath(
      client,
      _original,
      priority: VenireRequestPriority.focused,
    );
    final progress = cache.progressListenableFor(_original);
    expect(await old, isNull);
    expect(cache.progressListenableFor(_original), same(progress));
    expect(cache.hasRecentFailure(_original), isFalse);
    expect(transport.images.where((u) => u == _original), hasLength(1));
    transport.image.complete(_miss);
    transport.grid.complete(_miss);
    await Future.wait([...grid, retry]);
    expect(cache.hasRecentFailure(_original), isTrue);
  });

  test('clearing paths invalidates queued and active writers', () async {
    final grid = blockGrid();
    final tile = cache.resolveToLocalPath(client, _original);
    cache.clearPaths();
    transport.grid.complete(_miss);
    await Future.wait([...grid, tile]);
    expect(transport.images, hasLength(8));
    expect(cache.hasRecentFailure(transport.images.first), isFalse);
    expect(cache.hasRecentFailure(_original), isFalse);
  });

  test('external details notify listeners before blocked comments', () async {
    final source = _SlowComments();
    final controller = PtiloWorkspaceController(
      sourceRegistry: ContentSourceRegistry()..register(source),
      client: PtiloCoreClient(transport: LoopbackPtiloTransport()),
    );
    addTearDown(controller.dispose);
    final artwork = controller.externalWorkToArtworkItem(
      (await source.fetchWorkDetail('42'))!,
    );
    String? published;
    controller.addListener(
      () => published = controller.detailCache[artwork.detailCacheKey]?.caption,
    );
    final extras = controller.loadArtworkDetailExtras(artwork);
    await source.started.future.timeout(const Duration(seconds: 2));
    expect(published, 'ready');
    expect(controller.commentsCache[artwork.detailCacheKey], isNull);
    source.comments.complete(const [
      SourceWorkComment(
        id: '1',
        workId: '42',
        sourceId: 'pawchive',
        authorName: 'Reader',
        body: 'later',
      ),
    ]);
    await extras;
    expect(
      controller.commentsCache[artwork.detailCacheKey]?.single.comment,
      'later',
    );
  });
}
