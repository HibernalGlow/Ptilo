import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/dialogs/ptilo_dock_customization_dialog.dart';
import 'package:ptilo_flutter/features/discover/ptilo_site_home.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/shell/ptilo_site_archetype.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher_state.dart';
import 'package:ptilo_flutter/workspace/ptilo_site_protocol.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_contracts/venire_contracts.dart';

class _InMemorySettingsTransport implements PtiloCoreTransport {
  _InMemorySettingsTransport([Map<String, String>? initial])
    : kv = Map<String, String>.from(initial ?? const {});

  final Map<String, String> kv;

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
        await tester.tap(searchBtn);
        await tester.pump();
        expect(searchOpened, isTrue, reason: 'size=$size');
      }
    });
  });
}
