import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_and_workspace_views.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_live_host.dart';
import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_page.dart';
import 'package:ptilo_flutter/features/discover/ptilo_recommended_artists_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_view.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_view.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

Widget _wrap(Widget child, {Size size = const Size(1024, 820)}) {
  return TranslationProvider(
    child: MediaQuery(
      data: MediaQueryData(size: size),
      child: MaterialApp(
        theme: VenireTheme.build(brightness: Brightness.light),
        home: Scaffold(body: child),
      ),
    ),
  );
}

void main() {
  testWidgets('搜索页与本地热度榜顶栏均提供「转为悬浮气泡」按钮并可弹出对应气泡', (tester) async {
    final c = PtiloWorkspaceController();
    addTearDown(c.dispose);
    SpecialPanelKind? poppedKind;

    await tester.pumpWidget(
      _wrap(
        PtiloSearchView(
          controller: c,
          onOpenDetail: (_) {},
          onPopOutToBubble: () {
            poppedKind = SpecialPanelKind.search;
            c.openSpecialPanelBubble(SpecialPanelKind.search);
          },
          onPopOutLocalRankingToBubble: () {
            poppedKind = SpecialPanelKind.localRanking;
            c.openSpecialPanelBubble(SpecialPanelKind.localRanking);
          },
        ),
      ),
    );
    await tester.pumpAndSettle();

    // 搜索 Tab 弹出搜索气泡
    final popBtn = find.byKey(const ValueKey('special_panel_pop_out_bubble'));
    expect(popBtn, findsOneWidget);
    await tester.tap(popBtn);
    await tester.pumpAndSettle();
    expect(poppedKind, SpecialPanelKind.search);
    expect(
      c.bubbles.activeWorkspace?.specialPanelKind,
      SpecialPanelKind.search,
    );
    expect(c.bubbles.windowMode, WorkspaceWindowMode.fullscreen);

    // 切到本地热度榜 Tab 再弹出本地热度榜气泡
    final localTab = find.descendant(
      of: find.byKey(const ValueKey('ptilo_search_top_tabs')),
      matching: find.byTooltip('本地'),
    );
    await tester.tap(localTab);
    await tester.pumpAndSettle();
    expect(popBtn, findsOneWidget);
    await tester.tap(popBtn);
    await tester.pumpAndSettle();
    expect(poppedKind, SpecialPanelKind.localRanking);
    expect(
      c.bubbles.activeWorkspace?.specialPanelKind,
      SpecialPanelKind.localRanking,
    );
    expect(c.bubbles.windowMode, WorkspaceWindowMode.fullscreen);
  });

  testWidgets('插画与小说详情页挂入气泡后默认全屏', (tester) async {
    final c = PtiloWorkspaceController();
    addTearDown(c.dispose);
    final illust = PtiloWorkspaceController.catalog.firstWhere(
      (a) => a.mediaType != PtiloMediaLens.novel,
    );
    final novel = PtiloWorkspaceController.catalog.firstWhere(
      (a) => a.mediaType == PtiloMediaLens.novel,
    );

    // 1. 插画详情页
    await tester.pumpWidget(
      _wrap(
        PtiloLiveDetailHost(
          artwork: illust,
          controller: c,
          isPhone: false,
          initialPage: 0,
          background: const SizedBox.shrink(),
          onClose: () {},
          onPinToBubble: () => c.pinArtworkToBubble(illust),
          onOpenArtwork: (_, {int page = 0}) {},
          onOpenTagSearch: (_) {},
          onHandoffToRossi: (_, {int page = 0}) {},
          onHandoffNovel: ({
            required novelId,
            required title,
            required contentText,
            authorName,
            seriesId,
            seriesTitle,
          }) async {},
        ),
      ),
    );
    await tester.pumpAndSettle();

    final detailBubbleBtn = find.byKey(
      const ValueKey('ptilo_detail_pop_out_bubble_btn'),
    );
    expect(detailBubbleBtn, findsOneWidget);
    await tester.tap(detailBubbleBtn);
    await tester.pumpAndSettle();

    expect(c.bubbles.activeWorkspace?.kind, WorkspaceBubbleKind.artist);
    expect(c.bubbles.activeWorkspace?.workspaceId, illust.artistId);
    expect(c.bubbles.activeWorkspace?.activeLocalDetailId, illust.id);
    expect(c.bubbles.windowMode, WorkspaceWindowMode.fullscreen);

    // 2. 小说详情页（顶栏 + 主卡挂入阅读气泡栏按钮）
    await tester.pumpWidget(
      _wrap(
        PtiloLiveDetailHost(
          artwork: novel,
          controller: c,
          isPhone: false,
          initialPage: 0,
          background: const SizedBox.shrink(),
          onClose: () {},
          onPinToBubble: () => c.pinArtworkToBubble(novel),
          onOpenArtwork: (_, {int page = 0}) {},
          onOpenTagSearch: (_) {},
          onHandoffToRossi: (_, {int page = 0}) {},
          onHandoffNovel: ({
            required novelId,
            required title,
            required contentText,
            authorName,
            seriesId,
            seriesTitle,
          }) async {},
        ),
      ),
    );
    await tester.pumpAndSettle();

    final novelPinBtn = find.byKey(
      const ValueKey('ptilo_novel_pin_bubble_btn'),
    );
    expect(novelPinBtn, findsOneWidget);
    await tester.tap(novelPinBtn);
    await tester.pumpAndSettle();

    expect(c.bubbles.activeWorkspace?.kind, WorkspaceBubbleKind.novel);
    expect(c.bubbles.windowMode, WorkspaceWindowMode.fullscreen);
  });

  testWidgets('设置页、快速回顾与推荐画师均支持弹出气泡并在气泡宿主完整渲染', (tester) async {
    tester.view.physicalSize = const Size(1280, 820);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(() {
      tester.view.resetPhysicalSize();
      tester.view.resetDevicePixelRatio();
    });
    final c = PtiloWorkspaceController();
    addTearDown(c.dispose);
    PtiloTab? switchedMainTab;

    // 1. 设置页顶栏弹出设置气泡
    await tester.pumpWidget(
      _wrap(
        PtiloSettingsView(
          controller: c,
          sidebarExpanded: true,
          onToggleSidebarExpanded: () {},
          onPopOutToBubble: () => c.bubbles.openSpecialPanel(
            SpecialPanelKind.settings,
            initialWindowMode: WorkspaceWindowMode.floating,
          ),
        ),
        size: const Size(1280, 820),
      ),
    );
    await tester.pumpAndSettle();
    await tester.tap(
      find.byKey(const ValueKey('special_panel_pop_out_bubble')),
    );
    await tester.pumpAndSettle();
    expect(
      c.bubbles.activeWorkspace?.specialPanelKind,
      SpecialPanelKind.settings,
    );

    // 气泡宿主正确渲染设置页
    await tester.pumpWidget(
      _wrap(
        PtiloBubbleWorkspaceHost(
          controller: c,
          onOpenDetail: (_) {},
          onSelectMainTab: (tab) => switchedMainTab = tab,
        ),
        size: const Size(1280, 820),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.byKey(const ValueKey('ptilo_settings_screen')), findsOneWidget);

    // 2. 推荐画师面板弹出推荐画师气泡并在宿主渲染
    await tester.pumpWidget(
      _wrap(
        PtiloArtistRecommendationsPanel(
          controller: c,
          onOpenDetail: (_) {},
          onPopOutToBubble: () => c.bubbles.openSpecialPanel(
            SpecialPanelKind.recommendedArtists,
            initialWindowMode: WorkspaceWindowMode.floating,
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    await tester.tap(
      find.byKey(const ValueKey('special_panel_pop_out_bubble')),
    );
    await tester.pumpAndSettle();
    expect(
      c.bubbles.activeWorkspace?.specialPanelKind,
      SpecialPanelKind.recommendedArtists,
    );

    // 3. 快速回顾在气泡内点击「原地打开回顾」切回主 Tab
    c.bubbles.openSpecialPanel(
      SpecialPanelKind.quickReview,
      initialWindowMode: WorkspaceWindowMode.floating,
    );
    await tester.pumpWidget(
      _wrap(
        PtiloBubbleWorkspaceHost(
          controller: c,
          onOpenDetail: (_) {},
          onSelectMainTab: (tab) => switchedMainTab = tab,
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.byType(PtiloQuickReviewPage), findsOneWidget);
    await tester.tap(
      find.byKey(const ValueKey('quick_review_presentation_toggle')),
    );
    await tester.pumpAndSettle();
    expect(switchedMainTab, PtiloTab.quickReview);
    expect(c.bubbles.isWorkspaceFocused, isFalse);
  });

  testWidgets('移动端窄屏设置页将「转为悬浮气泡」与更多菜单合并进品牌顶栏单行展示', (tester) async {
    tester.view.physicalSize = const Size(400, 800);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(() {
      tester.view.resetPhysicalSize();
      tester.view.resetDevicePixelRatio();
    });
    final c = PtiloWorkspaceController();
    addTearDown(c.dispose);

    await tester.pumpWidget(
      _wrap(
        PtiloUiModeScope(
          mode: PtiloUiLayoutMode.mobile,
          isMobileUi: true,
          onQuickToggle: () {},
          onSelectMode: (_) {},
          child: PtiloSettingsView(
            controller: c,
            sidebarExpanded: false,
            onToggleSidebarExpanded: () {},
            showBackButton: true,
            onBack: () {},
            onPopOutToBubble: () => c.bubbles.openSpecialPanel(
              SpecialPanelKind.settings,
              initialWindowMode: WorkspaceWindowMode.floating,
            ),
          ),
        ),
        size: const Size(400, 800),
      ),
    );
    await tester.pumpAndSettle();

    final brandBar = find.byType(PtiloMobileBrandTopBar);
    final backBtn = find.byKey(const ValueKey('ptilo_top_bar_back_button'));
    final uiModeBtn = find.byKey(
      const ValueKey('ptilo_top_bar_ui_mode_toggle'),
    );
    final popBtn = find.byKey(const ValueKey('special_panel_pop_out_bubble'));
    final moreBtn = find.descendant(
      of: brandBar,
      matching: find.byTooltip(t.ptilo.more_actions),
    );

    expect(brandBar, findsOneWidget);
    expect(find.byType(PtiloUnifiedControlRow<void>), findsNothing);
    expect(
      find.descendant(of: brandBar, matching: popBtn),
      findsOneWidget,
    );
    expect(moreBtn, findsOneWidget);

    final backRect = tester.getRect(backBtn);
    final uiModeRect = tester.getRect(uiModeBtn);
    final popRect = tester.getRect(popBtn);
    final moreRect = tester.getRect(moreBtn);
    expect((backRect.center.dy - uiModeRect.center.dy).abs(), lessThanOrEqualTo(2.0));
    expect((uiModeRect.center.dy - popRect.center.dy).abs(), lessThanOrEqualTo(2.0));
    expect((popRect.center.dy - moreRect.center.dy).abs(), lessThanOrEqualTo(2.0));

    await tester.tap(popBtn);
    await tester.pumpAndSettle();
    expect(
      c.bubbles.activeWorkspace?.specialPanelKind,
      SpecialPanelKind.settings,
    );
  });
}
