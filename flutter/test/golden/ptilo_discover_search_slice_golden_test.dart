import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_extra_pages_and_panes.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/discover/ptilo_masonry_grid.dart';
import 'package:ptilo_flutter/features/discover/ptilo_ranking_and_search_views.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_bar_and_controls.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

final class _SliceFakeBooruSource implements ContentSource {
  _SliceFakeBooruSource();

  @override
  ContentSourceDescriptor get descriptor => const ContentSourceDescriptor(
    id: 'booru_danbooru',
    displayName: 'Danbooru',
    category: ContentSourceCategory.booru,
    baseUrl: 'https://danbooru.donmai.us',
    originProvider: 'prisma',
    description: 'Danbooru Booru',
    capabilities: ProviderCapabilities(),
  );

  static const _works = [
    MediaWork(
      id: '8842331',
      sourceId: 'booru_danbooru',
      sourceDisplayName: 'Danbooru',
      category: ContentSourceCategory.booru,
      kind: MediaWorkKind.singleImage,
      title: '海边少女与白色草帽',
      artistId: 'machiko_art',
      artistName: '街子まき',
      tags: ['街子まき', '1girl', 'original', 'sea'],
      rating: ContentRating.general,
      score: 1420,
      accentTopHex: 0xFFB8E2CE,
      accentBottomHex: 0xFF79A892,
      pageCount: 1,
    ),
    MediaWork(
      id: '8842332',
      sourceId: 'booru_danbooru',
      sourceDisplayName: 'Danbooru',
      category: ContentSourceCategory.booru,
      kind: MediaWorkKind.singleImage,
      title: '雨夜霓虹站台',
      artistId: 'machiko_art',
      artistName: '街子まき',
      tags: ['街子まき', '1girl', 'original', 'sea'],
      rating: ContentRating.general,
      score: 960,
      accentTopHex: 0xFFCBE8A8,
      accentBottomHex: 0xFF6B8E4E,
      pageCount: 1,
    ),
    MediaWork(
      id: '8842333',
      sourceId: 'booru_danbooru',
      sourceDisplayName: 'Danbooru',
      category: ContentSourceCategory.booru,
      kind: MediaWorkKind.singleImage,
      title: '玻璃花房里的微风',
      artistId: 'machiko_art',
      artistName: '街子まき',
      tags: ['街子まき', '1girl', 'original', 'sea'],
      rating: ContentRating.general,
      score: 790,
      accentTopHex: 0xFFB2DFDB,
      accentBottomHex: 0xFF3E7873,
      pageCount: 1,
    ),
    MediaWork(
      id: '8842334',
      sourceId: 'booru_danbooru',
      sourceDisplayName: 'Danbooru',
      category: ContentSourceCategory.booru,
      kind: MediaWorkKind.singleImage,
      title: '清晨防波堤的蓝调',
      artistId: 'machiko_art',
      artistName: '街子まき',
      tags: ['街子まき', '1girl', 'original', 'sea'],
      rating: ContentRating.general,
      score: 1105,
      accentTopHex: 0xFFAEE2EC,
      accentBottomHex: 0xFF2F7284,
      pageCount: 1,
    ),
  ];

  @override
  Future<List<String>> autocompleteTags(
    String prefix, {
    int limit = 10,
  }) async => const ['1girl', 'original', 'sea'];

  @override
  Future<MediaWork?> fetchWorkDetail(String workId) async =>
      _works.where((w) => w.id == workId).firstOrNull;

  @override
  Future<SourceSearchResult> search(
    SourceSearchQuery query, {
    SourceSiteCredentials? credentials,
  }) async => SourceSearchResult(
    sourceId: descriptor.id,
    translated: translateQuery(query, credentials: credentials),
    works: _works,
    totalEstimate: _works.length,
    hasNextPage: false,
  );

  @override
  TranslatedSiteQuery translateQuery(
    SourceSearchQuery query, {
    SourceSiteCredentials? credentials,
  }) => TranslatedSiteQuery(
    sourceId: descriptor.id,
    effectiveBaseUrl: descriptor.baseUrl,
    wireQuery: query.query,
    requestPreview: '${descriptor.baseUrl}/posts.json?tags=${query.query}',
    notes: const ['Danbooru 匿名访问单次查询最多 2 个标签，超出部分已转为本地后置过滤'],
  );
}

final class _SliceNoopDispatcher implements CapabilityDispatcher {
  @override
  Future<CapabilityResult> dispatch(CapabilityRequest request) async =>
      const CapabilityResult.ok(handledByModuleId: 'rossi');
}

const _goldenFontFamily = 'VenireGoldenCJK';
bool _sliceFontsLoaded = false;

Future<void> _ensureSliceGoldenFontsLoaded() async {
  if (_sliceFontsLoaded) return;
  _sliceFontsLoaded = true;

  final cjkFile = File('/System/Library/Fonts/Hiragino Sans GB.ttc');
  if (cjkFile.existsSync()) {
    final loader = FontLoader(_goldenFontFamily);
    final bytes = await cjkFile.readAsBytes();
    loader.addFont(Future.value(ByteData.sublistView(bytes)));
    await loader.load();
  }

  final iconsFile = File(
    '/Users/glow/.local/share/mise/installs/flutter/3.50.0/bin/cache/artifacts/material_fonts/MaterialIcons-Regular.otf',
  );
  if (iconsFile.existsSync()) {
    final iconLoader = FontLoader('MaterialIcons');
    final bytes = await iconsFile.readAsBytes();
    iconLoader.addFont(Future.value(ByteData.sublistView(bytes)));
    await iconLoader.load();
  }
}

Widget _wrapSliceApp({
  required Size viewport,
  required Widget child,
  Brightness brightness = Brightness.light,
}) {
  final baseTheme = VenireTheme.build(
    brightness: brightness,
    preset: VenirePalettePreset.ptiloSage,
  );
  final themed = baseTheme.copyWith(
    textTheme: baseTheme.textTheme.apply(fontFamily: _goldenFontFamily),
    primaryTextTheme: baseTheme.primaryTextTheme.apply(
      fontFamily: _goldenFontFamily,
    ),
  );
  return MediaQuery(
    data: MediaQueryData(size: viewport),
    child: MaterialApp(
      key: child.key != null ? ValueKey('app_${child.key}') : null,
      debugShowCheckedModeBanner: false,
      theme: themed,
      home: VenireExpressiveThemeBridge(child: child),
    ),
  );
}

Future<void> _settle(WidgetTester tester, {int frames = 10}) async {
  for (var i = 0; i < frames; i++) {
    await tester.pump(const Duration(milliseconds: 80));
  }
}

Widget _buildMultiSourceFeedHarness(PtiloWorkspaceController controller) {
  final pixivItems = PtiloWorkspaceController.catalog.take(2).toList();
  final booruItems = _SliceFakeBooruSource._works
      .take(3)
      .map(controller.externalWorkToArtworkItem)
      .toList();
  final mixed = [...pixivItems, ...booruItems];

  return Scaffold(
    body: DefaultTextStyle.merge(
      style: const TextStyle(fontFamily: _goldenFontFamily),
      child: CustomScrollView(
        key: const ValueKey('ptilo_multisource_feed_page'),
        slivers: [
          SliverPadding(
            padding: const EdgeInsets.fromLTRB(16, 16, 16, 24),
            sliver: SliverLayoutBuilder(
              builder: (context, constraints) {
                final cols = computeAdaptiveColumnCount(
                  viewportWidth: constraints.crossAxisExtent,
                  layoutMode: controller.layoutMode,
                  densityOffset: controller.densityOffset,
                );
                return PtiloSliverMasonryGrid<PtiloArtworkItem>(
                  items: mixed,
                  columnCount: cols,
                  itemBuilder: (context, art, idx) => PtiloOverlayArtworkCard(
                    artwork: art,
                    client: controller.client,
                    sourcePrefix: idx < 2 ? 'pixiv' : 'ext_booru_danbooru',
                    metaBadge: idx >= 2 ? 'Danbooru' : null,
                    bookmarkCue: controller.bookmarkCue,
                    bookmarked: controller.bookmarkedIds.contains(art.id),
                    isKept: controller.keptIds.contains(art.numericId),
                    infoStyle: controller.cardInfoStyle,
                    enableMultiCarousel: controller.masonryMultiImageCarousel,
                    aspectRatio: computePtiloAspectRatio(
                      width: art.width,
                      height: art.height,
                      mode: controller.cardAspectMode,
                    ),
                    favoriteTags: controller.favoriteTags,
                    blockedTags: controller.mutedTags.toSet(),
                    onOpenDetail: () {},
                    onToggleBookmark: () => controller.toggleBookmark(art),
                    onOpenArtist: () {},
                  ),
                );
              },
            ),
          ),
        ],
      ),
    ),
  );
}

Widget _buildMultiSourceSearchStripHarness(
  PtiloWorkspaceController controller,
) {
  return Scaffold(
    body: DefaultTextStyle.merge(
      style: const TextStyle(fontFamily: _goldenFontFamily),
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            PtiloSearchSourceScopeStrip(
              controller: controller,
              onOpenTagWorkspace: () {},
              onOpenSubscriptions: () {},
              showExternalOverview: false,
              showMediaFilter: false,
            ),
            const SizedBox(height: 12),
            const PtiloSearchWarningsBanner(
              warnings: [
                'Danbooru 匿名访问单次查询最多 2 个标签，超出部分已转为本地后置过滤',
                'Wallhaven 当前不可用，已从本次跨源搜索中隔离',
              ],
            ),
          ],
        ),
      ),
    ),
  );
}

void main() {
  setUpAll(() async {
    LocaleSettings.setLocale(AppLocale.zhCn);
    await _ensureSliceGoldenFontsLoaded();
  });

  const goldenRoot =
      '../../../../docs/parity/screenshots/discover_search_slice';

  testWidgets('Group 2 发现/推荐/榜单/搜索/多源流/悬浮壳 桌面剩余与移动端全量 Golden 闭环验证', (
    tester,
  ) async {
    // Same logical dimensions as CMP VisualAuditViewports.DESKTOP_AND_MOBILE.
    const desktopSize = Size(1280, 840);
    const mobileSize = Size(400, 890);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.resetPhysicalSize);

    // ==================== Desktop 剩余 5 张 ====================
    tester.view.physicalSize = desktopSize;

    // D1. 01b_shell_discover_dark
    await tester.pumpWidget(
      _wrapSliceApp(
        viewport: desktopSize,
        brightness: Brightness.dark,
        child: PtiloInteractiveWorkspace(dispatcher: _SliceNoopDispatcher()),
      ),
    );
    await _settle(tester);
    expect(find.text('热度标签'), findsOneWidget);
    await expectLater(
      find.byType(MaterialApp),
      matchesGoldenFile(
        '$goldenRoot/venire_desktop_01b_shell_discover_dark.png',
      ),
    );

    // D2. 01c_shell_floating_islands (双悬浮岛 + 推荐页)
    await tester.pumpWidget(
      _wrapSliceApp(
        viewport: desktopSize,
        brightness: Brightness.light,
        child: PtiloInteractiveWorkspace(
          key: const ValueKey('d2_floating'),
          dispatcher: _SliceNoopDispatcher(),
        ),
      ),
    );
    await _settle(tester);
    await tester.longPress(find.byKey(const ValueKey('ptilo_sidebar_toggle')));
    await _settle(tester);
    await tester.tap(find.text('推荐').first);
    await _settle(tester);
    expect(find.text('今日排行榜').hitTestable(), findsOneWidget);
    await expectLater(
      find.byType(MaterialApp),
      matchesGoldenFile(
        '$goldenRoot/venire_desktop_01c_shell_floating_islands.png',
      ),
    );

    // D3. 02_workspace_bubbles_and_hub (推荐页 + 展开工作区气泡栏 + 快捷中枢)
    await tester.pumpWidget(
      _wrapSliceApp(
        viewport: desktopSize,
        brightness: Brightness.light,
        child: PtiloInteractiveWorkspace(
          key: const ValueKey('d3_hub'),
          dispatcher: _SliceNoopDispatcher(),
        ),
      ),
    );
    await _settle(tester);
    final dynamic desktopState = tester.state(
      find.byType(PtiloInteractiveWorkspace),
    );
    // ignore: avoid_dynamic_calls
    desktopState.selectTabForTest(PtiloTab.recommend);
    // ignore: avoid_dynamic_calls
    desktopState.controllerForTest.bubbles.setBarState(
      BubbleBarVisualState.expanded,
    );
    // ignore: avoid_dynamic_calls
    desktopState.setQuickHubOpenForTest(true);
    await _settle(tester);
    expect(find.byKey(const ValueKey('ptilo_quick_hub_sheet')), findsOneWidget);
    await expectLater(
      find.byType(MaterialApp),
      matchesGoldenFile(
        '$goldenRoot/venire_desktop_02_workspace_bubbles_and_hub.png',
      ),
    );

    // D4 & D5. 70_multisource_feed & 72_multisource_search_strip
    final booruRegistry = ContentSourceRegistry()
      ..registerAll([_SliceFakeBooruSource()]);
    final multiController = PtiloWorkspaceController(
      sourceRegistry: booruRegistry,
    );
    addTearDown(multiController.dispose);
    multiController.selectSearchSource('booru_danbooru');
    await multiController.executeRemoteSearch(refresh: true);

    await tester.pumpWidget(
      _wrapSliceApp(
        viewport: desktopSize,
        child: _buildMultiSourceFeedHarness(multiController),
      ),
    );
    await _settle(tester);
    expect(
      find.byKey(const ValueKey('ptilo_multisource_feed_page')),
      findsOneWidget,
    );
    await expectLater(
      find.byType(MaterialApp),
      matchesGoldenFile('$goldenRoot/venire_desktop_70_multisource_feed.png'),
    );

    await tester.pumpWidget(
      _wrapSliceApp(
        viewport: desktopSize,
        child: _buildMultiSourceSearchStripHarness(multiController),
      ),
    );
    await _settle(tester);
    expect(
      find.byKey(const ValueKey('ptilo_search_warnings_banner')),
      findsOneWidget,
    );
    await expectLater(
      find.byType(MaterialApp),
      matchesGoldenFile(
        '$goldenRoot/venire_desktop_72_multisource_search_strip.png',
      ),
    );

    // ==================== Mobile 13 张剩余截图 ====================
    tester.view.physicalSize = mobileSize;

    // M1. 01_shell_discover_light (移动端发现页浅色)
    await tester.pumpWidget(
      _wrapSliceApp(
        viewport: mobileSize,
        brightness: Brightness.light,
        child: PtiloInteractiveWorkspace(
          key: const ValueKey('m1_discover_light'),
          dispatcher: _SliceNoopDispatcher(),
        ),
      ),
    );
    await _settle(tester);
    expect(find.byKey(const ValueKey('ptilo_discover_page')), findsOneWidget);
    await expectLater(
      find.byType(MaterialApp),
      matchesGoldenFile(
        '$goldenRoot/venire_mobile_01_shell_discover_light.png',
      ),
    );

    // M2. 04_discover_channel (移动端点击「当前最热」进入发现子频道)
    await tester.tap(find.text('当前最热').first);
    await _settle(tester);
    expect(
      find.byKey(const ValueKey('ptilo_discover_subchannel_page')),
      findsOneWidget,
    );
    await expectLater(
      find.byType(MaterialApp),
      matchesGoldenFile('$goldenRoot/venire_mobile_04_discover_channel.png'),
    );

    // M3. 01b_shell_discover_dark (移动端发现页深色)
    await tester.pumpWidget(const SizedBox.shrink());
    await tester.pump();
    await tester.pumpWidget(
      _wrapSliceApp(
        viewport: mobileSize,
        brightness: Brightness.dark,
        child: PtiloInteractiveWorkspace(
          key: const ValueKey('m3_discover_dark'),
          dispatcher: _SliceNoopDispatcher(),
        ),
      ),
    );
    await _settle(tester);
    expect(find.byKey(const ValueKey('ptilo_discover_page')), findsOneWidget);
    await expectLater(
      find.byType(MaterialApp),
      matchesGoldenFile(
        '$goldenRoot/venire_mobile_01b_shell_discover_dark.png',
      ),
    );

    // M4. 01c_shell_floating_islands (移动端推荐流)
    await tester.pumpWidget(
      _wrapSliceApp(
        viewport: mobileSize,
        brightness: Brightness.light,
        child: PtiloInteractiveWorkspace(
          key: const ValueKey('m4_recommend'),
          dispatcher: _SliceNoopDispatcher(),
        ),
      ),
    );
    await _settle(tester);
    final dynamic mobileState = tester.state(
      find.byType(PtiloInteractiveWorkspace),
    );
    // ignore: avoid_dynamic_calls
    mobileState.selectTabForTest(PtiloTab.recommend);
    await _settle(tester);
    expect(find.text('今日排行榜'), findsOneWidget);
    await expectLater(
      find.byType(MaterialApp),
      matchesGoldenFile(
        '$goldenRoot/venire_mobile_01c_shell_floating_islands.png',
      ),
    );

    // M5. 02_workspace_bubbles_and_hub (移动端推荐 + 气泡展开 + 快捷中枢)
    // ignore: avoid_dynamic_calls
    mobileState.controllerForTest.bubbles.setBarState(
      BubbleBarVisualState.expanded,
    );
    // ignore: avoid_dynamic_calls
    mobileState.setQuickHubOpenForTest(true);
    await _settle(tester);
    expect(find.byKey(const ValueKey('ptilo_quick_hub_sheet')), findsOneWidget);
    await expectLater(
      find.byType(MaterialApp),
      matchesGoldenFile(
        '$goldenRoot/venire_mobile_02_workspace_bubbles_and_hub.png',
      ),
    );
    // ignore: avoid_dynamic_calls
    mobileState.setQuickHubOpenForTest(false);
    // ignore: avoid_dynamic_calls
    mobileState.controllerForTest.bubbles.setBarState(
      BubbleBarVisualState.collapsed,
    );

    // M6. 06_ranking_with_date (移动端排行榜 + 日期回溯)
    // ignore: avoid_dynamic_calls
    (mobileState.controllerForTest as PtiloWorkspaceController).setRankingDate(
      '2026-11-25',
    );
    // ignore: avoid_dynamic_calls
    mobileState.selectTabForTest(PtiloTab.ranking);
    await _settle(tester);
    expect(find.byKey(const ValueKey('ptilo_ranking_page')), findsOneWidget);
    await expectLater(
      find.byType(MaterialApp),
      matchesGoldenFile('$goldenRoot/venire_mobile_06_ranking_with_date.png'),
    );

    // M7. 09_search_dashboard (移动端搜索看板)
    // ignore: avoid_dynamic_calls
    mobileState.selectTabForTest(PtiloTab.search);
    await _settle(tester);
    expect(find.text('搜索小组件看板').hitTestable(), findsOneWidget);
    await expectLater(
      find.byType(MaterialApp),
      matchesGoldenFile('$goldenRoot/venire_mobile_09_search_dashboard.png'),
    );

    // M8. 08_search_results (移动端搜索结果)
    await tester.enterText(
      find.byKey(const ValueKey('ptilo_search_input')).first,
      '白面鸮',
    );
    await tester.tap(
      find.byKey(const ValueKey('ptilo_search_submit_btn')).first,
    );
    await _settle(tester);
    expect(
      find.byKey(const ValueKey('ptilo_search_results_title')).hitTestable(),
      findsOneWidget,
    );
    await expectLater(
      find.byType(MaterialApp),
      matchesGoldenFile('$goldenRoot/venire_mobile_08_search_results.png'),
    );

    // M9. 10_local_ranking_selector (移动端本地热度预设)
    await tester.tap(find.text('本地').first);
    await _settle(tester);
    expect(find.text('选择本地热度预设').hitTestable(), findsOneWidget);
    await expectLater(
      find.byType(MaterialApp),
      matchesGoldenFile(
        '$goldenRoot/venire_mobile_10_local_ranking_selector.png',
      ),
    );

    // M10. 11_novel_recommendation (移动端小说推荐流)
    final novelController = PtiloWorkspaceController();
    addTearDown(novelController.dispose);
    await tester.pumpWidget(
      _wrapSliceApp(
        viewport: mobileSize,
        child: Scaffold(
          body: DefaultTextStyle.merge(
            style: const TextStyle(fontFamily: _goldenFontFamily),
            child: PtiloNovelRecommendationView(
              controller: novelController,
              onOpenDetail: (_) {},
              onBack: () {},
            ),
          ),
        ),
      ),
    );
    await _settle(tester);
    expect(find.text('推荐小说').hitTestable(), findsWidgets);
    await expectLater(
      find.byType(MaterialApp),
      matchesGoldenFile(
        '$goldenRoot/venire_mobile_11_novel_recommendation.png',
      ),
    );

    // M11. 70_multisource_feed (移动端多源流)
    await tester.pumpWidget(
      _wrapSliceApp(
        viewport: mobileSize,
        child: _buildMultiSourceFeedHarness(multiController),
      ),
    );
    await _settle(tester);
    expect(
      find.byKey(const ValueKey('ptilo_multisource_feed_page')),
      findsOneWidget,
    );
    await expectLater(
      find.byType(MaterialApp),
      matchesGoldenFile('$goldenRoot/venire_mobile_70_multisource_feed.png'),
    );

    // M12. 72_multisource_search_strip (移动端多源搜索条 + 降级横幅)
    await tester.pumpWidget(
      _wrapSliceApp(
        viewport: mobileSize,
        child: _buildMultiSourceSearchStripHarness(multiController),
      ),
    );
    await _settle(tester);
    expect(
      find.byKey(const ValueKey('ptilo_search_warnings_banner')),
      findsOneWidget,
    );
    await expectLater(
      find.byType(MaterialApp),
      matchesGoldenFile(
        '$goldenRoot/venire_mobile_72_multisource_search_strip.png',
      ),
    );

    // M13. 73_booru_discover (移动端 Booru 发现/搜索页)
    await tester.pumpWidget(
      _wrapSliceApp(
        viewport: mobileSize,
        child: Scaffold(
          body: DefaultTextStyle.merge(
            style: const TextStyle(fontFamily: _goldenFontFamily),
            child: PtiloSearchView(
              controller: multiController,
              onOpenDetail: (_) {},
            ),
          ),
        ),
      ),
    );
    await _settle(tester);
    expect(
      find.byKey(const ValueKey('ptilo_booru_feed_modes')).hitTestable(),
      findsOneWidget,
    );
    await expectLater(
      find.byType(MaterialApp),
      matchesGoldenFile('$goldenRoot/venire_mobile_73_booru_discover.png'),
    );
  }, tags: ['golden']);

  testWidgets('390×844 搜索结果顶栏不溢出、不截断，且可返回小组件看板', (tester) async {
    const viewport = Size(390, 844);
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = viewport;
    addTearDown(tester.view.resetDevicePixelRatio);
    addTearDown(tester.view.resetPhysicalSize);
    final controller = PtiloWorkspaceController();
    addTearDown(controller.dispose);
    await tester.pumpWidget(
      _wrapSliceApp(
        viewport: viewport,
        child: Scaffold(
          body: PtiloSearchView(controller: controller, onOpenDetail: (_) {}),
        ),
      ),
    );
    await tester.enterText(
      find.byKey(const ValueKey('ptilo_search_input')).first,
      '白面鸮',
    );
    await tester.tap(
      find.byKey(const ValueKey('ptilo_search_submit_btn')).first,
    );
    await _settle(tester);

    final back = find.byKey(const ValueKey('ptilo_search_back_to_board_btn'));
    final bar = find.byKey(const ValueKey('ptilo_search_bar_face'));
    final toolbar = find.byKey(
      const ValueKey('ptilo_search_compact_context_strip'),
    );
    final backBounds = tester.getRect(back);
    final barBounds = tester.getRect(bar);
    final toolbarBounds = tester.getRect(toolbar);
    expect(backBounds.right, lessThanOrEqualTo(barBounds.left));
    expect(barBounds.right, lessThanOrEqualTo(viewport.width));
    expect(toolbarBounds.right, lessThanOrEqualTo(viewport.width));
    for (final group in [toolbar]) {
      final labels = tester.renderObjectList<RenderParagraph>(
        find.descendant(of: group, matching: find.byType(RichText)),
      );
      expect(labels, isNotEmpty);
      for (final label in labels) {
        expect(
          label.didExceedMaxLines,
          isFalse,
          reason: label.text.toPlainText(),
        );
      }
    }
    expect(tester.takeException(), isNull);
    await tester.tap(board);
    await _settle(tester);
    expect(board, findsNothing);
  });
}
