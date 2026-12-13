import 'package:flutter/gestures.dart';
import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_and_workspace_views.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_live_host.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_presentation.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_toolbar_config.dart';
import 'package:ptilo_flutter/features/discover/ptilo_discover_view.dart';
import 'package:ptilo_flutter/features/discover/ptilo_feed_cards.dart';
import 'package:ptilo_flutter/features/settings/ptilo_media_preferences.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_media_player/venire_media_player.dart';

Future<void> _pumpSettings(WidgetTester tester) async {
  // The settings preview can animate continuously.
  await tester.pump();
  await tester.pump(const Duration(milliseconds: 600));
  await tester.pump();
}

Widget _buildHostApp({
  required PtiloArtworkItem artwork,
  required PtiloWorkspaceController controller,
  required PtiloSettingsStore store,
  required bool isPhone,
  String detailContextId = PtiloDetailContextIds.recommend,
  VoidCallback? onClose,
  VoidCallback? onPinToBubble,
}) {
  return TranslationProvider(
    child: MaterialApp(
      localizationsDelegates: GlobalMaterialLocalizations.delegates,
      supportedLocales: const [Locale('zh', 'CN'), Locale('en', 'US')],
      theme: VenireTheme.build(
        brightness: Brightness.dark,
        preset: VenirePalettePreset.ptiloSage,
      ),
      home: Scaffold(
        body: PtiloLiveDetailHost(
          artwork: artwork,
          controller: controller,
          settingsStore: store,
          detailContextId: detailContextId,
          isPhone: isPhone,
          initialPage: 0,
          background: const ColoredBox(color: Colors.black),
          onClose: onClose ?? () {},
          onPinToBubble: onPinToBubble ?? () {},
          onOpenArtwork: (_, {page = 0}) {},
          onOpenTagSearch: (_) {},
          onHandoffNovel: ({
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
  );
}

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  testWidgets('详情页侧栏/居中与固定状态持久化，且无作品详情悬停顶栏', (tester) async {
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = const Size(1280, 840);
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
      _buildHostApp(
        artwork: art,
        controller: controller,
        store: store,
        isPhone: false,
        detailContextId: PtiloDetailContextIds.recommend,
      ),
    );
    await tester.pumpAndSettle();

    // 1. 已移除「作品详情」悬停顶栏与画布顶部叠层按钮；
    //    原第一行「作者·推荐 / 阅读 / 更多」胶囊独立保留，仅窗口控制（固定/气泡/展开方式）在独立按钮组中
    expect(
      find.byKey(const ValueKey('ptilo_detail_pane_header_hover_overlay')),
      findsNothing,
    );
    expect(find.text('作品详情'), findsNothing);
    final windowToolbar = find.byKey(
      const ValueKey('ptilo_detail_unified_toolbar_group'),
    );
    expect(windowToolbar, findsOneWidget);
    expect(
      find.byKey(const ValueKey('ptilo_detail_expand_toggle_segment')),
      findsOneWidget,
    );
    expect(
      find.descendant(
        of: windowToolbar,
        matching: find.byKey(
          const ValueKey('ptilo_detail_expand_toggle_segment'),
        ),
      ),
      findsNothing,
    );

    // 2. 在统一工具区点击「已固定」切换为「悬浮」，应立即持久化到 settingsStore
    final pinBtn = find.byKey(const ValueKey('ptilo_detail_pin_toggle'));
    expect(pinBtn, findsOneWidget);
    expect(find.text('已固定'), findsOneWidget);
    await tester.tap(pinBtn);
    await tester.pumpAndSettle();
    expect(find.text('悬浮'), findsOneWidget);
    expect(
      loadPtiloDetailCustomization(store)
          .resolveForContext(PtiloDetailContextIds.recommend)
          .sidebarPinned,
      isFalse,
    );

    // 3. 销毁并重建详情宿主，验证固定状态与展开方式均持久化恢复
    await tester.pumpWidget(const SizedBox.shrink());
    await tester.pumpAndSettle();
    await tester.pumpWidget(
      _buildHostApp(
        artwork: art,
        controller: controller,
        store: store,
        isPhone: false,
        detailContextId: PtiloDetailContextIds.recommend,
      ),
    );
    await tester.pumpAndSettle();
    expect(find.text('悬浮'), findsOneWidget);
  });

  testWidgets('artwork tabs reorder and restore within the current context', (
    tester,
  ) async {
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = const Size(1280, 860);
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
      _buildHostApp(
        artwork: art,
        controller: controller,
        store: store,
        isPhone: false,
        detailContextId: PtiloDetailContextIds.quickReview,
      ),
    );
    await tester.pumpAndSettle();

    await tester.tap(find.byKey(const ValueKey('ptilo_detail_more_menu')));
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('detail_more_open_live_settings')),
      findsOneWidget,
    );
    await tester.tap(
      find.byKey(const ValueKey('detail_more_open_live_settings')),
    );
    await _pumpSettings(tester);
    expect(
      find.byKey(const ValueKey('ptilo_detail_live_settings_sheet')),
      findsOneWidget,
    );

    final settingsScroll = find
        .descendant(
          of: find.byKey(const ValueKey('ptilo_detail_live_settings_sheet')),
          matching: find.byType(Scrollable),
        )
        .first;
    Future<void> tapSetting(String key, {double delta = 300}) async {
      final option = find.byKey(ValueKey(key));
      await tester.scrollUntilVisible(
        option,
        delta,
        scrollable: settingsScroll,
      );
      await _pumpSettings(tester);
      await tester.tap(option);
      await _pumpSettings(tester);
    }

    final tabRow = find.byKey(const ValueKey('detail_module_order_item_tabs'));
    expect(tabRow, findsNothing);
    await tapSetting('detail_tabs_mode_module');
    expect(tabRow, findsOneWidget);
    await tapSetting('detail_module_move_down_tabs');
    await tapSetting('detail_tabs_mode_belowImage', delta: -300);
    expect(tabRow, findsNothing);
    await tapSetting('detail_tabs_mode_module');
    final tabConfig = loadPtiloDetailCustomization(store);
    expect(tabConfig.defaultConfig.tabsMode, PtiloDetailTabsMode.inline);
    final review = tabConfig.resolveForContext(
      PtiloDetailContextIds.quickReview,
    );
    expect(review.tabsMode, PtiloDetailTabsMode.module);
    expect(review.normalizedModuleOrder()[1], PtiloDetailModuleIds.tabs);

    await tapSetting('detail_tabs_style_${PtiloDetailTabsStyle.coverOnly}');
    final styled = loadPtiloDetailCustomization(store)
        .resolveForContext(PtiloDetailContextIds.quickReview);
    expect(styled.tabsStyle, PtiloDetailTabsStyle.coverOnly);

    final widthSlider = tester.widget<VenireSlider>(
      find.byKey(const ValueKey('detail_tabs_max_width')),
    );
    widthSlider.onChanged!(220);
    await _pumpSettings(tester);
    expect(
      loadPtiloDetailCustomization(store)
          .resolveForContext(PtiloDetailContextIds.quickReview)
          .tabsMaxWidth,
      220,
    );
  });

  testWidgets('自定义详情页与工具区：全局默认与按上下文独立覆盖、按钮显隐与一键关弹幕实时生效', (tester) async {
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = const Size(1280, 860);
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
      _buildHostApp(
        artwork: art,
        controller: controller,
        store: store,
        isPhone: false,
        detailContextId: PtiloDetailContextIds.quickReview,
      ),
    );
    await tester.pumpAndSettle();

    // 1. 默认画布有弹幕且工具区有转为悬浮气泡按钮
    expect(find.byKey(const ValueKey('ptilo_danmaku_overlay')), findsOneWidget);
    expect(
      find.byKey(const ValueKey('ptilo_detail_pop_out_bubble_btn')),
      findsOneWidget,
    );

    // 2. 通过更多菜单打开自定义详情页与工具区面板（自动定位到「快速回顾」上下文）
    await tester.tap(find.byKey(const ValueKey('ptilo_detail_more_menu')));
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('detail_more_open_live_settings')),
      findsOneWidget,
    );
    await tester.tap(
      find.byKey(const ValueKey('detail_more_open_live_settings')),
    );
    await _pumpSettings(tester);
    expect(
      find.byKey(const ValueKey('ptilo_detail_live_settings_sheet')),
      findsOneWidget,
    );

    final settingsScroll = find
        .descendant(
          of: find.byKey(const ValueKey('ptilo_detail_live_settings_sheet')),
          matching: find.byType(Scrollable),
        )
        .first;

    // 3. 在「快速回顾」上下文中切换为「悬浮居中」→ 仅覆盖 quickReview，不影响全局默认和推荐页
    final centerChoice = find.byKey(
      const ValueKey(
        'detail_live_layout_choice__DetailLayoutChoice.floatingCenter',
      ),
    );
    await tester.scrollUntilVisible(
      centerChoice,
      300,
      scrollable: settingsScroll,
    );
    await _pumpSettings(tester);
    await Scrollable.ensureVisible(
      tester.element(centerChoice),
      alignment: 0.5,
    );
    await _pumpSettings(tester);
    await tester.tap(centerChoice);
    await _pumpSettings(tester);

    final saved = loadPtiloDetailCustomization(store);
    expect(saved.hasOverride(PtiloDetailContextIds.quickReview), isTrue);
    expect(
      saved
          .resolveForContext(PtiloDetailContextIds.quickReview)
          .presentationStyle,
      PtiloDetailPresentationStyle.floatingCenter,
    );
    expect(
      saved
          .resolveForContext(PtiloDetailContextIds.recommend)
          .presentationStyle,
      PtiloDetailPresentationStyle.sidePanel,
    );
    expect(
      saved.defaultConfig.presentationStyle,
      PtiloDetailPresentationStyle.sidePanel,
    );

    // 4. 在快速回顾上下文中切换到列表视图并将「悬浮气泡」按钮设为「隐藏」→ 仅在快速回顾中隐藏
    final listModeBtn = find.byKey(
      const ValueKey('venire_rule_editor_mode_list'),
    );
    await tester.scrollUntilVisible(
      listModeBtn,
      300,
      scrollable: settingsScroll,
    );
    await tester.tap(listModeBtn);
    await _pumpSettings(tester);

    final bubbleRule = find.byKey(const ValueKey('detail_toolbar_rule_bubble'));
    await tester.scrollUntilVisible(
      bubbleRule,
      300,
      scrollable: settingsScroll,
    );
    await tester.tap(
      find.descendant(of: bubbleRule, matching: find.text('隐藏')),
    );
    await _pumpSettings(tester);

    final bubblePlacement = loadPtiloDetailCustomization(store)
        .resolveForContext(PtiloDetailContextIds.quickReview)
        .normalizedToolbarRules()
        .firstWhere((r) => r.id == PtiloDetailToolbarActionIds.bubble)
        .placement;
    expect(bubblePlacement, PtiloHeaderItemPlacement.hidden);

    // 5. 关闭画布弹幕 → 持久化并立即生效
    final offBtn = find.byKey(
      const ValueKey('detail_live_danmaku_toggle_false'),
    );
    await tester.scrollUntilVisible(offBtn, 300, scrollable: settingsScroll);
    await tester.tap(offBtn);
    await _pumpSettings(tester);
    expect(store.boolValue('danmaku.enabled', true), isFalse);
    expect(find.byKey(const ValueKey('ptilo_danmaku_overlay')), findsNothing);

    // 6. 点击「恢复跟随默认」→ 清除快速回顾独立覆盖，恢复继承全局默认
    final clearOverrideBtn = find.byKey(
      const ValueKey('detail_scope_clear_override_btn'),
    );
    await tester.scrollUntilVisible(
      clearOverrideBtn,
      -300,
      scrollable: settingsScroll,
    );
    await tester.tap(clearOverrideBtn);
    await _pumpSettings(tester);
    expect(
      loadPtiloDetailCustomization(store)
          .hasOverride(PtiloDetailContextIds.quickReview),
      isFalse,
    );
  });

  testWidgets('居中模式下悬停返回按钮统一固定在左上角（窄屏堆叠与超宽三栏翼式均在左上角）', (tester) async {
    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final controller = PtiloWorkspaceController(client: client);
    final store = PtiloSettingsStore(client: client);
    addTearDown(() {
      controller.dispose();
      store.dispose();
    });

    await savePtiloDetailCustomization(
      store,
      PtiloDetailCustomization(
        defaultConfig: PtiloDetailZoneConfig.globalDefault.copyWith(
          presentationStyle: PtiloDetailPresentationStyle.floatingCenter,
        ),
      ),
    );
    final art = PtiloWorkspaceController.catalog.first;

    // 场景 A：宽屏居中（三栏翼式布局，左侧有翼板，悬停返回按钮仍必须在整体左上角而非中间画布列）
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = const Size(1440, 900);
    addTearDown(tester.view.reset);

    var closed = false;
    await tester.pumpWidget(
      _buildHostApp(
        artwork: art,
        controller: controller,
        store: store,
        isPhone: false,
        onClose: () => closed = true,
      ),
    );
    await tester.pumpAndSettle();

    final overlayFinder = find.byKey(
      const ValueKey('ptilo_detail_centered_hover_back_overlay'),
    );
    final backBtn = find.byKey(
      const ValueKey('ptilo_detail_canvas_hover_back_btn'),
    );
    expect(overlayFinder, findsOneWidget);
    expect(backBtn, findsOneWidget);

    final overlayRect = tester.getRect(overlayFinder);
    final mouse = await tester.createGesture(kind: PointerDeviceKind.mouse);
    await mouse.addPointer(
      location: Offset(overlayRect.left + 24, overlayRect.top + 24),
    );
    addTearDown(mouse.removePointer);
    await tester.pumpAndSettle();

    final wideBackRect = tester.getRect(backBtn);
    expect(wideBackRect.left - overlayRect.left, lessThan(40));
    expect(wideBackRect.top - overlayRect.top, lessThan(40));

    await tester.tap(backBtn);
    await tester.pumpAndSettle();
    expect(closed, isTrue);

    // 场景 B：窄屏居中（堆叠布局，悬停返回按钮同样在左上角）
    tester.view.physicalSize = const Size(390, 844);
    await tester.pumpWidget(
      _buildHostApp(
        artwork: art,
        controller: controller,
        store: store,
        isPhone: true,
      ),
    );
    await tester.pumpAndSettle();

    final narrowOverlayRect = tester.getRect(overlayFinder);
    final narrowBackRect = tester.getRect(backBtn);
    expect(narrowBackRect.left - narrowOverlayRect.left, lessThan(40));
    expect(narrowBackRect.top - narrowOverlayRect.top, lessThan(40));
  });

  testWidgets('画师页气泡内打开的作品详情页与主详情页完全统一，具备自定义入口与弹幕开关', (tester) async {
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

  testWidgets('发现页当前最热小组件内直接点击作品卡片可直达详情页（无需先展开）', (tester) async {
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
              onOpenLayoutPopover: (_) {},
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
    await Scrollable.ensureVisible(
      tester.element(hottestWidget),
      alignment: 0.5,
    );
    await tester.pumpAndSettle();

    final firstCard = find
        .descendant(
          of: hottestWidget,
          matching: find.byType(PtiloOverlayArtworkCard),
        )
        .first;
    expect(firstCard, findsOneWidget);
    await tester.tap(firstCard);
    await tester.pumpAndSettle();

    expect(opened, isNotNull);
  });

  testWidgets('小说详情页移除传统悬浮顶栏并统一接入融合单行工具条、三段式更多菜单与自定义面板', (tester) async {
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = const Size(1280, 840);
    addTearDown(tester.view.reset);

    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final controller = PtiloWorkspaceController(client: client);
    final store = PtiloSettingsStore(client: client);
    addTearDown(() {
      controller.dispose();
      store.dispose();
    });

    final novel = PtiloWorkspaceController.catalog.firstWhere(
      (a) => a.mediaType == PtiloMediaLens.novel,
    );

    await tester.pumpWidget(
      _buildHostApp(
        artwork: novel,
        controller: controller,
        store: store,
        isPhone: false,
        detailContextId: PtiloDetailContextIds.recommend,
      ),
    );
    await tester.pumpAndSettle();

    // 1. 已移除传统「小说详情」悬浮顶栏
    expect(
      find.byKey(const ValueKey('ptilo_detail_pane_header_hover_overlay')),
      findsNothing,
    );
    expect(find.text('小说详情'), findsNothing);

    // 2. 融合单行工具条与固定切换生效并持久化
    expect(
      find.byKey(const ValueKey('ptilo_detail_unified_toolbar_group')),
      findsOneWidget,
    );
    final pinBtn = find.byKey(const ValueKey('ptilo_detail_pin_toggle'));
    expect(pinBtn, findsOneWidget);
    await tester.tap(pinBtn);
    await tester.pumpAndSettle();
    expect(find.text('悬浮'), findsOneWidget);
    expect(
      loadPtiloDetailCustomization(store)
          .resolveForContext(PtiloDetailContextIds.recommend)
          .sidebarPinned,
      isFalse,
    );

    // 3. 通过「⋮ 更多」菜单可打开自定义详情页与工具区面板
    await tester.tap(find.byKey(const ValueKey('ptilo_detail_more_menu')));
    await tester.pumpAndSettle();
    expect(
      find.byKey(const ValueKey('detail_more_open_live_settings')),
      findsOneWidget,
    );
    await tester.tap(
      find.byKey(const ValueKey('detail_more_open_live_settings')),
    );
    await _pumpSettings(tester);
    expect(
      find.byKey(const ValueKey('ptilo_detail_live_settings_sheet')),
      findsOneWidget,
    );
  });

  testWidgets('详情页设置可切换 Rossi / Fushi / WebView 播放器内核并持久化', (tester) async {
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = const Size(1280, 840);
    addTearDown(tester.view.reset);

    final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
    final controller = PtiloWorkspaceController(client: client);
    final store = PtiloSettingsStore(client: client);
    addTearDown(() {
      controller.dispose();
      store.dispose();
    });
    expect(PtiloMediaPreferences(store).backend, MediaPlayerBackendKind.rossi);

    await tester.pumpWidget(
      _buildHostApp(
        artwork: PtiloWorkspaceController.catalog.first,
        controller: controller,
        store: store,
        isPhone: false,
        detailContextId: PtiloDetailContextIds.quickReview,
      ),
    );
    await tester.pumpAndSettle();

    await tester.tap(find.byKey(const ValueKey('ptilo_detail_more_menu')));
    await tester.pumpAndSettle();
    await tester.tap(
      find.byKey(const ValueKey('detail_more_open_live_settings')),
    );
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 600));

    final webViewPill = find.byKey(
      ValueKey('detail_live_player_backend_${MediaPlayerBackendKind.webview}'),
    );
    await tester.scrollUntilVisible(
      webViewPill,
      300,
      scrollable: find
          .descendant(
            of: find.byKey(const ValueKey('ptilo_detail_live_settings_sheet')),
            matching: find.byType(Scrollable),
          )
          .first,
    );
    await tester.tap(webViewPill);
    await _pumpSettings(tester);
    expect(
      store.stringValue(PtiloMediaPreferences.backendKey, ''),
      MediaPlayerBackendKind.webview.name,
    );
    expect(
      PtiloMediaPreferences(store).backend,
      MediaPlayerBackendKind.webview,
    );

    final fushiPill = find.byKey(
      ValueKey('detail_live_player_backend_${MediaPlayerBackendKind.fushi}'),
    );
    await tester.ensureVisible(fushiPill);
    await tester.tap(fushiPill);
    await _pumpSettings(tester);
    expect(
      store.stringValue(PtiloMediaPreferences.backendKey, ''),
      MediaPlayerBackendKind.fushi.name,
    );
  });
}
