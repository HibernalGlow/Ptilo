import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_utility_views.dart';
import 'package:ptilo_flutter/features/discover/ptilo_discover_view.dart';
import 'package:ptilo_flutter/features/discover/ptilo_ranking_and_search_views.dart';
import 'package:ptilo_flutter/features/discover/ptilo_site_home.dart';
import 'package:ptilo_flutter/features/library/ptilo_library_and_following_views.dart';
import 'package:ptilo_flutter/features/library/ptilo_pawchive_creators_view.dart';
import 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_page.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_view.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/shell/ptilo_site_archetype.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_customizer.dart';
import 'package:ptilo_flutter/workspace/ptilo_site_protocol.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

const _discover = PtiloTopBarPageIds.discover;
const _following = PtiloTopBarPageIds.following;
const _bubbleKey = 'navigation.mobileBubblePlacement';
final _customization = PtiloTopBarCustomization.empty
    .withPageOverride(
      _following,
      PtiloTopBarZoneConfig.globalDefault.copyWith(mergeHeaderRows: false),
    )
    .withPageOverride(
      _discover,
      PtiloTopBarZoneConfig.globalDefault.copyWith(showSearchBox: true),
    );

void main() {
  test(
    'PtiloTopBarPageIds.all covers all 17 pages and archetype home mapping',
    () {
      expect(PtiloTopBarPageIds.all, hasLength(17));
      expect(
        PtiloTopBarPageIds.siteHomeForArchetype(
          PtiloSiteArchetype.creatorArchive,
        ),
        PtiloTopBarPageIds.archiveHome,
      );
      expect(
        PtiloTopBarPageIds.siteHomeForArchetype(PtiloSiteArchetype.booru),
        PtiloTopBarPageIds.booruHome,
      );
      expect(
        PtiloTopBarPageIds.siteHomeForArchetype(PtiloSiteArchetype.pixiv),
        PtiloTopBarPageIds.recommend,
      );
      const newPages = [
        PtiloTopBarPageIds.search,
        PtiloTopBarPageIds.archiveHome,
        PtiloTopBarPageIds.archiveFollowing,
        PtiloTopBarPageIds.booruHome,
        PtiloTopBarPageIds.quickReview,
        PtiloTopBarPageIds.ranking,
        PtiloTopBarPageIds.library,
        PtiloTopBarPageIds.stats,
        PtiloTopBarPageIds.downloads,
        PtiloTopBarPageIds.settings,
      ];
      var customization = PtiloTopBarCustomization.empty;
      for (final pageId in PtiloTopBarPageIds.all) {
        expect(PtiloTopBarPageIds.labelOf(pageId), isNot(pageId));
      }
      for (final pageId in newPages) {
        customization = customization.withPageOverride(
          pageId,
          PtiloTopBarZoneConfig.globalDefault.copyWith(
            showSearchBox: true,
            tabDisplayMode: PtiloTopBarTabMode.selectedOnly,
          ),
        );
      }
      final roundTrip = PtiloTopBarCustomization.fromJson(
        customization.toJson(),
      );
      for (final pageId in newPages) {
        expect(roundTrip.hasOverride(pageId), isTrue);
        final resolved = roundTrip.resolveForPage(pageId);
        expect(resolved.showSearchBox, isTrue);
        expect(resolved.tabDisplayMode, PtiloTopBarTabMode.selectedOnly);
      }
      expect(roundTrip.hasOverride(_discover), isFalse);
      expect(roundTrip.resolveForPage(_discover).showSearchBox, isFalse);
    },
  );

  testWidgets(
    'newly wired pages apply per-page top-bar overrides on phone viewport',
    (tester) async {
      tester.view.devicePixelRatio = 1;
      tester.view.physicalSize = const Size(400, 890);
      addTearDown(tester.view.resetDevicePixelRatio);
      addTearDown(tester.view.resetPhysicalSize);

      final rust = _SettingsTransport();
      final client = PtiloCoreClient(
        transport: PtiloBackendRouter(
          rustTransport: rust,
          kotlinTransport: _SettingsTransport(),
          config: PtiloBackendRoutingConfig.singleRustFirst,
        ),
      );
      final controller = PtiloWorkspaceController(
        client: client,
        dispatcher: _NoopDispatcher(),
      );
      addTearDown(controller.dispose);
      final store = PtiloSettingsStore(client: client);
      addTearDown(store.dispose);
      await store.hydrate();

      const customPages = [
        PtiloTopBarPageIds.ranking,
        PtiloTopBarPageIds.search,
        PtiloTopBarPageIds.archiveHome,
        PtiloTopBarPageIds.archiveFollowing,
        PtiloTopBarPageIds.booruHome,
        PtiloTopBarPageIds.library,
        PtiloTopBarPageIds.quickReview,
        PtiloTopBarPageIds.stats,
        PtiloTopBarPageIds.downloads,
        PtiloTopBarPageIds.settings,
      ];
      var customization = PtiloTopBarCustomization.empty;
      for (final pageId in customPages) {
        customization = customization.withPageOverride(
          pageId,
          PtiloTopBarZoneConfig.globalDefault.copyWith(
            showSearchBox: true,
            tabDisplayMode: PtiloTopBarTabMode.expanded,
          ),
        );
      }
      await savePtiloTopBarCustomization(store, customization);

      final pages = <Widget>[
        PtiloRankingView(
          controller: controller,
          settingsStore: store,
          onOpenDetail: (_) {},
          onOpenArtist: (_, _) {},
          onSync: () {},
          onOpenSettings: () {},
        ),
        PtiloSearchView(
          controller: controller,
          settingsStore: store,
          onOpenDetail: (_) {},
          onSync: () {},
          onOpenSettings: () {},
        ),
        PtiloSiteHome(
          controller: controller,
          settingsStore: store,
          workspaceId: 'pawchive',
          sourceId: 'pawchive',
          feeds: const [PtiloHomeFeed.latest, PtiloHomeFeed.day],
          active: false,
          onOpenDetail: (_, {page = 0}) {},
        ),
        PtiloSiteHome(
          controller: controller,
          settingsStore: store,
          workspaceId: 'kemono',
          sourceId: 'kemono',
          feeds: const [PtiloHomeFeed.latest, PtiloHomeFeed.day],
          active: false,
          onOpenDetail: (_, {page = 0}) {},
        ),
        PtiloSiteHome(
          controller: controller,
          settingsStore: store,
          workspaceId: 'danbooru',
          sourceId: 'danbooru',
          feeds: const [PtiloHomeFeed.latest, PtiloHomeFeed.day],
          active: false,
          onOpenDetail: (_, {page = 0}) {},
        ),
        PtiloSiteHome(
          controller: controller,
          settingsStore: store,
          workspaceId: 'yandere',
          sourceId: 'yandere',
          feeds: const [PtiloHomeFeed.latest, PtiloHomeFeed.day],
          active: false,
          onOpenDetail: (_, {page = 0}) {},
        ),
        PtiloPawchiveCreatorsView(
          followedArtistIds: const [],
          onOpenArtist: (_, _) {},
          title: '关注创作者',
          emptyLabel: '暂无关注',
          settingsStore: store,
        ),
        PtiloLibraryView(
          controller: controller,
          settingsStore: store,
          onOpenDetail: (_) {},
          onSync: () {},
          onOpenSettings: () {},
        ),
        PtiloQuickReviewPage(
          artworks: const [],
          controller: controller.quickReview,
          currentIndex: 0,
          onAdvanceIndex: (_) {},
          topBarSettingsStore: store,
          workspaceController: controller,
          onSync: () {},
          onOpenSettings: () {},
        ),
        PtiloStatsView(
          controller: controller,
          settingsStore: store,
          onSync: () {},
          onOpenSettings: () {},
        ),
        PtiloDownloadsView(
          controller: controller,
          settingsStore: store,
          onSync: () {},
          onOpenSettings: () {},
        ),
        PtiloSettingsView(
          controller: controller,
          settingsStore: store,
          sidebarExpanded: false,
          onToggleSidebarExpanded: () {},
        ),
      ];

      for (final page in pages) {
        await tester.pumpWidget(
          TranslationProvider(
            child: MaterialApp(home: Scaffold(body: page)),
          ),
        );
        await tester.pump();
        final bar = find.byType(PtiloMobileBrandTopBar);
        expect(bar, findsOneWidget);
        expect(
          tester.widget<PtiloMobileBrandTopBar>(bar).config.showSearchBox,
          isTrue,
        );
        if (page is PtiloQuickReviewPage) {
          expect(
            find.byKey(const ValueKey('quick_review_undo')).hitTestable(),
            findsOneWidget,
          );
        }
      }
      // Drain the refresh physics callbacks scheduled during layout.
      await tester.pumpWidget(const SizedBox.shrink());
      await tester.pump(Duration.zero);
    },
  );
  testWidgets('Discover restores its saved header on returning and reopening', (
    tester,
  ) async {
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = const Size(400, 890);
    addTearDown(tester.view.resetDevicePixelRatio);
    addTearDown(tester.view.resetPhysicalSize);
    final rust = _SettingsTransport();
    final room = _SettingsTransport();
    final client = PtiloCoreClient(
      transport: PtiloBackendRouter(
        rustTransport: rust,
        kotlinTransport: room,
        config: PtiloBackendRoutingConfig.singleRustFirst,
      ),
    );
    final controller = PtiloWorkspaceController(
      client: client,
      dispatcher: _NoopDispatcher(),
    );
    addTearDown(controller.dispose);
    PtiloSettingsStore makeStore() {
      final store = PtiloSettingsStore(client: client);
      addTearDown(store.dispose);
      return store;
    }

    Widget app(PtiloSettingsStore? store) => TranslationProvider(
      child: MaterialApp(
        home: Scaffold(
          body: store == null
              ? const SizedBox.shrink()
              : PtiloDiscoverView(
                  controller: controller,
                  settingsStore: store,
                  onOpenDetail: (_, {page = 0}) {},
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
    );
    final store = makeStore();
    await store.hydrate();
    await tester.pumpWidget(app(store));
    await tester.pumpAndSettle();

    final brandBar = find.byType(PtiloMobileBrandTopBar);
    bool showsSearchBox() =>
        tester.widget<PtiloMobileBrandTopBar>(brandBar).config.showSearchBox;
    expect(showsSearchBox(), isFalse);
    expect(
      find.descendant(of: brandBar, matching: find.text('Ptilo')),
      findsNothing,
    );
    await tester.longPress(
      find.descendant(of: brandBar, matching: find.text(PtiloTab.discover.label)),
    );
    await tester.pumpAndSettle();
    expect(find.byType(SwitchListTile), findsNothing);
    final toggle = find.byKey(const ValueKey('ptilo_top_bar_toggle_search_box'));
    await tester.tap(toggle);
    await tester.pumpAndSettle();

    final save = find.widgetWithText(FilledButton, '保存应用');
    rust.failWrite = true;
    await tester.tap(save);
    await tester.pumpAndSettle();
    expect(save, findsOneWidget);
    expect(find.text(t.ptilo.nav_customize_save_failed), findsOneWidget);
    expect(tester.widget<PtiloCompactToggleTag>(toggle).selected, isTrue);
    expect(loadPtiloTopBarCustomization(store).hasOverride(_discover), isFalse);

    // 验证移动端分段切换 + 单行横向连接形状标签条
    final topBarSection = find.byKey(
      const ValueKey('ptilo_top_bar_section_topBar'),
    );
    expect(topBarSection, findsOneWidget);
    await tester.tap(topBarSection);
    await tester.pumpAndSettle();
    expect(find.byKey(const ValueKey('ptilo_top_bar_shape_strip')), findsOneWidget);
    final settingsShape = find.byKey(
      const ValueKey('ptilo_shape_toggle_settings'),
    );
    final refreshShape = find.byKey(
      const ValueKey('ptilo_shape_toggle_refresh'),
    );
    expect(settingsShape, findsOneWidget);
    expect(refreshShape, findsOneWidget);
    // 所有连接形状标签在同一水平行（Y 坐标一致）
    expect(
      tester.getTopLeft(settingsShape).dy,
      moreOrLessEquals(tester.getTopLeft(refreshShape).dy, epsilon: 0.5),
    );
    await tester.tap(settingsShape);
    await tester.pumpAndSettle();

    rust.failWrite = false;
    await tester.tap(save);
    await tester.pumpAndSettle();
    expect(save, findsNothing);
    expect(showsSearchBox(), isTrue);

    await tester.pumpWidget(app(null));
    await tester.pumpAndSettle();
    await store.hydrate();
    await tester.pumpWidget(app(store));
    await tester.pumpAndSettle();
    expect(showsSearchBox(), isTrue);

    final reopened = makeStore();
    await reopened.hydrate();
    await tester.pumpWidget(app(reopened));
    await tester.pumpAndSettle();
    expect(showsSearchBox(), isTrue);
    expect(rust.calls.where((call) => call.$1 == 'settings.import'), isEmpty);
    expect(room.calls, isEmpty);
  });

  test(
    'top-bar settings do not read from or write to a Room-only host',
    () async {
      final room = _SettingsTransport({
        'navigation': {
          'topBarCustomization': _customization.toJson(),
          'mobileBubblePlacement': MobileBubblePlacement.inTopBar.settingValue,
        },
        'ptiloExtensions': {
          'appTheme': 'SYSTEM',
          'tabOrders': {
            'venire_navigation_topBarCustomization': [
              'v1',
              jsonEncode(_customization.toJson()),
            ],
            'venire_navigation_mobileBubblePlacement': [
              'v1',
              MobileBubblePlacement.inTopBar.settingValue,
            ],
          },
        },
      });
      final store = PtiloSettingsStore(
        client: PtiloCoreClient(transport: room),
      );
      addTearDown(store.dispose);
      await store.hydrate();
      expect(
        loadPtiloTopBarCustomization(store).hasOverride(_discover),
        isFalse,
      );
      expect(store.hasKey(kPtiloTopBarCustomizationKey), isFalse);
      expect(store.stringValue(_bubbleKey, 'default'), 'default');
      expect(
        room.calls.where(
          (call) =>
              call.$2 == kPtiloTopBarCustomizationKey || call.$2 == _bubbleKey,
        ),
        isEmpty,
      );

      room.calls.clear();
      expect(
        await store.setValues({
          kPtiloTopBarCustomizationKey: jsonEncode(_customization.toJson()),
          _bubbleKey: MobileBubblePlacement.inTopBar.settingValue,
        }),
        isFalse,
      );
      expect(store.lastError, contains('RUST_REQUIRED'));
      expect(room.calls, isEmpty);
      expect(
        loadPtiloTopBarCustomization(store).hasOverride(_discover),
        isFalse,
      );
    },
  );

  testWidgets(
    'Discover phone header renders 4 visible pageActions within viewport without overflow',
    (tester) async {
      tester.view.devicePixelRatio = 1;
      tester.view.physicalSize = const Size(390, 844);
      addTearDown(tester.view.resetDevicePixelRatio);
      addTearDown(tester.view.resetPhysicalSize);

      final rust = _SettingsTransport();
      final client = PtiloCoreClient(
        transport: PtiloBackendRouter(
          rustTransport: rust,
          kotlinTransport: _SettingsTransport(),
          config: PtiloBackendRoutingConfig.singleRustFirst,
        ),
      );
      final controller = PtiloWorkspaceController(
        client: client,
        dispatcher: _NoopDispatcher(),
      );
      addTearDown(controller.dispose);
      final store = PtiloSettingsStore(client: client);
      addTearDown(store.dispose);
      await store.hydrate();

      await savePtiloTopBarCustomization(
        store,
        PtiloTopBarCustomization.empty.withPageOverride(
          _discover,
          PtiloTopBarZoneConfig.globalDefault.copyWith(
            pageActions: const [
              PtiloHeaderItemRule(
                id: 'feed',
                placement: PtiloHeaderItemPlacement.visible,
              ),
              PtiloHeaderItemRule(
                id: 'reorder',
                placement: PtiloHeaderItemPlacement.visible,
              ),
              PtiloHeaderItemRule(
                id: 'search',
                placement: PtiloHeaderItemPlacement.visible,
              ),
              PtiloHeaderItemRule(
                id: 'refresh',
                placement: PtiloHeaderItemPlacement.visible,
              ),
            ],
          ),
        ),
      );

      await tester.pumpWidget(
        TranslationProvider(
          child: MaterialApp(
            home: Scaffold(
              body: PtiloDiscoverView(
                controller: controller,
                settingsStore: store,
                onOpenDetail: (_, {page = 0}) {},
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

      expect(tester.takeException(), isNull);
      final reorderBtn = find.byKey(const ValueKey('ptilo_discover_reorder_btn'));
      final searchBtn = find.byKey(const ValueKey('ptilo_discover_search_button'));
      expect(reorderBtn, findsOneWidget);
      expect(searchBtn, findsOneWidget);
      expect(tester.getRect(reorderBtn).right, lessThanOrEqualTo(390.0));
      expect(tester.getRect(searchBtn).right, lessThanOrEqualTo(390.0));
    },
  );

  testWidgets(
    'hiding customize action removes forced overflow button when no other items overflow',
    (tester) async {
      final specs = [
        PtiloHeaderActionSpec(
          id: 'a',
          label: 'A',
          icon: const Icon(Icons.star_rounded),
          onPressed: () {},
        ),
        PtiloHeaderActionSpec(
          id: 'b',
          label: 'B',
          icon: const Icon(Icons.bolt_rounded),
          onPressed: () {},
        ),
      ];

      Future<void> pumpWithRules(List<PtiloHeaderItemRule> rules) async {
        await tester.pumpWidget(
          TranslationProvider(
            child: MaterialApp(
              home: Scaffold(
                body: Center(
                  child: PtiloCustomizableActionGroup(
                    specs: specs,
                    rules: rules,
                    onOpenCustomize: () {},
                    overflowKey: const ValueKey('test_overflow_btn'),
                  ),
                ),
              ),
            ),
          ),
        );
        await tester.pump();
      }

      // 默认未配置：自定义入口默认进入「更多」菜单，因此存在更多按钮
      await pumpWithRules(const []);
      expect(find.byKey(const ValueKey('test_overflow_btn')), findsOneWidget);

      // 将自定义入口设为「隐藏」，且其余按钮均为显示/隐藏：不再强制显示「更多」按钮
      await pumpWithRules(const [
        PtiloHeaderItemRule(id: 'a', placement: PtiloHeaderItemPlacement.visible),
        PtiloHeaderItemRule(id: 'b', placement: PtiloHeaderItemPlacement.hidden),
        PtiloHeaderItemRule(
          id: PtiloTopBarActionIds.customize,
          placement: PtiloHeaderItemPlacement.hidden,
        ),
      ]);
      expect(find.byKey(const ValueKey('test_overflow_btn')), findsNothing);
      expect(find.byIcon(Icons.tune_rounded), findsNothing);

      // 将自定义入口设为「显示」：直接展示调参图标按钮，且不显示「更多」按钮
      await pumpWithRules(const [
        PtiloHeaderItemRule(id: 'a', placement: PtiloHeaderItemPlacement.visible),
        PtiloHeaderItemRule(
          id: PtiloTopBarActionIds.customize,
          placement: PtiloHeaderItemPlacement.visible,
        ),
      ]);
      expect(find.byKey(const ValueKey('test_overflow_btn')), findsNothing);
      expect(find.byIcon(Icons.tune_rounded), findsOneWidget);
    },
  );
}

final class _NoopDispatcher implements CapabilityDispatcher {
  @override
  Future<CapabilityResult> dispatch(CapabilityRequest request) async =>
      CapabilityResult.unhandled('No handler in tests');
}

final class _SettingsTransport implements PtiloCoreTransport {
  _SettingsTransport([this.snapshot = const {}]);

  final Map<String, Object?> snapshot;
  final calls = <(String, Object?)>[];
  final _kv = <String, String>{};
  bool failWrite = false;

  @override
  bool get isConnected => true;
  @override
  String get transportName => 'top-bar-test';
  @override
  Future<void> connect() async {}
  @override
  Future<void> disconnect() async {}

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    final key = params['key'] as String?;
    calls.add((method, key));
    PtiloBridgeResponse ok([Map<String, Object?> data = const {}]) =>
        PtiloBridgeResponse(
          id: method,
          ok: true,
          result: {'ok': true, 'data': data},
        );
    switch (method) {
      case 'settings.export':
        return ok({'json': jsonEncode(snapshot)});
      case 'settings.get':
        return ok({'value': _kv[key]});
      case 'settings.set':
        if (failWrite) {
          return PtiloBridgeResponse(
            id: method,
            ok: false,
            error: const PtiloBridgeError(
              code: 'INVALID_ARGUMENT',
              message: 'Injected Rust write failure',
            ),
          );
        }
        _kv[key!] = params['value']! as String;
        return ok();
      default:
        return ok();
    }
  }
}
