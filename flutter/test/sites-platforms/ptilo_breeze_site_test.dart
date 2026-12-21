import 'dart:async';

import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/shell/ptilo_direct_site_catalog.dart';
import 'package:ptilo_flutter/shell/ptilo_site_archetype.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher_state.dart';
import 'package:ptilo_flutter/workspace/ptilo_breeze_site_adapter.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

final class _FakeBreezeBridge implements VenireBreezePluginBridge {
  final StreamController<void> _changed = StreamController<void>.broadcast();
  List<BreezePluginSummary> plugins = const [];
  int listCalls = 0;
  final List<(String, String, int, Map<String, Object?>)> homeCalls = [];
  final List<(String, String, int, Map<String, Object?>)> searchCalls = [];
  final List<BreezePictureRef> resolvedPictures = [];
  final List<(String, String, String)> chapterPageCalls = [];

  void emitChanged() => _changed.add(null);

  void dispose() => unawaited(_changed.close());

  @override
  Stream<void> get onPluginsChanged => _changed.stream;

  @override
  Future<List<BreezePluginSummary>> listEnabledPlugins({
    bool refresh = false,
  }) async {
    listCalls++;
    return plugins;
  }

  @override
  Future<List<BreezeHomeTabDescriptor>> fetchHomeTabs(String pluginId) async =>
      const [BreezeHomeTabDescriptor(id: 'latest', title: '最新')];

  @override
  Future<BreezeComicListPage> fetchHomeTabPage({
    required String pluginId,
    required String tabId,
    required int page,
    Map<String, Object?> extern = const {},
  }) async {
    homeCalls.add((pluginId, tabId, page, Map.of(extern)));
    return BreezeComicListPage(
      items: [
        MediaWork(
          id: 'comic_${page}_1',
          sourceId: venireBreezeSourceId(pluginId),
          sourceDisplayName: 'JM 漫画',
          category: ContentSourceCategory.manga,
          kind: MediaWorkKind.chapteredManga,
          title: 'Page $page Comic',
          artistId: 'breeze:$pluginId:author1',
          artistName: 'Author 1',
          tags: const ['manga'],
        ),
      ],
      page: page,
      hasNextPage: page == 1,
      nextExtern: {'cursor': 'p$page'},
    );
  }

  @override
  Future<BreezeComicListPage> searchComics({
    required String pluginId,
    required String keyword,
    required int page,
    Map<String, Object?> extern = const {},
  }) async {
    searchCalls.add((pluginId, keyword, page, Map.of(extern)));
    return BreezeComicListPage(
      items: [
        MediaWork(
          id: 'search_${keyword}_$page',
          sourceId: venireBreezeSourceId(pluginId),
          sourceDisplayName: 'JM 漫画',
          category: ContentSourceCategory.manga,
          kind: MediaWorkKind.chapteredManga,
          title: 'Found $keyword',
          artistId: 'breeze:$pluginId:author1',
          artistName: 'Author 1',
          tags: [keyword],
        ),
      ],
      page: page,
      hasNextPage: false,
    );
  }

  @override
  Future<MediaWork> fetchComicDetail({
    required String pluginId,
    required String comicId,
  }) async => MediaWork(
    id: comicId,
    sourceId: venireBreezeSourceId(pluginId),
    sourceDisplayName: 'JM 漫画',
    category: ContentSourceCategory.manga,
    kind: MediaWorkKind.chapteredManga,
    title: 'Detail $comicId',
    artistId: 'breeze:$pluginId:author1',
    artistName: 'Author 1',
    tags: const ['fantasy'],
    chapters: const [
      MediaChapterSummary(chapterId: 'ep1', number: '1', title: '第 1 话'),
      MediaChapterSummary(chapterId: 'ep2', number: '2', title: '第 2 话'),
    ],
  );

  @override
  Future<BreezeChapterPagesResult> fetchChapterPages({
    required String pluginId,
    required String comicId,
    required MediaChapterSummary chapter,
  }) async {
    chapterPageCalls.add((pluginId, comicId, chapter.chapterId));
    final picUrl = VenireBreezePictureUrl.encode(
      BreezePictureRef(
        pluginId: pluginId,
        url: 'https://cdn.example/${chapter.chapterId}/1.jpg',
        path: '${chapter.chapterId}_1.jpg',
        cartoonId: comicId,
        chapterId: chapter.chapterId,
        pictureType: 'comic',
      ),
    );
    return BreezeChapterPagesResult(
      chapterId: chapter.chapterId,
      title: chapter.title,
      pages: [BreezeChapterPage(pictureUrl: picUrl, name: '1.jpg', id: 'p1')],
    );
  }

  @override
  Future<String?> resolvePictureFile(BreezePictureRef ref) async {
    resolvedPictures.add(ref);
    return '/tmp/cache/${ref.pluginId}/${ref.path}';
  }

  @override
  Future<bool> openPluginInRossi(String pluginId, {String? comicId}) async =>
      true;
}

final class _StubTransport implements PtiloCoreTransport {
  @override
  String get transportName => 'breeze-test-stub';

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
  ]) async => PtiloBridgeResponse(id: method, ok: true, result: const {});
}

void main() {
  late _FakeBreezeBridge bridge;
  late PtiloCoreClient client;
  late PtiloSettingsStore settingsStore;
  late ContentSourceRegistry sourceRegistry;
  late PtiloWorkspaceController workspaceController;
  late PtiloWorkspaceRegistryController workspaceRegistry;
  late PtiloBreezeSiteSyncService syncService;

  setUp(() {
    bridge = _FakeBreezeBridge()
      ..plugins = const [
        BreezePluginSummary(
          pluginId: 'jm',
          name: '禁漫天堂',
          description: 'JM Breeze 插件',
          version: '1.0.0',
          isEnabled: true,
        ),
        BreezePluginSummary(
          pluginId: 'disabled_plug',
          name: '已禁用插件',
          isEnabled: false,
        ),
      ];
    VenireBreezePluginBridgeRegistry.instance.registerBridge(bridge);
    client = PtiloCoreClient(transport: _StubTransport());
    settingsStore = PtiloSettingsStore(client: client);
    sourceRegistry = ContentSourceRegistry();
    workspaceController = PtiloWorkspaceController(
      client: client,
      sourceRegistry: sourceRegistry,
    );
    workspaceRegistry = PtiloWorkspaceRegistryController(client: client);
    syncService = PtiloBreezeSiteSyncService(
      settingsStore: settingsStore,
      sourceRegistry: sourceRegistry,
    );
  });

  tearDown(() {
    syncService.dispose();
    VenireBreezePluginBridgeRegistry.instance.unregisterBridge(bridge);
    bridge.dispose();
    workspaceRegistry.dispose();
    workspaceController.dispose();
    settingsStore.dispose();
  });

  test('feature toggle defaults to false with zero bridge calls', () async {
    expect(isPtiloRossiBreezeSitesEnabled(settingsStore), isFalse);
    syncService.attach();
    await Future<void>.delayed(Duration.zero);

    expect(bridge.listCalls, 0);
    expect(sourceRegistry.byId('breeze.jm'), isNull);
    final catalog = buildPtiloDirectSiteCatalog(
      registry: workspaceRegistry,
      workspaceController: workspaceController,
    );
    expect(catalog.where((e) => e.instanceId.startsWith('breeze.')), isEmpty);
  });

  test('enabling toggle registers enabled Breeze plugins under comic category', () async {
    syncService.attach();
    settingsStore.setValue(kPtiloEnableRossiBreezeSitesKey, true);
    await syncService.syncNow();

    expect(bridge.listCalls, greaterThanOrEqualTo(1));
    expect(sourceRegistry.byId('breeze.jm'), isNotNull);
    expect(sourceRegistry.byId('breeze.disabled_plug'), isNull);

    final catalog = buildPtiloDirectSiteCatalog(
      registry: workspaceRegistry,
      workspaceController: workspaceController,
    );
    final entry = catalog.singleWhere((e) => e.instanceId == 'breeze.jm');
    expect(entry.name, '禁漫天堂');
    expect(entry.categoryId, 'comic');
    expect(
      resolvePtiloSiteArchetypeForInstance('breeze.jm'),
      PtiloSiteArchetype.comic,
    );

    // Disabling toggle unregisters Breeze plugins cleanly.
    settingsStore.setValue(kPtiloEnableRossiBreezeSitesKey, false);
    await syncService.syncNow();
    expect(sourceRegistry.byId('breeze.jm'), isNull);
  });

  test('PtiloBreezeContentSource forwards home/search pagination extern and detail', () async {
    final source = PtiloBreezeContentSource(
      summary: bridge.plugins.first,
      bridge: bridge,
    );

    final page1 = await source.search(
      const SourceSearchQuery(sourceId: 'breeze.jm', query: '', page: 1),
    );
    expect(page1.works.single.id, 'comic_1_1');
    expect(page1.hasNextPage, isTrue);

    final page2 = await source.search(
      const SourceSearchQuery(sourceId: 'breeze.jm', query: '', page: 2),
    );
    expect(page2.works.single.id, 'comic_2_1');
    expect(bridge.homeCalls.last.$4['cursor'], 'p1');

    final searchRes = await source.search(
      const SourceSearchQuery(sourceId: 'breeze.jm', query: 'magic', page: 1),
    );
    expect(searchRes.works.single.title, 'Found magic');
    expect(bridge.searchCalls.single.$2, 'magic');

    final detail = await source.fetchWorkDetail('42');
    expect(detail?.chapters, hasLength(2));
  });

  test('buildPtiloBreezeChapterReadRequest builds multi-chapter reader request and resolves pictures', () async {
    final controller = PtiloWorkspaceController(
      client: PtiloCoreClient(transport: _StubTransport()),
      sourceRegistry: sourceRegistry,
    );
    addTearDown(controller.dispose);

    final detail = await bridge.fetchComicDetail(pluginId: 'jm', comicId: '42');
    final art = controller.externalWorkToArtworkItem(detail);

    final req = await buildPtiloBreezeChapterReadRequest(
      art: art,
      work: detail,
      chapterIndex: 0,
      controller: controller,
    );
    expect(req, isNotNull);
    expect(req!.pageUrls, hasLength(1));
    expect(req.collection, isNotNull);
    expect(req.collection!.chapters, hasLength(2));

    // Resolve image via bridge (simulating JM descramble / cache lookup).
    final localFile = await req.imageFileResolver!(req.pageUrls.single);
    expect(localFile, '/tmp/cache/jm/ep1_1.jpg');
    expect(bridge.resolvedPictures.single.chapterId, 'ep1');

    // Switching to chapter 2 resolves ep2 pages lazily.
    final ch2Req = await req.collection!.chapters[1].resolve();
    expect(ch2Req.title, contains('第 2 话'));
    expect(bridge.chapterPageCalls.last.$3, 'ep2');
  });
}
