import 'package:flutter/gestures.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/features/detail/ptilo_artist_and_tag_badges.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_illust_modes.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_bento_cards.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_presentation.dart';
import 'package:ptilo_flutter/features/detail/ptilo_side_detail_settings.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_bento_detail/venire_bento_detail.dart';
import 'package:venire_design_system/venire_design_system.dart';

const _multiPageArtwork = PtiloArtworkItem(
  id: '201',
  title: '海风多图作品',
  translatedTitle: '海风多图作品',
  artistId: 'artist:maki',
  artistName: '街子まき',
  translatedArtistName: '街子まき',
  width: 1000,
  height: 1480,
  pageCount: 3,
  bookmarkCount: 2400,
  totalViews: 9800,
  tags: ['女の子', '水着', '海边'],
  caption: '多图手势测试作品。',
  topColor: Color(0xFFAAD7D3),
  bottomColor: Color(0xFF7FAEA9),
  artistStatus: ArtistStatusSnapshot(
    state: ArtistRelationshipState.followed,
    isFollowed: true,
  ),
);

PtiloArtworkItem _fixture({
  String title = 'Artwork',
  int width = 1000,
  int height = 1480,
}) => PtiloArtworkItem(
  id: '202',
  title: title,
  translatedTitle: title,
  artistId: 'artist:maki',
  artistName: 'Maki',
  translatedArtistName: 'Maki',
  width: width,
  height: height,
  pageCount: 3,
  bookmarkCount: 10,
  totalViews: 25,
  tags: const ['test'],
  topColor: Colors.teal,
  bottomColor: Colors.green,
  artistStatus: const ArtistStatusSnapshot(
    state: ArtistRelationshipState.neutral,
  ),
);

Widget _wrapTest(Widget child, {Size size = const Size(420, 820)}) {
  return TranslationProvider(
    child: MediaQuery(
      data: MediaQueryData(size: size),
      child: MaterialApp(
        debugShowCheckedModeBanner: false,
        theme: VenireTheme.build(
          brightness: Brightness.light,
          preset: VenirePalettePreset.ptiloSage,
        ),
        home: Scaffold(body: child),
      ),
    ),
  );
}

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  group('详情页四向手势引擎单元测试（SpatialAdaptiveEngine 1:1 对齐）', () {
    test(
      '画布下拉锁定 FLIP_FOLD、底栏左滑锁定 OPEN_VIEWER、底栏右滑锁定 HORIZONTAL_X、图片横滑让位给轮播',
      () {
        expect(
          SpatialAdaptiveEngine.resolveDirectionLock(
            startRegion: ResidualRegion.imageCore,
            dx: 0,
            dy: 32,
            expandX: 0,
            expandY: 0,
            flipProgress: 0,
            startedAboveBottomPanel: true,
          ),
          SpatialAxisLock.flipFold,
        );
        expect(
          SpatialAdaptiveEngine.resolveDirectionLock(
            startRegion: ResidualRegion.imageCore,
            dx: -40,
            dy: 2,
            expandX: 0,
            expandY: 0,
            flipProgress: 0,
            startedAboveBottomPanel: true,
          ),
          SpatialAxisLock.none,
        );
        expect(
          SpatialAdaptiveEngine.resolveDirectionLock(
            startRegion: ResidualRegion.verticalResidual,
            dx: -40,
            dy: 0,
            expandX: 0,
            expandY: 0,
            flipProgress: 0,
            startedAboveBottomPanel: false,
          ),
          SpatialAxisLock.openViewer,
        );
        expect(
          SpatialAdaptiveEngine.resolveDirectionLock(
            startRegion: ResidualRegion.verticalResidual,
            dx: 40,
            dy: 0,
            expandX: 0,
            expandY: 0,
            flipProgress: 0,
            startedAboveBottomPanel: false,
          ),
          SpatialAxisLock.horizontalX,
        );
        expect(
          SpatialAdaptiveEngine.resolveDirectionLock(
            startRegion: ResidualRegion.verticalResidual,
            dx: 0,
            dy: -36,
            expandX: 0,
            expandY: 0,
            flipProgress: 0,
            startedAboveBottomPanel: false,
          ),
          SpatialAxisLock.verticalY,
        );
      },
    );
  });

  testWidgets('详情页桌面滚轮纵向展开，横向打开作者抽屉，打开后可反向关闭', (tester) async {
    const size = Size(930, 780);
    tester.view.physicalSize = size;
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final controller = PtiloWorkspaceController();
    addTearDown(controller.dispose);
    final settingsStore = PtiloSettingsStore(client: controller.client);
    addTearDown(settingsStore.dispose);
    await tester.pumpWidget(
      _wrapTest(
        PtiloIllustInspectorPane(
          artwork: _fixture(width: 2600, height: 800),
          controller: controller,
          settingsStore: settingsStore,
          presentationStyle: PtiloDetailPresentationStyle.floatingCenter,
          sidebarSide: PtiloDetailSidebarSide.right,
          sidebarPinned: false,
          isPhone: false,
          onChangeStyle: (_, _) {},
          onTogglePinned: () {},
          onClose: () {},
          onOpenArtwork: (_) {},
          onOpenArtist: () {},
          onOpenTagSearch: (_) {},
          onOpenReader: (_) {},
        ),
        size: size,
      ),
    );
    await tester.pumpAndSettle();
    final dock = find.byKey(const ValueKey('ptilo_detail_quick_strip_gesture'));
    final canvas = find.byKey(
      const ValueKey('ptilo_detail_canvas_gesture_zone'),
    );
    final drawer = find.byKey(
      const ValueKey('ptilo_detail_x_axis_artist_drawer'),
    );
    final initial = tester.getSize(canvas).height;
    Future<void> wheel(Finder target, Offset delta) async {
      await tester.sendEventToBinding(
        PointerScrollEvent(
          position: tester.getCenter(target),
          scrollDelta: delta,
          kind: PointerDeviceKind.mouse,
        ),
      );
      await tester.pumpAndSettle();
    }

    // 默认开启「图片上滚轮横向滚动」：多图画布上滚动纵向滚轮改为横向翻页，不触发详情页垂直展开；图片外（dock）仍滚动详情页
    expect(find.text('1/3'), findsOneWidget);
    await wheel(canvas, const Offset(0, 200));
    expect(tester.getSize(canvas).height, closeTo(initial, .1));
    expect(find.text('1/3'), findsNothing);

    await wheel(dock, const Offset(0, 120));
    expect(tester.getSize(canvas).height, lessThan(initial));
    await wheel(dock, const Offset(0, -120));
    expect(tester.getSize(canvas).height, closeTo(initial, .1));

    // 关闭「图片上滚轮横向滚动」后，图片上滚轮恢复纵向展开详情页
    await settingsStore.setValue(kPtiloDetailImageWheelHorizontalScrollKey, false);
    await tester.pumpAndSettle();
    await wheel(canvas, const Offset(0, 120));
    expect(tester.getSize(canvas).height, lessThan(initial));
    await wheel(canvas, const Offset(0, -120));
    expect(tester.getSize(canvas).height, closeTo(initial, .1));
    await wheel(dock, const Offset(-220, 0));
    expect(drawer, findsOneWidget);
    await wheel(dock, const Offset(220, 0));
    expect(drawer, findsNothing);
    final pointer = TestPointer(7, PointerDeviceKind.trackpad);
    final center = tester.getCenter(dock);
    await tester.sendEventToBinding(pointer.panZoomStart(center));
    await tester.sendEventToBinding(
      pointer.panZoomUpdate(
        center,
        pan: const Offset(180, 0),
        timeStamp: const Duration(milliseconds: 60),
      ),
    );
    await tester.sendEventToBinding(
      pointer.panZoomEnd(timeStamp: const Duration(milliseconds: 90)),
    );
    await tester.pumpAndSettle();
    expect(drawer, findsOneWidget);
    await tester.sendKeyEvent(LogicalKeyboardKey.escape);
    await tester.pumpAndSettle();
    expect(drawer, findsNothing);
    final restore = find.byKey(
      const ValueKey('ptilo_detail_unified_collapse_pill'),
    );
    await tester.sendKeyEvent(LogicalKeyboardKey.arrowDown);
    await tester.pumpAndSettle();
    expect(restore, findsOneWidget);
    await tester.sendKeyEvent(LogicalKeyboardKey.arrowUp);
    await tester.pumpAndSettle();
    expect(restore, findsNothing);
    expect(tester.takeException(), isNull);
  });

  testWidgets('详情页长标题优先占两行，作者另起一行；窄栏收藏按钮随其他动作换行', (tester) async {
    tester.view.physicalSize = const Size(700, 550);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final controller = PtiloWorkspaceController();
    addTearDown(controller.dispose);
    const shortTitle = 'Sea';
    const longTitle =
        'This artwork title is deliberately much longer than the available width and should keep two lines';
    Future<void> show({required double width, required String title}) =>
        tester.pumpWidget(
          _wrapTest(
            Align(
              alignment: Alignment.topLeft,
              child: SizedBox(
                width: width,
                child: PtiloDetailIdentityActionCard(
                  artwork: _fixture(title: title),
                  controller: controller,
                  isBookmarked: false,
                  isKept: false,
                  isFollowed: false,
                  onOpenArtist: () {},
                  onToggleFollow: () {},
                  onDownload: () {},
                  onToggleBookmark: () {},
                  onToggleKeep: () {},
                  onOpenReader: () {},
                  onToggleWatchLater: () {},
                ),
              ),
            ),
          ),
        );
    final heading = find.byKey(const ValueKey('ptilo_detail_artwork_title'));
    final author = find.byKey(const ValueKey('ptilo_detail_author_pill'));
    final bookmark = find.byTooltip(t.ptilo.bookmark);
    final download = find.byTooltip(t.ptilo.download_original);
    await show(width: 450, title: shortTitle);
    expect(
      tester.getRect(author).left,
      greaterThan(tester.getRect(heading).right),
    );
    expect(tester.getCenter(download).dy, tester.getCenter(bookmark).dy);
    final wideBookmarkSize = tester.getSize(bookmark);
    final shortHeadingHeight = tester.getSize(heading).height;
    await show(width: 104, title: longTitle);
    await tester.pumpAndSettle();
    expect(
      tester.getTopLeft(author).dy,
      greaterThanOrEqualTo(tester.getBottomLeft(heading).dy),
    );
    expect(tester.getSize(heading).height, greaterThan(shortHeadingHeight));
    expect(tester.widget<Text>(heading).maxLines, 2);
    expect(
      tester.getCenter(bookmark).dy,
      greaterThan(tester.getCenter(download).dy),
    );
    expect(tester.getSize(bookmark).width, lessThan(wideBookmarkSize.width));
    expect(tester.takeException(), isNull);
  });

  testWidgets('详情页紧凑评论条横向翻阅；展开后评论卡随内容长高', (tester) async {
    tester.view.physicalSize = const Size(390, 844);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final comments = List.generate(
      3,
      (i) => PtiloIllustComment(
        id: i,
        userId: i,
        userName: 'User $i',
        date: '2026-12-07',
        comment: 'Caption $i',
      ),
    );
    var opened = 0;
    Future<void> show(bool compact) => tester.pumpWidget(
      _wrapTest(
        Align(
          alignment: Alignment.topCenter,
          child: PtiloDetailCommentsBentoCard(
            comments: comments,
            compactTeaser: compact,
            onOpenAll: () => opened++,
          ),
        ),
      ),
    );
    await show(true);
    final teaser = find.byKey(const ValueKey('ptilo_detail_comment_teaser'));
    final teaserHeight = tester.getSize(teaser).height;
    await tester.drag(
      find.byKey(const ValueKey('ptilo_detail_comment_pager')),
      const Offset(-240, 0),
    );
    await tester.pumpAndSettle();
    expect(find.text('Caption 1').hitTestable(), findsOneWidget);
    await tester.tap(find.text('Caption 1'));
    expect(opened, 1);
    await show(false);
    final expanded = find.byKey(
      const ValueKey('ptilo_detail_comment_expanded'),
    );
    expect(tester.getSize(expanded).height, greaterThan(teaserHeight));
    expect(tester.takeException(), isNull);
  });

  group('详情页四向手势与多图/侧栏交互 Widget 验证', () {
    testWidgets('上滑展开详情、下拉3D翻折、底栏右滑作者侧栏、底栏左滑进阅读器、多图横滑翻页不冲突', (tester) async {
      tester.view.physicalSize = const Size(420, 820);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.resetPhysicalSize);
      final controller = PtiloWorkspaceController();
      addTearDown(controller.dispose);
      int? openedReaderPage;

      await tester.pumpWidget(
        _wrapTest(
          PtiloIllustInspectorPane(
            artwork: _multiPageArtwork,
            controller: controller,
            presentationStyle: PtiloDetailPresentationStyle.floatingCenter,
            sidebarSide: PtiloDetailSidebarSide.right,
            sidebarPinned: false,
            isPhone: true,
            onChangeStyle: (_, _) {},
            onTogglePinned: () {},
            onClose: () {},
            onOpenArtwork: (_) {},
            onOpenArtist: () {},
            onOpenTagSearch: (_) {},
            onOpenReader: (page) => openedReaderPage = page,
          ),
        ),
      );
      await tester.pumpAndSettle();

      // 1. 多图横滑翻页（图片区左滑切换至第 2 页，不触发作者侧栏）
      expect(find.text('1/3'), findsOneWidget);
      await tester.drag(
        find.byKey(const ValueKey('ptilo_detail_media_pager')),
        const Offset(-280, 0),
      );
      await tester.pumpAndSettle();
      expect(find.text('2/3'), findsOneWidget);
      expect(
        find.byKey(const ValueKey('ptilo_detail_x_axis_artist_drawer')),
        findsNothing,
      );

      // 2. 画布下拉触发 3D 翻折（FLIP_FOLD），出现底部「展开主图」胶囊并可一键复位
      await tester.drag(
        find.byKey(const ValueKey('ptilo_detail_canvas_gesture_zone')),
        const Offset(0, 140),
      );
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('ptilo_detail_unified_collapse_pill')),
        findsOneWidget,
      );
      expect(find.text('展开主图'), findsOneWidget);
      await tester.tap(
        find.byKey(const ValueKey('ptilo_detail_unified_collapse_pill')),
      );
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('ptilo_detail_unified_collapse_pill')),
        findsNothing,
      );

      // 3. 快捷条上滑展开详情（VERTICAL_Y），出现「收起」胶囊并可复位
      await tester.drag(
        find.byKey(const ValueKey('ptilo_detail_quick_strip_gesture')),
        const Offset(0, -140),
      );
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('ptilo_detail_unified_collapse_pill')),
        findsOneWidget,
      );
      await tester.tap(
        find.byKey(const ValueKey('ptilo_detail_unified_collapse_pill')),
      );
      await tester.pumpAndSettle();

      // 4. 快捷条右滑拉出 X 轴「作者·推荐」侧栏（HORIZONTAL_X），点击收起复位
      await tester.drag(
        find.byKey(const ValueKey('ptilo_detail_quick_strip_gesture')),
        const Offset(160, 0),
      );
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('ptilo_detail_x_axis_artist_drawer')),
        findsOneWidget,
      );
      await tester.tap(
        find.byKey(const ValueKey('ptilo_detail_unified_collapse_pill')),
      );
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('ptilo_detail_x_axis_artist_drawer')),
        findsNothing,
      );

      // 5. 快捷条左滑直进阅读器（OPEN_VIEWER），回调当前页索引 1
      await tester.drag(
        find.byKey(const ValueKey('ptilo_detail_quick_strip_gesture')),
        const Offset(-160, 0),
      );
      await tester.pumpAndSettle();
      expect(openedReaderPage, 1);
    });

    testWidgets('固定侧栏（46a）边缘拖拽调宽与轻点握把收起', (tester) async {
      double width = 420;
      bool collapsed = false;
      await tester.pumpWidget(
        _wrapTest(
          StatefulBuilder(
            builder: (context, setState) => PtiloDetailOverlayHost(
              placement: PtiloDetailPlacement.dockedRight,
              isPhone: false,
              sidebarWidth: width,
              onResizeSidebarDelta: (d) =>
                  setState(() => width = (width + d).clamp(280, 820)),
              onClose: () => setState(() => collapsed = true),
              background: const ColoredBox(color: Colors.grey),
              detail: const ColoredBox(color: Colors.white),
            ),
          ),
          size: const Size(1280, 820),
        ),
      );
      await tester.pumpAndSettle();

      // 向左拖动右侧栏左缘手柄 → 侧栏加宽
      await tester.drag(
        find.byKey(const ValueKey('ptilo_sidebar_resize_handle')),
        const Offset(-80, 0),
      );
      await tester.pumpAndSettle();
      expect(width, greaterThan(450));

      // 轻点握把 → 收起侧栏
      await tester.tap(
        find.byKey(const ValueKey('ptilo_sidebar_resize_handle')),
      );
      await tester.pumpAndSettle();
      expect(collapsed, isTrue);
    });

    testWidgets(
      'CMP 1:1 细节：下拉3D翻折出现顶部缩略图条且评论置顶、宽屏侧栏折叠出现右侧展开胶囊、相关推荐专注舞台支持Esc关闭',
      (tester) async {
        // 1. 移动端下拉 3D 翻折 → 顶部停靠缩略图条出现，且评论卡位于标签卡上方
        tester.view.physicalSize = const Size(420, 820);
        tester.view.devicePixelRatio = 1.0;
        addTearDown(tester.view.resetPhysicalSize);
        final controller = PtiloWorkspaceController();
        addTearDown(controller.dispose);
        final comments = [
          const PtiloIllustComment(
            id: 1,
            userId: 10,
            userName: 'Tester',
            date: '2026-12-07',
            comment: '太好看了！',
          ),
        ];
        final related = [_fixture(title: '相关作品 A'), _fixture(title: '相关作品 B')];

        await tester.pumpWidget(
          _wrapTest(
            PtiloIllustInspectorPane(
              artwork: _multiPageArtwork,
              controller: controller,
              presentationStyle: PtiloDetailPresentationStyle.floatingCenter,
              sidebarSide: PtiloDetailSidebarSide.right,
              sidebarPinned: false,
              isPhone: true,
              commentsOverride: comments,
              relatedOverride: related,
              onChangeStyle: (_, _) {},
              onTogglePinned: () {},
              onClose: () {},
              onOpenArtwork: (_) {},
              onOpenArtist: () {},
              onOpenTagSearch: (_) {},
              onOpenReader: (_) {},
            ),
          ),
        );
        await tester.pumpAndSettle();

        await tester.drag(
          find.byKey(const ValueKey('ptilo_detail_canvas_gesture_zone')),
          const Offset(0, 180),
        );
        await tester.pumpAndSettle();
        expect(
          find.byKey(const ValueKey('ptilo_detail_top_thumbnail_dock')),
          findsNothing, // 多图顶部缩略条已移除，切页内嵌到画布
        );
        final commentsTop = tester
            .getTopLeft(
              find.byKey(const ValueKey('ptilo_detail_comment_expanded')),
            )
            .dy;
        final tagsTop = tester
            .getTopLeft(
              find.byKey(const ValueKey('ptilo_detail_tags_collapse_pill')),
            )
            .dy;
        expect(commentsTop, lessThan(tagsTop));

        // 2. 桌面宽屏：折叠右侧便当栏 → 出现右侧居中「展开详情」胶囊，点击恢复；点击「放大」进入专注舞台并按 Esc 关闭
        const desktopSize = Size(1280, 820);
        tester.view.physicalSize = desktopSize;
        await tester.pumpWidget(
          _wrapTest(
            PtiloIllustInspectorPane(
              artwork: _multiPageArtwork,
              controller: controller,
              presentationStyle: PtiloDetailPresentationStyle.floatingCenter,
              sidebarSide: PtiloDetailSidebarSide.right,
              sidebarPinned: false,
              isPhone: false,
              commentsOverride: comments,
              relatedOverride: related,
              onChangeStyle: (_, _) {},
              onTogglePinned: () {},
              onClose: () {},
              onOpenArtwork: (_) {},
              onOpenArtist: () {},
              onOpenTagSearch: (_) {},
              onOpenReader: (_) {},
            ),
            size: desktopSize,
          ),
        );
        await tester.pumpAndSettle();

        await tester.tap(find.byTooltip(t.ptilo.collapse).first);
        await tester.pumpAndSettle();
        expect(
          find.byKey(const ValueKey('ptilo_detail_expand_side_pill')),
          findsOneWidget,
        );
        await tester.tap(
          find.byKey(const ValueKey('ptilo_detail_expand_side_pill')),
        );
        await tester.pumpAndSettle();
        expect(
          find.byKey(const ValueKey('ptilo_detail_expand_side_pill')),
          findsNothing,
        );

        await tester.tap(
          find.byKey(const ValueKey('ptilo_detail_related_focus_btn')),
        );
        await tester.pumpAndSettle();
        expect(
          find.byKey(const ValueKey('ptilo_detail_related_focus_stage')),
          findsOneWidget,
        );
        await tester.sendKeyEvent(LogicalKeyboardKey.escape);
        await tester.pumpAndSettle();
        expect(
          find.byKey(const ValueKey('ptilo_detail_related_focus_stage')),
          findsNothing,
        );
      },
    );
  });
}
