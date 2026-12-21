import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_dock_customization_dialog.dart';
import 'package:ptilo_flutter/features/discover/ptilo_discover_view.dart';
import 'package:ptilo_flutter/features/discover/ptilo_site_home.dart';
import 'package:ptilo_flutter/features/downloads/ptilo_downloads_view.dart';
import 'package:ptilo_flutter/features/library/ptilo_following_view.dart';
import 'package:ptilo_flutter/features/library/ptilo_library_and_following_views.dart';
import 'package:ptilo_flutter/features/library/ptilo_pawchive_creators_view.dart';
import 'package:ptilo_flutter/features/me/ptilo_me_page.dart';
import 'package:ptilo_flutter/features/search/ptilo_search_view.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:ptilo_flutter/shell/ptilo_active_site_scope.dart';
import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/shell/ptilo_site_archetype.dart';
import 'package:ptilo_flutter/shell/ptilo_site_top_tabs.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher_state.dart';
import 'package:ptilo_flutter/workspace/ptilo_site_protocol.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

import '../sites-platforms/ptilo_pawchive_qjs_test.dart' show FixtureSiteHost;

class _InMemorySettingsTransport implements PtiloCoreTransport {
  _InMemorySettingsTransport([
    Map<String, String>? initial,
    this.workspaces = const [],
    this.activeWorkspaceId = 'ptilo',
  ]) : kv = Map<String, String>.from(initial ?? const {});

  final Map<String, String> kv;
  final List<PtiloWorkspaceDef> workspaces;
  String activeWorkspaceId;
  final Map<String, Map<String, Object?>> _sessions = {};

  @override
  bool get isConnected => true;

  @override
  String get transportName => 'site-tab-adaptation-test';

  @override
  Future<void> connect() async {}

  @override
  Future<void> disconnect() async {}

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    if (method == 'settings.set') {
      kv[params['key'] as String] = params['value'].toString();
      return const PtiloBridgeResponse(id: '1', ok: true, result: {'ok': true});
    }
    if (method == 'settings.export') {
      return PtiloBridgeResponse(
        id: '1',
        ok: true,
        result: {
          'data': {'json': jsonEncode(kv)},
        },
      );
    }
    if (method == 'workspace.list' && workspaces.isNotEmpty) {
      return PtiloBridgeResponse(
        id: '1',
        ok: true,
        result: {
          'data': {
            'activeWorkspaceId': activeWorkspaceId,
            'workspaces': [for (final w in workspaces) w.toJson()],
          },
        },
      );
    }
    if (method == 'workspace.switch' && workspaces.isNotEmpty) {
      final id = params['workspaceId']?.toString() ?? activeWorkspaceId;
      activeWorkspaceId = id;
      return PtiloBridgeResponse(
        id: '1',
        ok: true,
        result: {
          'data': {
            'activeWorkspaceId': activeWorkspaceId,
            'workspaces': [for (final w in workspaces) w.toJson()],
          },
        },
      );
    }
    if (method == 'workspace.save_session') {
      final id = params['workspaceId']?.toString() ?? '';
      final snap = params['snapshot'];
      if (id.isNotEmpty && snap is Map) {
        _sessions[id] = Map<String, Object?>.from(snap);
      }
      return const PtiloBridgeResponse(id: '1', ok: true, result: {'ok': true});
    }
    if (method == 'workspace.get_session') {
      final id = params['workspaceId']?.toString() ?? '';
      return PtiloBridgeResponse(
        id: '1',
        ok: true,
        result: {'data': _sessions[id] ?? const <String, Object?>{}},
      );
    }
    return const PtiloBridgeResponse(id: '1', ok: true, result: {});
  }
}

final class _NoopDispatcher implements CapabilityDispatcher {
  @override
  Future<CapabilityResult> dispatch(CapabilityRequest request) async =>
      CapabilityResult.unhandled('noop');
}

PtiloWorkspaceDef _templateWorkspace(String id) {
  final tpl = kPtiloQuickSiteTemplates.firstWhere((t) => t.id == id);
  return PtiloWorkspaceDef.fromSiteTemplate(tpl);
}

Future<void> _pumpFrames(WidgetTester tester, {int count = 6}) async {
  await tester.pump();
  for (var i = 0; i < count; i++) {
    await tester.pump(const Duration(milliseconds: 120));
  }
}

/// 校验某个 (站点, 底栏 Tab) 激活后对应的真实业务页面已挂载可见。
void _expectVisiblePageForTab(
  WidgetTester tester,
  PtiloWorkspaceDef workspace,
  PtiloTab tab,
) {
  final reason = 'site=${workspace.id}, tab=${tab.name}';
  switch (tab) {
    case PtiloTab.recommend:
      if (workspace.hasPluginHome) {
        expect(find.byType(PtiloSiteHome), findsOneWidget, reason: reason);
      } else {
        // Pixiv 移动端推荐页（由 _buildMobileRecommendFeed 承载）
        expect(
          find.byKey(const ValueKey('recommend_pixiv_root')),
          findsOneWidget,
          reason: reason,
        );
      }
    case PtiloTab.discover:
      expect(find.byType(PtiloDiscoverView), findsOneWidget, reason: reason);
    case PtiloTab.following:
      if (workspace.archetype == PtiloSiteArchetype.creatorArchive) {
        expect(
          find.byType(PtiloPawchiveCreatorsView),
          findsOneWidget,
          reason: reason,
        );
      } else {
        expect(find.byType(PtiloFollowingView), findsOneWidget, reason: reason);
      }
    case PtiloTab.search:
      expect(find.byType(PtiloSearchView), findsOneWidget, reason: reason);
    case PtiloTab.library:
      expect(find.byType(PtiloLibraryView), findsOneWidget, reason: reason);
    case PtiloTab.downloads:
      expect(find.byType(PtiloDownloadsView), findsOneWidget, reason: reason);
    case PtiloTab.me:
      expect(find.byType(PtiloMePage), findsOneWidget, reason: reason);
    default:
      fail('Unexpected bottom dock tab in matrix: $reason');
  }
}

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  group('非 Pixiv 站点导航 Tab 适配与搜索入口保底', () {
    test('Pixiv 全局自定义底栏/隐藏项不会污染 Danbooru 等其他站点', () async {
      final store = PtiloSettingsStore(
        client: PtiloCoreClient(
          transport: _InMemorySettingsTransport({
            'navigation.mobileDockTabOrder': jsonEncode([
              'recommend',
              'discover',
              'following',
              'me',
            ]),
            'navigation.mobileDockHiddenTabs': jsonEncode([
              'ranking',
              'search',
              'library',
              'downloads',
            ]),
            'navigation.dockHiddenTabs': jsonEncode([
              'search',
              'library',
              'downloads',
              'browser',
            ]),
          }),
        ),
      );
      addTearDown(store.dispose);
      await store.hydrate();

      final pixiv = _templateWorkspace('ptilo');
      final danbooru = _templateWorkspace('danbooru');
      final gelbooru = _templateWorkspace('gelbooru');
      final aibooru = _templateWorkspace('aibooru');
      final yandere = _templateWorkspace('yandere');
      final pawchive = _templateWorkspace('pawchive');
      final kemono = _templateWorkspace('kemono');

      // Pixiv 仍遵循自身的全局配置
      expect(resolvePtiloMobileVisibleTabs(store, workspace: pixiv), const [
        PtiloTab.recommend,
        PtiloTab.discover,
        PtiloTab.following,
        PtiloTab.me,
      ]);
      expect(
        resolvePtiloDockVisibleTabs(store, workspace: pixiv),
        isNot(contains(PtiloTab.search)),
      );

      // Danbooru / AIBooru / Gelbooru / Yande.re：<= 5 个且包含搜索，不会退化为 [首页, 我的]
      for (final booru in [danbooru, gelbooru, aibooru, yandere]) {
        final mobile = resolvePtiloMobileVisibleTabs(store, workspace: booru);
        expect(mobile.length, inInclusiveRange(3, 5), reason: booru.id);
        expect(mobile, contains(PtiloTab.search), reason: booru.id);
        expect(mobile.last, PtiloTab.me, reason: booru.id);
        final desktop = resolvePtiloDockVisibleTabs(store, workspace: booru);
        expect(desktop, contains(PtiloTab.search), reason: booru.id);
      }

      expect(resolvePtiloMobileVisibleTabs(store, workspace: danbooru), const [
        PtiloTab.recommend,
        PtiloTab.search,
        PtiloTab.library,
        PtiloTab.downloads,
        PtiloTab.me,
      ]);

      // Pawchive / Kemono（创作者归档）：<= 5 个，包含关注创作者与搜索
      for (final archive in [pawchive, kemono]) {
        final mobile = resolvePtiloMobileVisibleTabs(store, workspace: archive);
        expect(mobile.length, inInclusiveRange(4, 5), reason: archive.id);
        expect(mobile, contains(PtiloTab.following), reason: archive.id);
        expect(mobile, contains(PtiloTab.search), reason: archive.id);
        expect(mobile.last, PtiloTab.me, reason: archive.id);
      }
      expect(resolvePtiloMobileVisibleTabs(store, workspace: pawchive), const [
        PtiloTab.recommend,
        PtiloTab.following,
        PtiloTab.search,
        PtiloTab.library,
        PtiloTab.me,
      ]);
    });

    test('无首页流的单站 Booru、多源 Booru 与无首页流的归档站均不超过 5 个且含搜索', () {
      const noHomeBooru = PtiloWorkspaceDef(
        id: 'custom_booru',
        name: 'Custom Booru',
        providers: [
          {
            'providerId': 'custom',
            'instanceId': 'booru.unknown_no_home',
            'enabled': true,
          },
        ],
        homeTabName: 'SEARCH',
      );
      expect(resolvePtiloMobileVisibleTabs(null, workspace: noHomeBooru), const [
        PtiloTab.search,
        PtiloTab.library,
        PtiloTab.downloads,
        PtiloTab.me,
      ]);

      const multiBooru = PtiloWorkspaceDef(
        id: 'booruflow',
        name: 'BooruFlow',
        providers: [
          {
            'providerId': 'danbooru_v2',
            'instanceId': 'booru.danbooru',
            'enabled': true,
          },
          {
            'providerId': 'gelbooru_dapi',
            'instanceId': 'booru.gelbooru',
            'enabled': true,
          },
        ],
        homeTabName: 'DISCOVER',
      );
      expect(resolvePtiloMobileVisibleTabs(null, workspace: multiBooru), const [
        PtiloTab.discover,
        PtiloTab.search,
        PtiloTab.library,
        PtiloTab.downloads,
        PtiloTab.me,
      ]);

      const noHomeArchive = PtiloWorkspaceDef(
        id: 'fapello_custom',
        name: 'Fapello',
        providers: [
          {
            'providerId': 'fapello',
            'instanceId': 'prisma.fapello',
            'enabled': true,
          },
        ],
        homeTabName: 'SEARCH',
      );
      final archiveTabs = resolvePtiloMobileVisibleTabs(
        null,
        workspace: noHomeArchive,
      );
      expect(archiveTabs.length, lessThanOrEqualTo(5));
      expect(archiveTabs, contains(PtiloTab.following));
      expect(archiveTabs, contains(PtiloTab.search));
      expect(archiveTabs.last, PtiloTab.me);
    });

    test('单站点自定义布局仍生效且移动端上限不超过 5 个', () async {
      final danbooru = _templateWorkspace('danbooru');
      final store = PtiloSettingsStore(
        client: PtiloCoreClient(
          transport: _InMemorySettingsTransport({
            kPtiloSiteDockLayoutsKey: jsonEncode({
              'danbooru': {
                'mobileDockTabOrder': [
                  'recommend',
                  'search',
                  'library',
                  'quickReview',
                  'downloads',
                  'me',
                ],
                'mobileDockHiddenTabs': [],
              },
            }),
          }),
        ),
      );
      addTearDown(store.dispose);
      await store.hydrate();

      final tabs = resolvePtiloMobileVisibleTabs(store, workspace: danbooru);
      expect(tabs.length, 5);
      expect(tabs, const [
        PtiloTab.recommend,
        PtiloTab.search,
        PtiloTab.library,
        PtiloTab.quickReview,
        PtiloTab.downloads,
      ]);
    });

    testWidgets('PtiloSiteHome 在移动端与桌面端顶部工作区栏都展示搜索入口并可触发', (
      tester,
    ) async {
      final client = PtiloCoreClient(transport: _InMemorySettingsTransport());
      final controller = PtiloWorkspaceController(
        client: client,
        dispatcher: _NoopDispatcher(),
      );
      addTearDown(controller.dispose);

      for (final size in const [Size(390, 844), Size(1280, 840)]) {
        tester.view.devicePixelRatio = 1;
        tester.view.physicalSize = size;
        addTearDown(tester.view.resetDevicePixelRatio);
        addTearDown(tester.view.resetPhysicalSize);

        var searchOpened = false;
        await tester.pumpWidget(
          TranslationProvider(
            child: MaterialApp(
              home: Scaffold(
                body: PtiloSiteHome(
                  controller: controller,
                  workspaceId: 'danbooru',
                  sourceId: 'danbooru',
                  feeds: const [
                    PtiloHomeFeed.latest,
                    PtiloHomeFeed.day,
                    PtiloHomeFeed.week,
                  ],
                  active: false,
                  onOpenDetail: (_, {page = 0}) {},
                  onOpenSearch: () => searchOpened = true,
                ),
              ),
            ),
          ),
        );
        await tester.pump();

        final searchBtn = find.byKey(const ValueKey('site_home_search'));
        expect(searchBtn, findsOneWidget, reason: 'size=$size');
        final latestTab = find.byKey(const ValueKey('site_home_latest'));
        if (latestTab.evaluate().isNotEmpty) {
          final latestDy = tester.getCenter(latestTab).dy;
          final searchDy = tester.getCenter(searchBtn).dy;
          expect(
            (latestDy - searchDy).abs(),
            lessThan(2.0),
            reason: 'top workspace bar wrapped at size=$size ($latestDy vs $searchDy)',
          );
        }
        await tester.tap(searchBtn);
        await tester.pump();
        expect(searchOpened, isTrue, reason: 'size=$size');
      }
    });

    testWidgets('全站点移动端底栏逐 Tab 切换后对应页面均正常显示且无异常', (tester) async {
      tester.view.devicePixelRatio = 1;
      tester.view.physicalSize = const Size(390, 844);
      addTearDown(tester.view.reset);

      final galleryTemplates = [
        for (final tpl in kPtiloQuickSiteTemplates)
          if (!tpl.archetype.isStandaloneSite)
            PtiloWorkspaceDef.fromSiteTemplate(tpl),
        const PtiloWorkspaceDef(
          id: 'custom_no_home_booru',
          name: 'Custom Booru',
          providers: [
            {
              'providerId': 'custom',
              'instanceId': 'booru.unknown_no_home',
              'enabled': true,
            },
          ],
          homeTabName: 'SEARCH',
        ),
        const PtiloWorkspaceDef(
          id: 'booruflow_multi',
          name: 'BooruFlow',
          providers: [
            {
              'providerId': 'danbooru_v2',
              'instanceId': 'booru.danbooru',
              'enabled': true,
            },
            {
              'providerId': 'gelbooru_dapi',
              'instanceId': 'booru.gelbooru',
              'enabled': true,
            },
          ],
          homeTabName: 'DISCOVER',
        ),
        const PtiloWorkspaceDef(
          id: 'fapello_archive',
          name: 'Fapello',
          providers: [
            {
              'providerId': 'fapello',
              'instanceId': 'prisma.fapello',
              'enabled': true,
            },
          ],
          homeTabName: 'SEARCH',
        ),
      ];

      for (final workspace in galleryTemplates) {
        final transport = _InMemorySettingsTransport(
          {
            // 模拟用户曾自定义过 Pixiv 全局底栏，确认其他站点不会受污染
            'navigation.mobileDockTabOrder': jsonEncode([
              'recommend',
              'discover',
              'following',
              'me',
            ]),
            'navigation.mobileDockHiddenTabs': jsonEncode([
              'search',
              'library',
              'downloads',
            ]),
          },
          [workspace],
          workspace.id,
        );
        await tester.pumpWidget(
          TranslationProvider(
            child: MaterialApp(
              theme: VenireTheme.build(
                brightness: Brightness.light,
                preset: VenirePalettePreset.ptiloSage,
              ),
              home: PtiloInteractiveWorkspace(
                key: ValueKey('ws_matrix_${workspace.id}'),
                dispatcher: _NoopDispatcher(),
                client: PtiloCoreClient(transport: transport),
              ),
            ),
          ),
        );
        await _pumpFrames(tester, count: 8);

        final shell = tester.widget<PtiloNavigationShell>(
          find.byType(PtiloNavigationShell),
        );
        final mobileTabs = shell.mobileVisibleTabs!;
        expect(
          mobileTabs.length,
          inInclusiveRange(4, 5),
          reason: 'site=${workspace.id} tabs=$mobileTabs',
        );
        if (workspace.archetype != PtiloSiteArchetype.pixiv) {
          expect(
            mobileTabs,
            contains(PtiloTab.search),
            reason: 'site=${workspace.id} missing search tab',
          );
        }

        final navFinder = find.byType(VenireFloatingNavigation);
        expect(
          navFinder,
          findsOneWidget,
          reason: 'site=${workspace.id} bottom dock not mounted',
        );
        final initialNav = tester.widget<VenireFloatingNavigation>(navFinder);
        expect(
          initialNav.destinations.length,
          mobileTabs.length,
          reason: 'site=${workspace.id} dock destination count mismatch',
        );

        // 逐个触发底栏每一个 Tab，校验激活态与真实页面组件均正常渲染、零异常
        for (var i = 0; i < mobileTabs.length; i++) {
          final targetTab = mobileTabs[i];
          final captured = <FlutterErrorDetails>[];
          final prevOnError = FlutterError.onError;
          FlutterError.onError = (details) {
            captured.add(details);
          };
          try {
            final nav = tester.widget<VenireFloatingNavigation>(navFinder);
            nav.onDestinationSelected(i);
            await _pumpFrames(tester, count: 5);
          } finally {
            FlutterError.onError = prevOnError;
          }

          final updatedShell = tester.widget<PtiloNavigationShell>(
            find.byType(PtiloNavigationShell),
          );
          expect(
            updatedShell.activeTab,
            targetTab,
            reason: 'site=${workspace.id} index=$i expected=$targetTab',
          );
          _expectVisiblePageForTab(tester, workspace, targetTab);
          if (captured.isNotEmpty) {
            fail(
              'site=${workspace.id} tab=${targetTab.name} threw:\n'
              '${captured.map((d) => d.toString()).join('\n---\n')}',
            );
          }
          expect(
            tester.takeException(),
            isNull,
            reason: 'site=${workspace.id} tab=${targetTab.name} threw',
          );
        }

        await tester.pumpWidget(const SizedBox.shrink());
        await tester.pump();
      }
    });
  });

  group('站点专属顶部 Tab 与 PtiloTopBarPageHost 统一接入', () {
    test('resolvePtiloSiteHomeTabs 按站点协议生成 <= 5 个专属顶部 Tab', () {
      List<String> tabIds(String sourceId) =>
          resolvePtiloSiteHomeTabs(sourceId: sourceId)
              .map((t) => t.id)
              .toList();

      expect(tabIds('danbooru'), ['latest', 'day', 'week', 'month', 'random']);
      expect(tabIds('aibooru'), ['latest', 'day', 'week', 'month', 'random']);
      expect(tabIds('yandere'), ['latest', 'day', 'week', 'month', 'random']);
      expect(tabIds('wallhaven'), ['latest', 'day', 'week', 'month', 'random']);
      expect(tabIds('sankaku'), ['latest', 'day', 'week', 'month', 'score']);
      expect(tabIds('pawchive'), ['latest', 'day', 'week', 'month']);
      expect(tabIds('kemono'), ['latest', 'day', 'week', 'month']);
      expect(tabIds('zerochan'), ['latest', 'day', 'random']);
      expect(tabIds('philomena'), ['latest', 'day', 'favorites', 'random']);
      expect(tabIds('gelbooru'), ['latest', 'score', 'random']);
      expect(tabIds('safebooru'), ['latest', 'score']);
      expect(tabIds('arena'), ['latest']);

      for (final id in const [
        'danbooru',
        'gelbooru',
        'aibooru',
        'yandere',
        'wallhaven',
        'sankaku',
        'pawchive',
        'kemono',
        'zerochan',
        'philomena',
        'safebooru',
        'arena',
      ]) {
        expect(
          resolvePtiloSiteHomeTabs(sourceId: id).length,
          lessThanOrEqualTo(5),
          reason: id,
        );
      }
    });

    testWidgets('Gelbooru 与 Danbooru 首页顶部专属 Tab 切换正确透传 sort 参数', (
      tester,
    ) async {
      final hosts = VenireQjsPluginHostRegistry.instance;
      final previous = hosts.activeHost;
      final host = _RecordingQjsHost();
      hosts.registerHost(host);
      addTearDown(() {
        hosts.unregisterHost(host);
        if (previous != null) hosts.registerHost(previous);
      });

      final client = PtiloCoreClient(transport: _InMemorySettingsTransport());
      final controller = PtiloWorkspaceController(
        client: client,
        dispatcher: _NoopDispatcher(),
      );
      addTearDown(controller.dispose);

      tester.view.devicePixelRatio = 1;
      tester.view.physicalSize = const Size(400, 844);
      addTearDown(tester.view.reset);

      // 1. Gelbooru：原单 feed 站点自动获得 [最新, 最高分, 随机] 顶部 Tab
      await tester.pumpWidget(
        TranslationProvider(
          child: MaterialApp(
            home: Scaffold(
              body: PtiloSiteHome(
                controller: controller,
                workspaceId: 'gelbooru',
                sourceId: 'gelbooru',
                feeds: PtiloSiteProtocol.forSource('gelbooru').home,
                active: true,
                onOpenDetail: (_, {page = 0}) {},
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      expect(find.byKey(const ValueKey('site_home_latest')), findsOneWidget);
      expect(find.byKey(const ValueKey('site_home_score')), findsOneWidget);
      expect(find.byKey(const ValueKey('site_home_random')), findsOneWidget);
      expect(host.requests.last.$2, 'search');
      expect(host.requests.last.$3['sort'], 'date_desc');

      await tester.tap(find.byKey(const ValueKey('site_home_score')));
      await tester.pumpAndSettle();
      expect(host.requests.last.$2, 'search');
      expect(host.requests.last.$3['sort'], 'score_desc');

      await tester.tap(find.byKey(const ValueKey('site_home_random')));
      await tester.pumpAndSettle();
      expect(host.requests.last.$2, 'search');
      expect(host.requests.last.$3['sort'], 'random');

      // 2. Danbooru：在热门榜单之外新增第 5 个「随机」顶部 Tab
      await tester.pumpWidget(
        TranslationProvider(
          child: MaterialApp(
            home: Scaffold(
              body: PtiloSiteHome(
                controller: controller,
                workspaceId: 'danbooru',
                sourceId: 'danbooru',
                feeds: PtiloSiteProtocol.forSource('danbooru').home,
                active: true,
                onOpenDetail: (_, {page = 0}) {},
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      final randomTab = find.byKey(const ValueKey('site_home_random'));
      expect(randomTab, findsOneWidget);
      await tester.ensureVisible(randomTab);
      await tester.tap(randomTab);
      await tester.pumpAndSettle();
      expect(host.requests.last.$1, 'danbooru');
      expect(host.requests.last.$2, 'search');
      expect(host.requests.last.$3['sort'], 'random');
      expect(tester.takeException(), isNull);
    });

    testWidgets('创作者归档关注页在多平台时渲染顶部平台筛选 Tab 并实时过滤列表', (
      tester,
    ) async {
      tester.view.devicePixelRatio = 1;
      tester.view.physicalSize = const Size(400, 844);
      addTearDown(tester.view.reset);

      const pawchiveSite = PtiloActiveSiteContext(
        workspaceId: 'pawchive',
        sourceId: 'pawchive',
        engine: 'pawchive',
        displayName: 'Pawchive',
        archetype: PtiloSiteArchetype.creatorArchive,
      );

      await tester.pumpWidget(
        TranslationProvider(
          child: MaterialApp(
            theme: VenireTheme.build(
              brightness: Brightness.light,
              preset: VenirePalettePreset.ptiloSage,
            ),
            home: Scaffold(
              body: PtiloActiveSiteScope(
                site: pawchiveSite,
                child: PtiloPawchiveCreatorsView(
                  followedArtistIds: const [
                    'booru:pawchive:fanbox:101',
                    'booru:pawchive:patreon:202',
                    'booru:pawchive:fantia:303',
                  ],
                  onOpenArtist: (_, _) {},
                  title: '关注创作者',
                  emptyLabel: '暂无关注',
                ),
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();

      expect(
        find.byKey(const ValueKey('ptilo_creators_service_all')),
        findsOneWidget,
      );
      expect(
        find.byKey(const ValueKey('ptilo_creators_service_fanbox')),
        findsOneWidget,
      );
      expect(
        find.byKey(const ValueKey('ptilo_creators_service_patreon')),
        findsOneWidget,
      );
      expect(
        find.byKey(
          const ValueKey('ptilo_pawchive_creator_booru:pawchive:fanbox:101'),
        ),
        findsOneWidget,
      );
      expect(
        find.byKey(
          const ValueKey('ptilo_pawchive_creator_booru:pawchive:patreon:202'),
        ),
        findsOneWidget,
      );

      // 点击 Fanbox 顶部 Tab 后只保留 Fanbox 创作者
      await tester.tap(
        find.byKey(const ValueKey('ptilo_creators_service_fanbox')),
      );
      await tester.pumpAndSettle();
      expect(
        find.byKey(
          const ValueKey('ptilo_pawchive_creator_booru:pawchive:fanbox:101'),
        ),
        findsOneWidget,
      );
      expect(
        find.byKey(
          const ValueKey('ptilo_pawchive_creator_booru:pawchive:patreon:202'),
        ),
        findsNothing,
      );
      expect(tester.takeException(), isNull);
    });
  });
}

final class _RecordingQjsHost extends FixtureSiteHost {
  final requests = <(String, String, Map<String, Object?>)>[];

  @override
  Future<Map<String, Object?>> callJson({
    required String runtimeName,
    required String sourceId,
    required String fnPath,
    required Map<String, Object?> args,
    Map<String, Object?> extern = const {},
    Map<String, Object?>? siteNetworkProfile,
    String taskGroupKey = '',
  }) async {
    requests.add((sourceId, fnPath, Map<String, Object?>.from(args)));
    return const {'items': <Object?>[], 'hasNextPage': false};
  }
}
