import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/core/ptilo_theme_sync.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/detail/ptilo_danmaku_overlay.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_bookmark_novel_download_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_danmaku_shape_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_search_ai_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_spotlight_nav_stage.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';

Widget _wrapStage(PtiloSettingsStore store, Widget Function() builder) {
  return MaterialApp(
    theme: VenireTheme.build(
      brightness: Brightness.light,
      preset: VenirePalettePreset.ptiloSage,
    ),
    home: Scaffold(
      body: ListenableBuilder(
        listenable: store,
        builder: (context, _) => SingleChildScrollView(child: builder()),
      ),
    ),
  );
}

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  test('纯逻辑验证：弹幕垃圾过滤、Search V3 筛选排序、AI 盾牌判定、小说过滤与下载路径推导', () {
    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final store = PtiloSettingsStore(client: client);
    addTearDown(store.dispose);

    // 1. Danmaku spam & empty comment filter
    final cfg = PtiloDanmakuConfig.fromStore(store);
    final filtered = cfg.filterItems(
      const [
        (text: '神仙画风', source: DanmakuSource.comments),
        (text: '   ', source: DanmakuSource.comments),
        (text: '!!!!!!!', source: DanmakuSource.comments),
        (text: '加微刷赞', source: DanmakuSource.comments),
        (text: '#白面鸮', source: DanmakuSource.tags),
      ],
      {DanmakuSource.comments, DanmakuSource.tags},
    );
    expect(filtered.map((e) => e.text).toList(), ['神仙画风', '#白面鸮']);

    // 2. Search V3 filter & sort
    final searchRes = evaluatePtiloSearchPreviewFilter(
      const [
        PtiloSearchPreviewItem(
          title: 'A',
          bookmarks: 500,
          isAi: false,
          isR18: false,
          isLarge: true,
          daysAgo: 3,
        ),
        PtiloSearchPreviewItem(
          title: 'B_AI',
          bookmarks: 9000,
          isAi: true,
          isR18: false,
          isLarge: true,
          daysAgo: 1,
        ),
        PtiloSearchPreviewItem(
          title: 'C',
          bookmarks: 2500,
          isAi: false,
          isR18: false,
          isLarge: true,
          daysAgo: 2,
        ),
      ],
      sortType: 'POPULAR_DESC',
      aiFilter: 'HIDE_AI',
      r18Filter: 'ALL_AGES',
      sizeFilter: 'LARGE',
      minStars: 1000,
    );
    expect(searchRes.map((e) => e.title).toList(), ['C']);

    // 3. AI shield policy
    expect(
      shouldBlockPtiloAiSample(
        deleteAiIllust: true,
        strength: 1,
        exemptFollowed: true,
        aiTagAssist: true,
        isOfficialAi: true,
        hasAiTag: true,
        isSuspectedAi: false,
        isFollowedAuthor: true,
      ),
      isFalse,
    );
    expect(
      shouldBlockPtiloAiSample(
        deleteAiIllust: true,
        strength: 1,
        exemptFollowed: true,
        aiTagAssist: true,
        isOfficialAi: false,
        hasAiTag: true,
        isSuspectedAi: false,
        isFollowedAuthor: false,
      ),
      isTrue,
    );

    // 4. Novel filter
    expect(
      passesPtiloNovelFilter(
        textLength: 850,
        tags: const ['Arknights'],
        minLen: 1000,
        maxLen: 0,
        maxTagLen: 0,
      ),
      isFalse,
    );

    // 5. Download path planner
    store.setValues({
      'download.r18DivideSave': true,
      'download.dateGroupingMode': 'YEAR_MONTH',
      'download.dateGroupingSource': 'CREATED',
      'download.createIllustSubfolder': true,
      'download.pageIndexFrom1': true,
      'download.padPageNumber': true,
    });
    expect(
      resolvePtiloPreviewDownloadPath(store),
      'R18/2026/11/123456_夏夜星轨/123456_夏夜星轨_p01.png',
    );
  });

  testWidgets('弹幕工坊与 Expressive 形状工坊：实时预览、调试触发与持久化', (tester) async {
    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final controller = PtiloWorkspaceController(client: client);
    final store = PtiloSettingsStore(client: client);
    addTearDown(() {
      controller.dispose();
      store.dispose();
    });

    await tester.pumpWidget(
      _wrapStage(
        store,
        () => Column(
          children: [
            PtiloDanmakuStudioStage(
              controller: controller,
              settingsStore: store,
            ),
            PtiloExpressiveShapeStage(settingsStore: store),
          ],
        ),
      ),
    );

    expect(find.byKey(const ValueKey('danmaku_studio_stage')), findsOneWidget);
    expect(find.byKey(const ValueKey('ptilo_danmaku_overlay')), findsOneWidget);

    await tester.ensureVisible(
      find.byKey(const ValueKey('danmaku_stage_emit_btn')),
    );
    await tester.tap(find.byKey(const ValueKey('danmaku_stage_emit_btn')));
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('danmaku_stage_debug_status')),
      findsOneWidget,
    );

    await tester.ensureVisible(
      find.byKey(const ValueKey('danmaku_style_card')),
    );
    await tester.tap(find.byKey(const ValueKey('danmaku_style_card')));
    await tester.pumpAndSettle();
    expect(store.stringValue('danmaku.stylePreset', ''), 'COMPACT_CARD');

    await tester.ensureVisible(
      find.byKey(const ValueKey('shape_stage_shuffle_btn')),
    );
    await tester.tap(find.byKey(const ValueKey('shape_stage_shuffle_btn')));
    await tester.pumpAndSettle();
    expect(
      store.stringValue('appearance.shapeFixedHeroPreset', ''),
      'COOKIE_9_SIDED',
    );
  });

  testWidgets('聚光灯与导航顶栏演练台：交互切换、滚动模拟与持久化', (tester) async {
    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final store = PtiloSettingsStore(client: client);
    addTearDown(store.dispose);

    await tester.pumpWidget(
      _wrapStage(
        store,
        () => Column(
          children: [
            PtiloSpotlightPreviewStage(settingsStore: store),
            PtiloNavigationChromeStage(settingsStore: store),
          ],
        ),
      ),
    );

    await tester.ensureVisible(
      find.byKey(const ValueKey('spotlight_stage_canvas')),
    );
    await tester.tap(find.byKey(const ValueKey('spotlight_stage_canvas')));
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('spotlight_stage_debug_log')),
      findsOneWidget,
    );

    final fabSwitch = find.descendant(
      of: find.byKey(const ValueKey('nav_back_to_top_fab_switch')),
      matching: find.byType(VenireSwitch),
    );
    await tester.ensureVisible(fabSwitch);
    await tester.tap(fabSwitch);
    await tester.pumpAndSettle();
    expect(store.boolValue('navigation.feedBackToTopFab', false), isTrue);

    await tester.ensureVisible(
      find.byKey(const ValueKey('nav_stage_scroll_btn')),
    );
    await tester.tap(find.byKey(const ValueKey('nav_stage_scroll_btn')));
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('nav_stage_back_to_top_fab')),
      findsOneWidget,
    );
  });

  testWidgets('搜索 V3、收藏互动、小说过滤与下载管线舞台：完整交互与持久化', (tester) async {
    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final store = PtiloSettingsStore(client: client);
    addTearDown(store.dispose);

    await tester.pumpWidget(
      _wrapStage(
        store,
        () => Column(
          children: [
            PtiloSearchV3DefaultsStage(settingsStore: store),
            PtiloBookmarkInteractionStage(settingsStore: store),
            PtiloNovelCardAndFilterStage(settingsStore: store),
            PtiloDownloadPipelineStage(settingsStore: store),
          ],
        ),
      ),
    );

    // Search V3 simulate reopen
    await tester.ensureVisible(
      find.byKey(const ValueKey('search_stage_reopen_btn')),
    );
    await tester.tap(find.byKey(const ValueKey('search_stage_reopen_btn')));
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('search_stage_reopen_result')),
      findsOneWidget,
    );

    // Bookmark interaction trace
    await tester.ensureVisible(
      find.byKey(const ValueKey('bookmark_stage_star_btn')),
    );
    await tester.tap(find.byKey(const ValueKey('bookmark_stage_star_btn')));
    await tester.pumpAndSettle();
    expect(find.byKey(const ValueKey('bookmark_stage_trace')), findsOneWidget);

    // Novel direct-to-reader tap test
    await tester.ensureVisible(
      find.byKey(const ValueKey('novel_stage_card_850')),
    );
    await tester.tap(find.byKey(const ValueKey('novel_stage_card_850')));
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('novel_stage_tap_trace')),
      findsOneWidget,
    );

    // Download pipeline simulation
    await tester.ensureVisible(
      find.byKey(const ValueKey('download_stage_simulate_btn')),
    );
    await tester.tap(find.byKey(const ValueKey('download_stage_simulate_btn')));
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('download_stage_pipeline_log')),
      findsOneWidget,
    );
  });

  test('深层运行时接线验证：AI 盾牌、收藏联动、Search V3、小说过滤、下载路径与 Dock 标签真实生效', () async {
    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final controller = PtiloWorkspaceController(client: client);
    final store = PtiloSettingsStore(client: client);
    addTearDown(() {
      controller.dispose();
      store.dispose();
    });

    await store.setValues({
      'search.searchSortType': 'DATE_ASC',
      'search.aiFilter': 'HIDE_AI',
      'search.r18Filter': 'ALL_AGES',
      'search.starIllustMinimum': 500,
      'search.searchSizeFilter': 'LARGE',
      'browsing.aiBlockStrength': 1,
      'browsing.deleteAIIllust': true,
      'browsing.aiBlockExemptFollowedAuthors': true,
      'browsing.aiTagAssistEnabled': true,
      'browsing.filterRecmdBookmarked': true,
      'bookmark.privateStar': true,
      'bookmark.allowUnbookmark': false,
      'bookmark.autoFollowAfterStar': true,
      'bookmark.autoDownloadAfterStar': true,
      'novelReader.novelFilterMinTextLength': 10000,
      'download.r18DivideSave': true,
      'download.dateGroupingMode': 'YEAR_MONTH',
      'download.createIllustSubfolder': true,
      'download.pageIndexFrom1': true,
      'download.padPageNumber': true,
      'navigation.dockLabelMode': 'ICON_ONLY',
    });

    applyHydratedSettingsToController(
      settingsStore: store,
      controller: controller,
    );

    expect(controller.searchSort, 'date_asc');
    expect(controller.searchHideAi, isTrue);
    expect(controller.searchHideR18, isTrue);
    expect(controller.searchMinBookmarks, 500);
    expect(controller.searchResolutionBucket, '1k_3k');

    PtiloArtworkItem sampleArt({
      required String id,
      required String title,
      required String artistId,
      required String artistName,
      required List<String> tags,
      bool isAi = false,
      bool isR18 = false,
      int bookmarkCount = 800,
    }) => PtiloArtworkItem(
      id: id,
      title: title,
      translatedTitle: title,
      artistId: artistId,
      artistName: artistName,
      translatedArtistName: artistName,
      artistStatus: const ArtistStatusSnapshot(
        state: ArtistRelationshipState.neutral,
      ),
      tags: tags,
      width: 1200,
      height: 1600,
      pageCount: 1,
      topColor: const Color(0xFF4F6D7A),
      bottomColor: const Color(0xFF2B3A42),
      isAi: isAi,
      isR18: isR18,
      bookmarkCount: bookmarkCount,
    );

    final aiWork = sampleArt(
      id: '999001',
      title: 'AI Sample',
      artistId: 'artist:unfollowed_ai',
      artistName: 'Bot',
      tags: const ['NovelAI'],
    );
    final followedAiWork = sampleArt(
      id: '999002',
      title: 'Followed AI',
      artistId: 'artist:ptilopsis',
      artistName: 'Ptilopsis',
      tags: const ['AI'],
      isAi: true,
    );
    expect(controller.isBlockedByAiShield(aiWork), isTrue);
    expect(controller.isBlockedByAiShield(followedAiWork), isFalse);

    final targetArt = sampleArt(
      id: '888001',
      title: 'StarredWork',
      artistId: 'artist:new_creator',
      artistName: 'Creator',
      isR18: true,
      tags: const ['original'],
      bookmarkCount: 1200,
    );
    await controller.toggleBookmark(targetArt);
    expect(controller.bookmarkedIds.contains(targetArt.id), isTrue);
    expect(controller.followedArtistIds.contains(targetArt.artistId), isTrue);
    expect(
      controller.downloadTasks.any((t) => t.workId == targetArt.numericId),
      isTrue,
    );
    final dlPath = controller.downloadTasks
        .firstWhere((t) => t.workId == targetArt.numericId)
        .outputPath;
    expect(dlPath, contains('R18/'));
    expect(dlPath, contains('888001_StarredWork/'));
    expect(dlPath, contains('_p01.png'));

    // allowUnbookmark == false protects the bookmark
    await controller.toggleBookmark(targetArt);
    expect(controller.bookmarkedIds.contains(targetArt.id), isTrue);

    // Novel length filter applied to searchResultNovels
    expect(controller.searchResultNovels, isEmpty);

    // Dock label mode mapped into real PtiloDockConfig
    final dock = PtiloDockConfig.fromSettings(store);
    expect(dock.labelDisplayMode, 'none');
  });
}
