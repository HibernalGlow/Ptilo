import 'package:flutter/gestures.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_and_workspace_views.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_live_host.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_live_settings_sheet.dart';
import 'package:ptilo_flutter/features/discover/ptilo_discover_view.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  testWidgets('详情页更多菜单打开实时设置：一键关弹幕、移动右上角 3 按钮至快捷条或更多菜单实时生效', (
    tester,
  ) async {
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = const Size(390, 844);
    addTearDown(tester.view.reset);

    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final controller = PtiloWorkspaceController(client: client);
    final store = PtiloSettingsStore(client: client);
    addTearDown(() {
      controller.dispose();
      store.dispose();
    });

    final art = PtiloWorkspaceController.catalog.first;

    await tester.pumpWidget(
      TranslationProvider(
        child: MaterialApp(
          theme: VenireTheme.build(
            brightness: Brightness.dark,
            preset: VenirePalettePreset.ptiloSage,
          ),
          home: Scaffold(
            body: PtiloLiveDetailHost(
              artwork: art,
              controller: controller,
              settingsStore: store,
              isPhone: true,
              initialPage: 0,
              background: const ColoredBox(color: Colors.black),
              onClose: () {},
              onPinToBubble: () {},
              onOpenArtwork: (_, {page = 0}) {},
              onOpenTagSearch: (_) {},
              onHandoffNovel:
                  ({
                    required String novelId,
                    required String title,
                    required String contentText,
                    String? authorName,
                    String? seriesId,
                    String? seriesTitle,
                  }) async {},
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    // 1. 默认状态：画布上有弹幕与右上角 3 个按钮
    expect(find.byKey(const ValueKey('ptilo_danmaku_overlay')), findsOneWidget);
    expect(
      find.byKey(const ValueKey('ptilo_detail_canvas_overlay_actions')),
      findsOneWidget,
    );
    expect(
      find.byKey(const ValueKey('ptilo_detail_quick_strip_extra_actions')),
      findsNothing,
    );

    // 2. 点击详情页更多菜单（⋮）-> 打开「详情页布局与外观设置」实时设置面板
    await tester.tap(find.byKey(const ValueKey('ptilo_detail_more_menu')));
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('detail_more_open_live_settings')),
      findsOneWidget,
    );
    await tester.tap(
      find.byKey(const ValueKey('detail_more_open_live_settings')),
    );
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('ptilo_detail_live_settings_sheet')),
      findsOneWidget,
    );

    // 3. 点「关」关闭弹幕 -> 立即持久写入且画布弹幕消失
    final offBtn = find.byKey(const ValueKey('detail_live_danmaku_toggle_false'));
    await tester.ensureVisible(offBtn);
    await tester.tap(offBtn);
    await tester.pumpAndSettle();
    expect(store.boolValue('danmaku.enabled', true), isFalse);
    expect(find.byKey(const ValueKey('ptilo_danmaku_overlay')), findsNothing);

    // 4. 将右上角 3 个按钮移至「下方快捷条」-> 画布无遮挡，按钮出现在快捷条
    final toQuickStrip = find.byKey(
      const ValueKey('detail_live_overlay_pos_QUICK_STRIP'),
    );
    await tester.ensureVisible(toQuickStrip);
    await tester.tap(toQuickStrip);
    await tester.pumpAndSettle();
    expect(
      store.stringValue('cards.detailOverlayActionsPlacement', ''),
      'QUICK_STRIP',
    );
    expect(
      find.byKey(const ValueKey('ptilo_detail_canvas_overlay_actions')),
      findsNothing,
    );
    expect(
      find.byKey(const ValueKey('ptilo_detail_quick_strip_extra_actions')),
      findsOneWidget,
    );

    // 5. 将 3 个按钮收纳至「更多菜单」-> 画布与快捷条均无按钮
    final toMoreMenu = find.byKey(
      const ValueKey('detail_live_overlay_pos_MORE_MENU'),
    );
    await tester.ensureVisible(toMoreMenu);
    await tester.tap(toMoreMenu);
    await tester.pumpAndSettle();
    expect(
      PtiloDetailOverlayConfig.fromStore(store).routeToMoreMenu,
      isTrue,
    );
    expect(
      find.byKey(const ValueKey('ptilo_detail_canvas_overlay_actions')),
      findsNothing,
    );
    expect(
      find.byKey(const ValueKey('ptilo_detail_quick_strip_extra_actions')),
      findsNothing,
    );
  });

  testWidgets('画师页气泡内打开的作品详情页与主详情页完全统一，具备实时设置与弹幕开关', (
    tester,
  ) async {
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = const Size(390, 844);
    addTearDown(tester.view.reset);

    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final controller = PtiloWorkspaceController(client: client);
    final store = PtiloSettingsStore(client: client);
    addTearDown(() {
      controller.dispose();
      store.dispose();
    });

    final art = PtiloWorkspaceController.catalog.first;
    controller.openArtistBubble(art.artistId, art.artistName);
    final wsId = controller.bubbles.activeWorkspace!.workspaceId;
    controller.openBubbleDetail(wsId, art);

    await tester.pumpWidget(
      TranslationProvider(
        child: MaterialApp(
          theme: VenireTheme.build(
            brightness: Brightness.dark,
            preset: VenirePalettePreset.ptiloSage,
          ),
          home: Scaffold(
            body: PtiloBubbleWorkspaceHost(
              controller: controller,
              settingsStore: store,
              onOpenDetail: (_) {},
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(find.byKey(const ValueKey('ptilo_danmaku_overlay')), findsOneWidget);
    await tester.tap(find.byKey(const ValueKey('ptilo_detail_more_menu')));
    await tester.pumpAndSettle();

    expect(
      find.byKey(const ValueKey('detail_more_open_live_settings')),
      findsOneWidget,
    );
    expect(
      find.byKey(const ValueKey('detail_more_toggle_danmaku')),
      findsOneWidget,
    );

    await tester.tap(find.byKey(const ValueKey('detail_more_toggle_danmaku')));
    await tester.pumpAndSettle();
    expect(store.boolValue('danmaku.enabled', true), isFalse);
    expect(find.byKey(const ValueKey('ptilo_danmaku_overlay')), findsNothing);
  });

  testWidgets('发现页当前最热小组件内直接点击作品卡片可直达详情页（无需先展开）', (
    tester,
  ) async {
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = const Size(430, 932);
    addTearDown(tester.view.reset);

    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final controller = PtiloWorkspaceController(client: client);
    final store = PtiloSettingsStore(client: client);
    addTearDown(() {
      controller.dispose();
      store.dispose();
    });

    PtiloArtworkItem? opened;

    await tester.pumpWidget(
      TranslationProvider(
        child: MaterialApp(
          theme: VenireTheme.build(
            brightness: Brightness.dark,
            preset: VenirePalettePreset.ptiloSage,
          ),
          home: Scaffold(
            body: PtiloDiscoverView(
              controller: controller,
              settingsStore: store,
              onOpenDetail: (art, {page = 0}) => opened = art,
              onOpenArtist: (_, _) {},
              onOpenTagSearch: (_) {},
              onOpenRecommend: () {},
              onOpenRanking: () {},
              onOpenSearch: () {},
              onOpenQuickReview: () {},
              onOpenSettings: () {},
              onOpenLayoutPopover: () {},
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    final hottestWidget = find.byKey(
      const ValueKey('discover_widget_${PtiloDiscoverWidgetIds.hottest}'),
    );
    expect(hottestWidget, findsOneWidget);

    final firstCard = find
        .descendant(
          of: hottestWidget,
          matching: find.byType(PtiloOverlayArtworkCard),
        )
        .first;
    expect(firstCard, findsOneWidget);
    await tester.ensureVisible(firstCard);
    await tester.pumpAndSettle();

    await tester.tap(firstCard);
    await tester.pumpAndSettle();

    expect(opened, isNotNull);
  });

  testWidgets('桌面窄屏移动端视图悬停顶部触发区浮现返回胶囊并可点击关闭，且避让左上角控制按钮', (
    tester,
  ) async {
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = const Size(390, 844);
    addTearDown(tester.view.reset);

    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final controller = PtiloWorkspaceController(client: client);
    final store = PtiloSettingsStore(client: client);
    addTearDown(() {
      controller.dispose();
      store.dispose();
    });

    await store.setValue('cards.detailOverlayActionsPlacement', 'HIDDEN');
    var closed = false;
    final art = PtiloWorkspaceController.catalog.first;

    await tester.pumpWidget(
      TranslationProvider(
        child: MaterialApp(
          theme: VenireTheme.build(
            brightness: Brightness.dark,
            preset: VenirePalettePreset.ptiloSage,
          ),
          home: Scaffold(
            body: PtiloLiveDetailHost(
              artwork: art,
              controller: controller,
              settingsStore: store,
              isPhone: true,
              initialPage: 0,
              background: const ColoredBox(color: Colors.black),
              onClose: () => closed = true,
              onPinToBubble: () {},
              onOpenArtwork: (_, {page = 0}) {},
              onOpenTagSearch: (_) {},
              onHandoffNovel:
                  ({
                    required String novelId,
                    required String title,
                    required String contentText,
                    String? authorName,
                    String? seriesId,
                    String? seriesTitle,
                  }) async {},
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    final backBtn = find.byKey(
      const ValueKey('ptilo_detail_canvas_hover_back_btn'),
    );
    expect(backBtn, findsOneWidget);

    // 悬停顶部触发带后，返回胶囊浮现并可点击关闭
    final mouse = await tester.createGesture(kind: PointerDeviceKind.mouse);
    await mouse.addPointer(location: const Offset(180, 24));
    addTearDown(mouse.removePointer);
    await tester.pumpAndSettle();

    await tester.tap(backBtn);
    await tester.pumpAndSettle();
    expect(closed, isTrue);

    // 当 3 枚画布按钮放在左上角时，悬停返回胶囊自动让位至右上角避免重叠
    await store.setValue('cards.detailOverlayActionsPlacement', 'TOP_LEFT');
    await tester.pumpAndSettle();

    final overlayActionsRect = tester.getRect(
      find.byKey(const ValueKey('ptilo_detail_canvas_overlay_actions')),
    );
    final backRect = tester.getRect(backBtn);
    expect(backRect.left, greaterThan(overlayActionsRect.right));
  });
}
