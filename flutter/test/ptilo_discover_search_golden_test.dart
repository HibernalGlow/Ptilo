import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_extra_pages_and_panes.dart';
import 'package:ptilo_flutter/features/discover/ptilo_ranking_and_search_views.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

final class _FakeBooruSource implements ContentSource {
  _FakeBooruSource();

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

final class _NoopDispatcher implements CapabilityDispatcher {
  @override
  Future<CapabilityResult> dispatch(CapabilityRequest request) async =>
      const CapabilityResult.ok(handledByModuleId: 'rossi');
}

const _goldenFontFamily = 'VenireGoldenCJK';
bool _fontsLoaded = false;

Future<void> _ensureGoldenFontsLoaded() async {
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
    '/Users/glow/.local/share/mise/installs/flutter/3.50.0/bin/cache/artifacts/material_fonts/MaterialIcons-Regular.otf',
  );
  if (iconsFile.existsSync()) {
    final iconLoader = FontLoader('MaterialIcons');
    final bytes = await iconsFile.readAsBytes();
    iconLoader.addFont(Future.value(ByteData.sublistView(bytes)));
    await iconLoader.load();
  }
}

Widget _wrapPtiloApp({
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

void main() {
  setUpAll(() async {
    LocaleSettings.setLocale(AppLocale.zhCn);
    await _ensureGoldenFontsLoaded();
  });

  const goldenRoot =
      '../../../../docs/parity/screenshots/discover_search_slice';

  testWidgets('Group 2 发现/推荐/榜单/搜索/小说/Booru 全套 Golden 与交互回归验证', (tester) async {
    // Match the logical CMP visual-audit viewport, not the narrow layout gate.
    const desktopSize = Size(1280, 840);
    tester.view.physicalSize = desktopSize;
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.resetPhysicalSize);

    // 1. 01_shell_discover_light (PtiloInteractiveWorkspace 桌面默认发现页)
    await tester.pumpWidget(
      _wrapPtiloApp(
        viewport: desktopSize,
        child: PtiloInteractiveWorkspace(dispatcher: _NoopDispatcher()),
      ),
    );
    await _settle(tester);
    expect(find.text('热度标签'), findsOneWidget);
    await expectLater(
      find.byType(MaterialApp),
      matchesGoldenFile(
        '$goldenRoot/venire_desktop_01_shell_discover_light.png',
      ),
    );

    // 2. 04_discover_channel (点击「当前最热」进入发现子频道 排行榜 -> 今日榜)
    await tester.tap(find.text('当前最热').first);
    await _settle(tester);
    expect(
      find.byKey(const ValueKey('ptilo_discover_subchannel_page')),
      findsOneWidget,
    );
    await expectLater(
      find.byType(MaterialApp),
      matchesGoldenFile('$goldenRoot/venire_desktop_04_discover_channel.png'),
    );
    await tester.tap(
      find.byKey(const ValueKey('ptilo_discover_subchannel_back')),
    );
    await _settle(tester);

    // 3. 05_recommend_works (切换至「推荐」页，含推荐内容/热门标签与今日排行榜条)
    await tester.tap(find.text('推荐').first);
    await _settle(tester);
    expect(find.text('推荐内容').hitTestable(), findsWidgets);
    expect(find.text('今日排行榜').hitTestable(), findsOneWidget);
    await expectLater(
      find.byType(MaterialApp),
      matchesGoldenFile('$goldenRoot/venire_desktop_05_recommend_works.png'),
    );

    // 4. 06_ranking_with_date (切换至「榜单」，验证日期回溯条)
    await tester.tap(find.text('榜单').first);
    final dynamic workspaceState = tester.state(
      find.byType(PtiloInteractiveWorkspace),
    );
    // ignore: avoid_dynamic_calls
    (workspaceState.controllerForTest as PtiloWorkspaceController)
        .setRankingDate('2026-11-25');
    await _settle(tester);
    expect(
      find.byKey(const ValueKey('ptilo_ranking_date_clear_btn')).hitTestable(),
      findsOneWidget,
    );
    await expectLater(
      find.byType(MaterialApp),
      matchesGoldenFile('$goldenRoot/venire_desktop_06_ranking_with_date.png'),
    );

    // 5. 09_search_dashboard -> 08_search_results -> 10_local_ranking_selector
    await tester.tap(find.text('搜索').first);
    await _settle(tester);
    expect(find.text('搜索小组件看板').hitTestable(), findsOneWidget);
    await expectLater(
      find.byType(MaterialApp),
      matchesGoldenFile('$goldenRoot/venire_desktop_09_search_dashboard.png'),
    );

    // 触发搜索进入 08_search_results（含存为预设 + tag chips + 匹配画师条）
    await tester.enterText(
      find.byKey(const ValueKey('ptilo_search_input')).first,
      '白面鸮',
    );
    await tester.tap(
      find.byKey(const ValueKey('ptilo_search_submit_btn')).first,
    );
    await _settle(tester);
    expect(
      find.byKey(const ValueKey('ptilo_search_save_preset_chip')).hitTestable(),
      findsOneWidget,
    );
    await expectLater(
      find.byType(MaterialApp),
      matchesGoldenFile('$goldenRoot/venire_desktop_08_search_results.png'),
    );

    // 切换「本地」Tab 验证 10_local_ranking_selector
    await tester.tap(find.text('本地').first);
    await _settle(tester);
    expect(find.text('选择本地热度预设').hitTestable(), findsOneWidget);
    await expectLater(
      find.byType(MaterialApp),
      matchesGoldenFile(
        '$goldenRoot/venire_desktop_10_local_ranking_selector.png',
      ),
    );

    // 6. 73_booru_discover (Booru 多源图源发现页)
    final booruRegistry = ContentSourceRegistry()
      ..registerAll([_FakeBooruSource()]);
    final booruController = PtiloWorkspaceController(
      sourceRegistry: booruRegistry,
    );
    addTearDown(booruController.dispose);
    booruController.selectSearchSource('booru_danbooru');
    await booruController.executeRemoteSearch(refresh: true);
    await tester.pumpWidget(
      _wrapPtiloApp(
        viewport: desktopSize,
        child: Scaffold(
          body: DefaultTextStyle.merge(
            style: const TextStyle(fontFamily: _goldenFontFamily),
            child: PtiloSearchView(
              controller: booruController,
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
      matchesGoldenFile('$goldenRoot/venire_desktop_73_booru_discover.png'),
    );

    // 7. 11_novel_recommendation (独立渲染小说推荐流页面)
    final controller = PtiloWorkspaceController();
    addTearDown(controller.dispose);
    await tester.pumpWidget(
      _wrapPtiloApp(
        viewport: desktopSize,
        child: Scaffold(
          body: DefaultTextStyle.merge(
            style: const TextStyle(fontFamily: _goldenFontFamily),
            child: PtiloNovelRecommendationView(
              controller: controller,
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
        '$goldenRoot/venire_desktop_11_novel_recommendation.png',
      ),
    );

    // 7. CMP 手机基线：400×890 逻辑像素，实际进入推荐页。
    const mobileSize = Size(400, 890);
    tester.view.physicalSize = mobileSize;
    await tester.pumpWidget(
      _wrapPtiloApp(
        viewport: mobileSize,
        child: PtiloInteractiveWorkspace(dispatcher: _NoopDispatcher()),
      ),
    );
    await _settle(tester);
    final dynamic mobileState = tester.state(
      find.byType(PtiloInteractiveWorkspace),
    );
    // ignore: avoid_dynamic_calls
    mobileState.selectTabForTest(PtiloTab.recommend);
    await _settle(tester);
    expect(find.text('今日排行榜').hitTestable(), findsOneWidget);
    await expectLater(
      find.byType(MaterialApp),
      matchesGoldenFile('$goldenRoot/venire_mobile_05_recommend_works.png'),
    );
  }, tags: ['golden']);
}
