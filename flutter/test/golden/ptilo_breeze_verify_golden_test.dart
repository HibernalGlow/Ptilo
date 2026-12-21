import 'dart:async';
import 'dart:io';
import 'dart:ui' show ImageByteFormat;

import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_site_detail.dart';
import 'package:ptilo_flutter/features/discover/ptilo_site_home.dart';
import 'package:ptilo_flutter/features/reader/ptilo_reader_handoff.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher_state.dart';
import 'package:ptilo_flutter/workspace/ptilo_breeze_site_adapter.dart';
import 'package:ptilo_flutter/workspace/ptilo_site_protocol.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

const _goldenFontFamily = 'VenireGoldenCJK';
bool _fontsLoaded = false;

Future<void> _ensureFontsLoaded() async {
  if (_fontsLoaded) return;
  _fontsLoaded = true;
  final cjkFile = File('/System/Library/Fonts/Hiragino Sans GB.ttc');
  if (cjkFile.existsSync()) {
    final loader = FontLoader(_goldenFontFamily);
    final bytes = await cjkFile.readAsBytes();
    loader.addFont(Future.value(ByteData.sublistView(bytes)));
    await loader.load();
  }
  final iconsFile = File(
    '/opt/homebrew/share/flutter/bin/cache/artifacts/material_fonts/MaterialIcons-Regular.otf',
  );
  if (iconsFile.existsSync()) {
    final loader = FontLoader('MaterialIcons');
    final bytes = await iconsFile.readAsBytes();
    loader.addFont(Future.value(ByteData.sublistView(bytes)));
    await loader.load();
  }
}

final class _DemoBreezeBridge implements VenireBreezePluginBridge {
  final StreamController<void> _changed = StreamController<void>.broadcast();

  @override
  Stream<void> get onPluginsChanged => _changed.stream;

  void dispose() => unawaited(_changed.close());

  @override
  Future<List<BreezePluginSummary>> listEnabledPlugins({
    bool refresh = false,
  }) async => const [
    BreezePluginSummary(
      pluginId: 'jm',
      name: '禁漫天堂',
      description: 'Rossi · Breeze 漫画插件',
      version: '1.4.2',
      isEnabled: true,
    ),
    BreezePluginSummary(
      pluginId: 'bika',
      name: '哔咔漫画',
      description: 'Rossi · Breeze 漫画插件',
      version: '2.1.0',
      isEnabled: true,
    ),
  ];

  @override
  Future<List<BreezeHomeTabDescriptor>> fetchHomeTabs(String pluginId) async =>
      const [
        BreezeHomeTabDescriptor(id: 'latest', title: '最新更新'),
        BreezeHomeTabDescriptor(id: 'hot', title: '热门排行'),
      ];

  @override
  Future<BreezeComicListPage> fetchHomeTabPage({
    required String pluginId,
    required String tabId,
    required int page,
    Map<String, Object?> extern = const {},
  }) async => BreezeComicListPage(
    items: [
      for (var i = 1; i <= 6; i++)
        MediaWork(
          id: 'jm_comic_$i',
          sourceId: venireBreezeSourceId(pluginId),
          sourceDisplayName: '禁漫天堂',
          category: ContentSourceCategory.manga,
          kind: MediaWorkKind.chapteredManga,
          title: '示例漫画作品 #$i · Breeze 原生流',
          description: '通过 Rossi 桥接器加载的第 $i 部漫画',
          artistId: 'breeze:$pluginId:author_$i',
          artistName: '作者 $i',
          tags: ['全彩', '单行本', '奇幻'],
          bookmarkCount: 120 * i,
          score: 3400 * i,
          chapters: const [
            MediaChapterSummary(chapterId: 'ep1', number: '1', title: '第 1 话'),
            MediaChapterSummary(chapterId: 'ep2', number: '2', title: '第 2 话'),
          ],
        ),
    ],
    page: page,
    hasNextPage: true,
  );

  @override
  Future<BreezeComicListPage> searchComics({
    required String pluginId,
    required String keyword,
    required int page,
    Map<String, Object?> extern = const {},
  }) => fetchHomeTabPage(pluginId: pluginId, tabId: 'latest', page: page);

  @override
  Future<MediaWork> fetchComicDetail({
    required String pluginId,
    required String comicId,
  }) async => MediaWork(
    id: comicId,
    sourceId: venireBreezeSourceId(pluginId),
    sourceDisplayName: '禁漫天堂',
    category: ContentSourceCategory.manga,
    kind: MediaWorkKind.chapteredManga,
    title: '星海旅人 · 完全版',
    description: '多章节 Breeze 漫画详情页渲染与点击跳转验证',
    artistId: 'breeze:$pluginId:kaze',
    artistName: 'Kaze Studio',
    tags: const ['全彩', '奇幻', '冒险', '中文'],
    tagGroups: const {
      'artist': ['Kaze Studio'],
      'general': ['全彩', '奇幻', '冒险'],
      'language': ['中文'],
    },
    score: 18420,
    bookmarkCount: 932,
    originUrl: 'https://example.test/comic/$comicId',
    chapters: const [
      MediaChapterSummary(chapterId: 'ep1', number: '1', title: '第 1 话 · 启程'),
      MediaChapterSummary(chapterId: 'ep2', number: '2', title: '第 2 话 · 雾港'),
      MediaChapterSummary(chapterId: 'ep3', number: '3', title: '第 3 话 · 星门'),
      MediaChapterSummary(chapterId: 'ep4', number: '4', title: '第 4 话 · 归途'),
    ],
  );

  @override
  Future<BreezeChapterPagesResult> fetchChapterPages({
    required String pluginId,
    required String comicId,
    required MediaChapterSummary chapter,
  }) async => BreezeChapterPagesResult(
    chapterId: chapter.chapterId,
    title: chapter.title,
    pages: const [],
  );

  @override
  Future<String?> resolvePictureFile(BreezePictureRef ref) async => null;

  @override
  Future<bool> openPluginInRossi(String pluginId, {String? comicId}) async =>
      true;
}

final class _StubTransport implements PtiloCoreTransport {
  @override
  String get transportName => 'breeze-golden-stub';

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

Widget _wrapApp(Widget child, {Size size = const Size(960, 720)}) {
  final baseTheme = VenireTheme.build(
    brightness: Brightness.light,
    preset: VenirePalettePreset.ptiloSage,
  );
  final themed = baseTheme.copyWith(
    textTheme: baseTheme.textTheme.apply(fontFamily: _goldenFontFamily),
    primaryTextTheme: baseTheme.primaryTextTheme.apply(
      fontFamily: _goldenFontFamily,
    ),
  );
  return TranslationProvider(
    child: MediaQuery(
      data: MediaQueryData(size: size, devicePixelRatio: 1.0),
      child: MaterialApp(
        debugShowCheckedModeBanner: false,
        theme: themed,
        home: VenireExpressiveThemeBridge(child: Scaffold(body: child)),
      ),
    ),
  );
}

Future<void> _settle(WidgetTester tester, {int frames = 10}) async {
  for (var i = 0; i < frames; i++) {
    await tester.pump(const Duration(milliseconds: 60));
  }
}

void main() {
  setUpAll(() async {
    LocaleSettings.setLocale(AppLocale.zhCn);
    await _ensureFontsLoaded();
  });

  testWidgets('capture Breeze toggle, site home, and detail screenshots', (
    tester,
  ) async {
    const outDir = '../../../../docs/parity/screenshots/breeze_sites';
    Directory(outDir).createSync(recursive: true);

    final bridge = _DemoBreezeBridge();
    VenireBreezePluginBridgeRegistry.instance.registerBridge(bridge);
    final client = PtiloCoreClient(transport: _StubTransport());
    final settings = PtiloSettingsStore(client: client);
    final sources = ContentSourceRegistry();
    final controller = PtiloWorkspaceController(
      client: client,
      sourceRegistry: sources,
    );
    final registry = PtiloWorkspaceRegistryController(client: client);
    final sync = PtiloBreezeSiteSyncService(
      settingsStore: settings,
      sourceRegistry: sources,
    );

    addTearDown(() {
      sync.dispose();
      VenireBreezePluginBridgeRegistry.instance.unregisterBridge(bridge);
      bridge.dispose();
      registry.dispose();
      controller.dispose();
      settings.dispose();
    });

    const viewport = Size(960, 720);
    tester.view.physicalSize = viewport;
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);

    sync.attach();
    settings.setValue(kPtiloEnableRossiBreezeSitesKey, true);
    await sync.syncNow();

    const captureKey = ValueKey('breeze_shot_boundary');

    Future<void> shot(String filename, Widget body) async {
      await tester.pumpWidget(
        RepaintBoundary(key: captureKey, child: _wrapApp(body, size: viewport)),
      );
      await _settle(tester, frames: 12);
      expect(tester.takeException(), isNull, reason: filename);
      final boundary = tester.renderObject<RenderRepaintBoundary>(
        find.byKey(captureKey),
      );
      final image = boundary.toImageSync(pixelRatio: 1.0);
      try {
        final data = await tester.runAsync(
          () => image.toByteData(format: ImageByteFormat.png),
        );
        File('$outDir/$filename').writeAsBytesSync(data!.buffer.asUint8List());
      } finally {
        image.dispose();
      }
    }

    // 1. Settings workspace card with Breeze toggle ON
    await shot(
      '01_settings_toggle.png',
      PtiloWorkspaceSwitcherScope(
        registry: registry,
        workspaceController: controller,
        settingsStore: settings,
        onSwitchWorkspace: (_) async {},
        onWorkspaceSwitched: (_) async {},
        child: const Padding(
          padding: EdgeInsets.all(24),
          child: SingleChildScrollView(child: PtiloSettingsWorkspaceCard()),
        ),
      ),
    );

    // 2. Breeze site home feed (breeze.jm)
    final protocolFeeds = PtiloSiteProtocol.forSource('breeze.jm').home;
    await shot(
      '02_site_home.png',
      PtiloSiteHome(
        controller: controller,
        workspaceId: 'breeze.jm',
        sourceId: 'breeze.jm',
        feeds: protocolFeeds.isEmpty
            ? const [PtiloHomeFeed.latest]
            : protocolFeeds,
        active: true,
        onOpenDetail: (art, {int page = 0}) {},
      ),
    );

    // 3. Breeze site detail section with multi-chapter list + grouped tags
    final detailWork = await bridge.fetchComicDetail(
      pluginId: 'jm',
      comicId: '10086',
    );
    final art = controller.externalWorkToArtworkItem(detailWork);
    int? tappedChapter;
    await shot(
      '03_site_detail.png',
      PtiloRossiHandoffScope(
        onOpenInRossi: (item, {int page = 0}) async {
          tappedChapter = page;
        },
        child: SingleChildScrollView(
          padding: const EdgeInsets.all(16),
          child: Builder(
            builder: (ctx) => Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Text(
                  detailWork.title,
                  style: Theme.of(ctx).textTheme.headlineSmall?.copyWith(
                    fontWeight: FontWeight.w800,
                  ),
                ),
                const SizedBox(height: 6),
                Text(
                  '${detailWork.sourceDisplayName} · ${detailWork.artistName}',
                  style: Theme.of(ctx).textTheme.bodyMedium,
                ),
                const SizedBox(height: 12),
                withSiteMetadata(ctx, art, const SizedBox.shrink(), controller),
                const SizedBox(height: 8),
                buildSiteTags(ctx, art, controller, (_) {}, (_) {}),
              ],
            ),
          ),
        ),
      ),
    );

    // Verify tapping a chapter chip triggers Rossi reader handoff with correct index.
    await tester.tap(find.byKey(const ValueKey('breeze_chapter_chip_ep3')));
    await _settle(tester, frames: 4);
    expect(tappedChapter, 2);
  });
}
