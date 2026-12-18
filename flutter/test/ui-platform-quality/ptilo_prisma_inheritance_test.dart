import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/discover/ptilo_ranking_and_search_views.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_site_strings.dart';

final class _MockPrismaSource implements ContentSource, WorkCommentProvider {
  _MockPrismaSource({
    required this.descriptor,
    required this.works,
    this.detailById = const {},
    this.commentsById = const {},
  });

  static const String previewPrefix = 'venire://mock/api';

  @override
  final ContentSourceDescriptor descriptor;
  final List<MediaWork> works;
  final Map<String, MediaWork> detailById;
  final Map<String, List<SourceWorkComment>> commentsById;
  final List<SourceSearchQuery> capturedQueries = [];

  @override
  Future<List<String>> autocompleteTags(
    String prefix, {
    int limit = 10,
  }) async => const ['ptilopsis', 'fanbox'];

  @override
  Future<MediaWork?> fetchWorkDetail(String workId) async =>
      detailById[workId] ?? works.where((w) => w.id == workId).firstOrNull;

  @override
  Future<List<SourceWorkComment>> fetchWorkComments(
    String workId, {
    SourceSiteCredentials? credentials,
  }) async => commentsById[workId] ?? const [];

  @override
  Future<SourceSearchResult> search(
    SourceSearchQuery query, {
    SourceSiteCredentials? credentials,
  }) async {
    capturedQueries.add(query);
    if (query.query.trim() == 'trigger_error') {
      throw StateError('Simulated network error');
    }
    final filtered = works.where((w) {
      if (query.creatorService != CreatorArchiveService.all &&
          w.creatorService != query.creatorService) {
        return false;
      }
      return true;
    }).toList();
    return SourceSearchResult(
      sourceId: descriptor.id,
      translated: translateQuery(query, credentials: credentials),
      works: filtered,
      totalEstimate: filtered.length,
      hasNextPage: query.page == 0 && descriptor.zeroBasedPagination,
    );
  }

  @override
  TranslatedSiteQuery translateQuery(
    SourceSearchQuery query, {
    SourceSiteCredentials? credentials,
  }) {
    return TranslatedSiteQuery(
      sourceId: descriptor.id,
      effectiveBaseUrl: previewPrefix,
      wireQuery: query.query,
      requestPreview:
          '$previewPrefix?q=${query.query}&service=${query.creatorService.name}',
      notes: const ['已通过 venire_source_contracts 零耦合继承 Prisma 方言'],
    );
  }
}

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));
  testWidgets('PtiloSearchView 零耦合继承 Prisma 多站点适配、创作者平台筛选与一键入池', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(1280, 1400);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.resetPhysicalSize);

    final registry = ContentSourceRegistry();
    registry.registerAll([
      _MockPrismaSource(
        descriptor: const ContentSourceDescriptor(
          id: 'pawchive',
          displayName: 'Pawchive',
          category: ContentSourceCategory.creatorArchive,
          baseUrl: 'venire://pawchive',
          originProvider: 'prisma',
          description: '创作者归档',
          capabilities: ProviderCapabilities(
            creatorArchives: CapabilitySupport.native,
            multiAttachments: CapabilitySupport.native,
          ),
          supportedServices: [
            CreatorArchiveService.all,
            CreatorArchiveService.fanbox,
            CreatorArchiveService.patreon,
          ],
        ),
        works: const [
          MediaWork(
            id: 'pw_1',
            sourceId: 'pawchive',
            sourceDisplayName: 'Pawchive',
            category: ContentSourceCategory.creatorArchive,
            kind: MediaWorkKind.imageGallery,
            title: 'Fanbox 白面鸮差分包',
            artistId: 'a1',
            artistName: '白面鸮画师',
            tags: ['ptilopsis', 'fanbox'],
            score: 980,
            creatorService: CreatorArchiveService.fanbox,
            attachments: [
              CreatorPostAttachment(
                name: 'pack.zip',
                url: 'venire://pawchive/pack.zip',
                kind: 'archive',
                sizeBytes: 1024000,
              ),
            ],
          ),
        ],
      ),
      _MockPrismaSource(
        descriptor: const ContentSourceDescriptor(
          id: 'danbooru',
          displayName: 'Danbooru',
          category: ContentSourceCategory.booru,
          baseUrl: 'venire://danbooru',
          originProvider: 'prisma',
          description: 'Danbooru v2',
          capabilities: ProviderCapabilities(),
        ),
        works: const [
          MediaWork(
            id: 'db_1',
            sourceId: 'danbooru',
            sourceDisplayName: 'Danbooru',
            category: ContentSourceCategory.booru,
            kind: MediaWorkKind.singleImage,
            title: 'Rhine Lab Morning',
            artistId: 'a2',
            artistName: 'rhine_atelier',
            tags: ['ptilopsis'],
            score: 412,
          ),
        ],
      ),
    ]);

    final controller = PtiloWorkspaceController(sourceRegistry: registry);
    addTearDown(controller.dispose);
    PtiloArtworkItem? opened;

    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: AnimatedBuilder(
            animation: controller,
            builder: (context, _) => PtiloSearchView(
              controller: controller,
              onOpenDetail: (item) => opened = item,
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(
      find.byKey(const ValueKey('ptilo_source_selector_dropdown')),
      findsOneWidget,
    );
    expect(find.byKey(const ValueKey('ptilo_src_pawchive')), findsNothing);

    await tester.tap(
      find.byKey(const ValueKey('ptilo_source_selector_dropdown')),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('ptilo_src_pawchive')));
    await tester.pumpAndSettle();
    expect(find.textContaining('方言转译：'), findsOneWidget);
    expect(find.textContaining('Fanbox 白面鸮差分包'), findsOneWidget);
    final labels = siteStrings(tester.element(find.byType(PtiloSearchView)));
    expect(find.textContaining(labels.attachments(count: 1)), findsOneWidget);

    await tester.tap(find.byKey(const ValueKey('ptilo_prisma_to_pool_btn')));
    await tester.pumpAndSettle();
    expect(controller.localPools.any((p) => p.sourceId == 'pawchive'), isTrue);

    await tester.tap(find.textContaining('Fanbox 白面鸮差分包'));
    await tester.pumpAndSettle();
    expect(opened, isNotNull);
    expect(opened!.sourceId, 'pawchive');
  });

  test(
    'PtiloExternalSourcesMixin 支持 Pawchive 0-based 分页、多图 URL、媒体请求头与详情/评论接线',
    () async {
      final pawchiveSource = _MockPrismaSource(
        descriptor: const ContentSourceDescriptor(
          id: 'pawchive',
          displayName: 'Pawchive',
          category: ContentSourceCategory.creatorArchive,
          baseUrl: 'https://pawchive.pw',
          originProvider: 'prisma',
          description: 'Pawchive',
          capabilities: ProviderCapabilities(
            creatorArchives: CapabilitySupport.native,
            multiAttachments: CapabilitySupport.native,
          ),
          zeroBasedPagination: true,
        ),
        works: const [
          MediaWork(
            id: 'fanbox:123:999',
            sourceId: 'pawchive',
            sourceDisplayName: 'Pawchive',
            category: ContentSourceCategory.creatorArchive,
            kind: MediaWorkKind.imageGallery,
            title: 'Multi Page Pawchive Work',
            artistId: 'fanbox:123',
            artistName: 'BOKABA',
            tags: ['fanbox', 'BOKABA'],
            pageCount: 2,
            previewUrl:
                'https://img.pawchive.pw/thumbnail/data/ab/cd/abcd1.png',
            originalUrl: 'https://file.pawchive.pw/data/ab/cd/abcd1.png',
            pageUrls: [
              'https://file.pawchive.pw/data/ab/cd/abcd1.png',
              'https://file.pawchive.pw/data/ef/12/ef122.png',
            ],
            artistAvatarUrl: 'https://pawchive.pw/icons/fanbox/123',
            mediaHeaders: {
              'Referer': 'https://pawchive.pw/',
              'User-Agent': 'Prisma/4.2.4-beta.2 Flutter local booru browser',
            },
            creatorService: CreatorArchiveService.fanbox,
          ),
        ],
        detailById: const {
          'fanbox:123:999': MediaWork(
            id: 'fanbox:123:999',
            sourceId: 'pawchive',
            sourceDisplayName: 'Pawchive',
            category: ContentSourceCategory.creatorArchive,
            kind: MediaWorkKind.imageGallery,
            title: 'Multi Page Pawchive Work',
            artistId: 'fanbox:123',
            artistName: 'BOKABA',
            tags: ['fanbox', 'BOKABA'],
            pageCount: 2,
            description: 'Full description from detail endpoint',
            previewUrl:
                'https://img.pawchive.pw/thumbnail/data/ab/cd/abcd1.png',
            originalUrl: 'https://file.pawchive.pw/data/ab/cd/abcd1.png',
            pageUrls: [
              'https://file.pawchive.pw/data/ab/cd/abcd1.png',
              'https://file.pawchive.pw/data/ef/12/ef122.png',
            ],
            artistAvatarUrl: 'https://pawchive.pw/icons/fanbox/123',
            mediaHeaders: {
              'Referer': 'https://pawchive.pw/',
              'User-Agent': 'Prisma/4.2.4-beta.2 Flutter local booru browser',
            },
          ),
        },
        commentsById: const {
          'fanbox:123:999': [
            SourceWorkComment(
              id: '42',
              workId: '999',
              sourceId: 'pawchive',
              authorName: 'Viewer',
              body: 'Nice set!',
            ),
          ],
        },
      );

      final registry = ContentSourceRegistry()..register(pawchiveSource);
      final controller = PtiloWorkspaceController(sourceRegistry: registry);
      addTearDown(controller.dispose);

      await controller.selectSearchSource('pawchive');
      expect(pawchiveSource.capturedQueries.single.page, 0);
      expect(controller.activeExternalWorks.length, 1);

      final item = controller.externalWorkToArtworkItem(
        controller.activeExternalWorks.single,
      );
      expect(item.pageUrls.length, 2);
      expect(item.authorAvatarUrl, 'https://pawchive.pw/icons/fanbox/123');
      expect(item.mediaHeaders['Referer'], 'https://pawchive.pw/');

      await controller.loadArtworkDetailExtras(item);
      expect(
        controller.detailCache[item.detailCacheKey]?.caption,
        'Full description from detail endpoint',
      );
      expect(controller.detailCache[item.detailCacheKey]?.pageUrls.length, 2);
      expect(
        controller.commentsCache[item.detailCacheKey]?.single.comment,
        'Nice set!',
      );
    },
  );

  testWidgets('PtiloSearchView 支持 Pawchive 关键词搜索、0-based 加载更多与错误重试', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(1280, 1400);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.resetPhysicalSize);

    final pawchiveSource = _MockPrismaSource(
      descriptor: const ContentSourceDescriptor(
        id: 'pawchive',
        displayName: 'Pawchive',
        category: ContentSourceCategory.creatorArchive,
        baseUrl: 'https://pawchive.pw',
        originProvider: 'prisma',
        description: 'Pawchive',
        capabilities: ProviderCapabilities(
          creatorArchives: CapabilitySupport.native,
          multiAttachments: CapabilitySupport.native,
        ),
        zeroBasedPagination: true,
      ),
      works: const [
        MediaWork(
          id: 'fanbox:123:999',
          sourceId: 'pawchive',
          sourceDisplayName: 'Pawchive',
          category: ContentSourceCategory.creatorArchive,
          kind: MediaWorkKind.imageGallery,
          title: 'Pawchive Search Hit',
          artistId: 'fanbox:123',
          artistName: 'BOKABA',
          tags: ['fanbox'],
        ),
      ],
    );

    final registry = ContentSourceRegistry()..register(pawchiveSource);
    final controller = PtiloWorkspaceController(sourceRegistry: registry);
    addTearDown(controller.dispose);

    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: AnimatedBuilder(
            animation: controller,
            builder: (context, _) =>
                PtiloSearchView(controller: controller, onOpenDetail: (_) {}),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    await tester.tap(
      find.byKey(const ValueKey('ptilo_source_selector_dropdown')),
    );
    await tester.pumpAndSettle();
    await tester.tap(find.byKey(const ValueKey('ptilo_src_pawchive')));
    await tester.pumpAndSettle();
    expect(pawchiveSource.capturedQueries.last.page, 0);

    await tester.enterText(
      find.byKey(const ValueKey('ptilo_search_input')),
      'bokaba',
    );
    await tester.tap(find.byKey(const ValueKey('ptilo_search_submit_btn')));
    await tester.pumpAndSettle();
    expect(pawchiveSource.capturedQueries.last.query, 'bokaba');
    expect(pawchiveSource.capturedQueries.last.page, 0);

    await tester.scrollUntilVisible(
      find.byKey(const ValueKey('ptilo_external_load_more_btn')),
      200,
      scrollable: find.byType(Scrollable).first,
    );
    await tester.tap(
      find.byKey(const ValueKey('ptilo_external_load_more_btn')),
    );
    await tester.pumpAndSettle();
    expect(pawchiveSource.capturedQueries.last.page, 1);
    expect(controller.activeExternalWorks.length, 2);

    await tester.enterText(
      find.byKey(const ValueKey('ptilo_search_input')),
      'trigger_error',
    );
    await tester.testTextInput.receiveAction(TextInputAction.done);
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('ptilo_external_retry_btn')),
      findsOneWidget,
    );
  });
}
