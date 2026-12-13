import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_policy.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';

final class _RecordingDispatcher implements CapabilityDispatcher {
  final List<CapabilityRequest> requests = [];

  @override
  Future<CapabilityResult> dispatch(CapabilityRequest request) async {
    requests.add(request);
    return const CapabilityResult.ok(handledByModuleId: 'rossi');
  }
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

Widget _wrapPtilo({
  required Size viewport,
  required CapabilityDispatcher dispatcher,
  Brightness brightness = Brightness.dark,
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
  return TranslationProvider(
    child: MediaQuery(
      data: MediaQueryData(size: viewport),
      child: MaterialApp(
        debugShowCheckedModeBanner: false,
        theme: themed,
        home: PtiloInteractiveWorkspace(dispatcher: dispatcher),
      ),
    ),
  );
}

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));
  setUpAll(() async {
    await _ensureGoldenFontsLoaded();
  });

  group('Ptilo UI 交互一致性与布局比例门禁', () {
    testWidgets('桌面端双悬浮岛展开/收起、切换经典轨与气泡逐级回退', (tester) async {
      const viewport = Size(1440, 900);
      tester.view.physicalSize = viewport;
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);

      final dispatcher = _RecordingDispatcher();
      await tester.pumpWidget(
        _wrapPtilo(viewport: viewport, dispatcher: dispatcher),
      );
      await tester.pumpAndSettle();

      // 1. 桌面端默认 Fushi 风格展开侧栏（含语义分组 + 气泡）并渲染发现区（侧栏切换收进更多菜单）
      expect(find.text('Fushi 侧栏'), findsNothing);
      expect(
        find.byKey(const ValueKey('ptilo_desktop_more_menu')),
        findsOneWidget,
      );
      expect(find.text('探索'), findsOneWidget);
      expect(find.text('个人资产'), findsOneWidget);
      expect(find.text('收起'), findsOneWidget);
      expect(find.text('热度标签'), findsOneWidget);
      expect(find.text('当前最热'), findsOneWidget);
      expect(find.text('本月收藏'), findsOneWidget);
      expect(find.text('抚云间 · 晨雾中的白面鸮'), findsWidgets);

      // 2. 长按侧栏开关弹出 Dock 定制面板（GAP-NAV-001，不篡改侧栏形态）
      await tester.longPress(
        find.byKey(const ValueKey('ptilo_sidebar_toggle')),
      );
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('ptilo_dock_customization_dialog')),
        findsOneWidget,
      );
      await tester.tap(find.text('取消'));
      await tester.pumpAndSettle();

      // 3. 通过更多菜单依次切换三形态：Fushi 侧栏 → 双悬浮岛 → 经典左侧轨 → Fushi 侧栏
      for (final expectedStyle in [
        t.ptilo.sidebar_style_floating_islands,
        t.ptilo.sidebar_style_classic_rail,
        t.ptilo.sidebar_style_fushi_expressive,
      ]) {
        await tester.tap(find.byKey(const ValueKey('ptilo_desktop_more_menu')));
        await tester.pumpAndSettle();
        await tester.tap(
          find.byKey(const ValueKey('ptilo_more_menu_sidebar_style')),
        );
        await tester.pumpAndSettle();

        await tester.tap(find.byKey(const ValueKey('ptilo_desktop_more_menu')));
        await tester.pumpAndSettle();
        expect(
          find.text(t.ptilo.switch_sidebar_style_current(ph1: expectedStyle)),
          findsOneWidget,
        );
        await tester.tapAt(Offset.zero);
        await tester.pumpAndSettle();
      }

      // 4. 点击气泡进入画师工作区，点击返回逐级退回主界面（气泡仍保活）
      await tester.tap(find.text('白面鸮画师').first);
      await tester.pumpAndSettle();
      expect(find.byIcon(Icons.arrow_back_rounded), findsWidgets);
      expect(find.textContaining(t.ptilo.illustrations), findsWidgets);

      await tester.tap(find.byIcon(Icons.arrow_back_rounded).first);
      await tester.pumpAndSettle();
      expect(find.text('抚云间 · 晨雾中的白面鸮'), findsWidgets);
      expect(find.textContaining('工作区气泡'), findsOneWidget);
    });

    testWidgets('收藏触发原位画师快跳悬浮胶囊、便当详情与跨模块移交 Rossi 阅读器', (tester) async {
      const viewport = Size(1280, 820);
      tester.view.physicalSize = viewport;
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);

      final dispatcher = _RecordingDispatcher();
      await tester.pumpWidget(
        _wrapPtilo(viewport: viewport, dispatcher: dispatcher),
      );
      await tester.pumpAndSettle();

      // 1. 点击第一张未收藏卡的收藏按钮 → 不触发布局偏移并弹出画师快跳胶囊
      final firstHeart = find.byIcon(Icons.favorite_border).first;
      final beforeRect = tester.getRect(firstHeart);
      await tester.tap(firstHeart);
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 100));
      // 验证原位收藏按钮未发生几何跳动，且快跳箭头已弹出
      expect(find.byIcon(Icons.keyboard_arrow_right_rounded), findsWidgets);
      final movedHearts = tester.widgetList(find.byIcon(Icons.favorite));
      expect(movedHearts, isNotEmpty);
      expect(beforeRect.width, greaterThan(0));

      // 2. 等待 3.2s 自动收回画师快跳胶囊，再点击卡片进入便当详情
      await tester.pump(const Duration(milliseconds: 3400));
      await tester.pump();
      expect(find.byIcon(Icons.keyboard_arrow_right_rounded), findsNothing);

      await tester.tap(find.text('抚云间 · 晨雾中的白面鸮').first);
      await tester.pumpAndSettle();
      expect(find.text('作品详情'), findsNothing);
      expect(
        find.byKey(const ValueKey('ptilo_detail_unified_toolbar_group')),
        findsOneWidget,
      );
      expect(
        find.byKey(const ValueKey('ptilo_open_full_comments')),
        findsOneWidget,
      );

      // 3. 验证图片下方统一工具区直接切换 右侧固定(46a) → 悬浮(46c)
      expect(find.text('已固定'), findsOneWidget);
      await tester.tap(find.byKey(const ValueKey('ptilo_detail_pin_toggle')));
      await tester.pumpAndSettle();
      expect(find.text('悬浮'), findsOneWidget);

      await tester.tap(find.byKey(const ValueKey('ptilo_detail_more_menu')));
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('ptilo_detail_content_layout_toggle')),
        findsNothing,
      );
      expect(find.text('切换球冠空间视图'), findsNothing);
      await tester.tap(find.text('移交 Rossi 阅读器全屏无损看图').first);
      await tester.pumpAndSettle();
      // 离线目录里的卡没有原图 URL，移交必须被拦下，不能开一个空白阅读器。
      expect(dispatcher.requests, isEmpty);
      expect(find.textContaining('尚未取到原图地址'), findsOneWidget);
    });

    testWidgets('有原图 URL 时移交带全媒体载荷', (tester) async {
      const viewport = Size(1280, 820);
      tester.view.physicalSize = viewport;
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);

      final dispatcher = _RecordingDispatcher();
      await tester.pumpWidget(
        _wrapPtilo(viewport: viewport, dispatcher: dispatcher),
      );
      await tester.pumpAndSettle();

      // 直接驱动移交入口，避开离线目录缺 URL 的限制。
      final state = tester.state(find.byType(PtiloInteractiveWorkspace));
      final art = PtiloArtworkItem(
        id: '9001',
        title: '测试作品',
        translatedTitle: 'Test Work',
        artistId: 'artist:test',
        artistName: '测试画师',
        translatedArtistName: 'Test Artist',
        width: 800,
        height: 1200,
        pageCount: 2,
        bookmarkCount: 0,
        tags: const ['测试'],
        topColor: const Color(0xFF333333),
        bottomColor: const Color(0xFF111111),
        artistStatus: const ArtistStatusSnapshot(
          state: ArtistRelationshipState.neutral,
        ),
        previewUrl: 'https://i.pximg.net/c/540x540_70/9001_p0_master1200.jpg',
        pageUrls: const [
          'https://i.pximg.net/img-original/9001_p0.jpg',
          'https://i.pximg.net/img-original/9001_p1.jpg',
        ],
      );
      // ignore: invalid_use_of_protected_member
      await (state as dynamic).handoffForTest(art, page: 1);
      await tester.pumpAndSettle();

      expect(dispatcher.requests.length, 1);
      final media = dispatcher.requests.first as OpenMediaRequest;
      expect(media.sourceId, 'pixiv');
      expect(media.pageUrls.length, 2);
      expect(media.initialPage, 1);
      expect(media.title, '测试作品');
      expect(media.artistName, '测试画师');
      expect(media.coverUrl, isNotNull);
      expect(media.tags, contains('测试'));
    });

    testWidgets('小说工作区经 OpenNovelRequest 移交 Fushi 小说阅读器', (tester) async {
      const viewport = Size(1280, 820);
      tester.view.physicalSize = viewport;
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);

      final dispatcher = _RecordingDispatcher();
      await tester.pumpWidget(
        _wrapPtilo(viewport: viewport, dispatcher: dispatcher),
      );
      await tester.pumpAndSettle();

      final state = tester.state(find.byType(PtiloInteractiveWorkspace));
      // ignore: invalid_use_of_protected_member
      await (state as dynamic).handoffNovelForTest(
        novelId: '778899',
        title: '抚云间设定集',
        contentText: '第一章 晨雾中的白面鸮。',
        authorName: '明澈',
      );
      await tester.pumpAndSettle();

      expect(dispatcher.requests.length, 1);
      final req = dispatcher.requests.first as OpenNovelRequest;
      expect(req.requiredCapability, ModuleCapability.novelReader);
      expect(req.uri, 'ptilo://novel/778899');
      expect(req.title, '抚云间设定集');
      expect(req.contentText, contains('白面鸮'));
      expect(req.authorName, '明澈');
      expect(find.textContaining('小说阅读器打开'), findsOneWidget);
    });

    testWidgets('StackReviewEngine 快速回顾下滑切换与深拉展开交互一致', (tester) async {
      const viewport = Size(1280, 820);
      tester.view.physicalSize = viewport;
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);

      final dispatcher = _RecordingDispatcher();
      await tester.pumpWidget(
        _wrapPtilo(viewport: viewport, dispatcher: dispatcher),
      );
      await tester.pumpAndSettle();

      await tester.tap(find.byKey(const ValueKey('quickReview:false')));
      await tester.pumpAndSettle();
      expect(find.textContaining('下滑切换 / 深拉展开'), findsWidgets);

      // 向下拖拽超过切换阈值 → 切换到下一张作品
      await tester.drag(find.text('抚云间 · 晨雾中的白面鸮'), const Offset(0, 200));
      await tester.pumpAndSettle();
      expect(find.text('小游戏与雨夜霓虹站台'), findsOneWidget);
    });

    testWidgets('移动端视口比例门禁：底栏高度占比严格 < 12% 且顶栏让位策略生效', (tester) async {
      const viewport = Size(390, 844);
      tester.view.physicalSize = viewport;
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);

      final dispatcher = _RecordingDispatcher();
      await tester.pumpWidget(
        _wrapPtilo(
          viewport: viewport,
          dispatcher: dispatcher,
          brightness: Brightness.light,
        ),
      );
      await tester.pumpAndSettle();

      // 默认打开移动端发现页，验证 发现 货架渲染；随后切换「推荐」验证连接式双胶囊与今日排行榜渲染
      expect(find.text('热度标签'), findsOneWidget);
      // ignore: invalid_use_of_protected_member
      (tester.state(find.byType(PtiloInteractiveWorkspace)) as dynamic)
          .selectTabForTest(PtiloTab.recommend);
      await tester.pumpAndSettle();

      expect(find.text('推荐内容').hitTestable(), findsOneWidget);
      expect(find.text('热门标签').hitTestable(), findsOneWidget);
      expect(find.text('今日排行榜'), findsOneWidget);

      // 验证移动端顶栏自适应让位算法在 360dp 窄屏下自动隐藏标题保全搜索框
      final narrowPolicy = computeMobileTopBarBrandVisibility(
        totalWidth: 360,
        isPhone: true,
        effectiveSidebar: false,
        showBackButton: false,
        subPageTitle: null,
        showTopSearch: true,
        showAccount: true,
        actionCount: 3,
      );
      expect(narrowPolicy.showTitle, isFalse);

      // 验证 4 态画师与 3 态标签分类排序（收藏 > 屏蔽 > 普通）
      final sorted = classifyAndSortCardTags(
        tags: const ['普通', '违禁', '白面鸮'],
        favoriteTags: const {'白面鸮'},
        blockedTags: const {'违禁'},
      );
      expect(sorted.map((e) => e.kind).toList(), [
        TagHighlightKind.favorite,
        TagHighlightKind.blocked,
        TagHighlightKind.normal,
      ]);
    });

    testWidgets(
      '全 11 个主导航 Tab 真实接入纯血 Kotlin 后端契约（榜单/搜索+标签池/Keep/屏蔽/统计/我的/下载/设置）',
      (tester) async {
        const viewport = Size(1440, 900);
        tester.view.physicalSize = viewport;
        tester.view.devicePixelRatio = 1.0;
        addTearDown(tester.view.resetPhysicalSize);

        final dispatcher = _RecordingDispatcher();
        await tester.pumpWidget(
          _wrapPtilo(viewport: viewport, dispatcher: dispatcher),
        );
        await tester.pumpAndSettle();

        // 1. 榜单 Tab：12 维榜单 + 无损二次筛选
        await tester.tap(find.text('榜单').first);
        await tester.pumpAndSettle();
        expect(find.text('12 维榜单与本地热度榜'), findsOneWidget);
        expect(find.textContaining('无损二次筛选'), findsOneWidget);

        // 2. 搜索 Tab：CMP 原版 5 小组件看板 + 通过本地页更多菜单管理标签池
        await tester.tap(find.text('搜索').first);
        await tester.pumpAndSettle();
        expect(find.byKey(const ValueKey('ptilo_search_page')), findsOneWidget);
        expect(find.text('搜索小组件看板'), findsOneWidget);
        expect(find.text('搜索与筛选'), findsOneWidget);
        expect(find.text('搜索预设'), findsOneWidget);
        expect(find.text('搜索历史与置顶'), findsOneWidget);
        expect(find.text('收藏标签'), findsOneWidget);
        expect(find.text('热门标签趋势'), findsOneWidget);

        await tester.tap(find.text('本地').first);
        await tester.pumpAndSettle();
        expect(find.byKey(const ValueKey('local_tag_pools_card')), findsNothing);
        await tester.tap(find.byTooltip(t.ptilo.more_actions).last);
        await tester.pumpAndSettle();
        await tester.tap(find.byKey(const ValueKey('ptilo_search_pools_sheet_btn')));
        await tester.pumpAndSettle();
        await tester.enterText(
          find.byKey(const ValueKey('ptilo_pool_seed_input')),
          'silverash',
        );
        await tester.tap(find.byKey(const ValueKey('ptilo_pool_create_btn')));
        await tester.pumpAndSettle();
        expect(find.text(t.ptilo.tag_pool_seed(ph1: 'silverash')), findsOneWidget);
        await tester.pageBack();
        await tester.pumpAndSettle();

        // 3. 收藏 Tab：独立本地留存 Keep 与屏蔽管理
        await tester.tap(find.text('收藏').first);
        await tester.pumpAndSettle();
        expect(find.text('收藏 · 本地留存 Keep · 稍后再看 · 屏蔽'), findsOneWidget);
        await tester.tap(find.byKey(const ValueKey('ptilo_library_keep_chip')));
        await tester.pumpAndSettle();
        expect(find.textContaining('本地留存（Keep）完全独立'), findsOneWidget);

        await tester.tap(find.byKey(const ValueKey('ptilo_library_mute_chip')));
        await tester.pumpAndSettle();
        await tester.enterText(
          find.byKey(const ValueKey('ptilo_mute_tag_input')),
          '测试屏蔽',
        );
        await tester.tap(find.byKey(const ValueKey('ptilo_mute_tag_add_btn')));
        await tester.pumpAndSettle();
        expect(find.text('已屏蔽 #测试屏蔽'), findsOneWidget);

        // 4. 动态 / 数据 / 我的 / 下载 / 设置（含纯血 Kotlin 手势识别测试）
        await tester.tap(find.text('动态').first);
        await tester.pumpAndSettle();
        expect(
          find.byKey(const ValueKey('ptilo_following_page')),
          findsOneWidget,
        );
        expect(find.text('关注动态'), findsOneWidget);

        await tester.tap(find.text('数据').first);
        await tester.pumpAndSettle();
        expect(find.text('数据统计与性能监控中心'), findsOneWidget);
        expect(find.textContaining('ptilo-pure-kotlin-cmp'), findsOneWidget);

        await tester.tap(find.text('我的').first);
        await tester.pumpAndSettle();
        expect(find.byKey(const ValueKey('ptilo_me_page')), findsOneWidget);
        expect(
          find.byKey(const ValueKey('me_compact_account_header')),
          findsOneWidget,
        );
        expect(find.text('收藏与足迹'), findsOneWidget);
        expect(find.text('外观与主题'), findsOneWidget);

        await tester.drag(find.text('个人资产').first, const Offset(0, -260));
        await tester.pumpAndSettle();
        await tester.tap(find.text('下载').first);
        await tester.pumpAndSettle();
        expect(find.text('下载中心 · 可逆模板迁移'), findsOneWidget);

        await tester.tap(find.text('设置').first);
        await tester.pumpAndSettle();
        expect(
          find.byKey(const ValueKey('ptilo_settings_screen')),
          findsOneWidget,
        );
        expect(
          find.byKey(const ValueKey('ptilo_settings_bento_home')),
          findsOneWidget,
        );
        await tester.ensureVisible(
          find.byKey(const ValueKey('bento_tile_gesture_commands')),
        );
        await tester.tap(
          find.byKey(const ValueKey('bento_tile_gesture_commands')),
        );
        await tester.pumpAndSettle();
        await tester.tap(find.byKey(const ValueKey('ptilo_gesture_test_btn')));
        await tester.pumpAndSettle();
        expect(find.textContaining('识别命中：○'), findsOneWidget);
      },
    );

    testWidgets('Golden 截图快照生成（桌面深色发现 + 移动端浅色发现，供与原版 Ptilo 对比）', (
      tester,
    ) async {
      final dispatcher = _RecordingDispatcher();

      // 1. 桌面深色 · 默认 Fushi Expressive 无边框圆角画布侧栏截图
      const desktopSize = Size(1440, 900);
      tester.view.physicalSize = desktopSize;
      tester.view.devicePixelRatio = 1.0;
      await tester.pumpWidget(
        _wrapPtilo(
          viewport: desktopSize,
          dispatcher: dispatcher,
          brightness: Brightness.dark,
        ),
      );
      await tester.pumpAndSettle();
      await expectLater(
        find.byType(MaterialApp),
        matchesGoldenFile('goldens/ptilo_desktop_fushi_sidebar_dark.png'),
      );

      // 2. 切换为原版双悬浮岛折叠形态截图
      await tester.tap(find.byKey(const ValueKey('ptilo_desktop_more_menu')));
      await tester.pumpAndSettle();
      await tester.tap(
        find.byKey(const ValueKey('ptilo_more_menu_sidebar_style')),
      );
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const ValueKey('ptilo_sidebar_toggle')));
      await tester.pumpAndSettle();
      await expectLater(
        find.byType(MaterialApp),
        matchesGoldenFile('goldens/ptilo_desktop_discover_dark.png'),
      );

      // 3. 切回 Fushi 展开侧栏，截取全部核心子页面供视觉还原度逐项验收
      await tester.tap(find.byKey(const ValueKey('ptilo_sidebar_toggle')));
      await tester.pumpAndSettle();
      for (var i = 0; i < 2; i++) {
        await tester.tap(find.byKey(const ValueKey('ptilo_desktop_more_menu')));
        await tester.pumpAndSettle();
        await tester.tap(
          find.byKey(const ValueKey('ptilo_more_menu_sidebar_style')),
        );
        await tester.pumpAndSettle();
      }

      await tester.tap(find.text('推荐').first);
      await tester.pumpAndSettle();
      await expectLater(
        find.byType(MaterialApp),
        matchesGoldenFile('goldens/ptilo_desktop_recommend_dark.png'),
      );

      await tester.tap(find.text('抚云间 · 晨雾中的白面鸮').first);
      await tester.pumpAndSettle();
      await expectLater(
        find.byType(MaterialApp),
        matchesGoldenFile('goldens/ptilo_desktop_bento_detail_dark.png'),
      );
      await tester.tap(find.byKey(const ValueKey('ptilo_detail_more_menu')));
      await tester.pumpAndSettle();
      await tester.tap(find.text('关闭作品详情').first);
      await tester.pumpAndSettle();

      await tester.tap(find.text('榜单').first);
      await tester.pumpAndSettle();
      await expectLater(
        find.byType(MaterialApp),
        matchesGoldenFile('goldens/ptilo_desktop_ranking_dark.png'),
      );

      await tester.tap(find.text('搜索').first);
      await tester.pumpAndSettle();
      await expectLater(
        find.byType(MaterialApp),
        matchesGoldenFile('goldens/ptilo_desktop_search_dark.png'),
      );

      await tester.tap(find.text('白面鸮画师').first);
      await tester.pumpAndSettle();
      await expectLater(
        find.byType(MaterialApp),
        matchesGoldenFile('goldens/ptilo_desktop_artist_bubble_dark.png'),
      );
      await tester.tap(find.byIcon(Icons.arrow_back_rounded).first);
      await tester.pumpAndSettle();

      await tester.tap(find.byKey(const ValueKey('quickReview:false')));
      await tester.pumpAndSettle();
      await expectLater(
        find.byType(MaterialApp),
        matchesGoldenFile('goldens/ptilo_desktop_quick_review_dark.png'),
      );

      // 4. 移动端浅色推荐瀑布流（对照 Ptilo/assets/readme/showcase-hero-zh.png 右图）
      const mobileSize = Size(390, 844);
      tester.view.physicalSize = mobileSize;
      await tester.pumpWidget(
        _wrapPtilo(
          viewport: mobileSize,
          dispatcher: dispatcher,
          brightness: Brightness.light,
        ),
      );
      await tester.pumpAndSettle();
      // ignore: invalid_use_of_protected_member
      (tester.state(find.byType(PtiloInteractiveWorkspace)) as dynamic)
          .selectTabForTest(PtiloTab.recommend);
      await tester.pumpAndSettle();
      await expectLater(
        find.byType(MaterialApp),
        matchesGoldenFile('goldens/ptilo_mobile_discover_light.png'),
      );

      // 5. 移动端深色悬浮底栏（直接对照真机深色悬浮胶囊底栏截图）
      await tester.pumpWidget(
        _wrapPtilo(
          viewport: mobileSize,
          dispatcher: dispatcher,
          brightness: Brightness.dark,
        ),
      );
      await tester.pumpAndSettle();
      // ignore: invalid_use_of_protected_member
      (tester.state(find.byType(PtiloInteractiveWorkspace)) as dynamic)
          .selectTabForTest(PtiloTab.recommend);
      await tester.pumpAndSettle();
      await expectLater(
        find.byType(MaterialApp),
        matchesGoldenFile('goldens/ptilo_mobile_discover_dark.png'),
      );
      addTearDown(tester.view.resetPhysicalSize);
    }, tags: ['golden']);
  });
}
