import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_customizer.dart';
import 'package:venire_design_system/venire_design_system.dart';

class _InMemoryTransport implements PtiloCoreTransport {
  final kv = <String, String>{};

  @override
  bool get isConnected => true;

  @override
  String get transportName => 'shape-config-test';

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

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  test('top bar action shape preference survives serialization', () {
    const rule = PtiloHeaderItemRule(
      id: PtiloTopBarActionIds.search,
      placement: PtiloHeaderItemPlacement.visible,
      shaped: true,
    );
    expect(PtiloHeaderItemRule.fromJson(rule.toJson()), rule);
  });

  test('older action rule data defaults to unshaped', () {
    final rule = PtiloHeaderItemRule.fromJson(const {
      'id': PtiloTopBarActionIds.search,
      'placement': 'visible',
    });
    expect(rule.shaped, isFalse);
  });

  testWidgets(
    'mobile top-bar customizer uses section tabs and single-row shape tag strip without SwitchListTile waterfall',
    (tester) async {
      tester.view.devicePixelRatio = 1;
      tester.view.physicalSize = const Size(390, 844);
      addTearDown(tester.view.reset);

      final store = PtiloSettingsStore(
        client: PtiloCoreClient(transport: _InMemoryTransport()),
      );
      addTearDown(store.dispose);
      await store.hydrate();

      final topBarSpecs = buildPtiloDefaultTopBarSpecs(
        onSync: () {},
        onOpenSettings: () {},
        onOpenSearch: () {},
        onOpenQuickReview: () {},
        onRefresh: () {},
      );
      final pageSpecs = [
        PtiloHeaderActionSpec(
          id: 'search',
          label: '搜索',
          icon: const GlyphIcon(AppGlyphs.search, size: 18),
          onPressed: () {},
        ),
        PtiloHeaderActionSpec(
          id: 'layout',
          label: '布局',
          icon: const Icon(Icons.grid_view_rounded, size: 18),
          onPressed: () {},
        ),
      ];

      await tester.pumpWidget(
        TranslationProvider(
          child: MaterialApp(
            theme: VenireTheme.build(
              brightness: Brightness.light,
              preset: VenirePalettePreset.ptiloSage,
            ),
            home: Scaffold(
              body: Builder(
                builder: (context) => Center(
                  child: FilledButton(
                    onPressed: () => showPtiloTopBarCustomizer(
                      context,
                      settingsStore: store,
                      pageId: PtiloTopBarPageIds.booruHome,
                      pageTitle: 'Booru 首页',
                      brandTitle: 'Danbooru',
                      topBarSpecs: topBarSpecs,
                      pageActionSpecs: pageSpecs,
                      sampleTabs: [
                        PtiloHeaderTabOption(
                          value: 0,
                          label: '最新',
                          iconBuilder: (_) =>
                              const Icon(Icons.schedule_rounded, size: 16),
                        ),
                        PtiloHeaderTabOption(
                          value: 1,
                          label: '日榜',
                          iconBuilder: (_) =>
                              const Icon(Icons.today_rounded, size: 16),
                        ),
                      ],
                    ),
                    child: const Text('打开自定义'),
                  ),
                ),
              ),
            ),
          ),
        ),
      );

      await tester.tap(find.text('打开自定义'));
      await tester.pumpAndSettle();

      // 1. 不再出现纵向 SwitchListTile 瀑布流
      expect(find.byType(SwitchListTile), findsNothing);
      expect(
        find.byKey(const ValueKey('ptilo_top_bar_toggle_search_box')),
        findsOneWidget,
      );
      expect(
        find.byKey(const ValueKey('ptilo_top_bar_toggle_merge_rows')),
        findsOneWidget,
      );

      // 2. 分段切换条直达「顶栏按钮」，所有连接形状标签横向单行排布
      await tester.tap(
        find.byKey(const ValueKey('ptilo_top_bar_section_topBar')),
      );
      await tester.pumpAndSettle();

      final settingsTag = find.byKey(
        const ValueKey('ptilo_shape_toggle_settings'),
      );
      final syncTag = find.byKey(const ValueKey('ptilo_shape_toggle_sync'));
      final refreshTag = find.byKey(
        const ValueKey('ptilo_shape_toggle_refresh'),
      );
      expect(settingsTag, findsOneWidget);
      expect(syncTag, findsOneWidget);
      expect(refreshTag, findsOneWidget);
      expect(
        tester.getTopLeft(settingsTag).dy,
        moreOrLessEquals(tester.getTopLeft(syncTag).dy, epsilon: 0.5),
      );
      expect(
        tester.getTopLeft(settingsTag).dy,
        moreOrLessEquals(tester.getTopLeft(refreshTag).dy, epsilon: 0.5),
      );

      // 3. 点击单个形状标签与「全连接/全独立」快捷切换均无约束插值/溢出异常
      await tester.tap(settingsTag);
      await tester.pumpAndSettle();
      await tester.tap(find.byKey(const ValueKey('ptilo_shape_toggle_all')));
      await tester.pumpAndSettle();

      // 4. 切换到「页面按钮」分区同样显示单行横向形状条
      await tester.tap(
        find.byKey(const ValueKey('ptilo_top_bar_section_pageActions')),
      );
      await tester.pumpAndSettle();
      expect(
        find.byKey(const ValueKey('ptilo_page_actions_shape_strip')),
        findsOneWidget,
      );

      // 5. 保存应用并验证持久化结果
      await tester.tap(find.widgetWithText(FilledButton, '保存应用'));
      await tester.pumpAndSettle();
      expect(tester.takeException(), isNull);
      final saved = loadPtiloTopBarCustomization(
        store,
      ).resolveForPage(PtiloTopBarPageIds.booruHome);
      expect(saved.topBarActions, isNotEmpty);
      expect(saved.topBarActions.every((r) => r.shaped), isTrue);
    },
  );
}
